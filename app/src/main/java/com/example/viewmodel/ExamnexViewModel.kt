package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ExamCatalogData
import com.example.data.PrototypeMockData
import com.example.data.local.SessionPreferences
import com.example.data.remote.FirestoreTestSession
import com.example.data.repository.AiStreamEvent
import com.example.data.repository.AiTeacherException
import com.example.data.repository.AiTeacherRepository
import com.example.data.repository.AuthProviderKind
import com.example.data.repository.AuthRepository
import com.example.data.repository.AuthenticatedAccount
import com.example.data.repository.ExamnexDataGateway
import com.example.data.repository.OfflineTeacherEngine
import com.example.data.repository.PyqImportOutcome
import com.example.data.repository.PyqImportRepository
import com.example.model.AchievementBadge
import com.example.model.ActiveTestSession
import com.example.model.AiErrorCategory
import com.example.model.AiTeacherFailure
import com.example.model.AiTeacherStatus
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.ConfidenceRating
import com.example.model.ExamQuestion
import com.example.model.MistakeEntry
import com.example.model.MonthlyMockItem
import com.example.model.NotificationPreferences
import com.example.model.QuestionSessionMode
import com.example.model.QuestionVerificationBadge
import com.example.model.RevisionBucket
import com.example.model.RevisionFlashcard
import com.example.model.StudentProfile
import com.example.model.SubjectMasteryItem
import com.example.model.TopicFrequencyTrend
import com.example.model.WeeklyTestItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExamnexUiState(
    val isDarkTheme: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val isAuthenticatedDemo: Boolean = false,
    val authenticatedAccount: AuthenticatedAccount? = null,
    val isEmailVerified: Boolean = true,
    val isAuthLoading: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val isWorkspaceLoading: Boolean = false,
    val workspaceError: String? = null,
    val isRestBackendConfigured: Boolean = false,
    val isOffline: Boolean = false,
    val aiTeacherStatus: AiTeacherStatus = AiTeacherStatus.UNAVAILABLE,
    val profile: StudentProfile = StudentProfile(
        name = "Aspirant",
        email = "",
        targetExamId = "tnpsc",
        dailyQuestionGoal = 20,
        dailyMinutesGoal = 60,
        studyBio = "",
        streakDays = 0,
        xpPoints = 0,
        readinessScore = 0,
    ),
    val questionsPracticed: Int = 0,
    val testsCompleted: Int = 0,
    val studyTimeSeconds: Int = 0,
    val averageAccuracy: Int = 0,
    val subjectMastery: List<SubjectMasteryItem> = emptyList(),
    val completedSessions: List<FirestoreTestSession> = emptyList(),
    val earnedAchievements: List<AchievementBadge> = emptyList(),
    val notifications: NotificationPreferences = NotificationPreferences(),
    val completedMissionIds: Set<String> = emptySet(),
    val uploadedPaperName: String? = null,
    val isPyqImporting: Boolean = false,
    val pyqImportSummary: String? = null,
    val pyqImportError: String? = null,
    val importedPyqs: List<ExamQuestion> = emptyList(),
    val allPyqQuestions: List<ExamQuestion> = ExamCatalogData.starterQuestions,
    val dynamicPyqTrends: List<TopicFrequencyTrend> = ExamCatalogData.computeTopicTrends(ExamCatalogData.starterQuestions),
    val chatMessages: List<ChatMessage> = emptyList(),
    val isTeacherLoading: Boolean = false,
    val isFallbackTeacherMode: Boolean = false,
    val teacherFailure: AiTeacherFailure? = null,
    val teacherError: String? = null,
    val retryCooldownSeconds: Int = 0,
    val lastFailedPrompt: String? = null,
    val activeTestSession: ActiveTestSession? = null,
    val isSubmittingTest: Boolean = false,
    val mistakes: List<MistakeEntry> = emptyList(),
    val flashcards: List<RevisionFlashcard> = emptyList(),
    val toastMessage: String? = null,
) {
    val isRealAuthenticatedUser: Boolean
        get() = authenticatedAccount != null && !isAuthenticatedDemo
}

class ExamnexViewModel(
    private val authRepository: AuthRepository? = null,
    private val dataGateway: ExamnexDataGateway? = null,
    private val sessionPreferences: SessionPreferences? = null,
    private val aiTeacherRepository: AiTeacherRepository? = null,
    private val pyqImportRepository: PyqImportRepository? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ExamnexUiState(
            isRestBackendConfigured = authRepository?.isBackendRestConfigured == true,
            aiTeacherStatus = computeAiStatus(account = null, isDemo = false),
        ),
    )
    val uiState: StateFlow<ExamnexUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var toastJob: Job? = null
    private var workspaceObservationJob: Job? = null
    private var aiTeacherJob: Job? = null
    private var cooldownJob: Job? = null
    private var activeSessionEndClockMs: Long = 0L
    private var autoSignInAttempted = false

    init {
        if (sessionPreferences != null) {
            viewModelScope.launch {
                sessionPreferences.stateFlow.collect { prefs ->
                    _uiState.update {
                        it.copy(
                            isDarkTheme = prefs.isDarkTheme,
                            language = prefs.language,
                            notifications = prefs.notifications,
                        )
                    }
                }
            }
        }

        if (authRepository != null) {
            viewModelScope.launch {
                authRepository.restoreRestSessionIfPresent()
            }
            viewModelScope.launch {
                authRepository.currentAccountFlow.collectLatest { account ->
                    if (account != null) {
                        onRealAccountAuthenticated(account)
                    } else if (!_uiState.value.isAuthenticatedDemo) {
                        timerJob?.cancel()
                        aiTeacherJob?.cancel()
                        cooldownJob?.cancel()
                        workspaceObservationJob?.cancel()
                        activeSessionEndClockMs = 0L
                        _uiState.update {
                            it.copy(
                                authenticatedAccount = null,
                                isEmailVerified = true,
                                aiTeacherStatus = computeAiStatus(null, isDemo = false),
                                activeTestSession = null,
                                isSubmittingTest = false,
                                isWorkspaceLoading = false,
                                workspaceError = null,
                                profile = zeroProfile(),
                                questionsPracticed = 0,
                                testsCompleted = 0,
                                studyTimeSeconds = 0,
                                averageAccuracy = 0,
                                subjectMastery = emptyList(),
                                completedSessions = emptyList(),
                                earnedAchievements = emptyList(),
                                mistakes = emptyList(),
                                flashcards = emptyList(),
                                uploadedPaperName = null,
                                isPyqImporting = false,
                                pyqImportSummary = null,
                                pyqImportError = null,
                                importedPyqs = emptyList(),
                                allPyqQuestions = ExamCatalogData.starterQuestions,
                                dynamicPyqTrends = ExamCatalogData.computeTopicTrends(ExamCatalogData.starterQuestions),
                                chatMessages = emptyList(),
                                isTeacherLoading = false,
                                isFallbackTeacherMode = false,
                                teacherFailure = null,
                                teacherError = null,
                                retryCooldownSeconds = 0,
                                lastFailedPrompt = null,
                                completedMissionIds = emptySet(),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun computeAiStatus(
        account: AuthenticatedAccount?,
        isDemo: Boolean,
        isFallback: Boolean = false,
    ): AiTeacherStatus = when {
        isFallback -> AiTeacherStatus.FALLBACK_OFFLINE
        isDemo -> AiTeacherStatus.SAMPLE_PREVIEW_ONLY
        aiTeacherRepository == null -> AiTeacherStatus.UNAVAILABLE
        account?.provider == AuthProviderKind.BACKEND_REST && authRepository?.isBackendRestConfigured == true ->
            AiTeacherStatus.LIVE_BACKEND_GEMINI
        else -> AiTeacherStatus.LIVE_FIREBASE_GEMINI
    }

    private fun zeroProfile(
        name: String = "Aspirant",
        email: String = "",
    ) = StudentProfile(
        name = name,
        email = email,
        targetExamId = "tnpsc",
        dailyQuestionGoal = 20,
        dailyMinutesGoal = 60,
        studyBio = "",
        streakDays = 0,
        xpPoints = 0,
        readinessScore = 0,
    )

    private fun onRealAccountAuthenticated(account: AuthenticatedAccount) {
        val prev = _uiState.value.authenticatedAccount
        val isSameIdentity = prev != null && prev.uid == account.uid && prev.provider == account.provider
        if (isSameIdentity && workspaceObservationJob?.isActive == true) {
            _uiState.update {
                it.copy(
                    authenticatedAccount = account,
                    isEmailVerified = account.provider == AuthProviderKind.FIREBASE_GOOGLE || account.emailVerified,
                    isAuthLoading = false,
                    authError = null,
                    isOffline = dataGateway?.isNetworkConnected() == false,
                )
            }
            return
        }

        timerJob?.cancel()
        aiTeacherJob?.cancel()
        cooldownJob?.cancel()
        workspaceObservationJob?.cancel()
        activeSessionEndClockMs = 0L
        _uiState.update {
            it.copy(
                authenticatedAccount = account,
                isEmailVerified = account.provider == AuthProviderKind.FIREBASE_GOOGLE || account.emailVerified,
                isAuthenticatedDemo = false,
                aiTeacherStatus = computeAiStatus(account, isDemo = false),
                isAuthLoading = false,
                authError = null,
                activeTestSession = null,
                isSubmittingTest = false,
                isWorkspaceLoading = true,
                workspaceError = null,
                isOffline = dataGateway?.isNetworkConnected() == false,
                profile = zeroProfile(name = account.name, email = account.email),
                questionsPracticed = 0,
                testsCompleted = 0,
                studyTimeSeconds = 0,
                averageAccuracy = 0,
                subjectMastery = emptyList(),
                completedSessions = emptyList(),
                earnedAchievements = emptyList(),
                mistakes = emptyList(),
                flashcards = emptyList(),
                uploadedPaperName = null,
                isPyqImporting = false,
                pyqImportSummary = null,
                pyqImportError = null,
                importedPyqs = emptyList(),
                allPyqQuestions = ExamCatalogData.starterQuestions,
                dynamicPyqTrends = ExamCatalogData.computeTopicTrends(ExamCatalogData.starterQuestions),
                chatMessages = emptyList(),
                isTeacherLoading = false,
                isFallbackTeacherMode = false,
                teacherFailure = null,
                teacherError = null,
                retryCooldownSeconds = 0,
                lastFailedPrompt = null,
                completedMissionIds = emptySet(),
            )
        }

        val gateway = dataGateway ?: return
        workspaceObservationJob = viewModelScope.launch {
            val initResult = gateway.ensureAccountInitialized(account)
            if (initResult.isFailure) {
                _uiState.update {
                    it.copy(
                        isWorkspaceLoading = false,
                        workspaceError = initResult.exceptionOrNull()?.message
                            ?: "Could not initialize student cloud profile.",
                        isOffline = !gateway.isNetworkConnected(),
                    )
                }
                return@launch
            }

            gateway.observeWorkspace(account)
                .catch { err ->
                    _uiState.update {
                        it.copy(
                            isWorkspaceLoading = false,
                            workspaceError = err.message ?: "Unable to sync your study data.",
                            isOffline = !gateway.isNetworkConnected(),
                        )
                    }
                }
                .collect { snapshot ->
                    _uiState.update { state ->
                        val mergedImported = snapshot.importedPyqs
                        val combinedBank = deduplicateBank(mergedImported, ExamCatalogData.starterQuestions)
                        val effectiveChat = if (state.isTeacherLoading || state.chatMessages.size > snapshot.aiMessages.size) {
                            state.chatMessages
                        } else {
                            snapshot.aiMessages
                        }
                        state.copy(
                            isWorkspaceLoading = false,
                            workspaceError = null,
                            isOffline = !gateway.isNetworkConnected(),
                            profile = snapshot.profile,
                            language = snapshot.preferredLanguage,
                            questionsPracticed = snapshot.questionsPracticed,
                            testsCompleted = snapshot.testsCompleted,
                            studyTimeSeconds = snapshot.studyTimeSeconds,
                            averageAccuracy = snapshot.averageAccuracy,
                            subjectMastery = snapshot.subjectMastery,
                            completedSessions = snapshot.completedSessions,
                            mistakes = snapshot.mistakes,
                            flashcards = snapshot.flashcards,
                            earnedAchievements = snapshot.achievements,
                            importedPyqs = mergedImported,
                            allPyqQuestions = combinedBank,
                            dynamicPyqTrends = ExamCatalogData.computeTopicTrends(combinedBank),
                            chatMessages = effectiveChat,
                        )
                    }
                }
        }
    }

    private fun deduplicateBank(imported: List<ExamQuestion>, starter: List<ExamQuestion>): List<ExamQuestion> {
        val seen = HashSet<String>()
        val result = ArrayList<ExamQuestion>(imported.size + starter.size)
        for (q in imported + starter) {
            val key = q.contentHash.ifBlank { PyqImportRepository.computeContentHash(q.examId, q.questionEn) }
            if (seen.add(key)) {
                result += q
            }
        }
        return result
    }

    fun retryWorkspaceSync() {
        val account = _uiState.value.authenticatedAccount ?: return
        onRealAccountAuthenticated(account)
    }

    fun attemptAutoSignInOnLaunch(activityContext: Context) {
        if (autoSignInAttempted || authRepository == null) return
        autoSignInAttempted = true
        if (_uiState.value.authenticatedAccount != null) return
        viewModelScope.launch {
            authRepository.attemptAutoSignIn(activityContext)
        }
    }

    fun signInWithGoogle(activityContext: Context, onAuthenticated: () -> Unit = {}) {
        val repo = authRepository ?: return
        if (_uiState.value.isAuthLoading) return
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.signInWithGoogle(activityContext)
            res.onSuccess { account ->
                _uiState.update { it.copy(isAuthLoading = false) }
                if (account != null) {
                    showToast("Signed in as ${account.name}")
                    onAuthenticated()
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Google Sign-In failed.",
                    )
                }
            }
        }
    }

    fun loginWithEmail(email: String, password: String, onAuthenticated: () -> Unit = {}) {
        val repo = authRepository
        if (repo == null) {
            _uiState.update { it.copy(authError = "Authentication repository unavailable.") }
            return
        }
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.loginWithEmail(email, password)
            res.onSuccess { account ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = null,
                        isEmailVerified = account.emailVerified,
                    )
                }
                showToast("Welcome back, ${account.name}")
                onAuthenticated()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Login failed.",
                    )
                }
            }
        }
    }

    fun registerWithEmail(name: String, email: String, password: String, onAuthenticated: () -> Unit = {}) {
        val repo = authRepository
        if (repo == null) {
            _uiState.update { it.copy(authError = "Authentication repository unavailable.") }
            return
        }
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.registerWithEmail(name, email, password)
            res.onSuccess { account ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = null,
                        isEmailVerified = account.emailVerified,
                    )
                }
                showToast("Account created for ${account.name}")
                onAuthenticated()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Registration failed.",
                    )
                }
            }
        }
    }

    fun requestPasswordReset(email: String) {
        val repo = authRepository ?: return
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.requestPasswordReset(email)
            res.onSuccess { msg ->
                _uiState.update { it.copy(isAuthLoading = false, authNotice = msg, authError = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Password reset unavailable.",
                    )
                }
            }
        }
    }

    fun confirmPasswordReset(token: String, newPassword: String, onSuccess: () -> Unit = {}) {
        val repo = authRepository ?: return
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.confirmPasswordReset(token, newPassword)
            res.onSuccess { msg ->
                _uiState.update { it.copy(isAuthLoading = false, authNotice = msg, authError = null) }
                showToast("Password reset completed")
                onSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Could not confirm password reset.",
                    )
                }
            }
        }
    }

    fun verifyEmailToken(token: String) {
        val repo = authRepository ?: return
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.verifyEmail(token)
            res.onSuccess { msg ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        isEmailVerified = true,
                        authNotice = msg,
                    )
                }
                showToast("Email verified")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Email verification failed.",
                    )
                }
            }
        }
    }

    fun resendVerificationEmail() {
        val repo = authRepository ?: return
        _uiState.update { it.copy(isAuthLoading = true, authError = null, authNotice = null) }
        viewModelScope.launch {
            val res = repo.resendVerificationEmail()
            res.onSuccess { msg ->
                _uiState.update { it.copy(isAuthLoading = false, authNotice = msg) }
                showToast(msg)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAuthLoading = false,
                        authError = err.message ?: "Could not resend verification.",
                    )
                }
            }
        }
    }

    fun clearAuthFeedback() {
        _uiState.update { it.copy(authError = null, authNotice = null) }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2800)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    fun dismissToast() {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
        viewModelScope.launch {
            sessionPreferences?.setLanguage(language)
            val account = _uiState.value.authenticatedAccount
            if (account != null && dataGateway != null) {
                dataGateway.updateLanguage(account, language)
            }
        }
        showToast(
            if (language == AppLanguage.TAMIL) "Language switched to தமிழ் (Tamil)"
            else "Language switched to English",
        )
    }

    fun setDarkTheme(enabled: Boolean) {
        _uiState.update { it.copy(isDarkTheme = enabled) }
        viewModelScope.launch {
            sessionPreferences?.setDarkTheme(enabled)
        }
        showToast(if (enabled) "Deep Olive Dark theme enabled" else "Warm Cream Editorial theme enabled")
    }

    fun enterDemoWorkspace() {
        workspaceObservationJob?.cancel()
        aiTeacherJob?.cancel()
        cooldownJob?.cancel()
        _uiState.update {
            it.copy(
                isAuthenticatedDemo = true,
                authenticatedAccount = null,
                isEmailVerified = true,
                aiTeacherStatus = AiTeacherStatus.SAMPLE_PREVIEW_ONLY,
                isWorkspaceLoading = false,
                workspaceError = null,
                isTeacherLoading = false,
                isFallbackTeacherMode = false,
                teacherFailure = null,
                teacherError = null,
                retryCooldownSeconds = 0,
                lastFailedPrompt = null,
                chatMessages = emptyList(),
                profile = PrototypeMockData.defaultProfile,
                questionsPracticed = 1150,
                testsCompleted = 5,
                studyTimeSeconds = 8 * 3600 + 34 * 60,
                averageAccuracy = 76,
                subjectMastery = PrototypeMockData.subjectMastery,
                mistakes = PrototypeMockData.initialMistakes,
                flashcards = PrototypeMockData.initialFlashcards,
                earnedAchievements = PrototypeMockData.achievements,
                completedMissionIds = setOf("m_1"),
            )
        }
        showToast("Sample Preview Workspace enabled")
    }

    fun logoutToAuth(activityContext: Context? = null) {
        timerJob?.cancel()
        aiTeacherJob?.cancel()
        cooldownJob?.cancel()
        workspaceObservationJob?.cancel()
        activeSessionEndClockMs = 0L
        viewModelScope.launch {
            authRepository?.signOut(activityContext)
        }
        _uiState.update {
            it.copy(
                isAuthenticatedDemo = false,
                authenticatedAccount = null,
                isEmailVerified = true,
                aiTeacherStatus = computeAiStatus(null, isDemo = false),
                activeTestSession = null,
                isSubmittingTest = false,
                isWorkspaceLoading = false,
                workspaceError = null,
                profile = zeroProfile(),
                questionsPracticed = 0,
                testsCompleted = 0,
                studyTimeSeconds = 0,
                averageAccuracy = 0,
                subjectMastery = emptyList(),
                completedSessions = emptyList(),
                earnedAchievements = emptyList(),
                mistakes = emptyList(),
                flashcards = emptyList(),
                uploadedPaperName = null,
                isPyqImporting = false,
                pyqImportSummary = null,
                pyqImportError = null,
                importedPyqs = emptyList(),
                allPyqQuestions = ExamCatalogData.starterQuestions,
                dynamicPyqTrends = ExamCatalogData.computeTopicTrends(ExamCatalogData.starterQuestions),
                chatMessages = emptyList(),
                isTeacherLoading = false,
                isFallbackTeacherMode = false,
                teacherFailure = null,
                teacherError = null,
                retryCooldownSeconds = 0,
                lastFailedPrompt = null,
                completedMissionIds = emptySet(),
            )
        }
        showToast("Signed out safely")
    }

    fun selectTargetExam(examId: String) {
        val examName = ExamCatalogData.examCategories.find { it.id == examId }?.name ?: examId
        _uiState.update { it.copy(profile = it.profile.copy(targetExamId = examId)) }
        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null) {
            viewModelScope.launch {
                val res = dataGateway.selectTargetExam(account, examId)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Could not save target exam")
                } else {
                    showToast("Target exam saved: $examName")
                }
            }
        } else {
            showToast("Target exam updated to $examName")
        }
    }

    fun updateProfile(
        name: String,
        email: String,
        targetExamId: String,
        dailyQuestions: Int,
        dailyMinutes: Int,
        bio: String,
    ) {
        val safeName = name.ifBlank { _uiState.value.profile.name }
        val safeEmail = email.ifBlank { _uiState.value.profile.email }
        _uiState.update {
            it.copy(
                profile = it.profile.copy(
                    name = safeName,
                    email = safeEmail,
                    targetExamId = targetExamId,
                    dailyQuestionGoal = dailyQuestions,
                    dailyMinutesGoal = dailyMinutes,
                    studyBio = bio,
                ),
            )
        }

        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null) {
            viewModelScope.launch {
                val res = dataGateway.updateProfile(
                    account = account,
                    name = safeName,
                    email = safeEmail,
                    targetExamId = targetExamId,
                    dailyQuestions = dailyQuestions,
                    dailyMinutes = dailyMinutes,
                    bio = bio,
                    language = _uiState.value.language,
                )
                if (res.isSuccess) {
                    showToast("Student profile saved to cloud")
                } else {
                    showToast(res.exceptionOrNull()?.message ?: "Could not save profile")
                }
            }
        } else {
            showToast("Student profile saved locally")
        }
    }

    fun updateNotifications(transform: (NotificationPreferences) -> NotificationPreferences) {
        val next = transform(_uiState.value.notifications)
        _uiState.update { it.copy(notifications = next) }
        viewModelScope.launch {
            sessionPreferences?.setNotifications(next)
        }
    }

    fun toggleDashboardMission(missionId: String) {
        _uiState.update { state ->
            val updated = state.completedMissionIds.toMutableSet()
            if (!updated.add(missionId)) updated.remove(missionId)
            state.copy(completedMissionIds = updated)
        }
    }

    // --- Real PYQ Paper Import, Deduplication & Verification (Phase 4B) ---
    fun importQuestionPaper(context: Context, uri: Uri, fileName: String) {
        if (_uiState.value.isPyqImporting) return
        val repo = pyqImportRepository
        if (repo == null) {
            _uiState.update { it.copy(pyqImportError = "PYQ import service unavailable in standalone test mode.") }
            return
        }

        _uiState.update {
            it.copy(
                uploadedPaperName = fileName,
                isPyqImporting = true,
                pyqImportError = null,
                pyqImportSummary = null,
            )
        }

        val targetExamId = _uiState.value.profile.targetExamId
        val account = _uiState.value.authenticatedAccount
        val existingBank = _uiState.value.allPyqQuestions

        viewModelScope.launch {
            try {
                val outcome = repo.importFromUri(
                    context = context,
                    uri = uri,
                    fileName = fileName,
                    targetExamId = targetExamId,
                    existingQuestions = existingBank,
                    useBackendProxy = account?.provider == AuthProviderKind.BACKEND_REST,
                )
                applyImportOutcome(fileName, outcome, account)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isPyqImporting = false,
                        pyqImportError = e.message ?: "Failed to extract questions from $fileName.",
                    )
                }
            }
        }
    }

    fun importRawTextPaper(rawText: String, fileName: String, examId: String = _uiState.value.profile.targetExamId) {
        val parsed = PyqImportRepository.parseStructuredQuestionsFromText(rawText, examId, fileName)
        if (parsed.isEmpty()) {
            _uiState.update {
                it.copy(
                    uploadedPaperName = fileName,
                    isPyqImporting = false,
                    pyqImportError = "No structured MCQs found in $fileName.",
                )
            }
            return
        }
        val (uniqueNew, dupCount) = PyqImportRepository.deduplicateQuestions(parsed, _uiState.value.allPyqQuestions)
        val outcome = PyqImportOutcome(
            importedQuestions = uniqueNew,
            duplicateCount = dupCount,
            skippedCount = 0,
            extractionMethod = "Structured Text Parser",
        )
        applyImportOutcome(fileName, outcome, _uiState.value.authenticatedAccount)
    }

    private fun applyImportOutcome(
        fileName: String,
        outcome: PyqImportOutcome,
        account: AuthenticatedAccount?,
    ) {
        val dupSuffix = if (outcome.duplicateCount > 0) " · ${outcome.duplicateCount} duplicates skipped" else ""
        val summary = if (outcome.importedQuestions.isEmpty()) {
            "All extracted questions from $fileName already exist in your bank (${outcome.duplicateCount} duplicates skipped)."
        } else {
            "Imported ${outcome.importedQuestions.size} questions via ${outcome.extractionMethod}$dupSuffix."
        }

        _uiState.update { state ->
            val updatedImported = deduplicateBank(outcome.importedQuestions, state.importedPyqs)
            val combined = deduplicateBank(updatedImported, ExamCatalogData.starterQuestions)
            state.copy(
                uploadedPaperName = fileName,
                isPyqImporting = false,
                pyqImportError = null,
                pyqImportSummary = summary,
                importedPyqs = updatedImported,
                allPyqQuestions = combined,
                dynamicPyqTrends = ExamCatalogData.computeTopicTrends(combined),
            )
        }

        if (account != null && dataGateway != null && outcome.importedQuestions.isNotEmpty()) {
            viewModelScope.launch {
                val res = dataGateway.saveImportedPyqs(account, outcome.importedQuestions)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Imported locally; cloud sync pending")
                } else {
                    showToast("Saved ${outcome.importedQuestions.size} imported questions")
                }
            }
        } else {
            showToast(summary)
        }
    }

    fun verifyPyqQuestionBadge(questionId: String, badge: QuestionVerificationBadge) {
        val isImported = _uiState.value.importedPyqs.any { it.id == questionId }
        _uiState.update { state ->
            val updatedImported = state.importedPyqs.map { q ->
                if (q.id == questionId) q.copy(badge = badge) else q
            }
            val updatedAll = state.allPyqQuestions.map { q ->
                if (q.id == questionId) q.copy(badge = badge) else q
            }
            state.copy(
                importedPyqs = updatedImported,
                allPyqQuestions = updatedAll,
                dynamicPyqTrends = ExamCatalogData.computeTopicTrends(updatedAll),
            )
        }

        val account = _uiState.value.authenticatedAccount
        if (isImported && account != null && dataGateway != null) {
            viewModelScope.launch {
                val res = dataGateway.updateImportedPyqBadge(account, questionId, badge)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Updated locally; cloud badge sync failed")
                }
            }
        }
        showToast("Status updated to ${badge.label}")
    }

    fun clearUploadedPaper() {
        _uiState.update {
            it.copy(
                uploadedPaperName = null,
                pyqImportSummary = null,
                pyqImportError = null,
            )
        }
    }

    // --- Real AI Teacher Chat + Smart Retry + Offline Fallback Mode ---
    fun sendTeacherMessage(rawText: String, forceError: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isTeacherLoading) return

        val historyBefore = _uiState.value.chatMessages
        val userMsg = ChatMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = text,
            timestamp = "Just now",
        )
        _uiState.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg,
                isTeacherLoading = true,
                teacherFailure = null,
                teacherError = null,
                lastFailedPrompt = null,
            )
        }

        if (forceError) {
            val failure = AiTeacherFailure(
                category = AiErrorCategory.RATE_LIMITED_429,
                studentMessage = "Live AI is handling high traffic right now. Wait briefly to retry or continue immediately in Offline Teacher mode.",
                retryAfterSeconds = 0,
                canAutoRetry = true,
                suggestFallback = true,
            )
            _uiState.update {
                it.copy(
                    isTeacherLoading = false,
                    teacherFailure = failure,
                    teacherError = failure.studentMessage,
                    lastFailedPrompt = text,
                )
            }
            return
        }

        val lang = _uiState.value.language
        if (_uiState.value.isFallbackTeacherMode) {
            val fallbackMsg = OfflineTeacherEngine.generateFallbackMessage(
                prompt = text,
                language = lang,
                targetExamId = _uiState.value.profile.targetExamId,
                questionBank = _uiState.value.allPyqQuestions,
            )
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + fallbackMsg,
                    isTeacherLoading = false,
                    teacherFailure = null,
                    teacherError = null,
                    lastFailedPrompt = null,
                )
            }
            return
        }

        if (_uiState.value.isAuthenticatedDemo) {
            aiTeacherJob?.cancel()
            aiTeacherJob = viewModelScope.launch {
                val (tag, reply) = PrototypeMockData.simulatedTeacherReply(text, lang)
                val botMsg = ChatMessage(
                    id = "a_${System.currentTimeMillis()}",
                    isUser = false,
                    text = reply,
                    timestamp = "Preview",
                    tag = tag,
                )
                _uiState.update {
                    it.copy(
                        chatMessages = it.chatMessages + botMsg,
                        isTeacherLoading = false,
                        teacherFailure = null,
                        teacherError = null,
                    )
                }
            }
            return
        }

        val cooldown = _uiState.value.retryCooldownSeconds
        if (cooldown > 0) {
            val failure = AiTeacherFailure(
                category = AiErrorCategory.RATE_LIMITED_429,
                studentMessage = "Please wait ${cooldown}s before sending another Live AI question, or switch to Offline Teacher mode now.",
                retryAfterSeconds = cooldown,
                canAutoRetry = false,
                suggestFallback = true,
            )
            _uiState.update {
                it.copy(
                    isTeacherLoading = false,
                    teacherFailure = failure,
                    teacherError = failure.studentMessage,
                    lastFailedPrompt = text,
                )
            }
            return
        }

        if (dataGateway != null && !dataGateway.isNetworkConnected()) {
            val notice = buildInternetSearchFailureNotice(lang)
            val failure = AiErrorCategory.NETWORK_UNAVAILABLE.let { cat ->
                com.example.model.AiTeacherFailure(
                    category = cat,
                    studentMessage = notice,
                    canAutoRetry = false,
                    suggestFallback = true,
                )
            }
            val fallbackMsg = OfflineTeacherEngine.generateFallbackMessage(
                prompt = text,
                language = lang,
                targetExamId = _uiState.value.profile.targetExamId,
                questionBank = _uiState.value.allPyqQuestions,
            )
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + fallbackMsg,
                    isTeacherLoading = false,
                    aiTeacherStatus = AiTeacherStatus.FALLBACK_OFFLINE,
                    teacherFailure = failure,
                    teacherError = notice,
                    lastFailedPrompt = text,
                )
            }
            return
        }

        executeLiveAiTurn(prompt = text, userMessage = userMsg, priorHistory = historyBefore)
    }

    fun retryLastTeacherMessage() {
        val prompt = _uiState.value.lastFailedPrompt ?: return
        if (_uiState.value.isTeacherLoading || _uiState.value.retryCooldownSeconds > 0) return

        if (_uiState.value.isFallbackTeacherMode) {
            val fallbackMsg = OfflineTeacherEngine.generateFallbackMessage(
                prompt = prompt,
                language = _uiState.value.language,
                targetExamId = _uiState.value.profile.targetExamId,
                questionBank = _uiState.value.allPyqQuestions,
            )
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + fallbackMsg,
                    isTeacherLoading = false,
                    teacherFailure = null,
                    teacherError = null,
                    lastFailedPrompt = null,
                )
            }
            return
        }

        if (_uiState.value.isAuthenticatedDemo) {
            val lang = _uiState.value.language
            val (tag, reply) = PrototypeMockData.simulatedTeacherReply(prompt, lang)
            val botMsg = ChatMessage(
                id = "a_${System.currentTimeMillis()}",
                isUser = false,
                text = reply,
                timestamp = "Preview",
                tag = tag,
            )
            _uiState.update {
                it.copy(
                    chatMessages = it.chatMessages + botMsg,
                    isTeacherLoading = false,
                    teacherFailure = null,
                    teacherError = null,
                    lastFailedPrompt = null,
                )
            }
            return
        }

        val currentMessages = _uiState.value.chatMessages
        val existingUser = currentMessages.lastOrNull { it.isUser && it.text == prompt }
            ?: ChatMessage(
                id = "u_${System.currentTimeMillis()}",
                isUser = true,
                text = prompt,
                timestamp = "Just now",
            )
        val priorHistory = currentMessages.filterNot { it.id == existingUser.id || (it.isFallback && it.text.isNotBlank() && currentMessages.lastOrNull() == it) }
        _uiState.update {
            it.copy(
                isTeacherLoading = true,
                teacherFailure = null,
                teacherError = null,
                lastFailedPrompt = null,
            )
        }
        executeLiveAiTurn(prompt = prompt, userMessage = existingUser, priorHistory = priorHistory)
    }

    fun enableOfflineTeacherFallback(autoAnswerLastPrompt: Boolean = true) {
        aiTeacherJob?.cancel()
        cooldownJob?.cancel()
        val stateBefore = _uiState.value
        val pendingPrompt = stateBefore.lastFailedPrompt
            ?: stateBefore.chatMessages.lastOrNull { it.isUser }?.text

        val alreadyHasFallbackForPrompt = stateBefore.chatMessages.lastOrNull()?.isFallback == true &&
            !stateBefore.lastFailedPrompt.isNullOrBlank() &&
            stateBefore.lastFailedPrompt == pendingPrompt

        val fallbackReply = if (autoAnswerLastPrompt && !pendingPrompt.isNullOrBlank() && !alreadyHasFallbackForPrompt) {
            OfflineTeacherEngine.generateFallbackMessage(
                prompt = pendingPrompt,
                language = stateBefore.language,
                targetExamId = stateBefore.profile.targetExamId,
                questionBank = stateBefore.allPyqQuestions,
            )
        } else {
            null
        }

        _uiState.update { state ->
            state.copy(
                isFallbackTeacherMode = true,
                aiTeacherStatus = AiTeacherStatus.FALLBACK_OFFLINE,
                isTeacherLoading = false,
                teacherFailure = null,
                teacherError = null,
                retryCooldownSeconds = 0,
                lastFailedPrompt = null,
                chatMessages = if (fallbackReply != null) state.chatMessages + fallbackReply else state.chatMessages,
            )
        }
        showToast(
            if (stateBefore.language == AppLanguage.TAMIL) {
                "ஆஃப்லைன் ஆசிரியர் பயன்முறை இயக்கப்பட்டது"
            } else {
                "Offline Teacher mode active"
            },
        )
    }

    fun switchBackToLiveAi() {
        _uiState.update { state ->
            state.copy(
                isFallbackTeacherMode = false,
                aiTeacherStatus = computeAiStatus(state.authenticatedAccount, state.isAuthenticatedDemo, isFallback = false),
                teacherFailure = null,
                teacherError = null,
            )
        }
    }

    private fun buildInternetSearchFailureNotice(language: AppLanguage): String =
        if (language == AppLanguage.TAMIL) {
            "இணைய இணைப்பு இல்லாததால் Google தேடல் மற்றும் Live AI தோல்வியடைந்தது. கீழே ஆஃப்லைன் ஆசிரியர் விளக்கம் வழங்கப்பட்டுள்ளது (போலி இணைப்புகள் எதுவும் சேர்க்கப்படவில்லை). இணையம் வந்தவுடன் Retry Live AI தட்டவும்."
        } else {
            "Internet search failed because no active network connection was available. Switched below to Offline Teacher fallback (no web links fabricated). Tap Retry Live AI once connected."
        }

    private fun startRetryCooldown(seconds: Int) {
        cooldownJob?.cancel()
        if (seconds <= 0) {
            _uiState.update { it.copy(retryCooldownSeconds = 0) }
            return
        }
        _uiState.update { it.copy(retryCooldownSeconds = seconds) }
        cooldownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _uiState.update { state ->
                    if (state.isFallbackTeacherMode) state.copy(retryCooldownSeconds = 0)
                    else state.copy(retryCooldownSeconds = remaining.coerceAtLeast(0))
                }
            }
        }
    }

    private fun executeLiveAiTurn(
        prompt: String,
        userMessage: ChatMessage,
        priorHistory: List<ChatMessage>,
    ) {
        val repo = aiTeacherRepository
        if (repo == null) {
            val failure = AiTeacherFailure(
                category = AiErrorCategory.SERVER_NOT_CONFIGURED,
                studentMessage = "Live AI is not configured on this build. Switch to Offline Teacher mode to continue studying.",
                canAutoRetry = false,
                suggestFallback = true,
            )
            _uiState.update {
                it.copy(
                    isTeacherLoading = false,
                    aiTeacherStatus = AiTeacherStatus.UNAVAILABLE,
                    teacherFailure = failure,
                    teacherError = failure.studentMessage,
                    lastFailedPrompt = prompt,
                )
            }
            return
        }

        val account = _uiState.value.authenticatedAccount
        val lang = _uiState.value.language
        val targetExamId = _uiState.value.profile.targetExamId
        val targetExamName = ExamCatalogData.examCategories.find { it.id == targetExamId }?.name ?: targetExamId.uppercase()
        val useBackendProxy = account?.provider == AuthProviderKind.BACKEND_REST && authRepository?.isBackendRestConfigured == true
        val botId = "a_${System.currentTimeMillis()}"

        aiTeacherJob?.cancel()
        aiTeacherJob = viewModelScope.launch {
            var finalBotMessage: ChatMessage? = null
            try {
                repo.streamReply(
                    prompt = prompt,
                    history = priorHistory,
                    language = lang,
                    targetExamName = targetExamName,
                    useBackendProxy = useBackendProxy,
                ).collect { event ->
                    when (event) {
                        is AiStreamEvent.Chunk -> {
                            val streamingMsg = ChatMessage(
                                id = botId,
                                isUser = false,
                                text = event.accumulatedText,
                                timestamp = "Streaming...",
                                tag = event.tag,
                                citations = event.citations,
                                searchQueries = event.searchQueries,
                                webSearchUsed = event.webSearchUsed,
                            )
                            _uiState.update { state ->
                                val withoutPlaceholder = state.chatMessages.filterNot { it.id == botId }
                                state.copy(
                                    chatMessages = withoutPlaceholder + streamingMsg,
                                    isTeacherLoading = false,
                                    teacherFailure = null,
                                    teacherError = null,
                                )
                            }
                        }
                        is AiStreamEvent.Done -> {
                            val doneMsg = ChatMessage(
                                id = botId,
                                isUser = false,
                                text = event.text,
                                timestamp = "Just now",
                                tag = event.tag,
                                citations = event.citations,
                                searchQueries = event.searchQueries,
                                webSearchUsed = event.webSearchUsed,
                                searchEntryPointHtml = event.searchEntryPointHtml,
                            )
                            finalBotMessage = doneMsg
                            _uiState.update { state ->
                                val withoutPlaceholder = state.chatMessages.filterNot { it.id == botId }
                                state.copy(
                                    chatMessages = withoutPlaceholder + doneMsg,
                                    isTeacherLoading = false,
                                    aiTeacherStatus = computeAiStatus(account, isDemo = false, isFallback = false),
                                    teacherFailure = null,
                                    teacherError = null,
                                    retryCooldownSeconds = 0,
                                    lastFailedPrompt = null,
                                )
                            }
                        }
                    }
                }

                val completedMsg = finalBotMessage
                if (completedMsg != null && account != null && dataGateway != null) {
                    dataGateway.saveAiMessageTurn(
                        account = account,
                        userMessage = userMessage,
                        assistantMessage = completedMsg,
                        language = lang,
                        targetExamId = targetExamId,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = (e as? AiTeacherException)?.failure ?: AiTeacherFailure(
                    category = AiErrorCategory.UNKNOWN,
                    studentMessage = "Live AI is temporarily unreachable. Tap Retry or continue with Offline Teacher mode.",
                    canAutoRetry = false,
                    suggestFallback = true,
                )
                if (failure.retryAfterSeconds > 0) {
                    startRetryCooldown(failure.retryAfterSeconds)
                }
                if (failure.category == AiErrorCategory.NETWORK_UNAVAILABLE) {
                    val notice = buildInternetSearchFailureNotice(lang)
                    val fallbackMsg = OfflineTeacherEngine.generateFallbackMessage(
                        prompt = prompt,
                        language = lang,
                        targetExamId = targetExamId,
                        questionBank = _uiState.value.allPyqQuestions,
                    )
                    _uiState.update { state ->
                        val cleaned = state.chatMessages.filterNot { it.id == botId && it.text.isBlank() }
                        state.copy(
                            chatMessages = cleaned + fallbackMsg,
                            isTeacherLoading = false,
                            aiTeacherStatus = AiTeacherStatus.FALLBACK_OFFLINE,
                            teacherFailure = failure.copy(studentMessage = notice),
                            teacherError = notice,
                            lastFailedPrompt = prompt,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        val cleaned = state.chatMessages.filterNot { it.id == botId && it.text.isBlank() }
                        state.copy(
                            chatMessages = cleaned,
                            isTeacherLoading = false,
                            aiTeacherStatus = AiTeacherStatus.UNAVAILABLE,
                            teacherFailure = failure,
                            teacherError = failure.studentMessage,
                            lastFailedPrompt = prompt,
                        )
                    }
                }
            }
        }
    }

    fun clearTeacherChat() {
        aiTeacherJob?.cancel()
        cooldownJob?.cancel()
        _uiState.update {
            it.copy(
                chatMessages = emptyList(),
                isTeacherLoading = false,
                teacherFailure = null,
                teacherError = null,
                retryCooldownSeconds = 0,
                lastFailedPrompt = null,
            )
        }
        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null) {
            viewModelScope.launch {
                dataGateway.clearAiMessages(account)
            }
        }
        showToast("Started a fresh AI Teacher session")
    }

    // --- Test Runner (Daily Training, Weekly Tests, Monthly Mocks & Verified PYQ Practice) ---
    fun startDailyTraining(questionCount: Int, timedMode: Boolean, subjectFilter: String) {
        val targetExamId = _uiState.value.profile.targetExamId
        val (questions, poolNote) = buildUniqueQuestionPool(
            requestedCount = questionCount,
            preferredExamId = targetExamId,
            subjectFilter = subjectFilter,
            onlyVerified = false,
            prefix = "dt",
        )
        if (questions.isEmpty()) {
            showToast("No questions match '$subjectFilter' yet. Import a paper or choose All Subjects.")
            return
        }
        val durationSec = if (timedMode) questions.size * 60 else 0
        startSession(
            title = "Daily Training · ${questions.size} Questions",
            subtitle = if (timedMode) "Timed Sprint ($subjectFilter)" else "Untimed Focus Mode ($subjectFilter)",
            mode = QuestionSessionMode.DAILY_TRAINING,
            questions = questions,
            durationSeconds = durationSec,
            examId = targetExamId,
            poolNote = poolNote,
        )
    }

    fun startVerifiedPyqPractice(filteredQuestions: List<ExamQuestion>) {
        val verifiedOnly = filteredQuestions.filter { it.badge == QuestionVerificationBadge.VERIFIED_PYQ }
        val pool = verifiedOnly.ifEmpty { filteredQuestions }.distinctBy {
            it.contentHash.ifBlank { it.id }
        }
        if (pool.isEmpty()) {
            showToast("No questions available for practice.")
            return
        }
        val targetExamId = _uiState.value.profile.targetExamId
        val wrapped = pool.mapIndexed { idx, base -> base.copy(id = "pyq_${idx + 1}_${base.id}") }
        val poolNote = if (verifiedOnly.isEmpty()) {
            "Includes unverified/AI questions because no Verified PYQs matched the current filter."
        } else {
            null
        }
        startSession(
            title = "Verified PYQ Practice · ${wrapped.size} Qs",
            subtitle = "Curated + Imported PYQ Drill",
            mode = QuestionSessionMode.DAILY_TRAINING,
            questions = wrapped,
            durationSeconds = wrapped.size * 60,
            examId = targetExamId,
            poolNote = poolNote,
        )
    }

    fun startWeeklyTest(test: WeeklyTestItem) {
        val inferredExamId = resolveExamIdFromTitle(test.examName) ?: _uiState.value.profile.targetExamId
        val (questions, poolNote) = buildUniqueQuestionPool(
            requestedCount = test.questionCount,
            preferredExamId = inferredExamId,
            subjectFilter = "All Subjects",
            onlyVerified = false,
            prefix = "wt_${test.id}",
        )
        if (questions.isEmpty()) {
            showToast("No questions available for this test.")
            return
        }
        startSession(
            title = test.title,
            subtitle = "${test.examName} · Weekly Assessment",
            mode = QuestionSessionMode.WEEKLY_TEST,
            questions = questions,
            durationSeconds = test.durationMinutes * 60,
            examId = inferredExamId,
            poolNote = poolNote,
        )
    }

    fun startMonthlyMock(mock: MonthlyMockItem) {
        val inferredExamId = resolveExamIdFromTitle(mock.examName) ?: _uiState.value.profile.targetExamId
        val (questions, poolNote) = buildUniqueQuestionPool(
            requestedCount = mock.totalQuestions,
            preferredExamId = inferredExamId,
            subjectFilter = "All Subjects",
            onlyVerified = false,
            prefix = "mm_${mock.id}",
        )
        if (questions.isEmpty()) {
            showToast("No questions available for this mock.")
            return
        }
        startSession(
            title = mock.title,
            subtitle = "${mock.examName} · Full Mock Exam",
            mode = QuestionSessionMode.MONTHLY_MOCK,
            questions = questions,
            durationSeconds = mock.durationMinutes * 60,
            examId = inferredExamId,
            poolNote = poolNote,
        )
    }

    private fun resolveExamIdFromTitle(examName: String): String? {
        val lower = examName.lowercase()
        return ExamCatalogData.examCategories.firstOrNull { cat ->
            cat.id in lower || cat.name.lowercase() in lower
        }?.id
    }

    /**
     * Never silently repeats questions to inflate questionCount.
     * Prioritizes exam-matched + subject-matched unique items and attaches a transparent poolNote if fewer than requested.
     */
    private fun buildUniqueQuestionPool(
        requestedCount: Int,
        preferredExamId: String,
        subjectFilter: String,
        onlyVerified: Boolean,
        prefix: String,
    ): Pair<List<ExamQuestion>, String?> {
        val bank = _uiState.value.allPyqQuestions
        val badgeFiltered = if (onlyVerified) {
            bank.filter { it.badge == QuestionVerificationBadge.VERIFIED_PYQ }
        } else {
            bank
        }

        val subjectMatches = if (subjectFilter == "All Subjects") {
            badgeFiltered
        } else {
            badgeFiltered.filter { it.subject.contains(subjectFilter, ignoreCase = true) }
        }

        val examMatched = subjectMatches.filter { it.examId.equals(preferredExamId, ignoreCase = true) }
        val otherSubjectMatched = subjectMatches.filterNot { it.examId.equals(preferredExamId, ignoreCase = true) }
        val orderedUnique = (examMatched + otherSubjectMatched).distinctBy {
            it.contentHash.ifBlank { PyqImportRepository.computeContentHash(it.examId, it.questionEn) }
        }

        val selected = orderedUnique.take(requestedCount)
        val wrapped = selected.mapIndexed { idx, base ->
            base.copy(id = "${prefix}_${idx + 1}_${base.id}")
        }

        val poolNote = when {
            wrapped.size < requestedCount -> {
                val scope = if (subjectFilter == "All Subjects") "your current PYQ bank" else "'$subjectFilter'"
                "Loaded ${wrapped.size} unique questions from $scope ($requestedCount requested). Import additional PYQs in PYQ Intelligence to expand the bank."
            }
            examMatched.size < wrapped.size -> {
                val targetName = ExamCatalogData.examCategories.find { it.id == preferredExamId }?.name ?: preferredExamId.uppercase()
                "Included ${examMatched.size} $targetName questions plus ${wrapped.size - examMatched.size} cross-exam general questions to complete ${wrapped.size} unique items."
            }
            else -> null
        }
        return wrapped to poolNote
    }

    private fun startSession(
        title: String,
        subtitle: String,
        mode: QuestionSessionMode,
        questions: List<ExamQuestion>,
        durationSeconds: Int,
        examId: String,
        poolNote: String?,
    ) {
        timerJob?.cancel()
        val markingRule = ExamCatalogData.markingRuleFor(examId)
        activeSessionEndClockMs = if (durationSeconds > 0) clockMs() + durationSeconds * 1000L else 0L
        _uiState.update {
            it.copy(
                isSubmittingTest = false,
                activeTestSession = ActiveTestSession(
                    title = title,
                    subtitle = subtitle,
                    mode = mode,
                    questions = questions,
                    durationSeconds = durationSeconds,
                    remainingSeconds = durationSeconds,
                    examId = examId,
                    markingRule = markingRule,
                    poolNote = poolNote,
                    isSubmitting = false,
                ),
            )
        }
        if (durationSeconds > 0) {
            timerJob = viewModelScope.launch {
                while (true) {
                    delay(1000)
                    val current = _uiState.value.activeTestSession ?: break
                    if (current.isSubmitted || current.isSubmitting) break
                    syncActiveTestTimer()
                    val afterSync = _uiState.value.activeTestSession ?: break
                    if (afterSync.isSubmitted || afterSync.isSubmitting) break
                }
            }
        }
    }

    fun syncActiveTestTimer() {
        val current = _uiState.value.activeTestSession ?: return
        if (current.durationSeconds <= 0 || current.isSubmitted || current.isSubmitting) return
        val endClockMs = activeSessionEndClockMs
        if (endClockMs <= 0L) return

        val remainingMs = endClockMs - clockMs()
        if (remainingMs <= 0L) {
            _uiState.update { state ->
                state.activeTestSession?.let { s ->
                    state.copy(activeTestSession = s.copy(remainingSeconds = 0))
                } ?: state
            }
            submitActiveTest()
        } else {
            val updatedSec = ((remainingMs + 999L) / 1000L).toInt().coerceIn(1, current.durationSeconds)
            if (updatedSec != current.remainingSeconds) {
                _uiState.update { state ->
                    state.activeTestSession?.let { s ->
                        state.copy(activeTestSession = s.copy(remainingSeconds = updatedSec))
                    } ?: state
                }
            }
        }
    }

    fun selectAnswer(questionId: String, optionIndex: Int) {
        _uiState.update { state ->
            val session = state.activeTestSession ?: return@update state
            if (session.isSubmitted || session.isSubmitting) return@update state
            val updated = session.selectedAnswers.toMutableMap().apply { put(questionId, optionIndex) }
            state.copy(activeTestSession = session.copy(selectedAnswers = updated))
        }
    }

    fun toggleMarkForReview(questionId: String) {
        _uiState.update { state ->
            val session = state.activeTestSession ?: return@update state
            if (session.isSubmitted || session.isSubmitting) return@update state
            val updated = session.markedForReview.toMutableSet()
            if (!updated.add(questionId)) updated.remove(questionId)
            state.copy(activeTestSession = session.copy(markedForReview = updated))
        }
    }

    fun goToQuestion(index: Int) {
        _uiState.update { state ->
            val session = state.activeTestSession ?: return@update state
            val clamped = index.coerceIn(0, (session.questions.size - 1).coerceAtLeast(0))
            state.copy(activeTestSession = session.copy(currentIndex = clamped))
        }
    }

    fun submitActiveTest() {
        val session = _uiState.value.activeTestSession ?: return
        if (session.isSubmitted || session.isSubmitting || _uiState.value.isSubmittingTest) return

        timerJob?.cancel()
        activeSessionEndClockMs = 0L
        val submittedSession = session.copy(isSubmitted = true, isSubmitting = false)
        val account = _uiState.value.authenticatedAccount
        val targetExamId = session.examId.ifBlank { _uiState.value.profile.targetExamId }

        if (account != null && dataGateway != null) {
            _uiState.update {
                it.copy(
                    isSubmittingTest = true,
                    activeTestSession = submittedSession.copy(isSubmitting = true),
                )
            }
            viewModelScope.launch {
                try {
                    val res = dataGateway.persistTestResult(account, submittedSession, targetExamId)
                    if (res.isSuccess) {
                        showToast("Test evaluated & saved to your progress")
                    } else {
                        showToast(res.exceptionOrNull()?.message ?: "Evaluated locally; cloud save failed")
                    }
                } finally {
                    _uiState.update { state ->
                        state.copy(
                            isSubmittingTest = false,
                            activeTestSession = state.activeTestSession?.copy(isSubmitting = false),
                        )
                    }
                }
            }
        } else {
            _uiState.update { it.copy(activeTestSession = submittedSession, isSubmittingTest = false) }
            val wrongEntries = submittedSession.questions.mapNotNull { q ->
                val picked = submittedSession.selectedAnswers[q.id]
                if (picked != null && picked != q.correctIndex) {
                    MistakeEntry(
                        id = "m_${q.id}",
                        question = q,
                        lastWrongIndex = picked,
                        errorCount = 1,
                        mistakeReason = "Missed in ${submittedSession.title}",
                        lastAttempted = "Just now",
                    )
                } else null
            }
            if (wrongEntries.isNotEmpty()) {
                _uiState.update { state ->
                    val existingIds = state.mistakes.map { it.id }.toSet()
                    val newItems = wrongEntries.filter { it.id !in existingIds }
                    state.copy(mistakes = newItems + state.mistakes)
                }
            }
            showToast("Test evaluated — review explanations below")
        }
    }

    fun clearTestSession() {
        timerJob?.cancel()
        activeSessionEndClockMs = 0L
        _uiState.update { it.copy(activeTestSession = null, isSubmittingTest = false) }
    }

    // --- Mistake Book ---
    fun retryMistakeResult(mistakeId: String, selectedOption: Int) {
        val entry = _uiState.value.mistakes.find { it.id == mistakeId } ?: return
        val resolvedNow = selectedOption == entry.question.correctIndex

        _uiState.update { state ->
            val updated = state.mistakes.map { item ->
                if (item.id != mistakeId) item
                else if (resolvedNow) {
                    item.copy(isResolved = true, lastAttempted = "Just now")
                } else {
                    item.copy(
                        lastWrongIndex = selectedOption,
                        errorCount = item.errorCount + 1,
                        lastAttempted = "Just now",
                        isResolved = false,
                    )
                }
            }
            state.copy(mistakes = updated)
        }

        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null) {
            viewModelScope.launch {
                val res = dataGateway.retryMistake(account, entry, selectedOption)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Could not sync mistake retry")
                }
            }
        }

        showToast(
            if (resolvedNow) "Correct! Marked as resolved in Mistake Book"
            else "Incorrect again — review the explanation card",
        )
    }

    // --- Smart Revision ---
    fun rateFlashcard(cardId: String, rating: ConfidenceRating) {
        val targetCard = _uiState.value.flashcards.find { it.id == cardId }
        _uiState.update { state ->
            val updated = state.flashcards.map { card ->
                if (card.id == cardId) {
                    val nextBucket = when (rating) {
                        ConfidenceRating.AGAIN -> RevisionBucket.OVERDUE
                        ConfidenceRating.HARD -> RevisionBucket.DUE_TODAY
                        ConfidenceRating.GOOD, ConfidenceRating.EASY -> RevisionBucket.UPCOMING
                    }
                    card.copy(lastRating = rating, bucket = nextBucket)
                } else card
            }
            state.copy(flashcards = updated)
        }

        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null && targetCard != null) {
            viewModelScope.launch {
                val res = dataGateway.rateRevisionCard(account, targetCard, rating)
                if (res.isFailure) {
                    showToast(res.exceptionOrNull()?.message ?: "Could not save confidence rating")
                }
            }
        }
    }

    fun addQuestionToRevision(question: ExamQuestion) {
        val alreadyExists = _uiState.value.flashcards.any { it.prompt == question.questionEn }
        if (alreadyExists) {
            showToast("Already saved in Smart Revision deck")
            return
        }

        val account = _uiState.value.authenticatedAccount
        if (account != null && dataGateway != null) {
            viewModelScope.launch {
                val res = dataGateway.addRevisionCard(account, question)
                if (res.isSuccess) {
                    showToast("Saved to Smart Revision (Due Today)")
                } else {
                    showToast(res.exceptionOrNull()?.message ?: "Could not save revision card")
                }
            }
            return
        }

        val newCard = RevisionFlashcard(
            id = "fc_${System.currentTimeMillis()}",
            subject = question.subject,
            topic = question.topic,
            examTag = question.examId.uppercase(),
            bucket = RevisionBucket.DUE_TODAY,
            prompt = question.questionEn,
            answer = question.options.getOrElse(question.correctIndex) { "" },
            memoryTip = question.explanation,
        )
        _uiState.update { it.copy(flashcards = listOf(newCard) + it.flashcards) }
        showToast("Added to Smart Revision (Due Today)")
    }
}

class ExamnexViewModelFactory(
    private val authRepository: AuthRepository,
    private val dataGateway: ExamnexDataGateway,
    private val sessionPreferences: SessionPreferences,
    private val aiTeacherRepository: AiTeacherRepository,
    private val pyqImportRepository: PyqImportRepository,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ExamnexViewModel::class.java)) {
            return ExamnexViewModel(
                authRepository = authRepository,
                dataGateway = dataGateway,
                sessionPreferences = sessionPreferences,
                aiTeacherRepository = aiTeacherRepository,
                pyqImportRepository = pyqImportRepository,
                clockMs = clockMs,
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
