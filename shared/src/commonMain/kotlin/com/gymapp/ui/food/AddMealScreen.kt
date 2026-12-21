package com.gymapp.ui.food

import com.gymapp.platform.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.collectAsState
import com.gymapp.data.SavedKind
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gymapp.LocalAppContainer
import com.gymapp.ui.common.write
import kotlinx.coroutines.launch

/**
 * Add Meal: optional photo and name, calories, and fat/protein/carbs in grams.
 * With [mealId], edits that meal instead (same fields, its date and time are kept).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMealScreen(mealId: Long? = null, onDone: () -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    /** The values are for one; saving asks how many. */
    var scalable by rememberSaveable { mutableStateOf(false) }
    /** The quantity question is showing. */
    var asking by rememberSaveable { mutableStateOf(false) }
    /** Editing a scalable meal: how many it was, to start the question from. */
    var lastQuantity by rememberSaveable { mutableStateOf(1.0) }
    var saving by remember { mutableStateOf(false) }
    /** Editing: the meal's photo as saved, which must survive cancel and is only dropped on save. */
    var originalPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var loaded by rememberSaveable { mutableStateOf(mealId == null) }

    LaunchedEffect(mealId) {
        if (mealId == null || loaded) return@LaunchedEffect
        val m = app.food.meal(mealId)
        if (m == null) { onDone(); return@LaunchedEffect }
        name = m.name
        // A scalable meal stores totals: show the values for one again.
        val q = m.quantity?.takeIf { it > 0 } ?: 1.0
        scalable = m.quantity != null
        lastQuantity = q
        calories = roundHalfUp(m.calories / q).toString()
        fun g(v: Double) = if (v == 0.0) "" else formatGrams(v / q)
        protein = g(m.proteinG)
        carbs = g(m.carbsG)
        fat = g(m.fatG)
        photo = m.photoPath
        originalPhoto = m.photoPath
        loaded = true
    }

    fun grams(s: String): Double? = if (s.isBlank()) 0.0 else s.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }
    val cal = calories.toIntOrNull()?.takeIf { it >= 0 }
    val canSave = loaded && cal != null && grams(fat) != null && grams(protein) != null && grams(carbs) != null && !saving

    fun setPhoto(path: String?) {
        if (photo != originalPhoto) app.photos.delete(photo)
        photo = path
    }
    val picker = rememberImagePicker { image ->
        scope.launch {
            val path = app.photos.importPhoto(image)
            if (path != null) setPhoto(path)
            app.photos.clearCameraCache()
        }
    }

    fun cancel() {
        if (photo != originalPhoto) app.photos.delete(photo)
        onDone()
    }
    PlatformBackHandler { cancel() }

    fun store(quantity: Double?) {
        saving = true
        scope.launch {
            app.write {
                if (mealId == null) app.food.addMeal(name, photo, cal!!, grams(fat)!!, grams(protein)!!, grams(carbs)!!, quantity)
                else app.food.updateMeal(mealId, name, photo, cal!!, grams(fat)!!, grams(protein)!!, grams(carbs)!!, quantity)
            }
            onDone()
        }
    }

    /** Scalable: ask how many first. */
    fun save() {
        if (scalable) asking = true else store(null)
    }
    if (asking) {
        QuantityDialog(name, initial = lastQuantity, onDismiss = { asking = false }) { q ->
            asking = false
            store(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (mealId == null) "Add Meal" else "Edit Meal") },
                navigationIcon = { IconButton(onClick = ::cancel) { Icon(Icons.Default.Close, "Cancel") } },
                actions = { TextButton(enabled = canSave, onClick = ::save) { Text("Save") } },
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
            // Photo
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape(16.dp)
                if (photo != null && fileExists(photo!!)) {
                    AsyncImage(
                        model = photoModel(photo!!),
                        contentDescription = "Meal photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(112.dp).clip(shape),
                    )
                } else {
                    Box(
                        Modifier.size(112.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Restaurant, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picker.takePhoto() }) {
                        Icon(Icons.Default.PhotoCamera, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (photo == null) "Take Photo" else "Retake")
                    }
                    OutlinedButton(onClick = {
                        picker.pickFromGallery()
                    }) {
                        Icon(Icons.Default.Image, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Gallery")
                    }
                    if (photo != null) {
                        TextButton(onClick = { setPhoto(null) }) {
                            Icon(Icons.Default.Delete, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Remove")
                        }
                    }
                }
            }

            // Saved meals: picking one fills in the name, calories and macros.
            val savedMeals by app.food.saved.collectAsState(initial = emptyList())
            val foods = savedMeals.filter { it.kind == SavedKind.FOOD }
            var savedOpen by remember { mutableStateOf(false) }
            Box {
                OutlinedButton(onClick = { savedOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Bookmarks, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Saved Meals", Modifier.weight(1f))
                    Icon(if (savedOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
                }
                DropdownMenu(expanded = savedOpen, onDismissRequest = { savedOpen = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    if (foods.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No saved meals yet. Meals you log with a name show up here.") },
                            onClick = { savedOpen = false },
                            enabled = false,
                        )
                    }
                    foods.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(item.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(savedDetail(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            // X: stop suggesting this one.
                            trailingIcon = {
                                IconButton(onClick = { scope.launch { app.write { app.food.hideSaved(item) } } }) {
                                    Icon(Icons.Default.Close, contentDescription = "Stop suggesting ${item.name}")
                                }
                            },
                            onClick = {
                                savedOpen = false
                                fun g(v: Double) = if (v == 0.0) "" else formatGrams(v)
                                name = item.name
                                calories = item.calories.toString()
                                protein = g(item.proteinG)
                                carbs = g(item.carbsG)
                                fat = g(item.fatG)
                                scalable = item.scalable
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Meal name (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            NumberField("Calories (kcal)", calories, { calories = it }, KeyboardType.Number, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Protein (g)", protein, { protein = it }, KeyboardType.Decimal, Modifier.weight(1f))
                NumberField("Carbs (g)", carbs, { carbs = it }, KeyboardType.Decimal, Modifier.weight(1f))
                NumberField("Fat (g)", fat, { fat = it }, KeyboardType.Decimal, Modifier.weight(1f), ImeAction.Done)
            }
            Text(
                "Leave a macro blank to count it as 0 g.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ScalableCheck(scalable, { scalable = it })
            Button(onClick = ::save, enabled = canSave, modifier = Modifier.fillMaxWidth()) { Text("Save") }
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    kb: KeyboardType,
    modifier: Modifier,
    /** Next moves to the following box; the last box uses Done to close the keyboard. */
    ime: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> if (v.length <= 7 && v.all { it.isDigit() || it == '.' || it == ',' }) onChange(v) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = numberKeyboard(kb, ime),
        modifier = modifier,
    )
}
