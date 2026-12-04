package com.gymapp.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * A progress photo. The date is recorded when it's taken; title, muscle group and description are
 * optional. [weightLb] is the body weight known when it was taken (see [weightForPhoto]).
 */
@Entity(tableName = "progress_photo", indices = [Index("date"), Index(value = ["uuid"], unique = true)])
data class ProgressPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String,
    val date: LocalDate,
    val takenAt: Long,
    val photoPath: String,
    val title: String,
    val muscleGroup: MuscleGroup?,
    val description: String,
    val weightLb: Double?,
)

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress_photo ORDER BY takenAt DESC") fun observe(): Flow<List<ProgressPhoto>>
    @Query("SELECT * FROM progress_photo") suspend fun all(): List<ProgressPhoto>
    @Query("SELECT * FROM progress_photo WHERE id = :id") suspend fun photo(id: Long): ProgressPhoto?
    @Insert suspend fun insert(p: ProgressPhoto): Long
    @Update suspend fun update(p: ProgressPhoto)
    @Query("DELETE FROM progress_photo WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM progress_photo") suspend fun wipe()
}

/** Where a progress photo's weight came from. */
enum class WeightSource { WEIGH_IN, PROFILE }

data class PhotoWeight(val lb: Double, val source: WeightSource, val date: LocalDate?)

/**
 * The body weight for a photo taken on [date]: the last weigh-in from the Food tab that day, or else
 * the most recent one before it. With no weigh-ins, the weight in Settings > Data ([profileLb]).
 */
fun weightForPhoto(date: LocalDate, weights: List<BodyWeight>, profileLb: Double?): PhotoWeight? {
    val weighIn = weights.filter { it.date <= date }.maxWithOrNull(compareBy({ it.date }, { it.loggedAt }))
    return when {
        weighIn != null -> PhotoWeight(weighIn.weightLb, WeightSource.WEIGH_IN, weighIn.date)
        profileLb != null && profileLb > 0 -> PhotoWeight(profileLb, WeightSource.PROFILE, null)
        else -> null
    }
}

class ProgressRepository(db: GymDatabase, private val photos: PhotoStore) {
    private val dao = db.progressDao()

    val photosFlow: Flow<List<ProgressPhoto>> = dao.observe()

    suspend fun photo(id: Long): ProgressPhoto? = dao.photo(id)

    suspend fun add(photoPath: String, takenAt: Long, title: String, muscleGroup: MuscleGroup?, description: String, weightLb: Double?) =
        dao.insert(
            ProgressPhoto(
                uuid = UUID.randomUUID().toString(),
                date = Instant.ofEpochMilli(takenAt).atZone(ZoneId.systemDefault()).toLocalDate(),
                takenAt = takenAt,
                photoPath = photoPath,
                title = title.trim(),
                muscleGroup = muscleGroup,
                description = description.trim(),
                weightLb = weightLb,
            ),
        )

    suspend fun update(id: Long, title: String, muscleGroup: MuscleGroup?, description: String) {
        val old = dao.photo(id) ?: return
        dao.update(old.copy(title = title.trim(), muscleGroup = muscleGroup, description = description.trim()))
    }

    suspend fun delete(p: ProgressPhoto) {
        dao.delete(p.id)
        photos.delete(p.photoPath)
    }
}
