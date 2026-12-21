package com.gymapp.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gymapp.MainActivity
import com.gymapp.QuickAdd
import com.gymapp.container
import com.gymapp.data.SavedItem
import com.gymapp.data.SavedKind
import com.gymapp.ui.common.write
import com.gymapp.ui.food.SaveItemDialog
import com.gymapp.ui.food.SavedItemList
import com.gymapp.ui.food.QuantityDialog
import com.gymapp.LocalAppContainer
import androidx.compose.runtime.CompositionLocalProvider
import com.gymapp.ui.theme.GymTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * The small popup the home-screen widget opens for "+ Water" or "+ Food":
 * "Add saved" drops down the saved items of that kind (plus "New saved …" to save another one),
 * "Add new" opens the app's add page.
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra(EXTRA_KIND)?.let { runCatching { SavedKind.valueOf(it) }.getOrNull() }
        if (kind == null) {
            finish()
            return
        }
        val initial = runBlocking { container.settings.current() }
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initial)
            // The shared saved-item list and dialogs read the app through LocalAppContainer.
            CompositionLocalProvider(LocalAppContainer provides container) {
            GymTheme(settings.mode, settings.color) {
                QuickAddPopup(
                    kind = kind,
                    onDismiss = ::finish,
                    onAddNew = {
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                .putExtra(MainActivity.EXTRA_QUICK_ADD, if (kind == SavedKind.FOOD) QuickAdd.MEAL.name else QuickAdd.WATER.name),
                        )
                        finish()
                    },
                    onPick = ::log,
                )
            }
            }
        }
    }

    private fun log(item: SavedItem, quantity: Double?) {
        val app = container
        lifecycleScope.launch {
            app.write { app.food.logSaved(item, quantity) }
            val what = quantity?.let { "${item.name} × ${com.gymapp.data.formatQuantity(it)}" } ?: item.name
            Toast.makeText(applicationContext, "Logged $what", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_KIND = "com.gymapp.widget.KIND"

        fun intent(context: Context, kind: SavedKind) =
            Intent(context, QuickAddActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EXTRA_KIND, kind.name)
    }
}

@Composable
private fun QuickAddPopup(kind: SavedKind, onDismiss: () -> Unit, onAddNew: () -> Unit, onPick: (SavedItem, Double?) -> Unit) {
    val app = androidx.compose.ui.platform.LocalContext.current.container
    val saved by app.food.saved.collectAsState(initial = emptyList())
    var savedOpen by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    /** A scalable food waiting for "how many?". */
    var counting by remember { mutableStateOf<SavedItem?>(null) }
    val noRipple = remember { MutableInteractionSource() }

    // Scrim: tapping outside the card closes the popup.
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = noRipple, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clickable(interactionSource = noRipple, indication = null) {},
        ) {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(
                    if (kind == SavedKind.FOOD) "+ Food" else "+ Water",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                Option(
                    "Add saved",
                    Icons.Default.Bookmarks,
                    trailing = if (savedOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                ) { savedOpen = !savedOpen }
                AnimatedVisibility(savedOpen, enter = expandVertically(), exit = shrinkVertically()) {
                    Column {
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SavedItemList(saved, kind, { item -> if (item.scalable) counting = item else onPick(item, null) }, emptyHint = "Nothing saved yet.")
                        Option(
                            if (kind == SavedKind.FOOD) "New saved food" else "New saved drink",
                            Icons.Default.BookmarkAdd,
                            trailing = null,
                        ) { creating = true }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
                Option("Add new", Icons.Default.AddCircle, trailing = null, onClick = onAddNew)
            }
        }
    }

    // Saving keeps the popup open with the list showing, so the new item can be logged straight away.
    if (creating) SaveItemDialog(initialKind = kind) { creating = false }
    counting?.let { item ->
        QuantityDialog(item.name, onDismiss = { counting = null }) { q ->
            counting = null
            onPick(item, q)
        }
    }
}

@Composable
private fun Option(label: String, icon: ImageVector, trailing: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (trailing != null) Icon(trailing, null)
    }
}
