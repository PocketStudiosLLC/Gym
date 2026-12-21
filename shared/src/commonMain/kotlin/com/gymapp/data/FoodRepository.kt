package com.gymapp.data

import com.gymapp.platform.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.LocalDate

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
        items.filter { !it.hidden }.sortedWith(
            compareByDescending<SavedItem> { count(it).takeIf { c -> c >= 2 } ?: 0 }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
        )
    }

    private fun uuid() = randomUuid()
    private fun now() = nowMillis()

    suspend fun addWeight(weightLb: Double) =
        dao.insertWeight(BodyWeight(uuid = uuid(), date = today(), loggedAt = now(), weightLb = weightLb))

    /**
     * Logs a meal. The values are for the whole meal, or with [quantity] (a scalable food) for one,
     * multiplied by it here.
     */
    suspend fun addMeal(
        name: String, photoPath: String?, calories: Int, fatG: Double, proteinG: Double, carbsG: Double,
        quantity: Double? = null,
    ): Long {
        val q = quantity ?: 1.0
        val id = dao.insertMeal(
            Meal(
                uuid = uuid(), date = today(), loggedAt = now(), name = name.trim(), photoPath = photoPath,
                calories = roundHalfUp(calories * q).toInt(), fatG = fatG * q, proteinG = proteinG * q, carbsG = carbsG * q,
                quantity = quantity,
            ),
        )
        autoSave(name, calories, fatG, proteinG, carbsG, scalable = quantity != null)
        return id
    }

    /**
     * A named meal becomes a saved food, or refreshes the saved food of that name with its latest values
     * (per one when [scalable]). A dismissed one is updated but stays hidden.
     */
    private suspend fun autoSave(name: String, calories: Int, fatG: Double, proteinG: Double, carbsG: Double, scalable: Boolean) {
        if (name.isBlank()) return
        val existing = dao.savedFoodNamed(name.trim())
        if (existing == null) saveFood(name, calories, fatG, proteinG, carbsG, scalable)
        else {
            val updated = existing.copy(calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG, scalable = scalable)
            if (updated != existing) dao.updateSaved(updated)
        }
    }

    suspend fun addWater(ml: Int, calories: Int, creatineG: Double) =
        dao.insertWater(WaterLog(uuid = uuid(), date = today(), loggedAt = now(), ml = ml, calories = calories, creatineG = creatineG))

    /** Saves a food (or brings back a dismissed one of that name with these values). */
    suspend fun saveFood(name: String, calories: Int, fatG: Double, proteinG: Double, carbsG: Double, scalable: Boolean = false) {
        val hidden = dao.savedFoodNamed(name.trim())?.takeIf { it.hidden }
        if (hidden != null) {
            dao.updateSaved(hidden.copy(hidden = false, calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG, scalable = scalable))
            return
        }
        dao.insertSaved(
            SavedItem(
                uuid = uuid(), kind = SavedKind.FOOD, name = name.trim(), createdAt = now(),
                calories = calories, fatG = fatG, proteinG = proteinG, carbsG = carbsG, scalable = scalable,
            ),
        )
    }

    suspend fun saveDrink(name: String, ml: Int, calories: Int, creatineG: Double) =
        dao.insertSaved(
            SavedItem(uuid = uuid(), kind = SavedKind.DRINK, name = name.trim(), createdAt = now(), calories = calories, ml = ml, creatineG = creatineG),
        )

    /**
     * Logs a saved item for today: a food becomes a meal ([quantity] of them for a scalable food),
     * a drink becomes a water entry.
     */
    suspend fun logSaved(item: SavedItem, quantity: Double? = null) = when (item.kind) {
        SavedKind.FOOD -> addMeal(
            item.name, null, item.calories, item.fatG, item.proteinG, item.carbsG,
            quantity = if (item.scalable) quantity ?: 1.0 else null,
        )
        SavedKind.DRINK -> addWater(item.ml, item.calories, item.creatineG)
    }

    suspend fun deleteSaved(item: SavedItem) = dao.deleteSaved(item.id)

    /** The X on a saved item: stop offering it. */
    suspend fun hideSaved(item: SavedItem) = dao.updateSaved(item.copy(hidden = true))

    suspend fun updateWeight(w: BodyWeight, weightLb: Double) = dao.updateWeight(w.copy(weightLb = weightLb))
    suspend fun updateWater(w: WaterLog, ml: Int, calories: Int, creatineG: Double) =
        dao.updateWater(w.copy(ml = ml, calories = calories, creatineG = creatineG))

    suspend fun meal(id: Long): Meal? = dao.meal(id)

    /**
     * Saves edits to a meal, keeping its date and time. A replaced or removed photo is deleted.
     * With [quantity], the values are for one and are multiplied by it.
     */
    suspend fun updateMeal(
        id: Long, name: String, photoPath: String?, calories: Int, fatG: Double, proteinG: Double, carbsG: Double,
        quantity: Double? = null,
    ) {
        val old = dao.meal(id) ?: return
        val q = quantity ?: 1.0
        dao.updateMeal(
            old.copy(
                name = name.trim(), photoPath = photoPath, calories = roundHalfUp(calories * q).toInt(),
                fatG = fatG * q, proteinG = proteinG * q, carbsG = carbsG * q, quantity = quantity,
            ),
        )
        if (old.photoPath != photoPath) photos.delete(old.photoPath)
        autoSave(name, calories, fatG, proteinG, carbsG, scalable = quantity != null)
    }

    suspend fun deleteWeight(w: BodyWeight) = dao.deleteWeight(w.id)
    suspend fun deleteWater(w: WaterLog) = dao.deleteWater(w.id)
    suspend fun deleteMeal(m: Meal) {
        dao.deleteMeal(m.id)
        photos.delete(m.photoPath)
    }
}
