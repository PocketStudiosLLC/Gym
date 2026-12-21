package com.gymapp.data

import com.gymapp.platform.*
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { DARK, LIGHT }

/** The default theme color, purple, as ARGB. Same palette as Dimsplay so the apps match. */
const val DEFAULT_ACCENT = 0xFFA78BFA.toInt()
const val ACCENT_RED = 0xFFF87171.toInt()
const val ACCENT_GREEN = 0xFF4ADE80.toInt()
const val ACCENT_BLUE = 0xFF60A5FA.toInt()

/** The color as stored in settings and backups: "#RRGGBB". */
fun accentToString(argb: Int): String = "#" + hex6(argb and 0xFFFFFF)

/**
 * Reads a stored theme color: "#RRGGBB", or a preset name saved by older versions (each mapped
 * to the closest current color). Anything else gives the default.
 */
fun parseAccent(value: String?): Int {
    if (value == null) return DEFAULT_ACCENT
    if (value.startsWith("#") && value.length == 7) {
        value.substring(1).toIntOrNull(16)?.let { return it or 0xFF000000.toInt() }
    }
    return when (value) {
        "RED" -> ACCENT_RED
        "GREEN" -> ACCENT_GREEN
        "BLUE" -> ACCENT_BLUE
        "TEAL" -> 0xFF089C97.toInt()
        "ORANGE" -> 0xFFF17000.toInt()
        "PINK" -> 0xFFEB138E.toInt()
        "AMBER" -> 0xFFEAC300.toInt()
        else -> DEFAULT_ACCENT
    }
}

enum class DistanceUnit(val label: String, val short: String, val kmPerUnit: Double) {
    MILES("Miles", "mi", 1.609344),
    KM("Kilometers", "km", 1.0),
    FEET("Feet", "ft", 0.0003048),
    ;

    /** The next unit when tapping through them on a cardio card. */
    val next: DistanceUnit get() = entries[(ordinal + 1) % entries.size]
}

enum class Sex(val label: String) { MALE("Male"), FEMALE("Female") }

/** Personal details for the calorie goal and BMR. Any field may be unset. */
data class Profile(
    val calorieGoal: Int? = null,
    val heightFt: Int? = null,
    val heightIn: Double? = null,
    val weightLb: Double? = null,
    val age: Int? = null,
    val sex: Sex? = null,
    /** Daily macro goals in grams. */
    val proteinGoal: Int? = null,
    val fatGoal: Int? = null,
    val carbsGoal: Int? = null,
) {
    val heightInches: Double? get() = if (heightFt == null && heightIn == null) null else (heightFt ?: 0) * 12 + (heightIn ?: 0.0)

    /**
     * Basal metabolic rate in kcal/day using the Mifflin-St Jeor equation, or null until
     * height, weight, age and sex are all set.
     */
    val bmr: Int?
        get() {
            val inches = heightInches?.takeIf { it > 0 } ?: return null
            val lb = weightLb?.takeIf { it > 0 } ?: return null
            val years = age?.takeIf { it > 0 } ?: return null
            val s = sex ?: return null
            val kg = lb * 0.45359237
            val cm = inches * 2.54
            val base = 10 * kg + 6.25 * cm - 5 * years
            return roundHalfUp(base + if (s == Sex.MALE) 5 else -161).toInt()
        }
}

data class AppSettings(
    val mode: ThemeMode = ThemeMode.DARK,
    /** Theme color as ARGB. */
    val color: Int = DEFAULT_ACCENT,
    /** Show the phone's wallpaper behind the app. */
    val wallpaper: Boolean = false,
    /** The user's own picture, shown behind the app in Transparent mode instead of the phone's wallpaper. */
    val wallpaperImage: String? = null,
    /** Show the Food tab (meals, water, weigh-ins). */
    val foodEnabled: Boolean = true,
    /** Show the Progress tab (progress photos). */
    val progressEnabled: Boolean = false,
    /** Blur progress photos until opened and revealed. */
    val progressBlur: Boolean = true,
    /** Show the door code button (top left of the home screen). */
    val doorCodeEnabled: Boolean = false,
    /** Photo of the gym's entry barcode / QR code, or null until one is added. */
    val doorCodePath: String? = null,
    /** How cardio distances are typed and shown. */
    val distanceUnit: DistanceUnit = DistanceUnit.MILES,
)

class SettingsRepository(private val settingsStore: DataStore<Preferences>) {
    private val modeKey = stringPreferencesKey("theme_mode")
    private val colorKey = stringPreferencesKey("theme_color")
    private val wallpaperKey = booleanPreferencesKey("wallpaper_background")
    private val foodEnabledKey = booleanPreferencesKey("food_enabled")
    private val progressEnabledKey = booleanPreferencesKey("progress_enabled")
    private val progressBlurKey = booleanPreferencesKey("progress_blur")
    private val doorCodeEnabledKey = booleanPreferencesKey("door_code_enabled")
    private val doorCodePathKey = stringPreferencesKey("door_code_path")
    private val wallpaperImageKey = stringPreferencesKey("wallpaper_image")
    private val distanceUnitKey = stringPreferencesKey("distance_unit")

    val settings: Flow<AppSettings> = settingsStore.data.map { p ->
        AppSettings(
            mode = p[modeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            color = parseAccent(p[colorKey]),
            wallpaper = p[wallpaperKey] ?: false,
            foodEnabled = p[foodEnabledKey] ?: true,
            progressEnabled = p[progressEnabledKey] ?: false,
            progressBlur = p[progressBlurKey] ?: true,
            doorCodeEnabled = p[doorCodeEnabledKey] ?: false,
            doorCodePath = p[doorCodePathKey],
            wallpaperImage = p[wallpaperImageKey],
            distanceUnit = p[distanceUnitKey]?.let { runCatching { DistanceUnit.valueOf(it) }.getOrNull() } ?: DistanceUnit.MILES,
        )
    }

    suspend fun current(): AppSettings = settings.first()

    private val calorieGoalKey = intPreferencesKey("calorie_goal")
    private val heightFtKey = intPreferencesKey("height_ft")
    private val heightInKey = doublePreferencesKey("height_in")
    private val weightKey = doublePreferencesKey("profile_weight_lb")
    private val ageKey = intPreferencesKey("age")
    private val sexKey = stringPreferencesKey("sex")
    private val proteinGoalKey = intPreferencesKey("protein_goal")
    private val fatGoalKey = intPreferencesKey("fat_goal")
    private val carbsGoalKey = intPreferencesKey("carbs_goal")

    val profile: Flow<Profile> = settingsStore.data.map { p ->
        Profile(
            calorieGoal = p[calorieGoalKey],
            heightFt = p[heightFtKey],
            heightIn = p[heightInKey],
            weightLb = p[weightKey],
            age = p[ageKey],
            sex = p[sexKey]?.let { runCatching { Sex.valueOf(it) }.getOrNull() },
            proteinGoal = p[proteinGoalKey],
            fatGoal = p[fatGoalKey],
            carbsGoal = p[carbsGoalKey],
        )
    }

    suspend fun currentProfile(): Profile = profile.first()

    private suspend fun <T> put(key: Preferences.Key<T>, value: T?) = settingsStore.edit {
        if (value == null) it.remove(key) else it[key] = value
    }

    suspend fun setCalorieGoal(v: Int?) = put(calorieGoalKey, v)
    suspend fun setProteinGoal(v: Int?) = put(proteinGoalKey, v)
    suspend fun setFatGoal(v: Int?) = put(fatGoalKey, v)
    suspend fun setCarbsGoal(v: Int?) = put(carbsGoalKey, v)
    suspend fun setHeight(ft: Int?, inches: Double?) {
        put(heightFtKey, ft)
        put(heightInKey, inches)
    }
    suspend fun setProfileWeight(v: Double?) = put(weightKey, v)
    suspend fun setAge(v: Int?) = put(ageKey, v)
    suspend fun setSex(v: Sex?) = put(sexKey, v?.name)
    suspend fun setProfile(p: Profile) {
        setCalorieGoal(p.calorieGoal)
        setProteinGoal(p.proteinGoal)
        setFatGoal(p.fatGoal)
        setCarbsGoal(p.carbsGoal)
        setHeight(p.heightFt, p.heightIn)
        setProfileWeight(p.weightLb)
        setAge(p.age)
        setSex(p.sex)
    }

    suspend fun setMode(mode: ThemeMode) = settingsStore.edit { it[modeKey] = mode.name }
    suspend fun setColor(argb: Int) = settingsStore.edit { it[colorKey] = accentToString(argb) }
    suspend fun setWallpaper(on: Boolean) = settingsStore.edit { it[wallpaperKey] = on }
    suspend fun setFoodEnabled(on: Boolean) = settingsStore.edit { it[foodEnabledKey] = on }
    suspend fun setProgressEnabled(on: Boolean) = settingsStore.edit { it[progressEnabledKey] = on }
    suspend fun setProgressBlur(on: Boolean) = settingsStore.edit { it[progressBlurKey] = on }
    suspend fun setDoorCodeEnabled(on: Boolean) = settingsStore.edit { it[doorCodeEnabledKey] = on }
    suspend fun setDoorCodePath(path: String?) = put(doorCodePathKey, path)
    suspend fun setWallpaperImage(path: String?) = put(wallpaperImageKey, path)
    suspend fun setDistanceUnit(unit: DistanceUnit) = settingsStore.edit { it[distanceUnitKey] = unit.name }
}
