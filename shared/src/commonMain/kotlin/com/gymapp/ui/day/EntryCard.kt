package com.gymapp.ui.day

import com.gymapp.ui.theme.cardEdge

import com.gymapp.platform.numberKeyboard
import com.gymapp.platform.numberImeOptions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gymapp.data.DayEntry
import com.gymapp.data.WorkoutSet
import com.gymapp.data.isCardio
import com.gymapp.ui.common.ExerciseThumb
import com.gymapp.ui.common.MuscleChips
import com.gymapp.ui.common.formatWeight
import com.gymapp.ui.common.TrophyIcon
import com.gymapp.ui.theme.supersetColor

data class EntryActions(
    val onToggle: () -> Unit,
    /** Logs one set with the given weight (lb) and reps. */
    val onAddSet: (weightLb: Double, reps: Int) -> Unit,
    val onEditSet: (WorkoutSet) -> Unit,
    val onEditExercise: () -> Unit,
    /** Picks the exercise up so it can be dragged up or down its workout; null when it's the only one. */
    val onMove: (() -> Unit)?,
    val onRemoveFromSuperset: () -> Unit,
    /** Ends the entry's superset at this set: later sets are straight sets. */
    val onEndSuperset: (WorkoutSet) -> Unit,
    /** "Delete" from the menu: starts picking exercises and sets to delete, with this one picked. */
    val onStartDelete: () -> Unit,
    val onToggleSelectEntry: () -> Unit,
    val onToggleSelectSet: (WorkoutSet) -> Unit,
    /** Cardio only: play/pause and finish the session's timer, and save its distance (km). */
    val onCardioPlayPause: () -> Unit = {},
    val onCardioFinish: () -> Unit = {},
    val onCardioDistance: (Double?) -> Unit = {},
    val onCardioType: (com.gymapp.data.CardioType?) -> Unit = {},
    val onCardioUnit: (com.gymapp.data.DistanceUnit) -> Unit = {},
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryCard(
    item: DayEntry,
    topSetIds: Set<Long>,
    /** True when this entry's weight box should take focus (superset jump). */
    requestFocus: Boolean,
    onFocusHandled: () -> Unit,
    expanded: Boolean,
    drag: SetDragState,
    /** Non-null while picking things to delete. */
    selection: DeleteSelection?,
    actions: EntryActions,
) {
    val selecting = selection != null
    val cardio = item.entry.isCardio
    val entrySelected = selection != null && item.entry.id in selection.entries
    val ss = item.superset
    val ssColor = ss?.let { supersetColor(it.colorIndex) }
    var menuOpen by remember { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val hoverHeader = drag.active && drag.hoverEntry == item.entry.id && !expanded
    val moving = (drag.payload as? DragPayload.Entry)?.entryId == item.entry.id
    val armed = drag.armed?.entryId == item.entry.id
    // While moving an exercise, a line shows where it will land.
    val dropLine = drag.moveTarget?.takeIf { it.targetId == item.entry.id }
    val lineColor = MaterialTheme.colorScheme.primary

    DisposableEffect(item.entry.id) {
        onDispose {
            drag.entryTargets.remove(item.entry.id)
            drag.cardTargets.remove(item.entry.id)
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { drag.cardTargets[item.entry.id] = it.boundsInRoot() }
            .drawWithContent {
                drawContent()
                if (dropLine != null) {
                    // In the 10 dp gap above or below the card.
                    val h = 3.dp.toPx()
                    val y = if (dropLine.after) size.height + 5.dp.toPx() - h / 2 else -5.dp.toPx() - h / 2
                    drawRoundRect(lineColor, topLeft = Offset(0f, y), size = Size(size.width, h), cornerRadius = CornerRadius(h / 2))
                }
            }
            .alpha(if (moving) 0.4f else 1f)
            .cardEdge()
            .then(
                when {
                    entrySelected -> Modifier.border(2.dp, MaterialTheme.colorScheme.error, CardDefaults.shape)
                    hoverHeader || armed || moving -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CardDefaults.shape)
                    else -> Modifier
                },
            ),
    ) {
        // Superset color bar down the whole left edge of the card.
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind { if (ssColor != null) drawRect(ssColor, size = Size(6.dp.toPx(), size.height)) }
                .padding(start = if (ssColor != null) 6.dp else 0.dp),
        ) {
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { drag.entryTargets[item.entry.id] = it.boundsInRoot() }
                            .combinedClickable(
                                onClick = if (selecting) actions.onToggleSelectEntry else actions.onToggle,
                                onClickLabel = if (selecting) (if (entrySelected) "Unselect" else "Select") else null,
                                onLongClick = if (selecting) null else ({ menuOpen = true }),
                                onLongClickLabel = "Entry options",
                            )
                            .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selecting) {
                            SelectMark(entrySelected)
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (cardio) CardioTitle(item.entry, enabled = !selecting, onPick = actions.onCardioType)
                            else Text(
                                item.exercise.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            MuscleChips(item.muscleGroups)
                            Text(
                                if (cardio) cardioSummary(item.entry, cardioElapsedState(item.entry), rememberDistanceUnit()) else summary(item),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            // One line per superset, each in its own color.
                            item.supersets.forEach { info ->
                                val color = supersetColor(info.colorIndex)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Link, null, tint = color, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "Superset with ${info.partnerNames.joinToString(", ")}" +
                                            if (info.endSetIndex != null) " · ended" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (armed) {
                                Text(
                                    "Drag to move · tap elsewhere to cancel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                // While selecting, the header tap picks the exercise, so the chevron opens it.
                                .then(if (selecting) Modifier.clip(CircleShape).clickable(onClick = actions.onToggle) else Modifier)
                                .padding(4.dp)
                                .rotate(chevron),
                        )
                        Spacer(Modifier.width(8.dp))
                        ExerciseThumb(item.exercise.name, item.exercise.photoPath)
                    }
                    EntryMenu(
                        open = menuOpen,
                        inSuperset = ss != null,
                        actions = actions,
                        onClose = { menuOpen = false },
                    )
                }

                AnimatedVisibility(visible = expanded && cardio) {
                    Column(Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(bottom = 8.dp))
                        CardioBody(
                            entry = item.entry,
                            onPlayPause = actions.onCardioPlayPause,
                            onFinish = actions.onCardioFinish,
                            onDistance = actions.onCardioDistance,
                            onUnit = actions.onCardioUnit,
                        )
                    }
                }
                AnimatedVisibility(visible = expanded && !cardio) {
                    Column(Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        item.sets.forEach { set ->
                            val setSs = item.supersetFor(set.setIndex)
                            SetRow(
                                entryName = item.exercise.name,
                                set = set,
                                isTop = set.id in topSetIds,
                                inSuperset = setSs != null,
                                ssColor = setSs?.let { supersetColor(it.colorIndex) },
                                drag = drag,
                                selecting = selecting,
                                selected = entrySelected || (selection != null && set.id in selection.sets),
                                onTap = { if (selecting) actions.onToggleSelectSet(set) else actions.onEditSet(set) },
                                // Already the superset's last set: nothing to end.
                                onEndSuperset = if (setSs != null && setSs.endSetIndex != set.setIndex) {
                                    { actions.onEndSuperset(set) }
                                } else null,
                            )
                        }
                        if (!selecting) QuickAddSet(
                            entryId = item.entry.id,
                            lastSet = item.sets.lastOrNull(),
                            requestFocus = requestFocus,
                            onFocusHandled = onFocusHandled,
                            onAdd = actions.onAddSet,
                        )
                    }
                }
            }
    }
}

/**
 * Weight and reps boxes beside the Add Set button. The values stay after adding,
 * so the same set can be logged several times with repeated taps.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun QuickAddSet(
    entryId: Long,
    lastSet: WorkoutSet?,
    requestFocus: Boolean,
    onFocusHandled: () -> Unit,
    onAdd: (Double, Int) -> Unit,
) {
    var weight by rememberSaveable(entryId) { mutableStateOf(lastSet?.let { formatWeight(it.weightLb) }.orEmpty()) }
    var reps by rememberSaveable(entryId) { mutableStateOf(lastSet?.reps?.toString().orEmpty()) }
    val w = weight.replace(',', '.').toDoubleOrNull()
    val r = reps.toIntOrNull()
    val valid = w != null && w >= 0 && r != null && r > 0
    val focus = LocalFocusManager.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime
    val weightFocus = remember { FocusRequester() }

    // Jumped to from a superset partner: put the cursor in the weight box and show the row.
    LaunchedEffect(requestFocus) {
        if (!requestFocus) return@LaunchedEffect
        delay(50) // let the field attach before focusing
        runCatching { weightFocus.requestFocus() }
        onFocusHandled()
        delay(350) // the card's expand animation
        bringIntoView.bringIntoView()
    }

    // While typing, keep the whole row (both boxes and the button) sitting just above the keyboard.
    // Re-run as the keyboard animates in, since the list only shrinks once it's showing.
    LaunchedEffect(focused) {
        if (!focused) return@LaunchedEffect
        snapshotFlow { imeBottom.getBottom(density) }.collect { bringIntoView.bringIntoView() }
    }

    // Adding a set inserts its row above this one, pushing the boxes down — often under the keyboard.
    // Once the new row is laid out, scroll back so the row being typed in sits just above the keyboard.
    LaunchedEffect(lastSet?.id) {
        if (!focused) return@LaunchedEffect
        withFrameNanos { }
        bringIntoView.bringIntoView()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .onFocusChanged { focused = it.hasFocus }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = weight,
            onValueChange = { v -> if (v.length <= 7 && v.all { it.isDigit() || it == '.' || it == ',' }) weight = v },
            label = { Text("lb") },
            singleLine = true,
            keyboardOptions = numberKeyboard(KeyboardType.Decimal, ImeAction.Next),
            modifier = Modifier.weight(1f).focusRequester(weightFocus),
        )
        OutlinedTextField(
            value = reps,
            onValueChange = { v -> if (v.length <= 4 && v.all(Char::isDigit)) reps = v },
            label = { Text("Reps") },
            singleLine = true,
            keyboardOptions = numberKeyboard(KeyboardType.Number, ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = { onAdd(w!!, r!!) },
            enabled = valid,
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.height(56.dp).padding(top = 8.dp),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Add Set")
        }
    }
}

private fun summary(item: DayEntry): String {
    if (item.sets.isEmpty()) return "No sets yet"
    val top = item.sets.maxWith(compareBy<WorkoutSet> { it.weightLb }.thenBy { it.reps })
    val n = item.sets.size
    return "$n set${if (n == 1) "" else "s"} · top ${formatWeight(top.weightLb)} lb × ${top.reps}"
}

@Composable
private fun EntryMenu(open: Boolean, inSuperset: Boolean, actions: EntryActions, onClose: () -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = onClose) {
        DropdownMenuItem(
            text = { Text("Edit exercise") },
            leadingIcon = { Icon(Icons.Default.Edit, null) },
            onClick = { onClose(); actions.onEditExercise() },
        )
        actions.onMove?.let { move ->
            DropdownMenuItem(
                text = { Text("Move") },
                leadingIcon = { Icon(Icons.Default.SwapVert, null) },
                onClick = { onClose(); move() },
            )
        }
        if (inSuperset) {
            DropdownMenuItem(
                text = { Text("Remove from superset") },
                leadingIcon = { Icon(Icons.Default.LinkOff, null) },
                onClick = { onClose(); actions.onRemoveFromSuperset() },
            )
        }
        DropdownMenuItem(
            text = { Text("Delete…", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onClose(); actions.onStartDelete() },
        )
    }
}

@Composable
private fun SetRow(
    entryName: String,
    set: WorkoutSet,
    isTop: Boolean,
    inSuperset: Boolean,
    ssColor: Color?,
    drag: SetDragState,
    selecting: Boolean,
    selected: Boolean,
    onTap: () -> Unit,
    /** Offered by tapping the set's SS badge; null = the badge does nothing. */
    onEndSuperset: (() -> Unit)?,
) {
    val key = SetKey(set.entryId, set.setIndex)
    var menuOpen by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val tap by rememberUpdatedState(onTap)
    val label = "$entryName · Set ${set.setIndex}"
    val isTarget = drag.hoverTarget == key
    val isSource = (drag.payload as? DragPayload.Set)?.key == key

    DisposableEffect(key) { onDispose { drag.setTargets.remove(key) } }

    val tint = when {
        selected -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
        isTarget -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
        inSuperset && ssColor != null -> ssColor.copy(alpha = 0.12f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .alpha(if (isSource) 0.4f else 1f)
            .background(tint)
            .onGloballyPositioned {
                coords = it
                drag.setTargets[key] = it.boundsInRoot()
            }
            .pointerInput(key, selecting) {
                // No dragging into supersets while picking sets to delete.
                if (selecting) {
                    detectTapGestures(onTap = { tap() })
                    return@pointerInput
                }
                // The drag itself is followed (and dropped) by SetDragState.trackDrags on the screen root.
                detectTapOrLongPress(
                    coordinates = { coords },
                    onTap = { tap() },
                    onLongPress = { at, id ->
                        // Already dragging (e.g. this set's exercise is being moved): leave that alone.
                        if (drag.active) return@detectTapOrLongPress
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        drag.start(DragPayload.Set(key, label), at, id)
                    },
                )
            }
            .semantics {
                contentDescription = "Set ${set.setIndex}, ${formatWeight(set.weightLb)} pounds, ${set.reps} reps" +
                    (if (isTop) ", heaviest ever" else "") +
                    (if (selecting) (if (selected) ", selected" else ", not selected") else "")
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (inSuperset && ssColor != null) ssColor else Color.Transparent),
        )
        Text(
            "Set ${set.setIndex}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 12.dp).width(64.dp),
        )
        Text(
            "${formatWeight(set.weightLb)} lb",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(96.dp),
        )
        Text("× ${set.reps}", style = MaterialTheme.typography.titleMedium)
        if (isTop) {
            Spacer(Modifier.width(8.dp))
            Icon(
                TrophyIcon,
                contentDescription = null,
                tint = if (inSuperset && ssColor != null) ssColor else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        if (inSuperset && ssColor != null) {
            // Tap the badge to end the superset at this set.
            Box(
                Modifier
                    .fillMaxHeight()
                    .then(
                        if (onEndSuperset != null && !selecting) {
                            Modifier.clickable(onClickLabel = "Superset options") { menuOpen = true }
                        } else Modifier,
                    )
                    .padding(start = 8.dp, end = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .background(ssColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text("SS", style = MaterialTheme.typography.labelSmall, color = ssColor, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = menuOpen && onEndSuperset != null, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("End superset here") },
                        leadingIcon = { Icon(Icons.Default.LinkOff, null) },
                        onClick = { menuOpen = false; onEndSuperset?.invoke() },
                    )
                }
            }
        }
        if (selecting) {
            SelectMark(selected, Modifier.padding(end = 12.dp))
        }
    }
}

@Composable
private fun SelectMark(selected: Boolean, modifier: Modifier = Modifier) {
    Icon(
        if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
        contentDescription = null,
        tint = if (selected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(22.dp),
    )
}
