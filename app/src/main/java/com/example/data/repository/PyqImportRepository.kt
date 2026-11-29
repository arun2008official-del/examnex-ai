package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.example.data.remote.ExamnexApiService
import com.example.data.remote.PyqImportRequestDto
import com.example.data.remote.PyqQuestionDto
import com.example.model.ExamQuestion
import com.example.model.QuestionVerificationBadge
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

private const val PYQ_TAG = "PyqImportRepository"
private const val PYQ_MODEL_ID = "gemini-3.8-flash"
private const val PYQ_FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
private const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024
private const val MAX_READ_TEXT_CHARS = 256_000

data class PyqImportOutcome(
    val importedQuestions: List<ExamQuestion>,
    val duplicateCount: Int,
    val skippedCount: Int,
    val extractionMethod: String,
)

open class PyqImportRepository(
    private val apiService: ExamnexApiService? = null,
) {
    private val extractionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "questions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "questionEn" to Schema.string(description = "Full English question stem"),
                            "questionTa" to Schema.string(description = "Tamil translation if present, or English fallback"),
                            "options" to Schema.array(items = Schema.string(), description = "4 multiple choice options"),
                            "correctIndex" to Schema.integer(description = "0-based correct option index (0-3), or 0 if answer key missing"),
                            "subject" to Schema.string(description = "Exam subject name"),
                            "topic" to Schema.string(description = "Specific syllabus topic"),
                            "difficulty" to Schema.string(description = "Easy, Medium, or Hard"),
                            "year" to Schema.integer(description = "Exam year such as 2024"),
                            "explanation" to Schema.string(description = "Concise explanation or 'Answer key needs verification' if unverified"),
                            "answerKeyFound" to Schema.boolean(description = "True only if answer key was explicitly present in source"),
                        ),
                        optionalProperties = listOf("questionTa", "explanation"),
                    ),
                    description = "Structured questions extracted from the uploaded paper",
                ),
            ),
        )
    }

    private val extractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PYQ_MODEL_ID,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
            },
        )
    }

    private val fallbackExtractionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PYQ_FALLBACK_MODEL_ID,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = extractionSchema
            },
        )
    }

    open suspend fun importFromUri(
        context: Context,
        uri: Uri,
        fileName: String,
        targetExamId: String,
        existingQuestions: List<ExamQuestion>,
        useBackendProxy: Boolean,
    ): PyqImportOutcome = withContext(Dispatchers.IO) {
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val lowerName = fileName.lowercase()

        val rawCandidates: List<ExamQuestion>
        val method: String

        when {
            mime.startsWith("text/") || lowerName.endsWith(".txt") || lowerName.endsWith(".csv") -> {
                val text = readTextFromUri(context, uri)
                if (text.isBlank()) {
                    throw IllegalStateException("The selected text file appears empty.")
                }
                val parsed = parseStructuredQuestionsFromText(text, targetExamId, fileName)
                if (parsed.isNotEmpty()) {
                    rawCandidates = parsed
                    method = "Structured Text Parser"
                } else {
                    rawCandidates = extractFromTextWithGemini(text, targetExamId, fileName)
                    method = "Gemini 3.8 Flash Text Extraction"
                }
            }

            mime.startsWith("image/") || lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") -> {
                val bitmap = decodeScaledBitmap(context, uri)
                    ?: throw IllegalStateException("Could not decode the selected image.")
                try {
                    rawCandidates = extractFromBitmapsWithGemini(listOf(bitmap), targetExamId, fileName)
                    method = "Gemini 3.8 Flash Vision OCR"
                } finally {
                    bitmap.recycle()
                }
            }

            mime == "application/pdf" || lowerName.endsWith(".pdf") -> {
                val pages = renderPdfPages(context, uri, maxPages = 3)
                if (pages.isNotEmpty()) {
                    try {
                        rawCandidates = extractFromBitmapsWithGemini(pages, targetExamId, fileName)
                        method = "Gemini 3.8 Flash PDF Page Extraction (${pages.size}p)"
                    } finally {
                        pages.forEach { it.recycle() }
                    }
                } else {
                    val fallbackText = readReadableAsciiFallback(context, uri)
                    if (fallbackText.isBlank()) {
                        throw IllegalStateException("Could not render pages or extract readable text from this PDF.")
                    }
                    rawCandidates = parseStructuredQuestionsFromText(fallbackText, targetExamId, fileName)
                        .ifEmpty { extractFromTextWithGemini(fallbackText, targetExamId, fileName) }
                    method = "PDF Text Fallback"
                }
            }

            else -> {
                val isKnownBinary = mime.startsWith("audio/") ||
                    mime.startsWith("video/") ||
                    mime == "application/zip" ||
                    mime == "application/x-zip-compressed" ||
                    mime == "application/octet-stream" ||
                    mime.startsWith("application/vnd.") ||
                    mime == "application/msword" ||
                    lowerName.endsWith(".zip") ||
                    lowerName.endsWith(".docx") ||
                    lowerName.endsWith(".doc") ||
                    lowerName.endsWith(".mp3") ||
                    lowerName.endsWith(".mp4")
                if (isKnownBinary) {
                    throw IllegalStateException("Unsupported file format (${mime.ifBlank { lowerName.substringAfterLast('.', "binary") }}). Choose a PDF, JPG/PNG image, or TXT paper.")
                }
                val fallback = readTextFromUri(context, uri)
                if (fallback.isBlank() || isProbablyBinaryContent(fallback)) {
                    throw IllegalStateException("Unsupported or unreadable file format ($mime). Choose a PDF, JPG/PNG image, or TXT paper.")
                }
                rawCandidates = parseStructuredQuestionsFromText(fallback, targetExamId, fileName)
                method = "Text Fallback Parser"
            }
        }

        if (rawCandidates.isEmpty()) {
            throw IllegalStateException("No clear MCQs were found in \"$fileName\". Ensure questions and options A-D are legible.")
        }

        val (deduped, duplicateCount) = deduplicateQuestions(rawCandidates, existingQuestions)
        val skippedCount = (rawCandidates.size - deduped.size - duplicateCount).coerceAtLeast(0)

        if (useBackendProxy && apiService != null && deduped.isNotEmpty()) {
            runCatching {
                val resolvedMime = mime.ifBlank { "text/plain" }
                apiService.importPyqs(
                    PyqImportRequestDto(
                        examId = targetExamId,
                        fileName = fileName,
                        fileType = resolvedMime,
                        mimeType = resolvedMime,
                        questions = deduped.map { q ->
                            PyqQuestionDto(
                                id = q.id,
                                examId = q.examId,
                                year = q.year,
                                subject = q.subject,
                                topic = q.topic,
                                difficulty = q.difficulty,
                                badge = q.badge.name,
                                verificationStatus = q.badge.name,
                                questionEn = q.questionEn,
                                questionTa = q.questionTa,
                                options = q.options,
                                correctIndex = q.correctIndex,
                                explanation = q.explanation,
                                frequencyCount = q.frequencyCount,
                                source = q.sourcePaper,
                                sourcePaper = q.sourcePaper,
                                contentHash = q.contentHash,
                            )
                        },
                    ),
                )
            }
        }

        PyqImportOutcome(
            importedQuestions = deduped,
            duplicateCount = duplicateCount,
            skippedCount = skippedCount,
            extractionMethod = method,
        )
    }

    private suspend fun extractFromTextWithGemini(
        rawText: String,
        targetExamId: String,
        fileName: String,
    ): List<ExamQuestion> {
        val snippet = rawText.take(16_000)
        val prompt = """
            Extract competitive exam multiple-choice questions from the uploaded paper "$fileName" (target exam: $targetExamId).
            Only extract questions present in the text. Do NOT invent extra questions.
            Set answerKeyFound=true ONLY if an explicit answer key is stated; otherwise set answerKeyFound=false and correctIndex=0.
            Return clean JSON matching the schema.

            TEXT:
            $snippet
        """.trimIndent()

        return runGeminiExtraction(prompt = prompt, images = emptyList(), examId = targetExamId, sourcePaper = fileName)
    }

    private suspend fun extractFromBitmapsWithGemini(
        images: List<Bitmap>,
        targetExamId: String,
        fileName: String,
    ): List<ExamQuestion> {
        // Ensure inline payload stays safely under 20MB limit
        var totalEstimatedBytes = 0L
        val boundedImages = images.filter { bmp ->
            val stream = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val size = stream.size().toLong()
            if (totalEstimatedBytes + size <= MAX_INLINE_MEDIA_BYTES) {
                totalEstimatedBytes += size
                true
            } else {
                false
            }
        }
        if (boundedImages.isEmpty()) {
            throw IllegalStateException("Uploaded media exceeds 20MB inline limit. Try a smaller image or fewer pages.")
        }

        val prompt = """
            Extract all legible multiple-choice questions from these pages of "$fileName" (target exam: $targetExamId).
            Keep exact wording and 4 options. Do NOT fabricate questions not visible on the pages.
            Set answerKeyFound=true ONLY when the correct option or answer key is explicitly shown; otherwise set answerKeyFound=false.
        """.trimIndent()

        return runGeminiExtraction(prompt = prompt, images = boundedImages, examId = targetExamId, sourcePaper = fileName)
    }

    private suspend fun runGeminiExtraction(
        prompt: String,
        images: List<Bitmap>,
        examId: String,
        sourcePaper: String,
    ): List<ExamQuestion> {
        val models = listOf(extractionModel, fallbackExtractionModel)
        var lastException: Exception? = null
        for ((index, model) in models.withIndex()) {
            try {
                val response = withTimeout(60_000L) {
                    if (images.isEmpty()) {
                        model.generateContent(prompt)
                    } else {
                        model.generateContent(
                            content {
                                images.forEach { image(it) }
                                text(prompt)
                            },
                        )
                    }
                }
                val jsonText = response.text?.trim()
                    ?: throw IllegalStateException("Gemini returned empty extraction output.")
                return parseGeminiStructuredJson(jsonText, examId, sourcePaper)
            } catch (e: TimeoutCancellationException) {
                Log.e(PYQ_TAG, "PYQ extraction timed out", e)
                lastException = IllegalStateException("Paper extraction timed out after 60 seconds. Try a clearer or shorter file.", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(PYQ_TAG, "PYQ extraction failed (attempt ${index + 1})", e)
                lastException = e
                val msg = e.message?.lowercase().orEmpty()
                val canFallback = index == 0 && (
                    "429" in msg || "404" in msg || "not found" in msg || "quota" in msg || "unavailable" in msg
                )
                if (!canFallback) {
                    throw IllegalStateException("Could not extract questions via Gemini: ${e.localizedMessage ?: "Unknown error"}", e)
                }
            }
        }
        throw IllegalStateException(
            lastException?.message ?: "Could not extract questions via Gemini right now.",
            lastException,
        )
    }

    private fun parseGeminiStructuredJson(
        jsonString: String,
        examId: String,
        sourcePaper: String,
    ): List<ExamQuestion> {
        val root = JSONObject(jsonString)
        val arr = root.optJSONArray("questions") ?: return emptyList()
        val out = mutableListOf<ExamQuestion>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val stem = obj.optString("questionEn", "").trim()
            if (stem.length < 8) continue
            val optsArr = obj.optJSONArray("options") ?: continue
            val opts = (0 until optsArr.length()).mapNotNull { idx ->
                optsArr.optString(idx, "").trim().takeIf { it.isNotEmpty() }
            }.take(4)
            if (opts.size < 2) continue
            val paddedOpts = if (opts.size >= 4) opts else opts + List(4 - opts.size) { "Option ${'A' + opts.size + it}" }

            val keyFound = obj.optBoolean("answerKeyFound", false)
            val correctIdx = obj.optInt("correctIndex", 0).coerceIn(0, paddedOpts.lastIndex)
            val hash = computeContentHash(examId, stem)
            val qTa = obj.optString("questionTa", "").trim().ifBlank { stem }
            val subject = obj.optString("subject", "General Studies").trim().ifBlank { "General Studies" }
            val topic = obj.optString("topic", "Imported Topic").trim().ifBlank { "Imported Topic" }
            val difficulty = obj.optString("difficulty", "Medium").trim().ifBlank { "Medium" }
            val year = obj.optInt("year", 2024).coerceIn(1990, 2030)
            val explanation = obj.optString("explanation", "").trim().ifBlank {
                if (keyFound) "Extracted from $sourcePaper." else "Imported without verified answer key — verify and mark badge below."
            }

            out += ExamQuestion(
                id = "imp_${hash.take(12)}",
                examId = examId.lowercase(),
                year = year,
                subject = subject,
                topic = topic,
                difficulty = difficulty,
                badge = if (keyFound) QuestionVerificationBadge.AI_PRACTICE else QuestionVerificationBadge.UNVERIFIED,
                questionEn = stem,
                questionTa = qTa,
                options = paddedOpts,
                correctIndex = correctIdx,
                explanation = explanation,
                frequencyCount = 1,
                sourcePaper = sourcePaper,
                contentHash = hash,
            )
        }
        return out
    }

    private fun readTextFromUri(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                val sb = StringBuilder()
                var total = 0
                while (total < MAX_READ_TEXT_CHARS) {
                    val read = reader.read(buffer, 0, minOf(buffer.size, MAX_READ_TEXT_CHARS - total))
                    if (read <= 0) break
                    sb.append(buffer, 0, read)
                    total += read
                }
                sb.toString()
            }
        }.orEmpty()

    private fun readReadableAsciiFallback(context: Context, uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(120_000)
            var offset = 0
            while (offset < buf.size) {
                val r = stream.read(buf, offset, buf.size - offset)
                if (r <= 0) break
                offset += r
            }
            buf.copyOf(offset)
        } ?: return ""
        val decoded = bytes.toString(Charsets.UTF_8)
        return decoded
            .replace(Regex("[^\\x20-\\x7E\\n\\r\\t]"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        var sampleSize = 1
        while ((boundsOpts.outWidth / sampleSize) > maxDim || (boundsOpts.outHeight / sampleSize) > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return try {
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
        } catch (oom: OutOfMemoryError) {
            Log.e(PYQ_TAG, "OOM decoding image", oom)
            null
        }
    }

    private fun renderPdfPages(context: Context, uri: Uri, maxPages: Int): List<Bitmap> {
        val pfd = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: Exception) {
            Log.e(PYQ_TAG, "Unable to open PDF descriptor", e)
            null
        } ?: return emptyList()
        return try {
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { pdf ->
                    val count = pdf.pageCount.coerceAtMost(maxPages)
                    buildList {
                        for (idx in 0 until count) {
                            pdf.openPage(idx).use { p ->
                                val scale = minOf(1280f / p.width.coerceAtLeast(1), 1600f / p.height.coerceAtLeast(1), 2.0f)
                                val targetW = (p.width * scale).toInt().coerceIn(320, 1400)
                                val targetH = (p.height * scale).toInt().coerceIn(320, 1800)
                                val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                Canvas(bmp).drawColor(Color.WHITE)
                                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                add(bmp)
                            }
                        }
                    }
                }
            }
        } catch (e: SecurityException) {
            throw IllegalStateException("This PDF is password-protected or encrypted. Upload an unlocked PDF or image.", e)
        } catch (oom: OutOfMemoryError) {
            Log.e(PYQ_TAG, "OOM rendering PDF", oom)
            emptyList()
        } catch (e: Exception) {
            Log.w(PYQ_TAG, "PdfRenderer fallback triggered: ${e.message}")
            emptyList()
        }
    }

    companion object {
        fun isProbablyBinaryContent(sample: String): Boolean {
            if (sample.isEmpty()) return false
            val inspected = sample.take(2048)
            var suspectCount = 0
            for (ch in inspected) {
                val isControl = ch.code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t'
                if (ch == '\uFFFD' || ch == '\u0000' || isControl) {
                    suspectCount++
                }
            }
            return suspectCount * 100 > inspected.length * 10
        }

        fun computeContentHash(examId: String, questionEn: String): String {
            val normalized = "${examId.trim().lowercase()}::${questionEn.trim().lowercase().replace(Regex("\\s+"), " ")}"
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun deduplicateQuestions(
            incoming: List<ExamQuestion>,
            existing: List<ExamQuestion>,
        ): Pair<List<ExamQuestion>, Int> {
            val seenHashes = existing.mapTo(mutableSetOf()) { q ->
                q.contentHash.ifBlank { computeContentHash(q.examId, q.questionEn) }
            }
            val unique = mutableListOf<ExamQuestion>()
            var duplicateCount = 0
            for (q in incoming) {
                val hash = q.contentHash.ifBlank { computeContentHash(q.examId, q.questionEn) }
                if (!seenHashes.add(hash)) {
                    duplicateCount++
                } else {
                    unique += q.copy(contentHash = hash)
                }
            }
            return unique to duplicateCount
        }

        /**
         * Deterministic pure-Kotlin parser for TXT / plain-text question papers.
         * Supports standard blocks like:
         * Q1. Question stem...
         * A) Option 1  /  B) Option 2  /  C) Option 3  /  D) Option 4
         * Answer: B
         * Subject: Indian Polity | Topic: Fundamental Rights | Year: 2024
         */
        fun parseStructuredQuestionsFromText(
            rawText: String,
            defaultExamId: String,
            sourcePaper: String,
        ): List<ExamQuestion> {
            val lines = rawText.replace("\r\n", "\n").lines()
            val results = mutableListOf<ExamQuestion>()

            var stemLines = mutableListOf<String>()
            var options = mutableListOf<String>()
            var correctIndex: Int? = null
            var subject = "General Studies"
            var topic = "Imported Paper"
            var year = 2024
            var explanation = ""
            var explicitVerified = false

            fun flushCurrent() {
                val stem = stemLines.joinToString(" ").trim()
                if (stem.length >= 8 && options.size >= 2) {
                    val normalizedOpts = if (options.size >= 4) {
                        options.take(4)
                    } else {
                        options + List(4 - options.size) { "Option ${'A' + options.size + it}" }
                    }
                    val hasAnswer = correctIndex != null
                    val safeIdx = (correctIndex ?: 0).coerceIn(0, normalizedOpts.lastIndex)
                    val hash = computeContentHash(defaultExamId, stem)
                    val badge = when {
                        explicitVerified && hasAnswer -> QuestionVerificationBadge.VERIFIED_PYQ
                        hasAnswer -> QuestionVerificationBadge.AI_PRACTICE
                        else -> QuestionVerificationBadge.UNVERIFIED
                    }
                    results += ExamQuestion(
                        id = "imp_${hash.take(12)}",
                        examId = defaultExamId.lowercase(),
                        year = year,
                        subject = subject,
                        topic = topic,
                        difficulty = "Medium",
                        badge = badge,
                        questionEn = stem,
                        questionTa = stem,
                        options = normalizedOpts,
                        correctIndex = safeIdx,
                        explanation = explanation.ifBlank {
                            if (hasAnswer) "Parsed from $sourcePaper." else "Answer key not included in uploaded text — mark verified after review."
                        },
                        frequencyCount = 1,
                        sourcePaper = sourcePaper,
                        contentHash = hash,
                    )
                }
                stemLines = mutableListOf()
                options = mutableListOf()
                correctIndex = null
                subject = "General Studies"
                topic = "Imported Paper"
                year = 2024
                explanation = ""
                explicitVerified = false
            }

            val qStartRegex = Regex("""^(?:Q\.?\s*\d+|Question\s+\d+|\d+[.)])\s*(.+)$""", RegexOption.IGNORE_CASE)
            val optionRegex = Regex("""^\(?([A-Da-d])\s*[.):\-]\s*(.+)$""")
            val answerRegex = Regex("""^(?:Ans(?:wer)?|Correct(?:\s+Option)?)\s*[:\-]\s*\(?([A-Da-d1-4])\)?.*$""", RegexOption.IGNORE_CASE)
            val subjectRegex = Regex("""^Subject\s*[:\-]\s*(.+)$""", RegexOption.IGNORE_CASE)
            val topicRegex = Regex("""^Topic\s*[:\-]\s*(.+)$""", RegexOption.IGNORE_CASE)
            val yearRegex = Regex("""^Year\s*[:\-]\s*(\d{4}).*$""", RegexOption.IGNORE_CASE)
            val explanationRegex = Regex("""^Explanation\s*[:\-]\s*(.+)$""", RegexOption.IGNORE_CASE)

            for (rawLine in lines) {
                val line = rawLine.trim()
                if (line.isBlank()) continue
                if ("[VERIFIED_PYQ]" in line.uppercase()) {
                    explicitVerified = true
                }

                val qMatch = qStartRegex.find(line)
                if (qMatch != null && (options.isNotEmpty() || stemLines.isEmpty())) {
                    if (stemLines.isNotEmpty() && options.isNotEmpty()) {
                        flushCurrent()
                    }
                    stemLines.add(qMatch.groupValues[1].trim())
                    continue
                }

                val optMatch = optionRegex.find(line)
                if (optMatch != null) {
                    options.add(optMatch.groupValues[2].trim())
                    continue
                }

                val ansMatch = answerRegex.find(line)
                if (ansMatch != null) {
                    val token = ansMatch.groupValues[1].uppercase()
                    correctIndex = when (token) {
                        "A", "1" -> 0
                        "B", "2" -> 1
                        "C", "3" -> 2
                        "D", "4" -> 3
                        else -> null
                    }
                    continue
                }

                subjectRegex.find(line)?.let { subject = it.groupValues[1].trim(); continue }
                topicRegex.find(line)?.let { topic = it.groupValues[1].trim(); continue }
                yearRegex.find(line)?.let { year = it.groupValues[1].toIntOrNull() ?: 2024; continue }
                explanationRegex.find(line)?.let { explanation = it.groupValues[1].trim(); continue }

                if (options.isEmpty()) {
                    stemLines.add(line)
                }
            }
            flushCurrent()
            return results
        }
    }
}
