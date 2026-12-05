package com.example.viewmodel

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PersistedStudioState
import com.example.data.Presets
import com.example.data.StudioRepository
import com.example.engine.ComfyCompiler
import com.example.engine.LocalBitmapEngine
import com.example.model.ArchitectureMode
import com.example.model.ComfyObjectSummary
import com.example.model.ComfyServerProfile
import com.example.model.ComfySystemStats
import com.example.model.DiagnosisOutcome
import com.example.model.ExecutionBackend
import com.example.model.GalleryItem
import com.example.model.GenerationMode
import com.example.model.GenerationParams
import com.example.model.JobStatus
import com.example.model.LocalEngineSettings
import com.example.model.LocalModelProfile
import com.example.model.LoRAChainItem
import com.example.model.PromptPreset
import com.example.model.QueueJob
import com.example.model.ServerStatus
import com.example.model.StudioTab
import com.example.model.WorkflowTemplate
import com.example.model.WorkstationDiagnosis
import com.example.network.ComfyApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random

data class StudioUiState(
    val darkMode: Boolean = true,
    val activeTab: StudioTab = StudioTab.STUDIO,
    val queueOpen: Boolean = false,
    val servers: List<ComfyServerProfile> = Presets.DEFAULT_SERVERS,
    val activeServerId: String = Presets.DEFAULT_SERVERS.first().id,
    val backend: ExecutionBackend = ExecutionBackend.LOCAL,
    val testingServerId: String? = null,
    val systemStats: ComfySystemStats? = null,
    val objectSummary: ComfyObjectSummary? = null,
    val workflows: List<WorkflowTemplate> = Presets.DEFAULT_WORKFLOWS,
    val presets: List<PromptPreset> = Presets.DEFAULT_PROMPT_PRESETS,
    val localModels: List<LocalModelProfile> = Presets.DEFAULT_LOCAL_MODELS,
    val engineSettings: LocalEngineSettings = LocalEngineSettings(),
    val gallery: List<GalleryItem> = Presets.initialGallery(),
    val deletedHistory: List<GalleryItem> = emptyList(),
    val params: GenerationParams = GenerationParams(),
    val jobs: List<QueueJob> = emptyList(),
    val isGenerating: Boolean = false,
    val generationStatusText: String = "",
    val toastMessage: String? = null,
    val licenseText: String = ""
) {
    val activeServer: ComfyServerProfile
        get() = servers.firstOrNull { it.id == activeServerId } ?: servers.first()

    val activeQueueCount: Int
        get() = jobs.count { it.status == JobStatus.RUNNING || it.status == JobStatus.PENDING }
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = StudioRepository(application)
    private val api = ComfyApiClient(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val loaded = repo.loadState()
            val license = withContext(Dispatchers.IO) { repo.readLicenseText() }
            _uiState.update {
                it.copy(
                    servers = loaded.servers,
                    activeServerId = loaded.activeServerId,
                    backend = loaded.backend,
                    workflows = loaded.workflows,
                    presets = loaded.presets,
                    localModels = loaded.localModels,
                    engineSettings = loaded.engineSettings,
                    gallery = loaded.gallery,
                    darkMode = loaded.darkMode,
                    licenseText = license
                )
            }
        }
    }

    private fun persistCurrentState() {
        val s = _uiState.value
        viewModelScope.launch {
            repo.saveState(
                PersistedStudioState(
                    servers = s.servers,
                    activeServerId = s.activeServerId,
                    backend = s.backend,
                    workflows = s.workflows,
                    presets = s.presets,
                    localModels = s.localModels,
                    engineSettings = s.engineSettings,
                    gallery = s.gallery,
                    darkMode = s.darkMode
                )
            )
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun setActiveTab(tab: StudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDarkMode() {
        _uiState.update { it.copy(darkMode = !it.darkMode) }
        persistCurrentState()
    }

    fun setQueueOpen(open: Boolean) {
        _uiState.update { it.copy(queueOpen = open) }
    }

    fun updateParams(transform: (GenerationParams) -> GenerationParams) {
        _uiState.update { it.copy(params = transform(it.params)) }
    }

    fun switchMode(mode: GenerationMode) {
        _uiState.update { state ->
            val firstMatch = state.workflows.firstOrNull { it.enabledInStudio && it.mode == mode }
            val defaultSource = if (
                (mode == GenerationMode.IMG2IMG || mode == GenerationMode.INPAINT || mode == GenerationMode.UPSCALE) &&
                state.params.sourceImageUri == null
            ) {
                state.gallery.firstOrNull()?.imageUri
            } else {
                state.params.sourceImageUri
            }
            state.copy(
                params = state.params.copy(
                    mode = mode,
                    workflowId = firstMatch?.id ?: state.params.workflowId,
                    architecture = firstMatch?.architecture ?: state.params.architecture,
                    sourceImageUri = defaultSource
                )
            )
        }
    }

    fun addLora() {
        _uiState.update { state ->
            if (state.params.loras.size >= 5) return@update state
            val firstLora = state.objectSummary?.loras?.firstOrNull() ?: "add_more_details.safetensors"
            val item = LoRAChainItem(
                id = "lora-${System.currentTimeMillis()}",
                name = firstLora,
                strengthModel = 0.75f,
                strengthClip = 0.75f,
                enabled = true
            )
            state.copy(params = state.params.copy(loras = state.params.loras + item))
        }
    }

    fun updateLora(id: String, transform: (LoRAChainItem) -> LoRAChainItem) {
        _uiState.update { state ->
            state.copy(
                params = state.params.copy(
                    loras = state.params.loras.map { if (it.id == id) transform(it) else it }
                )
            )
        }
    }

    fun removeLora(id: String) {
        _uiState.update { state ->
            state.copy(
                params = state.params.copy(
                    loras = state.params.loras.filterNot { it.id == id }
                )
            )
        }
    }

    fun savePreset(name: String) {
        if (name.isBlank()) return
        _uiState.update { state ->
            val preset = PromptPreset(
                id = "preset-${System.currentTimeMillis()}",
                name = name.trim(),
                positive = state.params.positivePrompt,
                negative = state.params.negativePrompt,
                tags = listOf(state.params.mode.wire),
                favorite = true
            )
            state.copy(
                presets = listOf(preset) + state.presets,
                toastMessage = "Saved preset \"${preset.name}\""
            )
        }
        persistCurrentState()
    }

    fun applyPreset(preset: PromptPreset) {
        _uiState.update { state ->
            state.copy(
                params = state.params.copy(
                    positivePrompt = preset.positive,
                    negativePrompt = preset.negative
                )
            )
        }
    }

    fun saveWorkflow(wf: WorkflowTemplate) {
        _uiState.update { state ->
            val exists = state.workflows.any { it.id == wf.id }
            val next = if (exists) {
                state.workflows.map { if (it.id == wf.id) wf else it }
            } else {
                listOf(wf) + state.workflows
            }
            state.copy(workflows = next)
        }
        persistCurrentState()
    }

    fun deleteWorkflow(id: String) {
        _uiState.update { state ->
            state.copy(workflows = state.workflows.filterNot { it.id == id })
        }
        persistCurrentState()
    }

    fun useWorkflowInStudio(wf: WorkflowTemplate) {
        _uiState.update { state ->
            state.copy(
                activeTab = StudioTab.STUDIO,
                params = state.params.copy(
                    mode = wf.mode,
                    architecture = wf.architecture,
                    workflowId = wf.id
                )
            )
        }
    }

    fun deleteGalleryItems(ids: Set<String>) {
        if (ids.isEmpty()) return
        _uiState.update { state ->
            val removed = state.gallery.filter { it.id in ids }
            state.copy(
                deletedHistory = removed + state.deletedHistory,
                gallery = state.gallery.filterNot { it.id in ids }
            )
        }
        persistCurrentState()
    }

    fun undoDeleteGallery() {
        _uiState.update { state ->
            if (state.deletedHistory.isEmpty()) return@update state
            state.copy(
                gallery = state.deletedHistory + state.gallery,
                deletedHistory = emptyList()
            )
        }
        persistCurrentState()
    }

    fun sendToStudio(item: GalleryItem, targetMode: GenerationMode) {
        _uiState.update { state ->
            val matchingWf = state.workflows.firstOrNull { it.mode == targetMode && it.enabledInStudio }
            state.copy(
                activeTab = StudioTab.STUDIO,
                params = state.params.copy(
                    mode = targetMode,
                    workflowId = matchingWf?.id ?: state.params.workflowId,
                    architecture = matchingWf?.architecture ?: state.params.architecture,
                    sourceImageUri = item.imageUri,
                    maskFilePath = null
                )
            )
        }
    }

    fun saveGalleryItemToDevice(item: GalleryItem) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val ctx = getApplication<Application>()
                    val bmp = LocalBitmapEngine.loadBitmapFromUri(ctx, item.imageUri) ?: return@runCatching false
                    val filename = "comfycouch_${item.mode.wire}_${item.seed}.png"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ComfyCouch")
                        }
                    }
                    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
                    }
                    true
                }.getOrDefault(false)
            }
            _uiState.update {
                it.copy(
                    toastMessage = if (saved) "Saved PNG to Pictures/ComfyCouch" else "Could not export image"
                )
            }
        }
    }

    fun addLocalModel(model: LocalModelProfile) {
        _uiState.update { it.copy(localModels = listOf(model) + it.localModels) }
        persistCurrentState()
    }

    fun toggleModelInstalled(id: String) {
        _uiState.update { state ->
            state.copy(
                localModels = state.localModels.map { m ->
                    if (m.id == id) m.copy(installed = !m.installed) else m
                }
            )
        }
        persistCurrentState()
    }

    fun updateEngineSettings(transform: (LocalEngineSettings) -> LocalEngineSettings) {
        _uiState.update { it.copy(engineSettings = transform(it.engineSettings)) }
        persistCurrentState()
    }

    fun selectBackend(backend: ExecutionBackend) {
        _uiState.update { it.copy(backend = backend) }
        persistCurrentState()
    }

    fun selectServer(serverId: String) {
        _uiState.update { it.copy(activeServerId = serverId) }
        persistCurrentState()
    }

    fun deleteServer(id: String) {
        _uiState.update { state ->
            val next = state.servers.filterNot { it.id == id }
            if (next.isEmpty()) return@update state
            val nextActive = if (state.activeServerId == id) next.first().id else state.activeServerId
            state.copy(servers = next, activeServerId = nextActive)
        }
        persistCurrentState()
    }

    suspend fun diagnoseDraftTarget(target: ComfyServerProfile): WorkstationDiagnosis {
        return api.diagnoseTarget(target)
    }

    fun addServer(server: ComfyServerProfile, initialDiagnosis: WorkstationDiagnosis? = null) {
        _uiState.update { state ->
            state.copy(
                servers = state.servers + server,
                activeServerId = server.id
            )
        }
        persistCurrentState()
        if (initialDiagnosis != null) {
            applyDiagnosisToServer(server, initialDiagnosis)
        } else {
            testServer(server)
        }
    }

    fun testServer(server: ComfyServerProfile) {
        viewModelScope.launch {
            _uiState.update { it.copy(testingServerId = server.id) }
            try {
                val diag = api.diagnoseTarget(server)
                applyDiagnosisToServer(server, diag)
            } finally {
                _uiState.update { it.copy(testingServerId = null) }
            }
        }
    }

    private fun applyDiagnosisToServer(server: ComfyServerProfile, diag: WorkstationDiagnosis) {
        val mappedStatus = when (diag.outcome) {
            DiagnosisOutcome.CONNECTED -> ServerStatus.CONNECTED
            DiagnosisOutcome.HOST_ONLY_PORT_CLOSED,
            DiagnosisOutcome.PORT_OPEN_NOT_COMFYUI,
            DiagnosisOutcome.AUTH_FAILED -> ServerStatus.HOST_ONLY
            else -> ServerStatus.UNREACHABLE
        }
        _uiState.update { state ->
            val updatedServers = state.servers.map { s ->
                if (s.id == server.id) {
                    s.copy(
                        status = mappedStatus,
                        lastTestedAt = System.currentTimeMillis(),
                        version = diag.stats?.system?.comfyuiVersion,
                        lastDiagnosis = diag
                    )
                } else s
            }
            val nextStats = if (diag.outcome == DiagnosisOutcome.CONNECTED && diag.stats != null) {
                diag.stats
            } else if (server.id == state.activeServerId) {
                null
            } else state.systemStats

            state.copy(servers = updatedServers, systemStats = nextStats)
        }
        persistCurrentState()

        if (diag.outcome == DiagnosisOutcome.CONNECTED) {
            viewModelScope.launch {
                val summary = api.fetchObjectInfo(server)
                if (summary != null) {
                    _uiState.update { it.copy(objectSummary = summary) }
                }
            }
        }
    }

    fun freeRemoteMemory() {
        val srv = _uiState.value.activeServer
        viewModelScope.launch {
            api.freeMemory(srv)
            testServer(srv)
        }
    }

    fun syncComfyQueue() {
        val srv = _uiState.value.activeServer
        viewModelScope.launch {
            val pair = api.fetchQueue(srv) ?: return@launch
            val now = System.currentTimeMillis()
            val running = pair.first.map { pid ->
                QueueJob(
                    id = "comfy-$pid",
                    promptId = pid,
                    mode = GenerationMode.TXT2IMG,
                    backend = ExecutionBackend.COMFYUI,
                    workflowName = "Remote ComfyUI Job",
                    positivePrompt = "Prompt ID $pid",
                    status = JobStatus.RUNNING,
                    progress = 50,
                    createdAt = now
                )
            }
            val pending = pair.second.map { pid ->
                QueueJob(
                    id = "comfy-$pid",
                    promptId = pid,
                    mode = GenerationMode.TXT2IMG,
                    backend = ExecutionBackend.COMFYUI,
                    workflowName = "Remote ComfyUI Job",
                    positivePrompt = "Prompt ID $pid",
                    status = JobStatus.PENDING,
                    progress = 0,
                    createdAt = now
                )
            }
            if (running.isNotEmpty() || pending.isNotEmpty()) {
                _uiState.update { state ->
                    val done = state.jobs.filter { it.status != JobStatus.RUNNING && it.status != JobStatus.PENDING }
                    state.copy(jobs = running + pending + done)
                }
            }
        }
    }

    fun interruptComfy() {
        val srv = _uiState.value.activeServer
        viewModelScope.launch {
            api.interrupt(srv)
            _uiState.update { it.copy(toastMessage = "Sent interrupt signal to ${srv.name}") }
        }
    }

    fun cancelJob(jobId: String) {
        _uiState.update { state ->
            state.copy(
                jobs = state.jobs.map { j ->
                    if (j.id == jobId) j.copy(status = JobStatus.CANCELLED, progress = 0) else j
                }
            )
        }
    }

    fun clearCompletedJobs() {
        _uiState.update { state ->
            state.copy(jobs = state.jobs.filter { it.status == JobStatus.RUNNING || it.status == JobStatus.PENDING })
        }
    }

    fun exportBackupJsonString(): String = repo.exportBackupJson(
        PersistedStudioState(
            servers = _uiState.value.servers,
            activeServerId = _uiState.value.activeServerId,
            backend = _uiState.value.backend,
            workflows = _uiState.value.workflows,
            presets = _uiState.value.presets,
            localModels = _uiState.value.localModels,
            engineSettings = _uiState.value.engineSettings,
            gallery = _uiState.value.gallery,
            darkMode = _uiState.value.darkMode
        )
    )

    fun importBackupJson(jsonText: String): Pair<Boolean, String> {
        return try {
            val parsed = repo.parseBackupJson(jsonText)
            _uiState.update { state ->
                state.copy(
                    servers = parsed.servers?.takeIf { it.isNotEmpty() } ?: state.servers,
                    workflows = parsed.workflows?.takeIf { it.isNotEmpty() } ?: state.workflows,
                    presets = parsed.presets?.takeIf { it.isNotEmpty() } ?: state.presets,
                    localModels = parsed.localModels?.takeIf { it.isNotEmpty() } ?: state.localModels,
                    engineSettings = parsed.engineSettings ?: state.engineSettings
                )
            }
            persistCurrentState()
            true to "Backup configuration restored cleanly."
        } catch (_: Exception) {
            false to "Invalid backup JSON file."
        }
    }

    fun generate(frontOfQueue: Boolean = false) {
        val snapshot = _uiState.value
        val activeWorkflow = snapshot.workflows.firstOrNull { it.id == snapshot.params.workflowId }
            ?: snapshot.workflows.firstOrNull { it.mode == snapshot.params.mode && it.enabledInStudio }
            ?: snapshot.workflows.firstOrNull()
            ?: return

        val effectiveSeed = if (snapshot.params.lockSeed) {
            snapshot.params.seed
        } else {
            Random.nextLong(1L, 2_000_000_000L)
        }
        val effectiveParams = snapshot.params.copy(seed = effectiveSeed)
        if (!snapshot.params.lockSeed) {
            _uiState.update { it.copy(params = it.params.copy(seed = effectiveSeed)) }
        }

        val jobId = "job-${System.currentTimeMillis()}"
        val startTime = System.currentTimeMillis()
        val newJob = QueueJob(
            id = jobId,
            mode = effectiveParams.mode,
            backend = snapshot.backend,
            workflowName = activeWorkflow.name,
            positivePrompt = effectiveParams.positivePrompt,
            status = JobStatus.RUNNING,
            progress = 8,
            currentStep = 1,
            totalSteps = effectiveParams.steps,
            createdAt = startTime
        )

        _uiState.update { state ->
            state.copy(
                jobs = listOf(newJob) + state.jobs,
                isGenerating = true
            )
        }

        viewModelScope.launch {
            val ctx = getApplication<Application>()
            if (snapshot.backend == ExecutionBackend.LOCAL) {
                _uiState.update {
                    it.copy(generationStatusText = "Synthesizing locally (${snapshot.engineSettings.precision})...")
                }
                val totalTicks = 8
                for (i in 1..totalTicks) {
                    delay(85)
                    val pct = ((i.toFloat() / totalTicks) * 92f).roundToInt()
                    val step = ((i.toFloat() / totalTicks) * effectiveParams.steps).roundToInt().coerceAtLeast(1)
                    _uiState.update { s ->
                        s.copy(
                            jobs = s.jobs.map { j ->
                                if (j.id == jobId) j.copy(progress = pct, currentStep = step) else j
                            }
                        )
                    }
                }

                try {
                    val result = when {
                        effectiveParams.mode == GenerationMode.UPSCALE && effectiveParams.sourceImageUri != null ->
                            LocalBitmapEngine.runLocalUpscale(
                                ctx,
                                effectiveParams.sourceImageUri,
                                effectiveParams.upscaleFactor,
                                effectiveParams.sharpenStrength
                            )
                        effectiveParams.mode == GenerationMode.INPAINT &&
                            effectiveParams.sourceImageUri != null &&
                            effectiveParams.maskFilePath != null ->
                            LocalBitmapEngine.runLocalInpaintComposite(
                                ctx,
                                effectiveParams.sourceImageUri,
                                effectiveParams.maskFilePath,
                                effectiveParams.denoise,
                                effectiveParams.positivePrompt
                            )
                        effectiveParams.mode == GenerationMode.IMG2IMG && effectiveParams.sourceImageUri != null ->
                            LocalBitmapEngine.runLocalImg2ImgPreview(
                                ctx,
                                effectiveParams.sourceImageUri,
                                effectiveParams.denoise,
                                effectiveParams.positivePrompt,
                                effectiveParams.width,
                                effectiveParams.height
                            )
                        else ->
                            LocalBitmapEngine.runLocalTxt2ImgSynthesis(
                                ctx,
                                effectiveParams.positivePrompt,
                                effectiveSeed,
                                effectiveParams.width,
                                effectiveParams.height
                            )
                    }

                    val item = GalleryItem(
                        id = "gal-${System.currentTimeMillis()}",
                        imageUri = result.fileUri,
                        mode = effectiveParams.mode,
                        backend = ExecutionBackend.LOCAL,
                        prompt = if (effectiveParams.mode == GenerationMode.UPSCALE) {
                            "Upscaled ${effectiveParams.upscaleFactor}x via ${effectiveParams.upscaleModel}"
                        } else {
                            effectiveParams.positivePrompt
                        },
                        negativePrompt = effectiveParams.negativePrompt,
                        model = when {
                            effectiveParams.mode == GenerationMode.UPSCALE -> effectiveParams.upscaleModel
                            effectiveParams.architecture == ArchitectureMode.UNET -> effectiveParams.unetModel
                            else -> effectiveParams.checkpointModel
                        },
                        seed = effectiveSeed,
                        steps = effectiveParams.steps,
                        cfg = effectiveParams.cfg,
                        sampler = effectiveParams.sampler,
                        scheduler = effectiveParams.scheduler,
                        width = result.width,
                        height = result.height,
                        createdAt = System.currentTimeMillis(),
                        workflowName = activeWorkflow.name
                    )

                    _uiState.update { s ->
                        s.copy(
                            gallery = listOf(item) + s.gallery,
                            jobs = s.jobs.map { j ->
                                if (j.id == jobId) {
                                    j.copy(
                                        status = JobStatus.COMPLETED,
                                        progress = 100,
                                        currentStep = effectiveParams.steps,
                                        elapsedMs = System.currentTimeMillis() - startTime,
                                        resultUri = result.fileUri
                                    )
                                } else j
                            },
                            isGenerating = false,
                            generationStatusText = ""
                        )
                    }
                    persistCurrentState()
                } catch (e: Exception) {
                    _uiState.update { s ->
                        s.copy(
                            jobs = s.jobs.map { j ->
                                if (j.id == jobId) {
                                    j.copy(status = JobStatus.FAILED, error = e.message ?: "Local synthesis failed")
                                } else j
                            },
                            isGenerating = false,
                            generationStatusText = ""
                        )
                    }
                }
                return@launch
            }

            // Remote ComfyUI Execution
            val srv = snapshot.activeServer
            try {
                _uiState.update { it.copy(generationStatusText = "Dispatching to ${srv.name}...") }

                val uploadedSource = if (effectiveParams.sourceImageUri != null) {
                    api.uploadImage(srv, effectiveParams.sourceImageUri, "comfycouch_src_${System.currentTimeMillis()}.png")
                } else null

                val uploadedMask = if (effectiveParams.maskFilePath != null && effectiveParams.mode == GenerationMode.INPAINT) {
                    api.uploadImage(srv, effectiveParams.maskFilePath, "comfycouch_mask_${System.currentTimeMillis()}.png")
                } else null

                val compiled = ComfyCompiler.compileComfyApiWorkflow(
                    activeWorkflow,
                    effectiveParams,
                    uploadedSource,
                    uploadedMask
                )
                val promptId = api.submitPrompt(srv, compiled, frontOfQueue)

                _uiState.update { it.copy(generationStatusText = "Sampling on remote GPU...") }
                var outputUri: String? = null
                for (attempt in 0 until 90) {
                    delay(1200)
                    _uiState.update { s ->
                        s.copy(
                            jobs = s.jobs.map { j ->
                                if (j.id == jobId) {
                                    j.copy(promptId = promptId, progress = minOf(92, 15 + attempt * 2))
                                } else j
                            }
                        )
                    }
                    val resultUri = api.pollHistoryAndDownloadOutput(srv, promptId)
                    if (resultUri != null) {
                        outputUri = resultUri
                        break
                    }
                }

                if (outputUri == null) {
                    throw IllegalStateException("Timed out waiting for ComfyUI output image")
                }

                val item = GalleryItem(
                    id = "gal-${System.currentTimeMillis()}",
                    imageUri = outputUri,
                    mode = effectiveParams.mode,
                    backend = ExecutionBackend.COMFYUI,
                    prompt = effectiveParams.positivePrompt,
                    negativePrompt = effectiveParams.negativePrompt,
                    model = if (effectiveParams.architecture == ArchitectureMode.UNET) {
                        effectiveParams.unetModel
                    } else {
                        effectiveParams.checkpointModel
                    },
                    seed = effectiveSeed,
                    steps = effectiveParams.steps,
                    cfg = effectiveParams.cfg,
                    sampler = effectiveParams.sampler,
                    scheduler = effectiveParams.scheduler,
                    width = effectiveParams.width,
                    height = effectiveParams.height,
                    createdAt = System.currentTimeMillis(),
                    workflowName = activeWorkflow.name
                )

                _uiState.update { s ->
                    s.copy(
                        gallery = listOf(item) + s.gallery,
                        jobs = s.jobs.map { j ->
                            if (j.id == jobId) {
                                j.copy(
                                    status = JobStatus.COMPLETED,
                                    progress = 100,
                                    elapsedMs = System.currentTimeMillis() - startTime,
                                    resultUri = outputUri
                                )
                            } else j
                        },
                        isGenerating = false,
                        generationStatusText = ""
                    )
                }
                persistCurrentState()
            } catch (e: Exception) {
                _uiState.update { s ->
                    s.copy(
                        jobs = s.jobs.map { j ->
                            if (j.id == jobId) {
                                j.copy(status = JobStatus.FAILED, error = e.message ?: "ComfyUI execution failed")
                            } else j
                        },
                        isGenerating = false,
                        generationStatusText = ""
                    )
                }
            }
        }
    }

    fun copyUriToInternalFile(uri: Uri): String? {
        return runCatching {
            val ctx = getApplication<Application>()
            val dir = File(ctx.filesDir, "inputs").apply { mkdirs() }
            val dest = File(dir, "input_${System.currentTimeMillis()}.png")
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(dest).toString()
        }.getOrNull()
    }
}
