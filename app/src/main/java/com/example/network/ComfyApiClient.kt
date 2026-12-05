package com.example.network

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.engine.LocalBitmapEngine
import com.example.model.AuthType
import com.example.model.ComfyDeviceInfo
import com.example.model.ComfyObjectSummary
import com.example.model.ComfyServerProfile
import com.example.model.ComfySystemInfo
import com.example.model.ComfySystemStats
import com.example.model.DiagnosisOutcome
import com.example.model.WorkstationDiagnosis
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.TimeUnit

class ComfyApiClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    fun normalizeServerUrl(rawUrl: String): URL {
        var trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isNotEmpty() && !Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(trimmed)) {
            trimmed = "http://$trimmed"
        }
        val parsed = URL(trimmed)
        if (parsed.protocol != "http" && parsed.protocol != "https") {
            throw IllegalArgumentException("Workstation URL must use http:// or https://")
        }
        return parsed
    }

    private fun Request.Builder.applyAuth(server: ComfyServerProfile): Request.Builder {
        when (server.authType) {
            AuthType.BASIC -> {
                val u = server.username.orEmpty()
                val p = server.password.orEmpty()
                if (u.isNotEmpty() || p.isNotEmpty()) {
                    val encoded = Base64.encodeToString("$u:$p".toByteArray(), Base64.NO_WRAP)
                    header("Authorization", "Basic $encoded")
                }
            }
            AuthType.BEARER -> {
                val tok = server.token.orEmpty()
                if (tok.isNotEmpty()) header("Authorization", "Bearer $tok")
            }
            AuthType.APIKEY -> {
                val tok = server.token.orEmpty()
                if (tok.isNotEmpty()) {
                    header("X-API-Key", tok)
                    header("Authorization", "Bearer $tok")
                }
            }
            AuthType.NONE -> Unit
        }
        return this
    }

    private data class TcpProbeResult(
        val open: Boolean,
        val hostResponded: Boolean,
        val latencyMs: Double?
    )

    private fun probeTcpPort(host: String, port: Int, timeoutMs: Int = 2200): TcpProbeResult {
        val startNs = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val ms = ((System.nanoTime() - startNs) / 1_000_000.0)
                TcpProbeResult(open = true, hostResponded = true, latencyMs = (ms * 10).toInt() / 10.0)
            }
        } catch (e: ConnectException) {
            // Connection refused means host IP actively responded and rejected the port
            val ms = ((System.nanoTime() - startNs) / 1_000_000.0)
            TcpProbeResult(open = false, hostResponded = true, latencyMs = (ms * 10).toInt() / 10.0)
        } catch (_: SocketTimeoutException) {
            TcpProbeResult(open = false, hostResponded = false, latencyMs = null)
        } catch (_: Exception) {
            TcpProbeResult(open = false, hostResponded = false, latencyMs = null)
        }
    }

    suspend fun diagnoseTarget(server: ComfyServerProfile): WorkstationDiagnosis = withContext(Dispatchers.IO) {
        if (server.url.isBlank()) {
            return@withContext WorkstationDiagnosis(
                host = "",
                resolvedIp = null,
                port = 8188,
                hostReachable = false,
                pingLatencyMs = null,
                pingMethod = "none",
                portOpen = false,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.INVALID_URL,
                message = "Enter a valid IP address, hostname, or ComfyUI URL."
            )
        }

        val parsed = try {
            normalizeServerUrl(server.url)
        } catch (e: Exception) {
            return@withContext WorkstationDiagnosis(
                host = server.url,
                resolvedIp = null,
                port = 8188,
                hostReachable = false,
                pingLatencyMs = null,
                pingMethod = "none",
                portOpen = false,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.INVALID_URL,
                message = e.message ?: "Invalid workstation URL"
            )
        }

        val host = parsed.host
        val port = if (parsed.port != -1) parsed.port else if (parsed.protocol == "https") 443 else 80

        val resolvedIp = try {
            InetAddress.getByName(host).hostAddress
        } catch (_: Exception) {
            return@withContext WorkstationDiagnosis(
                host = host,
                resolvedIp = null,
                port = port,
                hostReachable = false,
                pingLatencyMs = null,
                pingMethod = "dns-fail",
                portOpen = false,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.HOST_UNREACHABLE,
                message = "Could not resolve hostname \"$host\". Verify the IP address or computer name."
            )
        }

        val targetIp = resolvedIp ?: host
        var icmpReachable = false
        var icmpLatency: Double? = null
        try {
            val t0 = System.nanoTime()
            if (InetAddress.getByName(targetIp).isReachable(1800)) {
                icmpReachable = true
                icmpLatency = (((System.nanoTime() - t0) / 1_000_000.0) * 10).toInt() / 10.0
            }
        } catch (_: Exception) {
        }

        val targetProbe = probeTcpPort(targetIp, port, 2500)
        var hostReachable = icmpReachable || targetProbe.hostResponded
        var pingLatencyMs = icmpLatency ?: targetProbe.latencyMs
        var pingMethod = when {
            icmpReachable -> "icmp"
            targetProbe.hostResponded -> "tcp-probe"
            else -> "none"
        }

        if (!hostReachable) {
            val commonPorts = listOf(22, 445, 80, 443, 3389).filter { it != port }
            val probes = coroutineScope {
                commonPorts.map { p -> async { probeTcpPort(targetIp, p, 1200) } }.awaitAll()
            }
            val hit = probes.firstOrNull { it.hostResponded }
            if (hit != null) {
                hostReachable = true
                pingLatencyMs = hit.latencyMs
                pingMethod = "tcp-probe"
            }
        }

        if (!hostReachable) {
            val ipSuffix = if (resolvedIp != null && resolvedIp != host) " ($resolvedIp)" else ""
            return@withContext WorkstationDiagnosis(
                host = host,
                resolvedIp = resolvedIp,
                port = port,
                hostReachable = false,
                pingLatencyMs = null,
                pingMethod = pingMethod,
                portOpen = false,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.HOST_UNREACHABLE,
                message = "No ping or network response from $host$ipSuffix. Check that the computer is powered on and on the same network."
            )
        }

        if (!targetProbe.open) {
            return@withContext WorkstationDiagnosis(
                host = host,
                resolvedIp = resolvedIp,
                port = port,
                hostReachable = true,
                pingLatencyMs = pingLatencyMs,
                pingMethod = pingMethod,
                portOpen = false,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.HOST_ONLY_PORT_CLOSED,
                message = "The computer at $host is there, but port $port is not responding. ComfyUI might not be started or configured on port $port."
            )
        }

        // Stage 3: Verify ComfyUI /system_stats
        return@withContext try {
            val baseUrl = "${parsed.protocol}://$host:$port${parsed.path.trimEnd('/')}"
            val req = Request.Builder()
                .url("$baseUrl/system_stats")
                .get()
                .applyAuth(server)
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext WorkstationDiagnosis(
                        host = host,
                        resolvedIp = resolvedIp,
                        port = port,
                        hostReachable = true,
                        pingLatencyMs = pingLatencyMs,
                        pingMethod = pingMethod,
                        portOpen = true,
                        comfyConfigured = false,
                        outcome = DiagnosisOutcome.AUTH_FAILED,
                        message = "The computer at $host:$port responded, but authentication failed (HTTP ${resp.code}). Check your credentials."
                    )
                }
                val bodyStr = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                if (!resp.isSuccessful || json == null || !json.has("system")) {
                    return@withContext WorkstationDiagnosis(
                        host = host,
                        resolvedIp = resolvedIp,
                        port = port,
                        hostReachable = true,
                        pingLatencyMs = pingLatencyMs,
                        pingMethod = pingMethod,
                        portOpen = true,
                        comfyConfigured = false,
                        outcome = DiagnosisOutcome.PORT_OPEN_NOT_COMFYUI,
                        message = "The computer at $host is there and port $port is open, but it did not respond as ComfyUI."
                    )
                }

                val stats = parseSystemStats(json)
                val ver = stats.system?.comfyuiVersion.orEmpty()
                WorkstationDiagnosis(
                    host = host,
                    resolvedIp = resolvedIp,
                    port = port,
                    hostReachable = true,
                    pingLatencyMs = pingLatencyMs,
                    pingMethod = pingMethod,
                    portOpen = true,
                    comfyConfigured = true,
                    outcome = DiagnosisOutcome.CONNECTED,
                    message = "Computer reachable and ComfyUI $ver is active on $host:$port.",
                    stats = stats
                )
            }
        } catch (_: Exception) {
            WorkstationDiagnosis(
                host = host,
                resolvedIp = resolvedIp,
                port = port,
                hostReachable = true,
                pingLatencyMs = pingLatencyMs,
                pingMethod = pingMethod,
                portOpen = true,
                comfyConfigured = false,
                outcome = DiagnosisOutcome.PORT_OPEN_NOT_COMFYUI,
                message = "The computer at $host accepted a connection on port $port, but ComfyUI did not respond cleanly."
            )
        }
    }

    suspend fun fetchObjectInfo(server: ComfyServerProfile): ComfyObjectSummary? = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = buildBaseUrl(server.url)
            val req = Request.Builder().url("$baseUrl/object_info").get().applyAuth(server).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.string().orEmpty()
                val root = JSONObject(raw)

                fun extractInputChoices(nodeName: String, fieldName: String): List<String> {
                    val arr = root.optJSONObject(nodeName)
                        ?.optJSONObject("input")
                        ?.optJSONObject("required")
                        ?.optJSONArray(fieldName)
                        ?.optJSONArray(0)
                        ?: return emptyList()
                    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
                }

                ComfyObjectSummary(
                    checkpoints = extractInputChoices("CheckpointLoaderSimple", "ckpt_name"),
                    unets = extractInputChoices("UNETLoader", "unet_name"),
                    vaes = extractInputChoices("VAELoader", "vae_name"),
                    clips = extractInputChoices("CLIPLoader", "clip_name")
                        .ifEmpty { extractInputChoices("DualCLIPLoader", "clip_name1") },
                    loras = extractInputChoices("LoraLoader", "lora_name"),
                    upscalers = extractInputChoices("UpscaleModelLoader", "model_name"),
                    samplers = extractInputChoices("KSampler", "sampler_name"),
                    schedulers = extractInputChoices("KSampler", "scheduler")
                )
            }
        }.getOrNull()
    }

    suspend fun uploadImage(server: ComfyServerProfile, imageUri: String, filename: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bmp = LocalBitmapEngine.loadBitmapFromUri(context, imageUri) ?: return@runCatching null
                val pngBytes = LocalBitmapEngine.bitmapToPngBytes(bmp)
                val baseUrl = buildBaseUrl(server.url)
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("image", filename, pngBytes.toRequestBody("image/png".toMediaType()))
                    .addFormDataPart("overwrite", "true")
                    .build()
                val req = Request.Builder()
                    .url("$baseUrl/upload/image")
                    .post(body)
                    .applyAuth(server)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    json.optString("name").takeIf { it.isNotBlank() }
                }
            }.getOrNull()
        }

    suspend fun submitPrompt(
        server: ComfyServerProfile,
        compiledPrompt: Map<String, Map<String, Any?>>,
        front: Boolean
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = buildBaseUrl(server.url)
        val payload = linkedMapOf<String, Any>(
            "prompt" to compiledPrompt,
            "client_id" to "comfycouch-android"
        )
        if (front) payload["front"] = true

        val jsonStr = gson.toJson(payload)
        val req = Request.Builder()
            .url("$baseUrl/prompt")
            .post(jsonStr.toRequestBody("application/json".toMediaType()))
            .applyAuth(server)
            .build()
        client.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val errMsg = runCatching { JSONObject(bodyStr).optString("error") }.getOrNull()
                throw IllegalStateException(errMsg?.takeIf(String::isNotBlank) ?: "ComfyUI rejected prompt (HTTP ${resp.code})")
            }
            val obj = JSONObject(bodyStr)
            obj.getString("prompt_id")
        }
    }

    suspend fun pollHistoryAndDownloadOutput(
        server: ComfyServerProfile,
        promptId: String
    ): String? = withContext(Dispatchers.IO) {
        val baseUrl = buildBaseUrl(server.url)
        val histReq = Request.Builder()
            .url("$baseUrl/history/${Uri.encode(promptId)}")
            .get()
            .applyAuth(server)
            .build()
        val histJson = client.newCall(histReq).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            JSONObject(resp.body?.string().orEmpty())
        }
        val record = histJson.optJSONObject(promptId) ?: return@withContext null
        val outputs = record.optJSONObject("outputs") ?: return@withContext null
        for (nodeKey in outputs.keys()) {
            val images = outputs.optJSONObject(nodeKey)?.optJSONArray("images") ?: continue
            if (images.length() == 0) continue
            val first = images.getJSONObject(0)
            val filename = first.optString("filename")
            val subfolder = first.optString("subfolder")
            val type = first.optString("type", "output")
            if (filename.isBlank()) continue

            val viewUrl = StringBuilder("$baseUrl/view?filename=${Uri.encode(filename)}&type=${Uri.encode(type)}")
            if (subfolder.isNotBlank()) viewUrl.append("&subfolder=${Uri.encode(subfolder)}")

            val viewReq = Request.Builder().url(viewUrl.toString()).get().applyAuth(server).build()
            client.newCall(viewReq).execute().use { imgResp ->
                if (imgResp.isSuccessful) {
                    val bytes = imgResp.body?.bytes() ?: return@withContext null
                    val dir = File(context.filesDir, "gallery").apply { mkdirs() }
                    val file = File(dir, "comfy_${System.currentTimeMillis()}_$filename")
                    FileOutputStream(file).use { it.write(bytes) }
                    return@withContext Uri.fromFile(file).toString()
                }
            }
        }
        null
    }

    suspend fun fetchQueue(server: ComfyServerProfile): Pair<List<String>, List<String>>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = buildBaseUrl(server.url)
                val req = Request.Builder().url("$baseUrl/queue").get().applyAuth(server).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val running = extractPromptIds(json.optJSONArray("queue_running"))
                    val pending = extractPromptIds(json.optJSONArray("queue_pending"))
                    running to pending
                }
            }.getOrNull()
        }

    suspend fun interrupt(server: ComfyServerProfile) = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = buildBaseUrl(server.url)
            val req = Request.Builder()
                .url("$baseUrl/interrupt")
                .post("{}".toRequestBody("application/json".toMediaType()))
                .applyAuth(server)
                .build()
            client.newCall(req).execute().close()
        }
    }

    suspend fun freeMemory(server: ComfyServerProfile) = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = buildBaseUrl(server.url)
            val payload = """{"unload_models":true,"free_memory":true}"""
            val req = Request.Builder()
                .url("$baseUrl/free")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .applyAuth(server)
                .build()
            client.newCall(req).execute().close()
        }
    }

    private fun extractPromptIds(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            arr.optJSONArray(idx)?.optString(1)?.takeIf(String::isNotBlank)
        }
    }

    private fun buildBaseUrl(rawUrl: String): String {
        val u = normalizeServerUrl(rawUrl)
        val portPart = if (u.port != -1) ":${u.port}" else ""
        return "${u.protocol}://${u.host}$portPart${u.path.trimEnd('/')}"
    }

    private fun parseSystemStats(json: JSONObject): ComfySystemStats {
        val sysObj = json.optJSONObject("system")
        val sys = sysObj?.let {
            ComfySystemInfo(
                os = it.optString("os").takeIf(String::isNotBlank),
                pythonVersion = it.optString("python_version").takeIf(String::isNotBlank),
                pytorchVersion = it.optString("pytorch_version").takeIf(String::isNotBlank),
                comfyuiVersion = it.optString("comfyui_version").takeIf(String::isNotBlank),
                ramTotal = it.optLong("ram_total", 0L),
                ramFree = it.optLong("ram_free", 0L)
            )
        }
        val devArr = json.optJSONArray("devices")
        val devices = if (devArr != null) {
            (0 until devArr.length()).mapNotNull { i ->
                devArr.optJSONObject(i)?.let { d ->
                    ComfyDeviceInfo(
                        name = d.optString("name", "GPU"),
                        type = d.optString("type", "cuda"),
                        vramTotal = d.optLong("vram_total", 0L),
                        vramFree = d.optLong("vram_free", 0L)
                    )
                }
            }
        } else emptyList()
        return ComfySystemStats(system = sys, devices = devices)
    }
}
