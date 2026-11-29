package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ActiveTestSession
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun DailyTrainingScreen(
    uiState: ExamnexUiState,
    onStartDaily: (Int, Boolean, String) -> Unit,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleMarkForReview: (String) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onSubmitTest: () -> Unit,
    onExitSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val session = uiState.activeTestSession

    if (session != null) {
        ActiveTestSessionView(
            session = session,
            onSelectAnswer = onSelectAnswer,
            onToggleMarkForReview = onToggleMarkForReview,
            onGoToQuestion = onGoToQuestion,
            onSubmitTest = onSubmitTest,
            onExitSession = onExitSession,
            modifier = modifier,
        )
        return
    }

    var selectedCount by rememberSaveable { mutableIntStateOf(20) }
    var timedMode by rememberSaveable { mutableStateOf(true) }
    var selectedSubject by rememberSaveable { mutableStateOf("All Subjects") }
    val subjects = remember(uiState.allPyqQuestions) {
        listOf("All Subjects") + uiState.allPyqQuestions.map { it.subject }.distinct()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(
                start = if (isWide) 28.dp else 16.dp,
                end = if (isWide) 28.dp else 16.dp,
                top = 16.dp,
                bottom = 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExamnexScreenHeader(
                        title = "Daily Training",
                        subtitle = "Timed MCQ sprints with question palette & instant review",
                    )
                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Practice sets run locally.",
                        )
                    }
                }
            }

            // Daily Challenge Overview Card
            item {
                ExamnexEditorialCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp).examnexEntrance(),
                    backgroundColor = colors.softSage,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            ExamnexBadge(
                                text = "Today's Challenge",
                                containerColor = colors.surfaceCard,
                                contentColor = colors.deepOlive,
                                icon = Icons.Filled.Bolt,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Mixed PYQ Speed & Accuracy Sprint",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Timed practice with instant conceptual review.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
            }

            // Question Count Selector (10, 20, 30, 50) + Mode
            item {
                ExamnexEditorialCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                ) {
                    Text("1. Select Question Count", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        listOf(10, 20, 30, 50).forEach { count ->
                            val selected = selectedCount == count
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { selectedCount = count }
                                    .testTag("count_$count"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.deepOlive else colors.surfaceMuted,
                                border = BorderStroke(1.dp, if (selected) colors.deepOlive else colors.border),
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) colors.onDeepOlive else colors.primaryText,
                                    )
                                    Text(
                                        text = "Questions",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) colors.onDeepOlive.copy(alpha = 0.8f) else colors.secondaryText,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Text("2. Focus Subject", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                    Spacer(Modifier.height(10.dp))
                    ExamnexFilterChipRow(
                        items = subjects,
                        selectedItem = selectedSubject,
                        onSelect = { selectedSubject = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )

                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Timed Practice Mode", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                            Text(
                                text = if (timedMode) "$selectedCount minutes countdown active" else "Untimed relaxed study mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText,
                            )
                        }
                        Switch(
                            checked = timedMode,
                            onCheckedChange = { timedMode = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onDeepOlive,
                                checkedTrackColor = colors.deepOlive,
                            ),
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    ExamnexPrimaryButton(
                        text = "Start $selectedCount-Question Practice",
                        onClick = { onStartDaily(selectedCount, timedMode, selectedSubject) },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Filled.PlayArrow,
                        testTag = "start_daily_training_button",
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveTestSessionView(
    session: ActiveTestSession,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleMarkForReview: (String) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onSubmitTest: () -> Unit,
    onExitSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPaletteDialog by rememberSaveable { mutableStateOf(false) }
    var showSubmitConfirm by rememberSaveable { mutableStateOf(false) }
    var showExitConfirm by rememberSaveable { mutableStateOf(false) }

    BackHandler {
        if (session.isSubmitted) {
            onExitSession()
        } else {
            showExitConfirm = true
        }
    }

    if (session.isSubmitted) {
        TestResultsReviewScreen(
            session = session,
            onDone = onExitSession,
            modifier = modifier,
        )
        return
    }

    val colors = ExamnexTheme.colors
    val question = session.questions[session.currentIndex]
    val selectedOption = session.selectedAnswers[question.id]
    val isMarked = question.id in session.markedForReview
    val optionLetters = listOf("A", "B", "C", "D")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Runner Header
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { showExitConfirm = true }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit test", tint = colors.primaryText)
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                    Text(session.title, style = MaterialTheme.typography.titleMedium, color = colors.primaryText, maxLines = 1)
                    Text(
                        "Q ${session.currentIndex + 1} of ${session.questions.size} · ${session.selectedAnswers.size} answered",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.secondaryText,
                    )
                }
                if (session.durationSeconds > 0) {
                    ExamnexBadge(
                        text = formatSecondsAsTimer(session.remainingSeconds),
                        containerColor = if (session.remainingSeconds < 60) colors.errorSoft else colors.softSage,
                        contentColor = if (session.remainingSeconds < 60) colors.error else colors.deepOlive,
                        icon = Icons.Outlined.Timer,
                    )
                }
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = { showPaletteDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceCard)
                        .testTag("open_palette_button"),
                ) {
                    Icon(Icons.Outlined.GridOn, contentDescription = "Question Palette", tint = colors.deepOlive)
                }
            }

            Spacer(Modifier.height(8.dp))
            ExamnexProgressBar(
                progress = (session.currentIndex + 1).toFloat() / session.questions.size.coerceAtLeast(1),
                modifier = Modifier.widthIn(max = 980.dp),
                height = 6.dp,
            )

            Spacer(Modifier.height(14.dp))

            // Main Question Content
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().widthIn(max = 980.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (session.poolNote != null) {
                    item {
                        PrototypeNoticeBanner(text = session.poolNote)
                    }
                }
                item {
                    ExamnexEditorialCard(backgroundColor = colors.surfaceCard) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VerificationStatusBadge(question.badge)
                            Text(
                                "${question.subject} · ${question.topic}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = question.questionEn,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryText,
                        )
                    }
                }

                itemsIndexed(question.options) { idx, optionText ->
                    QuestionOptionRow(
                        indexLabel = optionLetters.getOrElse(idx) { "${idx + 1}" },
                        text = optionText,
                        isSelected = selectedOption == idx,
                        onClick = { onSelectAnswer(question.id, idx) },
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { onToggleMarkForReview(question.id) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("mark_review_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isMarked) colors.warningSoft else colors.surfaceCard,
                                contentColor = if (isMarked) colors.warning else colors.primaryText,
                            ),
                        ) {
                            Icon(
                                imageVector = if (isMarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isMarked) "Marked for Review" else "Mark for Review")
                        }

                        TextButton(
                            onClick = { showPaletteDialog = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Palette (${session.questions.size})", color = colors.deepOlive)
                        }
                    }
                }
            }

            // Bottom Navigation Controls (Previous / Next / Submit)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ExamnexSecondaryButton(
                    text = "Previous",
                    onClick = { onGoToQuestion(session.currentIndex - 1) },
                    modifier = Modifier.weight(1f),
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                )
                if (session.currentIndex < session.questions.lastIndex) {
                    ExamnexPrimaryButton(
                        text = "Next",
                        onClick = { onGoToQuestion(session.currentIndex + 1) },
                        modifier = Modifier.weight(1f),
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        testTag = "next_question_button",
                    )
                } else {
                    ExamnexPrimaryButton(
                        text = if (session.isSubmitting) "Submitting..." else "Submit Test",
                        enabled = !session.isSubmitting,
                        onClick = { showSubmitConfirm = true },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Check,
                        testTag = "submit_test_button",
                    )
                }
            }
            if (session.currentIndex < session.questions.lastIndex) {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { showSubmitConfirm = true },
                    enabled = !session.isSubmitting,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("submit_early_button"),
                ) {
                    Text("Finish & Submit Early", color = colors.deepOlive, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showPaletteDialog) {
        AlertDialog(
            onDismissRequest = { showPaletteDialog = false },
            containerColor = colors.creamBackground,
            title = { Text("Question Palette", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExamnexBadge(text = "Answered", containerColor = colors.deepOlive, contentColor = colors.onDeepOlive)
                        ExamnexBadge(text = "Review", containerColor = colors.warningSoft, contentColor = colors.warning)
                        ExamnexBadge(text = "Open", containerColor = colors.surfaceCard, contentColor = colors.secondaryText)
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(5),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.heightIn(max = 260.dp),
                    ) {
                        items(session.questions.size) { idx ->
                            val q = session.questions[idx]
                            val answered = q.id in session.selectedAnswers
                            val review = q.id in session.markedForReview
                            val isCurrent = idx == session.currentIndex
                            val bg = when {
                                review -> colors.warningSoft
                                answered -> colors.deepOlive
                                else -> colors.surfaceCard
                            }
                            val fg = when {
                                review -> colors.warning
                                answered -> colors.onDeepOlive
                                else -> colors.primaryText
                            }
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onGoToQuestion(idx)
                                        showPaletteDialog = false
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = bg,
                                border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) colors.sageAccent else colors.border),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${idx + 1}", style = MaterialTheme.typography.labelLarge, color = fg)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPaletteDialog = false }) {
                    Text("Close", color = colors.deepOlive)
                }
            },
        )
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            containerColor = colors.surfaceCard,
            title = { Text("Submit Practice Test?", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "You answered ${session.selectedAnswers.size} of ${session.questions.size} questions (${session.markedForReview.size} marked for review). Your score and mistakes will be saved.",
                        color = colors.secondaryText,
                    )
                    Text(
                        "Marking: ${session.markingRule.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.deepOlive,
                    )
                }
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = if (session.isSubmitting) "Submitting..." else "Submit Now",
                    enabled = !session.isSubmitting,
                    onClick = {
                        showSubmitConfirm = false
                        onSubmitTest()
                    },
                    testTag = "confirm_submit_test",
                )
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) {
                    Text("Continue Test", color = colors.deepOlive)
                }
            },
        )
    }

    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            containerColor = colors.surfaceCard,
            title = { Text("Leave Active Test?", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "You have answered ${session.selectedAnswers.size} of ${session.questions.size} questions. Exiting now will discard this attempt unless you submit it first.",
                    color = colors.secondaryText,
                )
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = "Discard & Exit",
                    onClick = {
                        showExitConfirm = false
                        onExitSession()
                    },
                    testTag = "confirm_exit_test",
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            showExitConfirm = false
                            onSubmitTest()
                        },
                    ) {
                        Text("Submit First", color = colors.deepOlive)
                    }
                    TextButton(onClick = { showExitConfirm = false }) {
                        Text("Stay", color = colors.deepOlive)
                    }
                }
            },
        )
    }
}

@Composable
fun TestResultsReviewScreen(
    session: ActiveTestSession,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var reviewFilter by rememberSaveable { mutableStateOf("All") }

    val total = session.questions.size.coerceAtLeast(1)
    val breakdown = remember(session) { session.computeNetScoreBreakdown() }
    val correctCount = breakdown.correctCount
    val incorrectCount = breakdown.wrongCount
    val accuracyPercent = (correctCount * 100) / total
    val timeSpentSec = (session.durationSeconds - session.remainingSeconds).coerceAtLeast(0)

    val filteredQuestions = remember(reviewFilter, session) {
        session.questions.mapIndexed { idx, q -> idx to q }.filter { (_, q) ->
            val picked = session.selectedAnswers[q.id]
            when (reviewFilter) {
                "Correct" -> picked == q.correctIndex
                "Incorrect" -> picked != null && picked != q.correctIndex
                "Skipped" -> picked == null
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExamnexScreenHeader(
                    title = "Results & Answer Review",
                    subtitle = "${session.title} · Evaluated Summary",
                    onBack = onDone,
                )
                ExamnexEditorialCard(backgroundColor = colors.softSage) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        CircularReadinessRing(scorePercent = accuracyPercent, label = "Accuracy", size = 94.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ExamnexBadge(
                                text = breakdown.ruleSummary,
                                containerColor = colors.surfaceCard,
                                contentColor = colors.deepOlive,
                            )
                            Text(
                                text = "Net Score: ${breakdown.netScore}  ($correctCount / $total Correct)",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryText,
                            )
                            Text(
                                text = buildString {
                                    append("Incorrect: $incorrectCount · Skipped: ${breakdown.skippedCount}")
                                    if (breakdown.penaltyDeducted > 0.0) {
                                        append(" · Penalty: -${breakdown.penaltyDeducted}")
                                    }
                                    if (session.durationSeconds > 0) {
                                        append(" · Time: ${formatSecondsAsTimer(timeSpentSec)}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.secondaryText,
                            )
                        }
                    }
                }
                ExamnexFilterChipRow(
                    items = listOf("All", "Correct", "Incorrect", "Skipped"),
                    selectedItem = reviewFilter,
                    onSelect = { reviewFilter = it },
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                )
            }
        }

        items(filteredQuestions.size) { i ->
            val (origIdx, q) = filteredQuestions[i]
            val picked = session.selectedAnswers[q.id]
            val isCorrect = picked == q.correctIndex
            val letters = listOf("A", "B", "C", "D")

            ExamnexEditorialCard(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Question ${origIdx + 1}", style = MaterialTheme.typography.titleSmall, color = colors.secondaryText)
                    ExamnexBadge(
                        text = when {
                            picked == null -> "Skipped"
                            isCorrect -> "Correct"
                            else -> "Incorrect"
                        },
                        containerColor = when {
                            picked == null -> colors.warningSoft
                            isCorrect -> colors.successSoft
                            else -> colors.errorSoft
                        },
                        contentColor = when {
                            picked == null -> colors.warning
                            isCorrect -> colors.success
                            else -> colors.error
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(q.questionEn, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                Spacer(Modifier.height(10.dp))
                q.options.forEachIndexed { optIdx, text ->
                    val state = when {
                        optIdx == q.correctIndex -> true
                        optIdx == picked && picked != q.correctIndex -> false
                        else -> null
                    }
                    QuestionOptionRow(
                        indexLabel = letters.getOrElse(optIdx) { "${optIdx + 1}" },
                        text = text,
                        isSelected = picked == optIdx,
                        correctState = state,
                        enabled = false,
                        onClick = {},
                    )
                    Spacer(Modifier.height(6.dp))
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.softSageMuted,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Explanation: ${q.explanation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primaryText,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        item {
            ExamnexPrimaryButton(
                text = "Return to Practice Hub",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
