package com.gymapp.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ------------------------------------------------------------------ colors

/** The chart palette: the theme color plus macro/water colors picked so they don't clash with it. */
data class ChartColors(
    val accent: Color,
    val protein: Color,
    val carbs: Color,
    val fat: Color,
    val water: Color,
    val over: Color,
    val good: Color,
    val track: Color,
    val chip: Color,
    val grid: Color,
    val muted: Color,
    val card: Color,
)

private fun hsl(c: Color) = FloatArray(3).also { ColorUtils.colorToHSL(c.toArgb(), it) }
private fun hueGap(a: Float, b: Float) = abs(a - b).let { min(it, 360 - it) }

@Composable
fun chartColors(): ChartColors {
    val s = MaterialTheme.colorScheme
    val dark = s.onBackground.luminance() > 0.5f
    return remember(s, dark) {
        val palette = if (dark) {
            listOf(Color(0xFF60A5FA), Color(0xFFFBBF24), Color(0xFF4ADE80), Color(0xFFF472B6), Color(0xFFFB923C))
        } else {
            listOf(Color(0xFF2563EB), Color(0xFFD97706), Color(0xFF16A34A), Color(0xFFDB2777), Color(0xFFEA580C))
        }
        // Carbs and fat take the first two palette colors whose hue is clearly away from the theme color.
        val a = hsl(s.primary)
        val usable = if (a[1] < 0.15f) palette else palette.filter { hueGap(hsl(it)[0], a[0]) > 40f }
        ChartColors(
            accent = s.primary,
            protein = s.primary,
            carbs = usable.getOrElse(0) { palette[0] },
            fat = usable.getOrElse(1) { palette[1] },
            water = if (dark) Color(0xFF38BDF8) else Color(0xFF0284C7),
            over = if (dark) Color(0xFFF87171) else Color(0xFFDC2626),
            good = if (dark) Color(0xFF4ADE80) else Color(0xFF16A34A),
            track = s.surfaceContainerHighest,
            chip = s.surfaceContainerHigh,
            grid = s.outlineVariant.copy(alpha = 0.6f),
            muted = s.onSurfaceVariant,
            card = s.surfaceContainer,
        )
    }
}

// ------------------------------------------------------------------ building blocks

/** A rounded card holding one chart or summary. */
@Composable
fun ChartCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (title != null || subtitle != null) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    title?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                    subtitle?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            content()
        }
    }
}

/** A pill-shaped progress bar on a track. */
@Composable
fun PillBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val c = chartColors()
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(450), label = "pill")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.track)) {
        if (f > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceAtLeast(0.015f)).clip(CircleShape).background(color))
    }
}

data class Segment(val label: String, val value: Double, val color: Color)

/** Segments side by side in one pill, filling [fraction] of the width; with [track] the rest shows a track. */
@Composable
fun SegmentBar(
    segments: List<Segment>,
    modifier: Modifier = Modifier,
    fraction: Float = 1f,
    height: Dp = 6.dp,
    track: Boolean = false,
) {
    val c = chartColors()
    val parts = segments.filter { it.value > 0 }
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape)
            .then(if (track) Modifier.background(c.track) else Modifier),
    ) {
        if (parts.isNotEmpty() && fraction > 0f) {
            Row(
                Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.015f, 1f)).clip(CircleShape),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                parts.forEach { Box(Modifier.weight(it.value.toFloat()).fillMaxHeight().background(it.color)) }
            }
        }
    }
}

/** Small colored squares with labels. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Legend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(color, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Where a total came from: a thin split strip and a legend with each part's share. */
@Composable
fun SplitWithLegend(segments: List<Segment>, modifier: Modifier = Modifier) {
    val total = segments.sumOf { it.value }
    if (total <= 0) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SegmentBar(segments)
        Legend(segments.map { "${it.label} ${(it.value / total * 100).roundToInt()}%" to it.color })
    }
}

/**
 * A row with a bold name and a value on the right, and a bar under it. Without a [fraction] the
 * bar is left out. [segments] split the filled part of the bar.
 */
@Composable
fun LabeledBar(
    name: String,
    value: String,
    modifier: Modifier = Modifier,
    fraction: Float? = null,
    color: Color = chartColors().accent,
    valueColor: Color = chartColors().muted,
    caption: String? = null,
    segments: List<Segment>? = null,
    dim: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val alpha = if (dim) 0.4f else 1f
    Column(
        modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                Text(
                    name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (caption != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        caption,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 1.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor.copy(alpha = alpha), maxLines = 1)
        }
        if (fraction != null) {
            Spacer(Modifier.height(5.dp))
            if (segments != null) {
                SegmentBar(segments.map { it.copy(color = it.color.copy(alpha = alpha)) }, fraction = fraction, height = 8.dp, track = true)
            } else {
                PillBar(fraction, color.copy(alpha = alpha))
            }
        }
    }
}

/** "128 / 160 g" with a bar toward the goal, red with "· 6 over" past it; just "128 g" without a goal. */
@Composable
fun GoalRow(
    name: String,
    value: Double,
    goal: Double?,
    unit: String,
    color: Color,
    modifier: Modifier = Modifier,
    format: (Double) -> String = { "%,d".format(Math.round(it)) },
) {
    val c = chartColors()
    val g = goal?.takeIf { it > 0 }
    if (g == null) {
        LabeledBar(name, "${format(value)} $unit", modifier)
    } else {
        val over = Math.round(value) > Math.round(g)
        LabeledBar(
            name,
            "${format(value)} / ${format(g)} $unit" + if (over) " · ${format(value - g)} over" else "",
            modifier,
            fraction = (value / g).toFloat(),
            color = if (over) c.over else color,
            valueColor = if (over) c.over else c.muted,
        )
    }
}

/** A small tile inside a card: label, big value with a unit, and anything else under it. */
@Composable
fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val c = chartColors()
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(c.chip).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (!unit.isNullOrEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        content()
    }
}

/** Water as cups of [cupMl]; the last one fills partway. */
@Composable
fun Cups(ml: Int, color: Color, modifier: Modifier = Modifier, cupMl: Int = 250, minCups: Int = 12, maxCups: Int = 16) {
    val c = chartColors()
    val count = ((ml + cupMl - 1) / cupMl).coerceIn(minCups, maxCups)
    val shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { i ->
            val fill = ((ml - i * cupMl).toFloat() / cupMl).coerceIn(0f, 1f)
            Box(Modifier.weight(1f).height(16.dp).clip(shape).background(c.track), contentAlignment = Alignment.BottomCenter) {
                if (fill > 0f) Box(Modifier.fillMaxWidth().fillMaxHeight(fill).background(color))
            }
        }
    }
}

/** The line above a chart: the tapped item's details, or [fallback] (muted) when nothing is picked. */
@Composable
private fun Readout(selected: String?, fallback: String?) {
    val text = selected ?: fallback ?: return
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected != null) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 2,
    )
}

private fun DrawScope.dashedLine(color: Color, y: Float, width: Float = 1.5f) =
    drawLine(color, Offset(0f, y), Offset(size.width, y), width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))

private fun DrawScope.label(measurer: TextMeasurer, text: String, style: TextStyle, x: Float, y: Float, align: TextAlign = TextAlign.Center) {
    val layout = measurer.measure(text, style)
    val left = when (align) {
        TextAlign.Start, TextAlign.Left -> x
        TextAlign.End, TextAlign.Right -> x - layout.size.width
        else -> x - layout.size.width / 2f
    }.coerceIn(0f, max(0f, size.width - layout.size.width))
    drawText(layout, topLeft = Offset(left, y))
}

// ------------------------------------------------------------------ column chart

data class ColumnDatum(
    /** Under the column, e.g. "Mon". */
    val label: String,
    val value: Double,
    /** Shown above the chart when this column is tapped. */
    val readout: String,
    /** Stacked parts, bottom first; empty draws a single color. */
    val segments: List<Segment> = emptyList(),
    /** Today: its label is drawn bold in the accent color. */
    val highlight: Boolean = false,
)

/**
 * Upright rounded columns on tracks. A dashed [goal] line runs across, and columns past it turn
 * [overColor]. An [average] gets a faint solid line. Tap or drag across to read a column.
 */
@Composable
fun ColumnChart(
    data: List<ColumnDatum>,
    modifier: Modifier = Modifier,
    color: Color = chartColors().accent,
    goal: Double? = null,
    goalLabel: String? = null,
    overColor: Color? = null,
    average: Double? = null,
    averageLabel: String? = null,
    valueLabel: ((Double) -> String)? = null,
    summary: String? = null,
    height: Dp = 150.dp,
) {
    if (data.isEmpty()) return
    val c = chartColors()
    val measurer = rememberTextMeasurer()
    var selected by remember(data.size) { mutableStateOf<Int?>(null) }
    val small = MaterialTheme.typography.labelSmall.copy(color = c.muted)
    val smallBold = small.copy(color = c.accent, fontWeight = FontWeight.Bold)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    val n = data.size
    val showValues = valueLabel != null && n <= 8
    // Thin out the labels so they never crowd: all of them for a week, about 7 otherwise.
    val every = if (n <= 8) 1 else ceil(n / 7.0).toInt()

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Readout(selected?.let { data.getOrNull(it)?.readout }, summary)
        Canvas(
            Modifier.fillMaxWidth().height(height + 20.dp + if (showValues) 18.dp else 4.dp)
                .pointerInput(n) {
                    detectTapGestures { o ->
                        val i = (o.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                        selected = if (selected == i) null else i
                    }
                }
                .pointerInput(n) {
                    detectHorizontalDragGestures { change, _ ->
                        selected = (change.position.x / (size.width / n.toFloat())).toInt().coerceIn(0, n - 1)
                    }
                },
        ) {
            val labelH = 20.dp.toPx()
            val top = if (showValues) 18.dp.toPx() else 4.dp.toPx()
            val bottom = size.height - labelH
            val chartH = bottom - top
            val maxV = maxOf(data.maxOf { it.value }, goal ?: 0.0, average ?: 0.0).takeIf { it > 0 } ?: 1.0
            // Leave headroom over the goal line so "over" columns visibly pass it.
            val scale = if (goal != null && goal > 0) max(maxV, goal * 1.15) else maxV
            fun yOf(v: Double) = (bottom - v / scale * chartH).toFloat()
            val slot = size.width / n
            val colW = min(slot * if (n > 14) 0.7f else 0.6f, 44.dp.toPx())
            val r = min(colW / 2f, 8.dp.toPx())

            data.forEachIndexed { i, d ->
                val left = slot * i + (slot - colW) / 2f
                val alpha = if (selected != null && selected != i) 0.35f else 1f
                drawRoundRect(c.track, Offset(left, top), Size(colW, chartH), CornerRadius(r))
                if (d.value > 0) {
                    val y = yOf(d.value).coerceAtMost(bottom - 2.dp.toPx())
                    val h = bottom - y
                    val fill = Path().apply { addRoundRect(RoundRect(left, y, left + colW, bottom, CornerRadius(r))) }
                    clipPath(fill) {
                        if (d.segments.isEmpty()) {
                            val col = if (goal != null && overColor != null && d.value > goal) overColor else color
                            drawRect(col.copy(alpha = alpha), Offset(left, y), Size(colW, h))
                        } else {
                            val total = d.segments.sumOf { it.value }.takeIf { it > 0 } ?: 1.0
                            var yy = bottom
                            d.segments.forEachIndexed { si, s ->
                                val sh = (s.value / total * h).toFloat()
                                val gap = if (si < d.segments.lastIndex && sh > 3.dp.toPx()) 1.5.dp.toPx() else 0f
                                drawRect(s.color.copy(alpha = alpha), Offset(left, yy - sh + gap), Size(colW, sh - gap))
                                yy -= sh
                            }
                        }
                    }
                    if (showValues) {
                        label(measurer, valueLabel!!(d.value), valueStyle.copy(color = valueStyle.color.copy(alpha = alpha)),
                            left + colW / 2, top - 17.dp.toPx())
                    }
                }
                if (i % every == 0 || d.highlight || selected == i) {
                    label(measurer, d.label, if (d.highlight || selected == i) smallBold else small, left + colW / 2, bottom + 4.dp.toPx())
                }
            }
            average?.takeIf { it > 0 }?.let { a ->
                val y = yOf(a)
                drawLine(c.muted.copy(alpha = 0.7f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                averageLabel?.let { label(measurer, it, small, 0f, y - 15.dp.toPx(), TextAlign.Start) }
            }
            goal?.takeIf { it > 0 }?.let { g ->
                val y = yOf(g)
                dashedLine(c.muted, y, 1.5.dp.toPx())
                goalLabel?.let { label(measurer, it, small, size.width, y - 15.dp.toPx(), TextAlign.End) }
            }
        }
    }
}

// ------------------------------------------------------------------ trend chart

data class TrendPoint(val x: Double, val y: Double, val readout: String)

/**
 * A line over time with a soft fill under it. With a [trend] the raw [points] become faint dots
 * and the trend is the line. [step] draws a running total. Tap or drag to read a point.
 */
@Composable
fun TrendChart(
    points: List<TrendPoint>,
    xLabel: (Double) -> String,
    yLabel: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = chartColors().accent,
    trend: List<Pair<Double, Double>>? = null,
    goal: Double? = null,
    goalLabel: String? = null,
    yFromZero: Boolean = false,
    step: Boolean = false,
    summary: String? = null,
    height: Dp = 170.dp,
    /** Ends the x axis here instead of at the last point (e.g. the end of today). */
    xMax: Double? = null,
    xMin: Double? = null,
) {
    if (points.isEmpty()) return
    val c = chartColors()
    val measurer = rememberTextMeasurer()
    var selected by remember(points.size) { mutableStateOf<Int?>(null) }
    val small = MaterialTheme.typography.labelSmall.copy(color = c.muted)
    val line = trend?.takeIf { it.size >= 2 }

    val minX = xMin ?: points.minOf { it.x }
    val maxX = xMax ?: points.maxOf { it.x }
    val ys = points.map { it.y } + line.orEmpty().map { it.second } + listOfNotNull(goal)
    var lo = if (yFromZero) 0.0 else ys.min()
    var hi = ys.max()
    val pad = ((hi - lo) * 0.12).takeIf { it > 0 } ?: (max(abs(hi), 1.0) * 0.05)
    if (!yFromZero) lo -= pad
    hi = if (yFromZero) niceCeil(hi + pad) else hi + pad

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Readout(selected?.let { points.getOrNull(it)?.readout }, summary)
        Row {
            Column(Modifier.height(height).width(44.dp), verticalArrangement = Arrangement.SpaceBetween) {
                listOf(hi, (hi + lo) / 2, lo).forEach {
                    Text(yLabel(it), style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1)
                }
            }
            Canvas(
                Modifier.weight(1f).height(height)
                    .pointerInput(points, minX, maxX) {
                        fun nearest(x: Float): Int {
                            val v = minX + (x / size.width) * (maxX - minX)
                            return points.indices.minBy { abs(points[it].x - v) }
                        }
                        detectTapGestures { o -> val i = nearest(o.x); selected = if (selected == i) null else i }
                    }
                    .pointerInput(points, minX, maxX) {
                        detectHorizontalDragGestures { change, _ ->
                            val v = minX + (change.position.x / size.width) * (maxX - minX)
                            selected = points.indices.minBy { abs(points[it].x - v) }
                        }
                    },
            ) {
                val inset = 6.dp.toPx()
                val w = size.width - inset * 2
                fun px(x: Double) = inset + if (maxX == minX) w / 2 else ((x - minX) / (maxX - minX) * w).toFloat()
                fun py(y: Double) = (size.height - (y - lo) / (hi - lo) * size.height).toFloat()

                listOf(0f, size.height / 2, size.height).forEach { y ->
                    drawLine(c.grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }

                val main = line ?: points.map { it.x to it.y }
                val path = Path()
                main.forEachIndexed { i, (x, y) ->
                    when {
                        i == 0 -> path.moveTo(px(x), py(y))
                        step -> { path.lineTo(px(x), py(main[i - 1].second)); path.lineTo(px(x), py(y)) }
                        else -> path.lineTo(px(x), py(y))
                    }
                }
                if (step && xMax != null) path.lineTo(px(xMax), py(main.last().second))
                if (main.size > 1 || step) {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(if (step && xMax != null) px(xMax) else px(main.last().first), size.height)
                        lineTo(px(main.first().first), size.height)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f))))
                    drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                goal?.takeIf { it > 0 }?.let { g ->
                    val y = py(g)
                    dashedLine(c.muted, y, 1.5.dp.toPx())
                    goalLabel?.let { label(measurer, it, small, size.width, y - 15.dp.toPx(), TextAlign.End) }
                }

                val dotR = if (line != null) 3.dp.toPx() else if (points.size > 45) 0f else 3.5.dp.toPx()
                if (dotR > 0f) points.forEachIndexed { i, p ->
                    if (step && i == 0) return@forEachIndexed
                    drawCircle(if (line != null) color.copy(alpha = 0.5f) else color, dotR, Offset(px(p.x), py(p.y)))
                }
                if (main.size == 1 && !step) drawCircle(color, 5.dp.toPx(), Offset(px(main[0].first), py(main[0].second)))

                selected?.let { points.getOrNull(it) }?.let { p ->
                    val x = px(p.x)
                    drawLine(c.muted.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    drawCircle(c.card, 7.dp.toPx(), Offset(x, py(p.y)))
                    drawCircle(color, 5.dp.toPx(), Offset(x, py(p.y)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 44.dp)) {
            Text(xLabel(minX), style = MaterialTheme.typography.labelSmall, color = c.muted)
            Spacer(Modifier.weight(1f))
            if (maxX != minX) Text(xLabel(maxX), style = MaterialTheme.typography.labelSmall, color = c.muted)
        }
    }
}

/**
 * For each point, the average of the points in the [window] days ending on it, for a trend line
 * through noisy daily numbers (weight, calories).
 */
fun rollingAverage(points: List<Pair<LocalDate, Double>>, window: Long = 7): List<Pair<Double, Double>> {
    val sorted = points.sortedBy { it.first }
    return sorted.map { (d, _) ->
        val from = d.minusDays(window - 1)
        val inWindow = sorted.filter { !it.first.isBefore(from) && !it.first.isAfter(d) }
        d.toEpochDay().toDouble() to inWindow.map { it.second }.average()
    }
}

// ------------------------------------------------------------------ month heatmap

/**
 * A month calendar where each day's tile is shaded by its value (darker = more). Tap a day to
 * read it.
 */
@Composable
fun MonthHeatmap(
    month: YearMonth,
    values: Map<LocalDate, Double>,
    readout: (LocalDate, Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = chartColors().accent,
    summary: String? = null,
    today: LocalDate = LocalDate.now(),
) {
    val c = chartColors()
    var selected by remember(month) { mutableStateOf<LocalDate?>(null) }
    val max = values.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val first: DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val lead = ((month.atDay(1).dayOfWeek.value - first.value) + 7) % 7
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val weeks = cells.chunked(7)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Readout(selected?.let { readout(it, values[it] ?: 0.0) }, summary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            (0 until 7).forEach { i ->
                Text(
                    first.plus(i.toLong()).getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    if (d == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val v = values[d] ?: 0.0
                        val strength = if (v > 0) 0.3f + 0.7f * (v / max).toFloat() else 0f
                        val dim = selected != null && selected != d
                        val bg = if (v > 0) color.copy(alpha = strength * if (dim) 0.4f else 1f) else c.track
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(bg)
                                .clickable { selected = if (selected == d) null else d },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "${d.dayOfMonth}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (d == today) FontWeight.Bold else null,
                                color = when {
                                    strength > 0.6f -> MaterialTheme.colorScheme.onPrimary
                                    d == today -> c.accent
                                    else -> c.muted
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Rounds up to 1, 2, 2.5 or 5 × a power of ten, so axis labels read cleanly (840 → 1,000). */
private fun niceCeil(v: Double): Double {
    if (v <= 0) return 1.0
    val p = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(v)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * p >= v - 1e-9 } * p
}

/** "1.2k", "980" */
fun compactNumber(v: Double): String = when {
    v >= 1_000_000 -> "%.1fM".format(v / 1_000_000)
    v >= 10_000 -> "%.0fk".format(v / 1_000)
    v >= 1_000 -> "%.1fk".format(v / 1_000)
    else -> Math.round(v).toString()
}

/** "1,640" */
fun grouped(v: Double): String = "%,d".format(Math.round(v))
