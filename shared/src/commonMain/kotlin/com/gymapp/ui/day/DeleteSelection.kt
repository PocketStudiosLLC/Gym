package com.gymapp.ui.day

import com.gymapp.data.WorkoutSet

/**
 * Exercises and sets picked for deleting together. Started from an exercise's "Delete" option;
 * while it's active, tapping an exercise or a set adds or removes it.
 */
data class DeleteSelection(
    val entries: Set<Long> = emptySet(),
    /** Keyed by set id. */
    val sets: Map<Long, WorkoutSet> = emptyMap(),
) {
    fun toggleEntry(id: Long) = copy(entries = if (id in entries) entries - id else entries + id)

    fun toggleSet(set: WorkoutSet) = copy(sets = if (set.id in sets) sets - set.id else sets + (set.id to set))

    /** Sets that would be deleted on their own (not already covered by a selected exercise). */
    val looseSets: List<WorkoutSet> get() = sets.values.filter { it.entryId !in entries }

    val isEmpty: Boolean get() = entries.isEmpty() && looseSets.isEmpty()

    fun label(): String {
        val parts = buildList {
            if (entries.isNotEmpty()) add("${entries.size} exercise${if (entries.size == 1) "" else "s"}")
            val n = looseSets.size
            if (n > 0) add("$n set${if (n == 1) "" else "s"}")
        }
        return if (parts.isEmpty()) "None selected" else parts.joinToString(", ")
    }
}
