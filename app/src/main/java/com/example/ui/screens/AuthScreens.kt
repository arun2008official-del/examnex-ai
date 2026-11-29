package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

enum class AuthMode { LOGIN, REGISTER, FORGOT_PASSWORD }

@Composable
fun AuthScreen(
    initialMode: AuthMode,
    uiState: ExamnexUiState,
    onBackToLanding: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onEmailLogin: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
    onForgotPassword: (String) -> Unit,
    onConfirmPasswordReset: (String, String, () -> Unit) -> Unit = { _, _, _ -> },
    onEnterDemoWorkspace: () -> Unit,
    onSwitchMode: (AuthMode) -> Unit,
) {
    val colors = ExamnexTheme.colors
    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showTokenReset by remember { mutableStateOf(false) }
    var resetToken by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var localValidationError by remember { mutableStateOf<String?>(null) }

    val displayedError = localValidationError ?: uiState.authError

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.creamBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 500.dp)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Minimal editorial top navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(
                    onClick = onBackToLanding,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to landing",
                        tint = colors.primaryText,
                    )
                }
                ExamnexLogo(showTagline = false, compact = true)
            }

            // Main Dark Sage + Forest Olive Auth Card
            val reducedMotion = rememberPrefersReducedMotion()
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .examnexEntrance(delayMillis = 0),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceCard,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 4.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Rich Forest Olive header band
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF283024))
                            .padding(horizontal = 22.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedContent(
                            targetState = mode,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(120, easing = FastOutSlowInEasing))
                                }
                            },
                            label = "authHeaderMode",
                        ) { activeMode ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = when (activeMode) {
                                        AuthMode.LOGIN -> "Welcome back"
                                        AuthMode.REGISTER -> "Create your account"
                                        AuthMode.FORGOT_PASSWORD -> "Reset password"
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF7F7F0),
                                )
                                Text(
                                    text = when (activeMode) {
                                        AuthMode.LOGIN -> "Sign in with Google or email to sync your prep."
                                        AuthMode.REGISTER -> "Track your exam goals, tests, and revision schedule."
                                        AuthMode.FORGOT_PASSWORD -> "Enter your email to receive reset instructions."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFC5CFB7),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Clean Sign In / Register switcher when not resetting password
                        if (mode != AuthMode.FORGOT_PASSWORD) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.creamBackground)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(AuthMode.LOGIN to "Sign In", AuthMode.REGISTER to "Register").forEach { (tabMode, label) ->
                                    val selected = mode == tabMode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(if (selected) colors.activeNav else Color.Transparent)
                                            .clickable {
                                                mode = tabMode
                                                localValidationError = null
                                                onSwitchMode(tabMode)
                                            }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color(0xFFF7F7F0) else colors.primaryText,
                                        )
                                    }
                                }
                            }

                            // Primary Real Google Sign-In
                            OutlinedButton(
                                onClick = {
                                    localValidationError = null
                                    onGoogleSignIn()
                                },
                                enabled = !uiState.isAuthLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("google_auth_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.surfaceMuted,
                                    contentColor = colors.primaryText,
                                ),
                            ) {
                                if (uiState.isAuthLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.deepOlive,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Connecting Google Account...", fontWeight = FontWeight.SemiBold)
                                } else {
                                    Icon(Icons.Outlined.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
                                Text(
                                    text = "  or with email  ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText,
                                )
                                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
                            }
                        }

                        if (mode == AuthMode.REGISTER) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it; localValidationError = null },
                                label = { Text("Full Name") },
                                placeholder = { Text("Enter your full name") },
                                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                                shape = RoundedCornerShape(14.dp),
                                colors = authFieldColors(),
                            )
                        }

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it; localValidationError = null },
                            label = { Text("Email Address") },
                            placeholder = { Text("aspirant@example.com") },
                            leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                            shape = RoundedCornerShape(14.dp),
                            colors = authFieldColors(),
                        )

                        if (mode != AuthMode.FORGOT_PASSWORD) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it; localValidationError = null },
                                label = { Text("Password") },
                                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = "Toggle password visibility",
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                                shape = RoundedCornerShape(14.dp),
                                colors = authFieldColors(),
                            )
                        }

                        if (mode == AuthMode.LOGIN) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                                TextButton(
                                    onClick = {
                                        mode = AuthMode.FORGOT_PASSWORD
                                        localValidationError = null
                                        onSwitchMode(AuthMode.FORGOT_PASSWORD)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Forgot password?", color = colors.activeNav, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        if (displayedError != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorSoft,
                                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = displayedError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryText,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        if (uiState.authNotice != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.softSageMuted,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = uiState.authNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.primaryText,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }

                        ExamnexPrimaryButton(
                            text = when (mode) {
                                AuthMode.LOGIN -> if (uiState.isAuthLoading) "Signing In..." else "Sign In"
                                AuthMode.REGISTER -> if (uiState.isAuthLoading) "Creating Account..." else "Create Account"
                                AuthMode.FORGOT_PASSWORD -> if (uiState.isAuthLoading) "Sending..." else "Send Reset Link"
                            },
                            enabled = !uiState.isAuthLoading,
                            onClick = {
                                val trimmedEmail = email.trim()
                                when {
                                    !trimmedEmail.contains("@") || !trimmedEmail.contains(".") -> {
                                        localValidationError = "Please enter a valid email address."
                                    }
                                    mode == AuthMode.REGISTER && fullName.trim().length < 2 -> {
                                        localValidationError = "Please enter your full name (at least 2 characters)."
                                    }
                                    mode != AuthMode.FORGOT_PASSWORD && password.length < 8 -> {
                                        localValidationError = "Password must be at least 8 characters."
                                    }
                                    mode == AuthMode.FORGOT_PASSWORD -> {
                                        onForgotPassword(trimmedEmail)
                                    }
                                    mode == AuthMode.REGISTER -> {
                                        onEmailRegister(fullName.trim(), trimmedEmail, password)
                                    }
                                    else -> {
                                        onEmailLogin(trimmedEmail, password)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "auth_submit_button",
                        )

                        if (mode == AuthMode.FORGOT_PASSWORD) {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(
                                    onClick = { showTokenReset = !showTokenReset; localValidationError = null },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_reset_token_button"),
                                ) {
                                    Text(
                                        text = if (showTokenReset) "Hide reset token form" else "Already have a reset token?",
                                        color = colors.deepOlive,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            if (showTokenReset) {
                                OutlinedTextField(
                                    value = resetToken,
                                    onValueChange = { resetToken = it; localValidationError = null },
                                    label = { Text("Reset Token") },
                                    placeholder = { Text("Paste token from reset email") },
                                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_reset_token_input"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = authFieldColors(),
                                )
                                OutlinedTextField(
                                    value = newPassword,
                                    onValueChange = { newPassword = it; localValidationError = null },
                                    label = { Text("New Password (min 8 chars)") },
                                    leadingIcon = { Icon(Icons.Outlined.LockReset, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                                            Icon(
                                                imageVector = if (newPasswordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = "Toggle new password visibility",
                                            )
                                        }
                                    },
                                    visualTransformation = if (newPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_new_password_input"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = authFieldColors(),
                                )
                                ExamnexSecondaryButton(
                                    text = if (uiState.isAuthLoading) "Updating..." else "Reset Password with Token",
                                    enabled = !uiState.isAuthLoading,
                                    onClick = {
                                        val cleanToken = resetToken.trim()
                                        when {
                                            cleanToken.length < 12 -> {
                                                localValidationError = "Please paste the full password reset token."
                                            }
                                            newPassword.length < 8 -> {
                                                localValidationError = "New password must be at least 8 characters."
                                            }
                                            else -> {
                                                onConfirmPasswordReset(cleanToken, newPassword) {
                                                    showTokenReset = false
                                                    resetToken = ""
                                                    newPassword = ""
                                                    mode = AuthMode.LOGIN
                                                    onSwitchMode(AuthMode.LOGIN)
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(
                                    onClick = {
                                        mode = AuthMode.LOGIN
                                        localValidationError = null
                                        onSwitchMode(AuthMode.LOGIN)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Back to Sign In", color = colors.activeNav, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // Minimal non-intrusive offline preview access without extra boxes
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TextButton(
                    onClick = onEnterDemoWorkspace,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("demo_student_button"),
                ) {
                    Text(
                        text = "Preview sample workspace offline",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun authFieldColors(): TextFieldColors {
    val colors = ExamnexTheme.colors
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surfaceCard,
        unfocusedContainerColor = colors.surfaceCard,
        focusedBorderColor = colors.deepOlive,
        unfocusedBorderColor = colors.border,
        focusedLabelColor = colors.deepOlive,
        unfocusedLabelColor = colors.secondaryText,
        focusedTextColor = colors.primaryText,
        unfocusedTextColor = colors.primaryText,
    )
}
