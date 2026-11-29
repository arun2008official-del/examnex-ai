package com.example

import com.example.data.ExamCatalogData
import com.example.data.PrototypeMockData
import com.example.data.repository.AiStreamEvent
import com.example.data.repository.AiTeacherException
import com.example.data.repository.AiTeacherRepository
import com.example.data.repository.AuthenticatedAccount
import com.example.data.repository.AuthProviderKind
import com.example.data.repository.ExamnexDataGateway
import com.example.data.repository.GroundedModelChunk
import com.example.data.repository.OfflineTeacherEngine
import com.example.data.repository.PyqImportRepository
import com.example.data.repository.RawWebSource
import com.example.data.repository.RealStudentWorkspaceSnapshot
import com.example.model.ActiveTestSession
import com.example.model.AiErrorCategory
import com.example.model.AiTeacherStatus
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.ConfidenceRating
import com.example.model.ExamMarkingRule
import com.example.model.ExamQuestion
import com.example.model.MistakeEntry
import com.example.model.QuestionSessionMode
import com.example.model.QuestionVerificationBadge
import com.example.model.RevisionBucket
import com.example.model.RevisionFlashcard
import com.example.model.SearchCitation
import com.example.model.SourceAuthorityTier
import com.example.model.StudentProfile
import com.example.ui.components.NavRoutes
import com.example.ui.components.mainBottomTabs
import com.example.ui.components.moreModules
import com.example.viewmodel.ExamnexViewModel
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.TextPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleUnitTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun prototypeDataCoversAllNineExamsAndFaqs() {
        val names = PrototypeMockData.examCategories.map { it.name }
        assertEquals(9, names.size)
        assertTrue(names.containsAll(listOf("TNPSC", "UPSC", "SSC", "Railway", "Banking", "NEET", "JEE", "Defence", "Teaching Exams")))
        assertTrue(ExamCatalogData.starterQuestions.size >= 10)
        assertTrue(PrototypeMockData.landingFaqs.isNotEmpty())
        assertTrue(PrototypeMockData.examCategories.all { it.markingRule.isPatternVerified })
    }

    @Test
    fun navigationRestoresCompleteMainTabsAndMoreModules() {
        assertEquals(
            listOf(NavRoutes.HOME, NavRoutes.TEACHER, NavRoutes.DAILY, NavRoutes.PYQ),
            mainBottomTabs.map { it.route },
        )
        val moreRoutes = moreModules.map { it.route }.toSet()
        assertEquals(
            setOf(
                NavRoutes.EXAMS,
                NavRoutes.WEEKLY_TESTS,
                NavRoutes.MONTHLY_MOCKS,
                NavRoutes.MISTAKE_BOOK,
                NavRoutes.SMART_REVISION,
                NavRoutes.ANALYTICS,
                NavRoutes.ACHIEVEMENTS,
                NavRoutes.PROFILE,
                NavRoutes.SETTINGS,
                NavRoutes.LANDING,
            ),
            moreRoutes,
        )
    }

    @Test
    fun newStudentWorkspaceStartsWithZeroMetricsAndEmptyUserLists() {
        val vm = ExamnexViewModel()
        val state = vm.uiState.value
        assertFalse(state.isAuthenticatedDemo)
        assertNull(state.authenticatedAccount)
        assertEquals(0, state.questionsPracticed)
        assertEquals(0, state.testsCompleted)
        assertEquals(0, state.studyTimeSeconds)
        assertEquals(0, state.averageAccuracy)
        assertEquals(0, state.profile.xpPoints)
        assertEquals(0, state.profile.streakDays)
        assertEquals(0, state.profile.readinessScore)
        assertTrue(state.subjectMastery.isEmpty())
        assertTrue(state.mistakes.isEmpty())
        assertTrue(state.flashcards.isEmpty())
        assertTrue(state.earnedAchievements.isEmpty())
        assertTrue(state.importedPyqs.isEmpty())
        assertTrue(state.chatMessages.isEmpty())
    }

    @Test
    fun dailyTrainingUsesUniqueQuestionsWithoutSilentPaddingAndLogsMistakes() = runTest(testDispatcher) {
        val vm = ExamnexViewModel()
        // Requesting 20 when starter bank has 12 must load 12 unique items with an honest poolNote
        vm.startDailyTraining(questionCount = 20, timedMode = true, subjectFilter = "All Subjects")
        val session = vm.uiState.value.activeTestSession
        assertNotNull(session)
        assertEquals(ExamCatalogData.starterQuestions.size, session!!.questions.size)
        assertNotNull(session.poolNote)
        assertEquals(
            session.questions.map { it.questionEn }.distinct().size,
            session.questions.size,
        )

        val firstQ = session.questions.first()
        val wrongIndex = (firstQ.correctIndex + 1) % firstQ.options.size
        vm.selectAnswer(firstQ.id, wrongIndex)
        vm.toggleMarkForReview(firstQ.id)
        vm.goToQuestion(5)
        assertEquals(5, vm.uiState.value.activeTestSession!!.currentIndex)

        vm.submitActiveTest()
        // Second submit call must be ignored by idempotent submit guard
        vm.submitActiveTest()

        assertTrue(vm.uiState.value.activeTestSession!!.isSubmitted)
        assertTrue(vm.uiState.value.mistakes.any { it.question.id == firstQ.id })
        assertEquals(1, vm.uiState.value.mistakes.count { it.question.id == firstQ.id })

        val loggedMistake = vm.uiState.value.mistakes.first { it.question.id == firstQ.id }
        vm.retryMistakeResult(loggedMistake.id, firstQ.correctIndex)
        assertTrue(vm.uiState.value.mistakes.first { it.id == loggedMistake.id }.isResolved)

        vm.addQuestionToRevision(firstQ)
        assertEquals(1, vm.uiState.value.flashcards.size)
        val createdCard = vm.uiState.value.flashcards.first()
        vm.rateFlashcard(createdCard.id, ConfidenceRating.EASY)
        assertEquals(RevisionBucket.UPCOMING, vm.uiState.value.flashcards.first().bucket)

        vm.clearTestSession()
        assertNull(vm.uiState.value.activeTestSession)
    }

    @Test
    fun negativeMarkingAndUnverifiedFallbackComputeAccurately() {
        val q1 = ExamCatalogData.starterQuestions[0]
        val q2 = ExamCatalogData.starterQuestions[1]
        val q3 = ExamCatalogData.starterQuestions[2]
        val answers = mapOf(
            q1.id to q1.correctIndex,
            q2.id to ((q2.correctIndex + 1) % q2.options.size),
        ) // 1 correct, 1 wrong, 1 skipped

        // UPSC (+2 / -0.67)
        val upscSession = ActiveTestSession(
            title = "UPSC Drill",
            subtitle = "GS",
            mode = QuestionSessionMode.MONTHLY_MOCK,
            questions = listOf(q1, q2, q3),
            durationSeconds = 180,
            remainingSeconds = 120,
            selectedAnswers = answers,
            examId = "upsc",
            markingRule = ExamCatalogData.markingRuleFor("upsc"),
        )
        val upscBreakdown = upscSession.computeNetScoreBreakdown()
        assertEquals(1, upscBreakdown.correctCount)
        assertEquals(1, upscBreakdown.wrongCount)
        assertEquals(1, upscBreakdown.skippedCount)
        assertEquals(2.0, upscBreakdown.rawScore, 0.001)
        assertEquals(0.67, upscBreakdown.penaltyDeducted, 0.001)
        assertEquals(1.33, upscBreakdown.netScore, 0.001)
        assertTrue(upscBreakdown.isPatternVerified)

        // NEET (+4 / -1)
        val neetSession = upscSession.copy(
            examId = "neet",
            markingRule = ExamCatalogData.markingRuleFor("neet"),
        )
        val neetBreakdown = neetSession.computeNetScoreBreakdown()
        assertEquals(3.0, neetBreakdown.netScore, 0.001)
        assertEquals(1.0, neetBreakdown.penaltyDeducted, 0.001)

        // TNPSC (+1.5 / 0)
        val tnpscSession = upscSession.copy(
            examId = "tnpsc",
            markingRule = ExamCatalogData.markingRuleFor("tnpsc"),
        )
        val tnpscBreakdown = tnpscSession.computeNetScoreBreakdown()
        assertEquals(1.5, tnpscBreakdown.netScore, 0.001)
        assertEquals(0.0, tnpscBreakdown.penaltyDeducted, 0.001)

        // Unverified pattern fallback (+1 / 0)
        val unverifiedSession = upscSession.copy(
            examId = "unknown_exam",
            markingRule = ExamMarkingRule(isPatternVerified = false),
        )
        val fallbackBreakdown = unverifiedSession.computeNetScoreBreakdown()
        assertFalse(fallbackBreakdown.isPatternVerified)
        assertEquals(0.0, fallbackBreakdown.penaltyDeducted, 0.001)
        assertEquals(1.0, fallbackBreakdown.netScore, 0.001)
    }

    @Test
    fun pyqTextParserSha256DedupAndDynamicTrendsWork() = runTest(testDispatcher) {
        val samplePaper = """
            1. Which Constitutional Amendment introduced the Goods and Services Tax (GST) in India?
            A) 99th Amendment
            B) 100th Amendment
            C) 101st Amendment
            D) 102nd Amendment
            Answer: C
            Explanation: The 101st Constitutional Amendment Act, 2016 enabled the rollout of GST.
            Subject: Indian Polity
            Topic: GST & Federalism

            2. Which Constitutional Amendment introduced the 10% EWS reservation?
            A) 101st Amendment
            B) 102nd Amendment
            C) 103rd Amendment
            D) 104th Amendment
            Answer: C
            Explanation: The 103rd Constitutional Amendment Act, 2019 introduced 10% EWS reservation.
            Subject: Indian Polity
            Topic: Constitutional Amendments
        """.trimIndent()

        val vm = ExamnexViewModel()
        val initialSize = vm.uiState.value.allPyqQuestions.size
        val beforeAmendments = vm.uiState.value.dynamicPyqTrends
            .first { it.topic == "Constitutional Amendments" }
            .appearances

        vm.importRawTextPaper(samplePaper, "Polity_Test_2025.txt", examId = "upsc")
        assertEquals(2, vm.uiState.value.importedPyqs.size)
        assertEquals(initialSize + 2, vm.uiState.value.allPyqQuestions.size)
        val afterAmendments = vm.uiState.value.dynamicPyqTrends
            .first { it.topic == "Constitutional Amendments" }
            .appearances
        assertEquals(beforeAmendments + 1, afterAmendments)
        assertTrue(
            ExamCatalogData.computeTopicTrends(vm.uiState.value.importedPyqs)
                .any { it.topic == "GST & Federalism" },
        )

        val importedId = vm.uiState.value.importedPyqs.first().id
        vm.verifyPyqQuestionBadge(importedId, QuestionVerificationBadge.VERIFIED_PYQ)
        assertEquals(
            QuestionVerificationBadge.VERIFIED_PYQ,
            vm.uiState.value.importedPyqs.first { it.id == importedId }.badge,
        )

        // Importing the identical text a second time must be deduplicated via SHA-256 hash
        vm.importRawTextPaper(samplePaper, "Polity_Test_2025_copy.txt", examId = "upsc")
        assertEquals(2, vm.uiState.value.importedPyqs.size)
        assertEquals(initialSize + 2, vm.uiState.value.allPyqQuestions.size)
        assertTrue(vm.uiState.value.pyqImportSummary?.contains("2 duplicates skipped") == true)

        val h1 = PyqImportRepository.computeContentHash("upsc", "Same Question Text!")
        val h2 = PyqImportRepository.computeContentHash("UPSC", "same   question text!")
        assertEquals(h1, h2)
    }

    @Test
    fun aiTeacherLiveStreamingErrorSurfacingAndRetryWork() = runTest(testDispatcher) {
        // Without AiTeacherRepository, non-demo mode must surface an explicit error rather than fake mock replies
        val unconfiguredVm = ExamnexViewModel()
        assertEquals(AiTeacherStatus.UNAVAILABLE, unconfiguredVm.uiState.value.aiTeacherStatus)
        unconfiguredVm.sendTeacherMessage("Explain Article 32")
        assertNotNull(unconfiguredVm.uiState.value.teacherError)
        assertEquals(1, unconfiguredVm.uiState.value.chatMessages.size) // Only user prompt

        // Fake streaming repository to test chunked streaming, Tamil switch, long prompt & retry recovery
        var shouldFail = true
        val fakeRepo = object : AiTeacherRepository() {
            override fun streamReply(
                prompt: String,
                history: List<ChatMessage>,
                language: AppLanguage,
                targetExamName: String,
                useBackendProxy: Boolean,
            ): Flow<AiStreamEvent> = flow {
                if (shouldFail) {
                    throw IllegalStateException("Temporary Gemini timeout")
                }
                if (language == AppLanguage.TAMIL) {
                    emit(AiStreamEvent.Chunk("பணவீக்கம் ", "Gemini AI · ஆசிரியர்"))
                    emit(AiStreamEvent.Done("பணவீக்கம் என்பது பொது விலை உயர்வு.", "Gemini AI · ஆசிரியர்"))
                } else {
                    emit(AiStreamEvent.Done("Article 32 grants constitutional remedies (${prompt.length} chars).", "Gemini AI · Concept Coach"))
                }
            }
        }

        val vm = ExamnexViewModel(aiTeacherRepository = fakeRepo)
        assertEquals(AiTeacherStatus.LIVE_FIREBASE_GEMINI, vm.uiState.value.aiTeacherStatus)
        vm.setLanguage(AppLanguage.TAMIL)
        assertEquals(AppLanguage.TAMIL, vm.uiState.value.language)

        vm.sendTeacherMessage("பணவீக்கம் விளக்குக")
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.teacherError)
        assertEquals(1, vm.uiState.value.chatMessages.size)

        shouldFail = false
        vm.retryLastTeacherMessage()
        advanceUntilIdle()
        assertNull(vm.uiState.value.teacherError)
        assertEquals(2, vm.uiState.value.chatMessages.size)
        assertEquals("பணவீக்கம் என்பது பொது விலை உயர்வு.", vm.uiState.value.chatMessages.last().text)

        // Long English question (>1,000 chars) succeeds in English mode
        vm.setLanguage(AppLanguage.ENGLISH)
        val longQuestion = "Explain Fundamental Rights under Indian Constitution in detail. ".repeat(20)
        assertTrue(longQuestion.length > 1000)
        vm.sendTeacherMessage(longQuestion)
        advanceUntilIdle()
        assertNull(vm.uiState.value.teacherError)
        assertTrue(vm.uiState.value.chatMessages.last().text.contains("Article 32"))
    }

    @Test
    fun aiTeacherRepositorySmartRetryFallsBackToFlashLiteOn429AndRespectsRetryAfter() = runTest(testDispatcher) {
        var nowMs = 10_000L
        val recordedDelays = mutableListOf<Long>()
        val attemptedModels = mutableListOf<String>()

        val repo = object : AiTeacherRepository(
            clockMs = { nowMs },
            delayMs = { ms ->
                recordedDelays += ms
                nowMs += ms
            },
        ) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                attemptedModels += modelId
                if (modelId == "gemini-3.8-flash") {
                    throw IllegalStateException("HTTP 429 RESOURCE_EXHAUSTED: Retry after 2s")
                }
                emit(GroundedModelChunk(text = "Step 1: Fiscal deficit is total expenditure minus non-debt receipts."))
            }
        }

        val events = repo.streamReply(
            prompt = "Explain fiscal deficit for UPSC",
            history = emptyList(),
            language = AppLanguage.ENGLISH,
            targetExamName = "UPSC",
            useBackendProxy = false,
        ).toList()

        assertEquals(listOf("gemini-3.8-flash", "gemini-3.5-flash-lite"), attemptedModels)
        assertEquals(listOf(2_000L), recordedDelays)
        val done = events.last() as AiStreamEvent.Done
        assertTrue(done.text.contains("Fiscal deficit"))
        assertEquals(0, repo.remainingCooldownSeconds())
    }

    @Test
    fun aiTeacherRepositoryStopsImmediatelyOnQuotaZeroAndNetworkAndEnforcesCooldownAndDuplicateGuard() = runTest(testDispatcher) {
        // 1. Permanent quota restriction (limit: 0) must NOT endlessly retry or burn quota
        var nowMs = 50_000L
        var attempts = 0
        val quotaZeroRepo = object : AiTeacherRepository(
            clockMs = { nowMs },
            delayMs = { ms -> nowMs += ms },
        ) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                attempts++
                throw IllegalStateException("429 Quota exceeded for quota metric 'generate_content_free_tier_requests', limit: 0")
            }
        }

        val err1 = runCatching {
            quotaZeroRepo.streamReply("Explain GST", emptyList(), AppLanguage.ENGLISH, "TNPSC", false).toList()
        }.exceptionOrNull() as? AiTeacherException
        assertNotNull(err1)
        assertEquals(1, attempts)
        assertEquals(AiErrorCategory.QUOTA_RESTRICTED, err1!!.failure.category)
        assertFalse(err1.failure.canAutoRetry)
        assertTrue(err1.failure.suggestFallback)
        assertTrue(quotaZeroRepo.remainingCooldownSeconds() > 0)

        // Rapid retry during cooldown is blocked client-side before touching SDK
        val errDuringCooldown = runCatching {
            quotaZeroRepo.streamReply("Explain Article 21", emptyList(), AppLanguage.ENGLISH, "TNPSC", false).toList()
        }.exceptionOrNull() as? AiTeacherException
        assertNotNull(errDuringCooldown)
        assertEquals(1, attempts) // Still 1: zero extra quota consumed!
        assertEquals(AiErrorCategory.RATE_LIMITED_429, errDuringCooldown!!.failure.category)

        // 2. Network unavailability fails cleanly without retry loops
        var networkAttempts = 0
        val offlineRepo = object : AiTeacherRepository(clockMs = { 100_000L }) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                networkAttempts++
                throw UnknownHostException("Unable to resolve host firebasevertexai.googleapis.com")
            }
        }
        val netErr = runCatching {
            offlineRepo.streamReply("Explain Repo Rate", emptyList(), AppLanguage.ENGLISH, "Banking", false).toList()
        }.exceptionOrNull() as? AiTeacherException
        assertNotNull(netErr)
        assertEquals(1, networkAttempts)
        assertEquals(AiErrorCategory.NETWORK_UNAVAILABLE, netErr!!.failure.category)
        assertTrue(netErr.failure.suggestFallback)

        // 3. Long Retry-After (>8s) engages cooldown immediately without burning fallback model quota
        var rateAttempts = 0
        val long429Repo = object : AiTeacherRepository(clockMs = { 200_000L }) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                rateAttempts++
                throw IllegalStateException("429 Too Many Requests. Retry-After: 15s")
            }
        }
        val long429Err = runCatching {
            long429Repo.streamReply("Explain Monetary Policy", emptyList(), AppLanguage.ENGLISH, "Banking", false).toList()
        }.exceptionOrNull() as? AiTeacherException
        assertNotNull(long429Err)
        assertEquals(1, rateAttempts)
        assertEquals(AiErrorCategory.RATE_LIMITED_429, long429Err!!.failure.category)
        assertEquals(15, long429Err.failure.retryAfterSeconds)
        assertEquals(15, long429Repo.remainingCooldownSeconds())
    }

    @Test
    fun aiTeacherConversationHistorySanitizationStripsErrorsAndFallbacksAndMaintainsAlternatingRoles() {
        val repo = AiTeacherRepository()
        val rawHistory = listOf(
            ChatMessage(id = "0", isUser = false, text = "Welcome model greeting", timestamp = "1"),
            ChatMessage(id = "1", isUser = true, text = "First user turn", timestamp = "2"),
            ChatMessage(id = "2", isUser = true, text = "Second consecutive user turn", timestamp = "3"),
            ChatMessage(id = "3", isUser = false, text = "Offline fallback guide", timestamp = "4", isFallback = true),
            ChatMessage(id = "4", isUser = false, text = "Error notice", timestamp = "5", isError = true),
            ChatMessage(id = "5", isUser = false, text = "Model answer turn", timestamp = "6"),
            ChatMessage(id = "6", isUser = true, text = "Dangling latest prompt", timestamp = "7"),
        )
        val sanitized = repo.buildSanitizedHistory(rawHistory)
        assertEquals(listOf("user", "model"), sanitized.map { it.role })
        val userText = sanitized[0].parts.filterIsInstance<TextPart>().joinToString(" ") { it.text }
        val modelText = sanitized[1].parts.filterIsInstance<TextPart>().joinToString(" ") { it.text }
        assertTrue(userText.contains("First user turn") && userText.contains("Second consecutive user turn"))
        assertFalse(modelText.contains("Offline fallback"))
        assertFalse(modelText.contains("Error notice"))
        assertEquals("Model answer turn", modelText)
    }

    @Test
    fun offlineTeacherFallbackWorksInEnglishAndTamilAndRecoversFrom429InViewModel() = runTest(testDispatcher) {
        val failing429Repo = object : AiTeacherRepository(clockMs = { 300_000L }) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                throw IllegalStateException("429 Quota exhausted Retry after 12s")
            }
        }
        val vm = ExamnexViewModel(aiTeacherRepository = failing429Repo)
        vm.setLanguage(AppLanguage.ENGLISH)
        vm.sendTeacherMessage("Explain RBI inflation control for Banking")
        advanceTimeBy(100) // Trigger failure & start cooldown without waiting full 12s

        val failedState = vm.uiState.value
        assertEquals(AiErrorCategory.RATE_LIMITED_429, failedState.teacherFailure?.category)
        assertEquals(12, failedState.retryCooldownSeconds)
        // Attempting manual retry during active cooldown does NOT emit another failed call
        val countBeforeBlockedRetry = failedState.chatMessages.size
        vm.retryLastTeacherMessage()
        assertEquals(countBeforeBlockedRetry, vm.uiState.value.chatMessages.size)

        // Student switches to Offline Teacher -> gets transparent fallback answer + practice question
        vm.enableOfflineTeacherFallback(autoAnswerLastPrompt = true)
        val offlineState = vm.uiState.value
        assertTrue(offlineState.isFallbackTeacherMode)
        assertEquals(AiTeacherStatus.FALLBACK_OFFLINE, offlineState.aiTeacherStatus)
        assertEquals(0, offlineState.retryCooldownSeconds)
        assertNull(offlineState.teacherFailure)
        val replyMsg = offlineState.chatMessages.last()
        assertTrue(replyMsg.isFallback)
        assertTrue(replyMsg.tag?.contains("Offline Teacher") == true)
        assertTrue(replyMsg.text.contains("Offline Teacher"))
        assertNotNull(replyMsg.practiceQuestion)

        // Follow-up in Tamil inside Offline Teacher mode responds in Tamil with practice question
        vm.setLanguage(AppLanguage.TAMIL)
        vm.sendTeacherMessage("திருக்குறள் பற்றி விளக்குக")
        val tamilReply = vm.uiState.value.chatMessages.last()
        assertTrue(tamilReply.isFallback)
        assertTrue(tamilReply.text.contains("ஆஃப்லைன் ஆசிரியர்"))
        assertNotNull(tamilReply.practiceQuestion)

        // Student account isolation: logout resets fallback mode, cooldown, and chat cleanly
        vm.logoutToAuth()
        val loggedOut = vm.uiState.value
        assertFalse(loggedOut.isFallbackTeacherMode)
        assertEquals(0, loggedOut.retryCooldownSeconds)
        assertNull(loggedOut.teacherFailure)
        assertTrue(loggedOut.chatMessages.isEmpty())

        // Re-verify switchBackToLiveAi restores live status
        vm.enableOfflineTeacherFallback(autoAnswerLastPrompt = false)
        assertEquals(AiTeacherStatus.FALLBACK_OFFLINE, vm.uiState.value.aiTeacherStatus)
        vm.switchBackToLiveAi()
        assertFalse(vm.uiState.value.isFallbackTeacherMode)
        assertEquals(AiTeacherStatus.LIVE_FIREBASE_GEMINI, vm.uiState.value.aiTeacherStatus)

        // Direct OfflineTeacherEngine test
        val direct = OfflineTeacherEngine.generateFallbackMessage(
            prompt = "Explain GST Amendment",
            language = AppLanguage.ENGLISH,
            targetExamId = "upsc",
        )
        assertTrue(direct.isFallback)
        assertNotNull(direct.practiceQuestion)
    }

    @Test
    fun demoPreviewFlashcardsMistakesAndProfileUpdatesWork() = runTest(testDispatcher) {
        val vm = ExamnexViewModel()
        vm.enterDemoWorkspace()
        assertTrue(vm.uiState.value.isAuthenticatedDemo)
        assertEquals(AiTeacherStatus.SAMPLE_PREVIEW_ONLY, vm.uiState.value.aiTeacherStatus)
        assertTrue(vm.uiState.value.flashcards.isNotEmpty())
        assertTrue(vm.uiState.value.mistakes.isNotEmpty())

        val card = vm.uiState.value.flashcards.first()
        vm.rateFlashcard(card.id, ConfidenceRating.EASY)
        val updatedCard = vm.uiState.value.flashcards.first { it.id == card.id }
        assertEquals(ConfidenceRating.EASY, updatedCard.lastRating)
        assertEquals(RevisionBucket.UPCOMING, updatedCard.bucket)

        val mistake = vm.uiState.value.mistakes.first()
        vm.retryMistakeResult(mistake.id, mistake.question.correctIndex)
        assertTrue(vm.uiState.value.mistakes.first { it.id == mistake.id }.isResolved)

        vm.updateProfile("Kavin", "kavin@examnex.demo", "upsc", 40, 120, "UPSC Prelims Focus")
        assertEquals("Kavin", vm.uiState.value.profile.name)
        assertEquals("upsc", vm.uiState.value.profile.targetExamId)
        assertEquals(40, vm.uiState.value.profile.dailyQuestionGoal)
    }

    @Test
    fun googleSearchGroundingRanksOfficialAndEduSourcesFirstAndPropagatesTamilAndEnglishCitations() = runTest(testDispatcher) {
        val groundedRepo = object : AiTeacherRepository(clockMs = { 450_000L }) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                val isTa = "தமிழ்" in prompt || "Tamil" in prompt && "தமிழ்" in prompt
                emit(
                    GroundedModelChunk(
                        text = if (isTa) {
                            "RBI ரெப்போ விகிதம் மற்றும் சமீபத்திய அறிவிப்புகள் அதிகாரப்பூர்வ தளங்களில் சரிபார்க்கப்பட்டன."
                        } else {
                            "RBI Monetary Policy updates verified from official central bank and educational portals."
                        },
                        webSearchQueries = if (isTa) listOf("RBI repo rate 2026 rbi.org.in") else listOf("latest RBI repo rate 2026 official"),
                        webSources = listOf(
                            RawWebSource(
                                title = "General Exam Prep Blog",
                                url = "https://blog.exampleprep.com/rbi-notes",
                                domain = "blog.exampleprep.com",
                            ),
                            RawWebSource(
                                title = "Unsafe Script Injection",
                                url = "javascript:alert(1)",
                                domain = "evil.invalid",
                            ),
                            RawWebSource(
                                title = "IIT Madras Economics Lecture",
                                url = "https://nptel.ac.in/courses/economics",
                                domain = "nptel.ac.in",
                            ),
                            RawWebSource(
                                title = "Reserve Bank of India - Monetary Policy",
                                url = "https://vertexaisearch.cloud.google.com/grounding-api-redirect/rbi-123",
                                domain = "rbi.org.in",
                            ),
                            RawWebSource(
                                title = "TNPSC Official Notifications",
                                url = "https://www.tnpsc.gov.in/English/Notification.aspx",
                                domain = "tnpsc.gov.in",
                            ),
                        ),
                    ),
                )
            }
        }

        // 1. Verify current-info detection in both English & Tamil
        assertTrue(groundedRepo.requiresCurrentWebSearch("What is the latest RBI repo rate in 2026?"))
        assertTrue(groundedRepo.requiresCurrentWebSearch("தற்போதைய TNPSC அறிவிப்பு தேதி என்ன?"))
        assertFalse(groundedRepo.requiresCurrentWebSearch("Explain photosynthesis equation"))

        // 2. Verify repository citation ranking & unsafe URL filtering
        val events = groundedRepo.streamReply(
            prompt = "What is the latest RBI monetary policy repo rate in 2026?",
            history = emptyList(),
            language = AppLanguage.ENGLISH,
            targetExamName = "Banking",
            useBackendProxy = false,
        ).toList()
        val done = events.last() as AiStreamEvent.Done
        assertTrue(done.webSearchUsed)
        assertEquals(listOf("latest RBI repo rate 2026 official"), done.searchQueries)
        assertEquals(4, done.citations.size) // Unsafe javascript: URL dropped
        assertEquals(SourceAuthorityTier.OFFICIAL_GOV, done.citations[0].tier)
        assertEquals(SourceAuthorityTier.OFFICIAL_GOV, done.citations[1].tier)
        assertEquals(SourceAuthorityTier.EDUCATIONAL_TRUSTED, done.citations[2].tier)
        assertEquals("nptel.ac.in", done.citations[2].domain)
        assertEquals(SourceAuthorityTier.VERIFIED_WEB, done.citations[3].tier)

        // 3. Verify ViewModel integrates search citations & Tamil grounding cleanly
        val vm = ExamnexViewModel(aiTeacherRepository = groundedRepo)
        vm.setLanguage(AppLanguage.TAMIL)
        vm.sendTeacherMessage("தற்போதைய RBI ரெப்போ விகிதம் என்ன?")
        advanceUntilIdle()
        val replyMsg = vm.uiState.value.chatMessages.last()
        assertFalse(replyMsg.isUser)
        assertTrue(replyMsg.webSearchUsed)
        assertTrue(replyMsg.citations.isNotEmpty())
        assertTrue(replyMsg.searchQueries.isNotEmpty())
        assertEquals(SourceAuthorityTier.OFFICIAL_GOV, replyMsg.citations.first().tier)
    }

    @Test
    fun internetSearchFailureClearlyInformsStudentAndFallsBackToOfflineTeacherWithoutFabricatedLinks() = runTest(testDispatcher) {
        // Case A: Live Gemini Search fails with UnknownHostException
        val networkFailingRepo = object : AiTeacherRepository(clockMs = { 550_000L }) {
            override fun streamGroundedFromModel(
                modelId: String,
                history: List<Content>,
                prompt: String,
            ): Flow<GroundedModelChunk> = flow {
                throw UnknownHostException("Unable to resolve host firebasevertexai.googleapis.com")
            }
        }
        val vm = ExamnexViewModel(aiTeacherRepository = networkFailingRepo)
        vm.sendTeacherMessage("Latest TNPSC Group 2 notification & RBI repo rate")
        advanceUntilIdle()

        val stateAfterNetFail = vm.uiState.value
        assertEquals(AiErrorCategory.NETWORK_UNAVAILABLE, stateAfterNetFail.teacherFailure?.category)
        assertTrue(stateAfterNetFail.teacherError?.contains("Internet search failed", ignoreCase = true) == true)
        val fallbackMsg = stateAfterNetFail.chatMessages.last()
        assertTrue(fallbackMsg.isFallback)
        assertFalse(fallbackMsg.webSearchUsed)
        assertTrue(fallbackMsg.citations.isEmpty())
        assertTrue(fallbackMsg.searchQueries.isEmpty())
        assertNotNull(fallbackMsg.practiceQuestion)

        // Case B: Offline device detected proactively via ExamnexDataGateway (Tamil mode)
        val offlineGateway = object : ExamnexDataGateway {
            override fun isNetworkConnected(): Boolean = false
            override suspend fun ensureAccountInitialized(account: AuthenticatedAccount) = Result.success(Unit)
            override fun observeWorkspace(account: AuthenticatedAccount): Flow<RealStudentWorkspaceSnapshot> = flow {}
            override suspend fun updateProfile(account: AuthenticatedAccount, name: String, email: String, targetExamId: String, dailyQuestions: Int, dailyMinutes: Int, bio: String, language: AppLanguage) = Result.success(Unit)
            override suspend fun selectTargetExam(account: AuthenticatedAccount, examId: String) = Result.success(Unit)
            override suspend fun updateLanguage(account: AuthenticatedAccount, language: AppLanguage) = Result.success(Unit)
            override suspend fun persistTestResult(account: AuthenticatedAccount, session: ActiveTestSession, targetExamId: String) = Result.success(Unit)
            override suspend fun retryMistake(account: AuthenticatedAccount, entry: MistakeEntry, selectedOption: Int) = Result.success(true)
            override suspend fun addRevisionCard(account: AuthenticatedAccount, question: ExamQuestion) = Result.failure<RevisionFlashcard>(UnsupportedOperationException())
            override suspend fun rateRevisionCard(account: AuthenticatedAccount, card: RevisionFlashcard, rating: ConfidenceRating) = Result.success(Unit)
            override suspend fun saveAiMessageTurn(account: AuthenticatedAccount, userMessage: ChatMessage, assistantMessage: ChatMessage, language: AppLanguage, targetExamId: String) = Result.success(Unit)
            override suspend fun clearAiMessages(account: AuthenticatedAccount) = Result.success(Unit)
            override suspend fun saveImportedPyqs(account: AuthenticatedAccount, questions: List<ExamQuestion>) = Result.success(Unit)
            override suspend fun updateImportedPyqBadge(account: AuthenticatedAccount, questionId: String, badge: QuestionVerificationBadge) = Result.success(Unit)
        }

        val offlineVm = ExamnexViewModel(
            dataGateway = offlineGateway,
            aiTeacherRepository = networkFailingRepo,
        )
        offlineVm.setLanguage(AppLanguage.TAMIL)
        offlineVm.sendTeacherMessage("சமீபத்திய RBI பணவியல் கொள்கை என்ன?")
        val offlineState = offlineVm.uiState.value
        assertEquals(AiErrorCategory.NETWORK_UNAVAILABLE, offlineState.teacherFailure?.category)
        assertTrue(offlineState.teacherError?.contains("Google தேடல்") == true)
        val tamilFallback = offlineState.chatMessages.last()
        assertTrue(tamilFallback.isFallback)
        assertFalse(tamilFallback.webSearchUsed)
        assertTrue(tamilFallback.citations.isEmpty())
        assertTrue(tamilFallback.text.contains("ஆஃப்லைன் ஆசிரியர்"))
    }

    @Test
    fun firestoreModelDefaultsAndPyqHashBoundsMatchSecurityRules() {
        val defaultAiMsg = com.example.data.remote.FirestoreAiMessage()
        assertEquals("ASSISTANT", defaultAiMsg.role)

        val hash = PyqImportRepository.computeContentHash("tnpsc", "Explain Article 326")
        assertTrue(hash.length in 16..64)

        val dto = com.example.data.remote.VerifyPyqBadgeRequestDto("VERIFIED_PYQ")
        assertEquals("VERIFIED_PYQ", dto.badge)
        assertEquals("VERIFIED_PYQ", dto.verificationStatus)
    }

    @Test
    fun phase7WallClockTimerSyncsAfterBackgroundSleepAndAutoSubmitsOnExpiry() = runTest(testDispatcher) {
        var fakeClockMs = 1_000_000L
        val vm = ExamnexViewModel(clockMs = { fakeClockMs })
        vm.startDailyTraining(questionCount = 5, timedMode = true, subjectFilter = "All Subjects")
        val initialSession = vm.uiState.value.activeTestSession
        assertNotNull(initialSession)
        val totalDuration = initialSession!!.durationSeconds
        assertTrue(totalDuration > 0)

        // Simulate app backgrounded / device sleeping for 45 seconds without coroutine ticks
        fakeClockMs += 45_000L
        vm.syncActiveTestTimer()
        val afterPartialSleep = vm.uiState.value.activeTestSession!!
        assertFalse(afterPartialSleep.isSubmitted)
        assertEquals(totalDuration - 45, afterPartialSleep.remainingSeconds)

        // Simulate sleeping past deadline -> sync must zero remainingSeconds & auto-submit
        fakeClockMs += (totalDuration + 10) * 1000L
        vm.syncActiveTestTimer()
        val expiredSession = vm.uiState.value.activeTestSession!!
        assertEquals(0, expiredSession.remainingSeconds)
        assertTrue(expiredSession.isSubmitted)
        vm.clearTestSession()
    }

    @Test
    fun phase7LogoutClearsActiveTestSessionPyqArtifactsAndUserState() = runTest(testDispatcher) {
        val vm = ExamnexViewModel()
        vm.enterDemoWorkspace()
        vm.sendTeacherMessage("Explain Fundamental Rights")
        advanceUntilIdle()
        vm.startDailyTraining(questionCount = 5, timedMode = true, subjectFilter = "All Subjects")

        assertTrue(vm.uiState.value.isAuthenticatedDemo)
        assertNotNull(vm.uiState.value.activeTestSession)
        assertTrue(vm.uiState.value.chatMessages.isNotEmpty())
        assertTrue(vm.uiState.value.mistakes.isNotEmpty())

        vm.logoutToAuth(null)
        advanceUntilIdle()

        val afterLogout = vm.uiState.value
        assertFalse(afterLogout.isAuthenticatedDemo)
        assertNull(afterLogout.authenticatedAccount)
        assertNull(afterLogout.activeTestSession)
        assertFalse(afterLogout.isSubmittingTest)
        assertNull(afterLogout.uploadedPaperName)
        assertNull(afterLogout.pyqImportSummary)
        assertNull(afterLogout.pyqImportError)
        assertFalse(afterLogout.isPyqImporting)
        assertTrue(afterLogout.chatMessages.isEmpty())
        assertTrue(afterLogout.mistakes.isEmpty())
        assertEquals(0, afterLogout.questionsPracticed)
        assertEquals(0, afterLogout.testsCompleted)
    }

    @Test
    fun phase7PyqBinaryDetectionAndEmptyMalformedInputHandling() {
        val binarySample = "PK\u0003\u0004\u0000\u0000\uFFFD\uFFFD\u0001\u0002garbage"
        assertTrue(PyqImportRepository.isProbablyBinaryContent(binarySample))

        val bilingualText = "Q1. இந்திய அரசியலமைப்பின் 326-வது பிரிவு எதனுடன் தொடர்புடையது?\nA) Finance\nB) Adult Suffrage\nC) Judiciary\nD) Emergency\nAnswer: B"
        assertFalse(PyqImportRepository.isProbablyBinaryContent(bilingualText))
        assertFalse(PyqImportRepository.isProbablyBinaryContent(""))

        assertTrue(PyqImportRepository.parseStructuredQuestionsFromText("", "tnpsc", "empty.txt").isEmpty())
        assertTrue(PyqImportRepository.parseStructuredQuestionsFromText("Random paragraph with no options", "tnpsc", "bad.txt").isEmpty())
    }
}
