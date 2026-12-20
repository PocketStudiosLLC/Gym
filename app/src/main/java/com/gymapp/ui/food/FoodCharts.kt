package com.gymapp.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gymapp.data.BodyWeight
import com.gymapp.data.Meal
import com.gymapp.data.Profile
import com.gymapp.data.WaterLog
import com.gymapp.ui.common.ChartCard
import com.gymapp.ui.common.ColumnChart
import com.gymapp.ui.common.ColumnDatum
import com.gymapp.ui.common.Cups
import com.gymapp.ui.common.GoalRow
import com.gymapp.ui.common.LabeledBar
import com.gymapp.ui.common.PillBar
import com.gymapp.ui.common.Segment
import com.gymapp.ui.common.SplitWithLegend
import com.gymapp.ui.common.StatChip
import com.gymapp.ui.common.TrendChart
import com.gymapp.ui.common.TrendPoint
import com.gymapp.ui.common.chartColors
import com.gymapp.ui.common.compactNumber
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatWeight
import com.gymapp.ui.common.grouped
import com.gymapp.ui.common.rollingAverage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val weekday = DateTimeFormatter.ofPattern("EEE")
private val shortDate = DateTimeFormatter.ofPattern("MMM d")
private fun epochLabel(x: Double) = LocalDate.ofEpochDay(Math.round(x)).format(shortDate)
private fun startOf(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

/** The label under a day's column: weekday for a week, day of month for longer. */
private fun columnLabel(d: LocalDate, count: Int) = if (count <= 7) d.format(weekday) else "${d.dayOfMonth}"

/** Calories from each macro (4 / 4 / 9 kcal per gram). */
@Composable
fun macroSegments(protein: Double, carbs: Double, fat: Double): List<Segment> {
    val c = chartColors()
    return listOf(Segment("Protein", protein * 4, c.protein), Segment("Carbs", carbs * 4, c.carbs), Segment("Fat", fat * 9, c.fat))
}

private fun grams(v: Double) = grouped(v)

/**
 * Change from about a week before the latest weigh-in on or before [upTo] to that weigh-in, or
 * null without an earlier weigh-in to compare with.
 */
fun weekChange(weights: List<BodyWeight>, upTo: LocalDate): Double? {
    val upto = weights.filter { !it.date.isAfter(upTo) }.sortedBy { it.loggedAt }
    val latest = upto.lastOrNull() ?: return null
    val weekAgo = latest.date.minusDays(7)
    val ref = upto.lastOrNull { !it.date.isAfter(weekAgo) }
        ?: upto.firstOrNull { it.date.isAfter(weekAgo) && it.date != latest.date }
        ?: return null
    return latest.weightLb - ref.weightLb
}

/** "▼ 1.2 lb", "▲ 0.4 lb", "No change" */
fun changeText(change: Double): String = when {
    abs(change) < 0.05 -> "No change"
    change < 0 -> "▼ ${formatWeight(Math.round(-change * 10) / 10.0)} lb"
    else -> "▲ ${formatWeight(Math.round(change * 10) / 10.0)} lb"
}

// ---------------------------------------------------------------- the Food page card

/**
 * Calories toward the goal (thick bar), where they came from (split strip), each macro toward its
 * goal, then water as cups and weight. With no goals set, the bars hide and totals show plainly.
 */
@Composable
fun FoodSummaryCard(
    calories: Double,
    protein: Double,
    carbs: Double,
    fat: Double,
    profile: Profile,
    waterMl: Int?,
    modifier: Modifier = Modifier,
    creatineG: Double = 0.0,
    weight: Double? = null,
    weightChange: Double? = null,
    showWeight: Boolean = true,
    caption: String? = null,
) {
    val c = chartColors()
    ChartCard(modifier = modifier) {
        caption?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.muted) }
        val goal = profile.calorieGoal?.takeIf { it > 0 }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(grouped(calories), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    if (goal != null) " / ${grouped(goal.toDouble())} kcal" else " kcal",
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.muted,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                if (goal != null) {
                    val left = goal - Math.round(calories).toInt()
                    Text(
                        if (left >= 0) "${grouped(left.toDouble())} left" else "${grouped(-left.toDouble())} over",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (left >= 0) c.accent else c.over,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
            if (goal != null) {
                PillBar((calories / goal).toFloat(), if (calories > goal) c.over else c.accent, height = 12.dp)
            }
        }
        SplitWithLegend(macroSegments(protein, carbs, fat))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GoalRow("Protein", protein, profile.proteinGoal?.toDouble(), "g", c.protein, format = ::grams)
            GoalRow("Carbs", carbs, profile.carbsGoal?.toDouble(), "g", c.carbs, format = ::grams)
            GoalRow("Fat", fat, profile.fatGoal?.toDouble(), "g", c.fat, format = ::grams)
        }
        if (waterMl != null || showWeight) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (waterMl != null) {
                    StatChip("Water", grouped(waterMl.toDouble()), Modifier.weight(1.3f), unit = "mL") {
                        Spacer(Modifier.padding(top = 6.dp))
                        Cups(waterMl, c.water)
                        if (creatineG > 0) {
                            Text(
                                "${formatGrams(creatineG)} g creatine",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
                if (showWeight) {
                    StatChip("Weight", weight?.let(::formatWeight) ?: "–", Modifier.weight(1f), unit = if (weight != null) "lb" else null) {
                        weightChange?.let {
                            Text(
                                "${changeText(it)} this week",
                                style = MaterialTheme.typography.labelMedium,
                                color = c.accent,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- analytics sections

/** Calories and macros over [days]: one day → the running total and each meal; longer → per day. */
@Composable
fun FoodAnalytics(meals: List<Meal>, water: List<WaterLog>, days: List<LocalDate>, profile: Profile, today: LocalDate) {
    val c = chartColors()
    val goal = profile.calorieGoal?.takeIf { it > 0 }?.toDouble()
    val kcalByDay = (meals.map { it.date to it.calories } + water.map { it.date to it.calories })
        .groupBy({ it.first }, { it.second.toDouble() }).mapValues { it.value.sum() }.filterValues { it > 0 }
    val loggedDays = kcalByDay.size.coerceAtLeast(1)
    val single = days.size == 1

    // The summary card: totals for a day, averages per logged day otherwise.
    // Everything averages over the same days: those with any calories logged.
    FoodSummaryCard(
        calories = kcalByDay.values.sum() / loggedDays,
        protein = meals.sumOf { it.proteinG } / loggedDays,
        carbs = meals.sumOf { it.carbsG } / loggedDays,
        fat = meals.sumOf { it.fatG } / loggedDays,
        profile = profile,
        waterMl = null,
        showWeight = false,
        caption = if (single) formatDay(days.first()) else "Average per logged day · $loggedDays of ${days.size} days logged",
    )

    when {
        single -> {
            val day = days.first()
            val entries = (meals.map { Triple(it.loggedAt, it.name.ifBlank { "Meal" }, it.calories) } +
                water.filter { it.calories > 0 }.map { Triple(it.loggedAt, "${it.ml} mL drink", it.calories) })
                .sortedBy { it.first }
            if (entries.isEmpty()) return
            val start = minOf(entries.first().first, startOf(day) + 6 * 3_600_000L)
            val end = if (day == today) maxOf(System.currentTimeMillis(), entries.last().first)
            else maxOf(entries.last().first, startOf(day) + 22 * 3_600_000L)
            var sum = 0.0
            val points = listOf(TrendPoint(start.toDouble(), 0.0, "Start of day")) + entries.map { (t, name, kcal) ->
                sum += kcal
                TrendPoint(t.toDouble(), sum, "${formatTime(t)} · $name +${grouped(kcal.toDouble())} · ${grouped(sum)} kcal total")
            }
            ChartCard("Calories through the day", subtitle = "Running total; tap or drag to see each meal") {
                TrendChart(
                    points,
                    xLabel = { formatTime(it.toLong()) },
                    yLabel = { compactNumber(it) },
                    step = true,
                    yFromZero = true,
                    goal = goal,
                    goalLabel = goal?.let { "Goal ${grouped(it)}" },
                    xMin = start.toDouble(),
                    xMax = end.toDouble(),
                    height = 150.dp,
                )
            }
            if (meals.isNotEmpty()) {
                val biggest = meals.maxOf { it.calories }.toDouble().coerceAtLeast(1.0)
                ChartCard("Meals", subtitle = if (goal != null) "Bar length is the share of your calorie goal" else "Colored by where the calories came from") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        meals.sortedBy { it.loggedAt }.forEach { m ->
                            val segs = macroSegments(m.proteinG, m.carbsG, m.fatG)
                            LabeledBar(
                                m.name.ifBlank { "Meal" },
                                "${grouped(m.calories.toDouble())} kcal",
                                caption = formatTime(m.loggedAt),
                                fraction = (m.calories / (goal ?: biggest)).toFloat(),
                                segments = segs.takeIf { s -> s.any { it.value > 0 } },
                                color = c.accent,
                            )
                        }
                    }
                }
            }
        }
        days.size <= 31 -> {
            val within = goal?.let { g -> kcalByDay.values.count { it <= g } }
            ChartCard("Calories per day") {
                ColumnChart(
                    days.map { d ->
                        val v = kcalByDay[d] ?: 0.0
                        val vs = goal?.let { g ->
                            val left = Math.round(g - v)
                            if (v == 0.0) "" else if (left >= 0) " · ${grouped(left.toDouble())} left" else " · ${grouped(-left.toDouble())} over"
                        }.orEmpty()
                        ColumnDatum(columnLabel(d, days.size), v, "${formatDay(d)} · ${grouped(v)} kcal$vs", highlight = d == today)
                    },
                    goal = goal,
                    goalLabel = goal?.let { "Goal ${grouped(it)}" },
                    overColor = c.over,
                    average = if (goal == null) kcalByDay.values.average().takeIf { !it.isNaN() } else null,
                    averageLabel = "Avg",
                    valueLabel = ::compactNumber,
                    summary = "Avg ${grouped(kcalByDay.values.sum() / loggedDays)} kcal" +
                        (within?.let { " · $it of ${kcalByDay.size} days within goal" } ?: ""),
                )
            }
            val macroDays = meals.groupBy { it.date }
            if (macroDays.size >= 2) {
                ChartCard("Macro mix by day", subtitle = "Calories from protein, carbs and fat") {
                    ColumnChart(
                        days.map { d ->
                            val l = macroDays[d].orEmpty()
                            val p = l.sumOf { it.proteinG }
                            val cb = l.sumOf { it.carbsG }
                            val f = l.sumOf { it.fatG }
                            val segs = macroSegments(p, cb, f)
                            ColumnDatum(
                                columnLabel(d, days.size),
                                segs.sumOf { it.value },
                                if (l.isEmpty()) "${formatDay(d)} · nothing logged"
                                else "${formatDay(d)} · P ${grams(p)} g · C ${grams(cb)} g · F ${grams(f)} g",
                                segments = segs,
                                highlight = d == today,
                            )
                        },
                        summary = "Tap a day for its grams",
                        height = 120.dp,
                    )
                }
            }
        }
        else -> {
            val pts = kcalByDay.toSortedMap().map { (d, v) -> TrendPoint(d.toEpochDay().toDouble(), v, "${formatDay(d)} · ${grouped(v)} kcal") }
            if (pts.isEmpty()) return
            ChartCard("Calories per day", subtitle = "Dots are logged days; the line is the 7-day average") {
                TrendChart(
                    pts,
                    xLabel = ::epochLabel,
                    yLabel = { compactNumber(it) },
                    trend = rollingAverage(kcalByDay.toList()),
                    goal = goal,
                    goalLabel = goal?.let { "Goal ${grouped(it)}" },
                    yFromZero = true,
                    summary = "Avg ${grouped(kcalByDay.values.sum() / loggedDays)} kcal per logged day",
                )
            }
        }
    }
}

/** Water over [days]: one day → cups, the running total and each drink; longer → per day. */
@Composable
fun WaterAnalytics(water: List<WaterLog>, days: List<LocalDate>, today: LocalDate) {
    val c = chartColors()
    val byDay = water.groupBy { it.date }
    val mlByDay = byDay.mapValues { (_, l) -> l.sumOf { it.ml }.toDouble() }
    val logged = mlByDay.size.coerceAtLeast(1)
    val total = water.sumOf { it.ml }

    when {
        days.size == 1 -> {
            val day = days.first()
            val sorted = water.sortedBy { it.loggedAt }
            ChartCard {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(grouped(total.toDouble()), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                    Text(" mL", style = MaterialTheme.typography.bodyLarge, color = c.muted, modifier = Modifier.padding(bottom = 4.dp))
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${sorted.size} drink${if (sorted.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.water,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Cups(total, c.water)
                val creatine = water.sumOf { it.creatineG }
                if (creatine > 0) Text("${formatGrams(creatine)} g creatine", style = MaterialTheme.typography.labelMedium, color = c.muted)
            }
            if (sorted.isEmpty()) return
            val start = minOf(sorted.first().loggedAt, startOf(day) + 6 * 3_600_000L)
            val end = if (day == today) maxOf(System.currentTimeMillis(), sorted.last().loggedAt)
            else maxOf(sorted.last().loggedAt, startOf(day) + 22 * 3_600_000L)
            var sum = 0.0
            val points = listOf(TrendPoint(start.toDouble(), 0.0, "Start of day")) + sorted.map { w ->
                sum += w.ml
                TrendPoint(w.loggedAt.toDouble(), sum, "${formatTime(w.loggedAt)} · +${w.ml} mL · ${grouped(sum)} mL total")
            }
            ChartCard("Water through the day", subtitle = "Running total; tap or drag to see each drink") {
                TrendChart(
                    points, xLabel = { formatTime(it.toLong()) }, yLabel = { compactNumber(it) }, color = c.water,
                    step = true, yFromZero = true, xMin = start.toDouble(), xMax = end.toDouble(), height = 150.dp,
                )
            }
            val biggest = sorted.maxOf { it.ml }.toDouble().coerceAtLeast(1.0)
            ChartCard("Drinks") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sorted.forEach { w ->
                        LabeledBar(
                            "${grouped(w.ml.toDouble())} mL",
                            listOfNotNull(
                                "${w.calories} kcal".takeIf { w.calories > 0 },
                                "${formatGrams(w.creatineG)} g creatine".takeIf { w.creatineG > 0 },
                            ).joinToString(" · "),
                            caption = formatTime(w.loggedAt),
                            fraction = (w.ml / biggest).toFloat(),
                            color = c.water,
                        )
                    }
                }
            }
        }
        days.size <= 31 -> {
            ChartCard("Water per day") {
                ColumnChart(
                    days.map { d ->
                        val v = mlByDay[d] ?: 0.0
                        val n = byDay[d].orEmpty().size
                        ColumnDatum(columnLabel(d, days.size), v, "${formatDay(d)} · ${grouped(v)} mL · $n drink${if (n == 1) "" else "s"}", highlight = d == today)
                    },
                    color = c.water,
                    average = mlByDay.values.average().takeIf { !it.isNaN() },
                    averageLabel = "Avg",
                    valueLabel = ::compactNumber,
                    summary = "Avg ${grouped(total.toDouble() / logged)} mL per logged day · ${mlByDay.size} of ${days.size} days logged",
                )
            }
            CreatineCard(water, days, today)
        }
        else -> {
            val pts = mlByDay.toSortedMap().map { (d, v) -> TrendPoint(d.toEpochDay().toDouble(), v, "${formatDay(d)} · ${grouped(v)} mL") }
            if (pts.isEmpty()) return
            ChartCard("Water per day", subtitle = "Dots are logged days; the line is the 7-day average") {
                TrendChart(
                    pts, xLabel = ::epochLabel, yLabel = { compactNumber(it) }, color = c.water,
                    trend = rollingAverage(mlByDay.toList()), yFromZero = true,
                    summary = "Avg ${grouped(total.toDouble() / logged)} mL per logged day",
                )
            }
            CreatineCard(water, days, today)
        }
    }
}

/** Which days had creatine: a dot per day for a week or month, or just the count for longer. */
@Composable
private fun CreatineCard(water: List<WaterLog>, days: List<LocalDate>, today: LocalDate) {
    val c = chartColors()
    val byDay = water.filter { it.creatineG > 0 }.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.creatineG } }
    if (byDay.isEmpty()) return
    val avg = byDay.values.average()
    ChartCard("Creatine", subtitle = "Taken on ${byDay.size} of ${days.size} days · ${formatGrams(Math.round(avg * 10) / 10.0)} g on average") {
        if (days.size <= 31) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (days.size <= 7) 10.dp else 3.dp)) {
                days.forEach { d ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1f).background(if (byDay.containsKey(d)) c.water else c.track, CircleShape),
                        )
                        if (days.size <= 7) {
                            Text(
                                d.format(weekday).take(1),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (d == today) c.accent else c.muted,
                                fontWeight = if (d == today) FontWeight.Bold else null,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Body weight: latest, change and pace, then weigh-ins with a 7-day trend line. */
@Composable
fun WeightAnalytics(weights: List<BodyWeight>, days: List<LocalDate>) {
    val c = chartColors()
    val sorted = weights.sortedBy { it.loggedAt }
    val first = sorted.first()
    val last = sorted.last()
    val change = last.weightLb - first.weightLb
    val spanDays = last.date.toEpochDay() - first.date.toEpochDay()

    ChartCard {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("Latest", formatWeight(last.weightLb), Modifier.weight(1f), unit = "lb")
            StatChip("Change", if (sorted.size < 2) "–" else changeText(change).removeSuffix(" lb"), Modifier.weight(1f),
                unit = if (sorted.size < 2 || abs(change) < 0.05) null else "lb")
            if (spanDays >= 7) {
                val perWeek = change / spanDays * 7
                StatChip("Per week", changeText(perWeek).removeSuffix(" lb"), Modifier.weight(1f), unit = if (abs(perWeek) < 0.05) null else "lb")
            } else {
                StatChip("Weigh-ins", "${sorted.size}", Modifier.weight(1f))
            }
        }
        val lo = sorted.minOf { it.weightLb }
        val hi = sorted.maxOf { it.weightLb }
        if (sorted.size >= 2) {
            Text(
                "Range ${formatWeight(lo)} – ${formatWeight(hi)} lb",
                style = MaterialTheme.typography.labelMedium,
                color = c.muted,
            )
        }
    }

    if (days.size == 1) {
        ChartCard("Weigh-ins") {
            TrendChart(
                sorted.map { TrendPoint(it.loggedAt.toDouble(), it.weightLb, "${formatTime(it.loggedAt)} · ${formatWeight(it.weightLb)} lb") },
                xLabel = { formatTime(it.toLong()) },
                yLabel = { formatWeight(Math.round(it * 10) / 10.0) },
                height = 150.dp,
            )
        }
        return
    }
    val daily = sorted.groupBy { dateOf(it.loggedAt) }.toSortedMap().map { (d, l) -> d to l.map { it.weightLb }.average() }
    val showTrend = daily.size >= 4 && days.size > 7
    val trend = if (showTrend) rollingAverage(daily) else null
    val trendAt = trend?.toMap()
    ChartCard(
        "Body weight",
        subtitle = if (showTrend) "Dots are weigh-ins; the line is the 7-day average" else "Daily average of your weigh-ins",
    ) {
        TrendChart(
            daily.map { (d, v) ->
                val x = d.toEpochDay().toDouble()
                val avg = trendAt?.get(x)?.let { " · 7-day avg ${formatWeight(Math.round(it * 10) / 10.0)}" }.orEmpty()
                TrendPoint(x, v, "${formatDay(d)} · ${formatWeight(Math.round(v * 10) / 10.0)} lb$avg")
            },
            xLabel = ::epochLabel,
            yLabel = { formatWeight(Math.round(it * 10) / 10.0) },
            trend = trend,
            xMin = if (days.size <= 31) days.first().toEpochDay().toDouble() else null,
            xMax = if (days.size <= 31) days.last().toEpochDay().toDouble() else null,
        )
    }
    if (daily.size >= 2 && days.size <= 31) {
        // Day-to-day changes: easy to see which days went up and which down.
        val deltas = daily.zipWithNext { a, b -> b.first to b.second - a.second }
        val biggest = deltas.maxOf { abs(it.second) }.coerceAtLeast(0.1)
        ChartCard("Day to day", subtitle = "Change from the previous weigh-in day") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                deltas.reversed().take(10).forEach { (d, delta) ->
                    LabeledBar(
                        formatDay(d),
                        changeText(delta),
                        fraction = (abs(delta) / biggest).toFloat(),
                        color = c.accent,
                    )
                }
            }
        }
    }
}

@Composable
fun AnalyticsEmpty(what: String) {
    Text(
        "No $what logged in this period.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
    )
}

/** Every date from [from] to [to], inclusive. */
fun dateRange(from: LocalDate, to: LocalDate): List<LocalDate> =
    if (to.isBefore(from)) listOf(to) else generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()
