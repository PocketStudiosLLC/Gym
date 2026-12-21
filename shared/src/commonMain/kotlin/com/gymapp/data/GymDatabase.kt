package com.gymapp.data

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDays()?.toLong()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let({ com.gymapp.platform.epochDay(it) })
    @TypeConverter fun groupToString(g: MuscleGroup?): String? = g?.name
    @TypeConverter fun kindToString(k: SavedKind?): String? = k?.name
    @TypeConverter fun stringToKind(s: String?): SavedKind? = s?.let { runCatching { SavedKind.valueOf(it) }.getOrNull() }
    @TypeConverter fun stringToGroup(s: String?): MuscleGroup? = s?.let { runCatching { MuscleGroup.valueOf(it) }.getOrNull() }
}

@Dao
interface GymDao {
    // ---- Photo files moved (iOS gives the app a new folder after some updates) ----
    @Query("UPDATE exercise SET photoPath = :new WHERE photoPath = :old") suspend fun moveExercisePhoto(old: String, new: String)
    @Query("UPDATE meal SET photoPath = :new WHERE photoPath = :old") suspend fun moveMealPhoto(old: String, new: String)
    @Query("UPDATE progress_photo SET photoPath = :new WHERE photoPath = :old") suspend fun moveProgressPhoto(old: String, new: String)

    // ---- Exercises ----
    @Query("SELECT * FROM exercise")
    fun observeExercises(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercise")
    suspend fun allExercises(): List<Exercise>

    @Query("SELECT * FROM exercise WHERE id = :id")
    suspend fun exercise(id: Long): Exercise?

    @Query("SELECT * FROM exercise WHERE LOWER(name) = LOWER(:name) AND archived = 0 LIMIT 1")
    suspend fun activeExerciseByName(name: String): Exercise?

    @Insert suspend fun insertExercise(e: Exercise): Long
    @Update suspend fun updateExercise(e: Exercise)

    @Query("SELECT * FROM exercise_muscle_group")
    fun observeMuscleGroups(): Flow<List<ExerciseMuscleGroup>>

    @Query("SELECT * FROM exercise_muscle_group")
    suspend fun allMuscleGroups(): List<ExerciseMuscleGroup>

    @Query("SELECT * FROM exercise_muscle_group WHERE exerciseId = :exerciseId")
    suspend fun muscleGroupsFor(exerciseId: Long): List<ExerciseMuscleGroup>

    @Query("DELETE FROM exercise_muscle_group WHERE exerciseId = :exerciseId")
    suspend fun clearMuscleGroups(exerciseId: Long)

    @Insert suspend fun insertMuscleGroups(rows: List<ExerciseMuscleGroup>)

    /** Most recent date each exercise was used, for "recent first" ordering. */
    @Query("SELECT exerciseId, MAX(date) AS lastDate FROM exercise_entry GROUP BY exerciseId")
    fun observeLastUsed(): Flow<List<LastUsed>>

    // ---- Entries ----
    @Query("SELECT * FROM exercise_entry WHERE date = :date ORDER BY position, id")
    fun observeEntries(date: LocalDate): Flow<List<ExerciseEntry>>

    @Query("SELECT * FROM exercise_entry WHERE date = :date ORDER BY position, id")
    suspend fun entries(date: LocalDate): List<ExerciseEntry>

    @Query("SELECT * FROM exercise_entry")
    suspend fun allEntries(): List<ExerciseEntry>

    @Query("SELECT * FROM exercise_entry WHERE id = :id")
    suspend fun entry(id: Long): ExerciseEntry?

    @Query("SELECT COALESCE(MAX(position), -1) FROM exercise_entry WHERE date = :date")
    suspend fun maxPosition(date: LocalDate): Int

    @Query("SELECT COALESCE(MAX(id), 0) FROM exercise_entry")
    suspend fun maxEntryId(): Long

    @Insert suspend fun insertEntry(e: ExerciseEntry): Long
    @Update suspend fun updateEntry(e: ExerciseEntry)
    @Update suspend fun updateEntries(e: List<ExerciseEntry>)

    /** Cardio sessions whose timer is running. */
    @Query("SELECT * FROM exercise_entry WHERE cardioStartedAt IS NOT NULL")
    suspend fun runningCardio(): List<ExerciseEntry>

    // ---- Workout summary comparisons ----
    /** The last day before [before] that [exerciseId] had sets logged (epoch day), or null. */
    @Query(
        "SELECT MAX(e.date) FROM exercise_entry e WHERE e.exerciseId = :exerciseId AND e.date < :before " +
            "AND EXISTS (SELECT 1 FROM workout_set s WHERE s.entryId = e.id)",
    )
    suspend fun lastDayWithSets(exerciseId: Long, before: LocalDate): Long?

    @Query(
        "SELECT s.* FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id " +
            "WHERE e.exerciseId = :exerciseId AND e.date = :date",
    )
    suspend fun setsOfExerciseOn(exerciseId: Long, date: LocalDate): List<WorkoutSet>

    /** The last day before [before] that a routine called [name] was started (epoch day), or null. */
    @Query(
        "SELECT MAX(e.date) FROM exercise_entry e WHERE e.routineName = :name AND e.date < :before " +
            "AND EXISTS (SELECT 1 FROM workout_set s WHERE s.entryId = e.id)",
    )
    suspend fun lastRoutineDay(name: String, before: LocalDate): Long?

    @Query(
        "SELECT s.* FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id " +
            "WHERE e.routineName = :name AND e.date = :date",
    )
    suspend fun setsOfRoutineOn(name: String, date: LocalDate): List<WorkoutSet>
    @Delete suspend fun deleteEntry(e: ExerciseEntry)

    // ---- Sets ----
    @Query(
        "SELECT s.* FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id " +
            "WHERE e.date = :date ORDER BY s.entryId, s.setIndex",
    )
    fun observeSetsForDate(date: LocalDate): Flow<List<WorkoutSet>>

    @Query("SELECT * FROM workout_set WHERE entryId = :entryId ORDER BY setIndex")
    suspend fun sets(entryId: Long): List<WorkoutSet>

    @Query("SELECT * FROM workout_set")
    suspend fun allSets(): List<WorkoutSet>

    @Query(
        "SELECT COUNT(*) FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id WHERE e.date = :date",
    )
    suspend fun setCountForDate(date: LocalDate): Int

    /**
     * Every set lifted at its exercise's all-time heaviest weight, ordered so the first row per
     * exercise is the one that first reached it.
     */
    @Query(
        "SELECT e.exerciseId AS exerciseId, s.id AS setId FROM workout_set s " +
            "JOIN exercise_entry e ON s.entryId = e.id " +
            "WHERE s.weightLb > 0 AND s.weightLb = (" +
            "SELECT MAX(s2.weightLb) FROM workout_set s2 JOIN exercise_entry e2 ON s2.entryId = e2.id " +
            "WHERE e2.exerciseId = e.exerciseId) " +
            "ORDER BY e.date, s.completedAt, s.id",
    )
    fun observeTopSets(): Flow<List<TopSetRow>>

    @Insert suspend fun insertSet(s: WorkoutSet): Long
    @Insert suspend fun insertSets(s: List<WorkoutSet>)
    @Update suspend fun updateSet(s: WorkoutSet)
    @Update suspend fun updateSets(s: List<WorkoutSet>)
    @Delete suspend fun deleteSet(s: WorkoutSet)

    // ---- Supersets ----
    @Query("SELECT * FROM superset_group WHERE date = :date")
    fun observeGroups(date: LocalDate): Flow<List<SupersetGroup>>

    @Query("SELECT * FROM superset_group WHERE date = :date")
    suspend fun groups(date: LocalDate): List<SupersetGroup>

    @Query("SELECT * FROM superset_group")
    suspend fun allGroups(): List<SupersetGroup>

    @Query(
        "SELECT m.* FROM superset_member m JOIN superset_group g ON m.groupId = g.id WHERE g.date = :date",
    )
    fun observeMembers(date: LocalDate): Flow<List<SupersetMember>>

    @Query(
        "SELECT m.* FROM superset_member m JOIN superset_group g ON m.groupId = g.id WHERE g.date = :date",
    )
    suspend fun members(date: LocalDate): List<SupersetMember>

    @Query("SELECT * FROM superset_member")
    suspend fun allMembers(): List<SupersetMember>

    @Query("SELECT * FROM superset_member WHERE entryId = :entryId ORDER BY startSetIndex")
    suspend fun membersFor(entryId: Long): List<SupersetMember>

    @Query("SELECT * FROM superset_member WHERE groupId = :groupId")
    suspend fun membersOf(groupId: Long): List<SupersetMember>

    @Insert suspend fun insertGroup(g: SupersetGroup): Long
    @Insert suspend fun insertMember(m: SupersetMember)
    @Update suspend fun updateMember(m: SupersetMember)
    @Delete suspend fun deleteMember(m: SupersetMember)

    @Query("DELETE FROM superset_group WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("DELETE FROM superset_group WHERE date = :date")
    suspend fun deleteGroupsForDate(date: LocalDate)

    // ---- Analytics ----
    @Query(
        "SELECT e.id AS entryId, x.id AS exerciseId, x.name AS exerciseName, e.date AS date, " +
            "s.reps AS reps, s.weightLb AS weightLb, s.setIndex AS setIndex, e.position AS position, " +
            "s.completedAt AS completedAt " +
            "FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id " +
            "JOIN exercise x ON e.exerciseId = x.id " +
            "WHERE e.date BETWEEN :from AND :to " +
            "ORDER BY e.date, e.position, e.id, s.setIndex",
    )
    fun observeFacts(from: LocalDate, to: LocalDate): Flow<List<SetFact>>

    // ---- Routines ----
    @Query("SELECT * FROM routine ORDER BY name COLLATE NOCASE")
    fun observeRoutines(): Flow<List<Routine>>

    @Query("SELECT * FROM routine_exercise ORDER BY routineId, position")
    fun observeRoutineExercises(): Flow<List<RoutineExercise>>

    @Query("SELECT * FROM routine") suspend fun allRoutines(): List<Routine>
    @Query("SELECT * FROM routine_exercise ORDER BY routineId, position") suspend fun allRoutineExercises(): List<RoutineExercise>
    @Query("SELECT * FROM routine WHERE id = :id") suspend fun routine(id: Long): Routine?

    @Query("SELECT * FROM routine_exercise WHERE routineId = :routineId ORDER BY position")
    suspend fun routineExercises(routineId: Long): List<RoutineExercise>

    @Insert suspend fun insertRoutine(r: Routine): Long
    @Update suspend fun updateRoutine(r: Routine)
    @Insert suspend fun insertRoutineExercises(rows: List<RoutineExercise>)

    @Query("DELETE FROM routine_exercise WHERE routineId = :routineId")
    suspend fun clearRoutineExercises(routineId: Long)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    // ---- Workout days (plans) ----
    /** Rows on [from]..[to], plus every repeat that started by [to] (it may reach into the range). */
    @Query("SELECT * FROM scheduled_workout WHERE (date BETWEEN :from AND :to) OR (repeatDays IS NOT NULL AND date <= :to) ORDER BY date")
    fun observeScheduled(from: LocalDate, to: LocalDate): Flow<List<ScheduledWorkout>>

    @Query("SELECT * FROM scheduled_workout WHERE (date BETWEEN :from AND :to) OR (repeatDays IS NOT NULL AND date <= :to) ORDER BY date")
    suspend fun scheduledIn(from: LocalDate, to: LocalDate): List<ScheduledWorkout>

    @Query("DELETE FROM scheduled_workout WHERE id = :id")
    suspend fun deleteScheduledById(id: Long)

    @Query("SELECT * FROM scheduled_workout WHERE date = :date LIMIT 1")
    suspend fun scheduled(date: LocalDate): ScheduledWorkout?

    @Query("SELECT * FROM scheduled_workout") suspend fun allScheduled(): List<ScheduledWorkout>
    @Insert suspend fun insertScheduled(s: ScheduledWorkout): Long
    @Update suspend fun updateScheduled(s: ScheduledWorkout)

    @Query("DELETE FROM scheduled_workout WHERE date = :date")
    suspend fun deleteScheduled(date: LocalDate)

    // ---- Wipe (import → replace) ----
    @Query("DELETE FROM scheduled_workout") suspend fun wipeScheduled()
    @Query("DELETE FROM superset_member") suspend fun wipeMembers()
    @Query("DELETE FROM superset_group") suspend fun wipeGroups()
    @Query("DELETE FROM workout_set") suspend fun wipeSets()
    @Query("DELETE FROM exercise_entry") suspend fun wipeEntries()
    @Query("DELETE FROM exercise_muscle_group") suspend fun wipeMuscleGroups()
    @Query("DELETE FROM exercise") suspend fun wipeExercises()
    @Query("DELETE FROM routine_exercise") suspend fun wipeRoutineExercises()
    @Query("DELETE FROM routine") suspend fun wipeRoutines()
}

data class LastUsed(val exerciseId: Long, val lastDate: LocalDate)

@Database(
    entities = [
        Exercise::class,
        ExerciseMuscleGroup::class,
        ExerciseEntry::class,
        WorkoutSet::class,
        SupersetGroup::class,
        SupersetMember::class,
        Routine::class,
        RoutineExercise::class,
        BodyWeight::class,
        Meal::class,
        WaterLog::class,
        SavedItem::class,
        ProgressPhoto::class,
        ScheduledWorkout::class,
    ],
    version = 14,
    exportSchema = true,
    // v12 adds workout-day plans (a new table); v13 adds cardio columns to entries; v14 adds scalable
    // and dismissed saved foods, and meal quantities. Auto, so they also run on iOS (no manual migrations).
    autoMigrations = [AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13), AutoMigration(from = 13, to = 14)],
)
@TypeConverters(Converters::class)
@ConstructedBy(GymDatabaseConstructor::class)
abstract class GymDatabase : RoomDatabase() {
    abstract fun dao(): GymDao
    abstract fun foodDao(): FoodDao
    abstract fun progressDao(): ProgressDao
}

/** Generated by Room for each platform. */
@Suppress("KotlinNoActualForExpect")
expect object GymDatabaseConstructor : RoomDatabaseConstructor<GymDatabase> {
    override fun initialize(): GymDatabase
}
