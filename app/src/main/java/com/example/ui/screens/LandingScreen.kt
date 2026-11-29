package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PrototypeMockData
import com.example.ui.components.*
import com.example.ui.theme.ExamnexTheme
import com.example.ui.theme.ForestOlive
import com.example.ui.theme.IvoryCardSurface
import com.example.ui.theme.MutedSage

@Composable
fun LandingScreen(
    isAuthenticated: Boolean = false,
    onStartLearning: () -> Unit,
    onExploreExams: () -> Unit,
    onNavigateLogin: () -> Unit,
    onNavigateRegister: () -> Unit,
    onOpenModule: (String) -> Unit,
) {
    val colors = ExamnexTheme.colors
    val reducedMotion = rememberPrefersReducedMotion()
    var expandedFaqIndex by remember { mutableStateOf<Int?>(0) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.creamBackground),
    ) {
        val isWide = maxWidth >= 760.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(horizontal = if (isWide) 32.dp else 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Clean Brand Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExamnexLogo(showTagline = isWide, compact = !isWide)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = onNavigateLogin,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("landing_login_btn"),
                        ) {
                            Text(
                                text = if (isAuthenticated) "Dashboard" else "Sign In",
                                color = colors.primaryText,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        ExamnexPrimaryButton(
                            text = if (isAuthenticated) "Open App" else "Start Learning",
                            onClick = onStartLearning,
                            testTag = "landing_header_start_btn",
                        )
                    }
                }
            }

            // 2. Hero Card
            item {
                ExamnexEditorialCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                        .examnexEntrance(delayMillis = 0),
                    backgroundColor = colors.surfaceCard,
                    contentPadding = PaddingValues(if (isWide) 28.dp else 18.dp),
                ) {
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HeroTextBlock(
                                modifier = Modifier.weight(1f),
                                isAuthenticated = isAuthenticated,
                                onStartLearning = onStartLearning,
                                onExploreExams = onExploreExams,
                            )
                            HeroImageBlock(
                                modifier = Modifier.weight(1f).height(280.dp),
                            )
                        }
                    } else {
                        HeroImageBlock(
                            modifier = Modifier.fillMaxWidth().height(188.dp),
                        )
                        Spacer(Modifier.height(18.dp))
                        HeroTextBlock(
                            modifier = Modifier.fillMaxWidth(),
                            isAuthenticated = isAuthenticated,
                            onStartLearning = onStartLearning,
                            onExploreExams = onExploreExams,
                        )
                    }
                }
            }

            // 3. Exam Tracks Strip
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                        .examnexEntrance(delayMillis = 60),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Competitive Exam Tracks",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryText,
                    )
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PrototypeMockData.examCategories.forEach { exam ->
                            val chipInteraction = remember { MutableInteractionSource() }
                            Surface(
                                modifier = Modifier
                                    .examnexPressScale(chipInteraction)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(
                                        interactionSource = chipInteraction,
                                        indication = androidx.compose.foundation.LocalIndication.current,
                                        onClick = onExploreExams,
                                    ),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.surfaceCard,
                                border = BorderStroke(1.dp, colors.border),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(colors.sageAccent),
                                    )
                                    Text(
                                        text = exam.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.primaryText,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Core Study Pillars (Clean 4-card overview without clutter)
            item {
                val pillars = listOf(
                    LandingPillar(
                        route = NavRoutes.TEACHER,
                        icon = Icons.Outlined.AutoAwesome,
                        title = "AI Teacher",
                        summary = "Step-by-step concept coaching in English & Tamil.",
                        highlighted = true,
                    ),
                    LandingPillar(
                        route = NavRoutes.PYQ,
                        icon = Icons.Outlined.LibraryBooks,
                        title = "PYQ Intelligence",
                        summary = "Verified past-year papers and recurring topic trends.",
                        highlighted = false,
                    ),
                    LandingPillar(
                        route = NavRoutes.DAILY,
                        icon = Icons.Outlined.Bolt,
                        title = "Daily Training",
                        summary = "Timed MCQ sprints with palette and instant review.",
                        highlighted = false,
                    ),
                    LandingPillar(
                        route = NavRoutes.SMART_REVISION,
                        icon = Icons.Outlined.Psychology,
                        title = "Smart Revision",
                        summary = "Spaced-repetition recall synced with your Mistake Book.",
                        highlighted = true,
                    ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                        .examnexEntrance(delayMillis = 100),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Everything You Need to Prepare",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryText,
                    )
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pillars.forEach { pillar ->
                                PillarCard(
                                    pillar = pillar,
                                    onClick = { onOpenModule(pillar.route) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            pillars.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { pillar ->
                                        PillarCard(
                                            pillar = pillar,
                                            onClick = { onOpenModule(pillar.route) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Concise FAQ Accordion
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp)
                        .examnexEntrance(delayMillis = 130),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Common Questions",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryText,
                    )
                    PrototypeMockData.landingFaqs.forEachIndexed { idx, faq ->
                        val expanded = expandedFaqIndex == idx
                        ExamnexEditorialCard(
                            onClick = { expandedFaqIndex = if (expanded) null else idx },
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = faq.question,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.primaryText,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (expanded) "Collapse" else "Expand",
                                    tint = colors.deepOlive,
                                )
                            }
                            AnimatedVisibility(
                                visible = expanded,
                                enter = if (reducedMotion) {
                                    fadeIn(tween(0))
                                } else {
                                    expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180))
                                },
                                exit = if (reducedMotion) {
                                    fadeOut(tween(0))
                                } else {
                                    shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
                                },
                            ) {
                                Text(
                                    text = faq.answer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryText,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 6. Editorial Forest Olive Footer CTA
            item {
                ExamnexEditorialCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 1040.dp),
                    backgroundColor = ForestOlive,
                    borderColor = ForestOlive,
                    contentPadding = PaddingValues(22.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ExamnexLogo(showTagline = true, compact = true, darkSurface = true)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onNavigateLogin,
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MutedSage,
                                    contentColor = ForestOlive,
                                ),
                            ) {
                                Text(
                                    text = if (isAuthenticated) "Open Dashboard" else "Log In",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (!isAuthenticated) {
                                OutlinedButton(
                                    onClick = onNavigateRegister,
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, IvoryCardSurface.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = IvoryCardSurface),
                                ) {
                                    Text("Create Account", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private data class LandingPillar(
    val route: String,
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val highlighted: Boolean,
)

@Composable
private fun HeroTextBlock(
    modifier: Modifier,
    isAuthenticated: Boolean,
    onStartLearning: () -> Unit,
    onExploreExams: () -> Unit,
) {
    val colors = ExamnexTheme.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExamnexBadge(
            text = "Personal AI Competitive Exam Coach",
            containerColor = colors.softSage,
            contentColor = colors.deepOlive,
        )
        Text(
            text = "Prepare Smarter. Perform Better.",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = colors.primaryText,
        )
        Text(
            text = "Verified PYQs, bilingual AI tutoring, timed practice sprints, and spaced revision in one calm workspace.",
            style = MaterialTheme.typography.bodyLarge,
            color = colors.secondaryText,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            ExamnexPrimaryButton(
                text = if (isAuthenticated) "Dashboard" else "Start Learning",
                onClick = onStartLearning,
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                testTag = "hero_start_learning",
            )
            ExamnexSecondaryButton(
                text = "Explore Exams",
                onClick = onExploreExams,
                testTag = "hero_explore_exams",
            )
        }
    }
}

@Composable
private fun HeroImageBlock(modifier: Modifier) {
    val colors = ExamnexTheme.colors
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, colors.border, RoundedCornerShape(18.dp)),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_hero_study),
            contentDescription = "Students preparing for competitive exams",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceCard.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, colors.border),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Filled.Verified, contentDescription = null, tint = colors.success, modifier = Modifier.size(15.dp))
                Text(
                    text = "9 Exam Tracks · EN / தமிழ்",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryText,
                )
            }
        }
    }
}

@Composable
private fun PillarCard(
    pillar: LandingPillar,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        modifier = modifier,
        backgroundColor = if (pillar.highlighted) colors.softSage else colors.surfaceCard,
        contentPadding = PaddingValues(16.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (pillar.highlighted) colors.surfaceCard else colors.softSageMuted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(pillar.icon, contentDescription = pillar.title, tint = colors.deepOlive, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = pillar.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = pillar.summary,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
