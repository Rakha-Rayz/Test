package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val EchoForgeColorScheme = darkColorScheme(
    primary = MintPrimary,
    onPrimary = ObsidianBackground,
    primaryContainer = MintDeepContainer,
    onPrimaryContainer = MintPrimary,
    secondary = MintSecondary,
    onSecondary = ObsidianBackground,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = WarningAmber,
    onTertiary = ObsidianBackground,
    background = ObsidianBackground,
    onBackground = TextPrimary,
    surface = ObsidianSecondary,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorderBright,
    error = ErrorCoral,
    onError = ObsidianBackground,
)

val EchoForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun EchoForgeTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = EchoForgeColorScheme,
        typography = EchoForgeTypography,
        shapes = EchoForgeShapes,
        content = content,
    )
}
