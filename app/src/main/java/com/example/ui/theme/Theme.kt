package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ExamnexSemanticColors(
    val creamBackground: Color,
    val surfaceCard: Color,
    val surfaceMuted: Color,
    val softSage: Color,
    val softSageMuted: Color,
    val sageAccent: Color,
    val deepOlive: Color,
    val activeNav: Color,
    val deepContrast: Color,
    val onDeepOlive: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val border: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val isDark: Boolean,
)

private val LightSemanticColors = ExamnexSemanticColors(
    creamBackground = SageLinenBackground,
    surfaceCard = IvoryCardSurface,
    surfaceMuted = SageMutedSurface,
    softSage = MutedSage,
    softSageMuted = SoftSageTint,
    sageAccent = PrimarySage,
    deepOlive = ForestOlive,
    activeNav = DarkOlive,
    deepContrast = DeepContrast,
    onDeepOlive = IvoryCardSurface,
    primaryText = PrimaryInk,
    secondaryText = SecondaryInk,
    border = SageBorder,
    success = ForestMoss,
    successSoft = ForestMossSoft,
    warning = WarmOchre,
    warningSoft = WarmOchreSoft,
    error = WarmTerracotta,
    errorSoft = WarmTerracottaSoft,
    isDark = false,
)

private val DarkSemanticColors = ExamnexSemanticColors(
    creamBackground = DarkOliveBg,
    surfaceCard = DarkOliveSurface,
    surfaceMuted = DarkOliveElevated,
    softSage = DarkSageContainer,
    softSageMuted = DarkOliveElevated,
    sageAccent = DarkSageAccent,
    deepOlive = DarkSageAccent,
    activeNav = DarkActiveNav,
    deepContrast = DarkPrimaryInk,
    onDeepOlive = DarkOliveBg,
    primaryText = DarkPrimaryInk,
    secondaryText = DarkSecondaryInk,
    border = DarkWarmBorder,
    success = Color(0xFF8AB57F),
    successSoft = DarkMossSoft,
    warning = Color(0xFFD6A85E),
    warningSoft = DarkOchreSoft,
    error = Color(0xFFE08570),
    errorSoft = DarkTerracottaSoft,
    isDark = true,
)

val LocalExamnexColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = ForestOlive,
    onPrimary = IvoryCardSurface,
    primaryContainer = MutedSage,
    onPrimaryContainer = DeepContrast,
    secondary = PrimarySage,
    onSecondary = IvoryCardSurface,
    secondaryContainer = SoftSageTint,
    onSecondaryContainer = PrimaryInk,
    tertiary = DarkOlive,
    onTertiary = IvoryCardSurface,
    background = SageLinenBackground,
    onBackground = PrimaryInk,
    surface = IvoryCardSurface,
    onSurface = PrimaryInk,
    surfaceVariant = SoftSageTint,
    onSurfaceVariant = SecondaryInk,
    outline = SageBorder,
    outlineVariant = SageBorder,
    error = WarmTerracotta,
    onError = IvoryCardSurface,
    errorContainer = WarmTerracottaSoft,
    onErrorContainer = WarmTerracotta,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkSageAccent,
    onPrimary = DarkOliveBg,
    primaryContainer = DarkSageContainer,
    onPrimaryContainer = DarkPrimaryInk,
    secondary = PrimarySage,
    onSecondary = DarkOliveBg,
    secondaryContainer = DarkOliveElevated,
    onSecondaryContainer = DarkPrimaryInk,
    tertiary = Color(0xFF8AB57F),
    onTertiary = DarkOliveBg,
    background = DarkOliveBg,
    onBackground = DarkPrimaryInk,
    surface = DarkOliveSurface,
    onSurface = DarkPrimaryInk,
    surfaceVariant = DarkOliveElevated,
    onSurfaceVariant = DarkSecondaryInk,
    outline = DarkWarmBorder,
    outlineVariant = DarkWarmBorder,
    error = Color(0xFFE08570),
    onError = DarkOliveBg,
    errorContainer = DarkTerracottaSoft,
    onErrorContainer = Color(0xFFE08570),
)

val ExamnexShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

object ExamnexTheme {
    val colors: ExamnexSemanticColors
        @Composable get() = LocalExamnexColors.current
}

@Composable
fun ExamnexTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalExamnexColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ExamnexShapes,
            content = content,
        )
    }
}
