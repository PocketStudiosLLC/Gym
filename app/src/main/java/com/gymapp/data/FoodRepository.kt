package com.gymapp.data

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

class FoodRepository(db: GymDatabase, private val photos: PhotoStore) {
    private val dao = db.foodDao()

    val weights: Flow<List<BodyWeight>> = dao.observeWeights()
    val meals: Flow<List<Meal>> = dao.observeMeals()
    val water: Flow<List<WaterLog>> = dao.observeWater()
    val saved: Flow<List<SavedItem>> = dao.observeSaved()

    private fun uuid() = UUID.randomUUID().toString()
    private fun now() = System.currentTimeMillis()

    suspend fun addWeight(weightLb: Double) =
        dao.insertWeight(BodyWeight(uuid = uuid(), date = LocalDate.now(), loggedAt = now(), weightLb = weightLb))

    suspend fun addMeal(name: String, photoPath: String?, calories: Int, fatG: Double, proteinG: Double, carbsG: Double) =
        dao.insertMeal(
            Meal(
                uuid = uuid(), date = LocalDate.now(), loggedAt = now(), name = name.trim(), photoPath = photoPath,
                calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG,
            ),
        )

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
    }

    suspend fun deleteWeight(w: BodyWeight) = dao.deleteWeight(w.id)
    suspend fun deleteWater(w: WaterLog) = dao.deleteWater(w.id)
    suspend fun deleteMeal(m: Meal) {
        dao.deleteMeal(m.id)
        photos.delete(m.photoPath)
    }
}
