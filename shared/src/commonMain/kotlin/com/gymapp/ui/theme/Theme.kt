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
import com.gymapp.platform.colorToHsl
import com.gymapp.platform.hslToColor
import com.gymapp.data.ThemeMode

/** Tonal values derived from the theme color: light mode uses the dark tones, dark mode the light. */
private data class Tones(
    val light: Color,
    val lightContainer: Color,
    val onLightContainer: Color,
    val dark: Color,
    val darkContainer: Color,
    val onDarkContainer: Color,
)

/**
 * Builds the tones by keeping the color's hue and saturation and changing its lightness. In dark
 * mode the picked color itself is the primary (lifted if it's too dark to read on black); in light
 * mode it's darkened until white text on it stays readable.
 */
private fun tonesFor(argb: Int): Tones {
    val hsl = FloatArray(3).also { colorToHsl(argb, it) }
    fun at(lightness: Float) = Color(hslToColor(floatArrayOf(hsl[0], hsl[1], lightness)))
    return Tones(
        light = at(hsl[2].coerceAtMost(0.42f)),
        lightContainer = at(0.92f),
        onLightContainer = at(0.12f),
        dark = at(hsl[2].coerceAtLeast(0.6f)),
        darkContainer = at(0.28f),
        onDarkContainer = at(0.9f),
    )
}

private fun schemeFor(mode: ThemeMode, color: Int): ColorScheme {
    val t = tonesFor(color)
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
fun GymTheme(
    mode: ThemeMode,
    color: Int,
    wallpaper: Boolean = false,
    /** iOS: a picture drawn behind the app in wallpaper mode, standing in for the phone's wallpaper. */
    backdrop: String? = null,
    content: @Composable () -> Unit,
) {
    val scheme = schemeFor(mode, color)
    // One tree for both modes, so toggling wallpaper doesn't reset navigation or other state below.
    MaterialTheme(colorScheme = if (wallpaper) scheme.glass() else scheme) {
        Box(Modifier.fillMaxSize()) {
            if (wallpaper && backdrop != null) {
                coil3.compose.AsyncImage(
                    model = com.gymapp.platform.photoModel(backdrop),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            content()
        }
    }
}
