package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val PakDarkColorScheme = darkColorScheme(
    primary = Emerald500,
    onPrimary = Emerald950,
    primaryContainer = Emerald900,
    onPrimaryContainer = Emerald200,
    secondary = Color(0xFFE2ECE7),
    onSecondary = ObsidianBlack,
    secondaryContainer = ObsidianContainerHigh,
    onSecondaryContainer = Color(0xFFD7E6DF),
    tertiary = Emerald400,
    onTertiary = Emerald950,
    background = ObsidianBlack,
    onBackground = CrispWhite,
    surface = ObsidianSurface,
    onSurface = CrispWhite,
    surfaceVariant = ObsidianContainerHigh,
    onSurfaceVariant = MutedMint,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianContainerLow,
    surfaceContainer = ObsidianContainer,
    surfaceContainerHigh = ObsidianContainerHigh,
    surfaceContainerHighest = Color(0xFF22352C),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = AlertRed,
    onError = CrispWhite
)

private val PakLightColorScheme = lightColorScheme(
    primary = Emerald700,
    onPrimary = CrispWhite,
    primaryContainer = Emerald100,
    onPrimaryContainer = Color(0xFF003820),
    secondary = CarbonBlack,
    onSecondary = CrispWhite,
    secondaryContainer = LightContainer,
    onSecondaryContainer = CarbonBlack,
    tertiary = Emerald500,
    onTertiary = CrispWhite,
    background = SoftWhite,
    onBackground = CarbonBlack,
    surface = CrispWhite,
    onSurface = CarbonBlack,
    surfaceVariant = LightContainer,
    onSurfaceVariant = MutedForest,
    surfaceContainerLowest = CrispWhite,
    surfaceContainerLow = LightContainerLow,
    surfaceContainer = LightContainer,
    surfaceContainerHigh = LightContainerHigh,
    surfaceContainerHighest = Color(0xFFD4E4DC),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = AlertRedDark,
    onError = CrispWhite
)

val PakShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PakCallRecorderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PakDarkColorScheme else PakLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = PakTypography,
        shapes = PakShapes,
        content = content
    )
}
