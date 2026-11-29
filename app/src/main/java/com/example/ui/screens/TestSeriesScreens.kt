package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PrototypeMockData
import com.example.model.MonthlyMockItem
import com.example.model.WeeklyTestItem
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun WeeklyTestsScreen(
    uiState: ExamnexUiState,
    onStartWeeklyTest: (WeeklyTestItem) -> Unit,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleMarkForReview: (String) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onSubmitTest: () -> Unit,
    onExitSession: () -> Unit,
    onBack: () -> Unit,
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

    var selectedForInstructions by remember { mutableStateOf<WeeklyTestItem?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExamnexScreenHeader(
                        title = "Weekly Tests",
                        subtitle = "Syllabus-anchored weekly assessments with timed review",
                        onBack = onBack,
                    )
                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Local test series active.",
                        )
                    }
                }
            }

            items(PrototypeMockData.weeklyTests, key = { it.id }) { test ->
                val realCompletion = if (uiState.isAuthenticatedDemo) null else {
                    uiState.completedSessions.firstOrNull { it.title == test.title }
                }
                val displayStatus = when {
                    uiState.isAuthenticatedDemo -> test.status
                    realCompletion != null -> "Completed · ${realCompletion.accuracy}%"
                    test.status.startsWith("Completed") -> "Available Now"
                    else -> test.status
                }
                val isCompleted = displayStatus.startsWith("Completed")
                ExamnexEditorialCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                    backgroundColor = if (displayStatus.startsWith("Available")) colors.softSage else colors.surfaceCard,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExamnexBadge(
                            text = test.examName,
                            containerColor = colors.surfaceCard,
                            contentColor = colors.deepOlive,
                        )
                        ExamnexBadge(
                            text = displayStatus,
                            containerColor = if (isCompleted) colors.successSoft else colors.warningSoft,
                            contentColor = if (isCompleted) colors.success else colors.warning,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(test.title, style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                    Spacer(Modifier.height(4.dp))
                    Text("Syllabus: ${test.syllabus}", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${test.questionCount} Questions", style = MaterialTheme.typography.labelMedium, color = colors.primaryText)
                        Text("${test.durationMinutes} Mins", style = MaterialTheme.typography.labelMedium, color = colors.primaryText)
                        Text(
                            text = if (!uiState.isAuthenticatedDemo && test.scheduledLabel.startsWith("Completed")) "Ready to attempt" else test.scheduledLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExamnexSecondaryButton(
                            text = "Test Instructions",
                            onClick = { selectedForInstructions = test },
                            modifier = Modifier.weight(1f),
                        )
                        ExamnexPrimaryButton(
                            text = if (isCompleted) "Retake / Review" else "Start Weekly Test",
                            onClick = { onStartWeeklyTest(test) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (selectedForInstructions != null) {
        val t = selectedForInstructions!!
        AlertDialog(
            onDismissRequest = { selectedForInstructions = null },
            containerColor = colors.surfaceCard,
            title = { Text(t.title, color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Syllabus: ${t.syllabus}", style = MaterialTheme.typography.bodyMedium, color = colors.primaryText)
                    Text("Duration: ${t.durationMinutes} minutes · ${t.questionCount} questions", style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
                    HorizontalDivider(color = colors.border)
                    t.instructions.forEachIndexed { idx, line ->
                        Text("${idx + 1}. $line", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    }
                }
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = "Start Test",
                    onClick = {
                        selectedForInstructions = null
                        onStartWeeklyTest(t)
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { selectedForInstructions = null }) {
                    Text("Close", color = colors.deepOlive)
                }
            },
        )
    }
}

@Composable
fun MonthlyMocksScreen(
    uiState: ExamnexUiState,
    onStartMonthlyMock: (MonthlyMockItem) -> Unit,
    onSelectAnswer: (String, Int) -> Unit,
    onToggleMarkForReview: (String) -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onSubmitTest: () -> Unit,
    onExitSession: () -> Unit,
    onBack: () -> Unit,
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

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var inspectMock by remember { mutableStateOf<MonthlyMockItem?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExamnexScreenHeader(
                        title = "Monthly Mock Exams",
                        subtitle = "Full-exam interface with timer, question navigation & historical analysis",
                        onBack = onBack,
                    )
                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Sample benchmark data shown.",
                        )
                    }
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = colors.surfaceCard,
                        contentColor = colors.deepOlive,
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Available Mocks") },
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Mock History & Analysis") },
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                items(PrototypeMockData.monthlyMocks, key = { it.id }) { mock ->
                    ExamnexEditorialCard(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExamnexBadge(text = mock.examName, containerColor = colors.softSage, contentColor = colors.deepOlive)
                            Text("${mock.maxMarks} Marks", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.primaryText)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(mock.title, style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${mock.totalQuestions} Sample Qs · ${mock.durationMinutes} Mins · ${mock.negativeRule}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExamnexSecondaryButton(
                                text = "Exam Instructions",
                                onClick = { inspectMock = mock },
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexPrimaryButton(
                                text = "Launch Full Mock",
                                onClick = { onStartMonthlyMock(mock) },
                                modifier = Modifier.weight(1f),
                                icon = Icons.Filled.PlayArrow,
                            )
                        }
                    }
                }
            } else {
                val realMockHistory = uiState.completedSessions.filter { it.testType == "MONTHLY_MOCK" }
                if (uiState.isAuthenticatedDemo) {
                    item {
                        ExamnexEditorialCard(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                            backgroundColor = colors.softSage,
                        ) {
                            Text("Mock Score Trend (Sample History)", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(10.dp))
                            ScoreTrendLineChart(points = PrototypeMockData.scoreTrendPoints)
                        }
                    }
                    items(PrototypeMockData.monthlyMocks, key = { "hist_${it.id}" }) { mock ->
                        ExamnexEditorialCard(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mock.previousDate ?: mock.title, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                                    Text("${mock.examName} · Accuracy vs Speed Benchmark", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                                }
                                ExamnexBadge(
                                    text = "${mock.previousScorePercent ?: 70}%",
                                    containerColor = colors.successSoft,
                                    contentColor = colors.success,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            ExamnexProgressBar(progress = (mock.previousScorePercent ?: 70) / 100f)
                            Spacer(Modifier.height(10.dp))
                            ExamnexSecondaryButton(
                                text = "Re-attempt Simulation",
                                onClick = { onStartMonthlyMock(mock) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else if (realMockHistory.isEmpty()) {
                    item {
                        ExamnexEmptyState(
                            icon = Icons.Outlined.Assignment,
                            title = "No mock exams completed yet",
                            description = "Launch a Monthly Mock Exam from Available Mocks to record your real score trend and answer history.",
                            actionLabel = "View Available Mocks",
                            onAction = { selectedTab = 0 },
                            modifier = Modifier.widthIn(max = 980.dp),
                        )
                    }
                } else {
                    item {
                        val pts = realMockHistory.take(7).reversed().mapIndexed { idx, s -> "M${idx + 1}" to s.accuracy.toFloat() }
                        ExamnexEditorialCard(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                            backgroundColor = colors.softSage,
                        ) {
                            Text("Your Mock Score Trend", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(10.dp))
                            ScoreTrendLineChart(points = pts)
                        }
                    }
                    items(realMockHistory, key = { "real_hist_${it.id}" }) { sess ->
                        ExamnexEditorialCard(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sess.title, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                                    val netLabel = if (sess.patternVerified) {
                                        "Net: ${sess.netScoreX100 / 100.0} (Penalty -${sess.penaltyDeductedX100 / 100.0})"
                                    } else {
                                        "${sess.score} pts"
                                    }
                                    Text("${sess.correctCount}/${sess.totalQuestions} correct · $netLabel", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                                }
                                ExamnexBadge(
                                    text = "${sess.accuracy}%",
                                    containerColor = colors.successSoft,
                                    contentColor = colors.success,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            ExamnexProgressBar(progress = (sess.accuracy / 100f).coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
    }

    if (inspectMock != null) {
        val m = inspectMock!!
        AlertDialog(
            onDismissRequest = { inspectMock = null },
            containerColor = colors.surfaceCard,
            title = { Text("Mock Exam Instructions", color = colors.primaryText, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.title, style = MaterialTheme.typography.titleSmall, color = colors.deepOlive)
                    Text("Marking: ${m.negativeRule}", style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                    HorizontalDivider(color = colors.border)
                    m.instructions.forEachIndexed { idx, line ->
                        Text("${idx + 1}. $line", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    }
                }
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = "Start Mock Now",
                    onClick = {
                        inspectMock = null
                        onStartMonthlyMock(m)
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { inspectMock = null }) {
                    Text("Cancel", color = colors.deepOlive)
                }
            },
        )
    }
}
