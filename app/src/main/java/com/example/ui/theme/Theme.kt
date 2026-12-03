package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

enum class AppThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

private val SamsungGoldDarkColorScheme = darkColorScheme(
    primary = SamsungGoldDark,
    onPrimary = DarkOnPrimary,
    primaryContainer = SamsungGoldDarkContainer,
    onPrimaryContainer = SamsungGoldDark,
    secondary = SamsungGoldDarkMuted,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = StatusPassGreen,
    onTertiary = DarkOnPrimary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = DarkElevated,
    surfaceContainerHighest = DarkBorder,
    outline = DarkBorder,
    outlineVariant = DarkElevated,
    error = StatusFailRed,
    onError = DarkTextPrimary
)

private val SamsungGoldLightColorScheme = lightColorScheme(
    primary = SamsungGoldLight,
    onPrimary = LightOnPrimary,
    primaryContainer = SamsungGoldLightContainer,
    onPrimaryContainer = SamsungGoldLight,
    secondary = SamsungGoldLightMuted,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightElevated,
    onSecondaryContainer = LightTextPrimary,
    tertiary = StatusPassGreen,
    onTertiary = LightOnPrimary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBackground,
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightElevated,
    surfaceContainerHighest = LightBorder,
    outline = LightBorder,
    outlineVariant = LightElevated,
    error = StatusFailRed,
    onError = LightOnPrimary
)

private val AcdcShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun isAppDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    AppThemeMode.LIGHT -> false
    AppThemeMode.DARK -> true
}

@Composable
fun AcdcMusicTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = isAppDarkTheme(themeMode)
    val colorScheme = if (darkTheme) SamsungGoldDarkColorScheme else SamsungGoldLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AcdcTypography,
        shapes = AcdcShapes,
        content = content
    )
}
