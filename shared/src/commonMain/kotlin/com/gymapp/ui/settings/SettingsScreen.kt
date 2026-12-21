package com.gymapp.ui.settings

import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Image
import com.gymapp.platform.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import com.gymapp.ui.doorcode.DoorCodeSettings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Switch
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.saveable.rememberSaveable
import com.gymapp.ui.routine.ManageRoutines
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gymapp.backup.BackupException
import com.gymapp.data.DistanceUnit
import androidx.compose.material.icons.filled.Straighten
import com.gymapp.backup.ImportMode
import com.gymapp.backup.ParsedBackup
import com.gymapp.LocalAppContainer
import com.gymapp.data.AppSettings
import com.gymapp.data.ThemeMode
import com.gymapp.ui.common.write
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onNewRoutine: () -> Unit, onEditRoutine: (Long) -> Unit, onSchedule: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(SettingsTab.COLORS) }
    val app = LocalAppContainer.current
    val settings by app.settings.settings.collectAsState(initial = AppSettings())
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<ParsedBackup?>(null) }
    var confirmReplace by remember { mutableStateOf(false) }

    fun errorText(t: Throwable) = (t as? BackupException)?.message ?: "Something went wrong: ${t.message ?: t::class.simpleName}"

    val files = rememberBackupFiles()
    fun export() {
        files.export(
            "gymapp-backup-${today()}.zip",
            write = { sink -> app.write { app.backup.export(sink) } },
        ) { result ->
            busy = null
            result.onSuccess { saved -> if (saved) scope.launch { snackbar.showSnackbar("Backup saved") } }
                .onFailure { scope.launch { snackbar.showSnackbar(errorText(it)) } }
        }
        busy = "Exporting…"
    }
    fun import() {
        files.open { bytes ->
            if (bytes == null) return@open
            busy = "Reading backup…"
            scope.launch {
                val result = runCatching { app.backup.read(bytes) }
                busy = null
                result.onSuccess { pendingImport = it }.onFailure { snackbar.showSnackbar(errorText(it)) }
            }
        }
    }

    fun runImport(backup: ParsedBackup, mode: ImportMode) {
        pendingImport = null
        confirmReplace = false
        busy = "Importing…"
        scope.launch {
            val result = runCatching { app.write { app.backup.import(backup, mode) } }
            busy = null
            snackbar.showSnackbar(result.fold({ "Import complete" }, ::errorText))
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
      Column(Modifier.fillMaxSize().padding(padding)) {
        TabRow(selectedTabIndex = tab.ordinal, containerColor = MaterialTheme.colorScheme.background) {
            SettingsTab.entries.forEach { t ->
                Tab(
                    selected = tab == t,
                    onClick = { tab = t },
                    text = { Text(t.label) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when (tab) {
        SettingsTab.ROUTINES -> ManageRoutines(onNewRoutine = onNewRoutine, onEditRoutine = onEditRoutine, onSchedule = onSchedule)
        SettingsTab.COLORS -> Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Mode", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light").forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = settings.mode == mode,
                            onClick = { scope.launch { app.settings.setMode(mode) } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                // Background: the solid one for the mode above, or Transparent: the user's own picture
                // behind the app if they've uploaded one, otherwise the phone's wallpaper.
                val solid = if (settings.mode == ThemeMode.DARK) "Dark background" else "Light background"
                // iOS apps can't see the phone's wallpaper, so Transparent there needs a picture.
                val backgroundPicker = rememberImagePicker { image ->
                    scope.launch {
                        val path = app.photos.importWallpaper(image) ?: return@launch
                        app.photos.clearCameraCache()
                        val old = app.settings.current().wallpaperImage
                        app.settings.setWallpaperImage(path)
                        app.photos.deleteWallpaper(old)
                        app.settings.setWallpaper(true)
                    }
                }
                val hasBackground = fileExists(settings.wallpaperImage)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to solid, true to "Transparent").forEachIndexed { i, (wallpaper, label) ->
                        SegmentedButton(
                            selected = settings.wallpaper == wallpaper,
                            onClick = {
                                if (wallpaper && wallpaperNeedsImage && !hasBackground) {
                                    backgroundPicker.pickFromGallery()
                                } else {
                                    scope.launch { app.settings.setWallpaper(wallpaper) }
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                Text("Theme color", style = MaterialTheme.typography.titleSmall)
                // The picked color shows at once while dragging the wheel. Saving restarts on each
                // change, so only the latest color is written and the app re-themes as it catches up.
                var picked by remember { mutableStateOf<Color?>(null) }
                LaunchedEffect(picked) { picked?.let { app.settings.setColor(it.toArgb()) } }
                ThemeColorPicker(picked ?: Color(settings.color), onColorChange = { picked = it })
                BackgroundPicture(
                    path = settings.wallpaperImage?.takeIf { hasBackground },
                    onUpload = { backgroundPicker.pickFromGallery() },
                    onRemove = {
                        scope.launch {
                            val old = app.settings.current().wallpaperImage
                            app.settings.setWallpaperImage(null)
                            app.photos.deleteWallpaper(old)
                            // Android falls back to the phone's wallpaper; iOS has nothing to show.
                            if (wallpaperNeedsImage) app.settings.setWallpaper(false)
                        }
                    },
                )
            }
        }
        SettingsTab.DATA -> Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
        ) {
            // The switch turns a section on or off (on also opens its settings below it). Tapping the
            // rest of the row collapses or expands those settings while the section is on.
            var foodExpanded by rememberSaveable { mutableStateOf(true) }
            var progressExpanded by rememberSaveable { mutableStateOf(true) }
            ToggleRow(
                title = "Food section",
                subtitle = "Show the Food tab for meals, water and weigh-ins",
                icon = Icons.Default.Restaurant,
                checked = settings.foodEnabled,
                onCheckedChange = { on ->
                    if (on) foodExpanded = true
                    scope.launch { app.settings.setFoodEnabled(on) }
                },
                expanded = foodExpanded,
                onExpandedChange = { foodExpanded = it },
            )
            AnimatedVisibility(visible = settings.foodEnabled && foodExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 8.dp, bottom = 16.dp)) { ProfileSection() }
            }
            HorizontalDivider()
            ToggleRow(
                title = "Progress photos",
                subtitle = "Show the Pics tab for photos of your progress",
                icon = Icons.Default.PhotoCamera,
                checked = settings.progressEnabled,
                onCheckedChange = { on ->
                    if (on) progressExpanded = true
                    scope.launch { app.settings.setProgressEnabled(on) }
                },
                expanded = progressExpanded,
                onExpandedChange = { progressExpanded = it },
            )
            AnimatedVisibility(visible = settings.progressEnabled && progressExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                ToggleRow(
                    title = "Blur progress photos",
                    subtitle = "Keep photos blurred until you open one and tap to show it",
                    icon = Icons.Default.BlurOn,
                    checked = settings.progressBlur,
                    onCheckedChange = { on -> scope.launch { app.settings.setProgressBlur(on) } },
                    modifier = Modifier.padding(start = 24.dp),
                )
            }
            HorizontalDivider()
            ToggleRow(
                title = "Door code",
                subtitle = "Keep the barcode or QR code you scan to get into the gym one tap away",
                icon = Icons.Default.QrCode2,
                checked = settings.doorCodeEnabled,
                onCheckedChange = { on -> scope.launch { app.settings.setDoorCodeEnabled(on) } },
            )
            AnimatedVisibility(visible = settings.doorCodeEnabled, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                DoorCodeSettings(Modifier.padding(top = 4.dp, bottom = 16.dp))
            }
            HorizontalDivider()
            ListItem(
                headlineContent = { Text("Distance units") },
                supportingContent = { Text("For cardio distance") },
                leadingContent = { Icon(Icons.Default.Straighten, null) },
                trailingContent = {
                    SingleChoiceSegmentedButtonRow {
                        DistanceUnit.entries.forEachIndexed { i, unit ->
                            SegmentedButton(
                                selected = settings.distanceUnit == unit,
                                onClick = { scope.launch { app.settings.setDistanceUnit(unit) } },
                                shape = SegmentedButtonDefaults.itemShape(i, DistanceUnit.entries.size),
                                icon = {},
                            ) { Text(unit.short) }
                        }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            HorizontalDivider()
            SectionTitle("Backup")
            ListItem(
                headlineContent = { Text("Export workout data") },
                supportingContent = { Text("Save everything (workouts, routines, food logs, photos) to a backup file") },
                leadingContent = { Icon(Icons.Default.Upload, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = busy == null) {
                    export()
                },
            )
            ListItem(
                headlineContent = { Text("Import workout data") },
                supportingContent = { Text("Restore from a backup file, e.g. after a reset or on a new phone") },
                leadingContent = { Icon(Icons.Default.Download, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = busy == null) {
                    import()
                },
            )
        }
        }
      }
    }

    busy?.let { message ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(message)
                }
            },
        )
    }

    pendingImport?.let { backup ->
        if (!confirmReplace) {
            AlertDialog(
                onDismissRequest = { pendingImport = null },
                title = { Text("Import backup?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            buildString {
                                append("${backup.workoutDays} workout day(s), ${backup.exerciseCount} exercise(s), ${backup.setCount} set(s)")
                                if (backup.foodCount > 0) append("\n${backup.foodCount} food, water and weight log(s)")
                                if (backup.progressCount > 0) append("\n${backup.progressCount} progress photo(s)")
                                if (backup.firstDate != null) append("\n${backup.firstDate} → ${backup.lastDate}")
                            },
                        )
                        Text(
                            "Merge adds anything not already on this phone. Replace deletes everything on this phone first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(onClick = { confirmReplace = true }) {
                            Text("Replace", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { runImport(backup, ImportMode.MERGE) }) { Text("Merge") }
                    }
                },
                dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmReplace = false },
                title = { Text("Replace all data?") },
                text = { Text("Every workout, exercise and photo on this phone will be deleted and replaced by the backup. This can't be undone.") },
                confirmButton = {
                    TextButton(onClick = { runImport(backup, ImportMode.REPLACE) }) {
                        Text("Replace", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Back") } },
            )
        }
    }
}

/**
 * A setting with a switch. Without [onExpandedChange], tapping anywhere on the row flips it.
 * With it, only the switch flips the setting; tapping the rest of the row collapses or expands the
 * section's settings below it (while the setting is on), and an arrow shows which way it will go.
 */
@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = true,
    onExpandedChange: ((Boolean) -> Unit)? = null,
) {
    val rowClick = when {
        onExpandedChange == null -> Modifier.clickable { onCheckedChange(!checked) }
        checked -> Modifier.clickable(onClickLabel = if (expanded) "Collapse" else "Expand") { onExpandedChange(!expanded) }
        else -> Modifier
    }
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onExpandedChange != null && checked) {
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = modifier.then(rowClick),
    )
}

/** Bottom of the Colors tab: the user's own picture behind the app (shown in Transparent mode). */
@Composable
private fun BackgroundPicture(path: String?, onUpload: () -> Unit, onRemove: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Background picture", style = MaterialTheme.typography.titleSmall)
        Text(
            if (path == null) {
                "Upload your own picture to show behind the app. It turns on Transparent."
            } else {
                "Shown behind the app while Transparent is on."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.layout.Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (path != null) {
                coil3.compose.AsyncImage(
                    model = photoModel(path),
                    contentDescription = "Background picture",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 48.dp, height = 96.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                )
            }
            androidx.compose.material3.OutlinedButton(onClick = onUpload) {
                Icon(Icons.Default.Image, contentDescription = null)
                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                Text(if (path == null) "Upload picture" else "Change")
            }
            if (path != null) TextButton(onClick = onRemove) { Text("Remove") }
        }
    }
}

private enum class SettingsTab(val label: String) { ROUTINES("Routines"), DATA("Data"), COLORS("Colors") }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
