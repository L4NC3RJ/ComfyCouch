package com.example.engine

import com.example.model.ArchitectureMode
import com.example.model.FieldMapping
import com.example.model.GenerationMode
import com.example.model.GenerationParams
import com.example.model.NodePosition
import com.example.model.WorkflowNode
import com.example.model.WorkflowTemplate
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

object ComfyCompiler {

    private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun snapToVideoFrameGrid(frames: Int, step: Int = 4): Int {
        val clamped = max(5, frames)
        val n = max(1, ((clamped - 1).toDouble() / step).roundToInt())
        return n * step + 1
    }

    fun compileComfyApiWorkflow(
        template: WorkflowTemplate,
        params: GenerationParams,
        uploadedSourceFilename: String? = null,
        uploadedMaskFilename: String? = null
    ): Map<String, Map<String, Any?>> {
        val clonedNodes = linkedMapOf<String, MutableMap<String, Any?>>()

        for (node in template.nodes) {
            val copiedInputs = deepCopyMap(node.inputs)
            val nodeObj = linkedMapOf<String, Any?>(
                "class_type" to node.classType,
                "inputs" to copiedInputs
            )
            if (!node.title.isNullOrBlank()) {
                nodeObj["_meta"] = mapOf("title" to node.title)
            }
            clonedNodes[node.id] = nodeObj
        }

        val fieldValues: Map<String, Any> = mapOf(
            "positive_prompt" to params.positivePrompt,
            "negative_prompt" to params.negativePrompt,
            "seed" to params.seed,
            "steps" to params.steps,
            "cfg" to params.cfg.toDouble(),
            "sampler_name" to params.sampler,
            "scheduler" to params.scheduler,
            "width" to params.width,
            "height" to params.height,
            "denoise" to params.denoise.toDouble(),
            "batch_size" to params.batchSize,
            "ckpt_name" to params.checkpointModel,
            "unet_name" to params.unetModel,
            "vae_name" to params.vaeModel,
            "upscale_model" to params.upscaleModel,
            "video_length" to snapToVideoFrameGrid(params.videoFrames, template.frameGridStep ?: 4),
            "fps" to params.videoFps,
            "source_image" to (uploadedSourceFilename ?: "source.png"),
            "mask_image" to (uploadedMaskFilename ?: "mask.png")
        )

        for (mapping in template.mappings) {
            val targetNode = clonedNodes[mapping.nodeId] ?: continue
            @Suppress("UNCHECKED_CAST")
            val inputs = targetNode["inputs"] as? MutableMap<String, Any?> ?: continue
            val value = fieldValues[mapping.studioField]
            if (value != null) {
                inputs[mapping.inputKey] = value
            }
        }

        val activeLoras = params.loras.filter { it.enabled && it.name.trim().isNotEmpty() }.take(5)
        if (activeLoras.isNotEmpty() && params.mode != GenerationMode.UPSCALE) {
            val modelSource = clonedNodes.entries.firstOrNull { (_, n) ->
                val ct = n["class_type"] as? String
                ct == "CheckpointLoaderSimple" || ct == "UNETLoader"
            }
            val clipSource = clonedNodes.entries.firstOrNull { (_, n) ->
                val ct = n["class_type"] as? String
                ct == "CheckpointLoaderSimple" || ct == "DualCLIPLoader"
            }

            if (modelSource != null) {
                var currentModelRef: List<Any> = listOf(modelSource.key, 0)
                var currentClipRef: List<Any> = if (clipSource != null) {
                    val slot = if (clipSource.value["class_type"] == "CheckpointLoaderSimple") 1 else 0
                    listOf(clipSource.key, slot)
                } else {
                    listOf(modelSource.key, 1)
                }

                activeLoras.forEachIndexed { idx, lora ->
                    val loraNodeId = "lora_${idx + 1}"
                    val loraInputs = linkedMapOf<String, Any?>(
                        "lora_name" to lora.name,
                        "strength_model" to lora.strengthModel.toDouble(),
                        "strength_clip" to lora.strengthClip.toDouble(),
                        "model" to currentModelRef,
                        "clip" to currentClipRef
                    )
                    clonedNodes[loraNodeId] = linkedMapOf(
                        "class_type" to "LoraLoader",
                        "inputs" to loraInputs,
                        "_meta" to mapOf("title" to "LoRA ${idx + 1}: ${lora.name}")
                    )
                    currentModelRef = listOf(loraNodeId, 0)
                    currentClipRef = listOf(loraNodeId, 1)
                }

                for (node in clonedNodes.values) {
                    val ct = node["class_type"] as? String
                    @Suppress("UNCHECKED_CAST")
                    val inputs = node["inputs"] as? MutableMap<String, Any?> ?: continue
                    if (ct == "KSampler" && inputs["model"] is List<*>) {
                        inputs["model"] = currentModelRef
                    }
                    if (ct == "CLIPTextEncode" && inputs["clip"] is List<*>) {
                        inputs["clip"] = currentClipRef
                    }
                }
            }
        }

        return clonedNodes
    }

    fun compileComfyApiWorkflowJson(
        template: WorkflowTemplate,
        params: GenerationParams,
        uploadedSourceFilename: String? = null,
        uploadedMaskFilename: String? = null
    ): String {
        val compiled = compileComfyApiWorkflow(template, params, uploadedSourceFilename, uploadedMaskFilename)
        return prettyGson.toJson(compiled)
    }

    fun exportWorkflowTemplateJson(template: WorkflowTemplate): String {
        return prettyGson.toJson(template)
    }

    fun parseImportedWorkflowJson(rawJson: String, fallbackName: String = "Imported Workflow"): WorkflowTemplate {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Paste ComfyUI API JSON or a ComfyCouch template JSON.")
        }
        val root = JSONObject(trimmed)

        if (root.has("nodes") && root.opt("nodes") is JSONArray && root.has("name") && root.has("mappings")) {
            val parsed: WorkflowTemplate = prettyGson.fromJson(trimmed, object : TypeToken<WorkflowTemplate>() {}.type)
            return parsed.copy(
                id = "wf-import-${System.currentTimeMillis()}",
                isCustom = true,
                enabledInStudio = true
            )
        }

        val nodes = mutableListOf<WorkflowNode>()
        val mappings = mutableListOf<FieldMapping>()
        val keys = root.keys().asSequence().toList()
        val nodeEntries = keys.mapNotNull { id ->
            val obj = root.optJSONObject(id)
            if (obj != null && obj.has("class_type")) id to obj else null
        }

        if (nodeEntries.isEmpty()) {
            throw IllegalArgumentException("JSON does not match ComfyUI API workflow format or ComfyCouch template format.")
        }

        nodeEntries.forEachIndexed { index, (id, record) ->
            val classType = record.getString("class_type")
            val metaTitle = record.optJSONObject("_meta")?.optString("title")?.takeIf { it.isNotBlank() }
            val col = index % 4
            val row = index / 4
            val inputsObj = record.optJSONObject("inputs") ?: JSONObject()
            val inputsMap = jsonObjectToMap(inputsObj)

            nodes += WorkflowNode(
                id = id,
                classType = classType,
                title = metaTitle ?: classType,
                position = NodePosition(40f + col * 280f, 60f + row * 190f),
                inputs = inputsMap
            )

            if (classType == "KSampler") {
                if ("seed" in inputsMap) mappings += FieldMapping("seed", "Seed", id, "seed")
                if ("steps" in inputsMap) mappings += FieldMapping("steps", "Steps", id, "steps")
                if ("cfg" in inputsMap) mappings += FieldMapping("cfg", "CFG", id, "cfg")
                if ("denoise" in inputsMap) mappings += FieldMapping("denoise", "Denoise", id, "denoise")
            }
            if (classType == "CheckpointLoaderSimple" && "ckpt_name" in inputsMap) {
                mappings += FieldMapping("ckpt_name", "Checkpoint", id, "ckpt_name")
            }
            if (classType == "UNETLoader" && "unet_name" in inputsMap) {
                mappings += FieldMapping("unet_name", "UNET", id, "unet_name")
            }
            if (classType == "CLIPTextEncode" && "text" in inputsMap) {
                val hasPos = mappings.any { it.studioField == "positive_prompt" }
                mappings += FieldMapping(
                    studioField = if (hasPos) "negative_prompt" else "positive_prompt",
                    label = if (hasPos) "Negative Prompt" else "Positive Prompt",
                    nodeId = id,
                    inputKey = "text"
                )
            }
            if (classType == "EmptyLatentImage") {
                mappings += FieldMapping("width", "Width", id, "width")
                mappings += FieldMapping("height", "Height", id, "height")
            }
        }

        val hasMask = nodes.any { it.classType == "SetLatentNoiseMask" }
        val hasLoadImage = nodes.any { it.classType == "LoadImage" }
        val hasUpscale = nodes.any { it.classType == "ImageUpscaleWithModel" }
        val hasUnet = nodes.any { it.classType == "UNETLoader" }

        return WorkflowTemplate(
            id = "wf-import-${System.currentTimeMillis()}",
            name = fallbackName.ifBlank { "Imported ComfyUI Workflow" },
            description = "Imported ComfyUI API workflow (${nodes.lengthString()}).",
            mode = when {
                hasUpscale -> GenerationMode.UPSCALE
                hasMask -> GenerationMode.INPAINT
                hasLoadImage -> GenerationMode.IMG2IMG
                else -> GenerationMode.TXT2IMG
            },
            architecture = if (hasUnet) ArchitectureMode.UNET else ArchitectureMode.CHECKPOINT,
            enabledInStudio = true,
            isCustom = true,
            nodes = nodes,
            mappings = mappings
        )
    }

    private fun List<WorkflowNode>.lengthString() = "$size nodes"

    private fun jsonObjectToMap(obj: JSONObject): MutableMap<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        for (key in obj.keys()) {
            val v = obj.opt(key)
            map[key] = when (v) {
                null, JSONObject.NULL -> null
                is JSONObject -> jsonObjectToMap(v)
                is JSONArray -> jsonArrayToList(v)
                else -> v
            }
        }
        return map
    }

    private fun jsonArrayToList(arr: JSONArray): MutableList<Any?> {
        val list = mutableListOf<Any?>()
        for (i in 0 until arr.length()) {
            val v = arr.opt(i)
            list += when (v) {
                JSONObject.NULL -> null
                is JSONObject -> jsonObjectToMap(v)
                is JSONArray -> jsonArrayToList(v)
                else -> v
            }
        }
        return list
    }

    private fun deepCopyMap(source: Map<String, Any?>): MutableMap<String, Any?> {
        val copy = linkedMapOf<String, Any?>()
        for ((k, v) in source) {
            copy[k] = when (v) {
                is Map<*, *> -> {
                    val m = linkedMapOf<String, Any?>()
                    v.forEach { (mk, mv) -> m[mk.toString()] = mv }
                    m
                }
                is List<*> -> v.toMutableList()
                else -> v
            }
        }
        return copy
    }
}
