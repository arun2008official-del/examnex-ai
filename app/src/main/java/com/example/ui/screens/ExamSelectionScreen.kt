package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PrototypeMockData
import com.example.model.ExamCategory
import com.example.model.ExamDifficulty
import com.example.model.ExamGroup
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamSelectionScreen(
    activeExamId: String,
    onSelectExamAndStart: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf(ExamGroup.ALL) }
    var detailExam by remember { mutableStateOf<ExamCategory?>(null) }

    val filteredExams = remember(searchQuery, selectedGroup) {
        PrototypeMockData.examCategories.filter { exam ->
            val matchesGroup = selectedGroup == ExamGroup.ALL || exam.group == selectedGroup
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                exam.name.contains(q, ignoreCase = true) ||
                exam.fullName.contains(q, ignoreCase = true) ||
                exam.subjects.any { it.contains(q, ignoreCase = true) }
            matchesGroup && matchesQuery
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
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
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
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExamnexScreenHeader(
                        title = "Exam Selection",
                        subtitle = "Choose your competitive track to view syllabus, pattern & PYQ depth",
                        onBack = onBack,
                    )
                    ExamnexSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search TNPSC, UPSC, NEET, Banking, or subject...",
                        testTag = "exam_search_input",
                    )
                    ExamnexFilterChipRow(
                        items = ExamGroup.entries.map { it.label },
                        selectedItem = selectedGroup.label,
                        onSelect = { label ->
                            selectedGroup = ExamGroup.entries.first { it.label == label }
                        },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }

            if (filteredExams.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.SearchOff,
                        title = "No matching exam track",
                        description = "Try clearing your search or switching to All Exams.",
                        actionLabel = "Reset Filters",
                        onAction = {
                            searchQuery = ""
                            selectedGroup = ExamGroup.ALL
                        },
                        modifier = Modifier.widthIn(max = 1040.dp),
                    )
                }
            } else {
                val rows = if (isWide) filteredExams.chunked(2) else filteredExams.map { listOf(it) }
                items(rows.size) { rowIdx ->
                    val pair = rows[rowIdx]
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        pair.forEach { exam ->
                            ExamCategoryCard(
                                exam = exam,
                                isActive = exam.id == activeExamId,
                                onInspect = { detailExam = exam },
                                onStart = { onSelectExamAndStart(exam.id) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (isWide && pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (detailExam != null) {
        val exam = detailExam!!
        ModalBottomSheet(
            onDismissRequest = { detailExam = null },
            containerColor = colors.creamBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExamnexBadge(
                        text = exam.group.label,
                        containerColor = colors.softSage,
                        contentColor = colors.deepOlive,
                    )
                    DifficultyBadge(exam.difficulty)
                }
                Text(
                    text = exam.name,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryText,
                )
                Text(
                    text = exam.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryText,
                )

                ExamnexEditorialCard(backgroundColor = colors.surfaceCard) {
                    Text("Exam Pattern & Marking", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    Spacer(Modifier.height(8.dp))
                    Text(exam.patternSummary, style = MaterialTheme.typography.bodyMedium, color = colors.secondaryText)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ExamMetaPill("Duration", exam.durationLabel, Modifier.weight(1f))
                        ExamMetaPill("Total Marks", exam.totalMarks, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Negative Marking: ${exam.negativeMarking}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colors.primaryText,
                    )
                }

                ExamnexEditorialCard(backgroundColor = colors.surfaceCard) {
                    Text("Core Subjects", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    Spacer(Modifier.height(10.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        exam.subjects.forEach { subj ->
                            ExamnexBadge(
                                text = subj,
                                containerColor = colors.softSageMuted,
                                contentColor = colors.primaryText,
                            )
                        }
                    }
                }

                ExamnexEditorialCard(backgroundColor = colors.surfaceCard) {
                    Text("Syllabus Preview", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                    Spacer(Modifier.height(10.dp))
                    exam.syllabusTopics.forEach { (subject, topics) ->
                        Text(
                            text = subject,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.deepOlive,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        topics.forEach { topic ->
                            Row(
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.Circle, contentDescription = null, tint = colors.sageAccent, modifier = Modifier.size(6.dp))
                                Text(topic, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                            }
                        }
                    }
                }

                ExamnexPrimaryButton(
                    text = if (exam.id == activeExamId) "Active Track · Continue Learning" else "Start Preparation for ${exam.name}",
                    onClick = {
                        detailExam = null
                        onSelectExamAndStart(exam.id)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.CheckCircle,
                    testTag = "start_prep_${exam.id}",
                )
            }
        }
    }
}

@Composable
private fun ExamCategoryCard(
    exam: ExamCategory,
    isActive: Boolean,
    onInspect: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        modifier = modifier.testTag("exam_card_${exam.id}"),
        backgroundColor = if (isActive) colors.softSage else colors.surfaceCard,
        borderColor = if (isActive) colors.deepOlive else colors.border,
        onClick = onInspect,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = exam.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primaryText,
                )
                if (isActive) {
                    ExamnexBadge(
                        text = "Active",
                        containerColor = colors.deepOlive,
                        contentColor = colors.onDeepOlive,
                    )
                }
            }
            DifficultyBadge(exam.difficulty)
        }
        Spacer(Modifier.height(4.dp))
        Text(exam.fullName, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
        Spacer(Modifier.height(10.dp))
        Text(
            text = "${exam.durationLabel} · ${exam.totalMarks} · ${exam.pyqCount} PYQs",
            style = MaterialTheme.typography.labelMedium,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(10.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            exam.subjects.take(3).forEach { subj ->
                ExamnexBadge(
                    text = subj,
                    containerColor = if (isActive) colors.surfaceCard else colors.softSageMuted,
                    contentColor = colors.primaryText,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExamnexSecondaryButton(
                text = "Syllabus & Pattern",
                onClick = onInspect,
                modifier = Modifier.weight(1f),
            )
            ExamnexPrimaryButton(
                text = if (isActive) "Selected" else "Start Prep",
                onClick = onStart,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DifficultyBadge(difficulty: ExamDifficulty) {
    val colors = ExamnexTheme.colors
    val (bg, fg) = when (difficulty) {
        ExamDifficulty.MODERATE -> colors.successSoft to colors.success
        ExamDifficulty.HIGH -> colors.warningSoft to colors.warning
        ExamDifficulty.VERY_HIGH -> colors.errorSoft to colors.error
    }
    ExamnexBadge(text = difficulty.label, containerColor = bg, contentColor = fg)
}

@Composable
private fun ExamMetaPill(label: String, value: String, modifier: Modifier) {
    val colors = ExamnexTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceMuted,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
        }
    }
}
