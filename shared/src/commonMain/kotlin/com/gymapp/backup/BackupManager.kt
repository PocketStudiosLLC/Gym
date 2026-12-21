package com.gymapp.backup

import com.gymapp.platform.*
import com.gymapp.APP_VERSION
import com.gymapp.data.Exercise
import com.gymapp.data.ExerciseEntry
import com.gymapp.data.ExerciseMuscleGroup
import com.gymapp.data.GymDatabase
import com.gymapp.data.MuscleGroup
import com.gymapp.data.BodyWeight
import com.gymapp.data.Meal
import com.gymapp.data.PhotoStore
import com.gymapp.data.ProgressPhoto
import com.gymapp.data.normalizeSupersets
import com.gymapp.data.Profile
import com.gymapp.data.Sex
import com.gymapp.data.SavedItem
import com.gymapp.data.SavedKind
import com.gymapp.data.WaterLog
import com.gymapp.data.Routine
import com.gymapp.data.RoutineExercise
import com.gymapp.data.ScheduledWorkout
import com.gymapp.data.SettingsRepository
import com.gymapp.data.SupersetGroup
import com.gymapp.data.SupersetMember
import com.gymapp.data.accentToString
import com.gymapp.data.parseAccent
import com.gymapp.data.ThemeMode
import com.gymapp.data.WorkoutSet
import com.gymapp.data.DistanceUnit
import com.gymapp.data.cardioElapsed
import com.gymapp.data.cardioRunning
import com.gymapp.data.isCardio
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.datetime.LocalDate
import okio.BufferedSink

const val BACKUP_SCHEMA_VERSION = 1

@Serializable
data class Manifest(
    val app: String = "Gym App",
    val appVersion: String,
    val schemaVersion: Int,
    val exportedAt: Long,
)

@Serializable
data class BackupData(
    val exercises: List<BExercise>,
    val entries: List<BEntry>,
    val supersets: List<BSuperset>,
    val preferences: BPreferences,
    /** Added in app 0.2; older backups have none. */
    val routines: List<BRoutine> = emptyList(),
    /** Food tracking, added in app 0.3. */
    val weights: List<BWeight> = emptyList(),
    val meals: List<BMeal> = emptyList(),
    val water: List<BWater> = emptyList(),
    /** Saved foods and drinks, added in app 0.1.2. */
    val saved: List<BSaved> = emptyList(),
    /** Progress photos, added in app 0.1.6. */
    val progress: List<BProgress> = emptyList(),
    /** Workout-day plans, added in app 0.1.10. */
    val plans: List<BPlan> = emptyList(),
)

@Serializable
data class BPlan(
    val uuid: String,
    /** ISO date, e.g. 2026-12-22 */
    val date: String,
    val title: String = "",
    val description: String = "",
    val routineUuid: String? = null,
    /** The routine run its Start button made, if pressed. */
    val startedRun: String? = null,
    val repeatDays: Int? = null,
    /** ISO date */
    val repeatUntil: String? = null,
    val skipped: Boolean = false,
)

@Serializable
data class BProgress(
    val uuid: String, val date: String, val takenAt: Long, val title: String, val muscleGroup: String? = null,
    val description: String = "", val weightLb: Double? = null,
)

@Serializable
data class BSaved(
    val uuid: String, val kind: String, val name: String, val createdAt: Long, val calories: Int,
    val fatG: Double = 0.0, val proteinG: Double = 0.0, val carbsG: Double = 0.0, val ml: Int = 0, val creatineG: Double = 0.0,
    /** Added after app 0.1.9. */
    val scalable: Boolean = false, val hidden: Boolean = false,
)

@Serializable
data class BWeight(val uuid: String, val date: String, val loggedAt: Long, val weightLb: Double)

@Serializable
data class BMeal(
    val uuid: String, val date: String, val loggedAt: Long, val name: String, val hasPhoto: Boolean,
    val calories: Int, val fatG: Double, val proteinG: Double, val carbsG: Double,
    /** How many of a scalable food (added after app 0.1.9). */
    val quantity: Double? = null,
)

@Serializable
data class BWater(val uuid: String, val date: String, val loggedAt: Long, val ml: Int, val calories: Int, val creatineG: Double = 0.0)



@Serializable
data class BRoutine(
    val uuid: String,
    val name: String,
    val createdAt: Long,
    val exerciseUuids: List<String>,
    /** Superset marker per exercise (same order as [exerciseUuids]); empty in older backups. */
    val supersetGroups: List<Int?> = emptyList(),
)

@Serializable
data class BExercise(
    val uuid: String,
    val name: String,
    val muscleGroups: List<String>,
    val createdAt: Long,
    val archived: Boolean,
    val hasPhoto: Boolean,
)

@Serializable
data class BEntry(
    val uuid: String,
    val exerciseUuid: String,
    /** ISO date, e.g. 2026-11-16 */
    val date: String,
    val position: Int,
    val sets: List<BSet>,
    val routineRun: String? = null,
    val routineName: String? = null,
    /** Cardio session (added after app 0.1.9): its time (ms) and distance in km; null for a lifting entry. */
    val cardioMs: Long? = null,
    val distanceKm: Double? = null,
    val cardioDone: Boolean? = null,
    val cardioType: String? = null,
    val distanceUnit: String? = null,
)

@Serializable
data class BSet(val setIndex: Int, val reps: Int, val weightLb: Double, val completedAt: Long)

@Serializable
data class BSuperset(val uuid: String, val date: String, val colorIndex: Int, val members: List<BMember>)

@Serializable
data class BMember(
    val entryUuid: String,
    val startSetIndex: Int,
    /** Added in app 0.1.7; null when the superset wasn't ended (and in older backups). */
    val endSetIndex: Int? = null,
)

@Serializable
data class BPreferences(
    val themeMode: String,
    val themeColor: String,
    /** Added in app 0.1.3; older backups leave it null and the phone's setting is kept. */
    val wallpaper: Boolean? = null,
    /** Added in app 0.1.4; older backups leave it null and the phone's setting is kept. */
    val foodEnabled: Boolean? = null,
    /** Added in app 0.1.6; older backups leave them null and the phone's settings are kept. */
    val progressEnabled: Boolean? = null,
    val progressBlur: Boolean? = null,
    /** Door code, added in app 0.1.6. Its image is `photos/door-code.jpg`. */
    val doorCodeEnabled: Boolean? = null,
    /** Cardio distance unit (MILES or KM), added after app 0.1.9. */
    val distanceUnit: String? = null,
    val calorieGoal: Int? = null,
    val heightFt: Int? = null,
    val heightIn: Double? = null,
    val weightLb: Double? = null,
    val age: Int? = null,
    val sex: String? = null,
    /** Macro goals in grams, added in app 0.1.8. */
    val proteinGoal: Int? = null,
    val fatGoal: Int? = null,
    val carbsGoal: Int? = null,
)

/** A backup file that has been read and checked, ready to import. */
class ParsedBackup(
    val manifest: Manifest,
    val data: BackupData,
    /** Photo bytes, keyed by the owner's uuid. */
    val photos: Map<String, ByteArray>,
) {
    val workoutDays: Int get() = data.entries.map { it.date }.distinct().size
    val firstDate: String? get() = data.entries.minOfOrNull { it.date }
    val lastDate: String? get() = data.entries.maxOfOrNull { it.date }
    val exerciseCount: Int get() = data.exercises.count { !it.archived }
    val setCount: Int get() = data.entries.sumOf { it.sets.size }
    val foodCount: Int get() = data.weights.size + data.meals.size + data.water.size
    val progressCount: Int get() = data.progress.count { it.uuid in photos }
}

enum class ImportMode { REPLACE, MERGE }

class BackupException(message: String) : Exception(message)

class BackupManager(
    private val db: GymDatabase,
    private val photos: PhotoStore,
    private val settings: SettingsRepository,
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private val dao = db.dao()
    private val foodDao = db.foodDao()
    private val progressDao = db.progressDao()

    // --------------------------------------------------------------- export

    /** Writes a backup zip to [out]. */
    suspend fun export(out: BufferedSink) = withContext(ioDispatcher) {
        val exercises = dao.allExercises()
        val mgs = dao.allMuscleGroups().groupBy({ it.exerciseId }, { it.muscleGroup.name })
        val entries = dao.allEntries()
        val sets = dao.allSets().groupBy { it.entryId }
        val groups = dao.allGroups()
        val members = dao.allMembers().groupBy { it.groupId }
        val prefs = settings.current()
        val routines = dao.allRoutines()
        val routineRows = dao.allRoutineExercises().groupBy { it.routineId }
        val routineUuid = routines.associate { it.id to it.uuid }
        val meals = foodDao.allMeals()
        val progress = progressDao.all().filter { fileExists(it.photoPath) }

        val exUuid = exercises.associate { it.id to it.uuid }
        val entryUuid = entries.associate { it.id to it.uuid }

        val data = BackupData(
            exercises = exercises.map {
                BExercise(
                    uuid = it.uuid,
                    name = it.name,
                    muscleGroups = mgs[it.id].orEmpty(),
                    createdAt = it.createdAt,
                    archived = it.archived,
                    hasPhoto = fileExists(it.photoPath),
                )
            },
            entries = entries.mapNotNull { e ->
                BEntry(
                    uuid = e.uuid,
                    exerciseUuid = exUuid[e.exerciseId] ?: return@mapNotNull null,
                    date = e.date.toString(),
                    position = e.position,
                    routineRun = e.routineRun,
                    routineName = e.routineName,
                    cardioMs = if (e.isCardio) e.cardioElapsed(nowMillis()) else null,
                    distanceKm = e.distanceKm,
                    cardioDone = if (e.isCardio) e.cardioDone || e.cardioRunning else null,
                    cardioType = e.cardioType,
                    distanceUnit = e.distanceUnit,
                    sets = sets[e.id].orEmpty().sortedBy { it.setIndex }
                        .map { BSet(it.setIndex, it.reps, it.weightLb, it.completedAt) },
                )
            },
            supersets = groups.map { g ->
                BSuperset(
                    uuid = g.uuid,
                    date = g.date.toString(),
                    colorIndex = g.colorIndex,
                    members = members[g.id].orEmpty().mapNotNull { m ->
                        BMember(entryUuid[m.entryId] ?: return@mapNotNull null, m.startSetIndex, m.endSetIndex)
                    },
                )
            },
            preferences = settings.currentProfile().let { pr ->
                BPreferences(
                    prefs.mode.name, accentToString(prefs.color), wallpaper = prefs.wallpaper, foodEnabled = prefs.foodEnabled,
                    progressEnabled = prefs.progressEnabled, progressBlur = prefs.progressBlur,
                    doorCodeEnabled = prefs.doorCodeEnabled, distanceUnit = prefs.distanceUnit.name,
                    calorieGoal = pr.calorieGoal, heightFt = pr.heightFt, heightIn = pr.heightIn,
                    weightLb = pr.weightLb, age = pr.age, sex = pr.sex?.name,
                    proteinGoal = pr.proteinGoal, fatGoal = pr.fatGoal, carbsGoal = pr.carbsGoal,
                )
            },
            routines = routines.map { r ->
                BRoutine(
                    uuid = r.uuid,
                    name = r.name,
                    createdAt = r.createdAt,
                    exerciseUuids = routineRows[r.id].orEmpty().sortedBy { it.position }.mapNotNull { exUuid[it.exerciseId] },
                    supersetGroups = routineRows[r.id].orEmpty().sortedBy { it.position }
                        .filter { exUuid[it.exerciseId] != null }.map { it.supersetGroup },
                )
            },
            weights = foodDao.allWeights().map { BWeight(it.uuid, it.date.toString(), it.loggedAt, it.weightLb) },
            meals = meals.map {
                BMeal(
                    it.uuid, it.date.toString(), it.loggedAt, it.name, fileExists(it.photoPath),
                    it.calories, it.fatG, it.proteinG, it.carbsG, it.quantity,
                )
            },
            water = foodDao.allWater().map { BWater(it.uuid, it.date.toString(), it.loggedAt, it.ml, it.calories, it.creatineG) },
            saved = foodDao.allSaved().map {
                BSaved(it.uuid, it.kind.name, it.name, it.createdAt, it.calories, it.fatG, it.proteinG, it.carbsG, it.ml, it.creatineG, it.scalable, it.hidden)
            },
            progress = progress.map {
                BProgress(it.uuid, it.date.toString(), it.takenAt, it.title, it.muscleGroup?.name, it.description, it.weightLb)
            },
            plans = dao.allScheduled().map {
                BPlan(it.uuid, it.date.toString(), it.title, it.description, it.routineId?.let(routineUuid::get), it.startedRun, it.repeatDays, it.repeatUntil?.toString(), it.skipped)
            },
        )
        val manifest = Manifest(
            appVersion = APP_VERSION,
            schemaVersion = BACKUP_SCHEMA_VERSION,
            exportedAt = nowMillis(),
        )

        val zip = ZipWriter(out)
        zip.put("manifest.json", json.encodeToString(Manifest.serializer(), manifest).encodeToByteArray())
        zip.put("data.json", json.encodeToString(BackupData.serializer(), data).encodeToByteArray())
        val photoOwners = exercises.map { it.uuid to it.photoPath } + meals.map { it.uuid to it.photoPath } +
            progress.map { it.uuid to it.photoPath } +
            listOf(DOOR_CODE_PHOTO to prefs.doorCodePath)
        for ((uuid, path) in photoOwners) {
            val bytes = path?.takeIf(::fileExists)?.let(photos::readBytes) ?: continue
            zip.put("photos/$uuid.jpg", bytes)
        }
        zip.finish()
    }

    // --------------------------------------------------------------- import

    /** Reads and validates a backup without changing anything. */
    suspend fun read(bytes: ByteArray): ParsedBackup = withContext(ioDispatcher) {
        val entries = try {
            readZip(bytes)
        } catch (e: Exception) {
            throw BackupException("This isn't a Gym App backup file.")
        }
        val manifestText = entries["manifest.json"]?.decodeToString()
        val dataText = entries["data.json"]?.decodeToString()
        val photoFiles = entries.filterKeys { it.startsWith("photos/") && it.endsWith(".jpg") }
            .mapKeys { it.key.removePrefix("photos/").removeSuffix(".jpg") }
            // Only plain uuid-like names.
            .filterKeys { it.matches(Regex("[A-Za-z0-9-]+")) }

        val manifest = manifestText?.let { runCatching { json.decodeFromString(Manifest.serializer(), it) }.getOrNull() }
            ?: throw BackupException("This isn't a Gym App backup file.")
        if (manifest.schemaVersion > BACKUP_SCHEMA_VERSION) {
            throw BackupException("This backup was made by a newer version of Gym App. Update the app and try again.")
        }
        val data = dataText?.let { runCatching { json.decodeFromString(BackupData.serializer(), it) }.getOrNull() }
            ?: throw BackupException("The backup file is damaged.")
        ParsedBackup(manifest, data, photoFiles)
    }

    suspend fun import(backup: ParsedBackup, mode: ImportMode) = withContext(ioDispatcher) {
        val d = backup.data
        val newPhotoPaths = mutableListOf<String>()
        try {
            db.transaction {
                if (mode == ImportMode.REPLACE) {
                    dao.wipeScheduled()
                    dao.wipeRoutineExercises(); dao.wipeRoutines()
                    foodDao.wipeWeights(); foodDao.wipeMeals(); foodDao.wipeWater(); foodDao.wipeSaved()
                    progressDao.wipe()
                    dao.wipeMembers(); dao.wipeGroups(); dao.wipeSets()
                    dao.wipeEntries(); dao.wipeMuscleGroups(); dao.wipeExercises()
                }

                // Exercises: map backup uuid → local id.
                val existing = dao.allExercises()
                val byUuid = existing.associateBy { it.uuid }
                val byName = existing.filter { !it.archived }.associateBy { it.name.lowercase() }
                val exId = mutableMapOf<String, Long>()
                for (bx in d.exercises) {
                    val match = byUuid[bx.uuid] ?: if (!bx.archived) byName[bx.name.lowercase()] else null
                    if (match != null) {
                        exId[bx.uuid] = match.id
                        continue
                    }
                    val photo = backup.photos[bx.uuid]?.let {
                        photos.saveBytes(it).also(newPhotoPaths::add)
                    }
                    val id = dao.insertExercise(
                        Exercise(
                            uuid = bx.uuid,
                            name = bx.name,
                            photoPath = photo,
                            createdAt = bx.createdAt,
                            archived = bx.archived,
                        ),
                    )
                    dao.insertMuscleGroups(
                        bx.muscleGroups.mapNotNull { runCatching { MuscleGroup.valueOf(it) }.getOrNull() }
                            .distinct().map { ExerciseMuscleGroup(id, it) },
                    )
                    exId[bx.uuid] = id
                }

                // Entries and sets.
                val existingEntries = dao.allEntries().map { it.uuid }.toSet()
                val entryId = mutableMapOf<String, Long>()
                for (be in d.entries) {
                    if (be.uuid in existingEntries) continue
                    val exerciseId = exId[be.exerciseUuid] ?: continue
                    val date = runCatching { LocalDate.parse(be.date) }.getOrNull() ?: continue
                    val position = if (mode == ImportMode.MERGE) dao.maxPosition(date) + 1 + be.position else be.position
                    val id = dao.insertEntry(ExerciseEntry(uuid = be.uuid, exerciseId = exerciseId, date = date, position = position, routineRun = be.routineRun, routineName = be.routineName, cardioMs = be.cardioMs, distanceKm = be.distanceKm, cardioDone = be.cardioDone ?: false, cardioType = be.cardioType, distanceUnit = be.distanceUnit))
                    dao.insertSets(
                        be.sets.map { WorkoutSet(entryId = id, setIndex = it.setIndex, reps = it.reps, weightLb = it.weightLb, completedAt = it.completedAt) },
                    )
                    entryId[be.uuid] = id
                }

                // Supersets (only for entries this import added).
                val existingGroups = dao.allGroups().map { it.uuid }.toSet()
                for (bs in d.supersets) {
                    if (bs.uuid in existingGroups) continue
                    val members = bs.members.mapNotNull { m -> entryId[m.entryUuid]?.let { SupersetMember(0, it, m.startSetIndex, m.endSetIndex) } }
                    if (members.size < 2) continue
                    val date = runCatching { LocalDate.parse(bs.date) }.getOrNull() ?: continue
                    val gid = dao.insertGroup(SupersetGroup(uuid = bs.uuid, date = date, colorIndex = bs.colorIndex))
                    members.forEach { dao.insertMember(it.copy(groupId = gid)) }
                }

                // Food tracking.
                fun day(s: String) = runCatching { LocalDate.parse(s) }.getOrNull()
                val haveWeights = foodDao.allWeights().map { it.uuid }.toSet()
                d.weights.filter { it.uuid !in haveWeights }.forEach { w ->
                    val date = day(w.date) ?: return@forEach
                    foodDao.insertWeight(BodyWeight(uuid = w.uuid, date = date, loggedAt = w.loggedAt, weightLb = w.weightLb))
                }
                val haveMeals = foodDao.allMeals().map { it.uuid }.toSet()
                d.meals.filter { it.uuid !in haveMeals }.forEach { m ->
                    val date = day(m.date) ?: return@forEach
                    val photo = backup.photos[m.uuid]?.let {
                        photos.saveBytes(it).also(newPhotoPaths::add)
                    }
                    foodDao.insertMeal(
                        Meal(
                            uuid = m.uuid, date = date, loggedAt = m.loggedAt, name = m.name, photoPath = photo,
                            calories = m.calories, fatG = m.fatG, proteinG = m.proteinG, carbsG = m.carbsG, quantity = m.quantity,
                        ),
                    )
                }
                val haveWater = foodDao.allWater().map { it.uuid }.toSet()
                d.water.filter { it.uuid !in haveWater }.forEach { w ->
                    val date = day(w.date) ?: return@forEach
                    foodDao.insertWater(WaterLog(uuid = w.uuid, date = date, loggedAt = w.loggedAt, ml = w.ml, calories = w.calories, creatineG = w.creatineG))
                }

                val haveSaved = foodDao.allSaved().map { it.uuid }.toSet()
                d.saved.filter { it.uuid !in haveSaved }.forEach { b ->
                    val kind = runCatching { SavedKind.valueOf(b.kind) }.getOrNull() ?: return@forEach
                    foodDao.insertSaved(
                        SavedItem(
                            uuid = b.uuid, kind = kind, name = b.name, createdAt = b.createdAt, calories = b.calories,
                            fatG = b.fatG, proteinG = b.proteinG, carbsG = b.carbsG, ml = b.ml, creatineG = b.creatineG,
                            scalable = b.scalable, hidden = b.hidden,
                        ),
                    )
                }

                // Progress photos (each needs its photo file).
                val haveProgress = progressDao.all().map { it.uuid }.toSet()
                d.progress.filter { it.uuid !in haveProgress }.forEach { b ->
                    val date = day(b.date) ?: return@forEach
                    val file = backup.photos[b.uuid] ?: return@forEach
                    val path = photos.saveBytes(file).also(newPhotoPaths::add)
                    progressDao.insert(
                        ProgressPhoto(
                            uuid = b.uuid, date = date, takenAt = b.takenAt, photoPath = path, title = b.title,
                            muscleGroup = b.muscleGroup?.let { runCatching { MuscleGroup.valueOf(it) }.getOrNull() },
                            description = b.description, weightLb = b.weightLb,
                        ),
                    )
                }

                // Routines.
                val existingRoutines = dao.allRoutines().map { it.uuid }.toSet()
                for (br in d.routines) {
                    if (br.uuid in existingRoutines) continue
                    val rid = dao.insertRoutine(Routine(uuid = br.uuid, name = br.name, createdAt = br.createdAt))
                    dao.insertRoutineExercises(
                        br.exerciseUuids.mapIndexedNotNull { i, u -> exId[u]?.let { it to br.supersetGroups.getOrNull(i) } }
                            .let { kept -> kept.zip(normalizeSupersets(kept.map { it.second })) }
                            .mapIndexed { i, (pair, group) -> RoutineExercise(rid, i, pair.first, group) },
                    )
                }

                // Workout-day plans. A day that already has a plan keeps it.
                val routineIdByUuid = dao.allRoutines().associate { it.uuid to it.id }
                val havePlans = dao.allScheduled()
                val planUuids = havePlans.map { it.uuid }.toSet()
                val planDates = havePlans.map { it.date }.toMutableSet()
                for (bp in d.plans) {
                    val date = runCatching { LocalDate.parse(bp.date) }.getOrNull() ?: continue
                    if (bp.uuid in planUuids || !planDates.add(date)) continue
                    dao.insertScheduled(
                        ScheduledWorkout(
                            uuid = bp.uuid, date = date, title = bp.title, description = bp.description,
                            routineId = bp.routineUuid?.let(routineIdByUuid::get),
                            startedRun = bp.startedRun,
                            repeatDays = bp.repeatDays,
                            repeatUntil = bp.repeatUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                            skipped = bp.skipped,
                        ),
                    )
                }
            }
        } catch (t: Throwable) {
            newPhotoPaths.forEach { photos.delete(it) }
            throw t
        }

        if (mode == ImportMode.REPLACE) {
            // Remove photos that no longer belong to any exercise.
            val keep = (
                dao.allExercises().mapNotNull { it.photoPath } + foodDao.allMeals().mapNotNull { it.photoPath } +
                    progressDao.all().map { it.photoPath }
                ).toSet()
            photos.deleteAllExcept(keep)
            runCatching { settings.setMode(ThemeMode.valueOf(d.preferences.themeMode)) }
            settings.setColor(parseAccent(d.preferences.themeColor))
            d.preferences.wallpaper?.let { settings.setWallpaper(it) }
            d.preferences.foodEnabled?.let { settings.setFoodEnabled(it) }
            d.preferences.progressEnabled?.let { settings.setProgressEnabled(it) }
            d.preferences.progressBlur?.let { settings.setProgressBlur(it) }
            d.preferences.doorCodeEnabled?.let { settings.setDoorCodeEnabled(it) }
            d.preferences.distanceUnit?.let { u -> runCatching { DistanceUnit.valueOf(u) }.getOrNull() }?.let { settings.setDistanceUnit(it) }
            d.preferences.let { bp ->
                // Older backups have no profile; keep what's on the phone in that case.
                val hasProfile = listOf(bp.calorieGoal, bp.heightFt, bp.heightIn, bp.weightLb, bp.age, bp.sex, bp.proteinGoal, bp.fatGoal, bp.carbsGoal).any { it != null }
                if (hasProfile) {
                    settings.setProfile(
                        Profile(
                            bp.calorieGoal, bp.heightFt, bp.heightIn, bp.weightLb, bp.age,
                            bp.sex?.let { runCatching { Sex.valueOf(it) }.getOrNull() },
                            proteinGoal = bp.proteinGoal, fatGoal = bp.fatGoal, carbsGoal = bp.carbsGoal,
                        ),
                    )
                }
            }
        }
        // The door code image: restored on Replace, and on Merge only when this phone has none.
        backup.photos[DOOR_CODE_PHOTO]?.let { file ->
            val old = settings.current().doorCodePath
            if (mode == ImportMode.REPLACE || old == null || !fileExists(old)) {
                settings.setDoorCodePath(photos.saveDoorCodeBytes(file))
                photos.deleteDoorCode(old)
            }
        }
    }
}

/** Name of the door code image inside a backup's photos folder. */
private const val DOOR_CODE_PHOTO = "door-code"
