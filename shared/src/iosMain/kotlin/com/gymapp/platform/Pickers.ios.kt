package com.gymapp.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.BufferedSink
import okio.Path.Companion.toPath
import okio.buffer
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeZIP
import platform.darwin.NSObject

/** The view controller on top, to present pickers from. */
internal fun topViewController(): UIViewController? {
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (vc?.presentedViewController != null) vc = vc.presentedViewController
    return vc
}

// ------------------------------------------------------------------ photos

@Composable
actual fun rememberImagePicker(onCancel: () -> Unit, onPicked: (PickedImage) -> Unit): ImagePicker {
    val picked by rememberUpdatedState(onPicked)
    val cancelled by rememberUpdatedState(onCancel)
    return remember { IosImagePicker({ picked(it) }, { cancelled() }) }
}

private class IosImagePicker(
    private val onPicked: (PickedImage) -> Unit,
    private val onCancel: () -> Unit,
) : ImagePicker {
    // UIKit holds delegates weakly; this keeps it alive as long as the picker is remembered.
    private val delegate = object : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
        override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
            val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
            picker.dismissViewControllerAnimated(true, null)
            val data = image?.let { UIImageJPEGRepresentation(it, 0.95) }
            if (data == null) {
                onCancel()
                return
            }
            // Saved with its orientation; the photo store applies it when drawing.
            val path = "${pickedDir()}/pick_${nowMillis()}.jpg"
            fileSystem.write(path.toPath()) { write(data.toByteArray()) }
            onPicked(PickedImage(path))
        }

        override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
            picker.dismissViewControllerAnimated(true, null)
            onCancel()
        }
    }

    private fun present(source: UIImagePickerControllerSourceType) {
        if (!UIImagePickerController.isSourceTypeAvailable(source)) {
            onCancel()
            return
        }
        val picker = UIImagePickerController()
        picker.sourceType = source
        picker.delegate = delegate
        topViewController()?.presentViewController(picker, true, null) ?: onCancel()
    }

    // The system asks for camera access the first time (text from NSCameraUsageDescription).
    override fun takePhoto() = present(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)

    override fun pickFromGallery() = present(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary)
}

// ------------------------------------------------------------------ backups

@Composable
actual fun rememberBackupFiles(): BackupFiles {
    val scope = rememberCoroutineScope()
    return remember { IosBackupFiles(scope) }
}

private class IosBackupFiles(private val scope: CoroutineScope) : BackupFiles {
    private var pending: ((List<NSURL>?) -> Unit)? = null

    private val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
        override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
            pending?.invoke(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
            pending = null
        }

        override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
            pending?.invoke(null)
            pending = null
        }
    }

    private fun present(picker: UIDocumentPickerViewController, onDone: (List<NSURL>?) -> Unit) {
        pending = onDone
        picker.delegate = delegate
        val top = topViewController()
        if (top == null) {
            pending = null
            onDone(null)
        } else {
            top.presentViewController(picker, true, null)
        }
    }

    override fun export(suggestedName: String, write: suspend (BufferedSink) -> Unit, onResult: (Result<Boolean>) -> Unit) {
        scope.launch {
            // Build the zip in a temp file named as it should be saved, then let the user choose where it goes.
            val path = "${pickedDir()}/$suggestedName"
            val built = runCatching {
                withContext(ioDispatcher) {
                    val sink = fileSystem.sink(path.toPath()).buffer()
                    try {
                        write(sink)
                    } finally {
                        sink.close()
                    }
                }
            }
            built.exceptionOrNull()?.let {
                onResult(Result.failure(it))
                return@launch
            }
            val picker = UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true)
            present(picker) { urls ->
                runCatching { fileSystem.delete(path.toPath()) }
                onResult(Result.success(!urls.isNullOrEmpty()))
            }
        }
    }

    override fun open(onOpened: (ByteArray?) -> Unit) {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeZIP, UTTypeData), asCopy = true)
        present(picker) { urls ->
            val url = urls?.firstOrNull()
            if (url == null) {
                onOpened(null)
                return@present
            }
            scope.launch {
                val bytes = withContext(ioDispatcher) { NSData.dataWithContentsOfURL(url)?.toByteArray() }
                onOpened(bytes)
            }
        }
    }
}
