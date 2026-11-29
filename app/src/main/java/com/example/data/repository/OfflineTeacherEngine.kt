package com.example.data.repository

import com.example.data.ExamCatalogData
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.ExamCategory
import com.example.model.ExamQuestion
import com.example.model.QuestionVerificationBadge

/**
 * Genuinely helpful local curriculum & PYQ fallback teacher when Live Gemini is temporarily
 * unavailable (e.g., 429 quota exhaustion, offline network, or project quota restriction).
 * Never labels responses as Gemini-generated; always clearly marked as Offline Teacher.
 */
object OfflineTeacherEngine {

    fun generateFallbackMessage(
        prompt: String,
        language: AppLanguage,
        targetExamId: String,
        questionBank: List<ExamQuestion> = ExamCatalogData.starterQuestions,
        categories: List<ExamCategory> = ExamCatalogData.examCategories,
    ): ChatMessage {
        val cleanedPrompt = prompt.trim()
        val activeExam = categories.find { it.id.equals(targetExamId, ignoreCase = true) }
            ?: categories.first()
        val matchedQuestion = findBestMatchingQuestion(
            prompt = cleanedPrompt,
            targetExamId = activeExam.id,
            questionBank = questionBank,
        )
        val matchedSubjectTopic = findBestSyllabusMatch(cleanedPrompt, activeExam)

        val text = if (language == AppLanguage.TAMIL) {
            buildTamilExplanation(
                prompt = cleanedPrompt,
                exam = activeExam,
                matchedQuestion = matchedQuestion,
                syllabusMatch = matchedSubjectTopic,
            )
        } else {
            buildEnglishExplanation(
                prompt = cleanedPrompt,
                exam = activeExam,
                matchedQuestion = matchedQuestion,
                syllabusMatch = matchedSubjectTopic,
            )
        }

        val tag = if (language == AppLanguage.TAMIL) {
            "Offline Teacher · மாற்று கற்றல்"
        } else {
            "Offline Teacher · Fallback Mode"
        }

        return ChatMessage(
            id = "fb_${System.currentTimeMillis()}",
            isUser = false,
            text = text,
            timestamp = if (language == AppLanguage.TAMIL) "ஆஃப்லைன்" else "Offline",
            tag = tag,
            isError = false,
            isFallback = true,
            practiceQuestion = matchedQuestion,
        )
    }

    private fun findBestMatchingQuestion(
        prompt: String,
        targetExamId: String,
        questionBank: List<ExamQuestion>,
    ): ExamQuestion? {
        val pool = questionBank.ifEmpty { ExamCatalogData.starterQuestions }
        val tokens = tokenize(prompt)
        if (tokens.isEmpty()) {
            return pool.firstOrNull { it.examId.equals(targetExamId, ignoreCase = true) }
                ?: pool.firstOrNull()
        }

        val scored = pool.map { q ->
            val haystack = buildString {
                append(q.questionEn).append(' ')
                append(q.questionTa).append(' ')
                append(q.topic).append(' ')
                append(q.subject).append(' ')
                append(q.explanation).append(' ')
                append(q.examId)
            }.lowercase()

            var score = tokens.count { token -> token in haystack } * 4
            if (q.examId.equals(targetExamId, ignoreCase = true)) score += 3
            if (q.badge == QuestionVerificationBadge.VERIFIED_PYQ) score += 2
            if (("rbi" in tokens || "inflation" in tokens || "slr" in tokens || "பணவீக்கம்" in tokens) &&
                ("RBI" in q.topic || "Economy" in q.subject || "Monetary" in q.questionEn)
            ) {
                score += 8
            }
            if (("constitution" in tokens || "amendment" in tokens || "article" in tokens || "அரசியலமைப்பு" in tokens) &&
                "Polity" in q.subject
            ) {
                score += 8
            }
            if (("thirukkural" in tokens || "kural" in tokens || "திருக்குறள்" in tokens || "குறள்" in tokens) &&
                "Thirukkural" in q.questionEn
            ) {
                score += 10
            }
            q to score
        }.maxByOrNull { it.second }

        return if (scored != null && scored.second > 0) {
            scored.first
        } else {
            pool.firstOrNull {
                it.examId.equals(targetExamId, ignoreCase = true) &&
                    it.badge == QuestionVerificationBadge.VERIFIED_PYQ
            } ?: pool.firstOrNull()
        }
    }

    private fun findBestSyllabusMatch(
        prompt: String,
        exam: ExamCategory,
    ): Pair<String, List<String>>? {
        val tokens = tokenize(prompt)
        if (tokens.isEmpty()) return exam.syllabusTopics.entries.firstOrNull()?.toPair()
        return exam.syllabusTopics.entries
            .map { (subject, topics) ->
                val combined = (subject + " " + topics.joinToString(" ")).lowercase()
                val score = tokens.count { it in combined }
                (subject to topics) to score
            }
            .maxByOrNull { it.second }
            ?.takeIf { it.second > 0 }
            ?.first
            ?: exam.syllabusTopics.entries.firstOrNull()?.toPair()
    }

    private fun buildEnglishExplanation(
        prompt: String,
        exam: ExamCategory,
        matchedQuestion: ExamQuestion?,
        syllabusMatch: Pair<String, List<String>>?,
    ): String {
        val lower = prompt.lowercase()
        val isMemoryRequest = "memory" in lower || "mnemonic" in lower || "tip" in lower || "remember" in lower
        val isEvalRequest = "evaluate" in lower || "check" in lower || "my answer" in lower

        val topicTitle = matchedQuestion?.topic
            ?: syllabusMatch?.first
            ?: exam.subjects.firstOrNull()
            ?: "Core Concepts"
        val subjectTitle = matchedQuestion?.subject
            ?: syllabusMatch?.first
            ?: exam.name

        return buildString {
            appendLine("[Offline Teacher · Verified Curriculum Mode]")
            appendLine("Live AI is temporarily paused, so let's study **$topicTitle** ($subjectTitle) using EXAMNEX's verified ${exam.name} resources:")
            appendLine()
            when {
                isEvalRequest && matchedQuestion != null -> {
                    val correctOpt = matchedQuestion.options.getOrElse(matchedQuestion.correctIndex) { "" }
                    appendLine("1. Answer Verification:")
                    appendLine("   • Key Point: ${matchedQuestion.explanation}")
                    appendLine("   • Verified Answer: $correctOpt (${matchedQuestion.sourcePaper}, ${matchedQuestion.year})")
                }
                isMemoryRequest && matchedQuestion != null -> {
                    appendLine("1. Quick Memory Anchor:")
                    appendLine("   • Break '$topicTitle' into 3 keywords from ${matchedQuestion.sourcePaper}:")
                    appendLine("   • Core Rule: ${matchedQuestion.explanation}")
                }
                matchedQuestion != null -> {
                    appendLine("1. Step-by-Step Concept Guide:")
                    appendLine("   • Focus Topic: $topicTitle ($subjectTitle)")
                    appendLine("   • Core Principle: ${matchedQuestion.explanation}")
                    appendLine()
                    appendLine("2. Exam Example (${matchedQuestion.sourcePaper} · ${matchedQuestion.year}):")
                    appendLine("   • ${matchedQuestion.questionEn}")
                }
                else -> {
                    appendLine("1. ${exam.name} Syllabus Focus:")
                    appendLine("   • Pattern: ${exam.patternSummary}")
                    appendLine("   • Marking: ${exam.negativeMarking}")
                }
            }
            if (syllabusMatch != null) {
                appendLine()
                appendLine("3. Related ${syllabusMatch.first} Revision Checklist:")
                appendLine("   • ${syllabusMatch.second.joinToString(" · ")}")
            }
            if (matchedQuestion != null) {
                appendLine()
                append("Try the verified practice question below and tap 'Reveal Answer & Explanation' whenever you're ready.")
            }
        }.trim()
    }

    private fun buildTamilExplanation(
        prompt: String,
        exam: ExamCategory,
        matchedQuestion: ExamQuestion?,
        syllabusMatch: Pair<String, List<String>>?,
    ): String {
        val lower = prompt.lowercase()
        val isMemoryRequest = "memory" in lower || "mnemonic" in lower || "நினைவு" in lower
        val isEvalRequest = "evaluate" in lower || "check" in lower || "மதிப்பீடு" in lower

        val topicTitle = matchedQuestion?.topic ?: syllabusMatch?.first ?: exam.name
        val subjectTitle = matchedQuestion?.subject ?: exam.name

        return buildString {
            appendLine("[ஆஃப்லைன் ஆசிரியர் · சரிபார்க்கப்பட்ட பாடத்திட்டம்]")
            appendLine("நேரடி Gemini AI தற்காலிகமாக கிடைக்காததால், ${exam.name} பாடத்திட்டத்தின் அடிப்படையில் **$topicTitle** ($subjectTitle) பற்றிப் படிப்போம்:")
            appendLine()
            if (matchedQuestion != null) {
                val correctOpt = matchedQuestion.options.getOrElse(matchedQuestion.correctIndex) { "" }
                when {
                    isEvalRequest -> {
                        appendLine("1. விடை சரிபார்ப்பு:")
                        appendLine("   • முக்கியக் கருத்து: ${matchedQuestion.explanation}")
                        appendLine("   • சரியான விடை: $correctOpt (${matchedQuestion.sourcePaper})")
                    }
                    isMemoryRequest -> {
                        appendLine("1. எளிய நினைவு நுட்பம்:")
                        appendLine("   • தலைப்பு: $topicTitle")
                        appendLine("   • முக்கியக் குறிப்பு: ${matchedQuestion.explanation}")
                    }
                    else -> {
                        appendLine("1. படிப்படியான விளக்கம்:")
                        appendLine("   • வினா / கருத்து: ${matchedQuestion.questionTa}")
                        appendLine("   • விளக்கம்: ${matchedQuestion.explanation}")
                        appendLine()
                        appendLine("2. தேர்வு எடுத்துக்காட்டு (${matchedQuestion.sourcePaper} · ${matchedQuestion.year}):")
                        appendLine("   • சரியான கருத்து: $correctOpt")
                    }
                }
            } else {
                appendLine("1. ${exam.name} தேர்வு அமைப்பு:")
                appendLine("   • ${exam.patternSummary}")
                appendLine("   • மதிப்பெண் முறை: ${exam.negativeMarking}")
            }
            if (syllabusMatch != null) {
                appendLine()
                appendLine("3. தொடர்புடைய தலைப்புகள் (${syllabusMatch.first}):")
                appendLine("   • ${syllabusMatch.second.joinToString(" · ")}")
            }
            if (matchedQuestion != null) {
                appendLine()
                append("கீழே உள்ள பயிற்சி வினாவை முயற்சி செய்து 'விடை மற்றும் விளக்கம்' என்பதைத் தட்டவும்.")
            }
        }.trim()
    }

    private fun tokenize(text: String): List<String> = text
        .lowercase()
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .split(Regex("""\s+"""))
        .filter { it.length >= 2 && it !in STOP_WORDS }
        .distinct()

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "that", "this", "what", "how", "why",
        "explain", "teach", "give", "about", "please", "topic", "question", "questions",
        "விளக்குக", "தருக", "என்ன", "பற்றி",
    )
}
