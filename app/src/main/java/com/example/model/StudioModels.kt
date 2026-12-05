package com.example.model

enum class StudioTab(val label: String) {
    STUDIO("Studio"),
    WORKFLOWS("Workflows"),
    GALLERY("Gallery"),
    MODELS("Models"),
    SERVERS("Workstations")
}

enum class GenerationMode(val label: String, val wire: String) {
    TXT2IMG("Txt2Img", "txt2img"),
    IMG2IMG("Img2Img", "img2img"),
    INPAINT("Inpaint", "inpaint"),
    UPSCALE("Upscale", "upscale"),
    TXT2VID("Txt2Vid", "txt2vid");

    companion object {
        fun fromWire(value: String?): GenerationMode =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: TXT2IMG
    }
}

enum class ArchitectureMode(val label: String, val wire: String) {
    CHECKPOINT("Checkpoint", "checkpoint"),
    UNET("UNET / Flux", "unet");

    companion object {
        fun fromWire(value: String?): ArchitectureMode =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: CHECKPOINT
    }
}

enum class ExecutionBackend(val label: String, val wire: String) {
    LOCAL("Local Dream Studio", "local"),
    COMFYUI("ComfyUI Workstation", "comfyui");

    companion object {
        fun fromWire(value: String?): ExecutionBackend =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: LOCAL
    }
}

enum class AuthType(val label: String, val wire: String) {
    NONE("No Authentication", "none"),
    BASIC("HTTP Basic Auth", "basic"),
    BEARER("Bearer Token", "bearer"),
    APIKEY("API Key Header", "apikey")
}

enum class ServerStatus(val label: String) {
    CONNECTED("Connected"),
    HOST_ONLY("Host Online · Port Closed"),
    UNREACHABLE("Unreachable"),
    UNKNOWN("Not Tested")
}

enum class DiagnosisOutcome {
    CONNECTED,
    HOST_ONLY_PORT_CLOSED,
    PORT_OPEN_NOT_COMFYUI,
    AUTH_FAILED,
    HOST_UNREACHABLE,
    INVALID_URL
}

data class ComfySystemInfo(
    val os: String? = null,
    val pythonVersion: String? = null,
    val pytorchVersion: String? = null,
    val comfyuiVersion: String? = null,
    val ramTotal: Long = 0L,
    val ramFree: Long = 0L
)

data class ComfyDeviceInfo(
    val name: String = "",
    val type: String = "",
    val vramTotal: Long = 0L,
    val vramFree: Long = 0L
)

data class ComfySystemStats(
    val system: ComfySystemInfo? = null,
    val devices: List<ComfyDeviceInfo> = emptyList()
)

data class WorkstationDiagnosis(
    val host: String,
    val resolvedIp: String?,
    val port: Int,
    val hostReachable: Boolean,
    val pingLatencyMs: Double?,
    val pingMethod: String,
    val portOpen: Boolean,
    val comfyConfigured: Boolean,
    val outcome: DiagnosisOutcome,
    val message: String,
    val stats: ComfySystemStats? = null
)

data class ComfyServerProfile(
    val id: String,
    val name: String,
    val url: String,
    val authType: AuthType = AuthType.NONE,
    val username: String? = null,
    val password: String? = null,
    val token: String? = null,
    val autoConnect: Boolean = false,
    val lastTestedAt: Long? = null,
    val status: ServerStatus = ServerStatus.UNKNOWN,
    val version: String? = null,
    val lastDiagnosis: WorkstationDiagnosis? = null
)

data class ComfyObjectSummary(
    val checkpoints: List<String> = emptyList(),
    val unets: List<String> = emptyList(),
    val vaes: List<String> = emptyList(),
    val clips: List<String> = emptyList(),
    val loras: List<String> = emptyList(),
    val upscalers: List<String> = emptyList(),
    val samplers: List<String> = emptyList(),
    val schedulers: List<String> = emptyList()
)

data class LoRAChainItem(
    val id: String,
    val name: String,
    val strengthModel: Float = 0.75f,
    val strengthClip: Float = 0.75f,
    val enabled: Boolean = true
)

data class NodePosition(
    val x: Float = 0f,
    val y: Float = 0f
)

data class WorkflowNode(
    val id: String,
    val classType: String,
    val title: String? = null,
    val position: NodePosition = NodePosition(),
    val inputs: Map<String, Any?> = emptyMap()
)

data class FieldMapping(
    val studioField: String,
    val label: String,
    val nodeId: String,
    val inputKey: String
)

data class WorkflowTemplate(
    val id: String,
    val name: String,
    val description: String,
    val mode: GenerationMode,
    val architecture: ArchitectureMode,
    val enabledInStudio: Boolean = true,
    val isCustom: Boolean = false,
    val frameGridStep: Int? = null,
    val nodes: List<WorkflowNode> = emptyList(),
    val mappings: List<FieldMapping> = emptyList()
)

data class GenerationParams(
    val mode: GenerationMode = GenerationMode.TXT2IMG,
    val architecture: ArchitectureMode = ArchitectureMode.CHECKPOINT,
    val workflowId: String = "wf-sdxl-txt2img",
    val positivePrompt: String =
        "minimalist architectural concrete atrium with warm morning light streaming across a travertine bench, indoor olive tree, 35mm lens, editorial photography",
    val negativePrompt: String = "blurry, lowres, watermark, oversaturated, distorted geometry",
    val seed: Long = 48291034L,
    val lockSeed: Boolean = false,
    val steps: Int = 24,
    val cfg: Float = 6.5f,
    val sampler: String = "dpmpp_2m",
    val scheduler: String = "karras",
    val width: Int = 1024,
    val height: Int = 1024,
    val batchSize: Int = 1,
    val denoise: Float = 0.68f,
    val checkpointModel: String = "sd_xl_base_1.0.safetensors",
    val unetModel: String = "flux1-dev-fp8.safetensors",
    val vaeModel: String = "ae.safetensors",
    val clipModel: String = "t5xxl_fp8_e4m3fn.safetensors",
    val upscaleModel: String = "4x_UltraSharpV2_Lite.pth",
    val upscaleFactor: Int = 2,
    val sharpenStrength: Float = 0.45f,
    val videoFrames: Int = 49,
    val videoFps: Int = 16,
    val loras: List<LoRAChainItem> = emptyList(),
    val sourceImageUri: String? = null,
    val maskFilePath: String? = null,
    val featherPx: Int = 8
)

data class TagEntry(
    val tag: String,
    val category: String,
    val usageCount: String
)

data class PromptPreset(
    val id: String,
    val name: String,
    val positive: String,
    val negative: String,
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false
)

data class LocalModelProfile(
    val id: String,
    val name: String,
    val family: String,
    val accelerator: String,
    val quantization: String,
    val filename: String,
    val vramEstimateGb: Double,
    val installed: Boolean = true
)

enum class JobStatus {
    RUNNING,
    PENDING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class QueueJob(
    val id: String,
    val promptId: String? = null,
    val mode: GenerationMode,
    val backend: ExecutionBackend,
    val workflowName: String,
    val positivePrompt: String,
    val status: JobStatus,
    val progress: Int = 0,
    val currentStep: Int? = null,
    val totalSteps: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val elapsedMs: Long? = null,
    val error: String? = null,
    val resultUri: String? = null
)

data class GalleryItem(
    val id: String,
    val imageUri: String,
    val mode: GenerationMode,
    val backend: ExecutionBackend,
    val prompt: String,
    val negativePrompt: String,
    val model: String,
    val seed: Long,
    val steps: Int,
    val cfg: Float,
    val sampler: String,
    val scheduler: String,
    val width: Int,
    val height: Int,
    val createdAt: Long,
    val workflowName: String
)

data class LocalEngineSettings(
    val safetyFilterEnabled: Boolean = true,
    val tileSize: Int = 768,
    val precision: String = "W8A16",
    val keepMediaInMemoryOnly: Boolean = false,
    val autoRetryHttps: Boolean = true
)

data class NodeCatalogItem(
    val classType: String,
    val title: String,
    val defaultInputs: Map<String, Any?>
)

data class AspectPreset(
    val label: String,
    val width: Int,
    val height: Int
)

data class BackupPayload(
    val servers: List<ComfyServerProfile>? = null,
    val workflows: List<WorkflowTemplate>? = null,
    val presets: List<PromptPreset>? = null,
    val localModels: List<LocalModelProfile>? = null,
    val engineSettings: LocalEngineSettings? = null
)
