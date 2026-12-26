package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorElevatedHigh = androidx.compose.ui.graphics.Color(0xFF233049)

private val AdminDarkColorScheme = darkColorScheme(
    primary = AdminBlue,
    onPrimary = TextPrimary,
    primaryContainer = AdminBlueContainer,
    onPrimaryContainer = AdminBlueBright,
    secondary = AdminCyan,
    onSecondary = ObsidianBg,
    secondaryContainer = GraphiteElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusPurple,
    onTertiary = ObsidianBg,
    tertiaryContainer = StatusPurpleContainer,
    onTertiaryContainer = StatusPurple,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = GraphiteSurface,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = ColorElevatedHigh,
    outline = GraphiteBorder,
    outlineVariant = GraphiteBorder.copy(alpha = 0.6f),
    error = StatusRed,
    onError = TextPrimary,
    errorContainer = StatusRedContainer,
    onErrorContainer = StatusRed
)

val AdminShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AdminToolsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AdminDarkColorScheme,
        typography = AppTypography,
        shapes = AdminShapes,
        content = content
    )
}
