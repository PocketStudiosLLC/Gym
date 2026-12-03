package com.gymapp.ui.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gymapp.data.ACCENT_BLUE
import com.gymapp.data.ACCENT_GREEN
import com.gymapp.data.ACCENT_RED
import com.gymapp.data.DEFAULT_ACCENT
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Theme color picker, matching Dimsplay: the purple default and three main colors as swatches,
 * then a hue/saturation wheel and a hex field for any other color.
 */
@Composable
fun ThemeColorPicker(color: Color, onColorChange: (Color) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
            PresetAccent.entries.forEach { option ->
                val c = Color(option.argb)
                AccentSwatch(option.label, c, c == color) { onColorChange(c) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Text("Custom color", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Pick a color on the wheel or type a hex code",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        ColorWheel(color, onColorChange, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(20.dp))
        HexInput(color, onColorChange)
    }
}

private enum class PresetAccent(val argb: Int, val label: String) {
    DEFAULT(DEFAULT_ACCENT, "Default"),
    RED(ACCENT_RED, "Red"),
    GREEN(ACCENT_GREEN, "Green"),
    BLUE(ACCENT_BLUE, "Blue"),
}

@Composable
private fun AccentSwatch(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The selected swatch gets a ring in its own color, set off from the dot by a gap.
        Box(
            Modifier
                .size(48.dp)
                .border(2.dp, if (selected) color else Color.Transparent, CircleShape)
                .padding(5.dp)
                .background(color, CircleShape),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A hue and saturation wheel: hue runs clockwise from 3 o'clock (red), saturation grows from the
 * white center to the rim. Colors picked here are at full brightness; darker ones come from hex.
 */
@Composable
private fun ColorWheel(color: Color, onColorChange: (Color) -> Unit, modifier: Modifier = Modifier) {
    val hsv = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) } }
    val wheelPx = with(LocalDensity.current) { WheelSize.roundToPx() }
    val wheel = remember(wheelPx) { wheelBitmap(wheelPx) }
    Canvas(
        modifier
            .size(WheelSize)
            .semantics { contentDescription = "Color wheel" }
            .pointerInput(Unit) {
                fun pick(position: Offset) {
                    val offset = position - Offset(size.width / 2f, size.height / 2f)
                    val hue = ((Math.toDegrees(atan2(offset.y, offset.x).toDouble()) + 360) % 360).toFloat()
                    val saturation = (offset.getDistance() / (size.width / 2f)).coerceIn(0f, 1f)
                    onColorChange(Color.hsv(hue, saturation, 1f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // Only touches inside the disc pick; the corners of the square do nothing.
                    if ((down.position - Offset(size.width / 2f, size.height / 2f)).getDistance() > size.width / 2f) return@awaitEachGesture
                    down.consume()
                    pick(down.position)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        pick(change.position)
                    }
                }
            },
    ) {
        val radius = size.minDimension / 2
        drawImage(wheel, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val angle = Math.toRadians(hsv[0].toDouble())
        val marker = center + Offset((cos(angle) * hsv[1] * radius).toFloat(), (sin(angle) * hsv[1] * radius).toFloat())
        val markerRadius = 12.dp.toPx()
        drawCircle(Color.Black.copy(alpha = 0.35f), markerRadius + 1.dp.toPx(), marker + Offset(0f, 1.dp.toPx()))
        drawCircle(Color.White, markerRadius, marker)
        drawCircle(color, markerRadius - 3.dp.toPx(), marker)
    }
}

/**
 * The wheel drawn pixel by pixel, so it has no seam where hue wraps from 360° back to 0° (a sweep
 * gradient leaves a hairline there). The rim is anti-aliased over one pixel.
 */
private fun wheelBitmap(sizePx: Int): ImageBitmap {
    val radius = sizePx / 2f
    val hsv = FloatArray(3).also { it[2] = 1f }
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        for (x in 0 until sizePx) {
            val dx = x + 0.5f - radius
            val dy = y + 0.5f - radius
            val distance = sqrt(dx * dx + dy * dy)
            val alpha = ((radius - distance + 0.5f).coerceIn(0f, 1f) * 255).roundToInt()
            if (alpha == 0) continue
            hsv[0] = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360) % 360).toFloat()
            hsv[1] = (distance / radius).coerceAtMost(1f)
            pixels[y * sizePx + x] = android.graphics.Color.HSVToColor(alpha, hsv)
        }
    }
    return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private val WheelSize = 220.dp

/** A "#RRGGBB" field with a swatch of the current color. A full six-digit code applies at once. */
@Composable
private fun HexInput(color: Color, onColorChange: (Color) -> Unit) {
    var text by remember { mutableStateOf(color.hex()) }
    // Follow the wheel and the swatches, but not while the typed text already means this color.
    LaunchedEffect(color) { if (text.toColorOrNull() != color) text = color.hex() }
    val scheme = MaterialTheme.colorScheme
    val hexStyle = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace, color = scheme.onSurface)
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(scheme.surfaceContainerHigh, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).background(color, CircleShape).border(1.dp, scheme.outlineVariant, CircleShape))
        Spacer(Modifier.width(12.dp))
        Text("#", style = hexStyle.copy(color = scheme.onSurfaceVariant))
        BasicTextField(
            value = text,
            onValueChange = { value ->
                val cleaned = value.removePrefix("#").filter { it.isHexDigit() }.take(6).uppercase()
                text = cleaned
                cleaned.toColorOrNull()?.let(onColorChange)
            },
            singleLine = true,
            textStyle = hexStyle,
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            modifier = Modifier
                .weight(1f)
                .padding(start = 2.dp)
                .semantics { contentDescription = "Hex code" },
        )
        Text("Hex code", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

private fun Color.hex() = "%06X".format(toArgb() and 0xFFFFFF)

private fun String.toColorOrNull(): Color? = if (length == 6) Color(0xFF000000.toInt() or toInt(16)) else null
