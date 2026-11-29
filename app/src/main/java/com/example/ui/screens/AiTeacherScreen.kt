package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiTeacherStatus
import com.example.model.AppLanguage
import com.example.model.ChatMessage
import com.example.model.ExamQuestion
import com.example.model.SearchCitation
import com.example.model.SourceAuthorityTier
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun AiTeacherScreen(
    uiState: ExamnexUiState,
    onSwitchLanguage: (AppLanguage) -> Unit,
    onSendMessage: (String, Boolean) -> Unit,
    onRetryError: () -> Unit,
    onClearChat: () -> Unit,
    onUseOfflineFallback: () -> Unit = {},
    onSwitchToLiveAi: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isTamil = uiState.language == AppLanguage.TAMIL

    val suggestedPrompts = if (isTamil) {
        listOf(
            "நடப்பு நிகழ்வு" to "சமீபத்திய RBI பணவியல் கொள்கை மற்றும் 2026 நடப்பு நிகழ்வுகளை அதிகாரப்பூர்வ அரசு ஆதாரங்களுடன் விளக்குக",
            "Explain a topic" to "பணவீக்கம் மற்றும் RBI SLR கருவியை விளக்குக",
            "Teach from PYQ" to "TNPSC பழைய வினாக்களில் (PYQ) அரசியலமைப்புத் திருத்தங்களைக் கற்பிக்கவும்",
            "Generate practice questions" to "இந்திய அரசியலமைப்பு குறித்து பயிற்சி வினா உருவாக்கவும்",
            "Memory tips" to "திருக்குறள் குறள் 381 நினைவுக் குறிப்புகள் தருக",
        )
    } else {
        listOf(
            "Current affairs" to "Explain the latest RBI Monetary Policy repo rate and recent Indian Polity updates using official government sources",
            "Explain a topic" to "Explain how RBI's SLR and SDF control inflation",
            "Teach from PYQ" to "Teach Constitutional Amendments using TNPSC & UPSC PYQ patterns",
            "Generate practice questions" to "Generate practice questions on Indian Polity & Economy",
            "Memory tips" to "Give memory tips for Thirukkural 381 six pillars of state",
        )
    }

    LaunchedEffect(uiState.chatMessages.size, uiState.isTeacherLoading, uiState.teacherError) {
        if (uiState.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem((uiState.chatMessages.size - 1).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp
        val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(bottom = maxOf(86.dp, imeBottom)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header & Language Switch
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (isTamil) "AI ஆசிரியர்" else "AI Teacher",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.primaryText,
                            )
                            val (statusBg, statusFg) = when (uiState.aiTeacherStatus) {
                                AiTeacherStatus.LIVE_FIREBASE_GEMINI,
                                AiTeacherStatus.LIVE_BACKEND_GEMINI,
                                -> colors.successSoft to colors.success
                                AiTeacherStatus.FALLBACK_OFFLINE -> colors.warningSoft to colors.warning
                                AiTeacherStatus.SAMPLE_PREVIEW_ONLY -> colors.softSage to colors.deepOlive
                                AiTeacherStatus.UNAVAILABLE -> colors.errorSoft to colors.error
                            }
                            ExamnexBadge(
                                text = uiState.aiTeacherStatus.label,
                                containerColor = statusBg,
                                contentColor = statusFg,
                                modifier = Modifier.testTag("ai_teacher_status_badge"),
                            )
                        }
                        Text(
                            text = if (isTamil) "ஆங்கிலம் & தமிழ் · Google தேடல் இணைப்பு" else "Bilingual coach · Google Search grounded",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LanguageTogglePill(
                            selected = uiState.language,
                            onSelect = onSwitchLanguage,
                        )
                        if (uiState.chatMessages.isNotEmpty()) {
                            IconButton(
                                onClick = onClearChat,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "New session", tint = colors.deepOlive)
                            }
                        }
                    }
                }

                if (uiState.isFallbackTeacherMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.softSage,
                        border = BorderStroke(1.dp, colors.sageAccent.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("offline_teacher_banner"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isTamil) {
                                    "ஆஃப்லைன் ஆசிரியர் (மாற்று கற்றல் பயன்முறை) · சரிபார்க்கப்பட்ட பாடத்திட்டம் & PYQ."
                                } else {
                                    "Offline Teacher (Fallback Learning Mode) · Verified syllabus & PYQ study."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primaryText,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            TextButton(
                                onClick = onSwitchToLiveAi,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("reconnect_live_ai_button"),
                            ) {
                                Text(
                                    text = if (isTamil) "நேரடி AI" else "Try Live AI",
                                    color = colors.deepOlive,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                } else if (uiState.isAuthenticatedDemo) {
                    PrototypeNoticeBanner(
                        text = if (isTamil) {
                            "ஆஃப்லைன் மாதிரிப் பயன்முறை · உள்ளூர் வழிகாட்டி பதில்கள்."
                        } else {
                            "Offline Sample Preview · Local coaching responses active."
                        },
                    )
                }

                // Suggested Prompts Strip
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestedPrompts.forEach { (shortTitle, fullPrompt) ->
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(100.dp))
                                .clickable(enabled = !uiState.isTeacherLoading) { onSendMessage(fullPrompt, false) }
                                .testTag("prompt_chip_${shortTitle.lowercase().replace(" ", "_")}"),
                            shape = RoundedCornerShape(100.dp),
                            color = colors.softSage,
                            border = BorderStroke(1.dp, colors.sageAccent.copy(alpha = 0.5f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.deepOlive, modifier = Modifier.size(14.dp))
                                Text(shortTitle, style = MaterialTheme.typography.labelMedium, color = colors.primaryText)
                            }
                        }
                    }
                }
            }

            // Chat Body (Empty State / Messages / Loading / Friendly Recovery)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 980.dp),
                contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (uiState.chatMessages.isEmpty() && !uiState.isTeacherLoading && uiState.teacherError == null) {
                    item {
                        ExamnexEditorialCard(
                            backgroundColor = colors.surfaceCard,
                            contentPadding = PaddingValues(20.dp),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_ai_teacher),
                                    contentDescription = "AI Teacher illustration",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                )
                                Text(
                                    text = if (isTamil) "இன்று எதைக் கற்கலாம்?" else "What would you like to master today?",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryText,
                                )
                                Text(
                                    text = if (isTamil) {
                                        "மேலே உள்ள தலைப்புகளைத் தட்டவும் அல்லது உங்கள் சந்தேகத்தைக் கீழே தட்டச்சு செய்யவும்."
                                    } else {
                                        "Tap one of the four quick coaching modes above or ask any concept question below."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryText,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    ExamnexSecondaryButton(
                                        text = if (isTamil) "ஆஃப்லைன் ஆசிரியர்" else "Offline Teacher",
                                        onClick = onUseOfflineFallback,
                                        modifier = Modifier.weight(1f),
                                        icon = Icons.Outlined.MenuBook,
                                    )
                                    ExamnexPrimaryButton(
                                        text = if (isTamil) "PYQ கற்க" else "Teach from PYQ",
                                        onClick = { onSendMessage(suggestedPrompts[1].second, false) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(uiState.chatMessages, key = { it.id }) { msg ->
                        TeacherChatBubble(message = msg, isTamil = isTamil)
                    }
                    if (uiState.isTeacherLoading) {
                        item {
                            ExamnexLoadingState(
                                message = if (isTamil) "Google தேடல் & ஆசிரியர் விளக்கம் தயாராகிறது..." else "Searching reliable sources & preparing explanation...",
                            )
                        }
                    }
                    if (uiState.teacherError != null) {
                        item {
                            AiRecoveryCard(
                                message = uiState.teacherError,
                                cooldownSeconds = uiState.retryCooldownSeconds,
                                isTamil = isTamil,
                                onRetry = onRetryError,
                                onUseOfflineFallback = onUseOfflineFallback,
                            )
                        }
                    }
                }
            }

            // Input Box & Send Bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 980.dp)
                    .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceCard,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = if (isTamil) "கேள்வி அல்லது PYQ தலைப்பை உள்ளிடவும்..." else "Ask a concept, PYQ doubt, or memory tip...",
                                color = colors.secondaryText,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        modifier = Modifier.weight(1f).testTag("teacher_chat_input"),
                        maxLines = 3,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceCard,
                            unfocusedContainerColor = colors.surfaceCard,
                            focusedIndicatorColor = colors.surfaceCard.copy(alpha = 0f),
                            unfocusedIndicatorColor = colors.surfaceCard.copy(alpha = 0f),
                            focusedTextColor = colors.primaryText,
                            unfocusedTextColor = colors.primaryText,
                        ),
                    )
                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank()) {
                                val toSend = inputText
                                inputText = ""
                                onSendMessage(toSend, false)
                            }
                        },
                        enabled = inputText.isNotBlank() && !uiState.isTeacherLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (inputText.isNotBlank() && !uiState.isTeacherLoading) colors.deepOlive else colors.softSageMuted)
                            .testTag("teacher_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send prompt",
                            tint = if (inputText.isNotBlank() && !uiState.isTeacherLoading) colors.onDeepOlive else colors.secondaryText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiRecoveryCard(
    message: String,
    cooldownSeconds: Int,
    isTamil: Boolean,
    onRetry: () -> Unit,
    onUseOfflineFallback: () -> Unit,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        backgroundColor = colors.softSage,
        borderColor = colors.sageAccent.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth().testTag("ai_recovery_card"),
    ) {
        val isNetworkSearchFailure = "internet search" in message.lowercase() || "இணைய" in message
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isNetworkSearchFailure) Icons.Outlined.WifiOff else Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.deepOlive,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = when {
                    isNetworkSearchFailure && isTamil -> "இணையத் தேடல் கிடைக்கவில்லை"
                    isNetworkSearchFailure -> "Internet Search Unavailable"
                    isTamil -> "நேரடி AI தற்காலிக இடைநிறுத்தம்"
                    else -> "Live AI Temporarily Paused"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primaryText,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ExamnexSecondaryButton(
                text = when {
                    cooldownSeconds > 0 && isTamil -> "${cooldownSeconds}வி காத்திருக்கவும்"
                    cooldownSeconds > 0 -> "Retry in ${cooldownSeconds}s"
                    isTamil -> "மீண்டும் முயற்சி"
                    else -> "Retry Live AI"
                },
                enabled = cooldownSeconds <= 0,
                onClick = onRetry,
                icon = Icons.Outlined.Refresh,
                modifier = Modifier.weight(1f),
                testTag = "ai_retry_button",
            )
            ExamnexPrimaryButton(
                text = if (isTamil) "ஆஃப்லைன் ஆசிரியர்" else "Offline Teacher",
                onClick = onUseOfflineFallback,
                icon = Icons.Outlined.MenuBook,
                modifier = Modifier.weight(1f),
                testTag = "ai_fallback_button",
            )
        }
    }
}

@Composable
private fun LanguageTogglePill(
    selected: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
) {
    val colors = ExamnexTheme.colors
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            AppLanguage.entries.forEach { lang ->
                val isSelected = lang == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(if (isSelected) colors.deepOlive else colors.surfaceCard)
                        .clickable { onSelect(lang) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("lang_toggle_${lang.code}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (lang == AppLanguage.ENGLISH) "EN" else "தமிழ்",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) colors.onDeepOlive else colors.primaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherChatBubble(
    message: ChatMessage,
    isTamil: Boolean,
) {
    val colors = ExamnexTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp,
            ),
            color = if (message.isUser) colors.deepOlive else colors.surfaceCard,
            border = if (message.isUser) null else BorderStroke(1.dp, colors.border),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!message.isUser && (message.tag != null || message.webSearchUsed)) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (message.tag != null) {
                            ExamnexBadge(
                                text = message.tag,
                                containerColor = if (message.isFallback) colors.warningSoft else colors.softSage,
                                contentColor = if (message.isFallback) colors.warning else colors.deepOlive,
                                icon = when {
                                    message.isFallback -> Icons.Outlined.MenuBook
                                    message.webSearchUsed -> Icons.Outlined.Public
                                    else -> Icons.Outlined.AutoAwesome
                                },
                            )
                        }
                        if (message.webSearchUsed) {
                            ExamnexBadge(
                                text = if (isTamil) "Google தேடல் சரிபார்ப்பு" else "Verified Web Search",
                                containerColor = colors.successSoft,
                                contentColor = colors.success,
                                icon = Icons.Outlined.Verified,
                                modifier = Modifier.testTag("google_search_verified_badge"),
                            )
                        }
                    }
                }
                if (!message.isUser && message.searchQueries.isNotEmpty()) {
                    Text(
                        text = if (isTamil) {
                            "தேடல் சொற்கள்: ${message.searchQueries.joinToString(" · ")}"
                        } else {
                            "Searched: ${message.searchQueries.joinToString(" · ")}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.secondaryText,
                        modifier = Modifier.testTag("google_search_queries_caption"),
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isUser) colors.onDeepOlive else colors.primaryText,
                )
                if (!message.isUser && message.citations.isNotEmpty()) {
                    SearchCitationsCard(
                        citations = message.citations,
                        isTamil = isTamil,
                    )
                }
                if (!message.isUser && message.practiceQuestion != null) {
                    InlinePracticeQuestionCard(
                        question = message.practiceQuestion,
                        isTamil = isTamil,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchCitationsCard(
    citations: List<SearchCitation>,
    isTamil: Boolean,
) {
    val colors = ExamnexTheme.colors
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.creamBackground,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_citations_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = null,
                    tint = colors.deepOlive,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = if (isTamil) {
                        "நம்பகமான ஆதாரங்கள் (${citations.size})"
                    } else {
                        "Sources & Official Citations (${citations.size})"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.deepOlive,
                )
            }
            citations.forEachIndexed { idx, citation ->
                val isSafeWebUrl = citation.url.startsWith("https://") || citation.url.startsWith("http://")
                val (tierBg, tierFg) = when (citation.tier) {
                    SourceAuthorityTier.OFFICIAL_GOV -> colors.successSoft to colors.success
                    SourceAuthorityTier.EDUCATIONAL_TRUSTED -> colors.softSage to colors.deepOlive
                    SourceAuthorityTier.VERIFIED_WEB -> colors.softSageMuted to colors.secondaryText
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = isSafeWebUrl) {
                            if (isSafeWebUrl) {
                                runCatching { uriHandler.openUri(citation.url) }.onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isTamil) "இணைப்பைத் திறக்க உலாவி கிடைக்கவில்லை" else "No browser app found to open this source link.",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        }
                        .testTag("citation_link_$idx"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = tierBg,
                                ) {
                                    Text(
                                        text = if (isTamil) citation.tier.labelTa else citation.tier.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tierFg,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = citation.domain,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = citation.title,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = if (isTamil) "${citation.domain} ஆதாரத்தைத் திற" else "Open source ${citation.domain}",
                            tint = colors.deepOlive,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlinePracticeQuestionCard(
    question: ExamQuestion,
    isTamil: Boolean,
) {
    val colors = ExamnexTheme.colors
    var pickedIndex by remember(question.id) { mutableStateOf<Int?>(null) }
    var revealExplanation by remember(question.id) { mutableStateOf(false) }
    val letters = listOf("A", "B", "C", "D")

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.creamBackground,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (isTamil) "பயிற்சி வினா · ${question.topic}" else "Practice Question · ${question.topic}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.deepOlive,
            )
            Text(
                text = if (isTamil) question.questionTa else question.questionEn,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.primaryText,
            )
            question.options.forEachIndexed { idx, opt ->
                val selected = pickedIndex == idx
                val isCorrectOpt = revealExplanation && idx == question.correctIndex
                val isWrongPicked = revealExplanation && selected && idx != question.correctIndex
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            pickedIndex = idx
                            revealExplanation = true
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isCorrectOpt -> colors.successSoft
                        isWrongPicked -> colors.errorSoft
                        selected -> colors.softSage
                        else -> colors.surfaceCard
                    },
                    border = BorderStroke(1.dp, colors.border),
                ) {
                    Text(
                        text = "${letters.getOrElse(idx) { "${idx + 1}" }}) $opt",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primaryText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
            TextButton(
                onClick = { revealExplanation = !revealExplanation },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (revealExplanation) {
                        if (isTamil) "விளக்கத்தை மறை" else "Hide Answer & Explanation"
                    } else {
                        if (isTamil) "விடை மற்றும் விளக்கம்" else "Reveal Answer & Explanation"
                    },
                    color = colors.deepOlive,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (revealExplanation) {
                Text(
                    text = "${if (isTamil) "விளக்கம்" else "Explanation"}: ${question.explanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
            }
        }
    }
}
