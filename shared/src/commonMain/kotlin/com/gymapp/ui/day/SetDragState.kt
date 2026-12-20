package com.gymapp.ui.day

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.layout.LayoutCoordinates

/** Identifies one set on the Day screen. */
data class SetKey(val entryId: Long, val setIndex: Int)

/** What is being dragged. */
sealed interface DragPayload {
    val label: String

    /** A set, dragged onto a set of another exercise to start a superset. */
    data class Set(val key: SetKey, override val label: String) : DragPayload

    /** An exercise being moved within its workout; [group] is that workout's entry ids, in order. */
    data class Entry(val entryId: Long, val group: List<Long>, override val label: String) : DragPayload
}

/** Where a moved exercise would land: just before or just after [targetId]. */
data class MoveTarget(val targetId: Long, val after: Boolean)

/**
 * Shared state for dragging on the Day screen: a set onto another exercise's set (superset), or an
 * exercise up and down the list (after choosing *Move*). Positions are in root coordinates.
 *
 * Once a drag starts, the finger is followed by [trackDrags] on the screen's root rather than by the
 * row that started it, so the drag survives that row scrolling out of view (and being disposed).
 */
@Stable
class SetDragState {
    var payload by mutableStateOf<DragPayload?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    private var pointerId: PointerId? = null

    /** The exercise picked with *Move*, waiting to be dragged; null when none. */
    var armed by mutableStateOf<DragPayload.Entry?>(null)
        private set

    /** Bounds of every visible set row, used as drop targets. */
    val setTargets = mutableStateMapOf<SetKey, Rect>()

    /** Bounds of every visible entry header, used to auto-expand collapsed entries on hover. */
    val entryTargets = mutableStateMapOf<Long, Rect>()

    /** Bounds of every visible exercise card, used when moving an exercise. */
    val cardTargets = mutableStateMapOf<Long, Rect>()

    val active: Boolean get() = payload != null

    /** The set currently under the finger that would accept a drop. */
    val hoverTarget: SetKey? by derivedStateOf {
        val p = payload as? DragPayload.Set ?: return@derivedStateOf null
        setTargets.entries.firstOrNull { (k, r) -> k.entryId != p.key.entryId && r.contains(pointer) }?.key
    }

    /** The entry header currently under the finger (other than the dragged set's own entry). */
    val hoverEntry: Long? by derivedStateOf {
        val p = payload as? DragPayload.Set ?: return@derivedStateOf null
        entryTargets.entries.firstOrNull { (id, r) -> id != p.key.entryId && r.contains(pointer) }?.key
    }

    /** Where the exercise being moved would land, or null when letting go would leave it in place. */
    val moveTarget: MoveTarget? by derivedStateOf {
        val p = payload as? DragPayload.Entry ?: return@derivedStateOf null
        val y = pointer.y
        cardTargets[p.entryId]?.let { if (y >= it.top && y <= it.bottom) return@derivedStateOf null }
        val (id, r) = p.group
            .filter { it != p.entryId }
            .mapNotNull { id -> cardTargets[id]?.let { id to it } }
            .minByOrNull { (_, r) -> if (y < r.top) r.top - y else if (y > r.bottom) y - r.bottom else 0f }
            ?: return@derivedStateOf null
        val after = y > r.center.y
        // Dropping just above the next card or just below the previous one changes nothing.
        val from = p.group.indexOf(p.entryId)
        val to = p.group.indexOf(id)
        if ((after && to == from - 1) || (!after && to == from + 1)) null else MoveTarget(id, after)
    }

    fun start(p: DragPayload, at: Offset, id: PointerId? = null) {
        armed = null
        payload = p
        pointer = at
        pointerId = id
    }

    /** *Move* was chosen for an exercise: the next touch on its card drags it. */
    fun arm(entry: DragPayload.Entry) {
        armed = entry
    }

    fun disarm() {
        armed = null
    }

    /** Ends the drag and returns (source, target) if a set was dropped on a valid set. */
    fun end(): Pair<SetKey, SetKey>? {
        val p = payload as? DragPayload.Set
        val target = hoverTarget
        payload = null
        return if (p != null && target != null) p.key to target else null
    }

    /** Ends an exercise move and returns (moved entry, where it goes) if it would change anything. */
    fun endMove(): Pair<Long, MoveTarget>? {
        val p = payload as? DragPayload.Entry
        val target = moveTarget
        payload = null
        return if (p != null && target != null) p.entryId to target else null
    }

    fun cancel() {
        payload = null
        armed = null
    }

    /**
     * Follows the finger for any drag in progress, wherever it goes on the screen, and starts moving
     * an armed exercise when its card is touched. Runs before the children see the events and
     * consumes them while dragging, so the list and pager don't scroll under the finger.
     * [origin] is this element's position in the root.
     */
    suspend fun PointerInputScope.trackDrags(
        origin: () -> Offset,
        onSetDrop: (SetKey, SetKey) -> Unit,
        onMove: (Long, MoveTarget) -> Unit,
        onPickUp: () -> Unit,
    ) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val armedEntry = armed
                if (payload == null && armedEntry != null) {
                    val down = event.changes.firstOrNull { it.changedToDown() } ?: continue
                    val at = origin() + down.position
                    if (cardTargets[armedEntry.entryId]?.contains(at) == true) {
                        down.consume()
                        onPickUp()
                        start(armedEntry, at, down.id)
                    } else {
                        // Touching anywhere else cancels the move (and the touch carries on as usual).
                        disarm()
                    }
                    continue
                }
                if (payload == null) continue
                val change = event.changes.firstOrNull { it.id == pointerId }
                    ?: event.changes.firstOrNull()
                    ?: continue
                pointerId = change.id
                change.consume()
                if (change.pressed) {
                    pointer = origin() + change.position
                } else {
                    when (payload) {
                        is DragPayload.Set -> end()?.let { (src, dst) -> onSetDrop(src, dst) }
                        is DragPayload.Entry -> endMove()?.let { (id, target) -> onMove(id, target) }
                        null -> Unit
                    }
                }
            }
        }
    }
}

/**
 * Tap → [onTap]. Long-press → [onLongPress] with the press position (in root coordinates) and pointer,
 * which starts a drag; from then on [SetDragState.trackDrags] follows the finger.
 * Lets a parent list scroll normally when the finger moves before the long-press fires.
 */
suspend fun PointerInputScope.detectTapOrLongPress(
    coordinates: () -> LayoutCoordinates?,
    onTap: () -> Unit,
    onLongPress: (Offset, PointerId) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var cancelled = false
        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            waitForUpOrCancellation().also { if (it == null) cancelled = true }
        }
        when {
            up != null -> {
                up.consume()
                onTap()
            }
            cancelled -> Unit
            else -> {
                val coords = coordinates()
                val root = coords?.takeIf { it.isAttached }?.localToRoot(down.position) ?: down.position
                onLongPress(root, down.id)
                // awaitEachGesture waits for the finger to lift before the next gesture.
            }
        }
    }
}
