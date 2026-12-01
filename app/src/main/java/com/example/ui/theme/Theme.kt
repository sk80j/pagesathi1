package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PageSathiLightScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = SaffronSoftContainer,
    onPrimaryContainer = SaffronOnContainer,
    secondary = ForestEmerald,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDECE4),
    onSecondaryContainer = DeepForestText,
    tertiary = DeepNavyAccent,
    onTertiary = Color.White,
    tertiaryContainer = InfoBlueBg,
    onTertiaryContainer = DeepNavyAccent,
    background = WarmCreamBg,
    onBackground = DeepForestText,
    surface = CrispCardWhite,
    onSurface = DeepForestText,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = ForestSecondaryText,
    surfaceContainerLowest = CrispCardWhite,
    surfaceContainerLow = WarmCreamBg,
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = WarmSandHighest,
    outline = WarmBorder,
    outlineVariant = Color(0xFFEBE3D5),
    error = ErrorCrimson,
    onError = Color.White,
    errorContainer = ErrorCrimsonBg,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val PageSathiDarkScheme = darkColorScheme(
    primary = DarkSaffronPrimary,
    onPrimary = Color(0xFF2B0E00),
    primaryContainer = DarkSaffronContainer,
    onPrimaryContainer = Color(0xFFFFD8C4),
    secondary = Color(0xFF6DD4A6),
    onSecondary = Color(0xFF062E1F),
    secondaryContainer = Color(0xFF194233),
    onSecondaryContainer = Color(0xFFD6F5E5),
    tertiary = Color(0xFF93C5FD),
    onTertiary = Color(0xFF0F2540),
    background = DarkForestBg,
    onBackground = DarkForestText,
    surface = DarkForestSurface,
    onSurface = DarkForestText,
    surfaceVariant = DarkForestCard,
    onSurfaceVariant = DarkForestMuted,
    outline = Color(0xFF2C4A3F),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val PageSathiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PageSathiTheme(
    isHindi: Boolean = true,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PageSathiDarkScheme else PageSathiLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildPageSathiTypography(isHindi),
        shapes = PageSathiShapes,
        content = content
    )
}
