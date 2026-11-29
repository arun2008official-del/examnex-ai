package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PrototypeMockData
import com.example.model.RevisionBucket
import com.example.model.SubjectMasteryItem
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun DashboardScreen(
    uiState: ExamnexUiState,
    onToggleMission: (String) -> Unit,
    onRetrySync: () -> Unit = {},
    onNavigateRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val targetExam = PrototypeMockData.examCategories.find { it.id == uiState.profile.targetExamId }
        ?: PrototypeMockData.examCategories.first()
    val missions = listOf(
        Triple("m_1", "Review due flashcards in Smart Revision", "Smart Revision"),
        Triple("m_2", "Complete a 20-question Daily Training Sprint", "Daily Training"),
        Triple("m_3", "Inspect verified PYQ explanations", "PYQ Intelligence"),
    )
    val completedMissions = uiState.completedMissionIds.size
    val firstName = uiState.profile.name.trim().substringBefore(" ").ifBlank { "Aspirant" }

    val totalStudyMinutes = uiState.studyTimeSeconds / 60
    val studyTimeLabel = if (totalStudyMinutes >= 60) {
        "${totalStudyMinutes / 60}h ${totalStudyMinutes % 60}m"
    } else {
        "${totalStudyMinutes}m"
    }

    val overdueRevisions = uiState.flashcards.count { it.bucket == RevisionBucket.OVERDUE }
    val dueTodayRevisions = uiState.flashcards.count { it.bucket == RevisionBucket.DUE_TODAY }
    val upcomingRevisions = uiState.flashcards.count { it.bucket == RevisionBucket.UPCOMING }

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
            // Top Greeting & Cloud/Preview Status
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            StudentAvatar(
                                modifier = Modifier.clickable { onNavigateRoute(NavRoutes.PROFILE) },
                                size = 50.dp,
                            )
                            Column {
                                Text(
                                    text = "Welcome, $firstName",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryText,
                                )
                                Text(
                                    text = if (uiState.isAuthenticatedDemo) {
                                        "Target: ${targetExam.name} · Sample Preview"
                                    } else {
                                        "Target: ${targetExam.name}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onNavigateRoute(NavRoutes.PROFILE) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Outlined.Person, contentDescription = "Profile", tint = colors.deepOlive)
                            }
                            IconButton(
                                onClick = { onNavigateRoute(NavRoutes.SETTINGS) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = colors.deepOlive)
                            }
                        }
                    }

                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Sign in with Google to sync your real progress.",
                        )
                    } else if (uiState.isOffline) {
                        PrototypeNoticeBanner(
                            text = "Offline · Changes are cached locally and will sync when online.",
                        )
                    }

                    if (uiState.isWorkspaceLoading) {
                        ExamnexLoadingState(message = "Syncing your study workspace...")
                    } else if (uiState.workspaceError != null) {
                        ExamnexErrorState(
                            message = uiState.workspaceError,
                            onRetry = onRetrySync,
                        )
                    }
                }
            }

            // Deep Forest Olive Hero Readiness Card + 4-Metric Real Overview
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                        .examnexEntrance(delayMillis = 30),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExamnexEditorialCard(
                        backgroundColor = Color(0xFF283024),
                        borderColor = Color(0xFF424B38),
                        contentPadding = PaddingValues(20.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            CircularReadinessRing(
                                scorePercent = uiState.profile.readinessScore,
                                label = "Readiness",
                                size = 96.dp,
                                trackColor = Color(0xFF424B38),
                                indicatorColor = Color(0xFFC5CFB7),
                                valueColor = Color(0xFFF7F7F0),
                                labelColor = Color(0xFFC5CFB7),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ExamnexBadge(
                                    text = "${targetExam.name} Study Goal",
                                    containerColor = Color(0xFF424B38),
                                    contentColor = Color(0xFFF7F7F0),
                                )
                                Text(
                                    text = "${uiState.questionsPracticed} / ${uiState.profile.dailyQuestionGoal} questions practiced",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color(0xFFF7F7F0),
                                )
                                ExamnexProgressBar(
                                    progress = (uiState.questionsPracticed.toFloat() / uiState.profile.dailyQuestionGoal.coerceAtLeast(1)).coerceIn(0f, 1f),
                                    trackColor = Color(0xFF424B38),
                                    indicatorColor = Color(0xFFC5CFB7),
                                )
                                Text(
                                    text = "${uiState.profile.dailyMinutesGoal} min daily target · ${uiState.profile.xpPoints} XP",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFC5CFB7),
                                )
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExamnexMetricCard(
                                label = "Questions",
                                value = "${uiState.questionsPracticed}",
                                supporting = "Goal ${uiState.profile.dailyQuestionGoal}/day",
                                icon = Icons.Outlined.Quiz,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Accuracy",
                                value = "${uiState.averageAccuracy}%",
                                supporting = "${uiState.testsCompleted} tests completed",
                                icon = Icons.Outlined.TrackChanges,
                                highlighted = true,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Study Time",
                                value = studyTimeLabel,
                                supporting = "${uiState.profile.dailyMinutesGoal}m daily goal",
                                icon = Icons.Outlined.Schedule,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Streak & XP",
                                value = "${uiState.profile.streakDays}d · ${uiState.profile.xpPoints}",
                                supporting = if (uiState.profile.streakDays == 0) "Start your first sprint" else "Active streak",
                                icon = Icons.Outlined.LocalFireDepartment,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExamnexMetricCard(
                                label = "Questions",
                                value = "${uiState.questionsPracticed}",
                                supporting = "Goal ${uiState.profile.dailyQuestionGoal}/day",
                                icon = Icons.Outlined.Quiz,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Accuracy",
                                value = "${uiState.averageAccuracy}%",
                                supporting = "${uiState.testsCompleted} tests completed",
                                icon = Icons.Outlined.TrackChanges,
                                highlighted = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExamnexMetricCard(
                                label = "Study Time",
                                value = studyTimeLabel,
                                supporting = "${uiState.profile.dailyMinutesGoal}m daily goal",
                                icon = Icons.Outlined.Schedule,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Streak & XP",
                                value = "${uiState.profile.streakDays}d · ${uiState.profile.xpPoints}",
                                supporting = if (uiState.profile.streakDays == 0) "Start your first sprint" else "Active streak",
                                icon = Icons.Outlined.LocalFireDepartment,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Daily Mission + Continue Learning + Upcoming Revisions + Assessments
            item {
                val containerModifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp)
                if (isWide) {
                    Row(modifier = containerModifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        DailyMissionCard(
                            missions = missions,
                            completedIds = uiState.completedMissionIds,
                            completedCount = completedMissions,
                            onToggleMission = onToggleMission,
                            onStartDaily = { onNavigateRoute(NavRoutes.DAILY) },
                            modifier = Modifier.weight(1f),
                        )
                        ContinueAndUpcomingColumn(
                            uiState = uiState,
                            targetExamName = targetExam.name,
                            overdueRevisions = overdueRevisions,
                            dueTodayRevisions = dueTodayRevisions,
                            upcomingRevisions = upcomingRevisions,
                            onNavigateRoute = onNavigateRoute,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(modifier = containerModifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        DailyMissionCard(
                            missions = missions,
                            completedIds = uiState.completedMissionIds,
                            completedCount = completedMissions,
                            onToggleMission = onToggleMission,
                            onStartDaily = { onNavigateRoute(NavRoutes.DAILY) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ContinueAndUpcomingColumn(
                            uiState = uiState,
                            targetExamName = targetExam.name,
                            overdueRevisions = overdueRevisions,
                            dueTodayRevisions = dueTodayRevisions,
                            upcomingRevisions = upcomingRevisions,
                            onNavigateRoute = onNavigateRoute,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Quick Access to All Major Modules
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Quick Access",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.primaryText,
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val quickItems = listOf(
                            Triple("Daily Training", Icons.Outlined.Bolt, NavRoutes.DAILY),
                            Triple("AI Teacher", Icons.Outlined.AutoAwesome, NavRoutes.TEACHER),
                            Triple("PYQ Bank", Icons.Outlined.LibraryBooks, NavRoutes.PYQ),
                            Triple("My Exams", Icons.Outlined.School, NavRoutes.EXAMS),
                            Triple("Weekly Tests", Icons.Outlined.EventNote, NavRoutes.WEEKLY_TESTS),
                            Triple("Monthly Mocks", Icons.Outlined.Assignment, NavRoutes.MONTHLY_MOCKS),
                            Triple("Mistake Book", Icons.Outlined.BookmarkRemove, NavRoutes.MISTAKE_BOOK),
                            Triple("Smart Revision", Icons.Outlined.Psychology, NavRoutes.SMART_REVISION),
                            Triple("Analytics", Icons.Outlined.Insights, NavRoutes.ANALYTICS),
                            Triple("Achievements", Icons.Outlined.EmojiEvents, NavRoutes.ACHIEVEMENTS),
                        )
                        quickItems.forEach { (label, icon, route) ->
                            val quickInteraction = remember { MutableInteractionSource() }
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .examnexPressScale(quickInteraction)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        interactionSource = quickInteraction,
                                        indication = androidx.compose.foundation.LocalIndication.current,
                                        onClick = { onNavigateRoute(route) },
                                    )
                                    .testTag("quick_$route"),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceCard,
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(icon, contentDescription = label, tint = colors.activeNav, modifier = Modifier.size(18.dp))
                                    Text(label, style = MaterialTheme.typography.labelLarge, color = colors.primaryText)
                                }
                            }
                        }
                    }
                }
            }

            // Subject Mastery & Recent Performance
            item {
                val containerModifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp)
                if (isWide) {
                    Row(modifier = containerModifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        SubjectMasteryCard(
                            masteryItems = uiState.subjectMastery,
                            onStartPractice = { onNavigateRoute(NavRoutes.DAILY) },
                            modifier = Modifier.weight(1f),
                        )
                        RecentPerformanceCard(
                            uiState = uiState,
                            onOpenAnalytics = { onNavigateRoute(NavRoutes.ANALYTICS) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(modifier = containerModifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SubjectMasteryCard(
                            masteryItems = uiState.subjectMastery,
                            onStartPractice = { onNavigateRoute(NavRoutes.DAILY) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        RecentPerformanceCard(
                            uiState = uiState,
                            onOpenAnalytics = { onNavigateRoute(NavRoutes.ANALYTICS) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyMissionCard(
    missions: List<Triple<String, String, String>>,
    completedIds: Set<String>,
    completedCount: Int,
    onToggleMission: (String) -> Unit,
    onStartDaily: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Daily Mission", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
            ExamnexBadge(
                text = "$completedCount / ${missions.size}",
                containerColor = colors.softSage,
                contentColor = colors.deepContrast,
            )
        }
        Spacer(Modifier.height(10.dp))
        missions.forEach { (id, title, moduleTag) ->
            val checked = id in completedIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleMission(id) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggleMission(id) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = colors.deepOlive,
                        checkmarkColor = colors.onDeepOlive,
                    ),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (checked) FontWeight.Normal else FontWeight.Medium,
                        color = if (checked) colors.secondaryText else colors.primaryText,
                    )
                    Text(moduleTag, style = MaterialTheme.typography.labelSmall, color = colors.sageAccent)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ExamnexPrimaryButton(
            text = "Launch Daily Training",
            onClick = onStartDaily,
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.Bolt,
            testTag = "dashboard_start_daily",
        )
    }
}

@Composable
private fun ContinueAndUpcomingColumn(
    uiState: ExamnexUiState,
    targetExamName: String,
    overdueRevisions: Int,
    dueTodayRevisions: Int,
    upcomingRevisions: Int,
    onNavigateRoute: (String) -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    val latestSession = uiState.completedSessions.firstOrNull()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Continue Learning
        ExamnexEditorialCard(onClick = { onNavigateRoute(NavRoutes.PYQ) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ExamnexBadge(text = "Continue Learning", containerColor = colors.softSage, contentColor = colors.deepContrast)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = colors.deepOlive)
            }
            Spacer(Modifier.height(10.dp))
            if (latestSession != null) {
                Text(
                    text = latestSession.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "${latestSession.accuracy}% accuracy · ${latestSession.correctCount}/${latestSession.totalQuestions} correct",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))
                ExamnexProgressBar(progress = (latestSession.accuracy / 100f).coerceIn(0f, 1f))
            } else {
                Text(
                    text = "$targetExamName · Explore Verified PYQs",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (uiState.isAuthenticatedDemo) "Sample preview track ready" else "0 tests completed yet · Start your first practice set",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))
                ExamnexProgressBar(progress = 0f)
            }
        }

        // Upcoming Revisions Card
        ExamnexEditorialCard(
            backgroundColor = colors.softSage,
            onClick = { onNavigateRoute(NavRoutes.SMART_REVISION) },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Upcoming Revisions", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                ExamnexBadge(
                    text = "${overdueRevisions + dueTodayRevisions} Due",
                    containerColor = colors.surfaceCard,
                    contentColor = colors.deepOlive,
                )
            }
            Spacer(Modifier.height(8.dp))
            if (uiState.flashcards.isEmpty()) {
                Text(
                    text = "0 revision cards scheduled yet. Save questions from PYQ Bank or Mistake Book to start spaced recall.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primaryText,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    RevisionCountChip("Overdue", overdueRevisions, colors.errorSoft, colors.error, Modifier.weight(1f))
                    RevisionCountChip("Due Today", dueTodayRevisions, colors.warningSoft, colors.warning, Modifier.weight(1f))
                    RevisionCountChip("Upcoming", upcomingRevisions, colors.surfaceCard, colors.deepOlive, Modifier.weight(1f))
                }
            }
        }

        // Assessments Card
        ExamnexEditorialCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Assessments", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                TextButton(onClick = { onNavigateRoute(NavRoutes.WEEKLY_TESTS) }) {
                    Text("View All", color = colors.activeNav)
                }
            }
            Spacer(Modifier.height(6.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNavigateRoute(NavRoutes.WEEKLY_TESTS) },
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceMuted,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.EventNote, contentDescription = null, tint = colors.deepOlive)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Weekly Tests", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                        Text("Syllabus-anchored timed sprints", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    }
                    ExamnexBadge(text = "Open", containerColor = colors.softSage, contentColor = colors.deepContrast)
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onNavigateRoute(NavRoutes.MONTHLY_MOCKS) },
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceMuted,
                border = BorderStroke(1.dp, colors.border),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.Assignment, contentDescription = null, tint = colors.deepOlive)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Monthly Mock Exams", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                        Text("Full simulation · ${uiState.testsCompleted} completed", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    }
                    ExamnexBadge(text = "Mock", containerColor = colors.warningSoft, contentColor = colors.warning)
                }
            }
        }
    }
}

@Composable
private fun RevisionCountChip(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$count", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
        }
    }
}

@Composable
private fun SubjectMasteryCard(
    masteryItems: List<SubjectMasteryItem>,
    onStartPractice: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier) {
        Text("Subject Mastery", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
        Text(
            text = if (masteryItems.isEmpty()) "No subject practice recorded yet" else "Calculated from your evaluated sessions",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(14.dp))
        if (masteryItems.isEmpty()) {
            Text(
                text = "Complete a Daily Training sprint or Weekly Test to build real subject mastery metrics.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(12.dp))
            ExamnexSecondaryButton(
                text = "Start First Sprint",
                onClick = onStartPractice,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                masteryItems.forEach { item ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(item.subject, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                            Text("${item.accuracyPercent}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.deepOlive)
                        }
                        ExamnexProgressBar(progress = item.progress)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentPerformanceCard(
    uiState: ExamnexUiState,
    onOpenAnalytics: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier, onClick = onOpenAnalytics) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("Recent Performance", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                Text(
                    text = if (uiState.isAuthenticatedDemo) "Sample weekly minutes" else "${uiState.averageAccuracy}% avg accuracy · ${uiState.testsCompleted} tests",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
            }
            TextButton(onClick = onOpenAnalytics) {
                Text("Full Report", color = colors.activeNav)
            }
        }
        Spacer(Modifier.height(10.dp))
        val chartData = when {
            uiState.isAuthenticatedDemo -> PrototypeMockData.weeklyStudyMinutes
            uiState.completedSessions.isNotEmpty() -> uiState.completedSessions.take(7).reversed().mapIndexed { idx, s ->
                "T${idx + 1}" to ((s.durationSeconds - s.remainingSeconds).coerceAtLeast(60) / 60).coerceAtLeast(1)
            }
            else -> emptyList()
        }
        if (chartData.isEmpty()) {
            Text(
                text = "No study sessions recorded yet. Your test duration and score trend will appear here after your first evaluated test.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryText,
            )
        } else {
            WeeklyActivityBarChart(data = chartData)
        }
    }
}
