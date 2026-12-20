package com.gymapp.ui.analytics

import com.gymapp.platform.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymapp.data.MuscleGroup
import com.gymapp.data.SetFact
import com.gymapp.ui.common.ChartCard
import com.gymapp.ui.common.StatChip
import com.gymapp.ui.common.TrophyIcon
import com.gymapp.ui.common.chartColors
import com.gymapp.ui.common.compactNumber
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatVolume
import com.gymapp.ui.common.formatWeight
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt

/** How many sessions each history graph shows (the day being looked at is the last one). */
private const val SESSIONS = 8

/** Estimated one-rep max: weight × (1 + reps ÷ 30), so a heavier set and an extra rep both count. */
private fun e1rm(w: Double, r: Int) = if (r <= 1) w else w * (1 + r / 30.0)

/** One exercise on one day. */
private class Session(val date: LocalDate, val sets: List<SetFact>) {
    val volume = sets.sumOf { it.reps * it.weightLb }
    val weighted = sets.any { it.weightLb > 0 }
    val best: SetFact = sets.maxWith(compareBy<SetFact>({ e1rm(it.weightLb, it.reps) }, { it.reps }))
    /** What the graph plots: estimated max, or the most reps for a bodyweight exercise. */
    val score: Double = if (weighted) e1rm(best.weightLb, best.reps) else sets.maxOf { it.reps }.toDouble()
}

private class ExerciseHistory(
    val id: Long,
    val name: String,
    /** Oldest first; the last one is the day being looked at. */
    val sessions: List<Session>,
    val pr: Boolean,
) {
    val today get() = sessions.last()
}

private fun setText(s: SetFact) = if (s.weightLb > 0) "${formatWeight(s.weightLb)}×${s.reps}" else "${s.reps} reps"
private fun setSize(s: SetFact) = if (s.weightLb > 0) s.weightLb * s.reps else s.reps.toDouble()
private fun shortDay(d: LocalDate) = formatDay(d)

/**
 * Analytics for one workout day: a summary, each exercise with its history graph and its sets,
 * and the muscles it worked. Tapping an earlier dot on any graph compares that day with this one
 * (grey bars above the accent ones); nothing is compared until then.
 */
@Composable
internal fun WorkoutDayAnalytics(
    date: LocalDate,
    /** Every set up to and including [date], oldest first. */
    history: List<SetFact>,
    groupsOf: Map<Long, List<MuscleGroup>>,
) {
    val todayFacts = history.filter { it.date == date }
    if (todayFacts.isEmpty()) {
        Text(
            "No workouts logged on this day.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        )
        return
    }
    val exercises = remember(history, date) {
        val byExercise = history.groupBy { it.exerciseId }
        todayFacts.groupBy { it.exerciseId }.entries
            .sortedBy { (_, l) -> l.minOf { it.position } }
            .map { (id, _) ->
                val all = byExercise[id].orEmpty().groupBy { it.date }.toList().sortedBy { it.first }
                    .map { (d, l) -> Session(d, l.sortedBy { it.setIndex }) }
                val earlierBest = all.dropLast(1).maxOfOrNull { it.score }
                ExerciseHistory(id, all.last().sets.first().exerciseName, all.takeLast(SESSIONS), earlierBest != null && all.last().score > earlierBest)
            }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SummaryCard(todayFacts, exercises)
        ExercisesCard(date, exercises)
        MuscleFocusCard(date, history, groupsOf)
    }
}

// ------------------------------------------------------------------ summary

@Composable
private fun SummaryCard(facts: List<SetFact>, exercises: List<ExerciseHistory>) {
    val c = chartColors()
    val volume = facts.sumOf { it.reps * it.weightLb }
    val times = facts.map { it.completedAt }.filter { it > 0 }
    val minutes = if (times.size >= 2) ((times.max() - times.min()) / 60_000.0).roundToInt() else null
    ChartCard {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatVolume(volume), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("lb lifted", style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (minutes != null && minutes > 0) {
                StatChip("Time", if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m", Modifier.weight(1f))
            }
            StatChip("Sets", groupedInt(facts.size), Modifier.weight(1f))
            StatChip("Reps", groupedInt(facts.sumOf { it.reps }), Modifier.weight(1f))
        }
        val prs = exercises.filter { it.pr }
        if (prs.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(TrophyIcon, contentDescription = null, tint = Gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "${prs.size} PR${if (prs.size == 1) "" else "s"} · ${prs.joinToString(", ") { it.name }}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private val Gold = Color(0xFFFBBF24)

@Composable
private fun PrBadge() {
    Text(
        "PR",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1A1300),
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Gold).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

// ------------------------------------------------------------------ exercises

@Composable
private fun ExercisesCard(date: LocalDate, exercises: List<ExerciseHistory>) {
    // Exercise id → the earlier day it's being compared with. Empty: nothing compared.
    val compare = remember(date) { mutableStateMapOf<Long, LocalDate>() }
    ChartCard("Exercises", subtitle = "Each graph is the last $SESSIONS sessions (estimated max). Tap an earlier dot to compare that day with this one.") {
        exercises.forEachIndexed { i, ex ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val cmp = compare[ex.id]?.let { d -> ex.sessions.firstOrNull { it.date == d } }
            ExerciseRow(ex, cmp, onSelect = { k -> if (k == null) compare.remove(ex.id) else compare[ex.id] = ex.sessions[k].date })
        }
    }
}

@Composable
private fun ExerciseRow(ex: ExerciseHistory, cmp: Session?, onSelect: (Int?) -> Unit) {
    val c = chartColors()
    val today = ex.today
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ex.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (ex.pr) { Spacer(Modifier.width(6.dp)); PrBadge() }
            Spacer(Modifier.weight(1f))
            if (cmp != null) ChangeText(today.score, cmp.score)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cmp != null) {
                Text(setText(cmp.best), style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.width(64.dp))
            }
            HistorySpark(
                values = ex.sessions.map { it.score },
                selected = cmp?.let { s -> ex.sessions.indexOf(s) }?.takeIf { it >= 0 },
                todayColor = if (ex.pr) Gold else c.accent,
                onSelect = onSelect,
                modifier = Modifier.weight(1f),
            )
            Text(
                setText(today.best),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                modifier = Modifier.width(72.dp),
            )
        }
        if (cmp != null) CompareNote(cmp.date)
        val rows = max(today.sets.size, cmp?.sets?.size ?: 0)
        val top = (today.sets + cmp?.sets.orEmpty()).maxOf(::setSize).takeIf { it > 0 } ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for (k in 0 until rows) {
                val a = cmp?.sets?.getOrNull(k)
                val b = today.sets.getOrNull(k)
                PairedBars(
                    label = "Set ${k + 1}",
                    before = if (cmp != null) (a?.let { (setSize(it) / top).toFloat() } ?: 0f) else null,
                    now = b?.let { (setSize(it) / top).toFloat() } ?: 0f,
                    beforeText = if (cmp != null) a?.let(::setText) ?: "—" else null,
                    nowText = b?.let(::setText) ?: "—",
                )
            }
        }
    }
}

/** "vs Sat, Dec 13 · tap the dot again to stop comparing" */
@Composable
private fun CompareNote(date: LocalDate) {
    Text(
        "Comparing with ${shortDay(date)} (grey) · tap its dot again to stop",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ChangeText(now: Double, before: Double) {
    val c = chartColors()
    val pct = if (before > 0) (now - before) / before * 100 else 0.0
    val (text, color) = when {
        abs(pct) < 0.5 -> "same" to c.muted
        pct > 0 -> "▲ ${fixed(pct, 0)}%" to c.good
        else -> "▼ ${fixed(-pct, 0)}%" to c.over
    }
    Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color)
}

/**
 * A label, then a grey bar for the compared day (when [before] isn't null) above an accent bar for
 * this day, then the values ("185×8 → 205×6", or just "205×6" when not comparing).
 */
@Composable
private fun PairedBars(label: String, before: Float?, now: Float, beforeText: String?, nowText: String, labelWidth: Int = 40) {
    val c = chartColors()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(labelWidth.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (before != null) Bar(before, c.muted.copy(alpha = 0.55f))
            Bar(now, c.accent)
        }
        Spacer(Modifier.width(8.dp))
        Row(Modifier.width(112.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (beforeText != null) {
                Text("$beforeText → ", style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1)
            }
            Text(nowText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(7.dp)) {
        if (fraction > 0f) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).height(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
        }
    }
}

/**
 * A small line over the last few sessions. The last dot (this day) is big and filled; the compared
 * day gets a ring. Tapping an earlier dot selects it (again to clear); tapping the last clears.
 */
@Composable
private fun HistorySpark(
    values: List<Double>,
    selected: Int?,
    todayColor: Color,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = chartColors()
    val ring = MaterialTheme.colorScheme.onSurface
    val n = values.size
    Canvas(
        modifier.height(44.dp).pointerInput(values, selected) {
            detectTapGestures { o ->
                if (n < 2) return@detectTapGestures
                val inset = 10.dp.toPx()
                val k = (((o.x - inset) / (size.width - 2 * inset)) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                onSelect(if (k == n - 1 || k == selected) null else k)
            }
        },
    ) {
        val inset = 10.dp.toPx()
        val lo = values.min()
        val hi = values.max()
        val span = (hi - lo).takeIf { it > 0 } ?: 1.0
        fun x(k: Int) = if (n == 1) size.width / 2 else inset + k / (n - 1f) * (size.width - 2 * inset)
        fun y(v: Double) = if (hi == lo) size.height / 2 else (size.height - inset - (v - lo) / span * (size.height - 2 * inset)).toFloat()
        if (n > 1) {
            val path = Path().apply {
                values.forEachIndexed { k, v -> if (k == 0) moveTo(x(k), y(v)) else lineTo(x(k), y(v)) }
            }
            drawPath(path, c.accent, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        values.forEachIndexed { k, v ->
            val p = Offset(x(k), y(v))
            when {
                k == n - 1 -> drawCircle(todayColor, 5.5.dp.toPx(), p)
                k == selected -> {
                    drawCircle(c.card, 6.dp.toPx(), p)
                    drawCircle(ring, 6.dp.toPx(), p, style = Stroke(2.dp.toPx()))
                }
                else -> {
                    drawCircle(c.card, 3.5.dp.toPx(), p)
                    drawCircle(c.accent, 3.5.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
    }
}

// ------------------------------------------------------------------ muscle focus

private val musclePalette = listOf(
    Color(0xFF60A5FA), Color(0xFFFBBF24), Color(0xFF4ADE80), Color(0xFFF472B6), Color(0xFFFB923C),
    Color(0xFF38BDF8), Color(0xFFA3E635), Color(0xFFE879F9), Color(0xFFF87171), Color(0xFF2DD4BF),
    Color(0xFFFACC15), Color(0xFF94A3B8),
)

/** Chest takes the theme color; the other groups take fixed colors in the enum's order. */
@Composable
private fun muscleColor(g: MuscleGroup): Color =
    if (g.ordinal == 0) chartColors().accent else musclePalette[(g.ordinal - 1) % musclePalette.size]

/** Sets, or weight lifted (reps × weight), per exercise and muscle on one day. */
private fun amount(sets: List<SetFact>, byWeight: Boolean) = if (byWeight) sets.sumOf { it.reps * it.weightLb } else sets.size.toDouble()

@Composable
private fun MuscleFocusCard(date: LocalDate, history: List<SetFact>, groupsOf: Map<Long, List<MuscleGroup>>) {
    val c = chartColors()
    var byWeight by rememberSaveable { mutableStateOf(false) }
    var highlighted by remember(date) { mutableStateOf<MuscleGroup?>(null) }
    val compare = remember(date, byWeight) { mutableStateMapOf<MuscleGroup, LocalDate>() }

    val byDate = remember(history) { history.groupBy { it.date } }
    val today = byDate[date].orEmpty()
    // A set's share of the day is split evenly between its exercise's muscles, so shares add up to 100%.
    val shares = remember(today, groupsOf, byWeight) {
        val m = mutableMapOf<MuscleGroup, Double>()
        today.forEach { f ->
            val gs = groupsOf[f.exerciseId].orEmpty().ifEmpty { return@forEach }
            val v = (if (byWeight) f.reps * f.weightLb else 1.0) / gs.size
            gs.forEach { g -> m[g] = (m[g] ?: 0.0) + v }
        }
        m.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key to it.value }
    }
    val total = shares.sumOf { it.second }

    ChartCard("Muscle focus", subtitle = "Share of this workout. A set counts toward each muscle its exercise works, split evenly between them.") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Sets", "Weight lifted").forEachIndexed { i, label ->
                SegmentedButton(selected = byWeight == (i == 1), onClick = { byWeight = i == 1 }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
            }
        }
        if (total <= 0) {
            Text(
                if (byWeight) "No weight was lifted on this day." else "This day's exercises have no muscle groups set.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
            )
            return@ChartCard
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Donut(
                shares = shares.map { (g, v) -> g to (v / total).toFloat() },
                highlighted = highlighted,
                onTap = { g -> highlighted = if (highlighted == g) null else g },
                center = highlighted?.let { g ->
                    val share = shares.first { it.first == g }.second / total * 100
                    "${share.roundToInt()}%" to g.label
                } ?: (if (byWeight) compactNumber(total) to "lb lifted" else "${today.size}" to "sets"),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                shares.forEach { (g, v) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .clickable { highlighted = if (highlighted == g) null else g }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(muscleColor(g)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            g.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (g == highlighted) FontWeight.Bold else null,
                            modifier = Modifier.weight(1f),
                        )
                        Text("${(v / total * 100).roundToInt()}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Each muscle with the same kind of graph as Exercises: its amount over its last sessions.
        shares.forEach { (g, _) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val hits = { sets: List<SetFact> -> sets.filter { g in groupsOf[it.exerciseId].orEmpty() } }
            val sessions = byDate.entries.sortedBy { it.key }
                .map { (d, l) -> d to hits(l) }
                .filter { (_, l) -> amount(l, byWeight) > 0 }
                .takeLast(SESSIONS)
            val cmpDate = compare[g]
            val cmpSets = cmpDate?.let { d -> sessions.firstOrNull { it.first == d }?.second }
            MuscleRow(
                group = g,
                values = sessions.map { amount(it.second, byWeight) },
                todaySets = hits(today),
                cmpDate = cmpDate.takeIf { cmpSets != null },
                cmpSets = cmpSets,
                byWeight = byWeight,
                selected = cmpDate?.let { d -> sessions.indexOfFirst { it.first == d } }?.takeIf { it >= 0 },
                onSelect = { k -> if (k == null) compare.remove(g) else compare[g] = sessions[k].first },
            )
        }
    }
}

@Composable
private fun MuscleRow(
    group: MuscleGroup,
    values: List<Double>,
    todaySets: List<SetFact>,
    cmpDate: LocalDate?,
    cmpSets: List<SetFact>?,
    byWeight: Boolean,
    selected: Int?,
    onSelect: (Int?) -> Unit,
) {
    val c = chartColors()
    fun fmt(v: Double) = if (byWeight) "${formatVolume(v)} lb" else "${v.roundToInt()} set${if (v.roundToInt() == 1) "" else "s"}"
    fun short(v: Double) = if (byWeight) compactNumber(v) else "${v.roundToInt()}"
    val now = amount(todaySets, byWeight)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(muscleColor(group)))
            Spacer(Modifier.width(8.dp))
            Text(group.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (cmpSets != null) ChangeText(now, amount(cmpSets, byWeight))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (cmpSets != null) {
                Text(fmt(amount(cmpSets, byWeight)), style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.width(72.dp))
            }
            HistorySpark(values, selected, todayColor = c.accent, onSelect = onSelect, modifier = Modifier.weight(1f))
            Text(fmt(now), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(88.dp))
        }
        if (cmpDate != null) CompareNote(cmpDate)
        // The exercises behind it: this day's, plus the compared day's when comparing.
        val names = (todaySets.map { it.exerciseName } + cmpSets.orEmpty().map { it.exerciseName }).distinct()
        val nowBy = todaySets.groupBy { it.exerciseName }.mapValues { amount(it.value, byWeight) }
        val beforeBy = cmpSets?.groupBy { it.exerciseName }?.mapValues { amount(it.value, byWeight) }
        val top = (nowBy.values + beforeBy?.values.orEmpty()).maxOrNull()?.takeIf { it > 0 } ?: 1.0
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            names.forEach { name ->
                val b = nowBy[name] ?: 0.0
                PairedBars(
                    label = name,
                    labelWidth = 104,
                    before = beforeBy?.let { ((it[name] ?: 0.0) / top).toFloat() },
                    now = (b / top).toFloat(),
                    beforeText = beforeBy?.let { m -> m[name]?.let(::short) ?: "—" },
                    nowText = if (b > 0) short(b) else "—",
                )
            }
        }
    }
}

/** Each muscle's share as a ring slice; tap a slice to highlight it. [center] is (big text, small text). */
@Composable
private fun Donut(
    shares: List<Pair<MuscleGroup, Float>>,
    highlighted: MuscleGroup?,
    onTap: (MuscleGroup) -> Unit,
    center: Pair<String, String>,
) {
    val colors = shares.map { muscleColor(it.first) }
    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(132.dp).pointerInput(shares) {
                detectTapGestures { o ->
                    val dx = o.x - size.width / 2f
                    val dy = o.y - size.height / 2f
                    // Angle clockwise from 12 o'clock, 0..1.
                    var a = (Math_toDeg(atan2(dy, dx)) + 90f) / 360f
                    if (a < 0) a += 1f
                    var acc = 0f
                    for ((g, f) in shares) {
                        acc += f
                        if (a <= acc) { onTap(g); break }
                    }
                }
            },
        ) {
            val stroke = 20.dp.toPx()
            val d = size.minDimension - stroke
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            var start = -90f
            shares.forEachIndexed { i, (g, f) ->
                val sweep = f * 360f
                val gap = if (shares.size > 1) 1.5f else 0f
                drawArc(
                    colors[i].copy(alpha = if (highlighted == null || highlighted == g) 1f else 0.3f),
                    start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false,
                    topLeft = topLeft, size = Size(d, d), style = Stroke(stroke),
                )
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(center.first, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = highlighted?.let { muscleColor(it) } ?: MaterialTheme.colorScheme.onSurface)
            Text(center.second, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

private fun Math_toDeg(rad: Float): Float = (rad * 180.0 / kotlin.math.PI).toFloat()
