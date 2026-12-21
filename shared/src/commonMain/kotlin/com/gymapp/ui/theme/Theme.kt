package com.gymapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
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

/**
 * The solid themes: neutrals carry a little of the theme color's hue so pages, cards and chips feel
 * like one palette instead of plain grey, and the highlight containers are softer. The page
 * background itself is transparent; [SolidBackdrop] paints it (base color plus a glow).
 */
private fun solidSchemeFor(mode: ThemeMode, color: Int): ColorScheme {
    val hsl = FloatArray(3).also { colorToHsl(color, it) }
    val hue = hsl[0]
    val sat = hsl[1]
    fun at(s: Float, l: Float) = Color(hslToColor(floatArrayOf(hue, s.coerceIn(0f, 1f), l)))
    fun tint(l: Float, strength: Float) = at(sat * strength, l)
    val base = schemeFor(mode, color)
    return when (mode) {
        ThemeMode.DARK -> base.copy(
            primaryContainer = at(sat * 0.55f, 0.24f),
            onPrimaryContainer = at(sat, 0.9f),
            secondaryContainer = at(sat * 0.5f, 0.33f),
            background = Color.Transparent,
            surface = tint(0.075f, 0.22f),
            surfaceVariant = tint(0.2f, 0.18f),
            onSurfaceVariant = tint(0.8f, 0.12f),
            surfaceContainerLowest = tint(0.06f, 0.22f),
            surfaceContainerLow = tint(0.095f, 0.2f),
            surfaceContainer = tint(0.13f, 0.2f),
            surfaceContainerHigh = tint(0.16f, 0.2f),
            surfaceContainerHighest = tint(0.2f, 0.18f),
            outline = tint(0.55f, 0.12f),
            outlineVariant = tint(0.26f, 0.16f),
        )
        ThemeMode.LIGHT -> base.copy(
            primaryContainer = at(sat * 0.8f, 0.9f),
            secondaryContainer = at(sat * 0.6f, 0.95f),
            background = Color.Transparent,
            surface = tint(0.955f, 0.45f),
            surfaceVariant = at(sat * 0.75f, 0.91f),
            onSurfaceVariant = tint(0.32f, 0.15f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = tint(0.965f, 0.65f),
            surfaceContainer = tint(0.993f, 0.6f),
            surfaceContainerHigh = tint(0.96f, 0.7f),
            surfaceContainerHighest = tint(0.92f, 0.35f),
            outline = tint(0.5f, 0.12f),
            outlineVariant = tint(0.85f, 0.2f),
        )
    }
}

/** Card edge for the solid light theme: a tinted outline and soft shadow so white cards don't look flat. */
private val LocalCardEdge = staticCompositionLocalOf<Color?> { null }

/**
 * Gives a card the theme's edge (outline and colored shadow) in the light theme; does nothing in
 * dark or Transparent mode. Pass the card's shape.
 */
@Composable
fun Modifier.cardEdge(shape: Shape = CardDefaults.shape): Modifier {
    val edge = LocalCardEdge.current ?: return this
    return this
        .shadow(6.dp, shape, ambientColor = edge, spotColor = edge)
        .border(2.dp, edge.copy(alpha = 0.45f), shape)
}

/** Accent gradient for the light theme's highlight tiles (timer, exercise initials); null elsewhere. */
private val LocalAccent = staticCompositionLocalOf<Brush?> { null }

/** The light theme's accent gradient, or a plain [fallback] fill in dark and Transparent mode. */
@Composable
fun accentBrush(fallback: Color): Brush = LocalAccent.current ?: SolidColor(fallback)

private fun lightAccent(color: Int): Brush {
    val hsl = FloatArray(3).also { colorToHsl(color, it) }
    fun at(h: Float, s: Float, l: Float) = Color(hslToColor(floatArrayOf((h + 360f) % 360f, s.coerceIn(0f, 1f), l)))
    return Brush.linearGradient(
        listOf(at(hsl[0] - 18f, hsl[1] * 0.85f, 0.86f), at(hsl[0] + 22f, hsl[1] * 0.8f, 0.91f)),
    )
}

/** Page background for the solid themes: the base color with a soft glow of the theme color at the top. */
@Composable
private fun SolidBackdrop(mode: ThemeMode, color: Int) {
    val scheme = MaterialTheme.colorScheme
    val base = scheme.surface
    val glow = scheme.primary.copy(alpha = if (mode == ThemeMode.DARK) 0.22f else 0.16f)
    val glow2 = scheme.primary.copy(alpha = if (mode == ThemeMode.DARK) 0.10f else 0.08f)
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        drawRect(base)
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(glow, Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width * 0.2f, 0f),
                radius = size.maxDimension * 0.55f,
            ),
        )
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(glow2, Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(size.width, size.height),
                radius = size.maxDimension * 0.5f,
            ),
        )
    }
}

/** The original scheme. Transparent mode is built on this one, so it looks the same as before. */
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
    /** The user's picture, drawn behind the app in wallpaper mode (over the phone's wallpaper). */
    backdrop: String? = null,
    content: @Composable () -> Unit,
) {
    val scheme = if (wallpaper) schemeFor(mode, color).glass() else solidSchemeFor(mode, color)
    // One tree for both modes, so toggling wallpaper doesn't reset navigation or other state below.
    val edge = if (!wallpaper && mode == ThemeMode.LIGHT) scheme.primary else null
    MaterialTheme(colorScheme = scheme) {
      CompositionLocalProvider(
          LocalCardEdge provides edge,
          LocalAccent provides if (edge != null) lightAccent(color) else null,
      ) {
        Box(Modifier.fillMaxSize()) {
            if (!wallpaper) SolidBackdrop(mode, color)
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
}
