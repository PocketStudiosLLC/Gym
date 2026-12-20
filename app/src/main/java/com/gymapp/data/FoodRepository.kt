package com.gymapp.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.util.UUID

class FoodRepository(db: GymDatabase, private val photos: PhotoStore) {
    private val dao = db.foodDao()

    val weights: Flow<List<BodyWeight>> = dao.observeWeights()
    val meals: Flow<List<Meal>> = dao.observeMeals()
    val water: Flow<List<WaterLog>> = dao.observeWater()
    /**
     * Saved items, most-logged first: items logged two or more times by count (ties by name),
     * then everything logged once or never, alphabetically.
     * A food counts the meals logged under its name; a drink counts water entries with exactly its amounts.
     */
    val saved: Flow<List<SavedItem>> = combine(dao.observeSaved(), meals, water) { items, meals, water ->
        val mealCounts = meals.groupingBy { it.name.trim().lowercase() }.eachCount()
        val drinkCounts = water.groupingBy { Triple(it.ml, it.calories, it.creatineG) }.eachCount()
        fun count(i: SavedItem) = when (i.kind) {
            SavedKind.FOOD -> mealCounts[i.name.trim().lowercase()] ?: 0
            SavedKind.DRINK -> drinkCounts[Triple(i.ml, i.calories, i.creatineG)] ?: 0
        }
        items.sortedWith(
            compareByDescending<SavedItem> { count(it).takeIf { c -> c >= 2 } ?: 0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }

    private fun uuid() = UUID.randomUUID().toString()
    private fun now() = System.currentTimeMillis()

    suspend fun addWeight(weightLb: Double) =
        dao.insertWeight(BodyWeight(uuid = uuid(), date = LocalDate.now(), loggedAt = now(), weightLb = weightLb))

    suspend fun addMeal(name: String, photoPath: String?, calories: Int, fatG: Double, proteinG: Double, carbsG: Double): Long {
        val id = dao.insertMeal(
            Meal(
                uuid = uuid(), date = LocalDate.now(), loggedAt = now(), name = name.trim(), photoPath = photoPath,
                calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG,
            ),
        )
        autoSave(name, calories, fatG, proteinG, carbsG)
        return id
    }

    /** A named meal becomes a saved food, or refreshes the saved food of that name with its latest values. */
    private suspend fun autoSave(name: String, calories: Int, fatG: Double, proteinG: Double, carbsG: Double) {
        if (name.isBlank()) return
        val existing = dao.savedFoodNamed(name.trim())
        if (existing == null) saveFood(name, calories, fatG, proteinG, carbsG)
        else if (existing.calories != calories || existing.fatG != fatG || existing.proteinG != proteinG || existing.carbsG != carbsG)
            dao.updateSaved(existing.copy(calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG))
    }

    suspend fun addWater(ml: Int, calories: Int, creatineG: Double) =
        dao.insertWater(WaterLog(uuid = uuid(), date = LocalDate.now(), loggedAt = now(), ml = ml, calories = calories, creatineG = creatineG))

    suspend fun saveFood(name: String, calories: Int, fatG: Double, proteinG: Double, carbsG: Double) =
        dao.insertSaved(
            SavedItem(
                uuid = uuid(), kind = SavedKind.FOOD, name = name.trim(), createdAt = now(),
                calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG,
            ),
        )

    suspend fun saveDrink(name: String, ml: Int, calories: Int, creatineG: Double) =
        dao.insertSaved(
            SavedItem(uuid = uuid(), kind = SavedKind.DRINK, name = name.trim(), createdAt = now(), calories = calories, ml = ml, creatineG = creatineG),
        )

    /** Logs a saved item for today: a food becomes a meal, a drink becomes a water entry. */
    suspend fun logSaved(item: SavedItem) = when (item.kind) {
        SavedKind.FOOD -> addMeal(item.name, null, item.calories, item.fatG, item.proteinG, item.carbsG)
        SavedKind.DRINK -> addWater(item.ml, item.calories, item.creatineG)
    }

    suspend fun deleteSaved(item: SavedItem) = dao.deleteSaved(item.id)

    suspend fun updateWeight(w: BodyWeight, weightLb: Double) = dao.updateWeight(w.copy(weightLb = weightLb))
    suspend fun updateWater(w: WaterLog, ml: Int, calories: Int, creatineG: Double) =
        dao.updateWater(w.copy(ml = ml, calories = calories, creatineG = creatineG))

    suspend fun meal(id: Long): Meal? = dao.meal(id)

    /** Saves edits to a meal, keeping its date and time. A replaced or removed photo is deleted. */
    suspend fun updateMeal(id: Long, name: String, photoPath: String?, calories: Int, fatG: Double, proteinG: Double, carbsG: Double) {
        val old = dao.meal(id) ?: return
        dao.updateMeal(
            old.copy(name = name.trim(), photoPath = photoPath, calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG),
        )
        if (old.photoPath != photoPath) photos.delete(old.photoPath)
        autoSave(name, calories, fatG, proteinG, carbsG)
    }

    suspend fun deleteWeight(w: BodyWeight) = dao.deleteWeight(w.id)
    suspend fun deleteWater(w: WaterLog) = dao.deleteWater(w.id)
    suspend fun deleteMeal(m: Meal) {
        dao.deleteMeal(m.id)
        photos.delete(m.photoPath)
    }
}
