package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MistakeEntry
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun MistakeBookScreen(
    uiState: ExamnexUiState,
    onRetrySubmit: (String, Int) -> Unit,
    onSaveToRevision: (com.example.model.ExamQuestion) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var selectedSubject by rememberSaveable { mutableStateOf("All Subjects") }
    var selectedTopic by rememberSaveable { mutableStateOf("All Topics") }
    var retryEntry by remember { mutableStateOf<MistakeEntry?>(null) }
    var retryPickedOption by remember { mutableStateOf<Int?>(null) }

    val subjects = remember(uiState.mistakes) {
        listOf("All Subjects") + uiState.mistakes.map { it.question.subject }.distinct()
    }
    val topics = remember(uiState.mistakes) {
        listOf("All Topics") + uiState.mistakes.map { it.question.topic }.distinct()
    }
    val filtered = remember(uiState.mistakes, selectedSubject, selectedTopic) {
        uiState.mistakes.filter { m ->
            (selectedSubject == "All Subjects" || m.question.subject == selectedSubject) &&
                (selectedTopic == "All Topics" || m.question.topic == selectedTopic)
        }
    }

    val unresolvedCount = uiState.mistakes.count { !it.isResolved }
    val totalErrors = uiState.mistakes.sumOf { it.errorCount }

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
                        title = "Mistake Book",
                        subtitle = "Turn recurring errors into durable exam recall",
                        onBack = onBack,
                    )
                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Sample mistake entries shown.",
                        )
                    }
                    ExamnexEditorialCard(backgroundColor = colors.softSage) {
                        Text("Personal Weakness Summary", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                        Spacer(Modifier.height(6.dp))
                        val topWeakSubject = uiState.mistakes.filter { !it.isResolved }.groupBy { it.question.subject }.maxByOrNull { it.value.size }?.key
                        Text(
                            text = if (uiState.mistakes.isEmpty()) {
                                "No mistakes logged yet. Incorrect answers from Daily Training, Weekly Tests, and Monthly Mocks are captured here automatically."
                            } else if (topWeakSubject != null) {
                                "Highest recurring friction in $topWeakSubject ($unresolvedCount active mistakes). Retry and resolve them to boost your accuracy."
                            } else {
                                "All ${uiState.mistakes.size} logged mistakes have been resolved!"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExamnexMetricCard(
                                label = "Active Mistakes",
                                value = "$unresolvedCount",
                                supporting = "${uiState.mistakes.size} total logged",
                                icon = Icons.Outlined.BookmarkRemove,
                                modifier = Modifier.weight(1f),
                            )
                            ExamnexMetricCard(
                                label = "Total Error Hits",
                                value = "$totalErrors",
                                supporting = "Across evaluated tests",
                                icon = Icons.Outlined.TrendingDown,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    if (uiState.mistakes.isNotEmpty()) {
                        ExamnexFilterChipRow(
                            items = subjects,
                            selectedItem = selectedSubject,
                            onSelect = { selectedSubject = it },
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                        ExamnexFilterChipRow(
                            items = topics,
                            selectedItem = selectedTopic,
                            onSelect = { selectedTopic = it },
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }
                }
            }

            if (uiState.mistakes.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.CheckCircle,
                        title = "Mistake Book is clean",
                        description = "Wrong answers from your evaluated tests will automatically appear here for targeted retry.",
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }
            } else if (filtered.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.CheckCircle,
                        title = "No mistakes in this filter",
                        description = "Switch filters to inspect other subjects or topics.",
                        actionLabel = "Show All Mistakes",
                        onAction = {
                            selectedSubject = "All Subjects"
                            selectedTopic = "All Topics"
                        },
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }
            } else {
                items(filtered, key = { it.id }) { entry ->
                    MistakeItemCard(
                        entry = entry,
                        onRetry = {
                            retryEntry = entry
                            retryPickedOption = null
                        },
                        onSaveToRevision = { onSaveToRevision(entry.question) },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                    )
                }
            }
        }
    }

    if (retryEntry != null) {
        val entry = retryEntry!!
        val letters = listOf("A", "B", "C", "D")
        AlertDialog(
            onDismissRequest = { retryEntry = null },
            containerColor = colors.creamBackground,
            title = {
                Text("Retry Question", color = colors.primaryText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(entry.question.questionEn, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                    entry.question.options.forEachIndexed { idx, opt ->
                        QuestionOptionRow(
                            indexLabel = letters.getOrElse(idx) { "${idx + 1}" },
                            text = opt,
                            isSelected = retryPickedOption == idx,
                            onClick = { retryPickedOption = idx },
                        )
                    }
                }
            },
            confirmButton = {
                ExamnexPrimaryButton(
                    text = "Check Answer",
                    enabled = retryPickedOption != null,
                    onClick = {
                        val picked = retryPickedOption ?: return@ExamnexPrimaryButton
                        onRetrySubmit(entry.id, picked)
                        retryEntry = null
                    },
                    testTag = "confirm_retry_mistake",
                )
            },
            dismissButton = {
                TextButton(onClick = { retryEntry = null }) {
                    Text("Cancel", color = colors.deepOlive)
                }
            },
        )
    }
}

@Composable
private fun MistakeItemCard(
    entry: MistakeEntry,
    onRetry: () -> Unit,
    onSaveToRevision: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${entry.question.subject} · ${entry.question.topic}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.sageAccent,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExamnexBadge(
                    text = if (entry.isResolved) "Resolved" else "Missed ${entry.errorCount}x",
                    containerColor = if (entry.isResolved) colors.successSoft else colors.errorSoft,
                    contentColor = if (entry.isResolved) colors.success else colors.error,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(entry.question.questionEn, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceMuted,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Your last choice: ${entry.question.options.getOrElse(entry.lastWrongIndex) { "" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
                Text(
                    text = "Correct answer: ${entry.question.options.getOrElse(entry.question.correctIndex) { "" }}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.success,
                )
                Text(
                    text = "Trap note: ${entry.mistakeReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExamnexSecondaryButton(
                text = "Save to Revision",
                onClick = onSaveToRevision,
                modifier = Modifier.weight(1f),
            )
            ExamnexPrimaryButton(
                text = if (entry.isResolved) "Practice Again" else "Retry Question",
                onClick = onRetry,
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.Replay,
                testTag = "retry_mistake_${entry.id}",
            )
        }
    }
}
