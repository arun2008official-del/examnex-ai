package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.SessionPreferences
import com.example.data.remote.ExamnexNetworkModule
import com.example.data.repository.AiTeacherRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.CloudExamnexGateway
import com.example.data.repository.PyqImportRepository
import com.example.ui.components.ExamnexBottomNavigationBar
import com.example.ui.components.ExamnexMoreBottomSheet
import com.example.ui.components.ExamnexSplashOverlay
import com.example.ui.components.ExamnexToastOverlay
import com.example.ui.components.NavRoutes
import com.example.ui.components.rememberPrefersReducedMotion
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.AiTeacherScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthMode
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DailyTrainingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExamSelectionScreen
import com.example.ui.screens.LandingScreen
import com.example.ui.screens.MistakeBookScreen
import com.example.ui.screens.MonthlyMocksScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.PyqIntelligenceScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartRevisionScreen
import com.example.ui.screens.WeeklyTestsScreen
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexViewModel
import com.example.viewmodel.ExamnexViewModelFactory
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val appCtx = applicationContext
        val sessionPreferences = SessionPreferences(appCtx)
        val apiService = ExamnexNetworkModule.createApiService(
            baseUrl = BuildConfig.EXAMNEX_API_BASE_URL,
            tokenProvider = { sessionPreferences.getCachedRestToken() },
        )
        val firestoreDb = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
        val authRepository = AuthRepository(
            appContext = appCtx,
            sessionPreferences = sessionPreferences,
            apiService = apiService,
        )
        val dataGateway = CloudExamnexGateway(
            context = appCtx,
            firestore = firestoreDb,
            apiService = apiService,
            sessionPreferences = sessionPreferences,
        )
        val aiTeacherRepository = AiTeacherRepository(apiService = apiService)
        val pyqImportRepository = PyqImportRepository(apiService = apiService)
        val viewModelFactory = ExamnexViewModelFactory(
            authRepository = authRepository,
            dataGateway = dataGateway,
            sessionPreferences = sessionPreferences,
            aiTeacherRepository = aiTeacherRepository,
            pyqImportRepository = pyqImportRepository,
            clockMs = { android.os.SystemClock.elapsedRealtime() },
        )

        setContent {
            val viewModel: ExamnexViewModel = viewModel(factory = viewModelFactory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                viewModel.attemptAutoSignInOnLaunch(this@MainActivity)
            }

            ExamnexTheme(darkTheme = uiState.isDarkTheme) {
                ExamnexAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun ExamnexAppRoot(viewModel: ExamnexViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activityContext = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val prefersReducedMotion = rememberPrefersReducedMotion()
    var showSplashOverlay by rememberSaveable { mutableStateOf(!prefersReducedMotion) }
    var navigateToLoginOnGuest by rememberSaveable { mutableStateOf(false) }
    val sessionScopeKey = uiState.authenticatedAccount?.uid
        ?: if (uiState.isAuthenticatedDemo) "demo_preview" else "guest"

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncActiveTestTimer()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        key(sessionScopeKey) {
            val navController = rememberNavController()
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            var showMoreSheet by remember { mutableStateOf(false) }

            val hideBottomNav = currentRoute == null ||
                currentRoute == NavRoutes.LANDING ||
                currentRoute == NavRoutes.AUTH_LOGIN ||
                currentRoute == NavRoutes.AUTH_REGISTER ||
                currentRoute == NavRoutes.AUTH_FORGOT ||
                uiState.activeTestSession != null ||
                isImeVisible

            fun navigateToWorkspaceRoute(route: String) {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }

            fun navigateMainTab(route: String) {
                navController.navigate(route) {
                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            LaunchedEffect(sessionScopeKey, navigateToLoginOnGuest) {
                if (sessionScopeKey == "guest" && navigateToLoginOnGuest) {
                    navigateToLoginOnGuest = false
                    navController.navigate(NavRoutes.AUTH_LOGIN) {
                        launchSingleTop = true
                    }
                }
            }

            LaunchedEffect(uiState.authenticatedAccount?.uid) {
                if (uiState.authenticatedAccount != null &&
                    (currentRoute == NavRoutes.AUTH_LOGIN ||
                        currentRoute == NavRoutes.AUTH_REGISTER ||
                        currentRoute == NavRoutes.AUTH_FORGOT)
                ) {
                    navController.navigate(NavRoutes.HOME) {
                        popUpTo(NavRoutes.LANDING) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 760.dp

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = if (uiState.authenticatedAccount != null) NavRoutes.HOME else NavRoutes.LANDING,
                        modifier = Modifier.fillMaxSize(),
                        enterTransition = {
                            if (prefersReducedMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 20 }
                            }
                        },
                        exitTransition = {
                            if (prefersReducedMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(150, easing = FastOutSlowInEasing))
                            }
                        },
                        popEnterTransition = {
                            if (prefersReducedMotion) {
                                EnterTransition.None
                            } else {
                                fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 24 }
                            }
                        },
                        popExitTransition = {
                            if (prefersReducedMotion) {
                                ExitTransition.None
                            } else {
                                fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                    slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { it / 24 }
                            }
                        },
                    ) {
                        // A. Landing Page
                        composable(NavRoutes.LANDING) {
                            val hasSession = uiState.isRealAuthenticatedUser || uiState.isAuthenticatedDemo
                            LandingScreen(
                                isAuthenticated = hasSession,
                                onStartLearning = {
                                    if (hasSession) {
                                        navController.navigate(NavRoutes.HOME) {
                                            popUpTo(NavRoutes.LANDING) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    } else {
                                        navigateToWorkspaceRoute(NavRoutes.AUTH_LOGIN)
                                    }
                                },
                                onExploreExams = { navigateToWorkspaceRoute(NavRoutes.EXAMS) },
                                onNavigateLogin = {
                                    if (hasSession) {
                                        navigateMainTab(NavRoutes.HOME)
                                    } else {
                                        navigateToWorkspaceRoute(NavRoutes.AUTH_LOGIN)
                                    }
                                },
                                onNavigateRegister = { navigateToWorkspaceRoute(NavRoutes.AUTH_REGISTER) },
                                onOpenModule = { route -> navigateToWorkspaceRoute(route) },
                            )
                        }

                        // B. Authentication Screens
                        val authNavigateHome: () -> Unit = {
                            navController.navigate(NavRoutes.HOME) {
                                popUpTo(NavRoutes.LANDING) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                        val authSwitchMode: (AuthMode) -> Unit = { mode ->
                            viewModel.clearAuthFeedback()
                            val target = when (mode) {
                                AuthMode.LOGIN -> NavRoutes.AUTH_LOGIN
                                AuthMode.REGISTER -> NavRoutes.AUTH_REGISTER
                                AuthMode.FORGOT_PASSWORD -> NavRoutes.AUTH_FORGOT
                            }
                            navController.navigate(target) { launchSingleTop = true }
                        }

                        composable(NavRoutes.AUTH_LOGIN) {
                            AuthScreen(
                                initialMode = AuthMode.LOGIN,
                                uiState = uiState,
                                onBackToLanding = { navController.popBackStack() },
                                onGoogleSignIn = { viewModel.signInWithGoogle(activityContext, authNavigateHome) },
                                onEmailLogin = { email, password -> viewModel.loginWithEmail(email, password, authNavigateHome) },
                                onEmailRegister = { name, email, password -> viewModel.registerWithEmail(name, email, password, authNavigateHome) },
                                onForgotPassword = viewModel::requestPasswordReset,
                                onConfirmPasswordReset = { token, newPass, onDone ->
                                    viewModel.confirmPasswordReset(token, newPass, onDone)
                                },
                                onEnterDemoWorkspace = {
                                    viewModel.enterDemoWorkspace()
                                    authNavigateHome()
                                },
                                onSwitchMode = authSwitchMode,
                            )
                        }
                        composable(NavRoutes.AUTH_REGISTER) {
                            AuthScreen(
                                initialMode = AuthMode.REGISTER,
                                uiState = uiState,
                                onBackToLanding = { navController.popBackStack() },
                                onGoogleSignIn = { viewModel.signInWithGoogle(activityContext, authNavigateHome) },
                                onEmailLogin = { email, password -> viewModel.loginWithEmail(email, password, authNavigateHome) },
                                onEmailRegister = { name, email, password -> viewModel.registerWithEmail(name, email, password, authNavigateHome) },
                                onForgotPassword = viewModel::requestPasswordReset,
                                onConfirmPasswordReset = { token, newPass, onDone ->
                                    viewModel.confirmPasswordReset(token, newPass, onDone)
                                },
                                onEnterDemoWorkspace = {
                                    viewModel.enterDemoWorkspace()
                                    authNavigateHome()
                                },
                                onSwitchMode = authSwitchMode,
                            )
                        }
                        composable(NavRoutes.AUTH_FORGOT) {
                            AuthScreen(
                                initialMode = AuthMode.FORGOT_PASSWORD,
                                uiState = uiState,
                                onBackToLanding = { navController.popBackStack() },
                                onGoogleSignIn = { viewModel.signInWithGoogle(activityContext, authNavigateHome) },
                                onEmailLogin = { email, password -> viewModel.loginWithEmail(email, password, authNavigateHome) },
                                onEmailRegister = { name, email, password -> viewModel.registerWithEmail(name, email, password, authNavigateHome) },
                                onForgotPassword = viewModel::requestPasswordReset,
                                onConfirmPasswordReset = { token, newPass, onDone ->
                                    viewModel.confirmPasswordReset(token, newPass, onDone)
                                },
                                onEnterDemoWorkspace = {
                                    viewModel.enterDemoWorkspace()
                                    authNavigateHome()
                                },
                                onSwitchMode = authSwitchMode,
                            )
                        }

                        // C. Student Dashboard
                        composable(NavRoutes.HOME) {
                            DashboardScreen(
                                uiState = uiState,
                                onToggleMission = viewModel::toggleDashboardMission,
                                onRetrySync = viewModel::retryWorkspaceSync,
                                onNavigateRoute = ::navigateToWorkspaceRoute,
                            )
                        }

                        // D. Exam Selection
                        composable(NavRoutes.EXAMS) {
                            ExamSelectionScreen(
                                activeExamId = uiState.profile.targetExamId,
                                onSelectExamAndStart = { examId ->
                                    viewModel.selectTargetExam(examId)
                                    navigateMainTab(NavRoutes.HOME)
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // E. AI Teacher
                        composable(NavRoutes.TEACHER) {
                            AiTeacherScreen(
                                uiState = uiState,
                                onSwitchLanguage = viewModel::setLanguage,
                                onSendMessage = viewModel::sendTeacherMessage,
                                onRetryError = viewModel::retryLastTeacherMessage,
                                onUseOfflineFallback = { viewModel.enableOfflineTeacherFallback(autoAnswerLastPrompt = true) },
                                onSwitchToLiveAi = viewModel::switchBackToLiveAi,
                                onClearChat = viewModel::clearTeacherChat,
                            )
                        }

                        // F. PYQ Intelligence
                        composable(NavRoutes.PYQ) {
                            PyqIntelligenceScreen(
                                uiState = uiState,
                                onImportPaper = { uri, name ->
                                    viewModel.importQuestionPaper(activityContext, uri, name)
                                },
                                onClearUploadedPaper = viewModel::clearUploadedPaper,
                                onUpdateBadge = viewModel::verifyPyqQuestionBadge,
                                onPracticeVerified = { questions ->
                                    viewModel.startVerifiedPyqPractice(questions)
                                    navigateMainTab(NavRoutes.DAILY)
                                },
                                onAddToRevision = viewModel::addQuestionToRevision,
                                onAskTeacher = { navigateMainTab(NavRoutes.TEACHER) },
                            )
                        }

                        // G. Daily Training
                        composable(NavRoutes.DAILY) {
                            DailyTrainingScreen(
                                uiState = uiState,
                                onStartDaily = viewModel::startDailyTraining,
                                onSelectAnswer = viewModel::selectAnswer,
                                onToggleMarkForReview = viewModel::toggleMarkForReview,
                                onGoToQuestion = viewModel::goToQuestion,
                                onSubmitTest = viewModel::submitActiveTest,
                                onExitSession = viewModel::clearTestSession,
                            )
                        }

                        // H. Weekly Tests
                        composable(NavRoutes.WEEKLY_TESTS) {
                            WeeklyTestsScreen(
                                uiState = uiState,
                                onStartWeeklyTest = viewModel::startWeeklyTest,
                                onSelectAnswer = viewModel::selectAnswer,
                                onToggleMarkForReview = viewModel::toggleMarkForReview,
                                onGoToQuestion = viewModel::goToQuestion,
                                onSubmitTest = viewModel::submitActiveTest,
                                onExitSession = viewModel::clearTestSession,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // I. Monthly Mock Exams
                        composable(NavRoutes.MONTHLY_MOCKS) {
                            MonthlyMocksScreen(
                                uiState = uiState,
                                onStartMonthlyMock = viewModel::startMonthlyMock,
                                onSelectAnswer = viewModel::selectAnswer,
                                onToggleMarkForReview = viewModel::toggleMarkForReview,
                                onGoToQuestion = viewModel::goToQuestion,
                                onSubmitTest = viewModel::submitActiveTest,
                                onExitSession = viewModel::clearTestSession,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // J. Mistake Book
                        composable(NavRoutes.MISTAKE_BOOK) {
                            MistakeBookScreen(
                                uiState = uiState,
                                onRetrySubmit = viewModel::retryMistakeResult,
                                onSaveToRevision = viewModel::addQuestionToRevision,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // K. Smart Revision
                        composable(NavRoutes.SMART_REVISION) {
                            SmartRevisionScreen(
                                uiState = uiState,
                                onRateCard = viewModel::rateFlashcard,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // L. Performance Analytics
                        composable(NavRoutes.ANALYTICS) {
                            AnalyticsScreen(
                                uiState = uiState,
                                onPracticeWeakArea = { navigateToWorkspaceRoute(NavRoutes.MISTAKE_BOOK) },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // M. Achievements
                        composable(NavRoutes.ACHIEVEMENTS) {
                            AchievementsScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // N. Profile
                        composable(NavRoutes.PROFILE) {
                            ProfileScreen(
                                uiState = uiState,
                                onSaveProfile = viewModel::updateProfile,
                                onChangeLanguage = viewModel::setLanguage,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        // O. Settings
                        composable(NavRoutes.SETTINGS) {
                            SettingsScreen(
                                uiState = uiState,
                                onChangeLanguage = viewModel::setLanguage,
                                onToggleDarkTheme = viewModel::setDarkTheme,
                                onUpdateNotifications = viewModel::updateNotifications,
                                onVerifyEmailToken = viewModel::verifyEmailToken,
                                onResendVerification = viewModel::resendVerificationEmail,
                                onOpenLanding = { navigateToWorkspaceRoute(NavRoutes.LANDING) },
                                onLogout = {
                                    navigateToLoginOnGuest = true
                                    viewModel.logoutToAuth(activityContext)
                                    if (sessionScopeKey == "guest") {
                                        navigateToLoginOnGuest = false
                                        navController.navigate(NavRoutes.AUTH_LOGIN) {
                                            popUpTo(NavRoutes.LANDING) { inclusive = false }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }

                    // Bottom Navigation (No Sidebar, No Hamburger)
                    if (!hideBottomNav) {
                        ExamnexBottomNavigationBar(
                            currentRoute = currentRoute,
                            isWideScreen = isWideScreen,
                            onNavigateTab = ::navigateMainTab,
                            onOpenMore = { showMoreSheet = true },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }

                    // Global Toast Feedback Banner
                    ExamnexToastOverlay(
                        message = uiState.toastMessage,
                        onDismiss = viewModel::dismissToast,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars),
                    )
                }
            }

            if (showMoreSheet) {
                ExamnexMoreBottomSheet(
                    currentRoute = currentRoute,
                    onDismiss = { showMoreSheet = false },
                    onSelectRoute = ::navigateToWorkspaceRoute,
                )
            }
        }

        ExamnexSplashOverlay(
            visible = showSplashOverlay,
            onFinished = { showSplashOverlay = false },
        )
    }
}
