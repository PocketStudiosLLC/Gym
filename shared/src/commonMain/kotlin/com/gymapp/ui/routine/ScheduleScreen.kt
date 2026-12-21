package com.gymapp.ui.routine

import com.gymapp.ui.theme.cardEdge

import com.gymapp.platform.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.NotInterested
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymapp.LocalAppContainer
import com.gymapp.data.PlannedDay
import com.gymapp.data.RoutineWithExercises
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.write
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

private enum class PlanView(val label: String) { WEEK("Week"), MONTH("Month") }

private val monthTitle = DateFmt.ofPattern("MMMM yyyy")

/**
 * Settings → Routines → Set Workout Days: a week (seven rows) or a month (calendar boxes) of days.
 * Tap a day to give it a title and notes, a routine, or both. On that day the notes show at the top
 * of the workout and the routine gets a Start button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(onBack: () -> Unit) {
    val app = LocalAppContainer.current
    val today = remember { today() }
    var view by rememberSaveable { mutableStateOf(PlanView.WEEK) }
    // Week: its first day. Month: any day in it.
    var anchor by rememberSaveable { mutableStateOf(today) }
    var editing by remember { mutableStateOf<LocalDate?>(null) }
    var looping by remember { mutableStateOf(false) }

    val weekStart = anchor.previousOrSame(firstDayOfWeek())
    val month = YearMonth.from(anchor)
    val (from, to) = when (view) {
        PlanView.WEEK -> weekStart to weekStart.plusDays(6)
        PlanView.MONTH -> month.atDay(1) to month.atDay(month.lengthOfMonth())
    }
    val plans by remember(from, to) { app.repository.observePlans(from, to) }.collectAsState(initial = emptyList())
    val byDate = plans.associateBy { it.plan.date }
    val routines by remember { app.repository.observeRoutines() }.collectAsState(initial = emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Workout Days") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Tap a day to plan it: give it a title and notes, a routine, or both. On that day the notes show at the top of your workout, with a button to start the routine.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                PlanView.entries.forEachIndexed { i, v ->
                    SegmentedButton(
                        selected = view == v,
                        onClick = { view = v },
                        shape = SegmentedButtonDefaults.itemShape(i, PlanView.entries.size),
                    ) { Text(v.label) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { anchor = if (view == PlanView.WEEK) anchor.minusWeeks(1) else anchor.plusMonths(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, if (view == PlanView.WEEK) "Previous week" else "Previous month")
                }
                Text(
                    when (view) {
                        PlanView.WEEK -> "${formatDay(from)} – ${formatDay(to)}"
                        PlanView.MONTH -> month.atDay(1).format(monthTitle)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clickable { anchor = today },
                )
                IconButton(onClick = { anchor = if (view == PlanView.WEEK) anchor.plusWeeks(1) else anchor.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, if (view == PlanView.WEEK) "Next week" else "Next month")
                }
            }
            when (view) {
                PlanView.WEEK -> CalendarGrid(
                    cells = (0L until 7L).map { weekStart.plusDays(it) },
                    byDate = byDate, today = today, tall = true, onClick = { editing = it },
                )
                PlanView.MONTH -> {
                    val lead = ((month.atDay(1).dayOfWeek.isoDayNumber - firstDayOfWeek().isoDayNumber) + 7) % 7
                    CalendarGrid(
                        cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) },
                        byDate = byDate, today = today, tall = false, onClick = { editing = it },
                    )
                }
            }
            LoopCard(
                plans = plans,
                canLoop = plans.any { !it.isRepeat },
                onLoop = { looping = true },
            )
        }
    }

    if (looping) {
        // The plans set on this page (not ones repeated onto it) are what gets looped.
        val own = plans.filter { !it.isRepeat }.map { it.plan.date }
        if (own.isNotEmpty()) {
            LoopDialog(
                first = own.min(),
                last = own.max(),
                count = own.size,
                onDismiss = { looping = false },
                onLoop = { cycle ->
                    looping = false
                    app.appScope.launch { app.write { app.repository.loopPlans(own.min(), own.max(), cycle) } }
                },
            )
        } else looping = false
    }

    editing?.let { date ->
        PlanDialog(
            date = date,
            existing = byDate[date],
            routines = routines,
            onDismiss = { editing = null },
            onSave = { title, notes, routineId, repeatDays ->
                editing = null
                app.appScope.launch { app.write { app.repository.savePlan(date, title, notes, routineId, repeatDays) } }
            },
            onClear = {
                editing = null
                app.appScope.launch { app.write { app.repository.deletePlan(date) } }
            },
            onStopRepeat = {
                editing = null
                app.appScope.launch { app.write { app.repository.stopRepeat(date) } }
            },
        )
    }
}

/**
 * Calendar boxes under weekday headers: a week (one row of tall boxes, room for the title, routine
 * and notes) or a month. A planned day is tinted and shows its title and routine.
 */
@Composable
private fun CalendarGrid(
    cells: List<LocalDate?>,
    byDate: Map<LocalDate, PlannedDay>,
    today: LocalDate,
    tall: Boolean,
    onClick: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val first = firstDayOfWeek()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0 until 7).forEach { i ->
                Text(
                    first.plusDays(i).shortName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until 7).forEach { i ->
                    val d = week.getOrNull(i)
                    if (d == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayBox(d, byDate[d], isToday = d == today, tall = tall, onClick = { onClick(d) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayBox(date: LocalDate, plan: PlannedDay?, isToday: Boolean, tall: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val on = if (plan != null) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Column(
        modifier.aspectRatio(if (tall) 0.34f else 0.72f).clip(shape)
            .background(
                when {
                    plan == null -> scheme.surfaceContainer
                    // A day filled in by a repeat is a lighter shade of a set day.
                    plan.isRepeat -> scheme.primaryContainer.copy(alpha = 0.55f)
                    else -> scheme.primaryContainer
                },
            )
            .then(if (isToday) Modifier.border(2.dp, scheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${date.dayOfMonth}",
                style = if (tall) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = if (isToday && plan == null) scheme.primary else on,
                modifier = Modifier.weight(1f),
            )
            if (plan?.repeatDays != null) {
                Icon(Icons.Default.Repeat, "Repeats", Modifier.size(if (tall) 14.dp else 12.dp), tint = on.copy(alpha = 0.8f))
            }
        }
        if (plan == null) {
            if (tall) Text("+", style = MaterialTheme.typography.titleMedium, color = scheme.outline)
            return@Column
        }
        val p = plan.plan
        val title = p.title.ifEmpty { plan.routineName ?: p.description }
        if (title.isNotEmpty()) {
            Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = on,
                maxLines = if (tall) 3 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tall) {
            // The routine (when the title isn't already it), then the notes.
            if (plan.routineName != null && p.title.isNotEmpty()) {
                Text(plan.routineName, style = MaterialTheme.typography.labelSmall, color = scheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (p.description.isNotEmpty() && title != p.description) {
                Text(p.description, style = MaterialTheme.typography.labelSmall, color = on.copy(alpha = 0.75f), maxLines = 5, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Shows what's looping, and the button to loop the days planned on this page. */
@Composable
private fun LoopCard(plans: List<PlannedDay>, canLoop: Boolean, onLoop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val cycles = plans.mapNotNull { it.repeatDays }.distinct().sorted()
    Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer), modifier = Modifier.fillMaxWidth().cardEdge()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Loop, null, tint = scheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Loop schedule", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            cycles.isEmpty() -> "Plan a few days, then loop them to repeat that stretch from then on."
                            else -> "Repeating here: " + cycles.joinToString { if (it == 7) "weekly" else "every $it days" } +
                                ". Tap a day to change just that day."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            FilledTonalButton(onClick = onLoop, enabled = canLoop, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Loop, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Loop these days")
            }
        }
    }
}

/**
 * Loop the planned stretch [first]..[last]: it plays again every cycle (the stretch's length by
 * default, so 3 planned days repeat on days 4–6, 7–9…). The cycle can be made longer for rest days.
 */
@Composable
private fun LoopDialog(first: LocalDate, last: LocalDate, count: Int, onDismiss: () -> Unit, onLoop: (Int) -> Unit) {
    val span = (last.toEpochDay() - first.toEpochDay() + 1).toInt()
    var cycle by remember { mutableStateOf(span) }
    val scheme = MaterialTheme.colorScheme
    fun range(a: LocalDate, b: LocalDate) = if (a == b) formatDay(a) else "${formatDay(a)} – ${formatDay(b)}"
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Loop, null) },
        title = { Text("Loop these days?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "The $count planned day${if (count == 1) "" else "s"} from ${range(first, last)} will repeat from then on.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainerHighest) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { cycle-- }, enabled = cycle > span) { Icon(Icons.Default.Remove, "Shorter") }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Repeat every", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            Text("$cycle days", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = { cycle++ }, enabled = cycle < 60) { Icon(Icons.Default.Add, "Longer") }
                    }
                }
                if (cycle > span) {
                    Text(
                        "${cycle - span} rest day${if (cycle - span == 1) "" else "s"} after each round.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Next rounds", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    (1..3).forEach { k ->
                        val a = first.plusDays((cycle * k).toLong())
                        Text("• ${range(a, last.plusDays((cycle * k).toLong()))}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text("• and so on", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { androidx.compose.material3.Button(onClick = { onLoop(cycle) }) { Text("Loop") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private val weekdayFmt = DateFmt.ofPattern("EEEE")

/**
 * Plan one day: a title, notes, a routine (picked from cards showing their exercises) and whether
 * it repeats weekly. On a day filled in by a repeat, saving makes it that day's own plan.
 */
@Composable
private fun PlanDialog(
    date: LocalDate,
    existing: PlannedDay?,
    routines: List<RoutineWithExercises>,
    onDismiss: () -> Unit,
    onSave: (title: String, notes: String, routineId: Long?, repeatDays: Int?) -> Unit,
    onClear: () -> Unit,
    onStopRepeat: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val plan = existing?.plan
    var title by remember { mutableStateOf(plan?.title.orEmpty()) }
    var notes by remember { mutableStateOf(plan?.description.orEmpty()) }
    var routineId by remember { mutableStateOf(plan?.routineId) }
    val isRepeat = existing?.isRepeat == true
    // This day's own plan is part of a loop (not a weekly repeat): saving keeps the loop.
    val ownLoop = existing?.takeIf { !isRepeat }?.repeatDays?.takeIf { it != 7 }
    var weekly by remember { mutableStateOf(!isRepeat && existing?.repeatDays == 7) }
    val weekday = date.format(weekdayFmt)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = scheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp).imePadding(),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Header: the day, and a close button.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(date.dayOfWeek.shortName().uppercase(), style = MaterialTheme.typography.labelSmall, color = scheme.onPrimaryContainer)
                            Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onPrimaryContainer)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (existing == null) "Plan this day" else "Edit plan", style = MaterialTheme.typography.titleLarge)
                        Text(formatDay(date), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
                }

                if (existing?.repeatDays != null) {
                    RepeatBanner(existing, onStopRepeat)
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    placeholder = { Text("e.g. Arms") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    placeholder = { Text("Shown at the top of this day") },
                    minLines = 2,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Routine", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    RoutineOption(
                        name = "No routine",
                        detail = "Just the title and notes",
                        selected = routineId == null,
                        onClick = { routineId = null },
                    )
                    routines.forEach { r ->
                        val names = r.exercises.map { it.name }
                        RoutineOption(
                            name = r.routine.name,
                            count = names.size,
                            detail = names.take(3).joinToString(" · ") + if (names.size > 3) " · +${names.size - 3}" else "",
                            selected = routineId == r.routine.id,
                            onClick = { routineId = r.routine.id },
                        )
                    }
                    if (routines.isEmpty()) {
                        Text(
                            "No routines yet. Make one with New Routine to pick it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }

                // A repeated day is changed on its own; its repeat is controlled from the banner above.
                if (ownLoop == null && !isRepeat) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainerHighest,
                        onClick = { weekly = !weekly },
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Repeat, null, tint = if (weekly) scheme.primary else scheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Repeat every $weekday", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Shows on every $weekday from this one",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = weekly, onCheckedChange = { weekly = it })
                        }
                    }
                }

                // Actions.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (existing != null) {
                        TextButton(onClick = onClear) {
                            Icon(Icons.Default.Delete, null, Modifier.size(18.dp), tint = scheme.error)
                            Spacer(Modifier.width(6.dp))
                            Text(if (existing.repeatDays != null) "Remove day" else "Delete", color = scheme.error)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(4.dp))
                    androidx.compose.material3.Button(
                        onClick = { onSave(title, notes, routineId, ownLoop ?: if (weekly) 7 else null) },
                        enabled = title.isNotBlank() || notes.isNotBlank() || routineId != null || existing != null,
                    ) { Text("Save") }
                }
            }
        }
    }
}

/** Says how this day repeats, with a button to stop it from this day on. */
@Composable
private fun RepeatBanner(day: PlannedDay, onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val every = day.repeatDays ?: return
    val how = if (every == 7) "Repeats every ${day.source.date.format(weekdayFmt)}" else "Part of a $every-day loop"
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (every == 7) Icons.Default.Repeat else Icons.Default.Loop, null, Modifier.size(20.dp), tint = scheme.onSecondaryContainer)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(how, style = MaterialTheme.typography.labelLarge, color = scheme.onSecondaryContainer)
                if (day.isRepeat) {
                    Text(
                        "From ${formatDay(day.source.date)}. Saving changes just this day.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
            TextButton(onClick = onStop) { Text("Stop here") }
        }
    }
}

/** One routine to pick: name, exercise count and the first few exercises; filled with a check when picked. */
@Composable
private fun RoutineOption(name: String, detail: String, selected: Boolean, onClick: () -> Unit, count: Int? = null) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
            .then(if (selected) Modifier.border(2.dp, scheme.primary, shape) else Modifier),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (selected) scheme.primary else scheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Default.Check, null, Modifier.size(20.dp), tint = scheme.onPrimary)
                else if (count != null) Text("$count", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                else Icon(Icons.Default.NotInterested, null, Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (count != null) "$count exercise${if (count == 1) "" else "s"} · $detail" else detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
