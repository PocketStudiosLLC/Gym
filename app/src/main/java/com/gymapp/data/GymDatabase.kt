package com.gymapp.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class Converters {
    @TypeConverter fun dateToLong(d: LocalDate?): Long? = d?.toEpochDay()
    @TypeConverter fun longToDate(v: Long?): LocalDate? = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun groupToString(g: MuscleGroup?): String? = g?.name
    @TypeConverter fun kindToString(k: SavedKind?): String? = k?.name
    @TypeConverter fun stringToKind(s: String?): SavedKind? = s?.let { runCatching { SavedKind.valueOf(it) }.getOrNull() }
    @TypeConverter fun stringToGroup(s: String?): MuscleGroup? = s?.let { runCatching { MuscleGroup.valueOf(it) }.getOrNull() }
}

@Dao
interface GymDao {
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
    @Update suspend fun updateEntries(e: List<ExerciseEntry>)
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
            "s.reps AS reps, s.weightLb AS weightLb " +
            "FROM workout_set s JOIN exercise_entry e ON s.entryId = e.id " +
            "JOIN exercise x ON e.exerciseId = x.id " +
            "WHERE e.date BETWEEN :from AND :to",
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

    // ---- Wipe (import → replace) ----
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
    ],
    version = 11,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class GymDatabase : RoomDatabase() {
    abstract fun dao(): GymDao
    abstract fun foodDao(): FoodDao
    abstract fun progressDao(): ProgressDao

    companion object {
        fun create(context: Context): GymDatabase =
            Room.databaseBuilder(context, GymDatabase::class.java, "gym.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                .build()

        /**
         * v11 auto-saves named meals: every meal name already logged becomes a saved food
         * (with its most recent values) unless a saved food of that name exists.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val uuid = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)), 2) || '-' || " +
                    "substr('89ab', 1 + (abs(random()) % 4), 1) || substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
                db.execSQL(
                    """
                    INSERT INTO `saved_item` (`uuid`, `kind`, `name`, `createdAt`, `calories`, `fatG`, `proteinG`, `carbsG`, `ml`, `creatineG`)
                    SELECT $uuid, 'FOOD', trim(m.`name`), m.`loggedAt`, m.`calories`, m.`fatG`, m.`proteinG`, m.`carbsG`, 0, 0.0
                    FROM `meal` m
                    WHERE trim(m.`name`) != ''
                      AND m.`id` = (SELECT m2.`id` FROM `meal` m2 WHERE lower(trim(m2.`name`)) = lower(trim(m.`name`))
                                    ORDER BY m2.`loggedAt` DESC, m2.`id` DESC LIMIT 1)
                      AND NOT EXISTS (SELECT 1 FROM `saved_item` s WHERE s.`kind` = 'FOOD' AND lower(trim(s.`name`)) = lower(trim(m.`name`)))
                    """.trimIndent(),
                )
            }
        }

        /** v10 lets one exercise belong to several supersets (each over its own run of sets). */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS `index_superset_member_entryId`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_superset_member_entryId` ON `superset_member` (`entryId`)")
            }
        }

        /** v9 lets a superset be ended at a set. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `superset_member` ADD COLUMN `endSetIndex` INTEGER")
            }
        }

        /** v8 adds progress photos. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `progress_photo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `takenAt` INTEGER NOT NULL, `photoPath` TEXT NOT NULL, `title` TEXT NOT NULL, `muscleGroup` TEXT, `description` TEXT NOT NULL, `weightLb` REAL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_photo_date` ON `progress_photo` (`date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_progress_photo_uuid` ON `progress_photo` (`uuid`)")
            }
        }

        /** v7 adds saved foods and drinks for quick re-logging. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `saved_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `calories` INTEGER NOT NULL, `fatG` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `ml` INTEGER NOT NULL, `creatineG` REAL NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_item_uuid` ON `saved_item` (`uuid`)")
            }
        }

        /** v6 remembers which routine start an entry came from, for dividers between routines. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `exercise_entry` ADD COLUMN `routineRun` TEXT")
                db.execSQL("ALTER TABLE `exercise_entry` ADD COLUMN `routineName` TEXT")
            }
        }

        /** v5 lets routines contain supersets. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `routine_exercise` ADD COLUMN `supersetGroup` INTEGER")
            }
        }

        /** v4 drops supplements and records creatine mixed into water. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `water` ADD COLUMN `creatineG` REAL NOT NULL DEFAULT 0")
                db.execSQL("DROP TABLE IF EXISTS `supplement`")
            }
        }

        /** v3 adds food tracking: body weight, meals, water and supplements. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `body_weight` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `weightLb` REAL NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_weight_date` ON `body_weight` (`date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_weight_uuid` ON `body_weight` (`uuid`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `meal` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `photoPath` TEXT, `calories` INTEGER NOT NULL, `fatG` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_date` ON `meal` (`date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_meal_uuid` ON `meal` (`uuid`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `water` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `ml` INTEGER NOT NULL, `calories` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_date` ON `water` (`date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_water_uuid` ON `water` (`uuid`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `supplement` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `amount` TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplement_date` ON `supplement` (`date`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_supplement_uuid` ON `supplement` (`uuid`)")
            }
        }

        /** v2 adds routines. Existing workout data is untouched. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routine` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`uuid` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_routine_uuid` ON `routine` (`uuid`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `routine_exercise` (`routineId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "`exerciseId` INTEGER NOT NULL, PRIMARY KEY(`routineId`, `position`), " +
                        "FOREIGN KEY(`routineId`) REFERENCES `routine`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`exerciseId`) REFERENCES `exercise`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_exercise_exerciseId` ON `routine_exercise` (`exerciseId`)")
            }
        }
    }
}
