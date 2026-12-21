package com.gymapp.ui.day

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gymapp.LocalAppContainer
import com.gymapp.data.DistanceUnit
import com.gymapp.data.ExerciseEntry
import com.gymapp.data.Totals
import com.gymapp.data.WorkoutSummary
import com.gymapp.data.cardioElapsed
import com.gymapp.data.cardioRunning
import com.gymapp.data.CARDIO_NAME
import com.gymapp.data.CardioType
import com.gymapp.data.cardioHasDistance
import com.gymapp.data.cardioKind
import com.gymapp.data.cardioLabel
import com.gymapp.data.distanceUnitOr
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.draw.clip
import com.gymapp.platform.fixed
import com.gymapp.platform.groupedInt
import com.gymapp.platform.nowMillis
import com.gymapp.platform.numberKeyboard
import com.gymapp.platform.roundHalfUp
import com.gymapp.timer.formatElapsed
import com.gymapp.ui.common.formatVolume
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.TrophyIcon
import androidx.compose.foundation.layout.height
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** "3.1" — up to two decimals, no trailing zeros. */
fun formatDistance(v: Double): String = fixed(v, 2).trimEnd('0').trimEnd('.')

/** The distance setting, read once per card. */
@Composable
fun rememberDistanceUnit(): DistanceUnit {
    val app = LocalAppContainer.current
    val unit by remember { app.settings.settings.map { it.distanceUnit } }
        .collectAsState(initial = app.startupSettings.distanceUnit)
    return unit
}

/** The cardio session's time, ticking while it runs. */
@Composable
fun cardioElapsedState(entry: ExerciseEntry): Long {
    val elapsed by produceState(entry.cardioElapsed(nowMillis()), entry) {
        while (true) {
            value = entry.cardioElapsed(nowMillis())
            if (!entry.cardioRunning) break
            delay(250)
        }
    }
    return elapsed
}

/**
 * The cardio card's body: the session timer with play/pause and a check mark to finish it
 * (the same buttons as the workout timer), and the distance box.
 */
@Composable
fun CardioBody(
    entry: ExerciseEntry,
    onPlayPause: () -> Unit,
    onFinish: () -> Unit,
    onDistance: (km: Double?) -> Unit,
    /** Tapping the unit switches this session to the next one (mi → km → ft). */
    onUnit: (DistanceUnit) -> Unit,
) {
    val unit = entry.distanceUnitOr(rememberDistanceUnit())
    val elapsed = cardioElapsedState(entry)
    val running = entry.cardioRunning
    val focus = LocalFocusManager.current
    // Re-read when the unit changes so the box shows the stored distance in the new unit.
    var text by rememberSaveable(entry.id, unit) {
        mutableStateOf(entry.distanceKm?.let { formatDistance(it / unit.kmPerUnit) }.orEmpty())
    }
    // Saves a moment after typing stops.
    LaunchedEffect(text) {
        val v = text.replace(',', '.')
        val parsed = if (v.isEmpty()) null else v.toDoubleOrNull()?.takeIf { it >= 0 } ?: return@LaunchedEffect
        delay(400)
        onDistance(parsed?.let { it * unit.kmPerUnit })
    }

    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    running -> "Timer"
                    entry.cardioDone -> "Done"
                    else -> "Paused"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatElapsed(elapsed),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (entry.cardioHasDistance) OutlinedTextField(
            value = text,
            onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() || it == '.' || it == ',' }) text = v },
            label = { Text("Dist", maxLines = 1) },
            trailingIcon = {
                Text(
                    unit.short,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClickLabel = "Switch to ${unit.next.label.lowercase()}") { onUnit(unit.next) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            },
            singleLine = true,
            keyboardOptions = numberKeyboard(KeyboardType.Decimal, ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier.width(132.dp),
        )
        FilledTonalIconButton(onClick = onPlayPause) {
            Icon(
                if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (running) "Pause cardio" else "Start cardio",
            )
        }
        FilledTonalIconButton(onClick = onFinish, enabled = !entry.cardioDone) {
            Icon(Icons.Default.Check, contentDescription = "Finish cardio")
        }
    }
}

/**
 * The cardio card's title: the kind of cardio, which opens a menu to change it
 * (Stretching first; plain Cardio last to go back).
 */
@Composable
fun CardioTitle(entry: ExerciseEntry, enabled: Boolean, onPick: (CardioType?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable(enabled = enabled, onClickLabel = "Change cardio type") { open = true },
        ) {
            Text(
                entry.cardioLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (enabled) Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (CardioType.entries + listOf(null)).forEach { type ->
                val selected = entry.cardioKind == type
                DropdownMenuItem(
                    text = { Text(type?.label ?: CARDIO_NAME, fontWeight = if (selected) FontWeight.Bold else null) },
                    trailingIcon = if (selected) ({ Icon(Icons.Default.Check, null) }) else null,
                    onClick = { open = false; if (!selected) onPick(type) },
                )
            }
        }
    }
}

/** Collapsed-card line for a cardio session: "12:34 · 3.1 mi". */
fun cardioSummary(entry: ExerciseEntry, elapsedMs: Long, default: DistanceUnit): String {
    val unit = entry.distanceUnitOr(default)
    return formatElapsed(elapsedMs) +
        (entry.distanceKm?.takeIf { entry.cardioHasDistance }?.let { " · ${formatDistance(it / unit.kmPerUnit)} ${unit.short}" } ?: "")
}

/** The pop-up after finishing a workout: confetti behind a card of the workout's totals. */
@Composable
fun WorkoutFinishedDialog(summary: WorkoutSummary, onDismiss: () -> Unit) {
    val unit = rememberDistanceUnit()
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Confetti(Modifier.fillMaxSize())
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 420.dp)
                    .heightIn(max = 620.dp)
                    .scale(pop.value)
                    // Taps on the card don't close it.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            TrophyIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Workout finished!",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            formatElapsed(summary.elapsedMs),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    // Each total, with how it compares to last time underneath.
                    val before = summary.before
                    val now = summary.compareNow
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("${formatVolume(summary.total.volumeLb)} lb", "lifted", before?.let { change(now.volumeLb, it.volumeLb) })
                        Stat(groupedInt(summary.total.sets), if (summary.total.sets == 1) "set" else "sets", before?.let { change(now.sets.toDouble(), it.sets.toDouble()) })
                        Stat(groupedInt(summary.total.reps), if (summary.total.reps == 1) "rep" else "reps", before?.let { change(now.reps.toDouble(), it.reps.toDouble()) })
                    }
                    summary.compareLabel?.takeIf { before != null }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    summary.cardio.forEach { c ->
                        Text(
                            "${c.label}: ${formatElapsed(c.ms)}" +
                                (c.km?.let { km ->
                                    val u = c.unit?.let { n -> runCatching { DistanceUnit.valueOf(n) }.getOrNull() } ?: unit
                                    " · ${formatDistance(km / u.kmPerUnit)} ${u.short}"
                                } ?: ""),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (summary.total.sets == 0 && summary.cardio.isEmpty()) {
                        Text(
                            "No sets logged in this workout.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, change: Change?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (change != null) {
            Text(
                change.text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    change.up -> Color(0xFF4ADE80)
                    change.down -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

/** A total's change since last time, as a percent ("+12%", "−5%", "same"). */
private class Change(val text: String, val up: Boolean, val down: Boolean)

private fun change(now: Double, before: Double): Change {
    val d = now - before
    if (before <= 0) return Change(if (d > 0) "new" else "same", up = d > 0, down = false)
    val pct = roundHalfUp(kotlin.math.abs(d) / before * 100)
    return when {
        pct == 0L -> Change("same", up = false, down = false)
        d > 0 -> Change("+$pct%", up = true, down = false)
        else -> Change("−$pct%", up = false, down = true)
    }
}

private class Piece(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var angle: Float, val spin: Float, val color: Color, val w: Float, val h: Float,
)

/** Two bursts of confetti from the lower corners that drift down behind the pop-up. */
@Composable
private fun Confetti(modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val colors = remember(accent) {
        listOf(accent, Color(0xFFF87171), Color(0xFF4ADE80), Color(0xFF60A5FA), Color(0xFFFACC15), Color(0xFFF472B6))
    }
    var pieces by remember { mutableStateOf<List<Piece>>(emptyList()) }
    var frame by remember { mutableStateOf(0L) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(area) {
        if (area == IntSize.Zero) return@LaunchedEffect
        val size = Size(area.width.toFloat(), area.height.toFloat())
        val rnd = Random(nowMillis())
        val unit = size.minDimension
        pieces = List(140) { i ->
            val left = i % 2 == 0
            // Up and inward, at 55–85° from the floor.
            val a = (55 + rnd.nextFloat() * 30) * PI.toFloat() / 180f
            val speed = unit * (1.1f + rnd.nextFloat() * 0.9f)
            Piece(
                x = if (left) 0f else size.width, y = size.height * 0.85f,
                vx = cos(a) * speed * if (left) 1 else -1, vy = -sin(a) * speed,
                angle = rnd.nextFloat() * 360f, spin = (rnd.nextFloat() - 0.5f) * 720f,
                color = colors[rnd.nextInt(colors.size)],
                w = unit * (0.014f + rnd.nextFloat() * 0.012f), h = unit * (0.008f + rnd.nextFloat() * 0.008f),
            )
        }
        val gravity = unit * 1.6f
        var last = withFrameNanos { it }
        val start = last
        // Runs about 4 seconds, until everything has fallen off the bottom.
        while (last - start < 4_500_000_000L) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceAtMost(0.05f)
            last = now
            pieces.forEach { p ->
                p.vy += gravity * dt
                p.vx *= (1f - 0.9f * dt)
                p.vy = p.vy.coerceAtMost(unit * 0.45f) // flutter down instead of dropping
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.angle += p.spin * dt
            }
            frame = now
        }
        pieces = emptyList()
    }
    Canvas(modifier.onSizeChanged { if (area == IntSize.Zero) area = it }) {
        frame // redraw every frame
        pieces.forEach { p ->
            rotate(p.angle, pivot = Offset(p.x, p.y)) {
                drawRect(p.color, topLeft = Offset(p.x - p.w / 2, p.y - p.h / 2), size = Size(p.w, p.h))
            }
        }
    }
}
