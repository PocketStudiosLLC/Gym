package com.gymapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.runtime.remember
import com.gymapp.platform.epochDay
import com.gymapp.platform.fileExists
import com.gymapp.platform.wallpaperNeedsImage
import com.gymapp.platform.toEpochDay
import com.gymapp.platform.urlEncode
import com.gymapp.ui.analytics.AnalyticsScreen
import com.gymapp.ui.day.DayScreen
import com.gymapp.ui.exercise.ExerciseEditScreen
import com.gymapp.ui.exercise.ExercisePickerScreen
import com.gymapp.ui.routine.RoutineEditScreen
import com.gymapp.ui.routine.StartRoutineScreen
import com.gymapp.ui.settings.SettingsScreen
import com.gymapp.ui.theme.GymTheme
import kotlinx.datetime.LocalDate

/**
 * The whole app: theme and navigation, shared by Android and iOS. [extras] runs inside the theme
 * for platform-only bits (Android's notification permission prompt).
 */
@Composable
fun App(app: AppContainer, extras: @Composable () -> Unit = {}) {
    CompositionLocalProvider(LocalAppContainer provides app) {
        val settings by app.settings.settings.collectAsState(app.startupSettings)
        // Transparent shows the user's own picture if they've uploaded one, else the phone's
        // wallpaper; iOS can't show the wallpaper, so there it stays solid without a picture.
        val backdrop = remember(settings.wallpaperImage) { settings.wallpaperImage?.takeIf { fileExists(it) } }
        val glass = settings.wallpaper && (!wallpaperNeedsImage || backdrop != null)
        GymTheme(settings.mode, settings.color, wallpaper = glass, backdrop = backdrop) {
            extras()
            AppNavigation()
        }
    }
}

private fun NavBackStackEntry.long(key: String): Long = savedStateHandle.get<Long>(key)!!

object Routes {
    const val DAY = "day"
    fun picker(date: LocalDate) = "picker/${date.toEpochDay()}"
    fun newExercise(date: LocalDate, name: String = "") =
        "exercise/new?date=${date.toEpochDay()}&name=${urlEncode(name)}"
    fun editExercise(id: Long) = "exercise/edit/$id"
    fun analytics(date: LocalDate) = "analytics/${date.toEpochDay()}"
    const val SETTINGS = "settings"
    const val ADD_MEAL = "food/meal/new"
    fun editMeal(id: Long) = "food/meal/edit/$id"
    const val FOOD_ANALYTICS = "food/analytics"
    const val NEW_PROGRESS_PHOTO = "progress/new"
    fun editProgressPhoto(id: Long) = "progress/edit/$id"
    fun startRoutine(date: LocalDate) = "routines/${date.toEpochDay()}"
    const val NEW_ROUTINE = "routine/new"
    const val NEW_EXERCISE_FOR_ROUTINE = "routine/exercise/new"
    fun editRoutine(id: Long) = "routine/edit/$id"
    const val SCHEDULE = "schedule"
}

@Composable
fun AppNavigation() {
    val nav = rememberNavController()
    // A widget "Add new" returns to the home screen first; DayScreen then opens the right page.
    val quickAdd by LocalAppContainer.current.quickAdd.collectAsState()
    LaunchedEffect(quickAdd) {
        if (quickAdd != null && nav.currentDestination?.route != Routes.DAY) nav.popBackStack(Routes.DAY, inclusive = false)
    }
    NavHost(navController = nav, startDestination = Routes.DAY) {
        composable(Routes.DAY) {
            DayScreen(
                onStartExercise = { nav.navigate(Routes.picker(it)) },
                onNewExercise = { nav.navigate(Routes.newExercise(it)) },
                onStartRoutine = { nav.navigate(Routes.startRoutine(it)) },
                onEditExercise = { nav.navigate(Routes.editExercise(it)) },
                onAnalytics = { nav.navigate(Routes.analytics(it)) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
                onAddMeal = { nav.navigate(Routes.ADD_MEAL) },
                onEditMeal = { nav.navigate(Routes.editMeal(it)) },
                onFoodAnalytics = { nav.navigate(Routes.FOOD_ANALYTICS) },
                onTakeProgressPhoto = { nav.navigate(Routes.NEW_PROGRESS_PHOTO) },
                onOpenProgressPhoto = { nav.navigate(Routes.editProgressPhoto(it)) },
            )
        }
        composable(
            "picker/{date}",
            arguments = listOf(navArgument("date") { type = NavType.LongType }),
        ) { back ->
            val date = epochDay(back.long("date"))
            ExercisePickerScreen(
                date = date,
                onBack = { nav.popBackStack() },
                onAdded = { nav.popBackStack(Routes.DAY, inclusive = false) },
                onCreateNew = { name -> nav.navigate(Routes.newExercise(date, name)) },
                onEdit = { nav.navigate(Routes.editExercise(it)) },
            )
        }
        composable(
            "exercise/new?date={date}&name={name}",
            arguments = listOf(
                navArgument("date") { type = NavType.LongType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { back ->
            ExerciseEditScreen(
                exerciseId = null,
                date = epochDay(back.long("date")),
                initialName = back.savedStateHandle.get<String>("name").orEmpty(),
                onDone = { addedToDay ->
                    if (addedToDay) nav.popBackStack(Routes.DAY, inclusive = false) else nav.popBackStack()
                },
            )
        }
        composable(
            "exercise/edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { back ->
            ExerciseEditScreen(
                exerciseId = back.long("id"),
                date = null,
                initialName = "",
                onDone = { nav.popBackStack() },
            )
        }
        composable(
            "analytics/{date}",
            arguments = listOf(navArgument("date") { type = NavType.LongType }),
        ) { back ->
            AnalyticsScreen(
                initialDate = epochDay(back.long("date")),
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            "routines/{date}",
            arguments = listOf(navArgument("date") { type = NavType.LongType }),
        ) { back ->
            StartRoutineScreen(
                date = epochDay(back.long("date")),
                onBack = { nav.popBackStack() },
                onStarted = { nav.popBackStack(Routes.DAY, inclusive = false) },
                onNewRoutine = { nav.navigate(Routes.NEW_ROUTINE) },
                onEditRoutine = { nav.navigate(Routes.editRoutine(it)) },
            )
        }
        composable(Routes.NEW_ROUTINE) { back ->
            RoutineEditor(nav, back, routineId = null)
        }
        composable(
            "routine/edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { back ->
            RoutineEditor(nav, back, routineId = back.long("id"))
        }
        composable(Routes.ADD_MEAL) {
            com.gymapp.ui.food.AddMealScreen(onDone = { nav.popBackStack() })
        }
        composable(
            "food/meal/edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { back ->
            com.gymapp.ui.food.AddMealScreen(mealId = back.long("id"), onDone = { nav.popBackStack() })
        }
        composable(Routes.NEW_PROGRESS_PHOTO) {
            com.gymapp.ui.progress.ProgressPhotoScreen(onDone = { nav.popBackStack() })
        }
        composable(
            "progress/edit/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
        ) { back ->
            com.gymapp.ui.progress.ProgressPhotoScreen(photoId = back.long("id"), onDone = { nav.popBackStack() })
        }
        composable(Routes.FOOD_ANALYTICS) {
            com.gymapp.ui.food.FoodAnalyticsScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.NEW_EXERCISE_FOR_ROUTINE) {
            ExerciseEditScreen(
                exerciseId = null,
                date = null,
                initialName = "",
                onCreated = { id -> nav.previousBackStackEntry?.savedStateHandle?.set(NEW_EXERCISE_RESULT, id) },
                onDone = { nav.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onNewRoutine = { nav.navigate(Routes.NEW_ROUTINE) },
                onEditRoutine = { nav.navigate(Routes.editRoutine(it)) },
                onSchedule = { nav.navigate(Routes.SCHEDULE) },
            )
        }
        composable(Routes.SCHEDULE) {
            com.gymapp.ui.routine.ScheduleScreen(onBack = { nav.popBackStack() })
        }
    }
}

private const val NEW_EXERCISE_RESULT = "newExerciseId"

/** Routine editor, wired so "Add new exercise" creates an exercise and appends it to the routine. */
@Composable
private fun RoutineEditor(
    nav: androidx.navigation.NavHostController,
    back: androidx.navigation.NavBackStackEntry,
    routineId: Long?,
) {
    val handle = back.savedStateHandle
    val newId by handle.getStateFlow<Long?>(NEW_EXERCISE_RESULT, null).collectAsState()
    RoutineEditScreen(
        routineId = routineId,
        onDone = { nav.popBackStack() },
        onNewExercise = { nav.navigate(Routes.NEW_EXERCISE_FOR_ROUTINE) },
        newExerciseId = newId,
        onNewExerciseAdded = { handle[NEW_EXERCISE_RESULT] = null },
    )
}
