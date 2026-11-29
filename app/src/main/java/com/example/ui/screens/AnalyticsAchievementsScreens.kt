package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PrototypeMockData
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun AnalyticsScreen(
    uiState: ExamnexUiState,
    onPracticeWeakArea: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val isDemo = uiState.isAuthenticatedDemo

    val displayAccuracy = if (isDemo) 76 else uiState.averageAccuracy
    val displayQuestions = if (isDemo) 1150 else uiState.questionsPracticed
    val totalMinutes = (if (isDemo) 8 * 60 + 34 else uiState.studyTimeSeconds / 60)
    val timeFormatted = if (totalMinutes >= 60) "${totalMinutes / 60}h ${totalMinutes % 60}m" else "${totalMinutes}m"
    val paceSec = if (isDemo) 44 else if (uiState.questionsPracticed > 0) (uiState.studyTimeSeconds / uiState.questionsPracticed).coerceAtLeast(1) else 0

    val weeklyBars = if (isDemo) {
        PrototypeMockData.weeklyStudyMinutes
    } else {
        uiState.completedSessions.take(7).reversed().mapIndexed { idx, s ->
            "T${idx + 1}" to ((s.durationSeconds - s.remainingSeconds).coerceAtLeast(60) / 60).coerceAtLeast(1)
        }
    }

    val scoreTrend = if (isDemo) {
        PrototypeMockData.scoreTrendPoints
    } else {
        uiState.completedSessions.take(7).reversed().mapIndexed { idx, s ->
            "T${idx + 1}" to s.accuracy.toFloat()
        }
    }

    val weakSubjects = if (isDemo) {
        listOf(
            Triple("Monetary Policy & SLR/SDF", "63% accuracy · +9% improvement over 2 weeks", "High Priority"),
            Triple("Molecular Genetics & Enzymes", "68% accuracy · 2 recurring mistakes", "Medium Priority"),
            Triple("Time, Work & Reciprocal Ratios", "72% accuracy · Speed can improve by 12s/Q", "Speed Drill"),
        )
    } else {
        uiState.subjectMastery.filter { it.accuracyPercent < 70 }.map { subj ->
            Triple(
                subj.subject,
                "${subj.accuracyPercent}% accuracy across ${subj.practicedCount} practiced questions",
                "Focus Priority",
            )
        }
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
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExamnexScreenHeader(
                        title = "Performance Analytics",
                        subtitle = "Accuracy, speed, topic mastery & evaluated test history",
                        onBack = onBack,
                    )
                    if (isDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Sample analytics metrics shown.",
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ExamnexMetricCard(
                            label = "Accuracy",
                            value = "$displayAccuracy%",
                            supporting = if (isDemo) "+4% vs last week (sample)" else "${uiState.testsCompleted} evaluated tests",
                            icon = Icons.Outlined.TrackChanges,
                            highlighted = true,
                            modifier = Modifier.weight(1f),
                        )
                        ExamnexMetricCard(
                            label = "Practiced",
                            value = "$displayQuestions Qs",
                            supporting = "${uiState.subjectMastery.size} subjects tracked",
                            icon = Icons.Outlined.FactCheck,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ExamnexMetricCard(
                            label = "Time Spent",
                            value = timeFormatted,
                            supporting = "Cumulative study log",
                            icon = Icons.Outlined.Schedule,
                            modifier = Modifier.weight(1f),
                        )
                        ExamnexMetricCard(
                            label = "Pace",
                            value = "$paceSec sec/Q",
                            supporting = if (paceSec == 0) "No questions timed yet" else "Average response pace",
                            icon = Icons.Outlined.Speed,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Activity + Score Trends
            item {
                val container = Modifier.fillMaxWidth().widthIn(max = 1040.dp)
                if (isWide) {
                    Row(modifier = container, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        ExamnexEditorialCard(modifier = Modifier.weight(1f)) {
                            Text("Session Duration (mins)", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(12.dp))
                            if (weeklyBars.isEmpty()) {
                                Text("Complete a practice test to populate session durations.", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                            } else {
                                WeeklyActivityBarChart(data = weeklyBars)
                            }
                        }
                        ExamnexEditorialCard(modifier = Modifier.weight(1f)) {
                            Text("Score Trends", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(12.dp))
                            if (scoreTrend.isEmpty()) {
                                Text("Complete a test to track your accuracy trend over time.", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                            } else {
                                ScoreTrendLineChart(points = scoreTrend)
                            }
                        }
                    }
                } else {
                    Column(modifier = container, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ExamnexEditorialCard {
                            Text("Session Duration (mins)", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(12.dp))
                            if (weeklyBars.isEmpty()) {
                                Text("Complete a practice test to populate session durations.", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                            } else {
                                WeeklyActivityBarChart(data = weeklyBars)
                            }
                        }
                        ExamnexEditorialCard {
                            Text("Score Trends", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                            Spacer(Modifier.height(12.dp))
                            if (scoreTrend.isEmpty()) {
                                Text("Complete a test to track your accuracy trend over time.", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                            } else {
                                ScoreTrendLineChart(points = scoreTrend)
                            }
                        }
                    }
                }
            }

            // Subject Performance & Topic Mastery
            item {
                ExamnexEditorialCard(modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp)) {
                    Text("Subject Performance & Topic Mastery", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                    Spacer(Modifier.height(14.dp))
                    if (uiState.subjectMastery.isEmpty()) {
                        Text(
                            text = "No subject progress recorded yet. Accuracy per subject updates automatically after you submit Daily Training or Weekly Tests.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            uiState.subjectMastery.forEach { subj ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(subj.subject, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                                        Text("${subj.practicedCount} Qs · ${subj.accuracyPercent}%", style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
                                    }
                                    ExamnexProgressBar(progress = subj.progress)
                                }
                            }
                        }
                    }
                }
            }

            // Weak Areas & Improvement Indicators
            item {
                ExamnexEditorialCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    backgroundColor = colors.softSage,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Weak Areas & Improvement Indicators",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryText,
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                        )
                        ExamnexBadge(text = "Focus Priority", containerColor = colors.warningSoft, contentColor = colors.warning)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (weakSubjects.isEmpty()) {
                        Text(
                            text = "No weak subjects flagged yet. Any subject below 70% accuracy or logged in Mistake Book will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText,
                        )
                    } else {
                        weakSubjects.forEach { (topic, detail, badge) ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceCard,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(topic, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                                        Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                                    }
                                    ExamnexBadge(text = badge, containerColor = colors.softSageMuted, contentColor = colors.deepOlive)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    ExamnexPrimaryButton(
                        text = "Open Mistake Book (${uiState.mistakes.count { !it.isResolved }} active)",
                        onClick = onPracticeWeakArea,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
fun AchievementsScreen(
    uiState: ExamnexUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val xp = uiState.profile.xpPoints
    val level = 1 + (xp / 500)
    val nextLevelRemainder = 500 - (xp % 500)
    val levelPercent = (((xp % 500) / 500f) * 100f).toInt().coerceIn(0, 100)
    val badgesList = if (uiState.isAuthenticatedDemo) PrototypeMockData.achievements else uiState.earnedAchievements
    val activeStreakCount = uiState.profile.streakDays.coerceIn(0, 7)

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
                        title = "Achievements",
                        subtitle = "Consistency streaks, XP milestones & earned study badges",
                        onBack = onBack,
                    )

                    ExamnexEditorialCard(backgroundColor = colors.softSage) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                ExamnexBadge(text = "Level $level Aspirant", containerColor = colors.surfaceCard, contentColor = colors.deepOlive)
                                Spacer(Modifier.height(8.dp))
                                Text("$xp XP Earned", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.primaryText)
                                Text("$nextLevelRemainder XP to Level ${level + 1}", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                            }
                            CircularReadinessRing(scorePercent = levelPercent, label = "Level $level", size = 84.dp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("7-Day Consistency Streak (${uiState.profile.streakDays} Days Total)", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { idx, day ->
                                val active = idx < activeStreakCount
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (active) colors.deepOlive else colors.surfaceCard),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (active) Icons.Filled.Check else Icons.Outlined.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (active) colors.onDeepOlive else colors.secondaryText,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(day, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                                }
                            }
                        }
                    }
                }
            }

            if (badgesList.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.EmojiEvents,
                        title = "No achievements unlocked yet",
                        description = "Complete your first evaluated Daily Training sprint or achieve 80%+ accuracy to unlock real XP badges.",
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }
            } else {
                items(badgesList, key = { it.id }) { badge ->
                    ExamnexEditorialCard(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                        backgroundColor = if (badge.unlocked) colors.surfaceCard else colors.surfaceMuted,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (badge.unlocked) colors.softSage else colors.border),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (badge.unlocked) Icons.Filled.EmojiEvents else Icons.Outlined.Lock,
                                    contentDescription = badge.title,
                                    tint = if (badge.unlocked) colors.deepOlive else colors.secondaryText,
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(badge.title, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                                    ExamnexBadge(
                                        text = "+${badge.xpReward} XP",
                                        containerColor = if (badge.unlocked) colors.successSoft else colors.softSageMuted,
                                        contentColor = if (badge.unlocked) colors.success else colors.secondaryText,
                                    )
                                }
                                Text(badge.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                                ExamnexProgressBar(progress = badge.progress, height = 6.dp)
                                Text(badge.milestone, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                            }
                        }
                    }
                }
            }
        }
    }
}
