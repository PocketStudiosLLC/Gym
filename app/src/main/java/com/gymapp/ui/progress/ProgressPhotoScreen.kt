package com.gymapp.ui.progress

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gymapp.container
import com.gymapp.data.AppSettings
import com.gymapp.data.MuscleGroup
import com.gymapp.data.Profile
import com.gymapp.data.WeightSource
import com.gymapp.data.weightForPhoto
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatWeight
import com.gymapp.ui.common.write
import com.gymapp.ui.day.ConfirmDialog
import com.gymapp.ui.food.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/**
 * Take Progress Photo: opens the camera straight away, then lets the user add an optional title,
 * muscle group and description. The date and time are recorded automatically and the weight comes
 * from the Food tab's weigh-ins (or the weight in Settings). With [photoId], edits that photo's details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressPhotoScreen(photoId: Long? = null, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.container
    val scope = rememberCoroutineScope()
    val settings by app.settings.settings.collectAsState(initial = AppSettings())
    val weights by app.food.weights.collectAsState(initial = emptyList())
    val profile by app.settings.profile.collectAsState(initial = Profile())

    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var takenAt by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    var title by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var description by rememberSaveable { mutableStateOf("") }
    var pendingCameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraStarted by rememberSaveable { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var loaded by rememberSaveable { mutableStateOf(photoId == null) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(photoId) {
        if (photoId == null || loaded) return@LaunchedEffect
        val p = app.progress.photo(photoId)
        if (p == null) { onDone(); return@LaunchedEffect }
        photo = p.photoPath
        takenAt = p.takenAt
        title = p.title
        group = p.muscleGroup
        description = p.description
        loaded = true
    }

    val date = Instant.ofEpochMilli(takenAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val weight = weightForPhoto(date, weights, profile.weightLb)

    /** New photo: replacing it (retake) deletes the earlier capture, which was never saved. */
    fun setPhoto(path: String) {
        if (photoId == null) app.photos.delete(photo)
        photo = path
        takenAt = System.currentTimeMillis()
        revealed = false
    }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri?.let(Uri::parse)
        pendingCameraUri = null
        if (ok && uri != null) {
            importing = true
            scope.launch {
                val path = withContext(Dispatchers.IO) { app.photos.importFullPhoto(uri) }
                importing = false
                app.photos.clearCameraCache()
                if (path != null) setPhoto(path) else if (photo == null) onDone()
            }
        } else if (photo == null) {
            onDone() // Backed out of the camera without a photo: nothing to add.
        }
    }
    fun launchCamera() {
        val uri = app.photos.newCameraUri()
        pendingCameraUri = uri.toString()
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera() else if (photo == null) onDone()
    }
    fun openCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(Unit) {
        if (photoId == null && !cameraStarted) {
            cameraStarted = true
            openCamera()
        }
    }

    fun cancel() {
        if (photoId == null) app.photos.delete(photo)
        onDone()
    }
    BackHandler { cancel() }

    val canSave = loaded && photo != null && !saving && !importing
    fun save() {
        val path = photo ?: return
        saving = true
        scope.launch {
            app.write {
                if (photoId == null) app.progress.add(path, takenAt, title, group, description, weight?.lb)
                else app.progress.update(photoId, title, group, description)
            }
            onDone()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (photoId == null) "Progress Photo" else "Edit Progress Photo") },
                navigationIcon = { IconButton(onClick = ::cancel) { Icon(Icons.Default.Close, "Cancel") } },
                actions = {
                    if (photoId != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete photo") }
                    TextButton(enabled = canSave, onClick = ::save) { Text("Save") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val blurred = settings.progressBlur && !revealed
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f), contentAlignment = Alignment.Center) {
                val path = photo
                when {
                    importing -> CircularProgressIndicator()
                    path != null -> {
                        ProgressImage(
                            path = path,
                            blurred = blurred,
                            contentDescription = title.ifBlank { "Progress photo" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(enabled = settings.progressBlur) { revealed = !revealed },
                        )
                        if (settings.progressBlur) {
                            FilledTonalIconButton(
                                onClick = { revealed = !revealed },
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                            ) {
                                Icon(
                                    if (revealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (revealed) "Blur photo" else "Show photo",
                                )
                            }
                        }
                    }
                }
            }
            if (photoId == null) {
                OutlinedButton(onClick = ::openCamera, enabled = !importing, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PhotoCamera, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (photo == null) "Take Photo" else "Retake")
                }
            }

            InfoRow(Icons.Default.CalendarToday, "${formatDay(date)} · ${formatTime(takenAt)}")
            InfoRow(
                Icons.Default.MonitorWeight,
                when {
                    weight == null -> "No weight logged — add a weigh-in on the Food tab"
                    weight.source == WeightSource.WEIGH_IN && weight.date == date -> "${formatWeight(weight.lb)} lb · weigh-in that day"
                    weight.source == WeightSource.WEIGH_IN -> "${formatWeight(weight.lb)} lb · last weigh-in, ${formatDay(weight.date!!)}"
                    else -> "${formatWeight(weight.lb)} lb · from Settings"
                },
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Title (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            MuscleGroupField(group, onChange = { group = it })
            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(1000) },
                label = { Text("Description (optional)") },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = ::save, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete photo?",
            message = "This progress photo will be deleted. This can't be undone.",
            confirmLabel = "Delete",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    app.write { app.progress.photo(photoId!!)?.let { app.progress.delete(it) } }
                    onDone()
                }
            },
        )
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MuscleGroupField(selected: MuscleGroup?, onChange: (MuscleGroup?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = selected?.label ?: "None",
            onValueChange = {},
            readOnly = true,
            label = { Text("Muscle group (optional)") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("None") }, onClick = { onChange(null); open = false })
            MuscleGroup.alphabetical.forEach { g ->
                DropdownMenuItem(text = { Text(g.label) }, onClick = { onChange(g); open = false })
            }
        }
    }
}
