package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ForestOlive
import com.example.ui.theme.IvoryCardSurface
import com.example.ui.theme.MutedSage
import com.example.ui.theme.DarkOlive
import kotlinx.coroutines.delay

@Composable
fun rememberPrefersReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

fun Modifier.examnexPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
): Modifier = composed {
    val reducedMotion = rememberPrefersReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) 0.975f else 1f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f)
        },
        label = "examnexPressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

fun Modifier.examnexEntrance(
    delayMillis: Int = 0,
): Modifier = composed {
    val reducedMotion = rememberPrefersReducedMotion()
    if (reducedMotion) return@composed this

    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (delayMillis > 0) delay(delayMillis.toLong())
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        )
    }
    val value = progress.value
    this.graphicsLayer {
        alpha = value
        translationY = (1f - value) * 14f
    }
}

@Composable
fun rememberExamnexPulseAlpha(): Float {
    val reducedMotion = rememberPrefersReducedMotion()
    if (reducedMotion) return 1f
    val transition = rememberInfiniteTransition(label = "examnexPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )
    return alpha
}

@Composable
fun ExamnexSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberPrefersReducedMotion()
    val logoScale = remember { Animatable(if (reducedMotion) 1f else 0.90f) }
    val logoAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        if (reducedMotion) {
            onFinished()
            return@LaunchedEffect
        }
        logoAlpha.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))
        logoScale.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.78f))
        delay(320)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible && !reducedMotion,
        exit = fadeOut(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ForestOlive),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        alpha = logoAlpha.value
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    },
            ) {
                ExamnexBrandMark(size = 84.dp, cornerRadius = 24.dp, showBorder = true)
                Spacer(Modifier.height(20.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "EXAMNEX",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = IvoryCardSurface,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(DarkOlive)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "AI",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MutedSage,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Your Personal AI Competitive Exam Coach",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSage,
                )
            }
        }
    }
}
