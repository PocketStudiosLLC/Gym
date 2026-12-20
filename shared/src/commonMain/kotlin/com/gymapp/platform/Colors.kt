package com.gymapp.platform

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/* HSL / HSV conversions (as in androidx ColorUtils and android.graphics.Color), for shared code. */

/** [argb] to hue (0–360), saturation and lightness (0–1). */
fun colorToHsl(argb: Int, out: FloatArray) {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val delta = mx - mn
    val l = (mx + mn) / 2f
    var h: Float
    val s: Float
    if (mx == mn) {
        h = 0f
        s = 0f
    } else {
        h = when (mx) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        s = delta / (1f - abs(2f * l - 1f))
    }
    h = (h * 60f) % 360f
    if (h < 0) h += 360f
    out[0] = h.coerceIn(0f, 360f)
    out[1] = s.coerceIn(0f, 1f)
    out[2] = l.coerceIn(0f, 1f)
}

fun hslToColor(hsl: FloatArray): Int {
    val h = hsl[0]
    val s = hsl[1]
    val l = hsl[2]
    val c = (1f - abs(2 * l - 1f)) * s
    val m = l - 0.5f * c
    val x = c * (1f - abs((h / 60f % 2f) - 1f))
    val hueSegment = h.toInt() / 60
    var r = 0
    var g = 0
    var b = 0
    fun ch(v: Float) = kotlin.math.round(255 * (v + m)).toInt()
    when (hueSegment) {
        0 -> { r = ch(c); g = ch(x); b = ch(0f) }
        1 -> { r = ch(x); g = ch(c); b = ch(0f) }
        2 -> { r = ch(0f); g = ch(c); b = ch(x) }
        3 -> { r = ch(0f); g = ch(x); b = ch(c) }
        4 -> { r = ch(x); g = ch(0f); b = ch(c) }
        else -> { r = ch(c); g = ch(0f); b = ch(x) }
    }
    return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
}

/** [argb] to hue (0–360), saturation and value (0–1). */
fun colorToHsv(argb: Int, out: FloatArray) {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    var h = when {
        d == 0f -> 0f
        mx == r -> 60f * (((g - b) / d) % 6f)
        mx == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }
    if (h < 0) h += 360f
    out[0] = h
    out[1] = if (mx == 0f) 0f else d / mx
    out[2] = mx
}

fun hsvToColor(hsv: FloatArray): Int {
    val h = hsv[0]
    val s = hsv[1]
    val v = hsv[2]
    val c = v * s
    val x = c * (1 - abs((h / 60f) % 2 - 1))
    val m = v - c
    val (r, g, b) = when ((h / 60f).toInt().coerceIn(0, 5)) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(f: Float) = kotlin.math.round((f + m) * 255).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}
