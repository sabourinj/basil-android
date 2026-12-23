package com.basil.grocyscanner.ui.theme

import android.content.SharedPreferences
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The Theme setting, as Basil Web offers it. Kept on this device only: a phone in
 * the kitchen and a tablet on the wall can each have their own.
 */
enum class ThemeChoice(val prefValue: String, val label: String, val description: String) {
    SYSTEM("system", "System", "Light or dark, as this device is set"),
    LIGHT("light", "Light", "Cream, with plum text"),
    DARK("dark", "Dark", "Deep plum, Basil's own");

    companion object {
        const val PREF_KEY = "THEME"

        fun load(prefs: SharedPreferences): ThemeChoice =
            entries.firstOrNull { it.prefValue == prefs.getString(PREF_KEY, null) } ?: SYSTEM
    }
}

/** Dark or light, for a choice: System follows the device. */
@Composable
fun ThemeChoice.isDark(): Boolean = when (this) {
    ThemeChoice.SYSTEM -> isSystemInDarkTheme()
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

// The choice the outermost BasilTheme was given, so nested ones keep it
private val LocalThemeChoice = staticCompositionLocalOf { ThemeChoice.DARK }

// Dark: deep purple, white buttons with purple text, green accents
private val BasilPlumCard = Color(0xFF6B4860)
private val BasilPlumCardHigh = Color(0xFF775370)
private val BasilPlumSunken = Color(0xFF4E3043)
private val BasilPlumInk = Color(0xFFF7EEF3)
private val BasilPlumInkMuted = Color(0xFFD9C6D1)
private val BasilHairline = Color(0xFF8E6E83)

private val BasilDarkColorScheme = darkColorScheme(
    primary = Color.White,
    onPrimary = DeepPurple,
    primaryContainer = BasilPlumCardHigh,
    onPrimaryContainer = Color.White,
    inversePrimary = DeepPurple,
    secondary = SuccessGreen,
    onSecondary = Color(0xFF0D3816),
    secondaryContainer = BasilPlumSunken,
    onSecondaryContainer = SuccessGreen,
    tertiary = SuccessGreen,
    onTertiary = Color(0xFF0D3816),
    tertiaryContainer = Color(0xFF2E5236),
    onTertiaryContainer = SuccessGreen,
    background = DeepPurple,
    onBackground = Color.White,
    surface = BasilPlumCard,
    onSurface = BasilPlumInk,
    surfaceVariant = BasilPlumSunken,
    onSurfaceVariant = BasilPlumInkMuted,
    surfaceTint = Color.Transparent,
    surfaceDim = DarkerHeaderPurple,
    surfaceBright = BasilPlumCardHigh,
    surfaceContainerLowest = DarkerHeaderPurple,
    surfaceContainerLow = BasilPlumSunken,
    surfaceContainer = DarkerHeaderPurple,
    surfaceContainerHigh = BasilPlumCard,
    surfaceContainerHighest = BasilPlumCardHigh,
    inverseSurface = Color.White,
    inverseOnSurface = DeepPurple,
    outline = BasilHairline,
    outlineVariant = BasilPlumSunken,
    error = ErrorRed,
    onError = Color(0xFF5C1515),
    errorContainer = Color(0xFF7D2424),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black,
)

// Light: Basil Web's [data-theme="light"]: cream screens, white cards, plum ink and
// plum buttons with white text, a deeper green
private val LightInk = Color(0xFF2B1724)
private val LightInkMuted = Color(0xFF6B5463)
private val LightBgDeep = Color(0xFFEFE5EB)
private val LightSunken = Color(0xFFF1E8EE)
private val LightGreen = Color(0xFF2E7D32)

private val BasilLightColorScheme = lightColorScheme(
    primary = DeepPurple,
    onPrimary = Color.White,
    primaryContainer = LightBgDeep,
    onPrimaryContainer = LightInk,
    inversePrimary = Color.White,
    secondary = LightGreen,
    onSecondary = Color.White,
    secondaryContainer = LightSunken,
    onSecondaryContainer = LightGreen,
    tertiary = LightGreen,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE5F3E6),
    onTertiaryContainer = Color(0xFF1B5E20),
    background = Color(0xFFF7F1F4),
    onBackground = LightInk,
    surface = Color.White,
    onSurface = LightInk,
    surfaceVariant = LightSunken,
    onSurfaceVariant = LightInkMuted,
    surfaceTint = Color.Transparent,
    surfaceDim = LightBgDeep,
    surfaceBright = Color.White,
    surfaceContainerLowest = LightBgDeep,
    surfaceContainerLow = LightSunken,
    surfaceContainer = LightBgDeep,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFFAF5F8),
    inverseSurface = LightInk,
    inverseOnSurface = Color.White,
    outline = Color(0xFFB8A3B0),
    outlineVariant = Color(0xFFE6D8E1),
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFDE7E7),
    onErrorContainer = Color(0xFF8E1B1B),
    scrim = Color.Black,
)

/**
 * Basil's look, dark or light as [choice] says. Nested calls keep the choice the
 * outermost one was given.
 */
@Composable
fun BasilTheme(choice: ThemeChoice = LocalThemeChoice.current, content: @Composable () -> Unit) {
    val dark = choice.isDark()
    CompositionLocalProvider(
        LocalThemeChoice provides choice,
        LocalBasilPalette provides if (dark) DarkBasilPalette else LightBasilPalette,
    ) {
        MaterialTheme(
            colorScheme = if (dark) BasilDarkColorScheme else BasilLightColorScheme,
            typography = BasilTypography,
            content = content,
        )
    }
}
