package com.gymapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.gymapp.data.ThemeColor
import com.gymapp.data.ThemeMode

/** Tonal values for one preset: tone 40/90 for light mode, 80/30 for dark mode. */
private data class Tones(
    val swatch: Color,
    val light: Color,
    val lightContainer: Color,
    val onLightContainer: Color,
    val dark: Color,
    val darkContainer: Color,
    val onDarkContainer: Color,
)

private val presets = mapOf(
    // Hues spread around the wheel so no two presets look alike; purple is a light violet.
    ThemeColor.BLUE to Tones(Color(0xFF2179ED), Color(0xFF0F5BBD), Color(0xFFD9EAFF), Color(0xFF051F41), Color(0xFFA6C9F8), Color(0xFF0C448F), Color(0xFFD9EAFF)),
    ThemeColor.TEAL to Tones(Color(0xFF089C97), Color(0xFF066A66), Color(0xFF5DFFFA), Color(0xFF022423), Color(0xFF0CDDD6), Color(0xFF04504D), Color(0xFF5DFFFA)),
    ThemeColor.GREEN to Tones(Color(0xFF1DA729), Color(0xFF136D1B), Color(0xFF98FFA0), Color(0xFF072509), Color(0xFF55E161), Color(0xFF0F5214), Color(0xFF98FFA0)),
    ThemeColor.ORANGE to Tones(Color(0xFFF17000), Color(0xFFAC5000), Color(0xFFFFE3CB), Color(0xFF341800), Color(0xFFFFB779), Color(0xFF733600), Color(0xFFFFE3CB)),
    ThemeColor.RED to Tones(Color(0xFFE31219), Color(0xFFBD0F15), Color(0xFFFFE1E2), Color(0xFF450608), Color(0xFFF8ADB0), Color(0xFF900C10), Color(0xFFFFE1E2)),
    ThemeColor.PINK to Tones(Color(0xFFEB138E), Color(0xFFB50F6D), Color(0xFFFFE0F1), Color(0xFF420527), Color(0xFFF9B1DA), Color(0xFF8A0B53), Color(0xFFFFE0F1)),
    ThemeColor.PURPLE to Tones(Color(0xFFB677FF), Color(0xFF9B44FF), Color(0xFFF0E3FF), Color(0xFF2D0060), Color(0xFFE1C7FF), Color(0xFF5B00C4), Color(0xFFF0E3FF)),
    ThemeColor.AMBER to Tones(Color(0xFFEAC300), Color(0xFF877000), Color(0xFFFFE979), Color(0xFF261F00), Color(0xFFF7CE00), Color(0xFF544600), Color(0xFFFFE979)),
)

fun swatchColor(color: ThemeColor): Color = presets.getValue(color).swatch

private fun schemeFor(mode: ThemeMode, color: ThemeColor): ColorScheme {
    val t = presets.getValue(color)
    return when (mode) {
        ThemeMode.DARK -> darkColorScheme(
            primary = t.dark,
            onPrimary = t.onLightContainer,
            primaryContainer = t.darkContainer,
            onPrimaryContainer = t.onDarkContainer,
            secondary = t.dark,
            secondaryContainer = t.darkContainer,
            onSecondaryContainer = t.onDarkContainer,
            tertiary = t.dark,
            background = Color(0xFF121212),
            onBackground = Color(0xFFE6E1E5),
            surface = Color(0xFF121212),
            onSurface = Color(0xFFE6E1E5),
            surfaceVariant = Color(0xFF2A2A2E),
            onSurfaceVariant = Color(0xFFC7C5CE),
            surfaceContainerLowest = Color(0xFF0D0D0D),
            surfaceContainerLow = Color(0xFF1A1A1C),
            surfaceContainer = Color(0xFF1E1E21),
            surfaceContainerHigh = Color(0xFF262629),
            surfaceContainerHighest = Color(0xFF303034),
            outline = Color(0xFF8F909A),
            outlineVariant = Color(0xFF45464F),
        )
        ThemeMode.LIGHT -> lightColorScheme(
            primary = t.light,
            onPrimary = Color.White,
            primaryContainer = t.lightContainer,
            onPrimaryContainer = t.onLightContainer,
            secondary = t.light,
            secondaryContainer = t.lightContainer,
            onSecondaryContainer = t.onLightContainer,
            tertiary = t.light,
            background = Color(0xFFFCFCFF),
            surface = Color(0xFFFCFCFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF5F5F8),
            surfaceContainer = Color(0xFFEFEFF2),
            surfaceContainerHigh = Color(0xFFE9E9EC),
            surfaceContainerHighest = Color(0xFFE3E3E6),
        )
    }
}

/** Superset group colors: distinct from each other and readable in both modes. */
private val supersetDark = listOf(
    Color(0xFFFF8A65), Color(0xFF4DD0E1), Color(0xFFAED581),
    Color(0xFFBA68C8), Color(0xFFFFD54F), Color(0xFFF06292),
)
private val supersetLight = listOf(
    Color(0xFFD84315), Color(0xFF00838F), Color(0xFF558B2F),
    Color(0xFF7B1FA2), Color(0xFFB28704), Color(0xFFC2185B),
)

@Composable
fun supersetColor(index: Int): Color {
    // Text color, not background: the background is transparent in wallpaper mode.
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val list = if (dark) supersetDark else supersetLight
    return list[((index % list.size) + list.size) % list.size]
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/**
 * Wallpaper mode: page backgrounds go transparent so the phone's wallpaper (shown by the window)
 * comes through unchanged, and cards and dialogs turn slightly see-through.
 */
private fun ColorScheme.glass(): ColorScheme = copy(
    background = Color.Transparent,
    surface = Color.Transparent,
    surfaceContainerLowest = surfaceContainerLowest.copy(alpha = 0.55f),
    surfaceContainerLow = surfaceContainerLow.copy(alpha = 0.62f),
    surfaceContainer = surfaceContainer.copy(alpha = 0.68f),
    surfaceContainerHigh = surfaceContainerHigh.copy(alpha = 0.9f),
    surfaceContainerHighest = surfaceContainerHighest.copy(alpha = 0.92f),
)

@Composable
fun GymTheme(mode: ThemeMode, color: ThemeColor, wallpaper: Boolean = false, content: @Composable () -> Unit) {
    val scheme = schemeFor(mode, color)
    // One tree for both modes, so toggling wallpaper doesn't reset navigation or other state below.
    MaterialTheme(colorScheme = if (wallpaper) scheme.glass() else scheme) {
        Box(Modifier.fillMaxSize()) {
            content()
        }
    }
}
