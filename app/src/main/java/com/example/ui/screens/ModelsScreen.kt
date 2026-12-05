package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ComfyObjectSummary
import com.example.model.LocalEngineSettings
import com.example.model.LocalModelProfile
import com.example.ui.components.DropdownSelector
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelsScreen(
    localModels: List<LocalModelProfile>,
    objectSummary: ComfyObjectSummary?,
    engineSettings: LocalEngineSettings,
    isExpandedWidth: Boolean,
    onAddLocalModel: (LocalModelProfile) -> Unit,
    onToggleModelInstalled: (String) -> Unit,
    onUpdateSettings: ((LocalEngineSettings) -> LocalEngineSettings) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var filename by remember { mutableStateOf("") }
    var family by remember { mutableStateOf("SDXL") }
    var accelerator by remember { mutableStateOf("Snapdragon NPU (Hexagon)") }
    var quantization by remember { mutableStateOf("W8A16") }
    var vramText by remember { mutableStateOf("4.2") }

    val leftPane: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Local Dream Execution Settings", style = MaterialTheme.typography.titleSmall)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropdownSelector(
                        label = "Precision",
                        selected = engineSettings.precision,
                        options = listOf("INT8 NPU", "W8A16", "FP16"),
                        onSelected = { p -> onUpdateSettings { it.copy(precision = p) } },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownSelector(
                        label = "Decode Tile Size",
                        selected = engineSettings.tileSize.toString(),
                        options = listOf("512", "768", "1024"),
                        optionLabel = { "$it px tiles" },
                        onSelected = { t -> onUpdateSettings { it.copy(tileSize = t.toIntOrNull() ?: 768) } },
                        modifier = Modifier.weight(1f)
                    )
                }

                SettingsToggleRow(
                    title = "Safety Filter Check",
                    subtitle = "Runs lightweight prompt screening on local studio runs.",
                    checked = engineSettings.safetyFilterEnabled,
                    leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, tint = StudioColors.Emerald, modifier = Modifier.size(16.dp)) },
                    onCheckedChange = { c -> onUpdateSettings { it.copy(safetyFilterEnabled = c) } }
                )
                SettingsToggleRow(
                    title = "Keep Media In Memory Only",
                    subtitle = "Skip persisting local generated images to app storage list.",
                    checked = engineSettings.keepMediaInMemoryOnly,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(keepMediaInMemoryOnly = c) } }
                )
                SettingsToggleRow(
                    title = "Auto-Retry HTTPS Fallback",
                    subtitle = "Retry workstation endpoints over HTTPS if HTTP fails.",
                    checked = engineSettings.autoRetryHttps,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(autoRetryHttps = c) } }
                )
            }

            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Register Local / Custom Model", style = MaterialTheme.typography.titleSmall)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name") },
                    placeholder = { Text("e.g. Pony Diffusion V6 NPU") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = filename,
                    onValueChange = { filename = it },
                    label = { Text("Model filename") },
                    placeholder = { Text("e.g. pony_v6_qnn.bin") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DropdownSelector(
                        label = "Family",
                        selected = family,
                        options = listOf("SD 1.5", "SDXL", "Flux / Z-Image", "Upscaler", "LoRA"),
                        onSelected = { family = it },
                        modifier = Modifier.weight(1f)
                    )
                    DropdownSelector(
                        label = "Accelerator",
                        selected = accelerator,
                        options = listOf("Snapdragon NPU (Hexagon)", "MNN CPU/GPU", "On-Device Canvas", "ComfyUI Remote"),
                        onSelected = { accelerator = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                    DropdownSelector(
                        label = "Quantization",
                        selected = quantization,
                        options = listOf("INT8 NPU", "W8A16", "FP16", "FP32"),
                        onSelected = { quantization = it },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = vramText,
                        onValueChange = { vramText = it },
                        label = { Text("VRAM (GB)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        if (name.isBlank() || filename.isBlank()) return@Button
                        onAddLocalModel(
                            LocalModelProfile(
                                id = "mdl-${System.currentTimeMillis()}",
                                name = name.trim(),
                                family = family,
                                accelerator = accelerator,
                                quantization = quantization,
                                filename = filename.trim(),
                                vramEstimateGb = (vramText.toDoubleOrNull() ?: 2.0).coerceAtLeast(0.2),
                                installed = true
                            )
                        )
                        name = ""
                        filename = ""
                    },
                    enabled = name.isNotBlank() && filename.isNotBlank(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_model_button")
                ) {
                    Text("Add Model Profile")
                }
            }
        }
    }

    val rightPane: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Model Inventory", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "${localModels.count { it.installed }} / ${localModels.size} active",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    localModels.forEachIndexed { idx, model ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(model.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${model.family} · ${model.accelerator} · ${model.quantization} · ${String.format(Locale.US, "%.1f GB", model.vramEstimateGb)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = model.filename,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (model.installed) StudioColors.Emerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (model.installed) StudioColors.Emerald else MaterialTheme.colorScheme.outline),
                                modifier = Modifier.clickable { onToggleModelInstalled(model.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (model.installed) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = StudioColors.Emerald, modifier = Modifier.size(14.dp))
                                    }
                                    Text(
                                        text = if (model.installed) "Enabled" else "Enable",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (model.installed) StudioColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (idx < localModels.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Remote ComfyUI Assets", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = if (objectSummary != null) "Synced /object_info" else "Not synced",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (objectSummary != null) {
                    val groups = listOf(
                        "Checkpoints" to objectSummary.checkpoints.size,
                        "UNETs" to objectSummary.unets.size,
                        "VAEs" to objectSummary.vaes.size,
                        "LoRAs" to objectSummary.loras.size,
                        "Upscalers" to objectSummary.upscalers.size,
                        "CLIPs" to objectSummary.clips.size,
                        "Samplers" to objectSummary.samplers.size,
                        "Schedulers" to objectSummary.schedulers.size
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groups.forEach { (label, count) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(count.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Test and connect a ComfyUI workstation in the Workstations tab to populate live checkpoints, UNETs, and LoRAs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Models & Local Dream Engine", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Configure quantized NPU/MNN weights, tile decoding, safety filters, and remote ComfyUI checkpoints.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (isExpandedWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.weight(5f)) { leftPane() }
                Box(modifier = Modifier.weight(7f)) { rightPane() }
            }
        } else {
            leftPane()
            rightPane()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (leadingIcon != null) leadingIcon()
                    Text(title, style = MaterialTheme.typography.labelMedium)
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
