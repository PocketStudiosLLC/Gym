package com.gymapp.platform

import androidx.compose.runtime.Composable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.gymapp.data.GymDatabase
import com.gymapp.data.PhotoStore
import com.gymapp.timer.StopwatchState
import okio.BufferedSink
import okio.FileSystem
import okio.Path.Companion.toPath

/** What platform code needs to reach storage: the Android Context, or nothing on iOS. */
expect abstract class PlatformContext

expect val fileSystem: FileSystem

fun fileExists(path: String?): Boolean =
    path != null && runCatching { fileSystem.exists(path.toPath()) }.getOrDefault(false)

fun randomUuid(): String = kotlin.uuid.Uuid.random().toString()

/** The app's database, opened (and migrated) the platform's way. */
expect fun createDatabase(ctx: PlatformContext): GymDatabase

/** Runs [block] in a database write transaction. */
expect suspend fun <R> GymDatabase.transaction(block: suspend () -> R): R

/** Preferences stores, at the same files the app has always used. */
expect fun createDataStore(ctx: PlatformContext, name: String): DataStore<Preferences>

expect fun createPhotoStore(ctx: PlatformContext): PhotoStore

/** Shows the running stopwatch outside the app (Android: ongoing notification), or clears it. */
expect fun syncStopwatchNotice(ctx: PlatformContext, state: StopwatchState?)

/** A picked or captured image waiting to be imported: an Android content Uri, or an iOS temp file path. */
class PickedImage(val ref: String)

interface ImagePicker {
    /** Opens the camera (asking for permission first if needed). */
    fun takePhoto()

    /** Opens the photo library. */
    fun pickFromGallery()
}

@Composable
expect fun rememberImagePicker(onCancel: () -> Unit = {}, onPicked: (PickedImage) -> Unit): ImagePicker

interface BackupFiles {
    /**
     * Lets the user choose where to save [suggestedName], then calls [write] with a sink for it.
     * [onResult] gets true once saved, false if the user cancelled, or the error.
     */
    fun export(suggestedName: String, write: suspend (BufferedSink) -> Unit, onResult: (Result<Boolean>) -> Unit)

    /** Lets the user pick a backup file and gives its bytes, or null if cancelled. */
    fun open(onOpened: (ByteArray?) -> Unit)
}

@Composable
expect fun rememberBackupFiles(): BackupFiles

/** Handles the system Back gesture/button while [enabled] (no-op on iOS). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Turns the screen to full brightness while in composition (for scanning the door code). */
@Composable
expect fun FullBrightness()

/** Inflates raw DEFLATE data (zip entries) to [size] bytes. */
expect fun inflateRaw(data: ByteArray, size: Int): ByteArray

/**
 * True where the app can't show the phone's wallpaper behind itself (iOS), so Transparent mode
 * shows a picture the user picks instead.
 */
expect val wallpaperNeedsImage: Boolean

/** For blocking file and image work. */
expect val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher

/** What to hand Coil for a photo saved at [path]. */
fun photoModel(path: String): Any = okio.Path.Companion.run { path.toPath() }

/** An image from ARGB pixels (unpremultiplied), row by row. */
expect fun argbImage(pixels: IntArray, width: Int, height: Int): androidx.compose.ui.graphics.ImageBitmap

/**
 * iOS's number pads have no return key, so there'd be no way to close them; iOS gets the
 * numbers-and-punctuation keyboard instead, which has one. Null (the plain pad) on Android.
 */
expect val numberImeOptions: androidx.compose.ui.text.input.PlatformImeOptions?

/** Keyboard options for a number box: [type] is Number or Decimal. */
fun numberKeyboard(
    type: androidx.compose.ui.text.input.KeyboardType,
    imeAction: androidx.compose.ui.text.input.ImeAction = androidx.compose.ui.text.input.ImeAction.Default,
) = androidx.compose.foundation.text.KeyboardOptions(keyboardType = type, imeAction = imeAction, platformImeOptions = numberImeOptions)
