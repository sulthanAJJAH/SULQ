package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SulqDarkColorScheme = darkColorScheme(
    primary = BullGreen,
    onPrimary = TextInverse,
    primaryContainer = BullGreenDim,
    onPrimaryContainer = BullGreenBright,
    secondary = AccentCyan,
    onSecondary = TextInverse,
    secondaryContainer = CardElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = AccentAmber,
    onTertiary = TextInverse,
    background = BgVoid,
    onBackground = TextPrimary,
    surface = BgSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = BgVoid,
    surfaceContainerLow = BgSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardElevated,
    surfaceContainerHighest = CardHover,
    outline = BorderStrong,
    outlineVariant = BorderSubtle,
    error = BearRed,
    onError = TextPrimary,
    errorContainer = BearRedDim,
    onErrorContainer = BearRedBright
)

val SulqShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun SulqTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SulqDarkColorScheme,
        typography = SulqTypography,
        shapes = SulqShapes,
        content = content
    )
}
