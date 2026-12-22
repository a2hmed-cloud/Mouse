package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AirFingerDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = CyanMuted,
    onPrimaryContainer = ElectricCyan,
    secondary = SignalAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = AmberMuted,
    onSecondaryContainer = SignalAmber,
    tertiary = EmeraldPulse,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldMuted,
    onTertiaryContainer = EmeraldPulse,
    error = CoralAlert,
    onError = ObsidianBg,
    errorContainer = CoralMuted,
    onErrorContainer = CoralAlert,
    background = ObsidianBg,
    onBackground = IceWhite,
    surface = ObsidianBg,
    onSurface = IceWhite,
    surfaceVariant = CarbonSurface,
    onSurfaceVariant = CoolSlate,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = SteelSurface,
    surfaceContainerHigh = SteelSurfaceHigh,
    surfaceContainerHighest = SteelSurfaceHigh,
    outline = HairlineBorder,
    outlineVariant = HairlineBorder
)

val AirFingerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AIRFINGERTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AirFingerDarkColorScheme,
        typography = AirFingerTypography,
        shapes = AirFingerShapes,
        content = content
    )
}
