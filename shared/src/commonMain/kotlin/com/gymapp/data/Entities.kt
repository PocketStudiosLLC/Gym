package com.gymapp.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.datetime.LocalDate

enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    CORE("Core/Abs"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    FULL_BODY("Full Body"),
    CARDIO("Cardio"),
    ;

    companion object {
        /** All groups in alphabetical order of their labels, for display. */
        val alphabetical: List<MuscleGroup> = entries.sortedBy { it.label.lowercase() }
    }
}

@Entity(
    tableName = "exercise",
    indices = [Index(value = ["uuid"], unique = true)],
)
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val name: String,
    /** Absolute path of the photo in app-private storage, or null. */
    val photoPath: String?,
    val createdAt: Long,
    val archived: Boolean = false,
)

@Entity(
    tableName = "exercise_muscle_group",
    primaryKeys = ["exerciseId", "muscleGroup"],
    foreignKeys = [
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ExerciseMuscleGroup(
    val exerciseId: Long,
    val muscleGroup: MuscleGroup,
)

@Entity(
    tableName = "exercise_entry",
    indices = [Index("date"), Index("exerciseId"), Index(value = ["uuid"], unique = true)],
    foreignKeys = [
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ExerciseEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val exerciseId: Long,
    val date: LocalDate,
    val position: Int,
    /** Shared by every entry added in one "Start Routine" tap; null when added on its own. */
    val routineRun: String? = null,
    /** Name of the routine at the time it was started, for the divider label. */
    val routineName: String? = null,
    /**
     * Cardio session time banked so far (ms), not counting the stretch since [cardioStartedAt].
     * Non-null marks a cardio entry: a timer and a distance instead of sets.
     */
    val cardioMs: Long? = null,
    /** When the cardio timer was last started; null while it's paused or done. */
    val cardioStartedAt: Long? = null,
    /** The cardio session was finished with its check mark. */
    @ColumnInfo(defaultValue = "0") val cardioDone: Boolean = false,
    /** Cardio distance in kilometres (shown in miles or km per Settings). */
    val distanceKm: Double? = null,
    /** The kind of cardio ([CardioType] name); null is plain "Cardio". */
    val cardioType: String? = null,
    /** This session's own distance unit ([DistanceUnit] name); null follows Settings. */
    val distanceUnit: String? = null,
)

/** Kinds of cardio, in menu order. [hasDistance] = false hides the distance box. */
enum class CardioType(val label: String, val hasDistance: Boolean = true) {
    STRETCHING("Stretching", hasDistance = false),
    RUNNING("Running"),
    BIKING("Biking"),
    STAIRMASTER("Stairmaster"),
    ROWING("Rowing"),
    SWIMMING("Swimming"),
}

val ExerciseEntry.cardioKind: CardioType? get() = cardioType?.let { runCatching { CardioType.valueOf(it) }.getOrNull() }
val ExerciseEntry.cardioLabel: String get() = cardioKind?.label ?: CARDIO_NAME
/** The unit this session's distance is shown in: its own, or else [default] from Settings. */
fun ExerciseEntry.distanceUnitOr(default: DistanceUnit): DistanceUnit =
    distanceUnit?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() } ?: default
val ExerciseEntry.cardioHasDistance: Boolean get() = cardioKind?.hasDistance ?: true

/** A cardio session: a timer and a distance instead of sets. */
val ExerciseEntry.isCardio: Boolean get() = cardioMs != null
val ExerciseEntry.cardioRunning: Boolean get() = cardioStartedAt != null

/** The cardio session's time so far. */
fun ExerciseEntry.cardioElapsed(now: Long): Long =
    (cardioMs ?: 0) + (cardioStartedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

@Entity(
    tableName = "workout_set",
    indices = [Index("entryId")],
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntry::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class WorkoutSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    /** 1-based order within the entry. */
    val setIndex: Int,
    val reps: Int,
    val weightLb: Double,
    val completedAt: Long,
)

@Entity(
    tableName = "superset_group",
    indices = [Index("date"), Index(value = ["uuid"], unique = true)],
)
data class SupersetGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val colorIndex: Int,
)

@Entity(
    tableName = "superset_member",
    primaryKeys = ["groupId", "entryId"],
    // Not unique: once a superset is ended, the exercise's later sets can start another one.
    indices = [Index(value = ["entryId"])],
    foreignKeys = [
        ForeignKey(
            entity = SupersetGroup::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntry::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SupersetMember(
    val groupId: Long,
    val entryId: Long,
    /** The set index at which this entry joined the superset; it covers every set from here on. */
    val startSetIndex: Int,
    /** The last set index in the superset, once it was ended; null = still going (sets added later join it). */
    val endSetIndex: Int? = null,
)

/** A set that matches an exercise's heaviest weight, oldest first. */
data class TopSetRow(val exerciseId: Long, val setId: Long)

/** Flat row used by analytics. */
data class SetFact(
    val entryId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val date: LocalDate,
    val reps: Int,
    val weightLb: Double,
    /** 1-based order within the exercise that day. */
    val setIndex: Int = 0,
    /** The exercise's place in that day's list. */
    val position: Int = 0,
    /** When the set was logged (epoch millis); 0 when unknown. */
    val completedAt: Long = 0,
)

/**
 * A plan for one calendar day, set from Settings → Routines → Set Workout Days: a title and
 * notes shown at the top of that day, and/or a routine to start from there.
 */
@Entity(
    tableName = "scheduled_workout",
    indices = [Index(value = ["date"], unique = true), Index(value = ["uuid"], unique = true), Index("routineId")],
    foreignKeys = [
        ForeignKey(
            entity = Routine::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
)
data class ScheduledWorkout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val title: String = "",
    val description: String = "",
    /** The routine to start that day; null for a title/notes-only plan (or after the routine is deleted). */
    val routineId: Long? = null,
    /** The routine run (ExerciseEntry.routineRun) made by this plan's Start button; null until pressed. */
    val startedRun: String? = null,
    /**
     * Repeats every this many days from [date] (7 = weekly on this day; a loop of N days uses N);
     * null for a one-off. A plan saved on a later date takes that date's place.
     */
    val repeatDays: Int? = null,
    /** The last day a repeat shows on; null for no end. */
    val repeatUntil: LocalDate? = null,
    /** Marks a day taken out of a repeat: nothing is planned on [date]. */
    val skipped: Boolean = false,
)

/** A named, ordered list of exercises the user can start in one tap. */
@Entity(
    tableName = "routine",
    indices = [Index(value = ["uuid"], unique = true)],
)
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "routine_exercise",
    primaryKeys = ["routineId", "position"],
    indices = [Index("exerciseId")],
    foreignKeys = [
        ForeignKey(
            entity = Routine::class,
            parentColumns = ["id"],
            childColumns = ["routineId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = Exercise::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class RoutineExercise(
    val routineId: Long,
    /** 0-based order within the routine. */
    val position: Int,
    val exerciseId: Long,
    /**
     * Superset marker: consecutive rows with the same non-null value are done as a superset
     * when the routine is started. Null = not in a superset.
     */
    val supersetGroup: Int? = null,
)
