package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Presets
import com.example.model.PromptPreset
import com.example.ui.theme.JetBrainsMono
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PromptEditor(
    positivePrompt: String,
    negativePrompt: String,
    onPositiveChange: (String) -> Unit,
    onNegativeChange: (String) -> Unit,
    presets: List<PromptPreset>,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (PromptPreset) -> Unit
) {
    var activeTab by remember { mutableStateOf("positive") }
    var showLibrary by remember { mutableStateOf(false) }
    var presetSearch by remember { mutableStateOf("") }
    var newPresetName by remember { mutableStateOf("") }

    val currentText = if (activeTab == "positive") positivePrompt else negativePrompt
    var textFieldValue by remember(activeTab, currentText) {
        mutableStateOf(
            TextFieldValue(
                text = currentText,
                selection = TextRange(currentText.length)
            )
        )
    }

    val setTextValue: (String) -> Unit = { next ->
        if (activeTab == "positive") onPositiveChange(next) else onNegativeChange(next)
    }

    val queryTokenAndSuggestions = remember(currentText) {
        val parts = currentText.split(",")
        val rawLast = parts.lastOrNull().orEmpty().trim().lowercase().trimStart('(', '[', ' ')
        if (rawLast.length < 2) {
            "" to emptyList()
        } else {
            val matches = Presets.TAG_DICTIONARY.filter { it.tag.lowercase().contains(rawLast) }.take(6)
            rawLast to matches
        }
    }

    val insertTag: (String) -> Unit = { tag ->
        val parts = currentText.split(",").toMutableList()
        parts[parts.lastIndex] = (if (parts.size > 1) " " else "") + tag
        val next = parts.joinToString(",") + ", "
        setTextValue(next)
        textFieldValue = TextFieldValue(next, TextRange(next.length))
    }

    val adjustWeight: (Double) -> Unit = { delta ->
        val sel = textFieldValue.selection
        val hasSel = !sel.collapsed && sel.min < sel.max && sel.max <= currentText.length
        val start = if (hasSel) sel.min else {
            val lastComma = currentText.lastIndexOf(',')
            if (lastComma >= 0) lastComma + 1 else 0
        }
        val end = if (hasSel) sel.max else currentText.length
        val rawSlice = currentText.substring(start, end)
        val trimmed = rawSlice.trim()
        if (trimmed.isNotEmpty()) {
            val leadingSpaces = rawSlice.takeWhile { it == ' ' }
            val trailingSpaces = rawSlice.takeLastWhile { it == ' ' }
            val weightedRegex = Regex("^\\((.+):([\\d.]+)\\)$")
            val match = weightedRegex.matchEntire(trimmed)
            val replacement = if (match != null) {
                val inner = match.groupValues[1]
                val oldW = match.groupValues[2].toDoubleOrNull() ?: 1.0
                val nextW = max(0.2, min(2.0, ((oldW + delta) * 10).toInt() / 10.0))
                if (nextW == 1.0) inner else String.format(Locale.US, "(%s:%.1f)", inner, nextW)
            } else {
                val nextW = ((1.0 + delta) * 10).toInt() / 10.0
                String.format(Locale.US, "(%s:%.1f)", trimmed, nextW)
            }
            val updated = currentText.substring(0, start) + leadingSpaces + replacement + trailingSpaces + currentText.substring(end)
            setTextValue(updated)
            textFieldValue = TextFieldValue(updated, TextRange(updated.length))
        }
    }

    val filteredPresets = remember(presets, presetSearch) {
        val q = presetSearch.trim().lowercase()
        if (q.isEmpty()) presets
        else presets.filter {
            it.name.lowercase().contains(q) ||
                it.positive.lowercase().contains(q) ||
                it.tags.any { t -> t.lowercase().contains(q) }
        }
    }

    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("positive" to "Positive", "negative" to "Negative").forEach { (id, title) ->
                    val selected = activeTab == id
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clickable { activeTab = id }
                            .testTag("prompt_tab_$id")
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { adjustWeight(-0.1) },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("weight_minus_button")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease weight", modifier = Modifier.size(14.dp))
                }
                OutlinedButton(
                    onClick = { adjustWeight(0.1) },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("weight_plus_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase weight", modifier = Modifier.size(14.dp))
                }
                OutlinedButton(
                    onClick = { showLibrary = !showLibrary },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (showLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier.testTag("prompt_library_toggle")
                ) {
                    Icon(Icons.Default.Bookmarks, contentDescription = "Prompt Library", modifier = Modifier.size(15.dp))
                }
            }
        }

        OutlinedTextField(
            value = textFieldValue,
            onValueChange = { next ->
                textFieldValue = next
                if (next.text != currentText) {
                    setTextValue(next.text)
                }
            },
            placeholder = {
                Text(
                    text = if (activeTab == "positive") {
                        "Describe your scene... Type 2+ letters for tag autocomplete, highlight words & tap +/- for (tag:1.2) weights."
                    } else {
                        "Elements to exclude (e.g., blurry, watermark, low contrast, oversaturated)..."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            minLines = 3,
            maxLines = 6,
            textStyle = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("prompt_input_field")
        )

        val (queryToken, suggestions) = queryTokenAndSuggestions
        AnimatedVisibility(visible = queryToken.isNotEmpty() && suggestions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tag suggestions for \"$queryToken\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tap to insert",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    suggestions.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { insertTag(entry.tag) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.tag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${entry.category} · ${entry.usageCount}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < suggestions.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap +/- to adjust (tag:1.2) weight",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${currentText.length} chars",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = showLibrary) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = presetSearch,
                    onValueChange = { presetSearch = it },
                    placeholder = { Text("Search saved prompts or tags...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPresetName,
                        onValueChange = { newPresetName = it },
                        placeholder = { Text("New preset name...", style = MaterialTheme.typography.bodySmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newPresetName.isNotBlank()) {
                                onSavePreset(newPresetName.trim())
                                newPresetName = ""
                            }
                        },
                        enabled = newPresetName.isNotBlank(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(" Save", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Column(
                    modifier = Modifier.heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredPresets.forEach { preset ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onApplyPreset(preset) }
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = preset.tags.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = preset.positive,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
