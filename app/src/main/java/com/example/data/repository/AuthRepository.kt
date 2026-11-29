package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.local.SessionPreferences
import com.example.data.remote.ApiErrorDto
import com.example.data.remote.AuthUserDto
import com.example.data.remote.ExamnexApiService
import com.example.data.remote.ForgotPasswordRequestDto
import com.example.data.remote.GoogleLoginRequestDto
import com.example.data.remote.LoginRequestDto
import com.example.data.remote.RegisterRequestDto
import com.example.data.remote.ResetPasswordRequestDto
import com.example.data.remote.VerifyEmailRequestDto
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class AuthProviderKind {
    FIREBASE_GOOGLE,
    BACKEND_REST,
}

data class AuthenticatedAccount(
    val uid: String,
    val name: String,
    val email: String,
    val photoUrl: String? = null,
    val emailVerified: Boolean = false,
    val provider: AuthProviderKind = AuthProviderKind.FIREBASE_GOOGLE,
    val initialBackendUser: AuthUserDto? = null,
)

class AuthRepository(
    private val appContext: Context,
    private val sessionPreferences: SessionPreferences,
    private val apiService: ExamnexApiService? = null,
) {
    private val firebaseAuth: FirebaseAuth = Firebase.auth
    private val moshi: Moshi = Moshi.Builder().build()
    private val errorAdapter = moshi.adapter(ApiErrorDto::class.java)

    private val _restAccount = MutableStateFlow<AuthenticatedAccount?>(null)
    val restAccount: StateFlow<AuthenticatedAccount?> = _restAccount.asStateFlow()

    val isBackendRestConfigured: Boolean
        get() = apiService != null

    val firebaseUserFlow: Flow<AuthenticatedAccount?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val u = auth.currentUser
            if (u != null) {
                trySend(
                    AuthenticatedAccount(
                        uid = u.uid,
                        name = u.displayName?.takeIf { it.isNotBlank() } ?: "Aspirant",
                        email = u.email ?: "",
                        photoUrl = u.photoUrl?.toString(),
                        emailVerified = u.isEmailVerified,
                        provider = AuthProviderKind.FIREBASE_GOOGLE,
                    ),
                )
            } else {
                trySend(null)
            }
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    val currentAccountFlow: Flow<AuthenticatedAccount?> = combine(
        firebaseUserFlow,
        _restAccount,
    ) { firebaseAcc, restAcc ->
        firebaseAcc ?: restAcc
    }.distinctUntilChanged()

    suspend fun restoreRestSessionIfPresent(): Result<AuthenticatedAccount?> {
        val token = sessionPreferences.getRestToken() ?: return Result.success(null)
        val service = apiService ?: return Result.success(null)
        return try {
            val response = service.currentUser()
            if (response.isSuccessful) {
                val dto = response.body()?.user
                if (dto != null && dto.id.isNotBlank()) {
                    val account = AuthenticatedAccount(
                        uid = dto.id,
                        name = dto.name,
                        email = dto.email,
                        photoUrl = dto.photoUrl,
                        emailVerified = dto.emailVerified,
                        provider = AuthProviderKind.BACKEND_REST,
                        initialBackendUser = dto,
                    )
                    _restAccount.value = account
                    Result.success(account)
                } else {
                    sessionPreferences.clearRestSession()
                    Result.success(null)
                }
            } else {
                if (response.code() == 401) {
                    sessionPreferences.clearRestSession()
                }
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthRepository", "Session restore skipped: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Silent auto sign-in using Credential Manager for previously authorized Google accounts.
     */
    suspend fun attemptAutoSignIn(activityContext: Context): Result<AuthenticatedAccount?> {
        if (firebaseAuth.currentUser != null) return Result.success(null)
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val webClientId = appContext.getString(R.string.default_web_client_id)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .setServerClientId(webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(activityContext, request)
            handleGoogleCredentialResult(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            Result.success(null)
        } catch (_: GetCredentialCancellationException) {
            Result.success(null)
        } catch (e: Exception) {
            Log.d("AuthRepository", "Auto sign-in unavailable: ${e.message}")
            Result.success(null)
        }
    }

    /**
     * Interactive Google Sign-In via Jetpack Credential Manager + Firebase Auth.
     */
    suspend fun signInWithGoogle(activityContext: Context): Result<AuthenticatedAccount?> {
        return try {
            val credentialManager = CredentialManager.create(activityContext)
            val webClientId = appContext.getString(R.string.default_web_client_id)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val result = credentialManager.getCredential(activityContext, request)
            handleGoogleCredentialResult(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            Result.success(null)
        } catch (e: NoCredentialException) {
            Result.failure(IllegalStateException("No Google account found on this device. Add a Google account in Android Settings and retry.", e))
        } catch (e: GetCredentialException) {
            Result.failure(IllegalStateException(e.message ?: "Google Sign-In could not be completed.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun handleGoogleCredentialResult(
        credential: androidx.credentials.Credential,
    ): Result<AuthenticatedAccount?> {
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return Result.failure(IllegalStateException("Unexpected credential type received from Google."))
        }
        val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val idToken = googleIdCredential.idToken
        val firebaseCred = GoogleAuthProvider.getCredential(idToken, null)
        val authResult = firebaseAuth.signInWithCredential(firebaseCred).await()
        val firebaseUser = authResult.user
            ?: return Result.failure(IllegalStateException("Firebase sign-in returned no user."))
        _restAccount.value = null

        // If custom REST backend is configured, also link/verify session with PostgreSQL API
        val service = apiService
        if (service != null) {
            runCatching {
                val res = service.googleLogin(GoogleLoginRequestDto(idToken = idToken))
                val body = res.body()
                if (res.isSuccessful && body != null && body.token.isNotBlank()) {
                    sessionPreferences.saveRestSession(body.token, body.user.email)
                }
            }
        }

        return Result.success(
            AuthenticatedAccount(
                uid = firebaseUser.uid,
                name = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleIdCredential.displayName
                    ?: "Aspirant",
                email = firebaseUser.email ?: googleIdCredential.id,
                photoUrl = firebaseUser.photoUrl?.toString() ?: googleIdCredential.profilePictureUri?.toString(),
                emailVerified = firebaseUser.isEmailVerified,
                provider = AuthProviderKind.FIREBASE_GOOGLE,
            ),
        )
    }

    suspend fun registerWithEmail(name: String, email: String, password: String): Result<AuthenticatedAccount> {
        val service = apiService ?: return Result.failure(
            IllegalStateException(
                "Email registration requires the EXAMNEX backend URL (EXAMNEX_API_BASE_URL). Use Continue with Google for live Firebase authentication right now.",
            ),
        )
        return try {
            val response = service.register(RegisterRequestDto(name.trim(), email.trim(), password))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                firebaseAuth.signOut()
                sessionPreferences.saveRestSession(body.token, body.user.email)
                val account = AuthenticatedAccount(
                    uid = body.user.id,
                    name = body.user.name,
                    email = body.user.email,
                    photoUrl = body.user.photoUrl,
                    emailVerified = body.user.emailVerified,
                    provider = AuthProviderKind.BACKEND_REST,
                    initialBackendUser = body.user,
                )
                _restAccount.value = account
                Result.success(account)
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Registration failed (${response.code()})")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error during registration: ${e.message}", e))
        }
    }

    suspend fun loginWithEmail(email: String, password: String): Result<AuthenticatedAccount> {
        val service = apiService ?: return Result.failure(
            IllegalStateException(
                "Email/password login requires the EXAMNEX backend URL (EXAMNEX_API_BASE_URL). Use Continue with Google for live Firebase authentication right now.",
            ),
        )
        return try {
            val response = service.login(LoginRequestDto(email.trim(), password))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                firebaseAuth.signOut()
                sessionPreferences.saveRestSession(body.token, body.user.email)
                val account = AuthenticatedAccount(
                    uid = body.user.id,
                    name = body.user.name,
                    email = body.user.email,
                    photoUrl = body.user.photoUrl,
                    emailVerified = body.user.emailVerified,
                    provider = AuthProviderKind.BACKEND_REST,
                    initialBackendUser = body.user,
                )
                _restAccount.value = account
                Result.success(account)
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Invalid email or password")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach login server: ${e.message}", e))
        }
    }

    suspend fun requestPasswordReset(email: String): Result<String> {
        val service = apiService ?: return Result.failure(
            IllegalStateException(
                "Password reset email delivery requires the deployed EXAMNEX backend (EXAMNEX_API_BASE_URL).",
            ),
        )
        return try {
            val response = service.forgotPassword(ForgotPasswordRequestDto(email.trim()))
            if (response.isSuccessful) {
                Result.success(response.body()?.message ?: "Reset instructions issued if account exists.")
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Could not issue reset instructions")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message}", e))
        }
    }

    suspend fun confirmPasswordReset(token: String, newPassword: String): Result<String> {
        val service = apiService ?: return Result.failure(
            IllegalStateException("Password reset confirmation requires the deployed EXAMNEX backend (EXAMNEX_API_BASE_URL)."),
        )
        return try {
            val response = service.resetPassword(ResetPasswordRequestDto(token.trim(), newPassword))
            if (response.isSuccessful) {
                Result.success(response.body()?.message ?: "Password updated. You can now sign in.")
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Invalid or expired reset token")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message}", e))
        }
    }

    suspend fun verifyEmail(token: String): Result<String> {
        val service = apiService ?: return Result.failure(
            IllegalStateException("Email verification requires the deployed EXAMNEX backend (EXAMNEX_API_BASE_URL)."),
        )
        return try {
            val response = service.verifyEmail(VerifyEmailRequestDto(token.trim()))
            if (response.isSuccessful) {
                _restAccount.value = _restAccount.value?.copy(emailVerified = true)
                Result.success(response.body()?.message ?: "Email verified successfully.")
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Invalid or expired verification token")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message}", e))
        }
    }

    suspend fun resendVerificationEmail(): Result<String> {
        val service = apiService ?: return Result.failure(
            IllegalStateException("Email verification requires the deployed EXAMNEX backend (EXAMNEX_API_BASE_URL)."),
        )
        return try {
            val response = service.resendVerification()
            if (response.isSuccessful) {
                Result.success(response.body()?.message ?: "Verification token issued.")
            } else {
                Result.failure(IllegalStateException(parseErrorMessage(response.errorBody()?.string(), "Could not resend verification")))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Network error: ${e.message}", e))
        }
    }

    suspend fun signOut(activityContext: Context?) {
        withContext(NonCancellable) {
            if (activityContext != null) {
                runCatching {
                    CredentialManager.create(activityContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                }
            }
            if (apiService != null) {
                runCatching { apiService.logout() }
            }
            sessionPreferences.clearRestSession()
            _restAccount.value = null
            firebaseAuth.signOut()
        }
    }

    private fun parseErrorMessage(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank()) return fallback
        return runCatching {
            val parsed = errorAdapter.fromJson(raw)
            parsed?.error ?: parsed?.message ?: fallback
        }.getOrDefault(fallback)
    }
}
