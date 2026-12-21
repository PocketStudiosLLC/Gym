package com.gymapp.ui.day

import com.gymapp.ui.theme.cardEdge

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.ui.text.style.TextOverflow
import com.gymapp.platform.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Tab
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material3.TabRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import com.gymapp.timer.FinishedWorkout
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import com.gymapp.data.cardioRunning
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.gymapp.LocalAppContainer
import com.gymapp.data.DayEntry
import com.gymapp.data.WorkoutSet
import com.gymapp.timer.StopwatchController
import com.gymapp.timer.StopwatchState
import com.gymapp.timer.formatElapsed
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.write
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

/**
 * Pages are laid out right-to-left to match the tabs, with Progress as page 0:
 * … ← two days ago ← yesterday ← today (Gym) → Food → Progress.
 * Each day is its own page, so a right swipe goes back a day and a left swipe goes forward a day,
 * until today; a left swipe from today opens Food. There are no pages after today.
 * A section turned off in Settings has no page, and the pages to its left move down by one.
 */
private class HomePages(foodEnabled: Boolean, progressEnabled: Boolean) {
    /** -1 when the Progress section is off. */
    val progress = if (progressEnabled) 0 else -1
    /** -1 when the Food section is off. */
    val food = if (foodEnabled) progress + 1 else -1
    /** Today's Gym page; earlier days follow, one page each. */
    val gym = maxOf(progress, food) + 1
    val count = gym + DAYS_BACK + 1

    fun dateFor(today: LocalDate, page: Int): LocalDate =
        if (page < gym) today else today.minusDays((page - gym).toLong())

    fun pageFor(today: LocalDate, date: LocalDate): Int =
        gym + date.daysTo(today).toInt().coerceIn(0, DAYS_BACK)

    fun pageOf(tab: HomeTab) = when (tab) {
        HomeTab.GYM -> gym
        HomeTab.FOOD -> food
        HomeTab.PROGRESS -> progress
    }
}

/** Door code is on; [path] is its photo, or null before one is added. */
private data class DoorCodeState(val path: String?)

/** How far back the Gym pages go (about ten years). */
private const val DAYS_BACK = 3650

private enum class HomeTab(val label: String) { GYM("Gym"), FOOD("Food"), PROGRESS("Pics") }

private data class FabAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

private sealed interface DayDialog {
    data class EditSet(val entry: DayEntry, val set: WorkoutSet) : DayDialog
    data class SupersetPick(val entry: DayEntry, val set: WorkoutSet) : DayDialog
    data object DeleteSelected : DayDialog
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DayScreen(
    onStartExercise: (LocalDate) -> Unit,
    onNewExercise: (LocalDate) -> Unit,
    onStartRoutine: (LocalDate) -> Unit,
    onEditExercise: (Long) -> Unit,
    onAnalytics: (LocalDate) -> Unit,
    onSettings: () -> Unit,
    onAddMeal: () -> Unit,
    onEditMeal: (Long) -> Unit,
    onFoodAnalytics: () -> Unit,
    onTakeProgressPhoto: () -> Unit,
    onOpenProgressPhoto: (Long) -> Unit,
) {
    val app = LocalAppContainer.current
    val today = remember { com.gymapp.platform.today() }
    val doorCode by remember { app.settings.settings.map { if (it.doorCodeEnabled) DoorCodeState(it.doorCodePath) else null } }
        .collectAsState(initial = null)
    var doorCodeOpen by remember { mutableStateOf(false) }
    val sections by remember { app.settings.settings.map { it.foodEnabled to it.progressEnabled } }
        .collectAsState(initial = remember { app.startupSettings.let { it.foodEnabled to it.progressEnabled } })
    val (foodEnabled, progressEnabled) = sections
    val pages = remember(sections) { HomePages(foodEnabled, progressEnabled) }
    val pager = rememberPagerState(initialPage = pages.gym) { pages.count }
    val currentDate = pages.dateFor(today, pager.currentPage)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val drag = remember { SetDragState() }
    var fabOpen by remember { mutableStateOf(false) }
    val tab = when {
        pager.currentPage == pages.food -> HomeTab.FOOD
        pager.currentPage == pages.progress -> HomeTab.PROGRESS
        else -> HomeTab.GYM
    }
    var datePickerOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<DayDialog?>(null) }
    /** New Exercise / Start Exercise / Start Routine tapped on an earlier day: asks which day it goes on, then runs. */
    var askDay by remember { mutableStateOf<((LocalDate) -> Unit)?>(null) }
    val stopwatch by app.stopwatch.state.collectAsState()
    val stopwatchHistory by app.stopwatch.history.collectAsState()
    val topSetIds by remember { app.repository.observeTopSetIds() }.collectAsState(initial = emptySet())
    val keyboardOpen = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    val expanded by app.expandedEntries.collectAsState()
    /** Non-null while picking exercises and sets to delete. */
    var selection by remember { mutableStateOf<DeleteSelection?>(null) }
    // Picking is for one day: leaving it (swiping days, switching tabs) drops the selection.
    LaunchedEffect(currentDate, tab) {
        selection = null
        drag.disarm()
    }
    val haptic = LocalHapticFeedback.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    fun showUndo(message: String, undo: suspend () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) app.write { undo() }
        }
    }

    val onDrop: (SetKey, SetKey) -> Unit = { src, dst ->
        scope.launch {
            val snap = app.write {
                app.repository.createSuperset(src.entryId, src.setIndex, dst.entryId, dst.setIndex)
            }
            if (snap != null) showUndo("Superset created") { app.repository.restore(snap) }
        }
    }

    // Turning Food or Progress on or off shifts the page numbers: land back on today's Gym page.
    // (Checked against the saved value so coming back from another screen keeps the day shown.)
    var shownSections by rememberSaveable { mutableStateOf(sections.toString()) }
    LaunchedEffect(pages) {
        if (shownSections != sections.toString()) {
            shownSections = sections.toString()
            pager.scrollToPage(pages.gym)
        }
    }
    fun showGymDay(date: LocalDate) {
        scope.launch { pager.scrollToPage(pages.pageFor(today, date)) }
    }

    PlatformBackHandler(enabled = fabOpen) { fabOpen = false }
    PlatformBackHandler(enabled = selection != null) { selection = null }
    PlatformBackHandler(enabled = drag.armed != null) { drag.disarm() }
    // Back from Food or Progress returns to Gym.
    PlatformBackHandler(enabled = !fabOpen && tab != HomeTab.GYM) { scope.launch { pager.animateScrollToPage(pages.gym) } }

    var foodDialog by remember { mutableStateOf<String?>(null) }
    when (foodDialog) {
        "weight" -> com.gymapp.ui.food.AddWeightDialog { foodDialog = null }
        "water" -> com.gymapp.ui.food.AddWaterDialog { foodDialog = null }
    }

    // "Add new" from the home-screen widget: show the Food tab, then open the water dialog or Add Meal.
    val quickAdd by app.quickAdd.collectAsState()
    LaunchedEffect(quickAdd) {
        val action = quickAdd ?: return@LaunchedEffect
        app.quickAdd.value = null
        fabOpen = false
        if (pages.food >= 0) pager.scrollToPage(pages.food)
        when (action) {
            com.gymapp.QuickAdd.WATER -> foodDialog = "water"
            com.gymapp.QuickAdd.MEAL -> onAddMeal()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
            // Follows every drag (a set onto another exercise, or an exercise being moved) to its drop,
            // even when the row it started from scrolls out of view.
            .pointerInput(drag) {
                with(drag) {
                    trackDrags(
                        origin = { rootOrigin },
                        onSetDrop = { src, dst ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDrop(src, dst)
                        },
                        onMove = { id, target ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch { app.write { app.repository.moveEntryTo(id, target.targetId, target.after) } }
                        },
                        onPickUp = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    )
                }
            },
    ) {
        Scaffold(
            topBar = {
                Column(Modifier.background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                    HomeTabs(
                        tabs = HomeTab.entries.filter { pages.pageOf(it) >= 0 },
                        selected = tab,
                        onSelect = { t ->
                            fabOpen = false
                            if (t == HomeTab.GYM) showGymDay(today) else scope.launch { pager.scrollToPage(pages.pageOf(t)) }
                        },
                        onSettings = { fabOpen = false; onSettings() },
                        onDoorCode = if (doorCode != null) ({ fabOpen = false; doorCodeOpen = true }) else null,
                    )
                    val sel = selection
                    if (sel != null) {
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).padding(start = 4.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { selection = null }) { Icon(Icons.Default.Close, "Cancel") }
                            Text(sel.label(), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = { dialog = DayDialog.DeleteSelected },
                                enabled = !sel.isEmpty,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Delete")
                            }
                        }
                    } else Row(
                        Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            when {
                                tab == HomeTab.PROGRESS -> "Progress photos"
                                currentDate == today -> "Today · ${formatDay(currentDate)}"
                                else -> formatDay(currentDate)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).clickable(enabled = tab == HomeTab.GYM) { datePickerOpen = true },
                        )
                        if (tab == HomeTab.GYM && currentDate != today) {
                            TextButton(onClick = { showGymDay(today) }) {
                                Icon(Icons.Default.Today, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Today")
                            }
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                fun close(action: () -> Unit): () -> Unit = { fabOpen = false; action() }
                val actions = when (tab) {
                    HomeTab.GYM -> listOf(
                        FabAction("New Exercise", Icons.Default.AddCircle, close {
                            if (currentDate == today) onNewExercise(today) else askDay = onNewExercise
                        }),
                        FabAction("Cardio", Icons.AutoMirrored.Filled.DirectionsRun, close {
                            val addCardio: (LocalDate) -> Unit = { d ->
                                scope.launch { app.expand(app.write { app.repository.addCardio(d) }) }
                            }
                            if (currentDate == today) addCardio(today) else askDay = addCardio
                        }),
                        FabAction("Analytics", Icons.Default.Insights, close { onAnalytics(currentDate) }),
                        FabAction("Start Routine", Icons.Default.FormatListNumbered, close {
                            if (currentDate == today) onStartRoutine(today) else askDay = onStartRoutine
                        }),
                        FabAction("Start Exercise", Icons.Default.FitnessCenter, close {
                            if (currentDate == today) onStartExercise(today) else askDay = onStartExercise
                        }),
                    )
                    HomeTab.FOOD -> listOf(
                        FabAction("Analytics", Icons.Default.Insights, close(onFoodAnalytics)),
                        FabAction("Add Weight", Icons.Default.MonitorWeight, close { foodDialog = "weight" }),
                        FabAction("Add Meal", Icons.Default.Restaurant, close(onAddMeal)),
                        FabAction("Add Water", Icons.Default.WaterDrop, close { foodDialog = "water" }),
                    )
                    HomeTab.PROGRESS -> listOf(
                        FabAction("Take Progress Photo", Icons.Default.PhotoCamera, close(onTakeProgressPhoto)),
                    )
                }
                // Hidden while typing so it doesn't cover the weight/reps boxes above the keyboard.
                if (!keyboardOpen && selection == null) FabMenu(open = fabOpen, onToggle = { fabOpen = !fabOpen }, actions = actions)
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { padding ->
          // imePadding shrinks the list to end at the keyboard, so focused fields can scroll above it.
          Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = !drag.active,
                beyondViewportPageCount = 1,
                reverseLayout = true, // Food sits to the right of Gym, like the tabs.
                // Keyed by date so re-centring after a step back keeps each day's list (and scroll) in place.
                key = { page ->
                    when (page) {
                        pages.food -> -1L
                        pages.progress -> -2L
                        else -> pages.dateFor(today, page).toEpochDay()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val date = pages.dateFor(today, page)
                if (page == pages.food) {
                    com.gymapp.ui.food.FoodPage(today, onEditMeal = { fabOpen = false; onEditMeal(it) })
                    return@HorizontalPager
                }
                if (page == pages.progress) {
                    com.gymapp.ui.progress.ProgressPage(onOpen = { fabOpen = false; onOpenProgressPhoto(it) })
                    return@HorizontalPager
                }
                DayPage(
                    date = date,
                    isCurrent = page == pager.currentPage,
                    expanded = expanded,
                    drag = drag,
                    activeStopwatch = stopwatch,
                    pastStopwatch = stopwatchHistory[date.toEpochDay()],
                    controller = app.stopwatch,
                    topSetIds = topSetIds,
                    onToggle = { id ->
                        app.expandedEntries.value = if (id in expanded) expanded - id else expanded + id
                    },
                    onExpand = { app.expand(it) },
                    onAddSet = { entryId, w, r -> scope.launch { app.write { app.repository.addSet(entryId, r, w) } } },
                    onEditSet = { e, s -> dialog = DayDialog.EditSet(e, s) },
                    onEditExercise = onEditExercise,
                    onRemoveFromSuperset = { id ->
                        scope.launch {
                            val snap = app.write { app.repository.removeFromSuperset(id) }
                            if (snap != null) showUndo("Removed from superset") { app.repository.restore(snap) }
                        }
                    },
                    onEndSuperset = { id, setIndex ->
                        scope.launch {
                            val snap = app.write { app.repository.endSuperset(id, setIndex) }
                            if (snap != null) showUndo("Superset ended") { app.repository.restore(snap) }
                        }
                    },
                    selection = selection,
                    onStartDelete = { id -> fabOpen = false; selection = DeleteSelection(entries = setOf(id)) },
                    onSelection = { change -> selection = selection?.let(change) },
                    onStartPlannedRoutine = {
                        scope.launch {
                            val ids = app.write { app.repository.startPlannedRoutine(date) }
                            ids.firstOrNull()?.let(app::expand)
                        }
                    },
                )
            }
            // Scrim behind the open FAB menu: tapping outside closes it.
            if (fabOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { fabOpen = false },
                )
            }
          }
        }

        DragOverlay(drag)
    }

    // ---- dialogs ----
    val entriesForDialogs by produceState<List<DayEntry>>(emptyList(), currentDate) {
        app.repository.observeDay(currentDate).collect { value = it }
    }
    when (val d = dialog) {
        is DayDialog.EditSet -> SetDialog(
            title = "${d.entry.exercise.name} · Set ${d.set.setIndex}",
            initialWeight = d.set.weightLb,
            initialReps = d.set.reps,
            confirmLabel = "Save",
            onDismiss = { dialog = null },
            onSave = { w, r ->
                dialog = null
                scope.launch { app.write { app.repository.updateSet(d.set, r, w) } }
            },
            onDelete = {
                dialog = null
                scope.launch {
                    val deleted = app.write { app.repository.deleteSet(d.set) }
                    if (deleted != null) showUndo("Set deleted") { app.repository.undoDeleteSet(deleted) }
                }
            },
            onSupersetWith = { dialog = DayDialog.SupersetPick(d.entry, d.set) },
        )
        is DayDialog.SupersetPick -> SupersetPickerDialog(
            others = entriesForDialogs.filter { it.entry.id != d.entry.entry.id },
            onDismiss = { dialog = null },
            onPick = { entryId, setIndex ->
                dialog = null
                onDrop(SetKey(d.entry.entry.id, d.set.setIndex), SetKey(entryId, setIndex))
            },
        )
        DayDialog.DeleteSelected -> {
            val sel = selection ?: DeleteSelection()
            val names = entriesForDialogs.filter { it.entry.id in sel.entries }.map { it.exercise.name }
            ConfirmDialog(
                title = "Delete ${sel.label()}?",
                message = buildString {
                    if (names.isNotEmpty()) append("${names.joinToString(", ")} and all their sets will be removed from this day. ")
                    if (sel.looseSets.isNotEmpty()) append("The selected sets will be removed. ")
                    append("Exercises stay in your library.")
                },
                confirmLabel = "Delete",
                onDismiss = { dialog = null },
                onConfirm = {
                    dialog = null
                    selection = null
                    scope.launch { app.write { app.repository.deleteMany(sel.entries, sel.looseSets) } }
                },
            )
        }
        null -> Unit
    }

    doorCode?.takeIf { doorCodeOpen }?.let { dc ->
        com.gymapp.ui.doorcode.DoorCodeDialog(dc.path, onDismiss = { doorCodeOpen = false })
    }

    askDay?.let { start ->
        AlertDialog(
            onDismissRequest = { askDay = null },
            title = { Text("Add to which day?") },
            text = { Text("You're looking at ${formatDay(currentDate)}. Add the workout to that day, or to today?") },
            confirmButton = {
                TextButton(onClick = {
                    askDay = null
                    showGymDay(today)
                    start(today)
                }) { Text("Today") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { askDay = null }) { Text("Cancel") }
                    TextButton(onClick = {
                        askDay = null
                        start(currentDate)
                    }) { Text(formatDay(currentDate)) }
                }
            },
        )
    }

    if (datePickerOpen) {
        val state = rememberDatePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    utcDateOfMillis(utcTimeMillis) <= today
                override fun isSelectableYear(year: Int) = year <= today.year
            },
            initialSelectedDateMillis = currentDate.utcStartMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { datePickerOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerOpen = false
                    state.selectedDateMillis?.let { ms ->
                        val picked = utcDateOfMillis(ms)
                        showGymDay(picked)
                    }
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { datePickerOpen = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun DayPage(
    date: LocalDate,
    isCurrent: Boolean,
    expanded: Set<Long>,
    drag: SetDragState,
    /** The workout timer, whichever day it belongs to; this page shows it only on that day. */
    activeStopwatch: StopwatchState?,
    /** This day's finished workouts, when it's an earlier day the timer has moved on from. */
    pastStopwatch: StopwatchState?,
    controller: StopwatchController,
    topSetIds: Set<Long>,
    onToggle: (Long) -> Unit,
    onExpand: (Long) -> Unit,
    onAddSet: (entryId: Long, weightLb: Double, reps: Int) -> Unit,
    onEditSet: (DayEntry, WorkoutSet) -> Unit,
    onEditExercise: (Long) -> Unit,
    onRemoveFromSuperset: (Long) -> Unit,
    onEndSuperset: (entryId: Long, setIndex: Int) -> Unit,
    selection: DeleteSelection?,
    onStartDelete: (entryId: Long) -> Unit,
    onSelection: ((DeleteSelection) -> DeleteSelection) -> Unit,
    onStartPlannedRoutine: () -> Unit,
) {
    val app = LocalAppContainer.current
    val plan by remember(date) { app.repository.observePlan(date) }.collectAsState(initial = null)
    /** Whether the plan's drop-down is folded away. */
    var planCollapsed by rememberSaveable(date) { mutableStateOf(false) }
    /** Long-press menu on the plan, and the move-to date picker. */
    var planMenu by remember(date) { mutableStateOf(false) }
    var planMoving by remember(date) { mutableStateOf(false) }
    var planConfirmDelete by remember(date) { mutableStateOf(false) }
    var planMoveTarget by remember(date) { mutableStateOf<LocalDate?>(null) }
    PlanDialogs(
        date = date,
        moving = planMoving,
        confirmDelete = planConfirmDelete,
        moveTarget = planMoveTarget,
        onPicked = { to ->
            planMoving = false
            // Ask first if that day already has a plan; otherwise move straight away.
            app.appScope.launch {
                if (to != date && app.repository.hasPlan(to)) planMoveTarget = to
                else app.write { app.repository.movePlan(date, to) }
            }
        },
        onMove = { to -> planMoveTarget = null; app.appScope.launch { app.write { app.repository.movePlan(date, to) } } },
        onDelete = { planConfirmDelete = false; app.appScope.launch { app.write { app.repository.deletePlan(date) } } },
        onDismiss = { planMoving = false; planConfirmDelete = false; planMoveTarget = null },
    )
    val liveStopwatch = activeStopwatch?.takeIf { it.day == date.toEpochDay() }
    val stopwatch = liveStopwatch ?: pastStopwatch
    val entries by produceState<List<DayEntry>?>(null, date) {
        app.repository.observeDay(date).collect { value = it }
    }
    val listState = rememberLazyListState()
    val pageScope = rememberCoroutineScope()
    /** Entry whose weight box should take focus next (after a superset partner logs a set). */
    var focusEntry by remember { mutableStateOf<Long?>(null) }
    var listBounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val edge = with(density) { 80.dp.toPx() }
    // Auto-scroll speed while held at the top or bottom edge: slow at the edge zone's start,
    // a bit faster right at (or past) the edge.
    val minSpeed = with(density) { 120.dp.toPx() } // per second
    val maxSpeed = with(density) { 360.dp.toPx() }

    // Auto-scroll while dragging a set or an exercise near the top or bottom of the list.
    LaunchedEffect(isCurrent, drag.active) {
        if (!isCurrent || !drag.active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (drag.active) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
            last = now
            val y = drag.pointer.y
            val depth = when {
                y < listBounds.top + edge -> -((listBounds.top + edge - y) / edge).coerceIn(0f, 1f)
                y > listBounds.bottom - edge -> ((y - (listBounds.bottom - edge)) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (depth != 0f) {
                val speed = minSpeed + (maxSpeed - minSpeed) * kotlin.math.abs(depth)
                listState.scrollBy(kotlin.math.sign(depth) * speed * dt)
            }
        }
    }

    // Hovering a dragged set over a collapsed exercise for 600 ms expands it.
    LaunchedEffect(isCurrent) {
        if (!isCurrent) return@LaunchedEffect
        snapshotFlow { drag.hoverEntry }.collect { id ->
            if (id != null && id !in app.expandedEntries.value) {
                delay(600)
                if (drag.hoverEntry == id) onExpand(id)
            }
        }
    }

    /** Earlier workouts (by index) whose exercises are shown. */
    var openWorkouts by rememberSaveable(date) { mutableStateOf(emptySet<Int>()) }
    /** Whether the current workout's exercises are folded into its timer. */
    var currentCollapsed by rememberSaveable(date) { mutableStateOf(false) }
    /** The "Workout finished" pop-up, once the check mark is pressed. */
    var finishedSummary by remember(date) { mutableStateOf<com.gymapp.data.WorkoutSummary?>(null) }
    finishedSummary?.let { WorkoutFinishedDialog(it, onDismiss = { finishedSummary = null }) }
    val list = entries
    // Today, after a workout was finished and a new one started, each earlier workout's
    // exercises sit in a drop-down under its own finished timer, above the current timer.
    val earlier = stopwatch?.earlier.orEmpty()
    val groups: List<List<DayEntry>> = when {
        list == null -> emptyList()
        earlier.isEmpty() -> listOf(list)
        else -> {
            val bounds = earlier.map { it.firstEntryId } + stopwatch!!.firstEntryId
            bounds.indices.map { i ->
                list.filter { e ->
                    (i == 0 || e.entry.id >= bounds[i]) && (i == bounds.lastIndex || e.entry.id < bounds[i + 1])
                }
            }
        }
    }
    val rows: List<DayRow> = buildList {
        plan?.let { add(DayRow.Plan(it)) }
        earlier.forEachIndexed { i, w ->
            add(DayRow.Earlier(i, w))
            if (i in openWorkouts) groups.getOrNull(i)?.forEach { add(DayRow.Entry(it, groups[i])) }
        }
        if (stopwatch != null) add(DayRow.Timer)
        if (list != null && list.isEmpty()) add(DayRow.Empty)
        if (stopwatch == null || !currentCollapsed) groups.lastOrNull()?.forEach { add(DayRow.Entry(it, groups.last())) }
    }
    // Adding an exercise to the current workout opens it again so the new exercise is visible.
    val currentCount = groups.lastOrNull()?.size ?: 0
    var seenCount by remember(date) { mutableStateOf(currentCount) }
    LaunchedEffect(currentCount) {
        if (currentCount > seenCount) currentCollapsed = false
        seenCount = currentCount
    }

    LazyColumn(
        state = listState,
        // While dragging, the finger moves the dragged thing; the list only auto-scrolls at the edges.
        userScrollEnabled = !drag.active,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { listBounds = it.boundsInRoot() },
    ) {
        val dividers = groups.fold(emptyMap<Long, String>()) { acc, g -> acc + routineDividers(g) }
        items(rows, key = { it.key }) { row ->
            when (row) {
                is DayRow.Plan -> {
                    // Start shows until it's pressed; if that run's exercises are all removed, it comes back.
                    val run = row.day.plan.startedRun
                    val started = run != null && list.orEmpty().any { it.entry.routineRun == run }
                    Box {
                        PlanCard(
                            day = row.day,
                            collapsed = planCollapsed,
                            onToggle = { planCollapsed = !planCollapsed },
                            onLongPress = { planMenu = true },
                            onStartRoutine = if (row.day.routineName != null && !started) onStartPlannedRoutine else null,
                        )
                        DropdownMenu(expanded = planMenu, onDismissRequest = { planMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Move to another day") },
                                leadingIcon = { Icon(Icons.Default.DateRange, null) },
                                onClick = { planMenu = false; planMoving = true },
                            )
                            if (row.day.repeatDays != null) {
                                DropdownMenuItem(
                                    text = { Text("Stop repeating from here") },
                                    leadingIcon = { Icon(Icons.Default.Repeat, null) },
                                    onClick = {
                                        planMenu = false
                                        app.appScope.launch { app.write { app.repository.stopRepeat(date) } }
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (row.day.repeatDays != null) "Delete this day only" else "Delete plan", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { planMenu = false; planConfirmDelete = true },
                            )
                        }
                    }
                }
                is DayRow.Earlier -> FinishedWorkoutCard(
                    number = row.index + 1,
                    workout = row.workout,
                    exercises = groups.getOrNull(row.index)?.size ?: 0,
                    open = row.index in openWorkouts,
                    onToggle = {
                        openWorkouts = if (row.index in openWorkouts) openWorkouts - row.index else openWorkouts + row.index
                    },
                )
                DayRow.Timer -> StopwatchCard(
                    stopwatch!!,
                    // An earlier day's finished timer just shows its time.
                    controller.takeIf { liveStopwatch != null },
                    number = if (earlier.isEmpty()) null else earlier.size + 1,
                    exercises = groups.lastOrNull()?.size ?: 0,
                    open = !currentCollapsed,
                    onToggle = { currentCollapsed = !currentCollapsed },
                    // Finishes the workout (and any cardio still running), then shows how it went.
                    // Once finished, the check mark shows the summary again.
                    onFinish = {
                        val sw = stopwatch!!
                        val workout = groups.lastOrNull().orEmpty()
                        app.appScope.launch {
                            if (!sw.stopped) {
                                controller.finish()
                                app.write { app.repository.stopAllCardio() }
                            }
                            finishedSummary = app.repository.workoutSummary(date, workout, sw.elapsedMs())
                        }
                    },
                )
                DayRow.Empty -> Text(
                    "No exercises logged for this day.\nTap + to add one.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                )
                is DayRow.Entry -> {
                    val item = row.item
                    val group = row.group
                    val all = list.orEmpty()
                    dividers[item.entry.id]?.let { name -> RoutineDivider(name) }
                    EntryCard(
                        item = item,
                        topSetIds = topSetIds,
                        requestFocus = focusEntry == item.entry.id,
                        onFocusHandled = { if (focusEntry == item.entry.id) focusEntry = null },
                        expanded = item.entry.id in expanded,
                        drag = drag,
                        selection = selection,
                        actions = EntryActions(
                            onToggle = { onToggle(item.entry.id) },
                            onAddSet = { w, r ->
                                onAddSet(item.entry.id, w, r)
                                nextInSuperset(all, item)?.let { next ->
                                    onExpand(next)
                                    focusEntry = next
                                    val at = rows.indexOfFirst { it is DayRow.Entry && it.item.entry.id == next }
                                    // Bring the partner on screen so it's composed and can take focus.
                                    if (at >= 0) pageScope.launch { listState.animateScrollToItem(at) }
                                }
                            },
                            onEditSet = { onEditSet(item, it) },
                            onEditExercise = { onEditExercise(item.exercise.id) },
                            // Moving stays inside this workout.
                            onMove = if (group.size > 1) ({
                                drag.arm(DragPayload.Entry(item.entry.id, group.map { it.entry.id }, item.exercise.name))
                            }) else null,
                            onRemoveFromSuperset = { onRemoveFromSuperset(item.entry.id) },
                            onEndSuperset = { set -> onEndSuperset(item.entry.id, set.setIndex) },
                            onStartDelete = { onStartDelete(item.entry.id) },
                            onToggleSelectEntry = { onSelection { it.toggleEntry(item.entry.id) } },
                            onToggleSelectSet = { set -> onSelection { it.toggleSet(set) } },
                            onCardioPlayPause = {
                                val id = item.entry.id
                                app.appScope.launch {
                                    app.write {
                                        if (item.entry.cardioRunning) app.repository.pauseCardio(id) else app.repository.resumeCardio(id)
                                    }
                                }
                            },
                            onCardioFinish = { app.appScope.launch { app.write { app.repository.finishCardio(item.entry.id) } } },
                            onCardioType = { t -> app.appScope.launch { app.write { app.repository.setCardioType(item.entry.id, t) } } },
                            onCardioUnit = { u -> app.appScope.launch { app.write { app.repository.setCardioUnit(item.entry.id, u) } } },
                            onCardioDistance = { km -> app.appScope.launch { app.write { app.repository.setCardioDistance(item.entry.id, km) } } },
                        ),
                    )
                }
            }
        }
    }
}

/** One item in a day's list. */
private sealed interface DayRow {
    val key: Any

    /** The day's plan from Set Workout Days: notes at the top, and the scheduled routine's Start button. */
    data class Plan(val day: com.gymapp.data.PlannedDay) : DayRow {
        override val key get() = "plan"
    }

    /** A finished earlier workout's timer, which opens to show its exercises. */
    data class Earlier(val index: Int, val workout: FinishedWorkout) : DayRow {
        override val key get() = "workout-$index"
    }
    data object Timer : DayRow {
        override val key get() = "timer"
    }
    data object Empty : DayRow {
        override val key get() = "empty"
    }
    /** An exercise, with the workout's exercises it belongs to. */
    data class Entry(val item: DayEntry, val group: List<DayEntry>) : DayRow {
        override val key get() = item.entry.id
    }
}

/**
 * The superset partner that comes after [item] in the day's order (wrapping round to the first),
 * or null when [item] isn't in a superset.
 */
private fun nextInSuperset(list: List<DayEntry>, item: DayEntry): Long? {
    // The superset the set just logged belongs to; none when it's a straight set (e.g. after one ended).
    val logged = (item.sets.maxOfOrNull { it.setIndex } ?: 0) + 1
    val group = item.supersetFor(logged)?.groupId ?: return null
    // Partners whose next set is still in this superset (not ones that already ended it).
    fun nextSet(e: DayEntry) = (e.sets.maxOfOrNull { it.setIndex } ?: 0) + 1
    val members = list.filter { e -> e.entry.id == item.entry.id || e.supersetFor(nextSet(e))?.groupId == group }
    if (members.size < 2) return null
    val i = members.indexOfFirst { it.entry.id == item.entry.id }
    return members[(i + 1) % members.size].entry.id
}

/**
 * Entry id → routine name for each entry that starts a routine after the day's first one,
 * so a divider separates back-to-back routines.
 */
private fun routineDividers(list: List<DayEntry>): Map<Long, String> {
    val seen = mutableSetOf<String>()
    val out = mutableMapOf<Long, String>()
    for (item in list) {
        val run = item.entry.routineRun ?: continue
        if (seen.add(run) && seen.size > 1) out[item.entry.id] = item.entry.routineName ?: "Routine"
    }
    return out
}

@Composable
private fun RoutineDivider(name: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
        Text(
            name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
    }
}

/**
 * The plan for this day (Settings → Routines → Set Workout Days): its title and notes, which fold
 * away with a tap, and a button to start the scheduled routine (null once it's been started).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlanCard(
    day: com.gymapp.data.PlannedDay,
    collapsed: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onStartRoutine: (() -> Unit)?,
) {
    val p = day.plan
    val hasNotes = p.description.isNotEmpty()
    val hasBody = hasNotes || onStartRoutine != null
    val chevron by animateFloatAsState(if (collapsed) 0f else 180f, label = "planChevron")
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().cardEdge(),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .combinedClickable(onClick = { if (hasBody) onToggle() }, onLongClick = onLongPress, onLongClickLabel = "Move or delete")
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Filled.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (val every = day.repeatDays) {
                            null -> "Planned"
                            7 -> "Planned · every week"
                            else -> "Planned · $every-day loop"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        p.title.ifEmpty { day.routineName ?: "Workout" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (hasBody) {
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = if (collapsed) "Show plan" else "Hide plan",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(chevron),
                    )
                }
            }
            AnimatedVisibility(visible = hasBody && !collapsed) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasNotes) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(p.description, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                    }
                    if (onStartRoutine != null) {
                        androidx.compose.material3.Button(onClick = onStartRoutine, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start routine: ${day.routineName}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** The plan's long-press actions: pick a day to move it to (confirming a replace), or confirm a delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanDialogs(
    date: LocalDate,
    moving: Boolean,
    confirmDelete: Boolean,
    moveTarget: LocalDate?,
    onPicked: (LocalDate) -> Unit,
    onMove: (LocalDate) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (moving) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.utcStartMillis())
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { onPicked(utcDateOfMillis(it)) } ?: onDismiss() }) { Text("Move") }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        ) { DatePicker(state, title = { Text("Move plan to", Modifier.padding(start = 24.dp, top = 16.dp)) }) }
    }
    moveTarget?.let { to ->
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Replace plan?") },
            text = { Text("${formatDay(to)} already has a plan. Moving this one there replaces it.") },
            confirmButton = { TextButton(onClick = { onMove(to) }) { Text("Replace") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete plan?") },
            text = { Text("Removes the plan for ${formatDay(date)}. If it repeats, other days keep it. Exercises already started stay.") },
            confirmButton = { TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        )
    }
}

/** An earlier, finished workout today: its time, and a tap to show or hide its exercises. */
@Composable
private fun FinishedWorkoutCard(number: Int, workout: FinishedWorkout, exercises: Int, open: Boolean, onToggle: () -> Unit) {
    val chevron by animateFloatAsState(if (open) 180f else 0f, label = "workoutChevron")
    Card(
        onClick = onToggle,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth().cardEdge(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Workout $number · finished · $exercises exercise${if (exercises == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatElapsed(workout.elapsedMs),
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (open) "Hide exercises" else "Show exercises",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(chevron),
            )
        }
    }
}

@Composable
private fun StopwatchCard(
    state: StopwatchState,
    /** Null for an earlier day's finished workout: no pause or stop buttons. */
    controller: StopwatchController?,
    number: Int? = null,
    exercises: Int,
    open: Boolean,
    onToggle: () -> Unit,
    /** The check mark: finishes the workout and shows its summary. */
    onFinish: () -> Unit = {},
) {
    val chevron by animateFloatAsState(if (open) 180f else 0f, label = "timerChevron")
    val elapsed by produceState(state.elapsedMs(), state) {
        while (true) {
            value = state.elapsedMs()
            delay(250)
        }
    }
    Card(
        onClick = onToggle,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .cardEdge()
            .background(com.gymapp.ui.theme.accentBrush(MaterialTheme.colorScheme.primaryContainer), CardDefaults.shape),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Timer, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (number != null) "Workout $number" else "Workout") + when {
                        state.stopped -> " · finished"
                        state.paused -> " · paused"
                        else -> ""
                    } + if (!open && exercises > 0) " · $exercises exercise${if (exercises == 1) "" else "s"}" else "",
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    formatElapsed(elapsed),
                    style = MaterialTheme.typography.headlineMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (controller != null) {
                FilledTonalIconButton(onClick = { if (state.running) controller.pause() else controller.resume() }) {
                    Icon(
                        if (state.running) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.running) "Pause stopwatch" else "Resume stopwatch",
                    )
                }
                Spacer(Modifier.width(8.dp))
                // Finishes the workout but keeps its time on screen, and pops up its summary.
                FilledTonalIconButton(onClick = onFinish) {
                    Icon(Icons.Default.Check, contentDescription = if (state.stopped) "Workout summary" else "Finish workout")
                }
            }
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = if (open) "Hide exercises" else "Show exercises",
                modifier = Modifier.padding(start = 4.dp).rotate(chevron),
            )
        }
    }
}

@Composable
private fun FabMenu(open: Boolean, onToggle: () -> Unit, actions: List<FabAction>) {
    val rotation by animateFloatAsState(if (open) 45f else 0f, label = "fab")
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(
            visible = open,
            enter = fadeIn() + slideInVertically { it / 4 },
            exit = fadeOut() + slideOutVertically { it / 4 },
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.forEach { FabItem(it.label, it.icon, it.onClick) }
            }
        }
        FloatingActionButton(onClick = onToggle) {
            Icon(
                Icons.Default.Add,
                contentDescription = if (open) "Close menu" else "Open menu",
                modifier = Modifier.rotate(rotation),
            )
        }
    }
}

/** "Gym" / "Food" / "Pics" tabs centered at the top of the home screen, clear of the Settings button. */
@Composable
private fun HomeTabs(
    tabs: List<HomeTab>,
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    onSettings: () -> Unit,
    /** Shows the door code; null hides the button (Door code is off in Settings). */
    onDoorCode: (() -> Unit)?,
) {
    Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
        if (onDoorCode != null) {
            IconButton(onClick = onDoorCode, modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = "Show door code")
            }
        }
        IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp)) {
            Icon(Icons.Default.Settings, contentDescription = "Settings")
        }
        TabRow(
            selectedTabIndex = tabs.indexOf(selected).coerceAtLeast(0),
            containerColor = Color.Transparent,
            modifier = Modifier.padding(horizontal = 52.dp).widthIn(max = 110.dp * tabs.size).fillMaxWidth(),
        ) {
            tabs.forEach { t ->
                Tab(
                    selected = selected == t,
                    onClick = { onSelect(t) },
                    text = { Text(t.label, style = MaterialTheme.typography.titleMedium) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FabItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 2.dp,
            modifier = Modifier.clickable(onClick = onClick),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        SmallFloatingActionButton(onClick = onClick, modifier = Modifier.padding(end = 4.dp)) {
            Icon(icon, contentDescription = label)
        }
    }
}

/** The set "lifted" under the finger while dragging. */
@Composable
private fun DragOverlay(drag: SetDragState) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() },
    ) {
        val p = drag.payload ?: return@Box
        val density = LocalDensity.current
        val half = with(density) { Offset(80.dp.toPx(), 28.dp.toPx()) }
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 8.dp,
            modifier = Modifier
                .offset { (drag.pointer - origin - half).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }
                .width(160.dp)
                .height(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(p.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}
