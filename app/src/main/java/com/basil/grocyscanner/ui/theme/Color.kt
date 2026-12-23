package com.basil.grocyscanner.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// --- Basil's fixed brand colours ---
// For what stays dark whatever the theme: the splash, the camera's viewfinder, the
// home screen widget. Screens take the theme's colours below instead.
val DeepPurple = Color(0xFF5D3A50)
val DarkerHeaderPurple = Color(0xFF422939)
val SuccessGreen = Color(0xFFA5D6A7)
val ErrorRed = Color(0xFFEF9A9A)

/**
 * Basil's colours beyond Material's scheme, for the theme on screen: dark plum, or
 * light's cream surfaces with plum ink, as Basil Web's `[data-theme]` variables set them.
 */
@Immutable
class BasilPalette(
    val isDark: Boolean,
    // The screen (web --bg), and the darker band behind headers and bars (--bg-deep)
    val background: Color,
    val header: Color,
    // Bottom sheets: a step apart from the screen, over a backdrop, so a sheet always
    // stands apart from the app behind it
    val sheet: Color,
    val scrim: Color,
    // Text and icons on the screen and sheets (--text, --text-2, --text-3)
    val ink: Color,
    val inkMuted: Color,
    val inkFaint: Color,
    // A well set into a card or sheet (--sunken)
    val sunken: Color,
    // Green for what's good or done, and what goes on it (--accent, --accent-ink)
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val onDanger: Color,
    // Tags: amber for soon or missing, red for late
    val warnContainer: Color,
    val warnContent: Color,
    val dangerContainer: Color,
    val dangerContent: Color,
    // Scan's modes besides Buy, which is the accent
    val consume: Color,
    val inventory: Color,
    val transfer: Color,
)

val DarkBasilPalette = BasilPalette(
    isDark = true,
    background = DeepPurple,
    header = DarkerHeaderPurple,
    sheet = Color(0xFF6A4560),
    scrim = Color(0x8C000000),
    ink = Color.White,
    inkMuted = Color.White.copy(alpha = 0.72f),
    inkFaint = Color.White.copy(alpha = 0.5f),
    sunken = Color.Black.copy(alpha = 0.18f),
    accent = SuccessGreen,
    onAccent = Color(0xFF0D3816),
    danger = ErrorRed,
    onDanger = Color(0xFF3A1111),
    warnContainer = Color(0xFF5A4317),
    warnContent = Color(0xFFFFD08A),
    dangerContainer = Color(0xFF5C2626),
    dangerContent = Color(0xFFFFB4AB),
    consume = Color(0xFFFFB74D),
    inventory = Color(0xFF81D4FA),
    transfer = Color(0xFFCE93D8),
)

val LightBasilPalette = BasilPalette(
    isDark = false,
    background = Color(0xFFF7F1F4),
    header = Color(0xFFEFE5EB),
    sheet = Color.White,
    scrim = Color(0x662B1724),
    ink = Color(0xFF2B1724),
    inkMuted = Color(0xFF6B5463),
    inkFaint = Color(0xFF9A8593),
    sunken = Color(0xFFF1E8EE),
    accent = Color(0xFF2E7D32),
    onAccent = Color.White,
    danger = Color(0xFFC62828),
    onDanger = Color.White,
    warnContainer = Color(0xFFFFF1DC),
    warnContent = Color(0xFFA15C00),
    dangerContainer = Color(0xFFFDE7E7),
    dangerContent = Color(0xFFC62828),
    consume = Color(0xFFB26A00),
    inventory = Color(0xFF0277BD),
    transfer = Color(0xFF8E24AA),
)

val LocalBasilPalette = staticCompositionLocalOf { DarkBasilPalette }

// The theme's colours by name, for screens to read like any other colour
val BasilBackground: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.background
val BasilHeader: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.header
val BasilSheet: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.sheet
val BasilScrim: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.scrim
val BasilInk: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.ink
val BasilInkMuted: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.inkMuted
val BasilInkFaint: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.inkFaint
val BasilSunken: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.sunken
val BasilAccent: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.accent
val BasilOnAccent: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.onAccent
val BasilDanger: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.danger
val BasilOnDanger: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.onDanger
val AmberContainer: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.warnContainer
val AmberContent: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.warnContent
val RedContainer: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.dangerContainer
val RedContent: Color @Composable @ReadOnlyComposable get() = LocalBasilPalette.current.dangerContent
