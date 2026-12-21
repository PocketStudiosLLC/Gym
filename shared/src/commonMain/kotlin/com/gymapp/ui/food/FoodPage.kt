package com.gymapp.ui.food

import com.gymapp.ui.theme.cardEdge

import com.gymapp.data.displayName
import com.gymapp.platform.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gymapp.LocalAppContainer
import com.gymapp.data.BodyWeight
import com.gymapp.data.Meal
import com.gymapp.data.WaterLog
import com.gymapp.ui.common.formatWeight
import com.gymapp.ui.common.write
import com.gymapp.ui.day.ConfirmDialog
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

private val timeFormat = DateFmt.ofPattern("h:mm a")
fun formatTime(millis: Long): String = timeFormat.formatMillis(millis)

/** "32.5" → "32.5", "30.0" → "30" */
fun formatGrams(g: Double): String = formatWeight(g)

/** One row on the Food page; tap to edit, long-press to delete. */
private data class FoodRow(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val detail: String,
    val time: Long,
    val photo: String?,
    val describe: String,
    val edit: () -> Unit,
    val delete: suspend () -> Unit,
)

/** The water or weight entry whose edit dialog is open. */
private sealed interface FoodEdit {
    data class Water(val log: WaterLog) : FoodEdit
    data class Weight(val log: BodyWeight) : FoodEdit
}

/** Today's food, water and weight log. */
@Composable
fun FoodPage(date: LocalDate, onEditMeal: (Long) -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val meals by app.food.meals.collectAsState(initial = emptyList())
    val water by app.food.water.collectAsState(initial = emptyList())
    val weights by app.food.weights.collectAsState(initial = emptyList())
    val profile by app.settings.profile.collectAsState(initial = com.gymapp.data.Profile())
    var toDelete by remember { mutableStateOf<FoodRow?>(null) }
    var editing by remember { mutableStateOf<FoodEdit?>(null) }

    val dayMeals = meals.filter { it.date == date }
    val dayWater = water.filter { it.date == date }
    val dayWeights = weights.filter { it.date == date }

    val rows = buildList {
        dayWeights.forEach { w ->
            add(FoodRow("w${w.id}", Icons.Default.MonitorWeight, "Weight", "${formatWeight(w.weightLb)} lb", w.loggedAt, null,
                "weigh-in of ${formatWeight(w.weightLb)} lb", edit = { editing = FoodEdit.Weight(w) }) { app.food.deleteWeight(w) })
        }
        dayMeals.forEach { m ->
            add(FoodRow("m${m.id}", Icons.Default.Restaurant, m.displayName.ifBlank { "Meal" }, mealDetail(m), m.loggedAt, m.photoPath,
                m.name.ifBlank { "this meal" }, edit = { onEditMeal(m.id) }) { app.food.deleteMeal(m) })
        }
        dayWater.forEach { w ->
            add(FoodRow("h${w.id}", Icons.Default.WaterDrop, "Water", listOfNotNull(
                    "${w.ml} mL",
                    "${w.calories} kcal".takeIf { w.calories > 0 },
                    "${formatGrams(w.creatineG)} g creatine".takeIf { w.creatineG > 0 },
                ).joinToString(" · "),
                w.loggedAt, null, "${w.ml} mL of water", edit = { editing = FoodEdit.Water(w) }) { app.food.deleteWater(w) })
        }
    }.sortedBy { it.time }

    LazyColumn(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "summary") {
            FoodSummaryCard(
                calories = (dayMeals.sumOf { it.calories } + dayWater.sumOf { it.calories }).toDouble(),
                protein = dayMeals.sumOf { it.proteinG },
                carbs = dayMeals.sumOf { it.carbsG },
                fat = dayMeals.sumOf { it.fatG },
                profile = profile,
                waterMl = dayWater.sumOf { it.ml },
                creatineG = dayWater.sumOf { it.creatineG },
                weight = dayWeights.lastOrNull()?.weightLb ?: weights.lastOrNull { !it.date.isAfter(date) }?.weightLb,
                weightChange = weekChange(weights, date),
            )
        }
        if (rows.isEmpty()) {
            item(key = "empty") {
                Text(
                    "Nothing logged yet today.\nTap + to add weight, a meal or water.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                )
            }
        }
        items(rows, key = { it.key }) { row -> LogRow(row, onLongPress = { toDelete = row }) }
    }

    when (val e = editing) {
        is FoodEdit.Water -> WaterDialog(e.log, onDismiss = { editing = null })
        is FoodEdit.Weight -> WeightDialog(e.log, onDismiss = { editing = null })
        null -> Unit
    }

    toDelete?.let { row ->
        ConfirmDialog(
            title = "Delete entry?",
            message = "Delete ${row.describe}?",
            confirmLabel = "Delete",
            onDismiss = { toDelete = null },
            onConfirm = {
                toDelete = null
                scope.launch { app.write { row.delete() } }
            },
        )
    }
}

private fun mealDetail(m: Meal) =
    "${m.calories} kcal · P ${formatGrams(m.proteinG)}g · C ${formatGrams(m.carbsG)}g · F ${formatGrams(m.fatG)}g"

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogRow(row: FoodRow, onLongPress: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().cardEdge().combinedClickable(
            onClick = row.edit,
            onClickLabel = "Edit",
            onLongClick = onLongPress,
            onLongClickLabel = "Delete",
        ),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(row.icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatTime(row.time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (row.photo != null && fileExists(row.photo)) {
                Spacer(Modifier.width(8.dp))
                AsyncImage(
                    model = photoModel(row.photo),
                    contentDescription = "Meal photo",
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- dialogs

/** A small dialog with numeric/text fields; [onSave] gets the raw strings. */
@Composable
private fun EntryDialog(
    title: String,
    fields: List<Triple<String, KeyboardType, Boolean>>, // label, keyboard, required
    valid: (List<String>) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit,
    initial: List<String> = List(fields.size) { "" },
    confirmLabel: String = "Add",
) {
    var values by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                fields.forEachIndexed { i, (label, kb, required) ->
                    OutlinedTextField(
                        value = values[i],
                        onValueChange = { v -> values = values.toMutableList().also { it[i] = v } },
                        label = { Text(if (required) label else "$label (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = kb,
                            platformImeOptions = if (kb == KeyboardType.Text) null else numberImeOptions,
                            capitalization = if (kb == KeyboardType.Text) KeyboardCapitalization.Words else KeyboardCapitalization.None,
                            // The keyboard's check moves to the next box; on the last one it closes the keyboard.
                            imeAction = if (i < fields.lastIndex) ImeAction.Next else ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(focus) else Modifier),
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = valid(values), onClick = { onSave(values) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun String.num(): Double? = replace(',', '.').trim().toDoubleOrNull()

@Composable
fun AddWeightDialog(onDismiss: () -> Unit) = WeightDialog(null, onDismiss)

/** Adds a weigh-in, or edits [log] when given. */
@Composable
private fun WeightDialog(log: BodyWeight?, onDismiss: () -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    EntryDialog(
        title = if (log == null) "Add Weight" else "Edit Weight",
        fields = listOf(Triple("Weight (lb)", KeyboardType.Decimal, true)),
        valid = { v -> (v[0].num() ?: 0.0) > 0 },
        onDismiss = onDismiss,
        initial = listOf(log?.let { formatWeight(it.weightLb) }.orEmpty()),
        confirmLabel = if (log == null) "Add" else "Save",
        onSave = { v ->
            onDismiss()
            val lb = v[0].num()!!
            scope.launch { app.write { if (log == null) app.food.addWeight(lb) else app.food.updateWeight(log, lb) } }
        },
    )
}

@Composable
fun AddWaterDialog(onDismiss: () -> Unit) = WaterDialog(null, onDismiss)

/** Adds water, or edits [log] when given. */
@Composable
private fun WaterDialog(log: WaterLog?, onDismiss: () -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    EntryDialog(
        title = if (log == null) "Add Water" else "Edit Water",
        fields = listOf(
            Triple("Amount (mL)", KeyboardType.Number, true),
            Triple("Calories", KeyboardType.Number, false),
            Triple("Creatine (g)", KeyboardType.Decimal, false),
        ),
        valid = { v ->
            (v[0].toIntOrNull() ?: 0) > 0 &&
                (v[1].isBlank() || v[1].toIntOrNull() != null) &&
                (v[2].isBlank() || (v[2].num() ?: -1.0) >= 0)
        },
        onDismiss = onDismiss,
        initial = listOf(
            log?.ml?.toString().orEmpty(),
            log?.calories?.takeIf { it > 0 }?.toString().orEmpty(),
            log?.creatineG?.takeIf { it > 0 }?.let(::formatGrams).orEmpty(),
        ),
        confirmLabel = if (log == null) "Add" else "Save",
        onSave = { v ->
            onDismiss()
            val ml = v[0].toInt()
            val kcal = v[1].toIntOrNull() ?: 0
            val creatine = v[2].num() ?: 0.0
            scope.launch {
                app.write {
                    if (log == null) app.food.addWater(ml, kcal, creatine) else app.food.updateWater(log, ml, kcal, creatine)
                }
            }
        },
    )
}

