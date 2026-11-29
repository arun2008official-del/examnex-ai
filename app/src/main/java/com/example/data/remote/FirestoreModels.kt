package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "Aspirant",
    val email: String = "",
    val photoUrl: String? = null,
    val preferredLanguage: String = "ENGLISH",
    val targetExamId: String = "tnpsc",
    val dailyQuestionGoal: Int = 20,
    val dailyMinutesGoal: Int = 60,
    val studyBio: String = "",
    val questionsPracticed: Int = 0,
    val testsCompleted: Int = 0,
    val xpPoints: Int = 0,
    val streakDays: Int = 0,
    val readinessScore: Int = 0,
    val studyTimeSeconds: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("name", name.trim().ifBlank { "Aspirant" }.take(100))
        put("email", email.trim().take(160))
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(500)) }
        put("preferredLanguage", if (preferredLanguage in setOf("ENGLISH", "TAMIL")) preferredLanguage else "ENGLISH")
        put("targetExamId", targetExamId.ifBlank { "tnpsc" }.take(40))
        put("dailyQuestionGoal", dailyQuestionGoal.coerceIn(5, 200))
        put("dailyMinutesGoal", dailyMinutesGoal.coerceIn(10, 600))
        put("studyBio", studyBio.take(400))
        put("questionsPracticed", 0)
        put("testsCompleted", 0)
        put("xpPoints", 0)
        put("streakDays", 0)
        put("readinessScore", 0)
        put("studyTimeSeconds", 0)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreTopicProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val examId: String = "tnpsc",
    val subject: String = "",
    val completedTopics: Int = 0,
    val masteryPercentage: Int = 0,
    val questionsPracticed: Int = 0,
    val correctCount: Int = 0,
    val studyTimeSeconds: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreTestSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val examId: String = "tnpsc",
    val testType: String = "DAILY_TRAINING",
    val title: String = "",
    val status: String = "IN_PROGRESS",
    val totalQuestions: Int = 0,
    val correctCount: Int = 0,
    val score: Int = 0,
    val accuracy: Int = 0,
    val netScoreX100: Int = 0,
    val penaltyDeductedX100: Int = 0,
    val patternVerified: Boolean = false,
    val durationSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val questionIds: List<String> = emptyList(),
    val selectedAnswers: Map<String, Int> = emptyMap(),
    val markedForReview: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreMistakeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val questionId: String = "",
    val subject: String = "",
    val topic: String = "",
    val lastWrongIndex: Int = 0,
    val mistakeCount: Int = 1,
    val mistakeReason: String = "",
    val masteryStatus: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreRevisionCard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val topic: String = "",
    val examTag: String = "",
    val prompt: String = "",
    val answer: String = "",
    val memoryTip: String = "",
    val bucket: String = "DUE_TODAY",
    val reviewIntervalDays: Int = 0,
    val confidenceScore: Int = 0,
    val lastRating: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreAchievement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subtitle: String = "",
    val milestone: String = "",
    val xpEarned: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreAiMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "ASSISTANT",
    val text: String = "",
    val tag: String? = null,
    val language: String = "ENGLISH",
    val examId: String = "tnpsc",
    val isError: Boolean = false,
    val citations: List<Map<String, String>> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val webSearchUsed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreImportedPyq(
    @DocumentId val id: String = "",
    val userId: String = "",
    val examId: String = "tnpsc",
    val year: Int = 2024,
    val subject: String = "General Studies",
    val topic: String = "Imported Paper",
    val difficulty: String = "Medium",
    val badge: String = "UNVERIFIED",
    val questionEn: String = "",
    val questionTa: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = "",
    val frequencyCount: Int = 1,
    val sourcePaper: String = "",
    val contentHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
