package com.gymapp.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID

const val SUPERSET_COLOR_COUNT = 6

data class SupersetInfo(
    val groupId: Long,
    val colorIndex: Int,
    val startSetIndex: Int,
    val partnerNames: List<String>,
    /** Last set in the superset once it was ended, or null while it's still going. */
    val endSetIndex: Int? = null,
) {
    fun covers(setIndex: Int) = setIndex >= startSetIndex && (endSetIndex == null || setIndex <= endSetIndex)
}

data class DayEntry(
    val entry: ExerciseEntry,
    val exercise: Exercise,
    val muscleGroups: List<MuscleGroup>,
    val sets: List<WorkoutSet>,
    /**
     * Every superset this exercise is in, earliest first. Each covers its own run of sets: once one
     * is ended, later sets can start another (in a different color).
     */
    val supersets: List<SupersetInfo>,
) {
    /** The latest superset (the one shown on the card header), or null when there are none. */
    val superset: SupersetInfo? get() = supersets.lastOrNull()

    fun supersetFor(setIndex: Int): SupersetInfo? = supersets.firstOrNull { it.covers(setIndex) }

    fun isInSuperset(set: WorkoutSet): Boolean = supersetFor(set.setIndex) != null
}

/** One exercise in a routine; consecutive items with the same non-null [supersetGroup] form a superset. */
data class RoutineItem(val exercise: Exercise, val supersetGroup: Int?)

data class RoutineWithExercises(val routine: Routine, val items: List<RoutineItem>) {
    val exercises: List<Exercise> get() = items.map { it.exercise }
}

/**
 * Makes superset markers consistent: each run of consecutive equal non-null values gets its own
 * number (0, 1, 2…), and a "superset" of one exercise is cleared.
 */
fun normalizeSupersets(groups: List<Int?>): List<Int?> {
    val out = MutableList<Int?>(groups.size) { null }
    var next = 0
    var i = 0
    while (i < groups.size) {
        val g = groups[i]
        var j = i + 1
        if (g != null) while (j < groups.size && groups[j] == g) j++
        if (g != null && j - i >= 2) {
            for (k in i until j) out[k] = next
            next++
        }
        i = j
    }
    return out
}

data class LibraryExercise(
    val exercise: Exercise,
    val muscleGroups: List<MuscleGroup>,
    val lastUsed: LocalDate?,
)

/** Superset state of one day, captured so a change can be undone. */
data class SupersetSnapshot(
    val date: LocalDate,
    val groups: List<SupersetGroup>,
    val members: List<SupersetMember>,
)

/** What is needed to undo a set deletion. */
data class DeletedSet(val set: WorkoutSet, val supersets: SupersetSnapshot)

class GymRepository(
    private val db: GymDatabase,
    /** Called after an exercise is added or a set is logged, with the day it happened on. */
    /** An exercise was added or a set logged; gets the first new entry id (or the next id after a set). */
    private val onActivity: suspend (LocalDate, Long) -> Unit,
) {
    private val dao = db.dao()

    // ------------------------------------------------------------------ reads

    fun observeDay(date: LocalDate): Flow<List<DayEntry>> {
        val base = combine(
            dao.observeEntries(date),
            dao.observeExercises(),
            dao.observeMuscleGroups(),
            dao.observeSetsForDate(date),
        ) { entries, exercises, mgs, sets -> Base(entries, exercises, mgs, sets) }

        return combine(base, dao.observeGroups(date), dao.observeMembers(date)) { b, groups, members ->
            val exById = b.exercises.associateBy { it.id }
            val mgByEx = b.muscleGroups.groupBy({ it.exerciseId }, { it.muscleGroup })
            val setsByEntry = b.sets.groupBy { it.entryId }
            val membersByEntry = members.groupBy { it.entryId }
            val groupById = groups.associateBy { it.id }
            val entryById = b.entries.associateBy { it.id }

            b.entries.mapNotNull { entry ->
                val ex = exById[entry.exerciseId] ?: return@mapNotNull null
                val infos = membersByEntry[entry.id].orEmpty().mapNotNull { m ->
                    val group = groupById[m.groupId] ?: return@mapNotNull null
                    val partners = members
                        .filter { it.groupId == m.groupId && it.entryId != entry.id }
                        .mapNotNull { p -> entryById[p.entryId]?.let { exById[it.exerciseId]?.name } }
                    SupersetInfo(group.id, group.colorIndex, m.startSetIndex, partners, m.endSetIndex)
                }.sortedBy { it.startSetIndex }
                DayEntry(
                    entry = entry,
                    exercise = ex,
                    muscleGroups = sortGroups(mgByEx[ex.id].orEmpty()),
                    sets = setsByEntry[entry.id].orEmpty().sortedBy { it.setIndex },
                    supersets = infos,
                )
            }
        }
    }

    private data class Base(
        val entries: List<ExerciseEntry>,
        val exercises: List<Exercise>,
        val muscleGroups: List<ExerciseMuscleGroup>,
        val sets: List<WorkoutSet>,
    )

    fun observeLibrary(): Flow<List<LibraryExercise>> =
        combine(dao.observeExercises(), dao.observeMuscleGroups(), dao.observeLastUsed()) { ex, mgs, last ->
            val mgByEx = mgs.groupBy({ it.exerciseId }, { it.muscleGroup })
            val lastByEx = last.associate { it.exerciseId to it.lastDate }
            ex.filter { !it.archived }
                .map { LibraryExercise(it, sortGroups(mgByEx[it.id].orEmpty()), lastByEx[it.id]) }
                .sortedWith(
                    compareByDescending<LibraryExercise> { it.lastUsed ?: LocalDate.MIN }
                        .thenBy { it.exercise.name.lowercase() },
                )
        }

    /** Ids of each exercise's star set: the first set to reach its all-time heaviest weight. */
    fun observeTopSetIds(): Flow<Set<Long>> = dao.observeTopSets().map { rows ->
        rows.distinctBy { it.exerciseId }.map { it.setId }.toSet()
    }

    fun observeFacts(from: LocalDate, to: LocalDate): Flow<List<SetFact>> = dao.observeFacts(from, to)

    fun observeMuscleGroupMap(): Flow<Map<Long, List<MuscleGroup>>> =
        combine(dao.observeMuscleGroups(), dao.observeExercises()) { mgs, _ ->
            mgs.groupBy({ it.exerciseId }, { it.muscleGroup })
        }

    fun observeRoutines(): Flow<List<RoutineWithExercises>> =
        combine(dao.observeRoutines(), dao.observeRoutineExercises(), dao.observeExercises()) { routines, rows, exercises ->
            val exById = exercises.associateBy { it.id }
            val byRoutine = rows.groupBy { it.routineId }
            routines.map { r ->
                RoutineWithExercises(r, toItems(byRoutine[r.id].orEmpty().sortedBy { it.position }, exById))
            }
        }

    suspend fun routineWithExercises(id: Long): RoutineWithExercises? {
        val r = dao.routine(id) ?: return null
        val exById = dao.allExercises().associateBy { it.id }
        return RoutineWithExercises(r, toItems(dao.routineExercises(id), exById))
    }

    private fun toItems(rows: List<RoutineExercise>, exById: Map<Long, Exercise>): List<RoutineItem> {
        val kept = rows.mapNotNull { row -> exById[row.exerciseId]?.let { it to row.supersetGroup } }
        val groups = normalizeSupersets(kept.map { it.second })
        return kept.mapIndexed { i, (ex, _) -> RoutineItem(ex, groups[i]) }
    }

    /**
     * Creates ([id] null) or replaces a routine with [exerciseIds] in order; [supersetGroups]
     * (same length, or empty for none) marks which consecutive exercises are supersets. Returns its id.
     */
    suspend fun saveRoutine(
        id: Long?,
        name: String,
        exerciseIds: List<Long>,
        supersetGroups: List<Int?> = emptyList(),
    ): Long = db.withTransaction {
        val routineId = if (id == null) {
            dao.insertRoutine(Routine(uuid = UUID.randomUUID().toString(), name = name.trim(), createdAt = System.currentTimeMillis()))
        } else {
            val r = dao.routine(id) ?: return@withTransaction id
            dao.updateRoutine(r.copy(name = name.trim()))
            dao.clearRoutineExercises(id)
            id
        }
        val groups = normalizeSupersets(exerciseIds.indices.map { supersetGroups.getOrNull(it) })
        dao.insertRoutineExercises(exerciseIds.mapIndexed { i, ex -> RoutineExercise(routineId, i, ex, groups[i]) })
        routineId
    }

    suspend fun deleteRoutine(id: Long) = dao.deleteRoutine(id)

    /**
     * Adds every exercise of the routine to [date], in the routine's order, and links the
     * routine's supersets (from the first set on). Returns the new entry ids.
     */
    suspend fun startRoutine(date: LocalDate, routineId: Long): List<Long> = db.withTransaction {
        val rows = dao.routineExercises(routineId)
        val run = UUID.randomUUID().toString()
        val name = dao.routine(routineId)?.name
        val groups = normalizeSupersets(rows.map { it.supersetGroup })
        var position = dao.maxPosition(date)
        val entryIds = rows.map { row ->
            position += 1
            dao.insertEntry(
                ExerciseEntry(
                    uuid = UUID.randomUUID().toString(),
                    exerciseId = row.exerciseId,
                    date = date,
                    position = position,
                    routineRun = run,
                    routineName = name,
                ),
            )
        }
        entryIds.indices.filter { groups[it] != null }.groupBy { groups[it] }.values.forEach { members ->
            val groupId = dao.insertGroup(
                SupersetGroup(uuid = UUID.randomUUID().toString(), date = date, colorIndex = nextColor(date)),
            )
            members.forEach { dao.insertMember(SupersetMember(groupId, entryIds[it], 0)) }
        }
        entryIds
    }.also { if (it.isNotEmpty()) onActivity(date, it.min()) }

    suspend fun exercise(id: Long): Exercise? = dao.exercise(id)
    suspend fun muscleGroupsFor(id: Long): List<MuscleGroup> = sortGroups(dao.muscleGroupsFor(id).map { it.muscleGroup })

    /** True when another active exercise already uses [name] (case-insensitive). */
    suspend fun isNameTaken(name: String, exceptId: Long?): Boolean {
        val hit = dao.activeExerciseByName(name.trim()) ?: return false
        return hit.id != exceptId
    }

    // -------------------------------------------------------------- exercises

    suspend fun createExercise(name: String, groups: Set<MuscleGroup>, photoPath: String?): Long =
        db.withTransaction {
            val id = dao.insertExercise(
                Exercise(
                    uuid = UUID.randomUUID().toString(),
                    name = name.trim(),
                    photoPath = photoPath,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            dao.insertMuscleGroups(groups.map { ExerciseMuscleGroup(id, it) })
            id
        }

    suspend fun updateExercise(id: Long, name: String, groups: Set<MuscleGroup>, photoPath: String?) =
        db.withTransaction {
            val ex = dao.exercise(id) ?: return@withTransaction
            dao.updateExercise(ex.copy(name = name.trim(), photoPath = photoPath))
            dao.clearMuscleGroups(id)
            dao.insertMuscleGroups(groups.map { ExerciseMuscleGroup(id, it) })
        }

    /** Soft delete: removes it from the library but keeps its history. */
    suspend fun archiveExercise(id: Long) {
        val ex = dao.exercise(id) ?: return
        dao.updateExercise(ex.copy(archived = true))
    }

    // ---------------------------------------------------------------- entries

    suspend fun addEntry(date: LocalDate, exerciseId: Long): Long = db.withTransaction {
        dao.insertEntry(
            ExerciseEntry(
                uuid = UUID.randomUUID().toString(),
                exerciseId = exerciseId,
                date = date,
                position = dao.maxPosition(date) + 1,
            ),
        )
    }.also { onActivity(date, it) }

    suspend fun deleteEntry(entryId: Long) = db.withTransaction {
        val entry = dao.entry(entryId) ?: return@withTransaction
        dao.deleteEntry(entry)
        cleanupGroups(entry.date)
    }

    /**
     * Deletes several entries and sets together. Sets belonging to a deleted entry go with it;
     * the remaining sets are deleted highest index first so earlier indices stay valid.
     */
    suspend fun deleteMany(entryIds: Set<Long>, sets: Collection<WorkoutSet>) = db.withTransaction {
        entryIds.forEach { deleteEntry(it) }
        sets.filter { it.entryId !in entryIds }
            .groupBy { it.entryId }
            .forEach { (_, group) -> group.sortedByDescending { it.setIndex }.forEach { deleteSet(it) } }
    }

    /** Moves an entry to just before ([after] = false) or just after [targetId] in its day's list. */
    suspend fun moveEntryTo(entryId: Long, targetId: Long, after: Boolean) = db.withTransaction {
        if (entryId == targetId) return@withTransaction
        val entry = dao.entry(entryId) ?: return@withTransaction
        val list = dao.entries(entry.date).toMutableList()
        val from = list.indexOfFirst { it.id == entryId }
        if (from < 0) return@withTransaction
        val moving = list.removeAt(from)
        val at = list.indexOfFirst { it.id == targetId }
        if (at < 0) return@withTransaction
        list.add(if (after) at + 1 else at, moving)
        dao.updateEntries(list.mapIndexed { i, e -> e.copy(position = i) })
    }

    // ------------------------------------------------------------------- sets

    suspend fun addSet(entryId: Long, reps: Int, weightLb: Double) {
        val date = db.withTransaction {
            val entry = dao.entry(entryId) ?: return@withTransaction null
            val next = (dao.sets(entryId).maxOfOrNull { it.setIndex } ?: 0) + 1
            dao.insertSet(
                WorkoutSet(
                    entryId = entryId,
                    setIndex = next,
                    reps = reps,
                    weightLb = weightLb,
                    completedAt = System.currentTimeMillis(),
                ),
            )
            entry.date
        } ?: return
        onActivity(date, dao.maxEntryId() + 1)
    }

    suspend fun updateSet(set: WorkoutSet, reps: Int, weightLb: Double) =
        dao.updateSet(set.copy(reps = reps, weightLb = weightLb))

    suspend fun deleteSet(set: WorkoutSet): DeletedSet? = db.withTransaction {
        val entry = dao.entry(set.entryId) ?: return@withTransaction null
        val snapshot = snapshot(entry.date)
        dao.deleteSet(set)
        val later = dao.sets(set.entryId).filter { it.setIndex > set.setIndex }
        if (later.isNotEmpty()) dao.updateSets(later.map { it.copy(setIndex = it.setIndex - 1) })

        // Later sets moved up one: shift each superset's range to match, and drop any left with no sets.
        val remaining = dao.sets(entry.id)
        for (m in dao.membersFor(entry.id)) {
            val newStart = if (set.setIndex < m.startSetIndex) m.startSetIndex - 1 else m.startSetIndex
            val newEnd = m.endSetIndex?.let { if (set.setIndex <= it) it - 1 else it }
            val empty = (newEnd != null && newEnd < newStart) ||
                remaining.none { it.setIndex >= newStart && (newEnd == null || it.setIndex <= newEnd) }
            when {
                empty -> dao.deleteMember(m)
                newStart != m.startSetIndex || newEnd != m.endSetIndex ->
                    dao.updateMember(m.copy(startSetIndex = newStart, endSetIndex = newEnd))
            }
        }
        cleanupGroups(entry.date)
        DeletedSet(set, snapshot)
    }

    suspend fun undoDeleteSet(deleted: DeletedSet) = db.withTransaction {
        val s = deleted.set
        val later = dao.sets(s.entryId).filter { it.setIndex >= s.setIndex }
        if (later.isNotEmpty()) dao.updateSets(later.map { it.copy(setIndex = it.setIndex + 1) })
        dao.insertSet(s)
        restore(deleted.supersets)
    }

    // -------------------------------------------------------------- supersets

    /**
     * Links set [sourceSetIndex] of [sourceEntryId] with set [targetSetIndex] of [targetEntryId].
     * Every set from those points on (including sets added later) belongs to the superset, until it's
     * ended. If either set is already in a superset, the other exercise joins that one; otherwise a
     * new superset starts, in a color not used yet that day (so never the color of an earlier,
     * ended superset of either exercise). Returns a snapshot for undo, or null if nothing changed.
     */
    suspend fun createSuperset(
        sourceEntryId: Long,
        sourceSetIndex: Int,
        targetEntryId: Long,
        targetSetIndex: Int,
    ): SupersetSnapshot? = db.withTransaction {
        if (sourceEntryId == targetEntryId) return@withTransaction null
        val src = dao.entry(sourceEntryId) ?: return@withTransaction null
        val tgt = dao.entry(targetEntryId) ?: return@withTransaction null
        if (src.date != tgt.date) return@withTransaction null
        val date = src.date
        val snapshot = snapshot(date)

        val srcMember = memberCovering(src.id, sourceSetIndex)
        val tgtMember = memberCovering(tgt.id, targetSetIndex)

        when {
            srcMember != null && tgtMember != null && srcMember.groupId == tgtMember.groupId -> {
                // Already together: re-link from these sets (and re-open it if it was ended).
                link(srcMember.groupId, src.id, sourceSetIndex)
                link(tgtMember.groupId, tgt.id, targetSetIndex)
            }
            tgtMember != null -> link(tgtMember.groupId, src.id, sourceSetIndex)
            srcMember != null -> link(srcMember.groupId, tgt.id, targetSetIndex)
            else -> {
                val avoid = (dao.membersFor(src.id) + dao.membersFor(tgt.id)).map { it.groupId }.toSet()
                val groupId = dao.insertGroup(
                    SupersetGroup(
                        uuid = UUID.randomUUID().toString(),
                        date = date,
                        colorIndex = nextColor(date, avoidGroups = avoid),
                    ),
                )
                link(groupId, src.id, sourceSetIndex)
                link(groupId, tgt.id, targetSetIndex)
            }
        }
        cleanupGroups(date)
        snapshot
    }

    /** The superset membership of [entryId] that covers set [setIndex], if any. */
    private suspend fun memberCovering(entryId: Long, setIndex: Int): SupersetMember? =
        dao.membersFor(entryId).firstOrNull {
            setIndex >= it.startSetIndex && (it.endSetIndex == null || setIndex <= it.endSetIndex)
        }

    /**
     * Puts [entryId] in group [groupId] from set [fromSet] on. Any other superset of that entry covering
     * [fromSet] is ended just before it, and the new run stops just before the entry's next superset.
     */
    private suspend fun link(groupId: Long, entryId: Long, fromSet: Int) {
        val mine = dao.membersFor(entryId)
        for (m in mine) {
            if (m.groupId == groupId) continue
            val covers = fromSet >= m.startSetIndex && (m.endSetIndex == null || fromSet <= m.endSetIndex)
            if (!covers) continue
            if (fromSet - 1 < m.startSetIndex) dao.deleteMember(m) else dao.updateMember(m.copy(endSetIndex = fromSet - 1))
        }
        val existing = mine.firstOrNull { it.groupId == groupId }
        val start = minOf(fromSet, existing?.startSetIndex ?: fromSet)
        // Stop before a later superset of this entry, so runs never overlap.
        val nextStart = dao.membersFor(entryId)
            .filter { it.groupId != groupId && it.startSetIndex > start }
            .minOfOrNull { it.startSetIndex }
        val member = SupersetMember(groupId, entryId, start, nextStart?.let { it - 1 })
        if (existing != null) dao.updateMember(member) else dao.insertMember(member)
    }

    /**
     * Ends [entryId]'s superset at set [setIndex]: that set is its last set in the superset, and its sets
     * after that are straight sets (or can start a new superset). The other exercises keep going, unless
     * that leaves only one, which then ends at the same round (counted from where it joined).
     * Returns a snapshot for undo, or null if nothing changed.
     */
    suspend fun endSuperset(entryId: Long, setIndex: Int): SupersetSnapshot? = db.withTransaction {
        val entry = dao.entry(entryId) ?: return@withTransaction null
        val member = memberCovering(entryId, setIndex) ?: return@withTransaction null
        if (member.endSetIndex == setIndex) return@withTransaction null
        val snapshot = snapshot(entry.date)
        dao.updateMember(member.copy(endSetIndex = setIndex))
        val stillGoing = dao.membersOf(member.groupId).filter { it.entryId != entryId && it.endSetIndex == null }
        if (stillGoing.size == 1) {
            val round = setIndex - member.startSetIndex
            stillGoing.forEach { dao.updateMember(it.copy(endSetIndex = it.startSetIndex + round)) }
        }
        snapshot
    }

    /** Takes [entryId] out of its latest superset. */
    suspend fun removeFromSuperset(entryId: Long): SupersetSnapshot? = db.withTransaction {
        val entry = dao.entry(entryId) ?: return@withTransaction null
        val member = dao.membersFor(entryId).lastOrNull() ?: return@withTransaction null
        val snapshot = snapshot(entry.date)
        dao.deleteMember(member)
        cleanupGroups(entry.date)
        snapshot
    }

    suspend fun restore(snapshot: SupersetSnapshot) = db.withTransaction {
        dao.deleteGroupsForDate(snapshot.date)
        snapshot.groups.forEach { dao.insertGroup(it) }
        val existing = dao.entries(snapshot.date).map { it.id }.toSet()
        snapshot.members.filter { it.entryId in existing }.forEach { dao.insertMember(it) }
        cleanupGroups(snapshot.date)
    }

    private suspend fun snapshot(date: LocalDate) =
        SupersetSnapshot(date, dao.groups(date), dao.members(date))

    /**
     * A color not used by any superset on [date]; once all are taken, one at least not used by
     * [avoidGroups] (the exercises' earlier supersets).
     */
    private suspend fun nextColor(date: LocalDate, avoidGroups: Set<Long> = emptySet()): Int {
        val groups = dao.groups(date)
        val used = groups.map { it.colorIndex }.toSet()
        val avoid = groups.filter { it.id in avoidGroups }.map { it.colorIndex }.toSet()
        return (0 until SUPERSET_COLOR_COUNT).firstOrNull { it !in used }
            ?: (0 until SUPERSET_COLOR_COUNT).map { (groups.size + it) % SUPERSET_COLOR_COUNT }.firstOrNull { it !in avoid }
            ?: (groups.size % SUPERSET_COLOR_COUNT)
    }

    /** Deletes any group on [date] that has fewer than 2 members. */
    private suspend fun cleanupGroups(date: LocalDate) {
        for (g in dao.groups(date)) {
            if (dao.membersOf(g.id).size < 2) dao.deleteGroup(g.id)
        }
    }

    private fun sortGroups(groups: List<MuscleGroup>) = groups.distinct().sortedBy { it.ordinal }
}
