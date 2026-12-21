package com.gymapp.ui.progress

import com.gymapp.ui.theme.cardEdge

import com.gymapp.platform.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.gymapp.LocalAppContainer
import com.gymapp.data.AppSettings
import com.gymapp.data.ProgressPhoto
import com.gymapp.data.weightForPhoto
import com.gymapp.ui.common.formatDay
import com.gymapp.ui.common.formatWeight
import com.gymapp.ui.common.write
import com.gymapp.ui.day.ConfirmDialog
import kotlinx.coroutines.launch

/** The Progress tab: progress photos, newest first. Tap one to open it, long-press to delete. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProgressPage(onOpen: (Long) -> Unit) {
    val app = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val photos by app.progress.photosFlow.collectAsState(initial = null)
    val weights by app.food.weights.collectAsState(initial = emptyList())
    val settings by app.settings.settings.collectAsState(initial = AppSettings())
    var toDelete by remember { mutableStateOf<ProgressPhoto?>(null) }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        val list = photos ?: return@LazyVerticalGrid
        if (list.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Text(
                    "No progress photos yet.\nTap + to take one.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 96.dp),
                )
            }
        }
        items(list, key = { it.id }) { p ->
            val weight = weightForPhoto(p.date, weights, null)?.lb ?: p.weightLb
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.cardEdge().combinedClickable(onClick = { onOpen(p.id) }, onLongClick = { toDelete = p }),
            ) {
                ProgressImage(
                    path = p.photoPath,
                    blurred = settings.progressBlur,
                    contentDescription = p.title.ifBlank { "Progress photo" },
                    modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                )
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        p.title.ifBlank { formatDay(p.date) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            formatDay(p.date).takeIf { p.title.isNotBlank() },
                            weight?.let { "${formatWeight(it)} lb" },
                            p.muscleGroup?.label,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    toDelete?.let { p ->
        ConfirmDialog(
            title = "Delete photo?",
            message = "Delete ${p.title.ifBlank { "this progress photo" }} from ${formatDay(p.date)}? This can't be undone.",
            confirmLabel = "Delete",
            onDismiss = { toDelete = null },
            onConfirm = {
                toDelete = null
                scope.launch { app.write { app.progress.delete(p) } }
            },
        )
    }
}

/**
 * A progress photo, blurred when [blurred]. The blur uses a tiny copy of the image scaled up, so
 * the full photo is never drawn, plus a real blur on Android 12+ to smooth it out.
 */
@Composable
fun ProgressImage(
    path: String,
    blurred: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = coil3.compose.LocalPlatformContext.current
    val file = photoModel(path)
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (!fileExists(path)) return@Box
        if (blurred) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(file).size(24).memoryCacheKey("$path#blur").build(),
                contentDescription = "$contentDescription (blurred)",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(16.dp), // ignored before Android 12, where the tiny image still hides it
            )
            Icon(
                Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(28.dp),
            )
        } else {
            AsyncImage(
                model = file,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
