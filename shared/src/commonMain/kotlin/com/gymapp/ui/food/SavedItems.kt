package com.gymapp.ui.food

import com.gymapp.platform.*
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.clickable
import com.gymapp.data.formatQuantity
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gymapp.LocalAppContainer
import com.gymapp.data.SavedItem
import com.gymapp.data.SavedKind
import com.gymapp.ui.common.write
import com.gymapp.ui.day.ConfirmDialog
import kotlinx.coroutines.launch

/**
 * "New saved food/drink" in the widget popup:
 * stores a food or drink to log again later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveItemDialog(initialKind: SavedKind = SavedKind.FOOD, onDismiss: () -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    var name by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var ml by rememberSaveable { mutableStateOf("") }
    var creatine by rememberSaveable { mutableStateOf("") }
    var scalable by rememberSaveable { mutableStateOf(false) }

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
                        ScalableCheck(scalable, { scalable = it }, askedWhen = "each time you log it")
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
                            SavedKind.FOOD -> app.food.saveFood(name, int(calories)!!, num(fat)!!, num(protein)!!, num(carbs)!!, scalable)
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
        keyboardOptions = numberKeyboard(kb, ime),
        modifier = modifier,
    )
}

fun savedDetail(item: SavedItem): String = when (item.kind) {
    SavedKind.FOOD ->
        (if (item.scalable) "Each: " else "") + "${item.calories} kcal · P ${formatGrams(item.proteinG)}g · C ${formatGrams(item.carbsG)}g · F ${formatGrams(item.fatG)}g"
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
    emptyHint: String = "Nothing saved yet. Meals you log with a name are saved automatically.",
) {
    val app = LocalAppContainer.current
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
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(savedDetail(item), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { scope.launch { app.write { app.food.hideSaved(item) } } }) {
                        Icon(Icons.Default.Close, contentDescription = "Stop suggesting ${item.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** "Scalable" tick box: the values are for one (an egg, a slice), and logging it asks how many. */
@Composable
fun ScalableCheck(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** When the "how many?" question comes up, for the hint. */
    askedWhen: String = "when you save",
) {
    Row(
        modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Column {
            Text("Scalable", style = MaterialTheme.typography.bodyLarge)
            Text(
                "The values are for one (like one egg). You'll be asked how many $askedWhen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Asks how many of a scalable food were eaten (whole or decimal, e.g. 3 or 1.5). */
@Composable
fun QuantityDialog(name: String, initial: Double = 1.0, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(formatQuantity(initial)) }
    val q = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    fun step(by: Double) {
        val next = ((q ?: 0.0) + by).coerceAtLeast(1.0)
        text = formatQuantity(next)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How many ${name.trim().ifBlank { "servings" }}?") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalIconButton(onClick = { step(-1.0) }, enabled = (q ?: 0.0) > 1.0) { Icon(Icons.Default.Remove, "One fewer") }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> if (v.length <= 6 && v.all { it.isDigit() || it == '.' || it == ',' }) text = v },
                    singleLine = true,
                    keyboardOptions = numberKeyboard(KeyboardType.Decimal, ImeAction.Done),
                    textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(onClick = { step(1.0) }) { Icon(Icons.Default.Add, "One more") }
            }
        },
        confirmButton = { TextButton(enabled = q != null, onClick = { onConfirm(q!!) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
