package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.Presets
import com.example.engine.ComfyCompiler
import com.example.model.FieldMapping
import com.example.model.NodePosition
import com.example.model.WorkflowNode
import com.example.model.WorkflowTemplate
import com.example.ui.components.DropdownSelector
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import kotlin.math.roundToInt

private enum class WorkflowEditorTab(val label: String) {
    GRAPH("Graph"),
    VALUES("Node Values"),
    STRUCTURE("Edit Structure"),
    MAP("Map Fields")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkflowsScreen(
    workflows: List<WorkflowTemplate>,
    isExpandedWidth: Boolean,
    onSaveWorkflow: (WorkflowTemplate) -> Unit,
    onDeleteWorkflow: (String) -> Unit,
    onUseInStudio: (WorkflowTemplate) -> Unit
) {
    var selectedId by remember(workflows) { mutableStateOf(workflows.firstOrNull()?.id.orEmpty()) }
    var editorTab by remember { mutableStateOf(WorkflowEditorTab.GRAPH) }
    var showImport by remember { mutableStateOf(false) }
    var importName by remember { mutableStateOf("") }
    var importJson by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var copiedId by remember { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    val selectedWorkflow = remember(workflows, selectedId) {
        workflows.firstOrNull { it.id == selectedId } ?: workflows.firstOrNull()
    }

    val edges = remember(selectedWorkflow) {
        if (selectedWorkflow == null) emptyList()
        else buildList {
            for (node in selectedWorkflow.nodes) {
                for ((key, valObj) in node.inputs) {
                    if (valObj is List<*> && valObj.size >= 2 && valObj[0] != null) {
                        add(Triple(valObj[0].toString(), node.id, key))
                    }
                }
            }
        }
    }

    val listPane: @Composable () -> Unit = {
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Workflows", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Toggle templates enabled in Studio",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showImport = true },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("import_workflow_button")
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Text(" Import", style = MaterialTheme.typography.labelMedium)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                workflows.forEach { wf ->
                    val active = wf.id == selectedWorkflow?.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedId = wf.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = wf.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${wf.mode.wire} · ${wf.architecture.wire} · ${wf.nodes.size} nodes",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = wf.enabledInStudio,
                                    onCheckedChange = { checked ->
                                        onSaveWorkflow(wf.copy(enabledInStudio = checked))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val detailPane: @Composable () -> Unit = {
        if (selectedWorkflow != null) {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(selectedWorkflow.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        selectedWorkflow.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onUseInStudio(selectedWorkflow) },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(" Open in Studio", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(ComfyCompiler.exportWorkflowTemplateJson(selectedWorkflow)))
                                copiedId = selectedWorkflow.id
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedId == selectedWorkflow.id) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = if (copiedId == selectedWorkflow.id) StudioColors.Emerald else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(if (copiedId == selectedWorkflow.id) " Copied" else " Export")
                        }
                        if (selectedWorkflow.isCustom) {
                            OutlinedButton(
                                onClick = { onDeleteWorkflow(selectedWorkflow.id) },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete workflow", tint = StudioColors.Rose, modifier = Modifier.size(15.dp))
                                Text(" Delete", color = StudioColors.Rose)
                            }
                        }
                    }
                }

                // 4 Sub-tabs: Graph, Node Values, Edit Structure, Map Fields
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WorkflowEditorTab.entries.forEach { tab ->
                        val active = editorTab == tab
                        val icon = when (tab) {
                            WorkflowEditorTab.GRAPH -> Icons.Default.Hub
                            WorkflowEditorTab.VALUES -> Icons.Default.Tune
                            WorkflowEditorTab.STRUCTURE -> Icons.Default.AccountTree
                            WorkflowEditorTab.MAP -> Icons.Default.Link
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                            modifier = Modifier.clickable { editorTab = tab }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(tab.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                when (editorTab) {
                    WorkflowEditorTab.GRAPH -> {
                        val hScroll = rememberScrollState()
                        val vScroll = rememberScrollState()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(380.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .horizontalScroll(hScroll)
                                .verticalScroll(vScroll)
                        ) {
                            Box(modifier = Modifier.size(width = 1420.dp, height = 520.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val density = this.density
                                    for ((fromId, toId, _) in edges) {
                                        val fromNode = selectedWorkflow.nodes.firstOrNull { it.id == fromId } ?: continue
                                        val toNode = selectedWorkflow.nodes.firstOrNull { it.id == toId } ?: continue
                                        val x1 = (fromNode.position.x + 210f) * density
                                        val y1 = (fromNode.position.y + 42f) * density
                                        val x2 = toNode.position.x * density
                                        val y2 = (toNode.position.y + 42f) * density
                                        val cx = (x1 + x2) / 2f
                                        val path = Path().apply {
                                            moveTo(x1, y1)
                                            cubicTo(cx, y1, cx, y2, x2, y2)
                                        }
                                        drawPath(
                                            path = path,
                                            color = StudioColors.IndigoBright.copy(alpha = 0.6f),
                                            style = Stroke(width = 2.5f * density)
                                        )
                                    }
                                }

                                selectedWorkflow.nodes.forEach { node ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        shadowElevation = 2.dp,
                                        modifier = Modifier
                                            .offset { IntOffset(node.position.x.dp.roundToPx(), node.position.y.dp.roundToPx()) }
                                            .width(210.dp)
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = node.title ?: node.classType,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text(
                                                    text = "#${node.id}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = node.classType,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                node.inputs.entries.take(4).forEach { (k, v) ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text(
                                                            text = k,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = if (v is List<*>) "← #${v.firstOrNull()}" else v.toString(),
                                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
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
                        }
                    }

                    WorkflowEditorTab.VALUES -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            selectedWorkflow.nodes.forEach { node ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(node.title ?: node.classType, style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            "Node #${node.id} · ${node.classType}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    node.inputs.forEach { (key, value) ->
                                        if (value is List<*>) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "$key: Linked from Node #${value.getOrNull(0)} (slot ${value.getOrNull(1)})",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(8.dp)
                                                )
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = value?.toString().orEmpty(),
                                                onValueChange = { raw ->
                                                    val nextVal: Any = when (value) {
                                                        is Int -> raw.toIntOrNull() ?: value
                                                        is Long -> raw.toLongOrNull() ?: value
                                                        is Double -> raw.toDoubleOrNull() ?: value
                                                        is Float -> raw.toFloatOrNull() ?: value
                                                        is Boolean -> raw.equals("true", ignoreCase = true)
                                                        else -> raw
                                                    }
                                                    val updatedNodes = selectedWorkflow.nodes.map { n ->
                                                        if (n.id == node.id) {
                                                            n.copy(inputs = n.inputs.toMutableMap().apply { put(key, nextVal) })
                                                        } else n
                                                    }
                                                    onSaveWorkflow(selectedWorkflow.copy(nodes = updatedNodes))
                                                },
                                                label = { Text(key, style = MaterialTheme.typography.labelSmall) },
                                                singleLine = true,
                                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    WorkflowEditorTab.STRUCTURE -> {
                        Text("Add Node from Catalog", style = MaterialTheme.typography.labelMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Presets.NODE_CATALOG.forEach { spec ->
                                OutlinedButton(
                                    onClick = {
                                        val numericIds = selectedWorkflow.nodes.mapNotNull { it.id.toIntOrNull() }
                                        val nextId = ((numericIds.maxOrNull() ?: 20) + 1).toString()
                                        val col = selectedWorkflow.nodes.size % 4
                                        val row = selectedWorkflow.nodes.size / 4
                                        val newNode = WorkflowNode(
                                            id = nextId,
                                            classType = spec.classType,
                                            title = spec.title,
                                            position = NodePosition(40f + col * 280f, 80f + row * 190f),
                                            inputs = spec.defaultInputs.toMap()
                                        )
                                        onSaveWorkflow(selectedWorkflow.copy(nodes = selectedWorkflow.nodes + newNode))
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Text(" ${spec.classType}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            selectedWorkflow.nodes.forEach { node ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(node.title ?: node.classType, style = MaterialTheme.typography.labelMedium)
                                            Text(
                                                "#${node.id} · ${node.classType}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            onSaveWorkflow(
                                                selectedWorkflow.copy(
                                                    nodes = selectedWorkflow.nodes.filterNot { it.id == node.id },
                                                    mappings = selectedWorkflow.mappings.filterNot { it.nodeId == node.id }
                                                )
                                            )
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove node", tint = StudioColors.Rose)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    WorkflowEditorTab.MAP -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Bind Studio UI fields to node inputs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val firstNode = selectedWorkflow.nodes.firstOrNull() ?: return@Button
                                    val firstKey = firstNode.inputs.keys.firstOrNull() ?: "text"
                                    val mapItem = FieldMapping("positive_prompt", "Positive Prompt", firstNode.id, firstKey)
                                    onSaveWorkflow(selectedWorkflow.copy(mappings = selectedWorkflow.mappings + mapItem))
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(" Add Mapping")
                            }
                        }

                        selectedWorkflow.mappings.forEachIndexed { idx, mapping ->
                            val targetNode = selectedWorkflow.nodes.firstOrNull { it.id == mapping.nodeId }
                            val inputKeys = targetNode?.inputs?.keys?.toList()?.ifEmpty { listOf(mapping.inputKey) }
                                ?: listOf(mapping.inputKey)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DropdownSelector(
                                        label = "Studio Field",
                                        selected = mapping.studioField,
                                        options = Presets.STUDIO_FIELD_OPTIONS.map { it.first },
                                        optionLabel = { key -> Presets.STUDIO_FIELD_OPTIONS.firstOrNull { it.first == key }?.second ?: key },
                                        onSelected = { f ->
                                            val lbl = Presets.STUDIO_FIELD_OPTIONS.firstOrNull { it.first == f }?.second ?: f
                                            val next = selectedWorkflow.mappings.mapIndexed { i, m ->
                                                if (i == idx) m.copy(studioField = f, label = lbl) else m
                                            }
                                            onSaveWorkflow(selectedWorkflow.copy(mappings = next))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        onSaveWorkflow(selectedWorkflow.copy(mappings = selectedWorkflow.mappings.filterIndexed { i, _ -> i != idx }))
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove mapping", tint = StudioColors.Rose)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DropdownSelector(
                                        label = "Node",
                                        selected = mapping.nodeId,
                                        options = selectedWorkflow.nodes.map { it.id },
                                        optionLabel = { nid ->
                                            val n = selectedWorkflow.nodes.firstOrNull { it.id == nid }
                                            "#$nid ${n?.classType.orEmpty()}"
                                        },
                                        onSelected = { nid ->
                                            val n = selectedWorkflow.nodes.firstOrNull { it.id == nid }
                                            val firstKey = n?.inputs?.keys?.firstOrNull().orEmpty()
                                            val next = selectedWorkflow.mappings.mapIndexed { i, m ->
                                                if (i == idx) m.copy(nodeId = nid, inputKey = firstKey) else m
                                            }
                                            onSaveWorkflow(selectedWorkflow.copy(mappings = next))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    DropdownSelector(
                                        label = "Input Key",
                                        selected = mapping.inputKey,
                                        options = inputKeys,
                                        onSelected = { key ->
                                            val next = selectedWorkflow.mappings.mapIndexed { i, m ->
                                                if (i == idx) m.copy(inputKey = key) else m
                                            }
                                            onSaveWorkflow(selectedWorkflow.copy(mappings = next))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isExpandedWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.weight(4f)) { listPane() }
                Box(modifier = Modifier.weight(8f)) { detailPane() }
            }
        } else {
            listPane()
            detailPane()
        }
    }

    if (showImport) {
        Dialog(onDismissRequest = { showImport = false }) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Import ComfyUI API or Template JSON", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = importName,
                        onValueChange = { importName = it },
                        label = { Text("Workflow name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = importJson,
                        onValueChange = { importJson = it },
                        label = { Text("Paste ComfyUI API JSON...") },
                        minLines = 6,
                        maxLines = 10,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (importError != null) {
                        Text(importError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = StudioColors.Rose)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showImport = false }) { Text("Cancel") }
                        Button(onClick = {
                            try {
                                importError = null
                                val parsed = ComfyCompiler.parseImportedWorkflowJson(
                                    importJson,
                                    importName.trim().ifBlank { "Imported ComfyUI Workflow" }
                                )
                                onSaveWorkflow(parsed)
                                selectedId = parsed.id
                                importName = ""
                                importJson = ""
                                showImport = false
                            } catch (e: Exception) {
                                importError = e.message ?: "Invalid JSON workflow"
                            }
                        }) {
                            Text("Import")
                        }
                    }
                }
            }
        }
    }
}
