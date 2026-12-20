package com.gymapp.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gymapp.container
import com.gymapp.data.MuscleGroup
import com.gymapp.data.SetFact
import com.gymapp.ui.common.compactNumber
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatVolume
import com.gymapp.ui.common.ChartCard
import com.gymapp.ui.common.ColumnChart
import com.gymapp.ui.common.ColumnDatum
import com.gymapp.ui.common.LabeledBar
import com.gymapp.ui.common.MonthHeatmap
import com.gymapp.ui.common.PillBar
import com.gymapp.ui.common.StatChip
import com.gymapp.ui.common.TrendChart
import com.gymapp.ui.common.TrendPoint
import com.gymapp.ui.common.chartColors
import com.gymapp.ui.common.rollingAverage
import com.gymapp.ui.food.FoodAnalytics
import com.gymapp.ui.food.WaterAnalytics
import com.gymapp.ui.food.dateRange
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import java.time.format.DateTimeFormatter

private enum class Tab(val label: String) { WORKOUT("Workout"), FOOD("Food & Water") }
private enum class Range(val label: String) { DAY("Day"), WEEK("Week"), MONTH("Month"), TOTAL("Total") }

/** The dates a range covers, ending at (or containing) [anchor]. Total has no bounds. */
private fun bounds(range: Range, anchor: LocalDate): Pair<LocalDate, LocalDate>? = when (range) {
    Range.DAY -> anchor to anchor
    Range.WEEK -> anchor.minusDays(6) to anchor
    Range.MONTH -> anchor.withDayOfMonth(1) to anchor.withDayOfMonth(anchor.lengthOfMonth())
    Range.TOTAL -> null
}

private fun step(range: Range, anchor: LocalDate, by: Long): LocalDate = when (range) {
    Range.DAY -> anchor.plusDays(by)
    Range.WEEK -> anchor.plusWeeks(by)
    Range.MONTH -> anchor.plusMonths(by)
    Range.TOTAL -> anchor
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
private val shortDate = DateTimeFormatter.ofPattern("MMM d")
private fun dayLabel(x: Double) = LocalDate.ofEpochDay(x.toLong()).format(shortDate)

private data class Stats(
    val totalSets: Int,
    val totalReps: Int,
    val totalVolume: Double,
    val exerciseCount: Int,
    val setsByGroup: List<Pair<MuscleGroup, Int>>,
    val volumeByGroup: List<Pair<MuscleGroup, Double>>,
    /** For each muscle group: exercise name → set count. */
    val exercisesByGroup: Map<MuscleGroup, List<Pair<String, Int>>>,
    /** For each muscle group: exercise name → weight lifted. */
    val exerciseVolumeByGroup: Map<MuscleGroup, List<Pair<String, Double>>>,
)

/**
 * A set counts toward every muscle group its exercise targets, so per-group
 * numbers can add up to more than the totals (which count each set once).
 */
private fun computeStats(
    facts: List<SetFact>,
    groupsOf: Map<Long, List<MuscleGroup>>,
): Stats {
    val sets = mutableMapOf<MuscleGroup, Int>()
    val volume = mutableMapOf<MuscleGroup, Double>()
    val perGroupExercise = mutableMapOf<MuscleGroup, MutableMap<String, Int>>()
    val perGroupVolume = mutableMapOf<MuscleGroup, MutableMap<String, Double>>()
    for (f in facts) {
        for (g in groupsOf[f.exerciseId].orEmpty()) {
            sets[g] = (sets[g] ?: 0) + 1
            volume[g] = (volume[g] ?: 0.0) + f.reps * f.weightLb
            val m = perGroupExercise.getOrPut(g) { mutableMapOf() }
            m[f.exerciseName] = (m[f.exerciseName] ?: 0) + 1
            val mv = perGroupVolume.getOrPut(g) { mutableMapOf() }
            mv[f.exerciseName] = (mv[f.exerciseName] ?: 0.0) + f.reps * f.weightLb
        }
    }
    return Stats(
        totalSets = facts.size,
        totalReps = facts.sumOf { it.reps },
        totalVolume = facts.sumOf { it.reps * it.weightLb },
        exerciseCount = facts.map { it.exerciseId }.distinct().size,
        setsByGroup = sets.entries.sortedByDescending { it.value }.map { it.key to it.value },
        volumeByGroup = volume.entries.sortedByDescending { it.value }.map { it.key to it.value },
        exercisesByGroup = perGroupExercise.mapValues { (_, m) -> m.entries.sortedByDescending { it.value }.map { it.key to it.value } },
        exerciseVolumeByGroup = perGroupVolume.mapValues { (_, m) -> m.entries.sortedByDescending { it.value }.map { it.key to it.value } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(initialDate: LocalDate, onBack: () -> Unit) {
    val app = LocalContext.current.container
    var tab by rememberSaveable { mutableStateOf(Tab.WORKOUT) }
    var range by rememberSaveable { mutableStateOf(Range.DAY) }
    var anchor by rememberSaveable { mutableStateOf(initialDate) }
    var selectedGroup by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var rangeMenu by remember { mutableStateOf(false) }
    val period = bounds(range, anchor)
    fun inPeriod(d: LocalDate) = period == null || (!d.isBefore(period.first) && !d.isAfter(period.second))

    // Total asks for everything; the bounds just have to cover any date the app could have stored.
    val from = period?.first ?: LocalDate.of(1900, 1, 1)
    val to = period?.second ?: LocalDate.of(2999, 12, 31)
    val facts by remember(from, to) { app.repository.observeFacts(from, to) }.collectAsState(initial = null)
    val groupsOf by remember { app.repository.observeMuscleGroupMap() }.collectAsState(initial = emptyMap())
    val meals by app.food.meals.collectAsState(initial = null)
    val water by app.food.water.collectAsState(initial = null)
    val profile by app.settings.profile.collectAsState(initial = com.gymapp.data.Profile())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Analytics") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    Box {
                        TextButton(onClick = { rangeMenu = true }) {
                            Text(range.label)
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose range")
                        }
                        DropdownMenu(expanded = rangeMenu, onDismissRequest = { rangeMenu = false }) {
                            Range.entries.forEach { r ->
                                DropdownMenuItem(
                                    text = { Text(r.label, fontWeight = if (r == range) FontWeight.SemiBold else null) },
                                    onClick = { range = r; selectedGroup = null; rangeMenu = false },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Tab.entries.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = tab == t,
                        onClick = { tab = t; selectedGroup = null },
                        shape = SegmentedButtonDefaults.itemShape(i, Tab.entries.size),
                    ) { Text(t.label) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                val canStep = range != Range.TOTAL
                IconButton(onClick = { anchor = step(range, anchor, -1) }, enabled = canStep) {
                    if (canStep) Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier")
                }
                Text(
                    when (range) {
                        Range.DAY -> formatDay(anchor)
                        Range.WEEK -> "${formatDay(period!!.first)} – ${formatDay(period.second)}"
                        Range.MONTH -> anchor.format(monthFormat)
                        Range.TOTAL -> "All time"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { anchor = step(range, anchor, 1) }, enabled = canStep) {
                    if (canStep) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later")
                }
            }

            when (tab) {
                Tab.WORKOUT -> facts?.let {
                    WorkoutContent(computeStats(it, groupsOf), it, range, period, anchor, selectedGroup) { g ->
                        selectedGroup = if (selectedGroup == g) null else g
                    }
                }
                Tab.FOOD -> if (meals != null && water != null) {
                    val m = meals!!.filter { inPeriod(it.date) }
                    val w = water!!.filter { inPeriod(it.date) }
                    if (m.isEmpty() && w.isEmpty()) {
                        EmptyNote("No food or water logged in this range.")
                    } else {
                        val today = LocalDate.now()
                        val days = period?.let { dateRange(it.first, it.second) }
                            ?: dateRange((m.map { it.date } + w.map { it.date }).min(), today)
                        val drinks = w.filter { it.calories > 0 }
                        if (m.isNotEmpty() || drinks.isNotEmpty()) FoodAnalytics(m, drinks, days, profile, today)
                        if (w.isNotEmpty()) WaterAnalytics(w, days, today)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
    )
}

@Composable
private fun WorkoutContent(
    stats: Stats,
    facts: List<SetFact>,
    range: Range,
    period: Pair<LocalDate, LocalDate>?,
    anchor: LocalDate,
    selectedGroup: MuscleGroup?,
    onSelectGroup: (MuscleGroup) -> Unit,
) {
    if (stats.totalSets == 0) return EmptyNote("No workouts logged in this range.")
    val c = chartColors()
    val today = LocalDate.now()
    val byDay = facts.groupBy { it.date }
    val volumeOf: (List<SetFact>) -> Double = { l -> l.sumOf { it.reps * it.weightLb } }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ChartCard {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip("Weight lifted", formatVolume(stats.totalVolume), Modifier.weight(1.4f), unit = "lb")
                StatChip("Sets", "%,d".format(stats.totalSets), Modifier.weight(1f))
            }
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatChip("Reps", "%,d".format(stats.totalReps), Modifier.weight(1f))
                StatChip("Exercises", "${stats.exerciseCount}", Modifier.weight(1f))
                if (range != Range.DAY) StatChip("Workouts", "${byDay.size}", Modifier.weight(1f))
            }
        }

        when (range) {
            Range.DAY -> {
                val byExercise = facts.groupBy { it.exerciseName }
                    .map { (name, l) -> Triple(name, volumeOf(l), l.size) }
                    .sortedByDescending { it.second }
                val max = byExercise.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
                ChartCard("By exercise", subtitle = "Weight lifted (reps × weight)") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        byExercise.forEach { (name, v, sets) ->
                            LabeledBar(name, "${formatVolume(v)} lb · $sets set${if (sets == 1) "" else "s"}", fraction = (v / max).toFloat())
                        }
                    }
                }
            }
            Range.WEEK -> {
                val days = dateRange(period!!.first, period.second)
                ChartCard("Weight lifted per day") {
                    ColumnChart(
                        days.map { d ->
                            val l = byDay[d].orEmpty()
                            ColumnDatum(
                                d.format(weekdayFormat),
                                volumeOf(l),
                                if (l.isEmpty()) "${formatDay(d)} · rest day"
                                else "${formatDay(d)} · ${formatVolume(volumeOf(l))} lb · ${l.size} sets",
                                highlight = d == today,
                            )
                        },
                        average = stats.totalVolume / byDay.size,
                        averageLabel = "Avg",
                        valueLabel = ::compactNumber,
                        summary = "${byDay.size} workout${if (byDay.size == 1) "" else "s"} · avg ${formatVolume(stats.totalVolume / byDay.size)} lb each",
                    )
                }
            }
            Range.MONTH -> ChartCard("Workout days", subtitle = "Darker days lifted more weight. Tap a day for details.") {
                MonthHeatmap(
                    YearMonth.from(anchor),
                    byDay.mapValues { (_, l) -> volumeOf(l) },
                    readout = { d, v ->
                        val l = byDay[d].orEmpty()
                        if (v <= 0) "${formatDay(d)} · rest day" else "${formatDay(d)} · ${formatVolume(v)} lb · ${l.size} sets"
                    },
                    summary = "${byDay.size} workout${if (byDay.size == 1) "" else "s"} · avg ${formatVolume(stats.totalVolume / byDay.size)} lb each",
                    today = today,
                )
            }
            Range.TOTAL -> {
                val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
                fun weekOf(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(firstDay))
                val byWeek = facts.groupBy { weekOf(it.date) }
                val weeks = generateSequence(weekOf(facts.minOf { it.date })) { it.plusWeeks(1) }
                    .takeWhile { !it.isAfter(weekOf(maxOf(today, facts.maxOf { it.date }))) }.toList()
                fun readout(w: LocalDate): String {
                    val l = byWeek[w].orEmpty()
                    val n = l.map { it.date }.distinct().size
                    return "Week of ${formatDay(w)} · ${formatVolume(volumeOf(l))} lb · $n workout${if (n == 1) "" else "s"}"
                }
                val perWeek = byDay.size.toDouble() / weeks.size
                val summary = "${"%.1f".format(perWeek)} workouts a week · ${formatVolume(stats.totalVolume / weeks.size)} lb a week"
                ChartCard("Weight lifted per week") {
                    if (weeks.size <= 26) {
                        ColumnChart(
                            weeks.map { w -> ColumnDatum(w.format(shortDate), volumeOf(byWeek[w].orEmpty()), readout(w), highlight = w == weekOf(today)) },
                            average = stats.totalVolume / weeks.size,
                            averageLabel = "Avg",
                            valueLabel = ::compactNumber,
                            summary = summary,
                        )
                    } else {
                        TrendChart(
                            weeks.map { w -> TrendPoint(w.toEpochDay().toDouble(), volumeOf(byWeek[w].orEmpty()), readout(w)) },
                            xLabel = ::dayLabel,
                            yLabel = ::compactNumber,
                            trend = rollingAverage(weeks.map { it to volumeOf(byWeek[it].orEmpty()) }, window = 28),
                            yFromZero = true,
                            summary = "$summary · line is the 4-week average",
                        )
                    }
                }
            }
        }

        MuscleGroupsCard(stats, selectedGroup, onSelectGroup)
    }
}

/** Muscle groups ranked by sets or by weight lifted; tap one to see its exercises. */
@Composable
private fun MuscleGroupsCard(stats: Stats, selected: MuscleGroup?, onSelect: (MuscleGroup) -> Unit) {
    val c = chartColors()
    var byVolume by rememberSaveable { mutableStateOf(false) }
    ChartCard("Muscle groups", subtitle = "Tap a group for its exercises. A set counts toward every group its exercise targets.") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Sets", "Weight lifted").forEachIndexed { i, label ->
                SegmentedButton(
                    selected = byVolume == (i == 1),
                    onClick = { byVolume = i == 1 },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label) }
            }
        }
        val rows: List<Pair<MuscleGroup, Double>> =
            if (byVolume) stats.volumeByGroup else stats.setsByGroup.map { (g, n) -> g to n.toDouble() }
        val max = rows.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
        fun fmt(v: Double) = if (byVolume) "${formatVolume(v)} lb" else "${v.toInt()} set${if (v.toInt() == 1) "" else "s"}"
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { (g, v) ->
                LabeledBar(
                    g.label,
                    fmt(v),
                    fraction = (v / max).toFloat(),
                    dim = selected != null && selected != g,
                    onClick = { onSelect(g) },
                )
                if (selected == g) {
                    val exercises: List<Pair<String, Double>> =
                        if (byVolume) stats.exerciseVolumeByGroup[g].orEmpty()
                        else stats.exercisesByGroup[g].orEmpty().map { it.first to it.second.toDouble() }
                    val top = exercises.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
                    Column(
                        Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        exercises.forEach { (name, ev) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f),
                                )
                                Box(Modifier.width(72.dp).padding(horizontal = 8.dp)) {
                                    PillBar((ev / top).toFloat(), c.accent.copy(alpha = 0.6f), height = 6.dp)
                                }
                                Text(fmt(ev), style = MaterialTheme.typography.labelMedium, color = c.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}

private val weekdayFormat = DateTimeFormatter.ofPattern("EEE")
