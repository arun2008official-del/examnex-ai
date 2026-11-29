package com.example.data

import com.example.model.AchievementBadge
import com.example.model.AppLanguage
import com.example.model.MistakeEntry
import com.example.model.RevisionBucket
import com.example.model.RevisionFlashcard
import com.example.model.StudentProfile
import com.example.model.SubjectMasteryItem
import com.example.model.TopicFrequencyTrend

/**
 * Curated catalog delegations + Sample Preview fixture dataset (only active in explicit Demo Preview mode).
 * Real authenticated accounts never use simulated metrics or simulated AI replies.
 */
object PrototypeMockData {

    const val PROTOTYPE_NOTICE = "Sample Preview · Local demonstration data (not synced to cloud)"

    val examCategories = ExamCatalogData.examCategories
    val questionBank = ExamCatalogData.starterQuestions
    val weeklyTests = ExamCatalogData.weeklyTests
    val monthlyMocks = ExamCatalogData.monthlyMocks
    val landingFaqs = ExamCatalogData.landingFaqs

    val pyqTrends: List<TopicFrequencyTrend>
        get() = ExamCatalogData.computeTopicTrends(questionBank)

    val defaultProfile = StudentProfile(
        name = "Arjun Meenakshi",
        email = "arjun.aspirant@examnex.demo",
        targetExamId = "tnpsc",
        dailyQuestionGoal = 30,
        dailyMinutesGoal = 90,
        studyBio = "Sample preview workspace for TNPSC Group I & UPSC Prelims.",
        streakDays = 14,
        xpPoints = 2840,
        readinessScore = 76,
    )

    val initialMistakes = listOf(
        MistakeEntry(
            id = "m1",
            question = questionBank[2],
            lastWrongIndex = 0,
            errorCount = 3,
            mistakeReason = "Confused SLR increase with Repo rate cut liquidity flow",
            lastAttempted = "Sample preview",
        ),
        MistakeEntry(
            id = "m2",
            question = questionBank[0],
            lastWrongIndex = 1,
            errorCount = 2,
            mistakeReason = "Mixed up 44th Amendment (Right to Property) with 61st Amendment",
            lastAttempted = "Sample preview",
        ),
        MistakeEntry(
            id = "m3",
            question = questionBank[7],
            lastWrongIndex = 3,
            errorCount = 2,
            mistakeReason = "Selected Helicase (unwinds) instead of DNA Gyrase (relieves supercoiling)",
            lastAttempted = "Sample preview",
        ),
        MistakeEntry(
            id = "m4",
            question = questionBank[4],
            lastWrongIndex = 2,
            errorCount = 1,
            mistakeReason = "Calculation slip during reciprocal addition",
            lastAttempted = "Sample preview",
        ),
    )

    val initialFlashcards = listOf(
        RevisionFlashcard(
            id = "fc1",
            subject = "Indian Polity",
            topic = "Article 326 & 61st Amendment",
            examTag = "TNPSC · UPSC",
            bucket = RevisionBucket.DUE_TODAY,
            prompt = "Which amendment lowered India's voting age from 21 to 18, and in which year?",
            answer = "61st Constitutional Amendment Act, 1988 (came into force in March 1989), amending Article 326.",
            memoryTip = "Think '6 + 1 = 7, plus 11 = 18' — 61st Amendment unlocked 18+ suffrage.",
        ),
        RevisionFlashcard(
            id = "fc2",
            subject = "Indian Economy",
            topic = "RBI Liquidity Tools",
            examTag = "UPSC · Banking",
            bucket = RevisionBucket.OVERDUE,
            prompt = "How does Standing Deposit Facility (SDF) differ from Reverse Repo?",
            answer = "SDF absorbs excess bank liquidity WITHOUT requiring the RBI to pledge government securities as collateral.",
            memoryTip = "S in SDF = Security-free deposit floor.",
        ),
        RevisionFlashcard(
            id = "fc3",
            subject = "TN History & Culture",
            topic = "Thirukkural Governance",
            examTag = "TNPSC",
            bucket = RevisionBucket.DUE_TODAY,
            prompt = "Name the 6 limbs of a sovereign state listed in Thirukkural 381.",
            answer = "Padai (Army), Kudi (Citizens), Kool (Resources/Wealth), Amaichu (Ministers), Natpu (Allies), Aran (Fortress).",
            memoryTip = "Pair them in 3 couples: Force & Citizens, Wealth & Counsel, Friends & Fort.",
        ),
        RevisionFlashcard(
            id = "fc4",
            subject = "Environment & Ecology",
            topic = "Ramsar Sites in Tamil Nadu",
            examTag = "UPSC · TNPSC",
            bucket = RevisionBucket.UPCOMING,
            prompt = "Which coastal Ramsar site in Nagapattinam protects wintering waterbirds and blackbuck?",
            answer = "Point Calimere (Kodiakkarai) Wildlife and Bird Sanctuary — designated in 2002.",
            memoryTip = "Calimere = Coast of migratory birds at the Cauvery delta tip.",
        ),
        RevisionFlashcard(
            id = "fc5",
            subject = "General Science",
            topic = "Plant Hormones",
            examTag = "NEET · TNPSC",
            bucket = RevisionBucket.OVERDUE,
            prompt = "Which hormone triggers rapid stomatal closure during drought stress?",
            answer = "Abscisic Acid (ABA) — the primary plant stress hormone.",
            memoryTip = "ABA = 'Always Blocks Aperture' when water is scarce.",
        ),
    )

    val subjectMastery = listOf(
        SubjectMasteryItem("Indian Polity", 0.84f, 340, 84),
        SubjectMasteryItem("TN History & Culture", 0.78f, 265, 79),
        SubjectMasteryItem("Quantitative Aptitude", 0.71f, 210, 72),
        SubjectMasteryItem("Indian Economy", 0.62f, 155, 63),
        SubjectMasteryItem("Environment & Science", 0.68f, 180, 69),
    )

    val weeklyStudyMinutes = listOf(
        "Mon" to 55,
        "Tue" to 72,
        "Wed" to 48,
        "Thu" to 90,
        "Fri" to 64,
        "Sat" to 105,
        "Sun" to 80,
    )

    val scoreTrendPoints = listOf(
        "W10" to 61f,
        "W11" to 65f,
        "W12" to 68f,
        "W13" to 74f,
        "W14" to 76f,
    )

    val achievements = listOf(
        AchievementBadge(
            id = "a1",
            title = "Two-Week Scholar",
            subtitle = "Maintain a 14-day study streak",
            milestone = "14 / 14 days completed",
            progress = 1f,
            unlocked = true,
            xpReward = 350,
        ),
        AchievementBadge(
            id = "a2",
            title = "Polity Architect",
            subtitle = "Reach 80%+ accuracy in Indian Polity",
            milestone = "84% accuracy achieved",
            progress = 1f,
            unlocked = true,
            xpReward = 250,
        ),
        AchievementBadge(
            id = "a3",
            title = "PYQ Investigator",
            subtitle = "Analyze 50 verified previous year questions",
            milestone = "38 / 50 PYQs reviewed",
            progress = 0.76f,
            unlocked = false,
            xpReward = 400,
        ),
        AchievementBadge(
            id = "a4",
            title = "Zero-Mistake Recall",
            subtitle = "Clear 15 cards from your Mistake Book",
            milestone = "9 / 15 mistakes resolved",
            progress = 0.60f,
            unlocked = false,
            xpReward = 300,
        ),
        AchievementBadge(
            id = "a5",
            title = "Mock Marathoner",
            subtitle = "Complete 5 Monthly Full Mock simulations",
            milestone = "2 / 5 mocks completed",
            progress = 0.40f,
            unlocked = false,
            xpReward = 500,
        ),
    )

    fun simulatedTeacherReply(prompt: String, language: AppLanguage): Pair<String, String> {
        val lower = prompt.lowercase()
        return if (language == AppLanguage.TAMIL) {
            when {
                "pyq" in lower || "பழைய" in lower -> "Sample Preview · PYQ" to
                    "இந்திய அரசியலமைப்புத் திருத்தங்கள் (குறிப்பாக 42, 44, 61, 73-வது திருத்தங்கள்) TNPSC & UPSC தேர்வுகளில் தொடர்ந்து கேட்கப்படுகின்றன.\n\n• 61-வது திருத்தம் (1988): வாக்களிக்கும் வயது 21 → 18 (பிரிவு 326).\n\n[Sample Preview Only — நேரடி Gemini AI பதிலுக்கு உள்நுழையவும்]"
                "memory" in lower || "நினைவு" in lower || "tip" in lower -> "Sample Preview · Memory" to
                    "திருக்குறள் குறள் 381 (அரசின் 6 அங்கங்கள்): படை + குடி, கூழ் + அமைச்சு, நட்பு + அரண்.\n\n[Sample Preview Only — நேரடி Gemini AI பதிலுக்கு உள்நுழையவும்]"
                else -> "Sample Preview · Concept" to
                    "மாதிரி விளக்கம் ('${prompt.take(40)}'):\n1. அடிப்படைக் கருத்து\n2. PYQ இணைப்பு\n\n[Sample Preview Only — நேரடி Gemini AI பதிலுக்கு உள்நுழையவும்]"
            }
        } else {
            when {
                "pyq" in lower -> "Sample Preview · PYQ" to
                    "Sample PYQ tip: Distinguish 44th Amendment (Property Right) from 61st Amendment (Voting age 21 → 18 under Art. 326).\n\n[Sample Preview Only — Sign in to use Live Gemini AI]"
                "memory" in lower || "tip" in lower -> "Sample Preview · Memory" to
                    "Sample 3-Pair Anchor for Thirukkural 381: Force & Citizens, Wealth & Counsel, Allies & Fort.\n\n[Sample Preview Only — Sign in to use Live Gemini AI]"
                else -> "Sample Preview · Concept" to
                    "Sample preview reply for \"${prompt.take(45)}\".\n\n[Sample Preview Only — Sign in with Google or email to use Live Gemini AI]"
            }
        }
    }
}
