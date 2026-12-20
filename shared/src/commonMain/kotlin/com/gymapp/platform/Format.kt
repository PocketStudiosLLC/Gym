package com.gymapp.platform

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/** java.lang.Math.round: half up, to a Long. */
fun roundHalfUp(v: Double): Long = kotlin.math.floor(v + 0.5).toLong()

/** "1,234,567" */
fun groupedInt(v: Long): String {
    val digits = abs(v).toString()
    val sb = StringBuilder()
    digits.forEachIndexed { i, c ->
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
        sb.append(c)
    }
    return (if (v < 0) "-" else "") + sb
}

fun groupedInt(v: Int): String = groupedInt(v.toLong())

/** [v] with exactly [places] decimals, like "%.1f". */
fun fixed(v: Double, places: Int): String {
    val factor = 10.0.pow(places)
    val scaled = (abs(v) * factor).roundToLong()
    val whole = scaled / factor.toLong()
    val frac = scaled % factor.toLong()
    val sign = if (v < 0 && scaled != 0L) "-" else ""
    return if (places == 0) "$sign$whole" else "$sign$whole." + frac.toString().padStart(places, '0')
}

/** Six uppercase hex digits for an RGB value, like "%06X". */
fun hex6(rgb: Int): String = (rgb and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

fun toDegrees(rad: Double): Double = rad * 180.0 / kotlin.math.PI
fun toRadians(deg: Double): Double = deg * kotlin.math.PI / 180.0

/** Percent-encodes [s] for use in a navigation route. */
fun urlEncode(s: String): String = buildString {
    s.encodeToByteArray().forEach { b ->
        val c = b.toInt().toChar()
        if (c.isLetterOrDigit() && c.code < 128 || c in "-_.~") append(c)
        else append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
    }
}
