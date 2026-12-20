package com.gymapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.gymapp.data.GymDatabase
import com.gymapp.data.PhotoStore
import com.gymapp.timer.StopwatchState
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.datetime.DayOfWeek
import okio.FileSystem
import okio.Path.Companion.toPath
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.Foundation.NSCalendar
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIScreen
import platform.zlib.Z_FINISH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream
import platform.zlib.zlibVersion

/** iOS needs no context object; everything lives in the app's own folders. */
actual abstract class PlatformContext

object IosContext : PlatformContext()

actual val fileSystem: FileSystem = FileSystem.SYSTEM

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

/** The app's Documents folder (private to the app; backed up by iCloud/Finder backups). */
fun documentsDir(): String {
    val url = NSFileManager.defaultManager.URLForDirectory(NSDocumentDirectory, NSUserDomainMask, null, true, null)
    return requireNotNull(url?.path) { "No Documents folder" }
}

actual fun createDatabase(ctx: PlatformContext): GymDatabase =
    Room.databaseBuilder<GymDatabase>(name = "${documentsDir()}/gym.db")
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

actual suspend fun <R> GymDatabase.transaction(block: suspend () -> R): R =
    useWriterConnection { it.immediateTransaction { block() } }

actual fun createDataStore(ctx: PlatformContext, name: String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath(produceFile = { "${documentsDir()}/datastore/$name.preferences_pb".toPath() })

actual fun createPhotoStore(ctx: PlatformContext): PhotoStore = IosPhotoStore(documentsDir())

/** No ongoing notification on iOS; the stopwatch shows inside the app. */
actual fun syncStopwatchNotice(ctx: PlatformContext, state: StopwatchState?) = Unit

/** iOS has no Back button; screens have their own close and back buttons. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
actual fun FullBrightness() {
    DisposableEffect(Unit) {
        val screen = UIScreen.mainScreen
        val before = screen.brightness
        screen.brightness = 1.0
        onDispose { screen.brightness = before }
    }
}

actual fun inflateRaw(data: ByteArray, size: Int): ByteArray {
    val out = ByteArray(size)
    if (size == 0) return out
    require(data.isNotEmpty()) { "Empty zip entry" }
    memScoped {
        val stream = alloc<z_stream>()
        data.usePinned { input ->
            out.usePinned { output ->
                stream.next_in = input.addressOf(0).reinterpret()
                stream.avail_in = data.size.convert()
                stream.next_out = output.addressOf(0).reinterpret()
                stream.avail_out = size.convert()
                // -15: raw DEFLATE, no zlib header (as stored in zip files).
                check(inflateInit2_(stream.ptr, -15, zlibVersion()?.toKString(), sizeOf<z_stream>().convert()) == Z_OK) { "inflate init failed" }
                val result = inflate(stream.ptr, Z_FINISH)
                inflateEnd(stream.ptr)
                check(result == Z_STREAM_END) { "Damaged zip entry" }
            }
        }
    }
    return out
}

actual fun firstDayOfWeek(): DayOfWeek {
    // NSCalendar counts 1 = Sunday … 7 = Saturday; ISO counts 1 = Monday … 7 = Sunday.
    val weekday = NSCalendar.currentCalendar.firstWeekday.toInt()
    return DayOfWeek(if (weekday == 1) 7 else weekday - 1)
}

actual fun argbImage(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    // ARGB ints laid out little-endian are B, G, R, A bytes.
    val bytes = ByteArray(pixels.size * 4)
    for (i in pixels.indices) {
        val p = pixels[i]
        bytes[i * 4] = (p and 0xFF).toByte()
        bytes[i * 4 + 1] = (p shr 8 and 0xFF).toByte()
        bytes[i * 4 + 2] = (p shr 16 and 0xFF).toByte()
        bytes[i * 4 + 3] = (p ushr 24).toByte()
    }
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
    return Image.makeRaster(info, bytes, width * 4).toComposeImageBitmap()
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
actual val numberImeOptions: androidx.compose.ui.text.input.PlatformImeOptions? =
    androidx.compose.ui.text.input.PlatformImeOptions {
        keyboardType(platform.UIKit.UIKeyboardTypeNumbersAndPunctuation)
    }

actual val wallpaperNeedsImage: Boolean = true
