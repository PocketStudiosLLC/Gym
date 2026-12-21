package com.gymapp

import androidx.compose.runtime.staticCompositionLocalOf
import com.gymapp.backup.BackupManager
import com.gymapp.data.AppSettings
import com.gymapp.data.FoodRepository
import com.gymapp.data.GymRepository
import com.gymapp.data.ProgressRepository
import com.gymapp.data.SettingsRepository
import com.gymapp.platform.PlatformContext
import com.gymapp.platform.createDataStore
import com.gymapp.platform.createDatabase
import com.gymapp.platform.createPhotoStore
import com.gymapp.platform.fileExists
import com.gymapp.platform.transaction
import com.gymapp.platform.syncStopwatchNotice
import com.gymapp.timer.StopwatchController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

/** What the home-screen widget's "Add new" asks the app to open. */
enum class QuickAdd { WATER, MEAL }

/** Simple manual dependency container (no DI framework needed at this size). */
class AppContainer(val platform: PlatformContext) {
    /** Lives as long as the process, so writes aren't cancelled when a screen closes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val db = createDatabase(platform)
    val settings = SettingsRepository(createDataStore(platform, "settings"))
    val photos = createPhotoStore(platform)
    val stopwatch = StopwatchController(createDataStore(platform, "timer"), appScope) { syncStopwatchNotice(platform, it) }
    val repository = GymRepository(db) { date, nextEntryId -> stopwatch.onActivity(date, nextEntryId) }
        .also { repo -> stopwatch.keepAlive = { repo.hasRunningCardio() } }
    val food = FoodRepository(db, photos)
    val progress = ProgressRepository(db, photos)
    val backup = BackupManager(db, photos, settings)

    /** Settings read before the first frame, so screens start with the right tabs and colors. */
    var startupSettings: AppSettings = AppSettings()

    /** A pending "Add new" from the home-screen widget, consumed by the Day screen. */
    val quickAdd = MutableStateFlow<QuickAdd?>(null)

    /** Entry ids that are expanded on the Day screen; kept here so pager pages remember them. */
    val expandedEntries = MutableStateFlow<Set<Long>>(emptySet())

    /**
     * Photos are saved by full path. iOS can move the app's folder on update, which leaves those
     * paths stale; this points each one back at the same file name in today's folder.
     */
    suspend fun repairPhotoPaths() {
        val dao = db.dao()
        val paths = dao.allExercises().mapNotNull { it.photoPath } + db.foodDao().allMeals().mapNotNull { it.photoPath } +
            db.progressDao().all().map { it.photoPath }
        for (old in paths.toSet()) {
            if (fileExists(old)) continue
            val moved = (photos.photoDir / old.substringAfterLast('/')).toString()
            if (!fileExists(moved)) continue
            db.transaction {
                dao.moveExercisePhoto(old, moved)
                dao.moveMealPhoto(old, moved)
                dao.moveProgressPhoto(old, moved)
            }
        }
        val wall = settings.current().wallpaperImage
        if (wall != null && !fileExists(wall)) {
            val moved = (photos.wallpaperDir / wall.substringAfterLast('/')).toString()
            if (fileExists(moved)) settings.setWallpaperImage(moved)
        }
        val door = settings.current().doorCodePath
        if (door != null && !fileExists(door)) {
            val moved = (photos.doorCodeDir / door.substringAfterLast('/')).toString()
            if (fileExists(moved)) settings.setDoorCodePath(moved)
        }
    }

    fun expand(entryId: Long) {
        expandedEntries.value = expandedEntries.value + entryId
    }
}

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("No AppContainer provided") }
