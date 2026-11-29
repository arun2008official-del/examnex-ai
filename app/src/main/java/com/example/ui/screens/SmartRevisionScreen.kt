package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ConfidenceRating
import com.example.model.RevisionBucket
import com.example.model.RevisionFlashcard
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.viewmodel.ExamnexUiState

@Composable
fun SmartRevisionScreen(
    uiState: ExamnexUiState,
    onRateCard: (String, ConfidenceRating) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    var inFlashcardMode by remember { mutableStateOf(false) }
    var activeDeckIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var sessionCompleted by remember { mutableStateOf(false) }
    var reviewedInSession by remember { mutableIntStateOf(0) }
    var selectedBucketFilter by remember { mutableStateOf("All") }

    val dueCount = uiState.flashcards.count { it.bucket == RevisionBucket.DUE_TODAY }
    val overdueCount = uiState.flashcards.count { it.bucket == RevisionBucket.OVERDUE }
    val upcomingCount = uiState.flashcards.count { it.bucket == RevisionBucket.UPCOMING }

    val deck = remember(uiState.flashcards) {
        uiState.flashcards.sortedBy {
            when (it.bucket) {
                RevisionBucket.OVERDUE -> 0
                RevisionBucket.DUE_TODAY -> 1
                RevisionBucket.UPCOMING -> 2
            }
        }
    }

    if (inFlashcardMode) {
        FlashcardStudyMode(
            deck = deck,
            currentIndex = activeDeckIndex,
            isFlipped = isFlipped,
            sessionCompleted = sessionCompleted,
            reviewedCount = reviewedInSession,
            onFlip = { isFlipped = !isFlipped },
            onRate = { cardId, rating ->
                onRateCard(cardId, rating)
                reviewedInSession += 1
                isFlipped = false
                if (activeDeckIndex + 1 >= deck.size) {
                    sessionCompleted = true
                } else {
                    activeDeckIndex += 1
                }
            },
            onRestart = {
                activeDeckIndex = 0
                isFlipped = false
                sessionCompleted = false
                reviewedInSession = 0
            },
            onExit = { inFlashcardMode = false },
            modifier = modifier,
        )
        return
    }

    val visibleCards = remember(uiState.flashcards, selectedBucketFilter) {
        uiState.flashcards.filter { card ->
            when (selectedBucketFilter) {
                "Due Today" -> card.bucket == RevisionBucket.DUE_TODAY
                "Overdue" -> card.bucket == RevisionBucket.OVERDUE
                "Upcoming" -> card.bucket == RevisionBucket.UPCOMING
                else -> true
            }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExamnexScreenHeader(
                        title = "Smart Revision",
                        subtitle = "Active recall flashcards with confidence-based scheduling",
                        onBack = onBack,
                    )

                    // Overdue / Due Today / Upcoming Summary Row
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        RevisionSummaryPill("Overdue", overdueCount, colors.errorSoft, colors.error, Modifier.weight(1f))
                        RevisionSummaryPill("Due Today", dueCount, colors.warningSoft, colors.warning, Modifier.weight(1f))
                        RevisionSummaryPill("Upcoming", upcomingCount, colors.successSoft, colors.success, Modifier.weight(1f))
                    }

                    ExamnexEditorialCard(backgroundColor = colors.softSage) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Flashcard Recall Session", style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
                                Text("${deck.size} cards queued · Flip to recall & rate confidence", style = MaterialTheme.typography.bodySmall, color = colors.secondaryText)
                            }
                            ExamnexPrimaryButton(
                                text = "Start Cards",
                                enabled = deck.isNotEmpty(),
                                onClick = {
                                    activeDeckIndex = 0
                                    isFlipped = false
                                    sessionCompleted = false
                                    reviewedInSession = 0
                                    inFlashcardMode = true
                                },
                                icon = Icons.Outlined.Psychology,
                                testTag = "start_flashcards_button",
                            )
                        }
                    }

                    if (uiState.flashcards.isNotEmpty()) {
                        ExamnexFilterChipRow(
                            items = listOf("All", "Overdue", "Due Today", "Upcoming"),
                            selectedItem = selectedBucketFilter,
                            onSelect = { selectedBucketFilter = it },
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                        )
                    }
                }
            }

            if (uiState.flashcards.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.Psychology,
                        title = "No revision cards saved yet",
                        description = "Add questions from PYQ Intelligence or Mistake Book to build your spaced-repetition flashcards.",
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }
            } else if (visibleCards.isEmpty()) {
                item {
                    ExamnexEmptyState(
                        icon = Icons.Outlined.FilterAltOff,
                        title = "No cards in $selectedBucketFilter",
                        description = "Switch buckets to inspect other scheduled revision cards.",
                        actionLabel = "Show All Cards",
                        onAction = { selectedBucketFilter = "All" },
                        modifier = Modifier.widthIn(max = 980.dp),
                    )
                }
            } else {
                items(visibleCards, key = { it.id }) { card ->
                    val (bg, fg) = when (card.bucket) {
                        RevisionBucket.OVERDUE -> colors.errorSoft to colors.error
                        RevisionBucket.DUE_TODAY -> colors.warningSoft to colors.warning
                        RevisionBucket.UPCOMING -> colors.successSoft to colors.success
                    }
                    ExamnexEditorialCard(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                        onClick = {
                            val idx = deck.indexOfFirst { it.id == card.id }.coerceAtLeast(0)
                            activeDeckIndex = idx
                            isFlipped = false
                            sessionCompleted = false
                            inFlashcardMode = true
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${card.subject} · ${card.examTag}", style = MaterialTheme.typography.labelMedium, color = colors.sageAccent)
                            ExamnexBadge(text = card.bucket.label, containerColor = bg, contentColor = fg)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(card.prompt, style = MaterialTheme.typography.titleMedium, color = colors.primaryText)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (card.lastRating != null) "Last rated: ${card.lastRating.label} · Tap to flip" else "Tap to study in flashcard mode",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.secondaryText,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RevisionSummaryPill(
    label: String,
    count: Int,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = bg,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg)
        }
    }
}

@Composable
private fun FlashcardStudyMode(
    deck: List<RevisionFlashcard>,
    currentIndex: Int,
    isFlipped: Boolean,
    sessionCompleted: Boolean,
    reviewedCount: Int,
    onFlip: () -> Unit,
    onRate: (String, ConfidenceRating) -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onExit)
    val colors = ExamnexTheme.colors
    val reducedMotion = rememberPrefersReducedMotion()
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 360),
        label = "flashcardFlip",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.creamBackground)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
            ExamnexScreenHeader(
                title = "Flashcard Mode",
                subtitle = if (sessionCompleted) "Session complete" else "Card ${currentIndex + 1} of ${deck.size}",
                onBack = onExit,
            )

            if (sessionCompleted || deck.isEmpty()) {
                Spacer(Modifier.height(24.dp))
                ExamnexEditorialCard(backgroundColor = colors.softSage) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = colors.success, modifier = Modifier.size(48.dp))
                        Text("Revision Complete!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = colors.primaryText)
                        Text(
                            "You reviewed $reviewedCount recall cards. Confidence ratings rescheduled each card in your Smart Revision schedule.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.secondaryText,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ExamnexSecondaryButton(text = "Restart Deck", onClick = onRestart)
                            ExamnexPrimaryButton(text = "Back to Queue", onClick = onExit)
                        }
                    }
                }
                return@Column
            }

            val card = deck[currentIndex]
            ExamnexProgressBar(
                progress = (currentIndex + 1).toFloat() / deck.size.toFloat(),
                height = 6.dp,
            )
            Spacer(Modifier.height(20.dp))

            // Interactive Flippable Flashcard
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp)
                    .graphicsLayer {
                        rotationY = rotation
                        cameraDistance = 12f * density
                    }
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onFlip)
                    .testTag("flashcard_surface"),
                shape = RoundedCornerShape(24.dp),
                color = if (rotation <= 90f) colors.surfaceCard else colors.softSage,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 3.dp,
            ) {
                if (rotation <= 90f) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            ExamnexBadge(text = card.subject, containerColor = colors.softSage, contentColor = colors.deepOlive)
                            Text("Recall Question", style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
                        }
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = card.prompt,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(28.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.TouchApp, contentDescription = null, tint = colors.sageAccent, modifier = Modifier.size(18.dp))
                            Text("Tap card to reveal answer & memory tip", style = MaterialTheme.typography.labelMedium, color = colors.secondaryText)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { rotationY = 180f }
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        ExamnexBadge(text = "Verified Answer", containerColor = colors.deepOlive, contentColor = colors.onDeepOlive)
                        Text(
                            text = card.answer,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.primaryText,
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = colors.warning)
                                Text(card.memoryTip, style = MaterialTheme.typography.bodySmall, color = colors.primaryText)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            if (!isFlipped) {
                ExamnexPrimaryButton(
                    text = "Reveal Answer",
                    onClick = onFlip,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Flip,
                    testTag = "flip_flashcard_button",
                )
            } else {
                Text("Rate your recall confidence", style = MaterialTheme.typography.titleSmall, color = colors.secondaryText)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ConfidenceRating.entries.forEach { rating ->
                        val (bg, fg) = when (rating) {
                            ConfidenceRating.AGAIN -> colors.errorSoft to colors.error
                            ConfidenceRating.HARD -> colors.warningSoft to colors.warning
                            ConfidenceRating.GOOD -> colors.softSage to colors.deepOlive
                            ConfidenceRating.EASY -> colors.successSoft to colors.success
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onRate(card.id, rating) }
                                .testTag("rate_${rating.name.lowercase()}"),
                            shape = RoundedCornerShape(14.dp),
                            color = bg,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                                Text(rating.label, style = MaterialTheme.typography.labelLarge, color = fg)
                            }
                        }
                    }
                }
            }
        }
    }
}
