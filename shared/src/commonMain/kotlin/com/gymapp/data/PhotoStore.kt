package com.gymapp.data

import com.gymapp.platform.PickedImage
import com.gymapp.platform.fileSystem
import com.gymapp.platform.nowMillis
import okio.Path
import okio.Path.Companion.toPath

/**
 * Stores photos in app-private storage as compressed JPEGs: square for exercises and meals, full
 * shape for progress photos. Platforms supply the image decoding; file handling is shared.
 */
abstract class PhotoStore(
    /** Exercise, meal and progress photos. */
    photoDir: String,
    /**
     * The door code photo lives in its own folder, outside [photoDir], so backup clean-up never
     * removes it. Each new one gets a fresh name so the image cache never shows the old code.
     */
    doorCodeDir: String,
) {
    val photoDir: Path = photoDir.toPath().also { fileSystem.createDirectories(it) }
    val doorCodeDir: Path = doorCodeDir.toPath().also { fileSystem.createDirectories(it) }
    private var counter = 0

    /** Fixes rotation, center-crops to a square of [SIZE] px and saves it. Returns the path, or null. */
    abstract suspend fun importPhoto(image: PickedImage): String?

    /** Fixes rotation and scales the longer side to at most [maxSide] px, keeping the shape. */
    abstract suspend fun importFullPhoto(image: PickedImage, dir: Path = photoDir, maxSide: Int = FULL_SIZE): String?

    /** Removes temporary camera captures. */
    abstract fun clearCameraCache()

    suspend fun importDoorCode(image: PickedImage): String? = importFullPhoto(image, doorCodeDir)

    /** The background picture for Transparent mode on iOS (which can't show the phone's wallpaper). */
    val wallpaperDir: Path = this.photoDir.parent!!.resolve("wallpaper").also { fileSystem.createDirectories(it) }

    suspend fun importWallpaper(image: PickedImage): String? = importFullPhoto(image, wallpaperDir, WALLPAPER_SIZE)

    fun deleteWallpaper(path: String?) = deleteIn(wallpaperDir, path)

    /** A fresh file name; unique so image caches never show a stale photo after it's replaced. */
    fun newPhotoPath(dir: Path = photoDir, prefix: String = "photo"): Path = dir / "${prefix}_${nowMillis()}_${counter++}.jpg"

    fun saveDoorCodeBytes(bytes: ByteArray): String = write(newPhotoPath(doorCodeDir, "door_code"), bytes)

    fun deleteDoorCode(path: String?) = deleteIn(doorCodeDir, path)

    /** Saves raw JPEG bytes (used by backup import). */
    fun saveBytes(bytes: ByteArray): String = write(newPhotoPath(), bytes)

    fun readBytes(path: String): ByteArray? = runCatching { fileSystem.read(path.toPath()) { readByteArray() } }.getOrNull()

    fun delete(path: String?) = deleteIn(photoDir, path)

    fun deleteAll() {
        runCatching { fileSystem.list(photoDir).forEach { fileSystem.delete(it) } }
    }

    /** Photo files not in [keep] (by path). */
    fun deleteAllExcept(keep: Set<String>) {
        runCatching { fileSystem.list(photoDir).filter { it.toString() !in keep }.forEach { fileSystem.delete(it) } }
    }

    private fun write(path: Path, bytes: ByteArray): String {
        fileSystem.write(path) { write(bytes) }
        return path.toString()
    }

    private fun deleteIn(dir: Path, path: String?) {
        if (path == null) return
        val p = path.toPath()
        if (p.parent == dir) runCatching { fileSystem.delete(p) }
    }

    companion object {
        const val SIZE = 512
        const val FULL_SIZE = 1600
        const val WALLPAPER_SIZE = 2600
    }
}
