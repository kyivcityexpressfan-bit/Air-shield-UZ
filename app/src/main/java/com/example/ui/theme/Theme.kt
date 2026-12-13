package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TacticalColorScheme = darkColorScheme(
    primary = UzAzurePrimary,
    onPrimary = UzTextPrimary,
    primaryContainer = UzAzureContainer,
    onPrimaryContainer = UzAzureLight,
    secondary = UzGoldAmber,
    onSecondary = UzNightBg,
    secondaryContainer = UzGoldContainer,
    onSecondaryContainer = UzGoldAmber,
    tertiary = UzRadarCyan,
    onTertiary = UzNightBg,
    tertiaryContainer = UzRadarCyanContainer,
    onTertiaryContainer = UzRadarCyan,
    background = UzNightBg,
    onBackground = UzTextPrimary,
    surface = UzSurface,
    onSurface = UzTextPrimary,
    surfaceVariant = UzSurfaceHigh,
    onSurfaceVariant = UzTextSecondary,
    surfaceContainerLowest = UzNightBg,
    surfaceContainerLow = UzSurfaceLow,
    surfaceContainer = UzSurface,
    surfaceContainerHigh = UzSurfaceHigh,
    surfaceContainerHighest = UzSurfaceHighest,
    error = UzAlertRed,
    onError = UzTextPrimary,
    errorContainer = UzAlertRedContainer,
    onErrorContainer = UzAlertRedBright,
    outline = UzOutline,
    outlineVariant = UzOutlineSubtle,
)

private val TacticalShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun UzMonitorTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TacticalColorScheme,
        typography = Typography,
        shapes = TacticalShapes,
        content = content,
    )
}
