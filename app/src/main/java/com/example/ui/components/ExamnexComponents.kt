package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PrototypeMockData
import com.example.ui.theme.DarkOlive
import com.example.ui.theme.ExamnexTheme
import com.example.ui.theme.ForestOlive
import com.example.ui.theme.IvoryCardSurface
import com.example.ui.theme.MutedSage

@Composable
fun ExamnexBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    cornerRadius: Dp = 13.dp,
    showBorder: Boolean = false,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(ForestOlive)
            .then(
                if (showBorder) Modifier.border(1.dp, DarkOlive, shape) else Modifier,
            )
            .semantics { contentDescription = "EXAMNEX AI Emblem" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(size * 0.22f),
        ) {
            val w = this.size.width
            val h = this.size.height

            // Geometric interlocking E (Ivory)
            val ePath = Path().apply {
                // Left spine + bottom bar + top bar
                moveTo(0f, 0f)
                lineTo(w * 0.36f, 0f)
                lineTo(w * 0.36f, h * 0.16f)
                lineTo(w * 0.16f, h * 0.16f)
                lineTo(w * 0.16f, h * 0.42f)
                lineTo(w * 0.36f, h * 0.42f)
                lineTo(w * 0.36f, h * 0.58f)
                lineTo(w * 0.16f, h * 0.58f)
                lineTo(w * 0.16f, h * 0.84f)
                lineTo(w * 0.54f, h * 0.84f)
                lineTo(w * 0.54f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(path = ePath, color = IvoryCardSurface)

            // Geometric interlocking N (Muted Sage)
            val nPath = Path().apply {
                // Left stem (stops cleanly above E bottom arm)
                moveTo(w * 0.41f, 0f)
                lineTo(w * 0.55f, 0f)
                lineTo(w * 0.84f, h * 0.67f)
                lineTo(w * 0.84f, 0f)
                lineTo(w, 0f)
                lineTo(w, h)
                lineTo(w * 0.85f, h)
                lineTo(w * 0.56f, h * 0.33f)
                lineTo(w * 0.56f, h * 0.77f)
                lineTo(w * 0.41f, h * 0.77f)
                close()
            }
            drawPath(path = nPath, color = MutedSage)
        }
    }
}

@Composable
fun ExamnexLogo(
    modifier: Modifier = Modifier,
    showTagline: Boolean = false,
    compact: Boolean = false,
    darkSurface: Boolean = false,
) {
    val colors = ExamnexTheme.colors
    val wordmarkColor = if (darkSurface) IvoryCardSurface else colors.primaryText
    val aiBadgeBg = if (darkSurface) DarkOlive else colors.softSage
    val aiBadgeFg = if (darkSurface) MutedSage else colors.deepOlive
    val taglineColor = if (darkSurface) MutedSage else colors.secondaryText

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        ExamnexBrandMark(
            size = if (compact) 34.dp else 42.dp,
            cornerRadius = if (compact) 10.dp else 13.dp,
            showBorder = darkSurface,
        )
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "EXAMNEX",
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = wordmarkColor,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(aiBadgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "AI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = aiBadgeFg,
                    )
                }
            }
            if (showTagline) {
                Text(
                    text = "Your Personal AI Competitive Exam Coach",
                    style = MaterialTheme.typography.labelSmall,
                    color = taglineColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ExamnexPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String = "primary_button",
) {
    val colors = ExamnexTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 48.dp)
            .examnexPressScale(interactionSource, enabled)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.deepOlive,
            contentColor = colors.onDeepOlive,
            disabledContainerColor = colors.border,
            disabledContentColor = colors.secondaryText,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExamnexSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color? = null,
    enabled: Boolean = true,
    testTag: String = "secondary_button",
) {
    val colors = ExamnexTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .heightIn(min = 48.dp)
            .examnexPressScale(interactionSource, enabled)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, colors.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor ?: colors.surfaceCard,
            contentColor = colors.primaryText,
            disabledContainerColor = colors.surfaceMuted,
            disabledContentColor = colors.secondaryText,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExamnexEditorialCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = ExamnexTheme.colors
    val shape = RoundedCornerShape(20.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .examnexPressScale(interactionSource)
                        .clip(shape)
                        .clickable(interactionSource = interactionSource, indication = LocalIndicationOrDefault(), onClick = onClick)
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = backgroundColor ?: colors.surfaceCard,
        border = BorderStroke(1.dp, borderColor ?: colors.border),
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
private fun LocalIndicationOrDefault() = androidx.compose.foundation.LocalIndication.current

@Composable
fun ExamnexBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(13.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PrototypeNoticeBanner(
    modifier: Modifier = Modifier,
    text: String = PrototypeMockData.PROTOTYPE_NOTICE,
) {
    val colors = ExamnexTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.softSageMuted)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "Prototype info",
            tint = colors.deepOlive,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.primaryText,
        )
    }
}

@Composable
fun ExamnexMetricCard(
    label: String,
    value: String,
    supporting: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        modifier = modifier,
        backgroundColor = if (highlighted) colors.softSage else colors.surfaceCard,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.secondaryText,
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (highlighted) colors.surfaceCard else colors.softSageMuted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = label, tint = colors.deepOlive, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = colors.primaryText,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = supporting,
            style = MaterialTheme.typography.bodySmall,
            color = colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ExamnexProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    trackColor: Color? = null,
    indicatorColor: Color? = null,
    height: Dp = 8.dp,
) {
    val colors = ExamnexTheme.colors
    val reducedMotion = rememberPrefersReducedMotion()
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else 420,
            easing = FastOutSlowInEasing,
        ),
        label = "examnexProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(100.dp))
            .background(trackColor ?: colors.softSageMuted),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .clip(RoundedCornerShape(100.dp))
                .background(indicatorColor ?: colors.deepOlive),
        )
    }
}

@Composable
fun CircularReadinessRing(
    scorePercent: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    strokeWidth: Dp = 9.dp,
    trackColor: Color? = null,
    indicatorColor: Color? = null,
    valueColor: Color? = null,
    labelColor: Color? = null,
) {
    val colors = ExamnexTheme.colors
    val reducedMotion = rememberPrefersReducedMotion()
    val clampedPercent = scorePercent.coerceIn(0, 100)
    val animatedSweep by animateFloatAsState(
        targetValue = (clampedPercent / 100f) * 360f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else 560,
            easing = FastOutSlowInEasing,
        ),
        label = "readinessSweep",
    )
    val animatedPercent by animateIntAsState(
        targetValue = clampedPercent,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else 500,
            easing = FastOutSlowInEasing,
        ),
        label = "readinessPercent",
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor ?: colors.softSage,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = indicatorColor ?: colors.deepOlive,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$animatedPercent%",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = valueColor ?: colors.primaryText,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor ?: colors.secondaryText,
            )
        }
    }
}

@Composable
fun ExamnexSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String = "search_input",
) {
    val colors = ExamnexTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        placeholder = { Text(placeholder, color = colors.secondaryText) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search", tint = colors.secondaryText) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = colors.secondaryText)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceCard,
            unfocusedContainerColor = colors.surfaceCard,
            focusedBorderColor = colors.deepOlive,
            unfocusedBorderColor = colors.border,
            focusedTextColor = colors.primaryText,
            unfocusedTextColor = colors.primaryText,
        ),
    )
}

@Composable
fun ExamnexFilterChipRow(
    items: List<String>,
    selectedItem: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val selected = item == selectedItem
            FilterChip(
                selected = selected,
                onClick = { onSelect(item) },
                label = {
                    Text(
                        text = item,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                },
                shape = RoundedCornerShape(100.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.deepOlive,
                    selectedLabelColor = colors.onDeepOlive,
                    containerColor = colors.surfaceCard,
                    labelColor = colors.primaryText,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = colors.border,
                    selectedBorderColor = colors.deepOlive,
                ),
            )
        }
    }
}

@Composable
fun QuestionOptionRow(
    indexLabel: String,
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    correctState: Boolean? = null, // null = neutral, true = correct, false = wrong
    enabled: Boolean = true,
) {
    val colors = ExamnexTheme.colors
    val bg = when {
        correctState == true -> colors.successSoft
        correctState == false -> colors.errorSoft
        isSelected -> colors.softSage
        else -> colors.surfaceCard
    }
    val border = when {
        correctState == true -> colors.success
        correctState == false -> colors.error
        isSelected -> colors.deepOlive
        else -> colors.border
    }
    val badgeBg = when {
        correctState == true -> colors.success
        correctState == false -> colors.error
        isSelected -> colors.deepOlive
        else -> colors.softSageMuted
    }
    val badgeFg = when {
        correctState != null || isSelected -> colors.onDeepOlive
        else -> colors.primaryText
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("option_$indexLabel"),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(if (isSelected || correctState != null) 1.5.dp else 1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = indexLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.primaryText,
                modifier = Modifier.weight(1f),
            )
            if (correctState == true) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Correct", tint = colors.success, modifier = Modifier.size(20.dp))
            } else if (correctState == false) {
                Icon(Icons.Filled.Cancel, contentDescription = "Incorrect", tint = colors.error, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun StudentAvatar(
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
) {
    val colors = ExamnexTheme.colors
    Image(
        painter = painterResource(id = R.drawable.img_student_avatar),
        contentDescription = "Student avatar",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(1.5.dp, colors.sageAccent, CircleShape),
    )
}

@Composable
fun ExamnexScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.border, CircleShape)
                    .testTag("back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.primaryText,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = colors.primaryText,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

@Composable
fun ExamnexEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        modifier = modifier.fillMaxWidth(),
        backgroundColor = colors.surfaceCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.softSage),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.deepOlive, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.primaryText)
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryText,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                ExamnexPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun ExamnexLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    val pulseAlpha = rememberExamnexPulseAlpha()
    ExamnexEditorialCard(
        modifier = modifier.fillMaxWidth(),
        backgroundColor = colors.softSageMuted,
    ) {
        Row(
            modifier = Modifier.graphicsLayer { alpha = pulseAlpha },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.5.dp,
                color = colors.deepOlive,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.primaryText,
            )
        }
    }
}

@Composable
fun ExamnexErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    ExamnexEditorialCard(
        modifier = modifier.fillMaxWidth(),
        backgroundColor = colors.errorSoft,
        borderColor = colors.error.copy(alpha = 0.4f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Error", tint = colors.error)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.primaryText,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Retry", color = colors.error, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ExamnexToastOverlay(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ExamnexTheme.colors
    AnimatedVisibility(
        visible = message != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        if (message != null) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .widthIn(max = 520.dp)
                    .clickable(onClick = onDismiss),
                shape = RoundedCornerShape(14.dp),
                color = colors.deepOlive,
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = colors.softSage,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onDeepOlive,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

fun formatSecondsAsTimer(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "%02d:%02d".format(m, s)
}
