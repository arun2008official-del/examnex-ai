package com.example.data.remote

import com.squareup.moshi.JsonClass
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class ApiErrorDto(
    val error: String? = null,
    val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String = "",
    val name: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val emailVerified: Boolean = false,
    val preferredLanguage: String = "ENGLISH",
    val targetExamId: String = "tnpsc",
    val dailyQuestionGoal: Int = 20,
    val dailyMinutesGoal: Int = 60,
    val studyBio: String = "",
    val streakDays: Int = 0,
    val xpPoints: Int = 0,
    val createdAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    val token: String = "",
    val user: AuthUserDto = AuthUserDto(),
)

@JsonClass(generateAdapter = true)
data class UserEnvelopeDto(
    val user: AuthUserDto = AuthUserDto(),
)

@JsonClass(generateAdapter = true)
data class MessageResponseDto(
    val message: String = "",
)

@JsonClass(generateAdapter = true)
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class LoginRequestDto(
    val email: String,
    val password: String,
)

@JsonClass(generateAdapter = true)
data class GoogleLoginRequestDto(
    val idToken: String,
)

@JsonClass(generateAdapter = true)
data class ForgotPasswordRequestDto(
    val email: String,
)

@JsonClass(generateAdapter = true)
data class ResetPasswordRequestDto(
    val token: String,
    val newPassword: String,
)

@JsonClass(generateAdapter = true)
data class VerifyEmailRequestDto(
    val token: String,
)

@JsonClass(generateAdapter = true)
data class ProfilePatchRequestDto(
    val name: String? = null,
    val preferredLanguage: String? = null,
    val targetExamId: String? = null,
    val dailyQuestionGoal: Int? = null,
    val dailyMinutesGoal: Int? = null,
    val studyBio: String? = null,
)

@JsonClass(generateAdapter = true)
data class SelectExamRequestDto(
    val examId: String,
)

@JsonClass(generateAdapter = true)
data class DashboardMetricsDto(
    val questionsPracticed: Int = 0,
    val testsCompleted: Int = 0,
    val xpPoints: Int = 0,
    val streakDays: Int = 0,
    val averageAccuracy: Int = 0,
    val readinessScore: Int = 0,
    val studyTimeSeconds: Int = 0,
    val activeMistakesCount: Int = 0,
    val dueRevisionsCount: Int = 0,
    val unlockedAchievementsCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class TopicProgressDto(
    val id: String = "",
    val examId: String = "",
    val subject: String = "",
    val completedTopics: Int = 0,
    val masteryPercentage: Int = 0,
    val questionsPracticed: Int = 0,
    val correctCount: Int = 0,
    val studyTimeSeconds: Int = 0,
)

@JsonClass(generateAdapter = true)
data class TestSessionDto(
    val id: String = "",
    val examId: String = "",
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
)

@JsonClass(generateAdapter = true)
data class DashboardResponseDto(
    val user: AuthUserDto = AuthUserDto(),
    val metrics: DashboardMetricsDto = DashboardMetricsDto(),
    val subjectProgress: List<TopicProgressDto> = emptyList(),
    val recentSessions: List<TestSessionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CreateTestRequestDto(
    val examId: String,
    val testType: String,
    val title: String,
    val questionCount: Int,
    val timed: Boolean,
    val subjectFilter: String? = null,
)

@JsonClass(generateAdapter = true)
data class TestSessionEnvelopeDto(
    val session: TestSessionDto = TestSessionDto(),
)

@JsonClass(generateAdapter = true)
data class SaveAnswerRequestDto(
    val questionId: String,
    val selectedAnswer: Int?,
    val correctAnswer: Int,
    val markedForReview: Boolean,
    val timeSpentSeconds: Int = 0,
)

@JsonClass(generateAdapter = true)
data class SubmitTestRequestDto(
    val remainingSeconds: Int,
)

@JsonClass(generateAdapter = true)
data class MistakeDto(
    val id: String = "",
    val questionId: String = "",
    val lastWrongIndex: Int = 0,
    val mistakeCount: Int = 1,
    val mistakeReason: String = "",
    val masteryStatus: String = "ACTIVE",
)

@JsonClass(generateAdapter = true)
data class MistakesResponseDto(
    val mistakes: List<MistakeDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RetryMistakeRequestDto(
    val selectedAnswer: Int,
)

@JsonClass(generateAdapter = true)
data class RetryMistakeResponseDto(
    val status: Int = 200,
    val resolved: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class RevisionCardDto(
    val id: String = "",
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
)

@JsonClass(generateAdapter = true)
data class RevisionsResponseDto(
    val revisions: List<RevisionCardDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class RevisionEnvelopeDto(
    val revision: RevisionCardDto = RevisionCardDto(),
)

@JsonClass(generateAdapter = true)
data class CreateRevisionRequestDto(
    val subject: String,
    val topic: String,
    val examTag: String,
    val prompt: String,
    val answer: String,
    val memoryTip: String,
)

@JsonClass(generateAdapter = true)
data class RateRevisionRequestDto(
    val rating: String,
)

@JsonClass(generateAdapter = true)
data class AchievementDto(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val milestone: String = "",
    val xpEarned: Int = 0,
)

@JsonClass(generateAdapter = true)
data class AchievementsResponseDto(
    val xpPoints: Int = 0,
    val streakDays: Int = 0,
    val achievements: List<AchievementDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PyqQuestionDto(
    val id: String = "",
    val examId: String = "",
    val year: Int = 2024,
    val subject: String = "",
    val topic: String = "",
    val difficulty: String = "Medium",
    val badge: String = "",
    val verificationStatus: String = "",
    val questionEn: String = "",
    val questionTa: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Int = 0,
    val explanation: String = "",
    val frequencyCount: Int = 1,
    val source: String = "",
    val sourcePaper: String = "",
    val contentHash: String = "",
)

@JsonClass(generateAdapter = true)
data class PyqListResponseDto(
    val questions: List<PyqQuestionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PyqImportRequestDto(
    val examId: String = "tnpsc",
    val fileName: String = "Imported_Paper.txt",
    val fileType: String = "text/plain",
    val mimeType: String = fileType,
    val rawText: String = "",
    val questions: List<PyqQuestionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class PyqImportResponseDto(
    val importedCount: Int = 0,
    val duplicateCount: Int = 0,
    val skippedCount: Int = 0,
    val questions: List<PyqQuestionDto> = emptyList(),
    val importedQuestions: List<PyqQuestionDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class VerifyPyqBadgeRequestDto(
    val badge: String,
    val verificationStatus: String = badge,
)

@JsonClass(generateAdapter = true)
data class TopicTrendDto(
    val topic: String = "",
    val subject: String = "",
    val appearances: Int = 0,
    val trendDelta: String = "",
)

@JsonClass(generateAdapter = true)
data class PyqTrendsResponseDto(
    val trends: List<TopicTrendDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AiTeacherRequestDto(
    val prompt: String,
    val language: String = "ENGLISH",
    val examId: String = "tnpsc",
    val mode: String = "explain",
)

@JsonClass(generateAdapter = true)
data class AiTeacherCitationDto(
    val title: String = "",
    val url: String = "",
    val domain: String = "",
    val tier: String = "VERIFIED_WEB",
)

@JsonClass(generateAdapter = true)
data class AiTeacherMessageDto(
    val id: String = "",
    val role: String = "ASSISTANT",
    val text: String = "",
    val content: String = "",
    val tag: String? = null,
    val language: String = "ENGLISH",
    val examId: String = "tnpsc",
    val isError: Boolean = false,
    val createdAt: String? = null,
    val citations: List<AiTeacherCitationDto> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val webSearchUsed: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class AiMessagesResponseDto(
    val messages: List<AiTeacherMessageDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class AiTeacherReplyResponseDto(
    val reply: String = "",
    val tag: String = "Live Server AI",
    val model: String = "gemini-3.8-flash",
    val userMessage: AiTeacherMessageDto? = null,
    val assistantMessage: AiTeacherMessageDto? = null,
    val citations: List<AiTeacherCitationDto> = emptyList(),
    val searchQueries: List<String> = emptyList(),
    val webSearchUsed: Boolean = false,
    val searchEntryPointHtml: String? = null,
)

interface ExamnexApiService {
    @POST("api/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<AuthResponseDto>

    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequestDto): Response<AuthResponseDto>

    @POST("api/auth/google")
    suspend fun googleLogin(@Body body: GoogleLoginRequestDto): Response<AuthResponseDto>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequestDto): Response<MessageResponseDto>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body body: ResetPasswordRequestDto): Response<MessageResponseDto>

    @POST("api/auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequestDto): Response<MessageResponseDto>

    @POST("api/auth/resend-verification")
    suspend fun resendVerification(): Response<MessageResponseDto>

    @POST("api/auth/logout")
    suspend fun logout(): Response<MessageResponseDto>

    @GET("api/auth/me")
    suspend fun currentUser(): Response<UserEnvelopeDto>

    @PATCH("api/auth/profile")
    suspend fun updateProfile(@Body body: ProfilePatchRequestDto): Response<UserEnvelopeDto>

    @PUT("api/exams/selected")
    suspend fun selectExam(@Body body: SelectExamRequestDto): Response<UserEnvelopeDto>

    @GET("api/dashboard")
    suspend fun getDashboard(): Response<DashboardResponseDto>

    @GET("api/ai/messages")
    suspend fun getAiMessages(): Response<AiMessagesResponseDto>

    @DELETE("api/ai/messages")
    suspend fun clearAiMessages(): Response<MessageResponseDto>

    @POST("api/ai/teacher")
    suspend fun askAiTeacher(@Body body: AiTeacherRequestDto): Response<AiTeacherReplyResponseDto>

    @GET("api/pyq")
    suspend fun getPyqs(
        @Query("examId") examId: String? = null,
        @Query("year") year: String? = null,
        @Query("subject") subject: String? = null,
        @Query("q") query: String? = null,
    ): Response<PyqListResponseDto>

    @GET("api/pyq/trends")
    suspend fun getPyqTrends(@Query("examId") examId: String? = null): Response<PyqTrendsResponseDto>

    @POST("api/pyq/import")
    suspend fun importPyqs(@Body body: PyqImportRequestDto): Response<PyqImportResponseDto>

    @PATCH("api/pyq/{id}/verify")
    suspend fun verifyPyqBadge(
        @Path("id") questionId: String,
        @Body body: VerifyPyqBadgeRequestDto,
    ): Response<Map<String, Any>>

    @POST("api/tests")
    suspend fun createTestSession(@Body body: CreateTestRequestDto): Response<TestSessionEnvelopeDto>

    @POST("api/tests/{id}/answer")
    suspend fun saveTestAnswer(
        @Path("id") sessionId: String,
        @Body body: SaveAnswerRequestDto,
    ): Response<Map<String, Boolean>>

    @POST("api/tests/{id}/submit")
    suspend fun submitTestSession(
        @Path("id") sessionId: String,
        @Body body: SubmitTestRequestDto,
    ): Response<TestSessionEnvelopeDto>

    @GET("api/mistakes")
    suspend fun getMistakes(): Response<MistakesResponseDto>

    @POST("api/mistakes/{id}/retry")
    suspend fun retryMistake(
        @Path("id") mistakeId: String,
        @Body body: RetryMistakeRequestDto,
    ): Response<RetryMistakeResponseDto>

    @GET("api/revision/due")
    suspend fun getRevisions(): Response<RevisionsResponseDto>

    @POST("api/revision")
    suspend fun createRevision(@Body body: CreateRevisionRequestDto): Response<RevisionEnvelopeDto>

    @PATCH("api/revision/{id}/confidence")
    suspend fun rateRevision(
        @Path("id") revisionId: String,
        @Body body: RateRevisionRequestDto,
    ): Response<RevisionEnvelopeDto>

    @GET("api/achievements")
    suspend fun getAchievements(): Response<AchievementsResponseDto>
}

object ExamnexNetworkModule {
    fun createApiService(
        baseUrl: String,
        tokenProvider: () -> String?,
    ): ExamnexApiService? {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) return null
        val normalizedUrl = if (trimmed.endsWith("/")) trimmed else "$trimmed/"

        val authInterceptor = Interceptor { chain ->
            val builder = chain.request().newBuilder()
            val token = tokenProvider()
            if (!token.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }

        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(ExamnexApiService::class.java)
    }
}
