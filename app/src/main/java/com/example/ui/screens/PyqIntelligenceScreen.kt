package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ExamCatalogData
import com.example.model.ExamQuestion
import com.example.model.QuestionVerificationBadge
import com.example.model.TopicFrequencyTrend
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PyqIntelligenceScreen(
    uiState: ExamnexUiState,
    onImportPaper: (Uri, String) -> Unit,
    onClearUploadedPaper: () -> Unit,
    onUpdateBadge: (String, QuestionVerificationBadge) -> Unit,
    onPracticeVerified: (List<ExamQuestion>) -> Unit,
    onAddToRevision: (ExamQuestion) -> Unit,
    onAskTeacher: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val context = LocalContext.current

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedExam by rememberSaveable { mutableStateOf("All Exams") }
    var selectedYear by rememberSaveable { mutableStateOf("All Years") }
    var selectedSubject by rememberSaveable { mutableStateOf("All Subjects") }
    var selectedTopic by rememberSaveable { mutableStateOf("All Topics") }
    var selectedDifficulty by rememberSaveable { mutableStateOf("All Levels") }
    var selectedQuestionDetail by remember { mutableStateOf<ExamQuestion?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
                }
            }.getOrNull() ?: "Uploaded_Paper"
            onImportPaper(uri, fileName)
        }
    }

    val bank = uiState.allPyqQuestions
    val examOptions = listOf("All Exams") + ExamCatalogData.examCategories.map { it.name }
    val yearOptions = remember(bank) {
        listOf("All Years") + bank.map { it.year.toString() }.distinct().sortedDescending()
    }
    val subjectOptions = remember(bank) {
        listOf("All Subjects") + bank.map { it.subject }.distinct()
    }
    val topicOptions = remember(bank) {
        listOf("All Topics") + bank.map { it.topic }.distinct()
    }
    val difficultyOptions = listOf("All Levels", "Easy", "Medium", "Hard")

    val filteredQuestions = remember(bank, searchQuery, selectedExam, selectedYear, selectedSubject, selectedTopic, selectedDifficulty) {
        bank.filter { q ->
            val examName = ExamCatalogData.examCategories.find { it.id == q.examId }?.name ?: q.examId
            val matchExam = selectedExam == "All Exams" || examName.equals(selectedExam, ignoreCase = true)
            val matchYear = selectedYear == "All Years" || q.year.toString() == selectedYear
            val matchSubject = selectedSubject == "All Subjects" || q.subject == selectedSubject
            val matchTopic = selectedTopic == "All Topics" || q.topic == selectedTopic
            val matchDiff = selectedDifficulty == "All Levels" || q.difficulty == selectedDifficulty
            val query = searchQuery.trim()
            val matchQuery = query.isEmpty() ||
                q.questionEn.contains(query, ignoreCase = true) ||
                q.topic.contains(query, ignoreCase = true) ||
                q.subject.contains(query, ignoreCase = true)
            matchExam && matchYear && matchSubject && matchTopic && matchDiff && matchQuery
        }
    }

    val verifiedCount = remember(bank) {
        bank.count { it.badge == QuestionVerificationBadge.VERIFIED_PYQ }
    }
    val repeatedPercent = remember(bank) {
        if (bank.isEmpty()) 0 else (bank.count { it.frequencyCount >= 3 } * 100) / bank.size
    }
    val verifiedFilteredCount = remember(filteredQuestions) {
        filteredQuestions.count { it.badge == QuestionVerificationBadge.VERIFIED_PYQ }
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ExamnexScreenHeader(
                        title = "PYQ Intelligence",
                        subtitle = "Past paper extraction, verified questions & recurring topic trends",
                    )
                    if (uiState.isAuthenticatedDemo) {
                        PrototypeNoticeBanner(
                            text = "Offline Sample Preview · Starter bank active (${bank.size} questions). Import papers locally to test extraction.",
                        )
                    }
                }
            }

            // Real SAF Document Picker Zone + Extraction Summary + Practice Launcher
            item {
                ExamnexEditorialCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    backgroundColor = colors.surfaceCard,
                ) {
                    val launchPicker = {
                        filePickerLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain"))
                    }
                    if (isWide) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_pyq_research),
                                contentDescription = "PYQ research desk",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.width(220.dp).height(155.dp).clip(RoundedCornerShape(14.dp)),
                            )
                            UploadDropZoneContent(
                                uploadedPaperName = uiState.uploadedPaperName,
                                isImporting = uiState.isPyqImporting,
                                importSummary = uiState.pyqImportSummary,
                                importError = uiState.pyqImportError,
                                verifiedFilteredCount = verifiedFilteredCount,
                                filteredCount = filteredQuestions.size,
                                onPickFile = launchPicker,
                                onPracticeVerified = { onPracticeVerified(filteredQuestions) },
                                onClearPaper = onClearUploadedPaper,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        UploadDropZoneContent(
                            uploadedPaperName = uiState.uploadedPaperName,
                            isImporting = uiState.isPyqImporting,
                            importSummary = uiState.pyqImportSummary,
                            importError = uiState.pyqImportError,
                            verifiedFilteredCount = verifiedFilteredCount,
                            filteredCount = filteredQuestions.size,
                            onPickFile = launchPicker,
                            onPracticeVerified = { onPracticeVerified(filteredQuestions) },
                            onClearPaper = onClearUploadedPaper,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Dynamic Topic Trends & Real Frequency Summary
            item {
                val containerModifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp)
                if (isWide) {
                    Row(modifier = containerModifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TopicTrendsCard(
                            trends = uiState.dynamicPyqTrends,
                            modifier = Modifier.weight(1.2f),
                        )
                        FrequencySummaryCard(
                            verifiedCount = verifiedCount,
                            totalCount = bank.size,
                            importedCount = uiState.importedPyqs.size,
                            repeatedPercent = repeatedPercent,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                } else {
                    Column(modifier = containerModifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        FrequencySummaryCard(
                            verifiedCount = verifiedCount,
                            totalCount = bank.size,
                            importedCount = uiState.importedPyqs.size,
                            repeatedPercent = repeatedPercent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        TopicTrendsCard(
                            trends = uiState.dynamicPyqTrends,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Search & Multi-Facet Filters (Exam, Year, Subject, Topic, Difficulty)
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Question Bank Explorer (${filteredQuestions.size}/${bank.size})", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                    ExamnexSearchField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search PYQs by keyword, topic, or subject...",
                        testTag = "pyq_search_input",
                    )
                    Text("Exam & Year", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                    ExamnexFilterChipRow(
                        items = examOptions,
                        selectedItem = selectedExam,
                        onSelect = { selectedExam = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        yearOptions.forEach { yr ->
                            val isSel = yr == selectedYear
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedYear = yr },
                                label = { Text(yr) },
                                shape = RoundedCornerShape(100.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.deepOlive,
                                    selectedLabelColor = colors.onDeepOlive,
                                    containerColor = colors.surfaceCard,
                                    labelColor = colors.primaryText,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = colors.border,
                                    selectedBorderColor = colors.deepOlive,
                                ),
                            )
                        }
                        difficultyOptions.forEach { diff ->
                            val isSel = diff == selectedDifficulty
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedDifficulty = diff },
                                label = { Text(diff) },
                                shape = RoundedCornerShape(100.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.deepOlive,
                                    selectedLabelColor = colors.onDeepOlive,
                                    containerColor = colors.surfaceCard,
                                    labelColor = colors.primaryText,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSel,
                                    borderColor = colors.border,
                                    selectedBorderColor = colors.deepOlive,
                                ),
                            )
                        }
                    }
                    Text("Subject & Topic", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                    ExamnexFilterChipRow(
                        items = subjectOptions,
                        selectedItem = selectedSubject,
                        onSelect = { selectedSubject = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                    ExamnexFilterChipRow(
                        items = topicOptions,
                        selectedItem = selectedTopic,
                        onSelect = { selectedTopic = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    )
                }
            }

            if (filteredQuestions.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.FilterAltOff,
                        title = "No matching PYQs",
                        description = "Adjust your exam, year, subject, topic, or difficulty filters.",
                        actionLabel = "Clear All Filters",
                        onAction = {
                            searchQuery = ""
                            selectedExam = "All Exams"
                            selectedYear = "All Years"
                            selectedSubject = "All Subjects"
                            selectedTopic = "All Topics"
                            selectedDifficulty = "All Levels"
                        },
                        modifier = Modifier.widthIn(max = 1040.dp),
                    )
                }
            } else {
                items(filteredQuestions, key = { it.id }) { q ->
                    PyqQuestionCard(
                        question = q,
                        onClick = { selectedQuestionDetail = q },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
                    )
                }
            }
        }
    }

    if (selectedQuestionDetail != null) {
        val q = selectedQuestionDetail!!
        ModalBottomSheet(
            onDismissRequest = { selectedQuestionDetail = null },
            containerColor = colors.creamBackground,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VerificationStatusBadge(q.badge)
                    Text("${q.sourcePaper} · ${q.year}", style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
                }
                Text("${q.subject} · ${q.topic}", style = MaterialTheme.typography.labelLarge, color = colors.sageAccent)
                Text(q.questionEn, style = MaterialTheme.typography.titleLarge, color = colors.primaryText)

                val letters = listOf("A", "B", "C", "D")
                q.options.forEachIndexed { idx, opt ->
                    QuestionOptionRow(
                        indexLabel = letters.getOrElse(idx) { "${idx + 1}" },
                        text = opt,
                        isSelected = idx == q.correctIndex,
                        correctState = if (idx == q.correctIndex) true else null,
                        enabled = false,
                        onClick = {},
                    )
                }

                ExamnexEditorialCard(backgroundColor = colors.softSage) {
                    Text(
                        text = if (q.badge == QuestionVerificationBadge.VERIFIED_PYQ) "Verified Explanation" else "Explanation (${q.badge.label})",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.deepOlive,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(q.explanation, style = MaterialTheme.typography.bodyMedium, color = colors.primaryText)
                }

                // Verification Badge Switcher for imported/reviewed items
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Verification Status", style = MaterialTheme.typography.labelSmall, color = colors.secondaryText)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuestionVerificationBadge.entries.forEach { badge ->
                            FilterChip(
                                selected = q.badge == badge,
                                onClick = {
                                    onUpdateBadge(q.id, badge)
                                    selectedQuestionDetail = q.copy(badge = badge)
                                },
                                label = { Text(badge.label) },
                                shape = RoundedCornerShape(100.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExamnexSecondaryButton(
                        text = "Add to Revision",
                        onClick = {
                            onAddToRevision(q)
                            selectedQuestionDetail = null
                        },
                        icon = Icons.Outlined.BookmarkAdd,
                        modifier = Modifier.weight(1f),
                    )
                    ExamnexPrimaryButton(
                        text = "Ask AI Teacher",
                        onClick = {
                            selectedQuestionDetail = null
                            onAskTeacher()
                        },
                        icon = Icons.Outlined.AutoAwesome,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun UploadDropZoneContent(
    uploadedPaperName: String?,
    isImporting: Boolean,
    importSummary: String?,
    importError: String?,
    verifiedFilteredCount: Int,
    filteredCount: Int,
    onPickFile: () -> Unit,
    onPracticeVerified: () -> Unit,
    onClearPaper: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.softSageMuted)
                .border(1.5.dp, colors.sageAccent, RoundedCornerShape(16.dp))
                .clickable(enabled = !isImporting, onClick = onPickFile)
                .padding(16.dp)
                .testTag("pyq_upload_zone"),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.UploadFile, contentDescription = "Upload paper", tint = colors.deepOlive, modifier = Modifier.size(30.dp))
                Text("Upload Question Paper", style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                Text(
                    "PDF, JPG/PNG, or TXT · Real SHA-256 deduplicated extraction",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExamnexPrimaryButton(
                text = if (isImporting) "Extracting..." else "Choose PDF / Image / TXT",
                enabled = !isImporting,
                onClick = onPickFile,
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.FolderOpen,
                testTag = "pyq_pick_file_button",
            )
            ExamnexSecondaryButton(
                text = if (verifiedFilteredCount > 0) "Practice Verified ($verifiedFilteredCount)" else "Practice ($filteredCount)",
                enabled = filteredCount > 0 && !isImporting,
                onClick = onPracticeVerified,
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.PlayArrow,
                testTag = "pyq_practice_verified_button",
            )
        }

        if (isImporting) {
            ExamnexLoadingState(message = "Reading ${uploadedPaperName ?: "paper"} & extracting MCQs...")
        }

        if (importError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.errorSoft,
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = importError,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primaryText,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClearPaper) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss error", tint = colors.error)
                    }
                }
            }
        } else if (uploadedPaperName != null && importSummary != null) {
            ExamnexEditorialCard(
                backgroundColor = colors.softSage,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Import Summary · $uploadedPaperName", style = MaterialTheme.typography.titleSmall, color = colors.primaryText)
                        Text(importSummary, style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                    }
                    IconButton(onClick = onClearPaper) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss summary", tint = colors.deepOlive)
                    }
                }
            }
        }
    }
}

@Composable
private fun FrequencySummaryCard(
    verifiedCount: Int,
    totalCount: Int,
    importedCount: Int,
    repeatedPercent: Int,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier, backgroundColor = colors.softSage) {
        Text("Question Bank Scope", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Current bank: $totalCount Qs ($importedCount user-imported) · Curated starter bank",
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExamnexMetricCard(
                label = "Verified PYQs",
                value = "$verifiedCount",
                supporting = "Of $totalCount total stored",
                icon = Icons.Filled.Verified,
                modifier = Modifier.weight(1f),
            )
            ExamnexMetricCard(
                label = "Repeated Concepts",
                value = "$repeatedPercent%",
                supporting = "Frequency ≥ 3 times",
                icon = Icons.Outlined.Repeat,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TopicTrendsCard(
    trends: List<TopicFrequencyTrend>,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier) {
        Text("Topic Trends (Live Bank)", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
        Text("Computed dynamically from curated + imported questions", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
        Spacer(Modifier.height(12.dp))
        TopicFrequencyList(trends = trends)
    }
}

@Composable
private fun PyqQuestionCard(
    question: ExamQuestion,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VerificationStatusBadge(question.badge)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${question.examId.uppercase()} · ${question.year} · ${question.difficulty}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = question.questionEn,
            style = MaterialTheme.typography.titleMedium,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${question.subject} · ${question.topic}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            ExamnexBadge(
                text = "Asked ${question.frequencyCount}x",
                containerColor = colors.softSageMuted,
                contentColor = colors.deepOlive,
            )
        }
    }
}

@Composable
fun VerificationStatusBadge(badge: QuestionVerificationBadge) {
    val colors = ExamnexTheme.colors
    val (bg, fg, icon) = when (badge) {
        QuestionVerificationBadge.VERIFIED_PYQ -> Triple(colors.successSoft, colors.success, Icons.Filled.Verified)
        QuestionVerificationBadge.AI_PRACTICE -> Triple(colors.softSage, colors.deepOlive, Icons.Outlined.AutoAwesome)
        QuestionVerificationBadge.UNVERIFIED -> Triple(colors.warningSoft, colors.warning, Icons.Outlined.HelpOutline)
    }
    ExamnexBadge(text = badge.label, containerColor = bg, contentColor = fg, icon = icon)
}
