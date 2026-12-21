package com.gymapp.timer

import com.gymapp.platform.*
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate

/** Clock stops by itself when nothing is added or logged for this long. */
const val IDLE_STOP_MS = 5 * 60 * 1000L

/**
 * Activity after this long with nothing added or logged (or a manual resume) starts a new workout,
 * below the earlier one on the same day, instead of reopening it.
 */
const val NEW_WORKOUT_GAP_MS = 2 * 60 * 60 * 1000L

/**
 * An earlier workout today that was finished and followed by a new one.
 * It holds the day's exercise entries with ids from [firstEntryId] up to the next workout's.
 */
data class FinishedWorkout(val elapsedMs: Long, val firstEntryId: Long)

/**
 * The workout stopwatch. Times are wall-clock millis so they survive process death.
 * [paused] means the clock isn't running (the pause button); [stopped] means the workout was
 * finished (the check mark, or going idle), so there is no ongoing notification. The time
 * stays on screen either way. Adding an exercise or logging a set picks the clock up again,
 * except over [NEW_WORKOUT_GAP_MS] since the last activity, which starts a new workout. A new
 * day always starts a new one, and the earlier day's workouts are kept in
 * [StopwatchController.history] so they still show on that day's page.
 */
data class StopwatchState(
    val startedAt: Long,
    val accumulatedMs: Long,
    val paused: Boolean,
    val stopped: Boolean = false,
    /** Epoch day the workout belongs to. */
    val day: Long = today().toEpochDay(),
    /** Last time an exercise was added, a set logged or the clock resumed. */
    val lastActivityAt: Long = startedAt,
    /** This workout's exercises are the day's entries with ids from here on (ids only grow). */
    val firstEntryId: Long = 0,
    /** Today's earlier workouts, oldest first. */
    val earlier: List<FinishedWorkout> = emptyList(),
) {
    val running: Boolean get() = !paused && !stopped

    fun elapsedMs(now: Long = nowMillis()): Long =
        accumulatedMs + if (running) (now - startedAt).coerceAtLeast(0) else 0

    /** When the idle rule stops this clock (only meaningful while running). */
    val idleDeadline: Long get() = maxOf(startedAt, lastActivityAt) + IDLE_STOP_MS

    fun frozenAt(at: Long, stop: Boolean) =
        copy(startedAt = at, accumulatedMs = elapsedMs(at), paused = true, stopped = stop)
}

/**
 * Single source of truth for the workout stopwatch. The UI observes [state];
 * The platform mirrors it outside the app (an ongoing notification on Android) while it is not stopped.
 */
class StopwatchController(
    private val timerStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val onNotice: (StopwatchState?) -> Unit,
) {
    private val runningKey = booleanPreferencesKey("running")
    private val startedKey = longPreferencesKey("started_at")
    private val accKey = longPreferencesKey("accumulated")
    private val pausedKey = booleanPreferencesKey("paused")
    private val stoppedKey = booleanPreferencesKey("stopped")
    private val dayKey = longPreferencesKey("day")
    private val activityKey = longPreferencesKey("last_activity")
    private val firstEntryKey = longPreferencesKey("first_entry")
    /** Earlier workouts as "elapsedMs:firstEntryId" pairs joined by ";". */
    private val earlierKey = stringPreferencesKey("earlier")
    /** Earlier days' finished workouts, one day per line: "day|elapsedMs|firstEntryId|earlier". */
    private val historyKey = stringPreferencesKey("history")

    private val _state = MutableStateFlow<StopwatchState?>(null)
    val state: StateFlow<StopwatchState?> = _state.asStateFlow()

    private val _history = MutableStateFlow<Map<Long, StopwatchState>>(emptyMap())
    /** Finished workouts of earlier days, by epoch day, shown (read-only) on those days' pages. */
    val history: StateFlow<Map<Long, StopwatchState>> = _history.asStateFlow()

    private val mutex = Mutex()

    /** True while something (a running cardio timer) should keep the workout from going idle. */
    var keepAlive: suspend () -> Boolean = { false }

    init {
        // Stop the clock once it has been idle for IDLE_STOP_MS.
        scope.launch {
            _state.collectLatest { s ->
                if (s == null || !s.running) return@collectLatest
                delay((s.idleDeadline - nowMillis()).coerceAtLeast(0))
                // A cardio session counts as activity: push the deadline back instead of stopping.
                if (runCatching { keepAlive() }.getOrDefault(false)) {
                    update { cur -> if (cur != null && cur.running) cur.copy(lastActivityAt = nowMillis()) else cur }
                    return@collectLatest
                }
                update { cur ->
                    val idle = cur != null && cur.running && nowMillis() >= cur.idleDeadline
                    if (idle) cur!!.frozenAt(cur.idleDeadline, stop = true) else cur
                }
            }
        }
    }

    /** Restores the stopwatch saved before the process died. */
    fun restore() {
        scope.launch {
            val p = timerStore.data.first()
            _history.value = decodeHistory(p[historyKey].orEmpty())
            if (p[runningKey] != true) return@launch
            val started = p[startedKey] ?: nowMillis()
            var s = StopwatchState(
                startedAt = started,
                accumulatedMs = p[accKey] ?: 0,
                paused = p[pausedKey] ?: false,
                stopped = p[stoppedKey] ?: false,
                day = p[dayKey] ?: today().toEpochDay(),
                lastActivityAt = p[activityKey] ?: started,
                firstEntryId = p[firstEntryKey] ?: 0,
                earlier = decodeEarlier(p[earlierKey].orEmpty()),
            )
            if (s.running && nowMillis() >= s.idleDeadline) {
                s = if (runCatching { keepAlive() }.getOrDefault(false)) s.copy(lastActivityAt = nowMillis())
                else s.frozenAt(s.idleDeadline, stop = true)
            }
            mutex.withLock {
                // A finished workout from an earlier day moves to that day's history.
                val next = if (s.stopped && s.day != today().toEpochDay()) {
                    archive(s, nowMillis())
                    null
                } else s
                _state.value = next
                persist(next)
            }
            syncService()
        }
    }

    fun pause() = update { s -> if (s == null || !s.running) s else s.frozenAt(nowMillis(), stop = false) }

    fun resume() = update { s -> s?.let { resumed(it, nowMillis()) } }

    /** Finishes the workout: the clock stops but its time stays on screen. */
    fun finish() = update { s -> if (s == null || s.stopped) s else s.frozenAt(nowMillis(), stop = true) }

    private fun resumed(s: StopwatchState, now: Long): StopwatchState =
        if (s.running) s.copy(lastActivityAt = now)
        else s.copy(startedAt = now, paused = false, stopped = false, lastActivityAt = now)

    /**
     * An exercise was added or a set logged. On today's page this starts the stopwatch
     * (fresh for a new day), restarts a paused or finished one, and resets the idle countdown.
     * Over [NEW_WORKOUT_GAP_MS] since the last activity, the workout is set aside as finished and a
     * new one starts with the entries from [nextEntryId] on (the first entry just added, or the next id).
     */
    suspend fun onActivity(date: LocalDate, nextEntryId: Long) {
        val today = com.gymapp.platform.today()
        if (date != today) return
        val now = nowMillis()
        mutex.withLock {
            val cur = _state.value
            // The previous day's workouts stay on that day's page.
            if (cur != null && cur.day != today.toEpochDay()) archive(cur, now)
            val next = when {
                cur == null || cur.day != today.toEpochDay() ->
                    StopwatchState(startedAt = now, accumulatedMs = 0, paused = false, day = today.toEpochDay(), lastActivityAt = now)
                // Long enough with nothing logged: the earlier workout is over (its time is frozen
                // where it stopped, which the idle rule has normally done already).
                now - cur.lastActivityAt >= NEW_WORKOUT_GAP_MS -> {
                    val ended = if (cur.running) cur.frozenAt(minOf(now, cur.idleDeadline), stop = true) else cur
                    StopwatchState(
                        startedAt = now, accumulatedMs = 0, paused = false, day = cur.day, lastActivityAt = now,
                        firstEntryId = nextEntryId.coerceAtLeast(cur.firstEntryId),
                        earlier = cur.earlier + FinishedWorkout(ended.elapsedMs(now), cur.firstEntryId),
                    )
                }
                else -> resumed(cur, now)
            }
            _state.value = next
            persist(next)
        }
        syncService()
    }

    /** Saves [s] (an earlier day's workout) as finished in [history]. Call with [mutex] held. */
    private suspend fun archive(s: StopwatchState, now: Long) {
        val done = if (s.stopped) s else s.frozenAt(minOf(now, s.idleDeadline), stop = true)
        _history.value = _history.value + (s.day to done)
        timerStore.edit { it[historyKey] = encodeHistory(_history.value) }
    }

    private fun encodeEarlier(list: List<FinishedWorkout>) =
        list.joinToString(";") { "${it.elapsedMs}:${it.firstEntryId}" }

    private fun decodeEarlier(s: String) = s.split(';').mapNotNull { part ->
        val (ms, id) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        FinishedWorkout(ms.toLongOrNull() ?: return@mapNotNull null, id.toLongOrNull() ?: return@mapNotNull null)
    }

    private fun encodeHistory(h: Map<Long, StopwatchState>) =
        h.values.sortedBy { it.day }.joinToString("\n") {
            "${it.day}|${it.accumulatedMs}|${it.firstEntryId}|${encodeEarlier(it.earlier)}"
        }

    private fun decodeHistory(s: String): Map<Long, StopwatchState> = s.lines().mapNotNull { line ->
        val f = line.split('|').takeIf { it.size == 4 } ?: return@mapNotNull null
        val day = f[0].toLongOrNull() ?: return@mapNotNull null
        day to StopwatchState(
            startedAt = 0, accumulatedMs = f[1].toLongOrNull() ?: return@mapNotNull null,
            paused = true, stopped = true, day = day, lastActivityAt = 0,
            firstEntryId = f[2].toLongOrNull() ?: 0, earlier = decodeEarlier(f[3]),
        )
    }.toMap()

    private fun update(transform: (StopwatchState?) -> StopwatchState?) {
        scope.launch {
            mutex.withLock {
                val next = transform(_state.value)
                _state.value = next
                persist(next)
            }
            syncService()
        }
    }

    private suspend fun persist(s: StopwatchState?) {
        timerStore.edit { p ->
            if (s == null) {
                p[runningKey] = false
                listOf(startedKey, accKey, dayKey, activityKey, firstEntryKey).forEach { p.remove(it) }
                p.remove(earlierKey)
                p.remove(pausedKey)
                p.remove(stoppedKey)
            } else {
                p[runningKey] = true
                p[startedKey] = s.startedAt
                p[accKey] = s.accumulatedMs
                p[pausedKey] = s.paused
                p[stoppedKey] = s.stopped
                p[dayKey] = s.day
                p[activityKey] = s.lastActivityAt
                p[firstEntryKey] = s.firstEntryId
                p[earlierKey] = encodeEarlier(s.earlier)
            }
        }
    }

    private fun syncService() {
        runCatching { onNotice(_state.value) }
    }
}

/** "12:34" or "1:02:03". */
fun formatElapsed(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    fun two(v: Long) = v.toString().padStart(2, '0')
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
}
