package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.ExamCatalogData
import com.example.data.local.SessionPreferences
import com.example.data.remote.CreateRevisionRequestDto
import com.example.data.remote.CreateTestRequestDto
import com.example.data.remote.ExamnexApiService
import com.example.data.remote.FirestoreAchievement
import com.example.data.remote.FirestoreAiMessage
import com.example.data.remote.FirestoreImportedPyq
import com.example.data.remote.FirestoreMistakeRecord
import com.example.data.remote.FirestoreRevisionCard
import com.example.data.remote.FirestoreTestSession
import com.example.data.remote.FirestoreTopicProgress
import com.example.data.remote.FirestoreUserProfile
import com.example.data.remote.OperationType
import com.example.data.remote.ProfilePatchRequestDto
import com.example.data.remote.RateRevisionRequestDto
import com.example.data.remote.RetryMistakeRequestDto
import com.example.data.remote.SaveAnswerRequestDto
import com.example.data.remote.SelectExamRequestDto
import com.example.data.remote.SubmitTestRequestDto
import com.example.data.remote.VerifyPyqBadgeRequestDto
import com.example.data.remote.handleFirestoreError
import com.example.model.AchievementBadge
import com.example.model.ActiveTestSession
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.ConfidenceRating
import com.example.model.ExamQuestion
import com.example.model.MistakeEntry
import com.example.model.QuestionSessionMode
import com.example.model.QuestionVerificationBadge
import com.example.model.RevisionBucket
import com.example.model.RevisionFlashcard
import com.example.model.SearchCitation
import com.example.model.SourceAuthorityTier
import com.example.model.StudentProfile
import com.example.model.SubjectMasteryItem
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

data class RealStudentWorkspaceSnapshot(
    val profile: StudentProfile,
    val preferredLanguage: AppLanguage,
    val questionsPracticed: Int,
    val testsCompleted: Int,
    val studyTimeSeconds: Int,
    val averageAccuracy: Int,
    val subjectMastery: List<SubjectMasteryItem>,
    val completedSessions: List<FirestoreTestSession>,
    val mistakes: List<MistakeEntry>,
    val flashcards: List<RevisionFlashcard>,
    val achievements: List<AchievementBadge>,
    val aiMessages: List<ChatMessage> = emptyList(),
    val importedPyqs: List<ExamQuestion> = emptyList(),
)

interface ExamnexDataGateway {
    fun isNetworkConnected(): Boolean
    suspend fun ensureAccountInitialized(account: AuthenticatedAccount): Result<Unit>
    fun observeWorkspace(account: AuthenticatedAccount): Flow<RealStudentWorkspaceSnapshot>
    suspend fun updateProfile(
        account: AuthenticatedAccount,
        name: String,
        email: String,
        targetExamId: String,
        dailyQuestions: Int,
        dailyMinutes: Int,
        bio: String,
        language: AppLanguage,
    ): Result<Unit>
    suspend fun selectTargetExam(account: AuthenticatedAccount, examId: String): Result<Unit>
    suspend fun updateLanguage(account: AuthenticatedAccount, language: AppLanguage): Result<Unit>
    suspend fun persistTestResult(
        account: AuthenticatedAccount,
        session: ActiveTestSession,
        targetExamId: String,
    ): Result<Unit>
    suspend fun retryMistake(
        account: AuthenticatedAccount,
        entry: MistakeEntry,
        selectedOption: Int,
    ): Result<Boolean>
    suspend fun addRevisionCard(
        account: AuthenticatedAccount,
        question: ExamQuestion,
    ): Result<RevisionFlashcard>
    suspend fun rateRevisionCard(
        account: AuthenticatedAccount,
        card: RevisionFlashcard,
        rating: ConfidenceRating,
    ): Result<Unit>
    suspend fun saveAiMessageTurn(
        account: AuthenticatedAccount,
        userMessage: ChatMessage,
        assistantMessage: ChatMessage,
        language: AppLanguage,
        targetExamId: String,
    ): Result<Unit>
    suspend fun clearAiMessages(account: AuthenticatedAccount): Result<Unit>
    suspend fun saveImportedPyqs(
        account: AuthenticatedAccount,
        questions: List<ExamQuestion>,
    ): Result<Unit>
    suspend fun updateImportedPyqBadge(
        account: AuthenticatedAccount,
        questionId: String,
        badge: QuestionVerificationBadge,
    ): Result<Unit>
}

class CloudExamnexGateway(
    private val context: Context,
    private val firestore: FirebaseFirestore,
    private val apiService: ExamnexApiService?,
    private val sessionPreferences: SessionPreferences,
) : ExamnexDataGateway {

    override fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun userDoc(uid: String) = firestore.collection("users").document(uid)
    private fun progressCol(uid: String) = userDoc(uid).collection("progress")
    private fun sessionsCol(uid: String) = userDoc(uid).collection("test_sessions")
    private fun mistakesCol(uid: String) = userDoc(uid).collection("mistakes")
    private fun revisionsCol(uid: String) = userDoc(uid).collection("revisions")
    private fun achievementsCol(uid: String) = userDoc(uid).collection("achievements")
    private fun aiMessagesCol(uid: String) = userDoc(uid).collection("ai_messages")
    private fun importedPyqsCol(uid: String) = userDoc(uid).collection("imported_pyqs")

    private val restRefreshTrigger = MutableStateFlow(0L)

    private fun triggerRestRefresh() {
        restRefreshTrigger.value = restRefreshTrigger.value + 1
    }

    override suspend fun ensureAccountInitialized(account: AuthenticatedAccount): Result<Unit> {
        if (account.provider == AuthProviderKind.BACKEND_REST) {
            triggerRestRefresh()
            return Result.success(Unit)
        }
        val path = "users/${account.uid}"
        return try {
            val snap = userDoc(account.uid).get().await()
            if (!snap.exists()) {
                val initial = FirestoreUserProfile(
                    userId = account.uid,
                    name = account.name.ifBlank { "Aspirant" }.take(100),
                    email = account.email.take(160),
                    photoUrl = account.photoUrl?.take(500),
                    preferredLanguage = "ENGLISH",
                    targetExamId = "tnpsc",
                    dailyQuestionGoal = 20,
                    dailyMinutesGoal = 60,
                    studyBio = "",
                )
                userDoc(account.uid).set(initial.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.CREATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override fun observeWorkspace(account: AuthenticatedAccount): Flow<RealStudentWorkspaceSnapshot> {
        if (account.provider == AuthProviderKind.BACKEND_REST) {
            return kotlinx.coroutines.flow.flow {
                restRefreshTrigger.collect {
                    emit(fetchRestWorkspaceSnapshot(account))
                }
            }
        }

        val uid = account.uid
        val profileFlow = observeUserProfile(uid, account)
        val progressFlow = observeProgress(uid)
        val sessionsFlow = observeSessions(uid)
        val mistakesFlow = observeMistakes(uid)
        val revisionsFlow = observeRevisions(uid)
        val achievementsFlow = observeAchievements(uid)
        val aiMessagesFlow = observeAiMessages(uid)
        val importedPyqsFlow = observeImportedPyqs(uid)

        val coreFlow = combine(profileFlow, progressFlow, sessionsFlow) { profile, progress, sessions ->
            Triple(profile, progress, sessions)
        }
        val practiceFlow = combine(mistakesFlow, revisionsFlow, achievementsFlow) { mistakes, revisions, achievements ->
            Triple(mistakes, revisions, achievements)
        }
        val intelligenceFlow = combine(aiMessagesFlow, importedPyqsFlow) { aiMessages, importedPyqs ->
            aiMessages to importedPyqs
        }

        return combine(coreFlow, practiceFlow, intelligenceFlow) { (fsProfile, progressList, sessions), (mistakes, revisions, achievements), (aiDocs, importedDocs) ->
            val questionsTotal = fsProfile?.questionsPracticed ?: progressList.sumOf { it.questionsPracticed }
            val correctTotal = progressList.sumOf { it.correctCount }
            val avgAccuracy = if (questionsTotal > 0 && progressList.isNotEmpty()) {
                ((correctTotal * 100f) / progressList.sumOf { it.questionsPracticed }.coerceAtLeast(1)).toInt().coerceIn(0, 100)
            } else if (sessions.isNotEmpty()) {
                (sessions.sumOf { it.accuracy } / sessions.size).coerceIn(0, 100)
            } else {
                0
            }

            val profile = StudentProfile(
                name = fsProfile?.name ?: account.name,
                email = fsProfile?.email ?: account.email,
                targetExamId = fsProfile?.targetExamId ?: "tnpsc",
                dailyQuestionGoal = fsProfile?.dailyQuestionGoal ?: 20,
                dailyMinutesGoal = fsProfile?.dailyMinutesGoal ?: 60,
                studyBio = fsProfile?.studyBio ?: "",
                streakDays = fsProfile?.streakDays ?: 0,
                xpPoints = fsProfile?.xpPoints ?: 0,
                readinessScore = fsProfile?.readinessScore ?: 0,
            )

            val importedQuestions = importedDocs.map { d ->
                ExamQuestion(
                    id = d.id,
                    examId = d.examId,
                    year = d.year,
                    subject = d.subject,
                    topic = d.topic,
                    difficulty = d.difficulty,
                    badge = runCatching { QuestionVerificationBadge.valueOf(d.badge) }
                        .getOrDefault(QuestionVerificationBadge.UNVERIFIED),
                    questionEn = d.questionEn,
                    questionTa = d.questionTa.ifBlank { d.questionEn },
                    options = d.options,
                    correctIndex = d.correctIndex,
                    explanation = d.explanation,
                    frequencyCount = d.frequencyCount.coerceAtLeast(1),
                    sourcePaper = d.sourcePaper,
                    contentHash = d.contentHash,
                )
            }

            val masteryItems = progressList.map { p ->
                SubjectMasteryItem(
                    subject = p.subject,
                    progress = (p.masteryPercentage / 100f).coerceIn(0f, 1f),
                    practicedCount = p.questionsPracticed,
                    accuracyPercent = p.masteryPercentage,
                )
            }

            val mistakeEntries = mistakes.map { m ->
                val baseQuestion = resolveQuestionById(m.questionId, importedQuestions)
                    ?: ExamQuestion(
                        id = m.questionId,
                        examId = profile.targetExamId,
                        year = 2024,
                        subject = m.subject,
                        topic = m.topic,
                        difficulty = "Medium",
                        badge = QuestionVerificationBadge.UNVERIFIED,
                        questionEn = "${m.subject}: ${m.topic}",
                        questionTa = "${m.subject}: ${m.topic}",
                        options = listOf("Option A", "Option B", "Option C", "Option D"),
                        correctIndex = 0,
                        explanation = m.mistakeReason,
                        frequencyCount = 1,
                        sourcePaper = "Practice Session",
                    )
                MistakeEntry(
                    id = m.id,
                    question = baseQuestion,
                    lastWrongIndex = m.lastWrongIndex,
                    errorCount = m.mistakeCount,
                    mistakeReason = m.mistakeReason,
                    lastAttempted = if (m.masteryStatus == "RESOLVED") "Resolved" else "Logged",
                    isResolved = m.masteryStatus == "RESOLVED",
                )
            }

            val revisionCards = revisions.map { r ->
                RevisionFlashcard(
                    id = r.id,
                    subject = r.subject,
                    topic = r.topic,
                    examTag = r.examTag,
                    bucket = when (r.bucket) {
                        "OVERDUE" -> RevisionBucket.OVERDUE
                        "UPCOMING" -> RevisionBucket.UPCOMING
                        else -> RevisionBucket.DUE_TODAY
                    },
                    prompt = r.prompt,
                    answer = r.answer,
                    memoryTip = r.memoryTip,
                    lastRating = r.lastRating?.let { runCatching { ConfidenceRating.valueOf(it) }.getOrNull() },
                )
            }

            val achievementBadges = achievements.map { a ->
                AchievementBadge(
                    id = a.id,
                    title = a.title,
                    subtitle = a.subtitle,
                    milestone = a.milestone,
                    progress = 1f,
                    unlocked = true,
                    xpReward = a.xpEarned,
                )
            }

            val chatHistory = aiDocs.map { m ->
                ChatMessage(
                    id = m.id,
                    isUser = m.role.equals("user", ignoreCase = true),
                    text = m.text,
                    timestamp = m.createdAt?.toDate()?.let {
                        android.text.format.DateFormat.format("h:mm a", it).toString()
                    } ?: "Synced",
                    tag = m.tag,
                    isError = m.isError,
                    citations = m.citations.mapNotNull { mapCitationFromMap(it) },
                    searchQueries = m.searchQueries,
                    webSearchUsed = m.webSearchUsed || m.citations.isNotEmpty(),
                )
            }

            RealStudentWorkspaceSnapshot(
                profile = profile,
                preferredLanguage = if (fsProfile?.preferredLanguage == "TAMIL") AppLanguage.TAMIL else AppLanguage.ENGLISH,
                questionsPracticed = questionsTotal,
                testsCompleted = fsProfile?.testsCompleted ?: sessions.count { it.status == "COMPLETED" },
                studyTimeSeconds = fsProfile?.studyTimeSeconds ?: progressList.sumOf { it.studyTimeSeconds },
                averageAccuracy = avgAccuracy,
                subjectMastery = masteryItems,
                completedSessions = sessions.filter { it.status == "COMPLETED" },
                mistakes = mistakeEntries,
                flashcards = revisionCards,
                achievements = achievementBadges,
                aiMessages = chatHistory,
                importedPyqs = importedQuestions,
            )
        }
    }

    private fun observeUserProfile(uid: String, fallbackAccount: AuthenticatedAccount): Flow<FirestoreUserProfile?> = callbackFlow {
        val reg = userDoc(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    close(error)
                }
                return@addSnapshotListener
            }
            val parsed = snap?.toObject(FirestoreUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            trySend(
                parsed ?: FirestoreUserProfile(
                    userId = uid,
                    name = fallbackAccount.name,
                    email = fallbackAccount.email,
                ),
            )
        }
        awaitClose { reg.remove() }
    }

    private fun observeProgress(uid: String): Flow<List<FirestoreTopicProgress>> = callbackFlow {
        val reg = progressCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreTopicProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeSessions(uid: String): Flow<List<FirestoreTestSession>> = callbackFlow {
        val reg = sessionsCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreTestSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.updatedAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeMistakes(uid: String): Flow<List<FirestoreMistakeRecord>> = callbackFlow {
        val reg = mistakesCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreMistakeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.updatedAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeRevisions(uid: String): Flow<List<FirestoreRevisionCard>> = callbackFlow {
        val reg = revisionsCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreRevisionCard::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeAchievements(uid: String): Flow<List<FirestoreAchievement>> = callbackFlow {
        val reg = achievementsCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreAchievement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeAiMessages(uid: String): Flow<List<FirestoreAiMessage>> = callbackFlow {
        val reg = aiMessagesCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreAiMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedWith(
                compareBy<FirestoreAiMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    .thenBy { it.createdAt?.nanoseconds ?: 0 }
                    .thenBy { it.id },
            ) ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    private fun observeImportedPyqs(uid: String): Flow<List<FirestoreImportedPyq>> = callbackFlow {
        val reg = importedPyqsCol(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(FirestoreImportedPyq::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    override suspend fun saveAiMessageTurn(
        account: AuthenticatedAccount,
        userMessage: ChatMessage,
        assistantMessage: ChatMessage,
        language: AppLanguage,
        targetExamId: String,
    ): Result<Unit> {
        if (account.provider == AuthProviderKind.BACKEND_REST) {
            triggerRestRefresh()
            return Result.success(Unit)
        }
        val uid = account.uid
        val path = "users/$uid/ai_messages"
        val langStr = if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH"
        val safeExam = targetExamId.trim().ifBlank { "tnpsc" }.take(40)
        val safeUserText = userMessage.text.trim().ifBlank { "Question" }.take(6000)
        val safeAssistantText = assistantMessage.text.trim().ifBlank { "Response" }.take(8000)
        return try {
            ensureAccountInitialized(account).getOrThrow()
            val uId = sanitizeDocId(userMessage.id)
            val aId = sanitizeDocId(assistantMessage.id)
            aiMessagesCol(uid).document(uId).set(
                mapOf(
                    "userId" to uid,
                    "role" to "USER",
                    "text" to safeUserText,
                    "tag" to "Student",
                    "language" to langStr,
                    "examId" to safeExam,
                    "isError" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            val serializedCitations = assistantMessage.citations
                .filter { it.url.startsWith("https://") || it.url.startsWith("http://") }
                .take(8)
                .map { c ->
                    mapOf(
                        "title" to c.title.trim().ifBlank { c.domain }.ifBlank { "Verified Source" }.take(160),
                        "url" to c.url.trim().take(600),
                        "domain" to c.domain.trim().ifBlank { "web" }.take(120),
                        "tier" to c.tier.name,
                    )
                }
            val safeQueries = assistantMessage.searchQueries
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(6)
                .map { it.take(140) }
            aiMessagesCol(uid).document(aId).set(
                mapOf(
                    "userId" to uid,
                    "role" to "ASSISTANT",
                    "text" to safeAssistantText,
                    "tag" to (assistantMessage.tag?.trim()?.ifBlank { "Gemini AI" } ?: "Gemini AI").take(120),
                    "language" to langStr,
                    "examId" to safeExam,
                    "isError" to assistantMessage.isError,
                    "citations" to serializedCitations,
                    "searchQueries" to safeQueries,
                    "webSearchUsed" to assistantMessage.webSearchUsed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun clearAiMessages(account: AuthenticatedAccount): Result<Unit> {
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.clearAiMessages()
                if (!res.isSuccessful) error("Could not clear chat history (${res.code()})")
                triggerRestRefresh()
                Unit
            }
        }
        val uid = account.uid
        val path = "users/$uid/ai_messages"
        return try {
            val snap = aiMessagesCol(uid).get().await()
            snap.documents.forEach { doc -> doc.reference.delete().await() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.DELETE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun saveImportedPyqs(
        account: AuthenticatedAccount,
        questions: List<ExamQuestion>,
    ): Result<Unit> {
        if (questions.isEmpty()) return Result.success(Unit)
        if (account.provider == AuthProviderKind.BACKEND_REST) {
            triggerRestRefresh()
            return Result.success(Unit)
        }
        val uid = account.uid
        val path = "users/$uid/imported_pyqs"
        return try {
            ensureAccountInitialized(account).getOrThrow()
            for (q in questions) {
                val docId = sanitizeDocId(q.id)
                val safeExamId = q.examId.trim().ifBlank { "tnpsc" }.take(40)
                val safeQuestionEn = q.questionEn.trim().ifBlank { "Imported Question" }.take(2000)
                val safeQuestionTa = q.questionTa.trim().ifBlank { safeQuestionEn }.take(2000)
                val cleanOpts = q.options
                    .map { it.trim().take(400) }
                    .filter { it.isNotEmpty() }
                    .take(6)
                    .let { list ->
                        when {
                            list.size >= 2 -> list
                            list.size == 1 -> list + "Option B"
                            else -> listOf("Option A", "Option B")
                        }
                    }
                val safeHash = q.contentHash.trim()
                    .ifBlank { PyqImportRepository.computeContentHash(safeExamId, safeQuestionEn) }
                    .let { if (it.length < 16) PyqImportRepository.computeContentHash(safeExamId, safeQuestionEn) else it }
                    .take(64)
                importedPyqsCol(uid).document(docId).set(
                    mapOf(
                        "userId" to uid,
                        "examId" to safeExamId,
                        "year" to q.year.coerceIn(1980, 2030),
                        "subject" to q.subject.trim().ifBlank { "General Studies" }.take(100),
                        "topic" to q.topic.trim().ifBlank { "Imported Topic" }.take(120),
                        "difficulty" to q.difficulty.trim().ifBlank { "Medium" }.take(24),
                        "badge" to q.badge.name,
                        "questionEn" to safeQuestionEn,
                        "questionTa" to safeQuestionTa,
                        "options" to cleanOpts,
                        "correctIndex" to q.correctIndex.coerceIn(0, cleanOpts.lastIndex),
                        "explanation" to q.explanation.trim().take(2000),
                        "frequencyCount" to q.frequencyCount.coerceAtLeast(1),
                        "sourcePaper" to q.sourcePaper.trim().ifBlank { "Imported Paper" }.take(160),
                        "contentHash" to safeHash,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun updateImportedPyqBadge(
        account: AuthenticatedAccount,
        questionId: String,
        badge: QuestionVerificationBadge,
    ): Result<Unit> {
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.verifyPyqBadge(questionId, VerifyPyqBadgeRequestDto(badge.name))
                if (!res.isSuccessful) error("Could not update verification badge (${res.code()})")
                triggerRestRefresh()
                Unit
            }
        }
        val uid = account.uid
        val docId = sanitizeDocId(questionId)
        val path = "users/$uid/imported_pyqs/$docId"
        return try {
            importedPyqsCol(uid).document(docId).update(
                mapOf(
                    "badge" to badge.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun updateProfile(
        account: AuthenticatedAccount,
        name: String,
        email: String,
        targetExamId: String,
        dailyQuestions: Int,
        dailyMinutes: Int,
        bio: String,
        language: AppLanguage,
    ): Result<Unit> {
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.updateProfile(
                    ProfilePatchRequestDto(
                        name = name.trim().take(100),
                        preferredLanguage = if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH",
                        targetExamId = targetExamId,
                        dailyQuestionGoal = dailyQuestions.coerceIn(5, 200),
                        dailyMinutesGoal = dailyMinutes.coerceIn(10, 600),
                        studyBio = bio.take(400),
                    ),
                )
                if (!res.isSuccessful) error("Profile update failed (${res.code()})")
                triggerRestRefresh()
                Unit
            }
        }

        val path = "users/${account.uid}"
        return try {
            ensureAccountInitialized(account).getOrThrow()
            userDoc(account.uid).update(
                mapOf(
                    "name" to name.trim().ifBlank { account.name }.ifBlank { "Aspirant" }.take(100),
                    "email" to email.trim().ifBlank { account.email }.take(160),
                    "targetExamId" to targetExamId.ifBlank { "tnpsc" }.take(40),
                    "dailyQuestionGoal" to dailyQuestions.coerceIn(5, 200),
                    "dailyMinutesGoal" to dailyMinutes.coerceIn(10, 600),
                    "studyBio" to bio.take(400),
                    "preferredLanguage" to if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun selectTargetExam(account: AuthenticatedAccount, examId: String): Result<Unit> {
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.selectExam(SelectExamRequestDto(examId))
                if (!res.isSuccessful) error("Exam switch failed (${res.code()})")
                triggerRestRefresh()
                Unit
            }
        }
        val path = "users/${account.uid}"
        return try {
            ensureAccountInitialized(account).getOrThrow()
            userDoc(account.uid).update(
                mapOf(
                    "targetExamId" to examId.ifBlank { "tnpsc" }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun updateLanguage(account: AuthenticatedAccount, language: AppLanguage): Result<Unit> {
        sessionPreferences.setLanguage(language)
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                service.updateProfile(
                    ProfilePatchRequestDto(
                        preferredLanguage = if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH",
                    ),
                )
                triggerRestRefresh()
                Unit
            }
        }
        val path = "users/${account.uid}"
        return try {
            ensureAccountInitialized(account).getOrThrow()
            userDoc(account.uid).update(
                mapOf(
                    "preferredLanguage" to if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun persistTestResult(
        account: AuthenticatedAccount,
        session: ActiveTestSession,
        targetExamId: String,
    ): Result<Unit> {
        val totalQ = session.questions.size.coerceAtLeast(1)
        val breakdown = session.computeNetScoreBreakdown()
        val correctCount = breakdown.correctCount
        val accuracy = ((correctCount * 100) / totalQ).coerceIn(0, 100)
        val netScoreX100 = (breakdown.netScore * 100.0).roundToInt()
        val penaltyX100 = (breakdown.penaltyDeducted * 100.0).roundToInt()
        val elapsedSec = if (session.durationSeconds > 0) {
            (session.durationSeconds - session.remainingSeconds).coerceAtLeast(15)
        } else {
            (totalQ * 30).coerceAtLeast(30)
        }
        val testTypeStr = when (session.mode) {
            QuestionSessionMode.DAILY_TRAINING -> "DAILY_TRAINING"
            QuestionSessionMode.WEEKLY_TEST -> "WEEKLY_TEST"
            QuestionSessionMode.MONTHLY_MOCK -> "MONTHLY_MOCK"
        }

        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val created = service.createTestSession(
                    CreateTestRequestDto(
                        examId = session.examId.ifBlank { targetExamId },
                        testType = testTypeStr,
                        title = session.title.take(160),
                        questionCount = totalQ,
                        timed = session.durationSeconds > 0,
                    ),
                )
                val remoteSession = created.body()?.session ?: error("Could not create backend test session")
                session.questions.forEach { q ->
                    val picked = session.selectedAnswers[q.id]
                    service.saveTestAnswer(
                        remoteSession.id,
                        SaveAnswerRequestDto(
                            questionId = q.id,
                            selectedAnswer = picked,
                            correctAnswer = q.correctIndex,
                            markedForReview = q.id in session.markedForReview,
                        ),
                    )
                }
                val submitRes = service.submitTestSession(remoteSession.id, SubmitTestRequestDto(session.remainingSeconds))
                if (!submitRes.isSuccessful && submitRes.code() != 409) {
                    error("Could not submit backend test (${submitRes.code()})")
                }
                triggerRestRefresh()
                Unit
            }
        }

        if (session.questions.isEmpty()) return Result.success(Unit)
        val uid = account.uid
        val sessionId = sanitizeDocId("ts_${System.currentTimeMillis()}")
        val sessionPath = "users/$uid/test_sessions/$sessionId"
        val safeTargetExamId = targetExamId.trim().ifBlank { "tnpsc" }.take(40)

        return try {
            ensureAccountInitialized(account).getOrThrow()

            val questionIds = session.questions
                .map { it.id.trim().ifBlank { "q_item" }.take(80) }
                .take(200)
            val markedList = session.markedForReview
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(200)
                .map { it.take(80) }
            val sessionPayload = hashMapOf<String, Any>(
                "userId" to uid,
                "examId" to session.examId.trim().ifBlank { safeTargetExamId }.take(40),
                "testType" to testTypeStr,
                "title" to session.title.trim().ifBlank { "Practice Session" }.take(160),
                "status" to "COMPLETED",
                "totalQuestions" to totalQ.coerceIn(1, 200),
                "correctCount" to correctCount.coerceIn(0, totalQ.coerceIn(1, 200)),
                "score" to netScoreX100.coerceAtLeast(0),
                "accuracy" to accuracy,
                "netScoreX100" to netScoreX100,
                "penaltyDeductedX100" to penaltyX100.coerceAtLeast(0),
                "patternVerified" to breakdown.isPatternVerified,
                "durationSeconds" to session.durationSeconds.coerceAtLeast(0),
                "remainingSeconds" to session.remainingSeconds.coerceAtLeast(0),
                "questionIds" to questionIds,
                "selectedAnswers" to session.selectedAnswers,
                "markedForReview" to markedList,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            sessionsCol(uid).document(sessionId).set(sessionPayload).await()

            val grouped = session.questions.groupBy { it.subject.trim().ifBlank { "General Studies" } }
            val perSubjectSeconds = (elapsedSec / grouped.size.coerceAtLeast(1)).coerceAtLeast(15)
            for ((rawSubject, qs) in grouped) {
                val safeSubject = rawSubject.take(100)
                val subjCorrect = qs.count { q -> session.selectedAnswers[q.id] == q.correctIndex }
                val progressDocId = sanitizeDocId("${safeTargetExamId}_$safeSubject")
                val pRef = progressCol(uid).document(progressDocId)
                val existing = pRef.get().await()
                if (!existing.exists()) {
                    val mastery = ((subjCorrect * 100) / qs.size.coerceAtLeast(1)).coerceIn(0, 100)
                    pRef.set(
                        mapOf(
                            "userId" to uid,
                            "examId" to safeTargetExamId,
                            "subject" to safeSubject,
                            "completedTopics" to if (subjCorrect > 0) 1 else 0,
                            "masteryPercentage" to mastery,
                            "questionsPracticed" to qs.size,
                            "correctCount" to subjCorrect,
                            "studyTimeSeconds" to perSubjectSeconds,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                } else {
                    val prevQ = (existing.getLong("questionsPracticed") ?: 0L).toInt()
                    val prevC = (existing.getLong("correctCount") ?: 0L).toInt()
                    val prevCompleted = (existing.getLong("completedTopics") ?: 0L).toInt()
                    val prevTime = (existing.getLong("studyTimeSeconds") ?: 0L).toInt()
                    val newQ = prevQ + qs.size
                    val newC = prevC + subjCorrect
                    val newMastery = ((newC * 100) / newQ.coerceAtLeast(1)).coerceIn(0, 100)
                    pRef.update(
                        mapOf(
                            "completedTopics" to (prevCompleted + if (subjCorrect > 0) 1 else 0),
                            "masteryPercentage" to newMastery,
                            "questionsPracticed" to newQ,
                            "correctCount" to newC,
                            "studyTimeSeconds" to (prevTime + perSubjectSeconds),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                }
            }

            for (q in session.questions) {
                val picked = session.selectedAnswers[q.id]
                if (picked != null && picked != q.correctIndex) {
                    val baseId = extractBaseQuestionId(q.id).trim().ifBlank { "q_item" }
                    val mistakeDocId = sanitizeDocId("m_$baseId")
                    val mRef = mistakesCol(uid).document(mistakeDocId)
                    val existing = mRef.get().await()
                    if (!existing.exists()) {
                        mRef.set(
                            mapOf(
                                "userId" to uid,
                                "questionId" to baseId.take(80),
                                "subject" to q.subject.trim().ifBlank { "General Studies" }.take(100),
                                "topic" to q.topic.trim().ifBlank { "General" }.take(120),
                                "lastWrongIndex" to picked.coerceIn(0, 10),
                                "mistakeCount" to 1,
                                "mistakeReason" to "Incorrect in ${session.title}".take(400),
                                "masteryStatus" to "ACTIVE",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        ).await()
                    } else {
                        val prevCount = (existing.getLong("mistakeCount") ?: 1L).toInt()
                        mRef.update(
                            mapOf(
                                "lastWrongIndex" to picked.coerceIn(0, 10),
                                "mistakeCount" to (prevCount + 1),
                                "masteryStatus" to "ACTIVE",
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        ).await()
                    }
                }
            }

            val uSnap = userDoc(uid).get().await()
            val prevQ = (uSnap.getLong("questionsPracticed") ?: 0L).toInt()
            val prevTests = (uSnap.getLong("testsCompleted") ?: 0L).toInt()
            val prevXp = (uSnap.getLong("xpPoints") ?: 0L).toInt()
            val prevStreak = (uSnap.getLong("streakDays") ?: 0L).toInt()
            val prevTime = (uSnap.getLong("studyTimeSeconds") ?: 0L).toInt()
            val earnedXp = 25 + (correctCount * 5)

            var bonusAchievementXp = 0
            val firstSprintRef = achievementsCol(uid).document("first_sprint")
            if (!firstSprintRef.get().await().exists()) {
                firstSprintRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to "First Sprint Completed",
                        "subtitle" to "Completed your first evaluated practice test",
                        "milestone" to "1 / 1 test finished",
                        "xpEarned" to 50,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
                bonusAchievementXp += 50
            }
            if (accuracy >= 80) {
                val sharpShooterRef = achievementsCol(uid).document("sharp_accuracy_80")
                if (!sharpShooterRef.get().await().exists()) {
                    sharpShooterRef.set(
                        mapOf(
                            "userId" to uid,
                            "title" to "80%+ Precision",
                            "subtitle" to "Scored 80% or higher in an evaluated session",
                            "milestone" to "$accuracy% accuracy achieved",
                            "xpEarned" to 100,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        ),
                    ).await()
                    bonusAchievementXp += 100
                }
            }

            val newTests = prevTests + 1
            val newQuestions = prevQ + totalQ
            val newReadiness = ((accuracy * 0.7) + (newTests * 5).coerceAtMost(30)).toInt().coerceIn(0, 100)

            userDoc(uid).update(
                mapOf(
                    "questionsPracticed" to newQuestions,
                    "testsCompleted" to newTests,
                    "xpPoints" to (prevXp + earnedXp + bonusAchievementXp),
                    "streakDays" to prevStreak.coerceAtLeast(1),
                    "readinessScore" to newReadiness,
                    "studyTimeSeconds" to (prevTime + elapsedSec),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, sessionPath) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun retryMistake(
        account: AuthenticatedAccount,
        entry: MistakeEntry,
        selectedOption: Int,
    ): Result<Boolean> {
        val resolved = selectedOption == entry.question.correctIndex
        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.retryMistake(entry.id, RetryMistakeRequestDto(selectedOption))
                if (!res.isSuccessful) error("Could not update mistake")
                triggerRestRefresh()
                res.body()?.resolved ?: resolved
            }
        }
        val path = "users/${account.uid}/mistakes/${entry.id}"
        return try {
            val mRef = mistakesCol(account.uid).document(entry.id)
            if (resolved) {
                mRef.update(
                    mapOf(
                        "masteryStatus" to "RESOLVED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                mRef.update(
                    mapOf(
                        "lastWrongIndex" to selectedOption.coerceIn(0, 10),
                        "mistakeCount" to (entry.errorCount + 1),
                        "masteryStatus" to "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun addRevisionCard(
        account: AuthenticatedAccount,
        question: ExamQuestion,
    ): Result<RevisionFlashcard> {
        val baseId = extractBaseQuestionId(question.id)
        val cardId = sanitizeDocId("fc_$baseId")
        val answerText = question.options.getOrElse(question.correctIndex) { "" }
            .ifBlank { question.explanation }
            .ifBlank { "Review concept" }
        val card = RevisionFlashcard(
            id = cardId,
            subject = question.subject,
            topic = question.topic,
            examTag = question.examId.uppercase(),
            bucket = RevisionBucket.DUE_TODAY,
            prompt = question.questionEn,
            answer = answerText,
            memoryTip = question.explanation,
        )

        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.createRevision(
                    CreateRevisionRequestDto(
                        subject = card.subject,
                        topic = card.topic,
                        examTag = card.examTag,
                        prompt = card.prompt,
                        answer = card.answer,
                        memoryTip = card.memoryTip,
                    ),
                )
                if (!res.isSuccessful) error("Could not save revision card")
                triggerRestRefresh()
                val dto = res.body()?.revision
                if (dto != null && dto.id.isNotBlank()) card.copy(id = dto.id) else card
            }
        }

        val path = "users/${account.uid}/revisions/$cardId"
        return try {
            ensureAccountInitialized(account).getOrThrow()
            val ref = revisionsCol(account.uid).document(cardId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to account.uid,
                        "subject" to card.subject.take(100),
                        "topic" to card.topic.take(120),
                        "examTag" to card.examTag.ifBlank { "GENERAL" }.take(60),
                        "prompt" to card.prompt.take(1000),
                        "answer" to card.answer.take(1500),
                        "memoryTip" to card.memoryTip.take(1000),
                        "bucket" to "DUE_TODAY",
                        "reviewIntervalDays" to 1,
                        "confidenceScore" to 0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(card)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, path) }.exceptionOrNull() ?: e)
        }
    }

    override suspend fun rateRevisionCard(
        account: AuthenticatedAccount,
        card: RevisionFlashcard,
        rating: ConfidenceRating,
    ): Result<Unit> {
        val nextBucket = when (rating) {
            ConfidenceRating.AGAIN -> "OVERDUE"
            ConfidenceRating.HARD -> "DUE_TODAY"
            ConfidenceRating.GOOD, ConfidenceRating.EASY -> "UPCOMING"
        }
        val intervalDays = when (rating) {
            ConfidenceRating.AGAIN -> 0
            ConfidenceRating.HARD -> 1
            ConfidenceRating.GOOD -> 3
            ConfidenceRating.EASY -> 7
        }
        val confidence = when (rating) {
            ConfidenceRating.AGAIN -> 25
            ConfidenceRating.HARD -> 55
            ConfidenceRating.GOOD -> 80
            ConfidenceRating.EASY -> 95
        }

        val service = apiService
        if (account.provider == AuthProviderKind.BACKEND_REST && service != null) {
            return runCatching {
                val res = service.rateRevision(card.id, RateRevisionRequestDto(rating.name))
                if (!res.isSuccessful) error("Could not update confidence")
                triggerRestRefresh()
                Unit
            }
        }

        val path = "users/${account.uid}/revisions/${card.id}"
        return try {
            revisionsCol(account.uid).document(card.id).update(
                mapOf(
                    "bucket" to nextBucket,
                    "reviewIntervalDays" to intervalDays,
                    "confidenceScore" to confidence,
                    "lastRating" to rating.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, path) }.exceptionOrNull() ?: e)
        }
    }

    private suspend fun fetchRestWorkspaceSnapshot(account: AuthenticatedAccount): RealStudentWorkspaceSnapshot {
        val service = apiService
        val dto = account.initialBackendUser
        val fallbackProfile = StudentProfile(
            name = dto?.name ?: account.name,
            email = dto?.email ?: account.email,
            targetExamId = dto?.targetExamId ?: "tnpsc",
            dailyQuestionGoal = dto?.dailyQuestionGoal ?: 20,
            dailyMinutesGoal = dto?.dailyMinutesGoal ?: 60,
            studyBio = dto?.studyBio ?: "",
            streakDays = dto?.streakDays ?: 0,
            xpPoints = dto?.xpPoints ?: 0,
            readinessScore = 0,
        )
        if (service == null) {
            return RealStudentWorkspaceSnapshot(
                profile = fallbackProfile,
                preferredLanguage = AppLanguage.ENGLISH,
                questionsPracticed = 0,
                testsCompleted = 0,
                studyTimeSeconds = 0,
                averageAccuracy = 0,
                subjectMastery = emptyList(),
                completedSessions = emptyList(),
                mistakes = emptyList(),
                flashcards = emptyList(),
                achievements = emptyList(),
                aiMessages = emptyList(),
                importedPyqs = emptyList(),
            )
        }

        val dash = runCatching { service.getDashboard().body() }.getOrNull()
        val mistakesList = runCatching { service.getMistakes().body()?.mistakes }.getOrNull().orEmpty()
        val revisionsList = runCatching { service.getRevisions().body()?.revisions }.getOrNull().orEmpty()
        val achievementsList = runCatching { service.getAchievements().body()?.achievements }.getOrNull().orEmpty()
        val aiMessagesList = runCatching { service.getAiMessages().body()?.messages }.getOrNull().orEmpty()
        val pyqList = runCatching { service.getPyqs().body()?.questions }.getOrNull().orEmpty()

        val user = dash?.user ?: dto
        val metrics = dash?.metrics
        val profile = StudentProfile(
            name = user?.name ?: account.name,
            email = user?.email ?: account.email,
            targetExamId = user?.targetExamId ?: "tnpsc",
            dailyQuestionGoal = user?.dailyQuestionGoal ?: 20,
            dailyMinutesGoal = user?.dailyMinutesGoal ?: 60,
            studyBio = user?.studyBio ?: "",
            streakDays = metrics?.streakDays ?: user?.streakDays ?: 0,
            xpPoints = metrics?.xpPoints ?: user?.xpPoints ?: 0,
            readinessScore = metrics?.readinessScore ?: 0,
        )

        val starterIds = ExamCatalogData.starterQuestions.map { it.id }.toSet()
        val importedQuestions = pyqList.filter { it.id !in starterIds }.map { q ->
            val rawBadge = q.badge.ifBlank { q.verificationStatus }.ifBlank { "UNVERIFIED" }
            ExamQuestion(
                id = q.id,
                examId = q.examId,
                year = q.year,
                subject = q.subject,
                topic = q.topic,
                difficulty = q.difficulty,
                badge = runCatching { QuestionVerificationBadge.valueOf(rawBadge) }
                    .getOrDefault(QuestionVerificationBadge.UNVERIFIED),
                questionEn = q.questionEn,
                questionTa = q.questionTa.ifBlank { q.questionEn },
                options = q.options,
                correctIndex = q.correctIndex,
                explanation = q.explanation,
                frequencyCount = q.frequencyCount.coerceAtLeast(1),
                sourcePaper = q.source.ifBlank { q.sourcePaper },
                contentHash = q.contentHash,
            )
        }

        val mastery = dash?.subjectProgress.orEmpty().map { p ->
            SubjectMasteryItem(
                subject = p.subject,
                progress = (p.masteryPercentage / 100f).coerceIn(0f, 1f),
                practicedCount = p.questionsPracticed,
                accuracyPercent = p.masteryPercentage,
            )
        }

        val completed = dash?.recentSessions.orEmpty().map { s ->
            FirestoreTestSession(
                id = s.id,
                userId = account.uid,
                examId = s.examId,
                testType = s.testType,
                title = s.title,
                status = s.status,
                totalQuestions = s.totalQuestions,
                correctCount = s.correctCount,
                score = s.score,
                accuracy = s.accuracy,
                netScoreX100 = s.netScoreX100,
                penaltyDeductedX100 = s.penaltyDeductedX100,
                patternVerified = s.patternVerified,
                durationSeconds = s.durationSeconds,
                remainingSeconds = s.remainingSeconds,
                questionIds = s.questionIds,
            )
        }

        val mistakes = mistakesList.map { m ->
            val q = resolveQuestionById(m.questionId, importedQuestions) ?: ExamQuestion(
                id = m.questionId,
                examId = profile.targetExamId,
                year = 2024,
                subject = "General Studies",
                topic = "Review",
                difficulty = "Medium",
                badge = QuestionVerificationBadge.UNVERIFIED,
                questionEn = "Question ${m.questionId}",
                questionTa = "Question ${m.questionId}",
                options = listOf("Option A", "Option B", "Option C", "Option D"),
                correctIndex = 0,
                explanation = m.mistakeReason,
                frequencyCount = 1,
                sourcePaper = "Practice Session",
            )
            MistakeEntry(
                id = m.id,
                question = q,
                lastWrongIndex = m.lastWrongIndex,
                errorCount = m.mistakeCount,
                mistakeReason = m.mistakeReason,
                lastAttempted = if (m.masteryStatus == "RESOLVED") "Resolved" else "Logged",
                isResolved = m.masteryStatus == "RESOLVED",
            )
        }

        val flashcards = revisionsList.map { r ->
            RevisionFlashcard(
                id = r.id,
                subject = r.subject,
                topic = r.topic,
                examTag = r.examTag,
                bucket = when (r.bucket) {
                    "OVERDUE" -> RevisionBucket.OVERDUE
                    "UPCOMING" -> RevisionBucket.UPCOMING
                    else -> RevisionBucket.DUE_TODAY
                },
                prompt = r.prompt,
                answer = r.answer,
                memoryTip = r.memoryTip,
                lastRating = r.lastRating?.let { runCatching { ConfidenceRating.valueOf(it) }.getOrNull() },
            )
        }

        val achievements = achievementsList.map { a ->
            AchievementBadge(
                id = a.id,
                title = a.title,
                subtitle = a.subtitle,
                milestone = a.milestone,
                progress = 1f,
                unlocked = true,
                xpReward = a.xpEarned,
            )
        }

        val chatHistory = aiMessagesList.map { m ->
            ChatMessage(
                id = m.id,
                isUser = m.role.equals("user", ignoreCase = true),
                text = m.text.ifBlank { m.content },
                timestamp = "Synced",
                tag = m.tag,
                isError = m.isError,
                citations = m.citations.mapNotNull { dto ->
                    val url = dto.url.trim()
                    if (!url.startsWith("https://") && !url.startsWith("http://")) return@mapNotNull null
                    SearchCitation(
                        title = dto.title.ifBlank { dto.domain }.ifBlank { "Verified Source" },
                        url = url,
                        domain = dto.domain,
                        tier = runCatching { SourceAuthorityTier.valueOf(dto.tier) }
                            .getOrDefault(SourceAuthorityTier.VERIFIED_WEB),
                    )
                },
                searchQueries = m.searchQueries,
                webSearchUsed = m.webSearchUsed || m.citations.isNotEmpty(),
            )
        }

        return RealStudentWorkspaceSnapshot(
            profile = profile,
            preferredLanguage = if (user?.preferredLanguage == "TAMIL") AppLanguage.TAMIL else AppLanguage.ENGLISH,
            questionsPracticed = metrics?.questionsPracticed ?: 0,
            testsCompleted = metrics?.testsCompleted ?: 0,
            studyTimeSeconds = metrics?.studyTimeSeconds ?: 0,
            averageAccuracy = metrics?.averageAccuracy ?: 0,
            subjectMastery = mastery,
            completedSessions = completed,
            mistakes = mistakes,
            flashcards = flashcards,
            achievements = achievements,
            aiMessages = chatHistory,
            importedPyqs = importedQuestions,
        )
    }

    private fun resolveQuestionById(questionId: String, imported: List<ExamQuestion>): ExamQuestion? {
        val baseId = extractBaseQuestionId(questionId)
        val combined = imported + ExamCatalogData.starterQuestions
        return combined.find { it.id == questionId || it.id == baseId }
    }

    private fun extractBaseQuestionId(id: String): String {
        val match = Regex("_(q\\d+|imp_[a-zA-Z0-9_-]+)$").find(id)
        return match?.groupValues?.getOrNull(1) ?: id
    }

    private fun mapCitationFromMap(raw: Map<String, String>): SearchCitation? {
        val url = raw["url"]?.trim().orEmpty()
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        val domain = raw["domain"]?.trim().orEmpty()
        val title = raw["title"]?.trim().orEmpty().ifBlank { domain }.ifBlank { "Verified Source" }
        val tier = runCatching { SourceAuthorityTier.valueOf(raw["tier"].orEmpty()) }
            .getOrDefault(SourceAuthorityTier.VERIFIED_WEB)
        return SearchCitation(title = title, url = url, domain = domain, tier = tier)
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }
    }
}
