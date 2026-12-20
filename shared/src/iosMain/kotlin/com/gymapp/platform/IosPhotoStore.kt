package com.gymapp.platform

import com.gymapp.data.PhotoStore
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.withContext
import okio.Path
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.create
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.posix.memcpy
import kotlin.math.max
import kotlin.math.min

class IosPhotoStore(root: String) : PhotoStore(
    photoDir = "$root/photos",
    doorCodeDir = "$root/door_code",
) {
    override suspend fun importPhoto(image: PickedImage): String? = withContext(ioDispatcher) {
        runCatching {
            val src = UIImage.imageWithContentsOfFile(image.ref) ?: return@runCatching null
            val (w, h) = src.size.useContents { width to height }
            if (w <= 0 || h <= 0) return@runCatching null
            // Center-crop to a square of SIZE px. Drawing applies the photo's orientation.
            val side = min(w, h)
            val scale = SIZE / side
            val out = render(SIZE.toDouble(), SIZE.toDouble()) {
                src.drawInRect(CGRectMake(-(w - side) / 2 * scale, -(h - side) / 2 * scale, w * scale, h * scale))
            }
            save(out, 0.85, newPhotoPath())
        }.getOrNull()
    }

    override suspend fun importFullPhoto(image: PickedImage, dir: Path, maxSide: Int): String? = withContext(ioDispatcher) {
        runCatching {
            val src = UIImage.imageWithContentsOfFile(image.ref) ?: return@runCatching null
            val (w, h) = src.size.useContents { width to height }
            if (w <= 0 || h <= 0) return@runCatching null
            val scale = min(1.0, maxSide / max(w, h))
            val out = render(w * scale, h * scale) { src.drawInRect(CGRectMake(0.0, 0.0, w * scale, h * scale)) }
            val prefix = if (dir == doorCodeDir) "door_code" else "photo"
            save(out, 0.9, newPhotoPath(dir, prefix))
        }.getOrNull()
    }

    override fun clearCameraCache() {
        val fm = NSFileManager.defaultManager
        val dir = pickedDir()
        fm.contentsOfDirectoryAtPath(dir, null)?.forEach { fm.removeItemAtPath("$dir/$it", null) }
    }

    private fun render(width: Double, height: Double, draw: () -> Unit): UIImage {
        val format = UIGraphicsImageRendererFormat.defaultFormat().apply {
            scale = 1.0 // sizes are pixels, not points
            opaque = true
        }
        return UIGraphicsImageRenderer(size = CGSizeMake(width, height), format = format).imageWithActions { draw() }
    }

    private fun save(image: UIImage, quality: Double, path: Path): String? {
        val data = UIImageJPEGRepresentation(image, quality) ?: return null
        fileSystem.write(path) { write(data.toByteArray()) }
        return path.toString()
    }
}

/** Where picked and captured images wait before they are imported. */
internal fun pickedDir(): String =
    (NSTemporaryDirectory().trimEnd('/') + "/picked").also {
        NSFileManager.defaultManager.createDirectoryAtPath(it, true, null, null)
    }

internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
