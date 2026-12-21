package com.gymapp.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** A body-weight reading in pounds. */
@Entity(tableName = "body_weight", indices = [Index("date"), Index(value = ["uuid"], unique = true)])
data class BodyWeight(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val loggedAt: Long,
    val weightLb: Double,
)

@Entity(tableName = "meal", indices = [Index("date"), Index(value = ["uuid"], unique = true)])
data class Meal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val loggedAt: Long,
    val name: String,
    val photoPath: String?,
    val calories: Int,
    val fatG: Double,
    val proteinG: Double,
    val carbsG: Double,
    /** How many were eaten when logged as a scalable food (e.g. 3 eggs); the totals above include it. Null otherwise. */
    val quantity: Double? = null,
)

/** "Egg × 3" for a scalable meal, else the name. */
val Meal.displayName: String get() = quantity?.let { "${name.ifBlank { "Meal" }} × ${formatQuantity(it)}" } ?: name

/** "3", "1.5" — up to two decimals. */
fun formatQuantity(q: Double): String = com.gymapp.platform.fixed(q, 2).trimEnd('0').trimEnd('.')

/** Water (or another drink) in millilitres, with optional calories and creatine mixed in. */
@Entity(tableName = "water", indices = [Index("date"), Index(value = ["uuid"], unique = true)])
data class WaterLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val loggedAt: Long,
    val ml: Int,
    val calories: Int,
    @ColumnInfo(defaultValue = "0") val creatineG: Double = 0.0,
)

/** Whether a saved item logs as a meal or as a drink (water log). */
enum class SavedKind { FOOD, DRINK }

/** A food or drink the user eats regularly, saved so it can be logged again in one tap. */
@Entity(tableName = "saved_item", indices = [Index(value = ["uuid"], unique = true)])
data class SavedItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val kind: SavedKind,
    val name: String,
    val createdAt: Long,
    val calories: Int,
    /** Food only. */
    val fatG: Double = 0.0,
    val proteinG: Double = 0.0,
    val carbsG: Double = 0.0,
    /** Drink only. */
    val ml: Int = 0,
    val creatineG: Double = 0.0,
    /** Values are for one (e.g. one egg); logging it asks how many. */
    @ColumnInfo(defaultValue = "0") val scalable: Boolean = false,
    /** Dismissed with its X: no longer offered, and logging a meal of that name doesn't bring it back. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

@Dao
interface FoodDao {
    @Query("SELECT * FROM body_weight ORDER BY loggedAt") fun observeWeights(): Flow<List<BodyWeight>>
    @Query("SELECT * FROM meal ORDER BY loggedAt") fun observeMeals(): Flow<List<Meal>>
    @Query("SELECT * FROM water ORDER BY loggedAt") fun observeWater(): Flow<List<WaterLog>>

    @Query("SELECT * FROM body_weight") suspend fun allWeights(): List<BodyWeight>
    @Query("SELECT * FROM meal") suspend fun allMeals(): List<Meal>
    @Query("SELECT * FROM water") suspend fun allWater(): List<WaterLog>
    @Query("SELECT * FROM saved_item ORDER BY name COLLATE NOCASE") fun observeSaved(): Flow<List<SavedItem>>
    @Query("SELECT * FROM saved_item") suspend fun allSaved(): List<SavedItem>
    @Insert suspend fun insertSaved(s: SavedItem): Long
    @Query("DELETE FROM saved_item WHERE id = :id") suspend fun deleteSaved(id: Long)
    @Query("SELECT * FROM saved_item WHERE kind = 'FOOD' AND lower(trim(name)) = lower(trim(:name)) ORDER BY hidden LIMIT 1")
    suspend fun savedFoodNamed(name: String): SavedItem?
    @Update suspend fun updateSaved(s: SavedItem)
    @Query("DELETE FROM saved_item") suspend fun wipeSaved()

    @Insert suspend fun insertWeight(w: BodyWeight): Long
    @Insert suspend fun insertMeal(m: Meal): Long
    @Insert suspend fun insertWater(w: WaterLog): Long
    @Update suspend fun updateWeight(w: BodyWeight)
    @Update suspend fun updateMeal(m: Meal)
    @Update suspend fun updateWater(w: WaterLog)
    @Query("SELECT * FROM meal WHERE id = :id") suspend fun meal(id: Long): Meal?

    @Query("DELETE FROM body_weight WHERE id = :id") suspend fun deleteWeight(id: Long)
    @Query("DELETE FROM meal WHERE id = :id") suspend fun deleteMeal(id: Long)
    @Query("DELETE FROM water WHERE id = :id") suspend fun deleteWater(id: Long)

    @Query("DELETE FROM body_weight") suspend fun wipeWeights()
    @Query("DELETE FROM meal") suspend fun wipeMeals()
    @Query("DELETE FROM water") suspend fun wipeWater()
}
