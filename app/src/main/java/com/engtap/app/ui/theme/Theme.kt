package com.engtap.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.engtap.app.data.preferences.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = EngTapPrimary,
    onPrimary = EngTapOnPrimary,
    primaryContainer = EngTapPrimaryContainer,
    onPrimaryContainer = EngTapOnPrimaryContainer,
    secondary = EngTapSecondary,
    onSecondary = EngTapOnSecondary,
    secondaryContainer = EngTapSecondaryContainer,
    onSecondaryContainer = EngTapOnSecondaryContainer,
    tertiary = EngTapTertiary,
    tertiaryContainer = EngTapTertiaryContainer,
    onTertiaryContainer = EngTapOnTertiaryContainer,
    background = EngTapBgDark,
    onBackground = EngTapTextPrimaryDark,
    surface = EngTapSurfaceDark,
    onSurface = EngTapTextPrimaryDark,
    surfaceVariant = EngTapSurfaceElevatedDark,
    onSurfaceVariant = EngTapTextSecondaryDark,
    outline = EngTapOutlineDark,
    error = EngTapError
)

private val LightColorScheme = lightColorScheme(
    primary = EngTapPrimary,
    onPrimary = EngTapOnPrimary,
    primaryContainer = EngTapOnPrimaryContainer,
    onPrimaryContainer = EngTapOnPrimary,
    secondary = EngTapSecondary,
    onSecondary = EngTapOnSecondary,
    secondaryContainer = EngTapOnSecondaryContainer,
    onSecondaryContainer = EngTapOnSecondary,
    tertiary = EngTapTertiary,
    background = EngTapBgLight,
    onBackground = EngTapTextPrimaryLight,
    surface = EngTapSurfaceLight,
    onSurface = EngTapTextPrimaryLight,
    surfaceVariant = EngTapSurfaceElevatedLight,
    onSurfaceVariant = EngTapTextSecondaryLight,
    outline = EngTapOutlineLight
)

@Composable
fun EngTapTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
        typography = EngTapTypography,
        content = content
    )
}
