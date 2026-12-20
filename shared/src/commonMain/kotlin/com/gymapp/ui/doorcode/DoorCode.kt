package com.gymapp.ui.doorcode

import com.gymapp.platform.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.gymapp.LocalAppContainer
import com.gymapp.data.AppSettings
import kotlinx.coroutines.launch

/**
 * Settings > Data, under the Door code switch: the saved code (tap to preview it) and buttons to
 * take a photo of it or pick one from the gallery, or remove it.
 */
@Composable
fun DoorCodeSettings(modifier: Modifier = Modifier) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.settings.collectAsState(initial = AppSettings())
    val path = settings.doorCodePath?.takeIf { fileExists(it) }
    var importing by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }

    val picker = rememberImagePicker { image ->
        importing = true
        scope.launch {
            val saved = app.photos.importDoorCode(image)
            app.photos.clearCameraCache()
            if (saved != null) {
                val old = app.settings.current().doorCodePath
                app.settings.setDoorCodePath(saved)
                app.photos.deleteDoorCode(old)
            }
            importing = false
        }
    }

    Column(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (path != null) Color.White else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(enabled = path != null) { preview = true },
            contentAlignment = Alignment.Center,
        ) {
            when {
                importing -> CircularProgressIndicator()
                path != null -> AsyncImage(
                    model = photoModel(path),
                    contentDescription = "Door code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                )
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.QrCode2, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Add a photo of the barcode or QR code you scan to get into the gym",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { picker.takePhoto() },
                enabled = !importing,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.PhotoCamera, null)
                Spacer(Modifier.width(8.dp))
                Text(if (path == null) "Take Photo" else "Retake")
            }
            OutlinedButton(
                onClick = { picker.pickFromGallery() },
                enabled = !importing,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Image, null)
                Spacer(Modifier.width(8.dp))
                Text("Upload")
            }
        }
        if (path != null) {
            TextButton(onClick = {
                scope.launch {
                    app.settings.setDoorCodePath(null)
                    app.photos.deleteDoorCode(path)
                }
            }) {
                Icon(Icons.Default.Delete, null)
                Spacer(Modifier.width(8.dp))
                Text("Remove door code")
            }
        }
    }

    if (preview && path != null) DoorCodeDialog(path, onDismiss = { preview = false })
}

/**
 * The door code popped out in the middle of the screen on white, ready to scan. The screen goes to
 * full brightness while it's open, which scanners need, and back when it closes. Tap anywhere to close.
 */
@Composable
fun DoorCodeDialog(path: String?, onDismiss: () -> Unit) {
    FullBrightness()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The dialog has its own window on top; give it full brightness too.
        FullBrightness()
        Box(
            Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .clickable(onClick = onDismiss)
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (path != null && fileExists(path)) {
                AsyncImage(
                    model = photoModel(path),
                    contentDescription = "Door code",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
                )
            } else {
                Text(
                    "No door code yet.\nAdd one in Settings > Data > Door code.",
                    color = Color.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 32.dp),
                )
            }
        }
    }
}
