package com.gymapp.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.gymapp.data.PhotoStore
import kotlinx.coroutines.withContext
import okio.Path
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

class AndroidPhotoStore(private val context: Context) : PhotoStore(
    photoDir = File(context.filesDir, "photos").absolutePath,
    doorCodeDir = File(context.filesDir, "door_code").absolutePath,
) {
    /** A fresh content Uri the camera app can write a full-size capture into. */
    fun newCameraUri(): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    override fun clearCameraCache() {
        File(context.cacheDir, "camera").listFiles()?.forEach { it.delete() }
    }

    override suspend fun importPhoto(image: PickedImage): String? = withContext(ioDispatcher) {
        runCatching {
            val uri = Uri.parse(image.ref)
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SIZE) sample *= 2
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null

            val rotation = resolver.openInputStream(uri)?.use(::rotationOf) ?: 0f
            saveBitmap(cropSquare(decoded, rotation), 85, newPhotoPath())
        }.getOrNull()
    }

    override suspend fun importFullPhoto(image: PickedImage, dir: Path, maxSide: Int): String? = withContext(ioDispatcher) {
        runCatching {
            val uri = Uri.parse(image.ref)
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null

            val rotation = resolver.openInputStream(uri)?.use(::rotationOf) ?: 0f
            val scale = min(1f, maxSide.toFloat() / max(decoded.width, decoded.height))
            val m = Matrix().apply {
                postScale(scale, scale)
                postRotate(rotation)
            }
            val prefix = if (dir == doorCodeDir) "door_code" else "photo"
            saveBitmap(Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true), 90, newPhotoPath(dir, prefix))
        }.getOrNull()
    }

    private fun rotationOf(stream: InputStream): Float =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    private fun cropSquare(src: Bitmap, rotation: Float): Bitmap {
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val scale = SIZE.toFloat() / max(side, 1)
        val m = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        return Bitmap.createBitmap(src, x, y, side, side, m, true)
    }

    private fun saveBitmap(bmp: Bitmap, quality: Int, path: Path): String {
        val file = path.toFile()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        return file.absolutePath
    }
}
