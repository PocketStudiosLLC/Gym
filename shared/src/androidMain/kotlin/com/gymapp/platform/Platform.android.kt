package com.gymapp.platform

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import com.gymapp.data.GymDatabase
import com.gymapp.data.PhotoStore
import com.gymapp.data.openAndroidDatabase
import com.gymapp.timer.StopwatchState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.FileSystem
import okio.buffer
import okio.sink
import java.util.zip.Inflater

actual typealias PlatformContext = Context

actual val fileSystem: FileSystem = FileSystem.SYSTEM

actual val ioDispatcher: CoroutineDispatcher = Dispatchers.IO

actual fun createDatabase(ctx: PlatformContext): GymDatabase = openAndroidDatabase(ctx)

actual suspend fun <R> GymDatabase.transaction(block: suspend () -> R): R = withTransaction { block() }

// One store per file for the whole process, as DataStore requires.
private val Context.settingsStore by preferencesDataStore(name = "settings")
private val Context.timerStore by preferencesDataStore(name = "timer")

actual fun createDataStore(ctx: PlatformContext, name: String): DataStore<Preferences> = when (name) {
    "settings" -> ctx.applicationContext.settingsStore
    "timer" -> ctx.applicationContext.timerStore
    else -> error("Unknown store $name")
}

actual fun createPhotoStore(ctx: PlatformContext): PhotoStore = AndroidPhotoStore(ctx.applicationContext)

/** Set by the app module: starts or stops the stopwatch notification service. */
object StopwatchNotice {
    var sync: ((Context, StopwatchState?) -> Unit)? = null
}

actual fun syncStopwatchNotice(ctx: PlatformContext, state: StopwatchState?) {
    StopwatchNotice.sync?.invoke(ctx, state)
}

@Composable
actual fun rememberImagePicker(onCancel: () -> Unit, onPicked: (PickedImage) -> Unit): ImagePicker {
    val context = LocalContext.current
    val photos = remember { createPhotoStore(context) as AndroidPhotoStore }
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (ok && uri != null) onPicked(PickedImage(uri)) else onCancel()
    }
    fun launchCamera() {
        val uri = photos.newCameraUri()
        pendingCameraUri = uri.toString()
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) launchCamera() else onCancel() }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(PickedImage(uri.toString())) else onCancel()
    }
    return remember(takePicture, pickImage) {
        object : ImagePicker {
            override fun takePhoto() {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (granted) launchCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
            }

            override fun pickFromGallery() {
                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
    }
}

@Composable
actual fun rememberBackupFiles(): BackupFiles {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingWrite by remember { mutableStateOf<(suspend (BufferedSink) -> Unit)?>(null) }
    var pendingResult by remember { mutableStateOf<((Result<Boolean>) -> Unit)?>(null) }
    var pendingOpen by remember { mutableStateOf<((ByteArray?) -> Unit)?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        val write = pendingWrite
        val done = pendingResult
        pendingWrite = null
        pendingResult = null
        if (uri == null || write == null) {
            done?.invoke(Result.success(false))
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Couldn't open the file")
                    out.sink().buffer().use { write(it) }
                }
                true
            }
            done?.invoke(result)
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val done = pendingOpen
        pendingOpen = null
        if (uri == null) {
            done?.invoke(null)
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            done?.invoke(bytes)
        }
    }
    return remember(exportLauncher, openLauncher) {
        object : BackupFiles {
            override fun export(suggestedName: String, write: suspend (BufferedSink) -> Unit, onResult: (Result<Boolean>) -> Unit) {
                pendingWrite = write
                pendingResult = onResult
                exportLauncher.launch(suggestedName)
            }

            override fun open(onOpened: (ByteArray?) -> Unit) {
                pendingOpen = onOpened
                openLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
            }
        }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

@Composable
actual fun FullBrightness() {
    // Inside a dialog, its own window; otherwise the activity's.
    val view = LocalView.current
    val context = LocalContext.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: context.findActivity()?.window
    DisposableEffect(window) {
        val before = window?.attributes?.screenBrightness
        window?.attributes = window?.attributes?.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        onDispose {
            if (window != null && before != null) window.attributes = window.attributes.apply { screenBrightness = before }
        }
    }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

actual fun inflateRaw(data: ByteArray, size: Int): ByteArray {
    val inflater = Inflater(true)
    inflater.setInput(data)
    val out = ByteArray(size)
    var n = 0
    while (n < size && !inflater.finished()) {
        val r = inflater.inflate(out, n, size - n)
        if (r == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
        n += r
    }
    inflater.end()
    return out
}

actual fun firstDayOfWeek(): kotlinx.datetime.DayOfWeek =
    kotlinx.datetime.DayOfWeek(java.time.temporal.WeekFields.of(java.util.Locale.getDefault()).firstDayOfWeek.value)

actual fun argbImage(pixels: IntArray, width: Int, height: Int): androidx.compose.ui.graphics.ImageBitmap =
    android.graphics.Bitmap.createBitmap(pixels, width, height, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()

actual val numberImeOptions: androidx.compose.ui.text.input.PlatformImeOptions? = null

actual val wallpaperNeedsImage: Boolean = false
