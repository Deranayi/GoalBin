package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PitchIqDarkColorScheme = darkColorScheme(
    primary = ElectricGreen,
    onPrimary = ObsidianCanvas,
    primaryContainer = ElectricGreenContainer,
    onPrimaryContainer = ElectricGreen,
    secondary = CyberCyan,
    onSecondary = ObsidianCanvas,
    secondaryContainer = CyberCyanContainer,
    onSecondaryContainer = CyberCyan,
    tertiary = AmberRisk,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberRisk,
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = CharcoalSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = ElevatedCard,
    surfaceContainerHigh = Color(0xFF1A2330),
    surfaceContainerHighest = Color(0xFF212C3C),
    outline = GlassBorder,
    outlineVariant = SubtleDivider,
    error = CrimsonLoss,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonLoss,
)

private val PitchIqLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F5E3),
    onPrimaryContainer = Color(0xFF005C2E),
    secondary = LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6F0F7),
    onSecondaryContainer = Color(0xFF00566B),
    tertiary = Color(0xFFB36B00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFECC7),
    onTertiaryContainer = Color(0xFF663D00),
    background = LightCanvas,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightElevated,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightBorder,
    outlineVariant = Color(0xFFE5ECF2),
    error = Color(0xFFD62848),
    onError = Color.White,
    errorContainer = Color(0xFFFFE0E6),
    onErrorContainer = Color(0xFF8A0F28),
)

val PitchIqShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PitchIqTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) PitchIqDarkColorScheme else PitchIqLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PitchIqTypography,
        shapes = PitchIqShapes,
        content = content,
    )
}
