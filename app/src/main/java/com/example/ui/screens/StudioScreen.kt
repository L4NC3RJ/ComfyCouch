package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.Presets
import com.example.engine.ComfyCompiler
import com.example.model.ArchitectureMode
import com.example.model.ComfyObjectSummary
import com.example.model.ExecutionBackend
import com.example.model.GalleryItem
import com.example.model.GenerationMode
import com.example.model.GenerationParams
import com.example.model.PromptPreset
import com.example.model.StudioTab
import com.example.model.WorkflowTemplate
import com.example.ui.components.DropdownSelector
import com.example.ui.components.InpaintCanvas
import com.example.ui.components.LabeledSlider
import com.example.ui.components.PromptEditor
import com.example.ui.components.SectionCard
import com.example.ui.components.StudioImage
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    params: GenerationParams,
    workflows: List<WorkflowTemplate>,
    presets: List<PromptPreset>,
    gallery: List<GalleryItem>,
    backend: ExecutionBackend,
    objectSummary: ComfyObjectSummary?,
    isGenerating: Boolean,
    generationStatusText: String,
    isExpandedWidth: Boolean,
    onSwitchMode: (GenerationMode) -> Unit,
    onUpdateParams: ((GenerationParams) -> GenerationParams) -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (PromptPreset) -> Unit,
    onAddLora: () -> Unit,
    onUpdateLora: (String, (com.example.model.LoRAChainItem) -> com.example.model.LoRAChainItem) -> Unit,
    onRemoveLora: (String) -> Unit,
    onGenerate: (Boolean) -> Unit,
    onCopySourceUri: (android.net.Uri) -> String?,
    onNavigateTab: (StudioTab) -> Unit
) {
    var showJsonModal by remember { mutableStateOf(false) }
    var showGalleryPicker by remember { mutableStateOf(false) }
    var compareBeforeAfter by remember { mutableStateOf(false) }
    var copiedJson by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val internalUri = onCopySourceUri(uri) ?: uri.toString()
            onUpdateParams { it.copy(sourceImageUri = internalUri, maskFilePath = null) }
        }
    }

    val matchingWorkflows = remember(workflows, params.mode) {
        workflows.filter { it.enabledInStudio && it.mode == params.mode }.ifEmpty { workflows }
    }
    val activeWorkflow = remember(workflows, matchingWorkflows, params.workflowId) {
        workflows.firstOrNull { it.id == params.workflowId } ?: matchingWorkflows.firstOrNull() ?: workflows.first()
    }
    val latestResult = gallery.firstOrNull()

    val checkpointOptions = objectSummary?.checkpoints?.takeIf { it.isNotEmpty() }
        ?: listOf("sd_xl_base_1.0.safetensors", "juggernautXL_v9Rdphoto2.safetensors", "dreamshaper_8.safetensors")
    val unetOptions = objectSummary?.unets?.takeIf { it.isNotEmpty() }
        ?: listOf("flux1-dev-fp8.safetensors", "z_image_turbo_bf16.safetensors", "wan2.2_t2v_14B_fp8.safetensors")
    val loraOptions = objectSummary?.loras?.takeIf { it.isNotEmpty() }
        ?: listOf("add_more_details.safetensors", "film_grain_xl.safetensors", "wan2.2_turbo_lora.safetensors")
    val upscalerOptions = objectSummary?.upscalers?.takeIf { it.isNotEmpty() }
        ?: listOf("4x_UltraSharpV2_Lite.pth", "RealESRGAN_x4plus_anime_6B.pth", "RealESRGAN_x4plus.pth")
    val samplerList = objectSummary?.samplers?.takeIf { it.isNotEmpty() } ?: Presets.SAMPLER_OPTIONS
    val schedulerList = objectSummary?.schedulers?.takeIf { it.isNotEmpty() } ?: Presets.SCHEDULER_OPTIONS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Mode strip & Workflow selector
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GenerationMode.entries.forEach { m ->
                val selected = params.mode == m
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .clickable { onSwitchMode(m) }
                        .testTag("mode_chip_${m.wire}")
                ) {
                    Text(
                        text = m.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DropdownSelector(
                label = null,
                selected = activeWorkflow.id,
                options = matchingWorkflows.map { it.id },
                optionLabel = { id -> workflows.firstOrNull { it.id == id }?.name ?: id },
                onSelected = { chosenId ->
                    val chosen = workflows.firstOrNull { it.id == chosenId }
                    onUpdateParams {
                        it.copy(
                            workflowId = chosenId,
                            architecture = chosen?.architecture ?: it.architecture
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { showJsonModal = true },
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("api_json_button")
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(" API JSON", style = MaterialTheme.typography.labelMedium)
            }
        }

        val previewPane: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SectionCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (params.mode) {
                                    GenerationMode.INPAINT -> "Inpainting Canvas"
                                    GenerationMode.IMG2IMG -> "Img2Img Source & Output"
                                    GenerationMode.UPSCALE -> "Neural & Local Upscaler"
                                    else -> "Generation Preview"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${params.width}×${params.height} · ${if (backend == ExecutionBackend.LOCAL) "Local Studio Mode" else "ComfyUI Remote"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if ((params.mode == GenerationMode.IMG2IMG || params.mode == GenerationMode.INPAINT || params.mode == GenerationMode.UPSCALE) &&
                                params.sourceImageUri != null && latestResult != null
                            ) {
                                OutlinedButton(
                                    onClick = { compareBeforeAfter = !compareBeforeAfter },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (compareBeforeAfter) "Canvas" else "Compare",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                            if (latestResult != null) {
                                TextButton(onClick = { onNavigateTab(StudioTab.GALLERY) }) {
                                    Text("Gallery", style = MaterialTheme.typography.labelMedium)
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }

                    when {
                        params.mode == GenerationMode.INPAINT && !compareBeforeAfter -> {
                            InpaintCanvas(
                                sourceImageUri = params.sourceImageUri,
                                maskFilePath = params.maskFilePath,
                                onPickDeviceImage = {
                                    pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onOpenGalleryPicker = { showGalleryPicker = true },
                                onMaskFileUpdated = { path -> onUpdateParams { it.copy(maskFilePath = path) } }
                            )
                        }
                        params.mode == GenerationMode.IMG2IMG || params.mode == GenerationMode.UPSCALE -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Source input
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
                                        Text("Source Input", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(
                                                onClick = {
                                                    pickImageLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                                }
                                            ) {
                                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Text(" Photo")
                                            }
                                            TextButton(onClick = { showGalleryPicker = true }) {
                                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Text(" Gallery")
                                            }
                                        }
                                    }
                                    if (params.sourceImageUri != null) {
                                        StudioImage(
                                            imageUri = params.sourceImageUri,
                                            contentDescription = "Source input",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(190.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Choose a source image", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }

                                // Output result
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
                                        Text("Processed Result", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (latestResult != null) {
                                            Text(
                                                "${latestResult.width}×${latestResult.height}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (latestResult != null) {
                                        StudioImage(
                                            imageUri = latestResult.imageUri,
                                            contentDescription = "Processed output",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(210.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (params.mode == GenerationMode.UPSCALE) {
                                                    "Run Upscale to sharpen and enlarge on-device or via ComfyUI"
                                                } else {
                                                    "Run Img2Img to transform the source image"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp, max = 380.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (latestResult != null) {
                                    StudioImage(
                                        imageUri = latestResult.imageUri,
                                        contentDescription = latestResult.prompt,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("Ready to generate with ${activeWorkflow.name}", style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                                        Text(
                                            "Enter a prompt below or select a preset. Connect a remote ComfyUI workstation in Workstations for GPU rendering, or preview locally.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }

                                if (isGenerating) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.72f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(color = StudioColors.IndigoBright)
                                            Text(
                                                text = generationStatusText.ifBlank { "Running workflow..." },
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (params.mode != GenerationMode.UPSCALE) {
                    PromptEditor(
                        positivePrompt = params.positivePrompt,
                        negativePrompt = params.negativePrompt,
                        onPositiveChange = { v -> onUpdateParams { it.copy(positivePrompt = v) } },
                        onNegativeChange = { v -> onUpdateParams { it.copy(negativePrompt = v) } },
                        presets = presets,
                        onSavePreset = onSavePreset,
                        onApplyPreset = onApplyPreset
                    )
                }
            }
        }

        val controlsPane: @Composable () -> Unit = {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onGenerate(false) },
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("generate_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = when {
                                isGenerating -> " Running..."
                                params.mode == GenerationMode.UPSCALE -> " Upscale ${params.upscaleFactor}×"
                                else -> " Generate"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    if (backend == ExecutionBackend.COMFYUI) {
                        OutlinedButton(
                            onClick = { onGenerate(true) },
                            enabled = !isGenerating,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Front", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (params.mode == GenerationMode.UPSCALE) {
                    DropdownSelector(
                        label = "Upscale Model",
                        selected = params.upscaleModel,
                        options = upscalerOptions,
                        onSelected = { m -> onUpdateParams { it.copy(upscaleModel = m) } }
                    )
                    Text("Scale Factor", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4).forEach { factor ->
                            val selected = params.upscaleFactor == factor
                            OutlinedButton(
                                onClick = { onUpdateParams { it.copy(upscaleFactor = factor) } },
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("${factor}× Resolution", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    LabeledSlider(
                        label = "Crisp Edge Sharpening",
                        valueText = "${(params.sharpenStrength * 100).roundToInt()}%",
                        value = params.sharpenStrength,
                        onValueChange = { v -> onUpdateParams { it.copy(sharpenStrength = v) } },
                        valueRange = 0f..1f
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Architecture", style = MaterialTheme.typography.labelMedium)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ArchitectureMode.entries.forEach { arch ->
                                val selected = params.architecture == arch
                                Surface(
                                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable { onUpdateParams { it.copy(architecture = arch) } }
                                ) {
                                    Text(
                                        text = arch.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (params.architecture == ArchitectureMode.CHECKPOINT) {
                        DropdownSelector(
                            label = null,
                            selected = params.checkpointModel,
                            options = checkpointOptions,
                            onSelected = { ckpt -> onUpdateParams { it.copy(checkpointModel = ckpt) } }
                        )
                    } else {
                        DropdownSelector(
                            label = null,
                            selected = params.unetModel,
                            options = unetOptions,
                            onSelected = { u -> onUpdateParams { it.copy(unetModel = u) } }
                        )
                        OutlinedTextField(
                            value = params.vaeModel,
                            onValueChange = { v -> onUpdateParams { it.copy(vaeModel = v) } },
                            label = { Text("VAE filename") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Dimensions", style = MaterialTheme.typography.labelMedium)
                        Text(
                            "${params.width} × ${params.height}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Presets.ASPECT_PRESETS.forEach { preset ->
                            val selected = params.width == preset.width && params.height == preset.height
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    onUpdateParams { it.copy(width = preset.width, height = preset.height) }
                                }
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DropdownSelector(
                            label = "Sampler",
                            selected = params.sampler,
                            options = samplerList,
                            onSelected = { s -> onUpdateParams { it.copy(sampler = s) } },
                            modifier = Modifier.weight(1f)
                        )
                        DropdownSelector(
                            label = "Scheduler",
                            selected = params.scheduler,
                            options = schedulerList,
                            onSelected = { s -> onUpdateParams { it.copy(scheduler = s) } },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LabeledSlider(
                        label = "Steps",
                        valueText = params.steps.toString(),
                        value = params.steps.toFloat(),
                        onValueChange = { v -> onUpdateParams { it.copy(steps = v.roundToInt().coerceIn(1, 60)) } },
                        valueRange = 1f..60f
                    )
                    LabeledSlider(
                        label = "CFG Scale",
                        valueText = String.format(Locale.US, "%.1f", params.cfg),
                        value = params.cfg,
                        onValueChange = { v ->
                            val snapped = (v * 2f).roundToInt() / 2f
                            onUpdateParams { it.copy(cfg = snapped) }
                        },
                        valueRange = 1f..20f
                    )

                    if (params.mode == GenerationMode.IMG2IMG || params.mode == GenerationMode.INPAINT) {
                        LabeledSlider(
                            label = "Denoise Strength",
                            valueText = String.format(Locale.US, "%.2f", params.denoise),
                            value = params.denoise,
                            onValueChange = { v ->
                                val snapped = (v * 20f).roundToInt() / 20f
                                onUpdateParams { it.copy(denoise = snapped) }
                            },
                            valueRange = 0.05f..1f
                        )
                    }

                    if (params.mode == GenerationMode.TXT2VID) {
                        LabeledSlider(
                            label = "Frames (4n+1)",
                            valueText = params.videoFrames.toString(),
                            value = params.videoFrames.toFloat(),
                            onValueChange = { v ->
                                val snapped = ComfyCompiler.snapToVideoFrameGrid(v.roundToInt(), 4)
                                onUpdateParams { it.copy(videoFrames = snapped) }
                            },
                            valueRange = 9f..121f
                        )
                        LabeledSlider(
                            label = "FPS",
                            valueText = params.videoFps.toString(),
                            value = params.videoFps.toFloat(),
                            onValueChange = { v -> onUpdateParams { it.copy(videoFps = v.roundToInt()) } },
                            valueRange = 8f..30f
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = params.seed.toString(),
                            onValueChange = { txt ->
                                val parsed = txt.toLongOrNull() ?: 0L
                                onUpdateParams { it.copy(seed = parsed) }
                            },
                            label = { Text("Seed") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            onUpdateParams { it.copy(seed = Random.nextLong(1L, 999_999_999L)) }
                        }) {
                            Icon(Icons.Default.Shuffle, contentDescription = "Randomize seed")
                        }
                        IconButton(onClick = {
                            onUpdateParams { it.copy(lockSeed = !it.lockSeed) }
                        }) {
                            Icon(
                                imageVector = if (params.lockSeed) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (params.lockSeed) "Seed locked" else "Seed unlocked",
                                tint = if (params.lockSeed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("LoRA Chain (${params.loras.size}/5)", style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(
                            onClick = onAddLora,
                            enabled = params.loras.size < 5
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(" Add LoRA")
                        }
                    }

                    if (params.loras.isEmpty()) {
                        Text(
                            "No LoRAs chained. Added LoRAs are dynamically wired into your ComfyUI graph.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        params.loras.forEach { lora ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Checkbox(
                                        checked = lora.enabled,
                                        onCheckedChange = { checked -> onUpdateLora(lora.id) { it.copy(enabled = checked) } }
                                    )
                                    DropdownSelector(
                                        label = null,
                                        selected = lora.name,
                                        options = loraOptions,
                                        onSelected = { name -> onUpdateLora(lora.id) { it.copy(name = name) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { onRemoveLora(lora.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove LoRA", tint = StudioColors.Rose)
                                    }
                                }
                                LabeledSlider(
                                    label = "Model Strength",
                                    valueText = String.format(Locale.US, "%.2f", lora.strengthModel),
                                    value = lora.strengthModel,
                                    onValueChange = { v -> onUpdateLora(lora.id) { it.copy(strengthModel = (v * 20f).roundToInt() / 20f) } },
                                    valueRange = -2f..2f
                                )
                                LabeledSlider(
                                    label = "CLIP Strength",
                                    valueText = String.format(Locale.US, "%.2f", lora.strengthClip),
                                    value = lora.strengthClip,
                                    onValueChange = { v -> onUpdateLora(lora.id) { it.copy(strengthClip = (v * 20f).roundToInt() / 20f) } },
                                    valueRange = -2f..2f
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isExpandedWidth) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(modifier = Modifier.weight(7f)) { previewPane() }
                Box(modifier = Modifier.weight(5f)) { controlsPane() }
            }
        } else {
            previewPane()
            controlsPane()
        }
    }

    if (showJsonModal) {
        val compiledJson = remember(activeWorkflow, params) {
            ComfyCompiler.compileComfyApiWorkflowJson(activeWorkflow, params)
        }
        Dialog(onDismissRequest = { showJsonModal = false }) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Compiled ComfyUI API JSON", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Live payload for ${activeWorkflow.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(compiledJson))
                                copiedJson = true
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(if (copiedJson) " Copied" else " Copy", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = compiledJson,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        OutlinedButton(onClick = { showJsonModal = false }, shape = RoundedCornerShape(8.dp)) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }

    if (showGalleryPicker) {
        Dialog(onDismissRequest = { showGalleryPicker = false }) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Select Source Image", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showGalleryPicker = false }) { Text("Cancel") }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(gallery, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.clickable {
                                    onUpdateParams { it.copy(sourceImageUri = item.imageUri, maskFilePath = null) }
                                    showGalleryPicker = false
                                }
                            ) {
                                Column {
                                    StudioImage(
                                        imageUri = item.imageUri,
                                        contentDescription = item.prompt,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.2f)
                                    )
                                    Text(
                                        text = item.workflowName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(6.dp)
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
