package com.example.model

enum class AppLanguage(val code: String, val label: String, val nativeLabel: String) {
    ENGLISH("en", "English", "English"),
    TAMIL("ta", "Tamil", "தமிழ்"),
}

enum class ExamDifficulty(val label: String) {
    MODERATE("Moderate"),
    HIGH("High"),
    VERY_HIGH("Very High"),
}

enum class ExamGroup(val label: String) {
    ALL("All Exams"),
    CIVIL_SERVICES("Civil Services"),
    STATE_CENTRAL("State & Central"),
    TECHNICAL_MEDICAL("Medical & Tech"),
}

data class ExamMarkingRule(
    val marksPerCorrect: Double = 1.0,
    val negativePerWrong: Double = 0.0,
    val isPatternVerified: Boolean = false,
    val label: String = "Standard +1 / 0 (Unverified pattern)",
)

data class ExamCategory(
    val id: String,
    val name: String,
    val fullName: String,
    val group: ExamGroup,
    val difficulty: ExamDifficulty,
    val durationLabel: String,
    val totalMarks: String,
    val negativeMarking: String,
    val patternSummary: String,
    val subjects: List<String>,
    val syllabusTopics: Map<String, List<String>>,
    val pyqCount: Int,
    val markingRule: ExamMarkingRule = ExamMarkingRule(),
)

enum class QuestionVerificationBadge(val label: String) {
    VERIFIED_PYQ("Verified PYQ"),
    AI_PRACTICE("AI Practice"),
    UNVERIFIED("Unverified"),
}

data class ExamQuestion(
    val id: String,
    val examId: String,
    val year: Int,
    val subject: String,
    val topic: String,
    val difficulty: String,
    val badge: QuestionVerificationBadge,
    val questionEn: String,
    val questionTa: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val frequencyCount: Int,
    val sourcePaper: String,
    val contentHash: String = "",
)

enum class QuestionSessionMode {
    DAILY_TRAINING,
    WEEKLY_TEST,
    MONTHLY_MOCK,
}

enum class AiTeacherStatus(val label: String) {
    LIVE_FIREBASE_GEMINI("Live AI · Gemini"),
    LIVE_BACKEND_GEMINI("Live AI · Server"),
    FALLBACK_OFFLINE("Offline Teacher"),
    SAMPLE_PREVIEW_ONLY("Sample Preview Only"),
    UNAVAILABLE("Live AI Paused"),
}

enum class AiErrorCategory {
    RATE_LIMITED_429,
    QUOTA_RESTRICTED,
    APP_CHECK_OR_AUTH,
    NETWORK_UNAVAILABLE,
    MODEL_UNAVAILABLE,
    TIMEOUT,
    SERVER_NOT_CONFIGURED,
    CONTENT_BLOCKED,
    UNKNOWN,
}

data class AiTeacherFailure(
    val category: AiErrorCategory,
    val studentMessage: String,
    val retryAfterSeconds: Int = 0,
    val canAutoRetry: Boolean = false,
    val suggestFallback: Boolean = true,
)

data class NetScoreBreakdown(
    val correctCount: Int,
    val wrongCount: Int,
    val skippedCount: Int,
    val rawScore: Double,
    val penaltyDeducted: Double,
    val netScore: Double,
    val isPatternVerified: Boolean,
    val ruleSummary: String,
)

data class ActiveTestSession(
    val title: String,
    val subtitle: String,
    val mode: QuestionSessionMode,
    val questions: List<ExamQuestion>,
    val durationSeconds: Int,
    val remainingSeconds: Int,
    val currentIndex: Int = 0,
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val markedForReview: Set<String> = emptySet(),
    val isSubmitted: Boolean = false,
    val examId: String = "tnpsc",
    val markingRule: ExamMarkingRule = ExamMarkingRule(),
    val poolNote: String? = null,
    val isSubmitting: Boolean = false,
) {
    fun computeNetScoreBreakdown(): NetScoreBreakdown {
        val correctCount = questions.count { q -> selectedAnswers[q.id] == q.correctIndex }
        val attemptedCount = questions.count { q -> selectedAnswers.containsKey(q.id) }
        val wrongCount = (attemptedCount - correctCount).coerceAtLeast(0)
        val skippedCount = (questions.size - attemptedCount).coerceAtLeast(0)

        return if (markingRule.isPatternVerified) {
            val raw = roundTwoDecimals(correctCount * markingRule.marksPerCorrect)
            val penalty = roundTwoDecimals(wrongCount * markingRule.negativePerWrong)
            val net = roundTwoDecimals(raw - penalty)
            NetScoreBreakdown(
                correctCount = correctCount,
                wrongCount = wrongCount,
                skippedCount = skippedCount,
                rawScore = raw,
                penaltyDeducted = penalty,
                netScore = net,
                isPatternVerified = true,
                ruleSummary = markingRule.label,
            )
        } else {
            val raw = roundTwoDecimals(correctCount.toDouble())
            NetScoreBreakdown(
                correctCount = correctCount,
                wrongCount = wrongCount,
                skippedCount = skippedCount,
                rawScore = raw,
                penaltyDeducted = 0.0,
                netScore = raw,
                isPatternVerified = false,
                ruleSummary = "Accuracy scoring (+1 / 0 · Negative pattern unverified)",
            )
        }
    }

    private fun roundTwoDecimals(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0
}

data class WeeklyTestItem(
    val id: String,
    val title: String,
    val examName: String,
    val syllabus: String,
    val questionCount: Int,
    val durationMinutes: Int,
    val status: String,
    val scheduledLabel: String,
    val instructions: List<String>,
)

data class MonthlyMockItem(
    val id: String,
    val title: String,
    val examName: String,
    val totalQuestions: Int,
    val durationMinutes: Int,
    val maxMarks: Int,
    val negativeRule: String,
    val instructions: List<String>,
    val previousScorePercent: Int? = null,
    val previousDate: String? = null,
)

data class MistakeEntry(
    val id: String,
    val question: ExamQuestion,
    val lastWrongIndex: Int,
    val errorCount: Int,
    val mistakeReason: String,
    val lastAttempted: String,
    val isResolved: Boolean = false,
)

enum class RevisionBucket(val label: String) {
    DUE_TODAY("Due Today"),
    OVERDUE("Overdue"),
    UPCOMING("Upcoming"),
}

enum class ConfidenceRating(val label: String) {
    AGAIN("Again"),
    HARD("Hard"),
    GOOD("Good"),
    EASY("Easy"),
}

data class RevisionFlashcard(
    val id: String,
    val subject: String,
    val topic: String,
    val examTag: String,
    val bucket: RevisionBucket,
    val prompt: String,
    val answer: String,
    val memoryTip: String,
    val lastRating: ConfidenceRating? = null,
)

enum class SourceAuthorityTier(val labelEn: String, val labelTa: String) {
    OFFICIAL_GOV("Official Gov", "அரசு தளம்"),
    EDUCATIONAL_TRUSTED("Trusted Edu", "கல்வி தளம்"),
    VERIFIED_WEB("Web Source", "வலை ஆதாரம்"),
}

data class SearchCitation(
    val title: String,
    val url: String,
    val domain: String,
    val tier: SourceAuthorityTier = SourceAuthorityTier.VERIFIED_WEB,
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: String,
    val tag: String? = null,
    val isError: Boolean = false,
    val isFallback: Boolean = false,
    val practiceQuestion: ExamQuestion? = null,
    val citations: List<SearchCitation> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val webSearchUsed: Boolean = false,
    val searchEntryPointHtml: String? = null,
)

data class TopicFrequencyTrend(
    val topic: String,
    val subject: String,
    val appearances: Int,
    val trendDelta: String,
)

data class SubjectMasteryItem(
    val subject: String,
    val progress: Float,
    val practicedCount: Int,
    val accuracyPercent: Int,
)

data class AchievementBadge(
    val id: String,
    val title: String,
    val subtitle: String,
    val milestone: String,
    val progress: Float,
    val unlocked: Boolean,
    val xpReward: Int,
)

data class StudentProfile(
    val name: String,
    val email: String,
    val targetExamId: String,
    val dailyQuestionGoal: Int,
    val dailyMinutesGoal: Int,
    val studyBio: String,
    val streakDays: Int,
    val xpPoints: Int,
    val readinessScore: Int,
)

data class NotificationPreferences(
    val dailyMissionReminder: Boolean = true,
    val revisionDueAlert: Boolean = true,
    val weeklyTestAlert: Boolean = true,
    val streakProtection: Boolean = false,
)

data class FaqItem(
    val question: String,
    val answer: String,
)
