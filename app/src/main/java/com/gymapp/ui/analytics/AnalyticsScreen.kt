package com.gymapp.ui.analytics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CardDefaults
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
import com.gymapp.data.Meal
import com.gymapp.data.MuscleGroup
import com.gymapp.data.SetFact
import com.gymapp.data.WaterLog
import com.gymapp.ui.common.BarChart
import com.gymapp.ui.common.LineChart
import com.gymapp.ui.common.compactNumber
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatVolume
import com.gymapp.ui.food.formatGrams
import com.gymapp.ui.food.formatTime
import java.time.LocalDate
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

/** Days with data, as chart points (epoch day → value). */
private fun <T> dailyPoints(items: List<T>, date: (T) -> LocalDate, value: (List<T>) -> Double) =
    items.groupBy(date).toSortedMap().map { (d, l) -> d.toEpochDay().toDouble() to value(l) }

/** One bar per day of a week, labelled Mon/Tue/... */
private fun <T> weekBars(from: LocalDate, items: List<T>, date: (T) -> LocalDate, value: (List<T>) -> Double) =
    (0L..6L).map { i ->
        val d = from.plusDays(i)
        d.format(weekdayFormat) to value(items.filter { date(it) == d })
    }

private data class Stats(
    val totalSets: Int,
    val totalReps: Int,
    val totalVolume: Double,
    val exerciseCount: Int,
    val setsByGroup: List<Pair<MuscleGroup, Int>>,
    val volumeByGroup: List<Pair<MuscleGroup, Double>>,
    /** For each muscle group: exercise name → set count. */
    val exercisesByGroup: Map<MuscleGroup, List<Pair<String, Int>>>,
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
    for (f in facts) {
        for (g in groupsOf[f.exerciseId].orEmpty()) {
            sets[g] = (sets[g] ?: 0) + 1
            volume[g] = (volume[g] ?: 0.0) + f.reps * f.weightLb
            val m = perGroupExercise.getOrPut(g) { mutableMapOf() }
            m[f.exerciseName] = (m[f.exerciseName] ?: 0) + 1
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
                    WorkoutContent(computeStats(it, groupsOf), it, range, period, selectedGroup) { g ->
                        selectedGroup = if (selectedGroup == g) null else g
                    }
                }
                Tab.FOOD -> if (meals != null && water != null) {
                    FoodContent(
                        meals = meals!!.filter { inPeriod(it.date) },
                        water = water!!.filter { inPeriod(it.date) },
                        range = range,
                        period = period,
                    )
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
    selectedGroup: MuscleGroup?,
    onSelectGroup: (MuscleGroup) -> Unit,
) {
    if (stats.totalSets == 0) return EmptyNote("No workouts logged in this range.")

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Sets", stats.totalSets.toString(), Modifier.weight(1f))
            StatTile("Reps", stats.totalReps.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Volume (lb)", formatVolume(stats.totalVolume), Modifier.weight(1f))
            StatTile("Exercises", stats.exerciseCount.toString(), Modifier.weight(1f))
        }

        ChartCard(
            title = "Sets per muscle group",
            note = "Tap a bar to see its exercises. A set counts toward every group its exercise targets.",
        ) {
            HorizontalBars(
                rows = stats.setsByGroup.map { (g, n) -> g to n.toDouble() },
                format = { it.toInt().toString() },
                selected = selectedGroup,
                onSelect = onSelectGroup,
            )
            selectedGroup?.let { g ->
                AnimatedVisibility(visible = true) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(g.label, style = MaterialTheme.typography.titleSmall)
                        stats.exercisesByGroup[g].orEmpty().forEach { (name, n) ->
                            Row {
                                Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text("$n set${if (n == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        val volume: (List<SetFact>) -> Double = { l -> l.sumOf { it.reps * it.weightLb } }
        when (range) {
            Range.DAY -> Unit
            Range.WEEK -> ChartCard(title = "Weight lifted per day (lb)") {
                BarChart(weekBars(period!!.first, facts, { it.date }, volume), valueLabel = ::compactNumber)
            }
            Range.MONTH, Range.TOTAL -> ChartCard(title = "Weight lifted per workout day (lb)") {
                LineChart(dailyPoints(facts, { it.date }, volume), xLabel = ::dayLabel, yLabel = ::compactNumber, yFromZero = true)
            }
        }
        ChartCard(title = "Weight lifted by muscle group (lb)") {
            HorizontalBars(
                rows = stats.volumeByGroup,
                format = ::formatVolume,
                selected = null,
                onSelect = null,
            )
        }
    }
}

/** Calories, macros and water for the period. Drinks' calories count toward the calorie total. */
@Composable
private fun FoodContent(meals: List<Meal>, water: List<WaterLog>, range: Range, period: Pair<LocalDate, LocalDate>?) {
    if (meals.isEmpty() && water.isEmpty()) return EmptyNote("No food or water logged in this range.")

    val single = range == Range.DAY
    // Averages are over days with something logged, so a missed day doesn't drag them down.
    val days = (meals.map { it.date } + water.map { it.date }).distinct().size.coerceAtLeast(1)
    val calories = meals.sumOf { it.calories } + water.sumOf { it.calories }
    val ml = water.sumOf { it.ml }
    val perDay = if (single) 1 else days

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(if (single) "Calories" else "Calories / day", compactNumber(calories.toDouble() / perDay), Modifier.weight(1f))
            StatTile(if (single) "Water (mL)" else "Water / day (mL)", compactNumber(ml.toDouble() / perDay), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Meals", meals.size.toString(), Modifier.weight(1f))
            StatTile("Drinks", water.size.toString(), Modifier.weight(1f))
        }

        ChartCard(title = if (single) "Macros (g)" else "Macros, average per logged day (g)") {
            BarChart(
                listOf(
                    "Protein" to meals.sumOf { it.proteinG } / perDay,
                    "Carbs" to meals.sumOf { it.carbsG } / perDay,
                    "Fat" to meals.sumOf { it.fatG } / perDay,
                ),
                valueLabel = { formatGrams(Math.round(it * 10) / 10.0) },
                height = 120.dp,
            )
        }

        val kcal: (List<Pair<LocalDate, Int>>) -> Double = { l -> l.sumOf { it.second }.toDouble() }
        val calorieRows = meals.map { it.date to it.calories } + water.map { it.date to it.calories }
        val waterMl: (List<WaterLog>) -> Double = { l -> l.sumOf { it.ml }.toDouble() }
        when (range) {
            Range.DAY -> {
                if (meals.isNotEmpty()) ChartCard(title = "Meals") {
                    meals.sortedBy { it.loggedAt }.forEach { m ->
                        LogRow(
                            time = formatTime(m.loggedAt),
                            name = m.name.ifBlank { "Meal" },
                            detail = "P ${formatGrams(m.proteinG)} · C ${formatGrams(m.carbsG)} · F ${formatGrams(m.fatG)}",
                            value = "${m.calories} kcal",
                        )
                    }
                }
                if (water.isNotEmpty()) ChartCard(title = "Water & drinks") {
                    water.sortedBy { it.loggedAt }.forEach { w ->
                        LogRow(
                            time = formatTime(w.loggedAt),
                            name = "${w.ml} mL",
                            detail = if (w.creatineG > 0) "${formatGrams(w.creatineG)} g creatine" else null,
                            value = if (w.calories > 0) "${w.calories} kcal" else "",
                        )
                    }
                }
            }
            Range.WEEK -> {
                ChartCard(title = "Calories per day (kcal)") {
                    BarChart(weekBars(period!!.first, calorieRows, { it.first }, kcal), valueLabel = ::compactNumber)
                }
                ChartCard(title = "Water per day (mL)") {
                    BarChart(weekBars(period!!.first, water, { it.date }, waterMl), valueLabel = ::compactNumber)
                }
            }
            Range.MONTH, Range.TOTAL -> {
                if (calorieRows.any { it.second > 0 }) ChartCard(title = "Calories per logged day (kcal)") {
                    LineChart(dailyPoints(calorieRows, { it.first }, kcal), xLabel = ::dayLabel, yLabel = ::compactNumber, yFromZero = true)
                }
                if (water.isNotEmpty()) ChartCard(title = "Water per logged day (mL)") {
                    LineChart(dailyPoints(water, { it.date }, waterMl), xLabel = ::dayLabel, yLabel = ::compactNumber, yFromZero = true)
                }
            }
        }
    }
}

@Composable
private fun LogRow(time: String, name: String, detail: String?, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            time,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium)
            detail?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ChartCard(title: String, note: String? = null, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            note?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun HorizontalBars(
    rows: List<Pair<MuscleGroup, Double>>,
    format: (Double) -> String,
    selected: MuscleGroup?,
    onSelect: ((MuscleGroup) -> Unit)?,
) {
    val max = rows.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (g, v) ->
            val dim = selected != null && selected != g
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onSelect != null) Modifier.clickable { onSelect(g) } else Modifier)
                    .padding(vertical = 2.dp),
            ) {
                Text(g.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(84.dp))
                Box(Modifier.weight(1f).height(18.dp)) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((v / max).toFloat().coerceIn(0.02f, 1f))
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = if (dim) 0.35f else 1f),
                                RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                            ),
                    )
                }
                Text(
                    format(v),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(64.dp),
                )
            }
        }
    }
}

private val weekdayFormat = DateTimeFormatter.ofPattern("EEE")
