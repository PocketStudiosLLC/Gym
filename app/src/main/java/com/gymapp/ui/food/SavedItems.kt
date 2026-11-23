package com.gymapp.ui.food

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gymapp.container
import com.gymapp.data.SavedItem
import com.gymapp.data.SavedKind
import com.gymapp.ui.common.write
import com.gymapp.ui.day.ConfirmDialog
import kotlinx.coroutines.launch

/**
 * "Save" from the Food tab's + menu (or "New saved item" in the widget popup):
 * stores a food or drink to log again later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveItemDialog(initialKind: SavedKind = SavedKind.FOOD, onDismiss: () -> Unit) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    var name by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var ml by rememberSaveable { mutableStateOf("") }
    var creatine by rememberSaveable { mutableStateOf("") }

    fun num(s: String): Double? = if (s.isBlank()) 0.0 else s.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it >= 0 }
    fun int(s: String): Int? = if (s.isBlank()) 0 else s.trim().toIntOrNull()?.takeIf { it >= 0 }

    val valid = name.isNotBlank() && when (kind) {
        SavedKind.FOOD -> calories.isNotBlank() && int(calories) != null && num(protein) != null && num(carbs) != null && num(fat) != null
        SavedKind.DRINK -> (int(ml) ?: 0) > 0 && int(calories) != null && num(creatine) != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Food or Drink") },
        text = {
            // Scrollable so a field near the bottom can scroll above the keyboard instead of being clipped under it.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SavedKind.entries.forEachIndexed { i, k ->
                        SegmentedButton(
                            selected = kind == k,
                            onClick = { kind = k },
                            shape = SegmentedButtonDefaults.itemShape(i, SavedKind.entries.size),
                            icon = {
                                Icon(
                                    if (k == SavedKind.FOOD) Icons.Default.Restaurant else Icons.Default.LocalDrink,
                                    null,
                                    modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                                )
                            },
                        ) { Text(if (k == SavedKind.FOOD) "Food" else "Drink") }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                when (kind) {
                    SavedKind.FOOD -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("Calories", calories, { calories = it }, KeyboardType.Number, Modifier.weight(1f))
                            Field("Protein (g)", protein, { protein = it }, KeyboardType.Decimal, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("Carbs (g)", carbs, { carbs = it }, KeyboardType.Decimal, Modifier.weight(1f))
                            Field("Fat (g)", fat, { fat = it }, KeyboardType.Decimal, Modifier.weight(1f), ImeAction.Done)
                        }
                        Text(
                            "Leave a macro blank to count it as 0 g.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SavedKind.DRINK -> {
                        Field("Amount (mL)", ml, { ml = it }, KeyboardType.Number, Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Field("Calories", calories, { calories = it }, KeyboardType.Number, Modifier.weight(1f))
                            Field("Creatine (g)", creatine, { creatine = it }, KeyboardType.Decimal, Modifier.weight(1f), ImeAction.Done)
                        }
                        Text(
                            "Calories and creatine are optional.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                onDismiss()
                scope.launch {
                    app.write {
                        when (kind) {
                            SavedKind.FOOD -> app.food.saveFood(name, int(calories)!!, num(fat)!!, num(protein)!!, num(carbs)!!)
                            SavedKind.DRINK -> app.food.saveDrink(name, int(ml)!!, int(calories)!!, num(creatine)!!)
                        }
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Field(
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
        keyboardOptions = KeyboardOptions(keyboardType = kb, imeAction = ime),
        modifier = modifier,
    )
}

fun savedDetail(item: SavedItem): String = when (item.kind) {
    SavedKind.FOOD ->
        "${item.calories} kcal · P ${formatGrams(item.proteinG)}g · C ${formatGrams(item.carbsG)}g · F ${formatGrams(item.fatG)}g"
    SavedKind.DRINK -> listOfNotNull(
        "${item.ml} mL",
        "${item.calories} kcal".takeIf { item.calories > 0 },
        "${formatGrams(item.creatineG)} g creatine".takeIf { item.creatineG > 0 },
    ).joinToString(" · ")
}

/**
 * Saved items of one [kind]; tap one to pick it, long-press to delete it.
 * Shows a hint when nothing of that kind has been saved yet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedItemList(
    items: List<SavedItem>,
    kind: SavedKind,
    onPick: (SavedItem) -> Unit,
    modifier: Modifier = Modifier,
    emptyHint: String = "Nothing saved yet. In the app, open the Food tab, tap + and choose Save.",
) {
    val app = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<SavedItem?>(null) }
    val shown = items.filter { it.kind == kind }

    if (shown.isEmpty()) {
        Text(
            emptyHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    } else {
        LazyColumn(modifier.heightIn(max = 280.dp)) {
            items(shown, key = { it.id }) { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onPick(item) }, onLongClick = { toDelete = item }, onLongClickLabel = "Delete")
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (kind == SavedKind.FOOD) Icons.Default.Restaurant else Icons.Default.LocalDrink,
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(savedDetail(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    toDelete?.let { item ->
        ConfirmDialog(
            title = "Delete saved item?",
            message = "Remove ${item.name} from your saved items? Entries already logged stay.",
            confirmLabel = "Delete",
            onDismiss = { toDelete = null },
            onConfirm = {
                toDelete = null
                scope.launch { app.write { app.food.deleteSaved(item) } }
            },
        )
    }
}
