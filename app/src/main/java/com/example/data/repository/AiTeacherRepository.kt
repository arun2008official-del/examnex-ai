package com.example.data.repository

import android.util.Log
import com.example.data.remote.AiTeacherCitationDto
import com.example.data.remote.AiTeacherRequestDto
import com.example.data.remote.ExamnexApiService
import com.example.model.AiErrorCategory
import com.example.model.AiTeacherFailure
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.SearchCitation
import com.example.model.SourceAuthorityTier
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.InvalidLocationException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.UnsupportedUserLocationException
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException

private const val TAG = "AiTeacherRepository"
private const val PRIMARY_MODEL_ID = "gemini-3.8-flash"
private const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
private const val MAX_HISTORY_TURNS = 8
private const val MAX_HISTORY_CHARS = 5_500
private const val MAX_PROMPT_CHARS = 4_000
private const val DUPLICATE_GUARD_MS = 1_500L
private const val RESPONSE_CACHE_TTL_MS = 180_000L

data class RawWebSource(
    val title: String,
    val url: String,
    val domain: String = "",
)

data class GroundedModelChunk(
    val text: String = "",
    val webSearchQueries: List<String> = emptyList(),
    val webSources: List<RawWebSource> = emptyList(),
    val searchEntryPointHtml: String? = null,
)

sealed interface AiStreamEvent {
    data class Chunk(
        val accumulatedText: String,
        val tag: String,
        val citations: List<SearchCitation> = emptyList(),
        val searchQueries: List<String> = emptyList(),
        val webSearchUsed: Boolean = false,
    ) : AiStreamEvent

    data class Done(
        val text: String,
        val tag: String,
        val citations: List<SearchCitation> = emptyList(),
        val searchQueries: List<String> = emptyList(),
        val webSearchUsed: Boolean = false,
        val searchEntryPointHtml: String? = null,
    ) : AiStreamEvent
}

class AiTeacherException(
    val failure: AiTeacherFailure,
    cause: Throwable? = null,
) : IllegalStateException(failure.studentMessage, cause)

open class AiTeacherRepository(
    private val apiService: ExamnexApiService? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayMs: suspend (Long) -> Unit = { delay(it) },
) {
    private val systemPromptContent by lazy {
        content {
            text(
                "You are EXAMNEX AI Teacher, a rigorous, supportive competitive exam coach for TNPSC, UPSC, SSC, Railway, Banking, NEET, JEE, Defence, and Teaching Exams. " +
                    "You are equipped with live Google Search grounding. Automatically use Google Search whenever a question involves current affairs, recent exam notifications/dates/cutoffs, RBI policy/budget figures, recent laws/amendments, current officeholders, or facts that benefit from verification. " +
                    "When using Search results, prioritize official Indian and international government sources (.gov.in, .nic.in, rbi.org.in, pib.gov.in, tnpsc.gov.in, upsc.gov.in, ssc.gov.in, nta.ac.in, ibps.in) and trusted educational sources (.ac.in, .edu, ncert.nic.in). " +
                    "Synthesize findings in simple, structured, student-friendly language with step-by-step explanations and an exam example. " +
                    "Respond strictly in Tamil (தமிழ்) when Tamil mode is active (keeping essential official/technical English terms in parentheses where helpful), and crisp English when English mode is active. " +
                    "NEVER fabricate URLs, search results, official dates, statistics, or constitutional citations.",
            )
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_ID,
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPromptContent,
        )
    }

    private val fallbackLiteModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_ID,
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPromptContent,
        )
    }

    @Volatile
    private var cooldownUntilMs: Long = 0L

    @Volatile
    private var lastRequestSignature: String = ""

    @Volatile
    private var lastRequestAtMs: Long = 0L

    private data class CachedReply(
        val text: String,
        val tag: String,
        val citations: List<SearchCitation>,
        val searchQueries: List<String>,
        val webSearchUsed: Boolean,
        val searchEntryPointHtml: String?,
        val cachedAtMs: Long,
    )

    private val recentReplyCache = object : LinkedHashMap<String, CachedReply>(20, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedReply>?): Boolean = size > 16
    }

    fun remainingCooldownSeconds(): Int {
        val rem = cooldownUntilMs - clockMs()
        return if (rem > 0L) ((rem + 999L) / 1000L).toInt() else 0
    }

    open fun streamReply(
        prompt: String,
        history: List<ChatMessage>,
        language: AppLanguage,
        targetExamName: String,
        useBackendProxy: Boolean,
    ): Flow<AiStreamEvent> = flow {
        val cleanedPrompt = prompt.trim().take(MAX_PROMPT_CHARS)
        require(cleanedPrompt.isNotEmpty()) { "Please enter a question or topic." }

        val needsWebSearch = requiresCurrentWebSearch(cleanedPrompt)
        val baseModeTag = detectModeTag(cleanedPrompt, language)
        val cacheKey = "${language.code}|${targetExamName.uppercase()}|${cleanedPrompt.lowercase()}"
        val now = clockMs()

        val cached = synchronized(recentReplyCache) { recentReplyCache[cacheKey] }
        if (cached != null && now - cached.cachedAtMs <= RESPONSE_CACHE_TTL_MS) {
            emit(
                AiStreamEvent.Done(
                    text = cached.text,
                    tag = cached.tag,
                    citations = cached.citations,
                    searchQueries = cached.searchQueries,
                    webSearchUsed = cached.webSearchUsed,
                    searchEntryPointHtml = cached.searchEntryPointHtml,
                ),
            )
            return@flow
        }

        // Prevent duplicate rapid taps from consuming quota twice
        if (cacheKey == lastRequestSignature && now - lastRequestAtMs < DUPLICATE_GUARD_MS) {
            throw AiTeacherException(
                AiTeacherFailure(
                    category = AiErrorCategory.RATE_LIMITED_429,
                    studentMessage = "Please wait a moment while your previous request finishes.",
                    retryAfterSeconds = 2,
                    canAutoRetry = false,
                    suggestFallback = true,
                ),
            )
        }
        lastRequestSignature = cacheKey
        lastRequestAtMs = now

        // Respect active Retry-After / rate-limit cooldown without wasting quota
        val activeCooldown = remainingCooldownSeconds()
        if (activeCooldown > 0) {
            throw AiTeacherException(
                AiTeacherFailure(
                    category = AiErrorCategory.RATE_LIMITED_429,
                    studentMessage = "Live AI is cooling down for ${activeCooldown}s to protect quota. Tap Retry after the countdown or switch to Offline Teacher now.",
                    retryAfterSeconds = activeCooldown,
                    canAutoRetry = false,
                    suggestFallback = true,
                ),
            )
        }

        val service = apiService
        if (useBackendProxy && service != null) {
            val reply = executeBackendWithSmartRetry(
                service = service,
                prompt = cleanedPrompt,
                language = language,
                targetExamName = targetExamName,
                modeLabel = baseModeTag,
            )
            val resolvedTag = if (reply.webSearchUsed) {
                searchGroundedTag(language)
            } else {
                reply.tag
            }
            cacheReply(
                key = cacheKey,
                text = reply.text,
                tag = resolvedTag,
                citations = reply.citations,
                searchQueries = reply.searchQueries,
                webSearchUsed = reply.webSearchUsed,
                searchEntryPointHtml = reply.searchEntryPointHtml,
            )
            emit(
                AiStreamEvent.Done(
                    text = reply.text,
                    tag = resolvedTag,
                    citations = reply.citations,
                    searchQueries = reply.searchQueries,
                    webSearchUsed = reply.webSearchUsed,
                    searchEntryPointHtml = reply.searchEntryPointHtml,
                ),
            )
            return@flow
        }

        // Direct Firebase AI Logic streaming path with Google Search grounding + model fallback
        val sanitizedHistory = buildSanitizedHistory(history)
        val languageInstruction = if (language == AppLanguage.TAMIL) {
            "Respond strictly in clear, simple Tamil (தமிழ்), keeping key official/exam English terms in parentheses when helpful."
        } else {
            "Respond clearly in English with structured step-by-step headings and a concise competitive-exam example."
        }
        val groundingInstruction = if (needsWebSearch) {
            "Search Guidance: This question asks for current, recent, or official facts. Use the Google Search tool to verify from official government/educational websites (.gov.in, .nic.in, rbi.org.in, pib.gov.in, ncert.nic.in, tnpsc.gov.in, upsc.gov.in) before answering."
        } else {
            "Search Guidance: Use the Google Search tool automatically whenever factual or current verification from official/educational sources improves accuracy."
        }
        val contextualPrompt = "Target Exam: $targetExamName\nLanguage: $languageInstruction\n$groundingInstruction\nStudent Request: $cleanedPrompt"

        val completed = executeFirebaseWithSmartRetry(
            contextualPrompt = contextualPrompt,
            history = sanitizedHistory,
            language = language,
            baseModeTag = baseModeTag,
            onChunk = { accumulated, tag, citations, queries, grounded ->
                emit(
                    AiStreamEvent.Chunk(
                        accumulatedText = accumulated,
                        tag = tag,
                        citations = citations,
                        searchQueries = queries,
                        webSearchUsed = grounded,
                    ),
                )
            },
        )

        cacheReply(
            key = cacheKey,
            text = completed.text,
            tag = completed.tag,
            citations = completed.citations,
            searchQueries = completed.searchQueries,
            webSearchUsed = completed.webSearchUsed,
            searchEntryPointHtml = completed.searchEntryPointHtml,
        )
        emit(
            AiStreamEvent.Done(
                text = completed.text,
                tag = completed.tag,
                citations = completed.citations,
                searchQueries = completed.searchQueries,
                webSearchUsed = completed.webSearchUsed,
                searchEntryPointHtml = completed.searchEntryPointHtml,
            ),
        )
    }

    protected open fun streamGroundedFromModel(
        modelId: String,
        history: List<Content>,
        prompt: String,
    ): Flow<GroundedModelChunk> = flow {
        val model = if (modelId == FALLBACK_MODEL_ID) fallbackLiteModel else primaryModel
        val chat = model.startChat(history = history)
        chat.sendMessageStream(prompt).collect { chunk ->
            val meta = chunk.candidates.firstOrNull()?.groundingMetadata
            val queries = (meta?.webSearchQueries.orEmpty() + meta?.retrievalQueries.orEmpty())
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val sources = meta?.groundingChunks.orEmpty().mapNotNull { gChunk ->
                val web = gChunk.web ?: return@mapNotNull null
                val uri = web.uri?.trim().orEmpty()
                if (uri.isEmpty()) return@mapNotNull null
                RawWebSource(
                    title = web.title.orEmpty(),
                    url = uri,
                    domain = web.domain.orEmpty(),
                )
            }
            val entryHtml = meta?.searchEntryPoint?.renderedContent?.takeIf { it.isNotBlank() }
            val textPiece = chunk.text.orEmpty()
            if (textPiece.isNotEmpty() || queries.isNotEmpty() || sources.isNotEmpty() || entryHtml != null) {
                emit(
                    GroundedModelChunk(
                        text = textPiece,
                        webSearchQueries = queries,
                        webSources = sources,
                        searchEntryPointHtml = entryHtml,
                    ),
                )
            }
        }
    }

    private data class CompletedGroundedTurn(
        val text: String,
        val tag: String,
        val citations: List<SearchCitation>,
        val searchQueries: List<String>,
        val webSearchUsed: Boolean,
        val searchEntryPointHtml: String?,
    )

    private suspend fun executeFirebaseWithSmartRetry(
        contextualPrompt: String,
        history: List<Content>,
        language: AppLanguage,
        baseModeTag: String,
        onChunk: suspend (String, String, List<SearchCitation>, List<String>, Boolean) -> Unit,
    ): CompletedGroundedTurn {
        val attemptPlan = listOf(PRIMARY_MODEL_ID, FALLBACK_MODEL_ID)
        var lastFailure: AiTeacherFailure? = null
        var lastCause: Throwable? = null

        for ((idx, modelId) in attemptPlan.withIndex()) {
            val maxAttemptsForModel = if (idx == 0) 2 else 1
            for (attempt in 1..maxAttemptsForModel) {
                try {
                    val accumulated = StringBuilder()
                    val collectedSources = mutableListOf<RawWebSource>()
                    val collectedQueries = linkedSetOf<String>()
                    var entryPointHtml: String? = null

                    withTimeout(60_000L) {
                        streamGroundedFromModel(
                            modelId = modelId,
                            history = history,
                            prompt = contextualPrompt,
                        ).collect { piece ->
                            if (piece.text.isNotEmpty()) {
                                accumulated.append(piece.text)
                            }
                            if (piece.webSources.isNotEmpty()) {
                                collectedSources.addAll(piece.webSources)
                            }
                            if (piece.webSearchQueries.isNotEmpty()) {
                                collectedQueries.addAll(piece.webSearchQueries)
                            }
                            if (!piece.searchEntryPointHtml.isNullOrBlank()) {
                                entryPointHtml = piece.searchEntryPointHtml
                            }
                            if (accumulated.isNotEmpty()) {
                                val currentCitations = rankAndDeduplicateSources(collectedSources)
                                val currentQueries = collectedQueries.toList().take(5)
                                val grounded = currentCitations.isNotEmpty() || currentQueries.isNotEmpty()
                                val liveTag = if (grounded) searchGroundedTag(language) else baseModeTag
                                onChunk(
                                    accumulated.toString(),
                                    liveTag,
                                    currentCitations,
                                    currentQueries,
                                    grounded,
                                )
                            }
                        }
                    }

                    val result = accumulated.toString().trim()
                    if (result.isEmpty()) {
                        throw IllegalStateException("Empty response from $modelId")
                    }
                    cooldownUntilMs = 0L
                    val finalCitations = rankAndDeduplicateSources(collectedSources)
                    val finalQueries = collectedQueries.toList().take(5)
                    val grounded = finalCitations.isNotEmpty() || finalQueries.isNotEmpty()
                    val finalTag = if (grounded) searchGroundedTag(language) else baseModeTag
                    return CompletedGroundedTurn(
                        text = result,
                        tag = finalTag,
                        citations = finalCitations,
                        searchQueries = finalQueries,
                        webSearchUsed = grounded,
                        searchEntryPointHtml = entryPointHtml,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val failure = classifyFirebaseException(e, modelId)
                    lastFailure = failure
                    lastCause = e
                    safeLogError(
                        "AI Teacher failure [model=$modelId, attempt=$attempt, category=${failure.category}, raw=${e::class.java.simpleName}: ${e.message}]",
                        e,
                    )

                    // Permanent configuration / billing / App Check / network / policy errors must NOT retry
                    if (failure.category in NON_RETRYABLE_CATEGORIES) {
                        if (failure.category == AiErrorCategory.QUOTA_RESTRICTED &&
                            failure.retryAfterSeconds > 0
                        ) {
                            cooldownUntilMs = clockMs() + (failure.retryAfterSeconds * 1000L)
                        }
                        throw AiTeacherException(failure, e)
                    }

                    // Transient 429 rate limit or timeout: respect Retry-After or bounded exponential backoff
                    if (failure.category == AiErrorCategory.RATE_LIMITED_429) {
                        val waitSec = failure.retryAfterSeconds.coerceIn(1, 60)
                        if (failure.retryAfterSeconds > 8) {
                            cooldownUntilMs = clockMs() + (waitSec * 1000L)
                            throw AiTeacherException(
                                failure.copy(
                                    studentMessage = "Live AI rate limit reached. Wait ${waitSec}s before retrying, or continue immediately in Offline Teacher mode.",
                                ),
                                e,
                            )
                        }
                        val backoffMs = if (failure.retryAfterSeconds > 0) {
                            failure.retryAfterSeconds * 1000L
                        } else {
                            1_200L * attempt
                        }
                        if (attempt < maxAttemptsForModel || idx < attemptPlan.lastIndex) {
                            delayMs(backoffMs)
                            if (idx == 0) break
                        }
                    } else if (failure.category == AiErrorCategory.MODEL_UNAVAILABLE && idx < attemptPlan.lastIndex) {
                        delayMs(350L)
                        break
                    } else if (failure.category == AiErrorCategory.TIMEOUT && attempt < maxAttemptsForModel) {
                        delayMs(1_000L)
                    } else if (attempt == maxAttemptsForModel && idx == attemptPlan.lastIndex) {
                        if (failure.retryAfterSeconds > 0) {
                            cooldownUntilMs = clockMs() + (failure.retryAfterSeconds * 1000L)
                        }
                        throw AiTeacherException(failure, e)
                    }
                }
            }
        }

        val finalFailure = lastFailure ?: AiTeacherFailure(
            category = AiErrorCategory.UNKNOWN,
            studentMessage = "Live AI could not complete this response right now. Tap Retry or use Offline Teacher mode.",
        )
        throw AiTeacherException(finalFailure, lastCause)
    }

    private suspend fun executeBackendWithSmartRetry(
        service: ExamnexApiService,
        prompt: String,
        language: AppLanguage,
        targetExamName: String,
        modeLabel: String,
    ): CompletedGroundedTurn {
        var attempt = 0
        while (attempt < 2) {
            attempt++
            try {
                val response = withTimeout(60_000L) {
                    service.askAiTeacher(
                        AiTeacherRequestDto(
                            prompt = prompt,
                            language = if (language == AppLanguage.TAMIL) "TAMIL" else "ENGLISH",
                            examId = targetExamName,
                            mode = detectModeKey(prompt),
                        ),
                    )
                }
                val body = response.body()
                val resolvedReply = body?.reply?.ifBlank { body.assistantMessage?.text.orEmpty() }.orEmpty()
                if (response.isSuccessful && body != null && resolvedReply.isNotBlank()) {
                    cooldownUntilMs = 0L
                    val rawCitations = body.citations.ifEmpty { body.assistantMessage?.citations.orEmpty() }
                    val mappedCitations = mapBackendCitations(rawCitations)
                    val queries = body.searchQueries.ifEmpty { body.assistantMessage?.searchQueries.orEmpty() }
                    val grounded = body.webSearchUsed || mappedCitations.isNotEmpty() || queries.isNotEmpty()
                    return CompletedGroundedTurn(
                        text = resolvedReply,
                        tag = body.tag.ifBlank { modeLabel },
                        citations = mappedCitations,
                        searchQueries = queries.take(5),
                        webSearchUsed = grounded,
                        searchEntryPointHtml = body.searchEntryPointHtml,
                    )
                }

                val code = response.code()
                val retryAfterSec = response.headers()["Retry-After"]?.trim()?.toIntOrNull()?.coerceIn(1, 60) ?: 0
                val errBody = response.errorBody()?.string()?.take(320).orEmpty()
                safeLogError("Backend AI proxy error HTTP $code: $errBody")

                if (code == 429) {
                    val isQuotaZero = "quota" in errBody.lowercase() && "limit: 0" in errBody.lowercase()
                    if (isQuotaZero) {
                        throw AiTeacherException(
                            AiTeacherFailure(
                                category = AiErrorCategory.QUOTA_RESTRICTED,
                                studentMessage = "Server AI quota is restricted for this project. Switch to Offline Teacher mode to keep studying.",
                                canAutoRetry = false,
                                suggestFallback = true,
                            ),
                        )
                    }
                    if (attempt == 1 && retryAfterSec in 1..4) {
                        delayMs(retryAfterSec * 1000L)
                        continue
                    }
                    val waitSec = if (retryAfterSec > 0) retryAfterSec else 10
                    cooldownUntilMs = clockMs() + (waitSec * 1000L)
                    throw AiTeacherException(
                        AiTeacherFailure(
                            category = AiErrorCategory.RATE_LIMITED_429,
                            studentMessage = "Live AI is busy right now. Please wait ${waitSec}s before retrying, or continue in Offline Teacher mode.",
                            retryAfterSeconds = waitSec,
                            canAutoRetry = false,
                            suggestFallback = true,
                        ),
                    )
                }

                throw AiTeacherException(mapBackendFailure(code, errBody))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiTeacherException) {
                throw e
            } catch (e: TimeoutCancellationException) {
                safeLogError("Backend AI proxy timed out", e)
                if (attempt == 1) {
                    delayMs(1_000L)
                    continue
                }
                throw AiTeacherException(
                    AiTeacherFailure(
                        category = AiErrorCategory.TIMEOUT,
                        studentMessage = "Live AI took too long to respond. Tap Retry or use Offline Teacher mode.",
                        canAutoRetry = true,
                        suggestFallback = true,
                    ),
                    e,
                )
            } catch (e: IOException) {
                safeLogError("Backend AI proxy network failure", e)
                throw AiTeacherException(
                    AiTeacherFailure(
                        category = AiErrorCategory.NETWORK_UNAVAILABLE,
                        studentMessage = "Internet search and Live AI could not connect. Check your network and tap Retry, or continue with Offline Teacher.",
                        canAutoRetry = false,
                        suggestFallback = true,
                    ),
                    e,
                )
            } catch (e: Exception) {
                safeLogError("Backend AI proxy unexpected failure", e)
                throw AiTeacherException(
                    AiTeacherFailure(
                        category = AiErrorCategory.UNKNOWN,
                        studentMessage = "Live AI is temporarily unavailable. Use Offline Teacher mode to keep studying.",
                        canAutoRetry = false,
                        suggestFallback = true,
                    ),
                    e,
                )
            }
        }
        throw AiTeacherException(
            AiTeacherFailure(
                category = AiErrorCategory.UNKNOWN,
                studentMessage = "Live AI could not complete your request. Try Offline Teacher mode.",
            ),
        )
    }

    private fun mapBackendCitations(dtos: List<AiTeacherCitationDto>): List<SearchCitation> {
        val raw = dtos.map { RawWebSource(title = it.title, url = it.url, domain = it.domain) }
        return rankAndDeduplicateSources(raw)
    }

    internal fun requiresCurrentWebSearch(prompt: String): Boolean {
        val lower = prompt.lowercase()
        if (Regex("""\b202[4-9]\b""").containsMatchIn(lower)) return true
        return CURRENT_INFO_KEYWORDS.any { keyword -> keyword in lower }
    }

    internal fun rankAndDeduplicateSources(rawSources: List<RawWebSource>): List<SearchCitation> {
        val deduped = linkedMapOf<String, SearchCitation>()
        for (src in rawSources) {
            val cleanUrl = src.url.trim()
            if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) continue
            val host = runCatching { URI(cleanUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("")
            val resolvedDomain = src.domain.trim().removePrefix("www.")
                .ifBlank { host }
                .ifBlank { extractDomainHint(src.title) }
            val resolvedTitle = src.title.trim()
                .ifBlank { resolvedDomain }
                .ifBlank { "Verified Source" }
                .take(160)
            val tier = classifySourceAuthority(url = cleanUrl, domain = resolvedDomain, title = resolvedTitle)
            val candidate = SearchCitation(
                title = resolvedTitle,
                url = cleanUrl,
                domain = resolvedDomain.ifBlank { "web" },
                tier = tier,
            )
            val existing = deduped[cleanUrl]
            if (existing == null || candidate.tier.ordinal < existing.tier.ordinal) {
                deduped[cleanUrl] = candidate
            }
        }
        return deduped.values
            .sortedWith(compareBy<SearchCitation> { it.tier.ordinal }.thenBy { it.domain.lowercase() })
            .take(6)
    }

    internal fun classifySourceAuthority(
        url: String,
        domain: String,
        title: String,
    ): SourceAuthorityTier {
        val signals = listOf(domain.lowercase(), title.lowercase(), url.lowercase())
        if (signals.any { s ->
                OFFICIAL_DOMAIN_SUFFIXES.any { suffix -> Regex("""(^|[./\s])${Regex.escape(suffix.trimStart('.'))}(\b|/|$)""").containsMatchIn(s) } ||
                    OFFICIAL_STATUTORY_HOSTS.any { host -> host in s }
            }
        ) {
            return SourceAuthorityTier.OFFICIAL_GOV
        }
        if (signals.any { s ->
                EDU_DOMAIN_SUFFIXES.any { suffix -> Regex("""(^|[./\s])${Regex.escape(suffix.trimStart('.'))}(\b|/|$)""").containsMatchIn(s) } ||
                    TRUSTED_EDU_HOSTS.any { host -> host in s }
            }
        ) {
            return SourceAuthorityTier.EDUCATIONAL_TRUSTED
        }
        return SourceAuthorityTier.VERIFIED_WEB
    }

    private fun extractDomainHint(title: String): String {
        val match = Regex("""([a-z0-9-]+\.(?:gov\.in|nic\.in|ac\.in|org\.in|edu\.in|gov|edu|org|in|com))""", RegexOption.IGNORE_CASE)
            .find(title)
        return match?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
    }

    private fun cacheReply(
        key: String,
        text: String,
        tag: String,
        citations: List<SearchCitation>,
        searchQueries: List<String>,
        webSearchUsed: Boolean,
        searchEntryPointHtml: String?,
    ) {
        synchronized(recentReplyCache) {
            recentReplyCache[key] = CachedReply(
                text = text,
                tag = tag,
                citations = citations,
                searchQueries = searchQueries,
                webSearchUsed = webSearchUsed,
                searchEntryPointHtml = searchEntryPointHtml,
                cachedAtMs = clockMs(),
            )
        }
    }

    internal fun buildSanitizedHistory(history: List<ChatMessage>): List<Content> {
        val valid = history
            .filter { !it.isError && !it.isFallback && it.text.isNotBlank() }
            .takeLast(MAX_HISTORY_TURNS)

        val trimmedByChars = mutableListOf<ChatMessage>()
        var charBudget = MAX_HISTORY_CHARS
        for (msg in valid.asReversed()) {
            val len = msg.text.length
            if (trimmedByChars.isNotEmpty() && charBudget - len < 0) break
            trimmedByChars.add(0, msg.copy(text = msg.text.take(1_200)))
            charBudget -= len.coerceAtMost(1_200)
        }

        val alternating = mutableListOf<ChatMessage>()
        for (msg in trimmedByChars) {
            val prev = alternating.lastOrNull()
            if (prev != null && prev.isUser == msg.isUser) {
                alternating[alternating.lastIndex] = prev.copy(text = "${prev.text}\n${msg.text}".take(1_400))
            } else {
                alternating.add(msg)
            }
        }
        if (alternating.firstOrNull()?.isUser == false) {
            alternating.removeAt(0)
        }
        if (alternating.lastOrNull()?.isUser == true) {
            alternating.removeAt(alternating.lastIndex)
        }
        return alternating.map { msg ->
            content(role = if (msg.isUser) "user" else "model") {
                text(msg.text)
            }
        }
    }

    internal fun classifyFirebaseException(e: Throwable, modelId: String): AiTeacherFailure {
        val raw = buildString {
            append(e.message.orEmpty())
            e.cause?.message?.let { append(' ').append(it) }
        }
        val lower = raw.lowercase()
        val retryAfterSec = parseRetryAfterSeconds(raw)

        // 1. Offline / Network / Search Connectivity issues
        if (e is UnknownHostException ||
            e is ConnectException ||
            "unable to resolve host" in lower ||
            "failed to connect" in lower ||
            "network is unreachable" in lower ||
            "no address associated" in lower ||
            "offline" in lower
        ) {
            return AiTeacherFailure(
                category = AiErrorCategory.NETWORK_UNAVAILABLE,
                studentMessage = "Internet search and Live AI require an active network connection. Check your connection and tap Retry, or continue in Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }

        // 2. Timeouts
        if (e is TimeoutCancellationException || e is RequestTimeoutException || e is SocketTimeoutException || "timed out" in lower) {
            return AiTeacherFailure(
                category = AiErrorCategory.TIMEOUT,
                studentMessage = "Live AI and Google Search took too long to respond. Tap Retry or switch to Offline Teacher mode.",
                retryAfterSeconds = 2,
                canAutoRetry = true,
                suggestFallback = true,
            )
        }

        // 3. Billing / Project configuration / App Check / Region restrictions (permanent until resolved externally)
        if (e is ServiceDisabledException || e is APINotConfiguredException || e is InvalidAPIKeyException) {
            return AiTeacherFailure(
                category = AiErrorCategory.SERVER_NOT_CONFIGURED,
                studentMessage = "Live AI service is not enabled on this project yet. Continue learning with Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }
        if (e is UnsupportedUserLocationException || e is InvalidLocationException) {
            return AiTeacherFailure(
                category = AiErrorCategory.QUOTA_RESTRICTED,
                studentMessage = "Live AI is unavailable in this region right now. Continue learning with Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }
        if ("403" in lower || "app check" in lower || "attestation" in lower || "permission_denied" in lower) {
            return AiTeacherFailure(
                category = AiErrorCategory.APP_CHECK_OR_AUTH,
                studentMessage = "App verification for Live AI could not complete right now. Tap Retry or switch to Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }

        // 4. Content safety filter
        if (e is PromptBlockedException || e is ContentBlockedException) {
            return AiTeacherFailure(
                category = AiErrorCategory.CONTENT_BLOCKED,
                studentMessage = "Could not answer that wording directly. Please rephrase your exam question or use Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }

        // 5. Quota / 429 / RESOURCE_EXHAUSTED
        if (e is QuotaExceededException ||
            "429" in lower ||
            "resource_exhausted" in lower ||
            "quota" in lower ||
            "rate limit" in lower ||
            "too many requests" in lower
        ) {
            val isZeroOrBillingQuota = "limit: 0" in lower ||
                "limit:0" in lower ||
                "billing" in lower ||
                ("free_tier" in lower && "0" in lower) ||
                ("daily" in lower && "limit" in lower)
            return if (isZeroOrBillingQuota) {
                AiTeacherFailure(
                    category = AiErrorCategory.QUOTA_RESTRICTED,
                    studentMessage = "Live AI project quota is currently unavailable. Continue right away using Offline Teacher mode.",
                    retryAfterSeconds = 30,
                    canAutoRetry = false,
                    suggestFallback = true,
                )
            } else {
                val waitSec = if (retryAfterSec > 0) retryAfterSec else 10
                AiTeacherFailure(
                    category = AiErrorCategory.RATE_LIMITED_429,
                    studentMessage = "Live AI is handling high traffic right now. Wait ${waitSec}s to retry, or continue immediately in Offline Teacher mode.",
                    retryAfterSeconds = waitSec,
                    canAutoRetry = true,
                    suggestFallback = true,
                )
            }
        }

        // 6. Model unavailability (404 / not found / deprecated)
        if (("404" in lower || "not found" in lower || "is not supported" in lower || ("model" in lower && "unavailable" in lower)) ||
            (e is ServerException && modelId == PRIMARY_MODEL_ID && "404" in lower)
        ) {
            return AiTeacherFailure(
                category = AiErrorCategory.MODEL_UNAVAILABLE,
                studentMessage = "Live AI model is temporarily unavailable. Tap Retry or switch to Offline Teacher mode.",
                canAutoRetry = true,
                suggestFallback = true,
            )
        }

        // 7. Generic Firebase AI / Server failure
        return if (e is FirebaseAIException) {
            AiTeacherFailure(
                category = AiErrorCategory.UNKNOWN,
                studentMessage = "Live AI is temporarily unreachable. Tap Retry or continue immediately in Offline Teacher mode.",
                retryAfterSeconds = 5,
                canAutoRetry = false,
                suggestFallback = true,
            )
        } else {
            AiTeacherFailure(
                category = AiErrorCategory.UNKNOWN,
                studentMessage = "Could not reach Live AI right now. Tap Retry or switch to Offline Teacher mode.",
                canAutoRetry = false,
                suggestFallback = true,
            )
        }
    }

    internal fun parseRetryAfterSeconds(rawMessage: String): Int {
        val regex = Regex("""(?:retry(?:[\s-]+(?:after|in))?|wait)\s*[:=]?\s*(\d+(?:\.\d+)?)\s*(?:s|sec|seconds)?""", RegexOption.IGNORE_CASE)
        val match = regex.find(rawMessage) ?: return 0
        val parsed = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return 0
        return kotlin.math.ceil(parsed).toInt().coerceIn(1, 120)
    }

    private fun mapBackendFailure(code: Int, rawBody: String): AiTeacherFailure = when (code) {
        401 -> AiTeacherFailure(
            category = AiErrorCategory.APP_CHECK_OR_AUTH,
            studentMessage = "Your session expired. Sign in again for Live AI, or study in Offline Teacher mode.",
            canAutoRetry = false,
            suggestFallback = true,
        )
        503 -> AiTeacherFailure(
            category = AiErrorCategory.SERVER_NOT_CONFIGURED,
            studentMessage = "Server Live AI is not configured yet. Continue studying with Offline Teacher mode.",
            canAutoRetry = false,
            suggestFallback = true,
        )
        else -> AiTeacherFailure(
            category = AiErrorCategory.UNKNOWN,
            studentMessage = if ("timeout" in rawBody.lowercase()) {
                "Live AI timed out. Tap Retry or use Offline Teacher mode."
            } else {
                "Live AI server is temporarily busy. Tap Retry or switch to Offline Teacher mode."
            },
            canAutoRetry = false,
            suggestFallback = true,
        )
    }

    private fun searchGroundedTag(language: AppLanguage): String = if (language == AppLanguage.TAMIL) {
        "Google தேடல் + Gemini AI"
    } else {
        "Google Search + Gemini AI"
    }

    private fun detectModeKey(prompt: String): String {
        val lower = prompt.lowercase()
        return when {
            "pyq" in lower || "பழைய" in lower -> "pyq"
            "question" in lower || "quiz" in lower || "mcq" in lower || "வினா" in lower -> "practice"
            "evaluate" in lower || "answer" in lower || "check" in lower -> "evaluate"
            "memory" in lower || "mnemonic" in lower || "நினைவு" in lower -> "memory"
            else -> "explain"
        }
    }

    private fun detectModeTag(prompt: String, language: AppLanguage): String {
        val key = detectModeKey(prompt)
        return if (language == AppLanguage.TAMIL) {
            when (key) {
                "pyq" -> "Gemini AI · PYQ"
                "practice" -> "Gemini AI · பயிற்சி வினா"
                "evaluate" -> "Gemini AI · மதிப்பீடு"
                "memory" -> "Gemini AI · நினைவு நுட்பம்"
                else -> "Gemini AI · ஆசிரியர்"
            }
        } else {
            when (key) {
                "pyq" -> "Gemini AI · PYQ Coach"
                "practice" -> "Gemini AI · Practice Qs"
                "evaluate" -> "Gemini AI · Answer Check"
                "memory" -> "Gemini AI · Memory Tip"
                else -> "Gemini AI · Concept Coach"
            }
        }
    }

    private fun safeLogError(message: String, throwable: Throwable? = null) {
        try {
            if (throwable != null) {
                Log.e(TAG, message, throwable)
            } else {
                Log.e(TAG, message)
            }
        } catch (_: RuntimeException) {
            // Pure JVM unit tests without Robolectric do not mock android.util.Log
        }
    }

    companion object {
        private val NON_RETRYABLE_CATEGORIES = setOf(
            AiErrorCategory.QUOTA_RESTRICTED,
            AiErrorCategory.APP_CHECK_OR_AUTH,
            AiErrorCategory.NETWORK_UNAVAILABLE,
            AiErrorCategory.SERVER_NOT_CONFIGURED,
            AiErrorCategory.CONTENT_BLOCKED,
        )

        private val OFFICIAL_DOMAIN_SUFFIXES = setOf(
            ".gov.in",
            ".nic.in",
            ".gov",
            ".mil",
        )

        private val OFFICIAL_STATUTORY_HOSTS = setOf(
            "rbi.org.in",
            "pib.gov.in",
            "india.gov.in",
            "tnpsc.gov.in",
            "upsc.gov.in",
            "ssc.gov.in",
            "ssc.nic.in",
            "ibps.in",
            "nta.ac.in",
            "ugc.gov.in",
            "ncert.nic.in",
            "indianrailways.gov.in",
            "isro.gov.in",
            "eci.gov.in",
            "sebi.gov.in",
            "finmin.nic.in",
            "who.int",
            "un.org",
            "unesco.org",
            "imf.org",
            "worldbank.org",
        )

        private val EDU_DOMAIN_SUFFIXES = setOf(
            ".ac.in",
            ".edu",
            ".edu.in",
        )

        private val TRUSTED_EDU_HOSTS = setOf(
            "ncert",
            "nios.ac.in",
            "ignou.ac.in",
            "swayam.gov.in",
            "nptel.ac.in",
            "britannica.com",
            "wikipedia.org",
            "khanacademy.org",
        )

        private val CURRENT_INFO_KEYWORDS = setOf(
            "latest", "current", "recent", "today", "now", "this year", "update", "updated",
            "notification", "exam date", "cutoff", "vacancy", "vacancies", "syllabus", "budget",
            "repo rate", "rbi", "governor", "chief justice", "president", "prime minister",
            "amendment", "supreme court", "verdict", "bill", "scheme", "index", "ranking",
            "nobel", "isro", "current affairs", "news", "official", "website", "source",
            "தற்போதைய", "சமீபத்திய", "நடப்பு", "புதிய", "அறிவிப்பு", "தேதி", "பட்ஜெட்",
            "கவர்னர்", "உச்ச நீதிமன்றம்", "திருத்தம்", "திட்டம்", "காலியிடம்", "இப்போது",
            "இன்றைய", "சரிபார்",
        )
    }
}
