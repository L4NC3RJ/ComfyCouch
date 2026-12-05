package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.GalleryItem
import com.example.model.GenerationMode
import com.example.ui.components.SectionCard
import com.example.ui.components.StudioImage
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(
    items: List<GalleryItem>,
    canUndoDelete: Boolean,
    isExpandedWidth: Boolean,
    onDeleteItems: (Set<String>) -> Unit,
    onUndoDelete: () -> Unit,
    onSaveItemToDevice: (GalleryItem) -> Unit,
    onSendToStudio: (GalleryItem, GenerationMode) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var modeFilter by remember { mutableStateOf<GenerationMode?>(null) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var fitCrop by remember { mutableStateOf(false) }
    var copiedSeed by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val filtered = remember(items, searchQuery, modeFilter) {
        val q = searchQuery.trim().lowercase()
        items.filter { item ->
            if (modeFilter != null && item.mode != modeFilter) return@filter false
            if (q.isEmpty()) return@filter true
            item.prompt.lowercase().contains(q) ||
                item.model.lowercase().contains(q) ||
                item.workflowName.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search prompts, models, workflows...", style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gallery_search_field")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val filters: List<Pair<GenerationMode?, String>> = listOf(
                null to "All",
                GenerationMode.TXT2IMG to "txt2img",
                GenerationMode.IMG2IMG to "img2img",
                GenerationMode.INPAINT to "inpaint",
                GenerationMode.UPSCALE to "upscale"
            )
            filters.forEach { (mode, label) ->
                val active = modeFilter == mode
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.clickable { modeFilter = mode }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    selectMode = !selectMode
                    if (!selectMode) selectedIds = emptySet()
                },
                border = BorderStroke(1.dp, if (selectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.CheckBox, contentDescription = null, modifier = Modifier.size(15.dp))
                Text(if (selectMode) " Done" else " Batch Select")
            }

            if (canUndoDelete) {
                OutlinedButton(
                    onClick = onUndoDelete,
                    border = BorderStroke(1.dp, StudioColors.Amber),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Undo Delete", color = StudioColors.Amber)
                }
            }

            if (selectMode && selectedIds.isNotEmpty()) {
                Button(
                    onClick = {
                        items.filter { it.id in selectedIds }.forEach(onSaveItemToDevice)
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" Save (${selectedIds.size})")
                }
                Button(
                    onClick = {
                        onDeleteItems(selectedIds)
                        selectedIds = emptySet()
                        selectMode = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Rose),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" Delete (${selectedIds.size})")
                }
            }
        }

        if (filtered.isEmpty()) {
            SectionCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("No media items match your filter", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Generate or upscale images in Studio, or clear your search filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (isExpandedWidth) 4 else 2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                    val isSelected = item.id in selectedIds
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.clickable {
                            if (selectMode) {
                                selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                            } else {
                                copiedSeed = false
                                viewerIndex = idx
                            }
                        }
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.2f)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                StudioImage(
                                    imageUri = item.imageUri,
                                    contentDescription = item.prompt,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (selectMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                                        },
                                        modifier = Modifier.align(Alignment.TopStart)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = item.workflowName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.mode.wire} · ${item.width}×${item.height} · ${item.seed}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val activeItem = viewerIndex?.let { filtered.getOrNull(it) }
    if (activeItem != null && viewerIndex != null) {
        Dialog(
            onDismissRequest = { viewerIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = StudioColors.DarkBg,
                contentColor = Color.White,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioColors.DarkBorder)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(activeItem.workflowName, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewerIndex = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close viewer", tint = Color.White)
                        }
                    }
                    HorizontalDivider(color = StudioColors.DarkBorder)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .background(Color.Black, RoundedCornerShape(10.dp))
                        ) {
                            StudioImage(
                                imageUri = activeItem.imageUri,
                                contentDescription = activeItem.prompt,
                                contentScale = if (fitCrop) ContentScale.Crop else ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { if ((viewerIndex ?: 0) > 0) viewerIndex = viewerIndex!! - 1 },
                                enabled = (viewerIndex ?: 0) > 0,
                                modifier = Modifier.align(Alignment.CenterStart)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous", tint = Color.White)
                            }
                            IconButton(
                                onClick = { if ((viewerIndex ?: 0) < filtered.lastIndex) viewerIndex = viewerIndex!! + 1 },
                                enabled = (viewerIndex ?: 0) < filtered.lastIndex,
                                modifier = Modifier.align(Alignment.CenterEnd)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next", tint = Color.White)
                            }
                            OutlinedButton(
                                onClick = { fitCrop = !fitCrop },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Icon(Icons.Default.Fullscreen, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(if (fitCrop) " Fit" else " Fill", color = Color.White)
                            }
                        }

                        Text("Prompt", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                        Surface(
                            color = StudioColors.DarkCard,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, StudioColors.DarkBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeItem.prompt.ifBlank { "No prompt recorded (upscale workflow)" },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        if (activeItem.negativePrompt.isNotBlank()) {
                            Text("Negative Prompt", style = MaterialTheme.typography.labelMedium, color = Color.Gray)
                            Surface(
                                color = StudioColors.DarkCard,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, StudioColors.DarkBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = activeItem.negativePrompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.LightGray,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Model", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text(activeItem.model, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color.White)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dimensions", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text("${activeItem.width}×${activeItem.height}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color.White)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sampler / Sched", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text("${activeItem.sampler} · ${activeItem.scheduler}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color.White)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Steps / CFG", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text("${activeItem.steps} · ${activeItem.cfg}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = Color.White)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Seed: ${activeItem.seed}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = Color.White
                            )
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(activeItem.seed.toString()))
                                copiedSeed = true
                            }) {
                                Icon(
                                    imageVector = if (copiedSeed) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    tint = StudioColors.IndigoBright,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(if (copiedSeed) " Copied" else " Copy Seed", color = StudioColors.IndigoBright)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onSendToStudio(activeItem, GenerationMode.IMG2IMG)
                                    viewerIndex = null
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(" Img2Img")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSendToStudio(activeItem, GenerationMode.INPAINT)
                                    viewerIndex = null
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(" Inpaint")
                            }
                            OutlinedButton(
                                onClick = {
                                    onSendToStudio(activeItem, GenerationMode.UPSCALE)
                                    viewerIndex = null
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ArrowOutward, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(" Upscale")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onSaveItemToDevice(activeItem) },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Text(" Save PNG")
                            }
                            OutlinedButton(
                                onClick = {
                                    onDeleteItems(setOf(activeItem.id))
                                    viewerIndex = null
                                },
                                border = BorderStroke(1.dp, StudioColors.Rose),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Delete", color = StudioColors.Rose)
                            }
                        }
                    }
                }
            }
        }
    }
}
