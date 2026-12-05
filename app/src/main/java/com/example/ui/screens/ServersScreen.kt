package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AuthType
import com.example.model.ComfyServerProfile
import com.example.model.ComfySystemStats
import com.example.model.DiagnosisOutcome
import com.example.model.ExecutionBackend
import com.example.model.ServerStatus
import com.example.model.WorkstationDiagnosis
import com.example.ui.components.DropdownSelector
import com.example.ui.components.SectionCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import kotlinx.coroutines.launch
import java.net.URL
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private fun buildTargetUrl(protocol: String, rawHost: String, rawPort: String): String {
    val cleanHost = rawHost.trim().trimEnd('/')
    if (cleanHost.isEmpty()) return ""
    if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(cleanHost)) {
        return cleanHost
    }
    if (Regex(":\\d+$").containsMatchIn(cleanHost)) {
        return "$protocol://$cleanHost"
    }
    val cleanPort = rawPort.trim().replace(Regex("[^0-9]"), "")
    return if (cleanPort.isNotEmpty()) "$protocol://$cleanHost:$cleanPort" else "$protocol://$cleanHost"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServersScreen(
    servers: List<ComfyServerProfile>,
    activeServerId: String,
    backend: ExecutionBackend,
    systemStats: ComfySystemStats?,
    testingServerId: String?,
    licenseText: String,
    isExpandedWidth: Boolean,
    onSelectBackend: (ExecutionBackend) -> Unit,
    onSelectServer: (String) -> Unit,
    onAddServer: (ComfyServerProfile, WorkstationDiagnosis?) -> Unit,
    onDeleteServer: (String) -> Unit,
    onTestServer: (ComfyServerProfile) -> Unit,
    onDiagnoseTarget: suspend (ComfyServerProfile) -> WorkstationDiagnosis,
    onFreeMemory: () -> Unit,
    onExportBackupJson: () -> String,
    onImportBackupJson: (String) -> Pair<Boolean, String>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var protocol by remember { mutableStateOf("http") }
    var hostInput by remember { mutableStateOf("127.0.0.1") }
    var portInput by remember { mutableStateOf("8188") }
    var authType by remember { mutableStateOf(AuthType.NONE) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }

    var isDiagnosingDraft by remember { mutableStateOf(false) }
    var draftDiagnosis by remember { mutableStateOf<WorkstationDiagnosis?>(null) }
    var backupNotice by remember { mutableStateOf<String?>(null) }
    var showLicense by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onExportBackupJson().toByteArray())
                }
                backupNotice = "Exported configuration backup JSON."
            }.onFailure {
                backupNotice = "Failed to export backup."
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val res = onImportBackupJson(text)
                backupNotice = res.second
            }.onFailure {
                backupNotice = "Could not read selected JSON file."
            }
        }
    }

    fun buildDraftProfile(): ComfyServerProfile {
        return ComfyServerProfile(
            id = "draft",
            name = name.trim(),
            url = buildTargetUrl(protocol, hostInput, portInput),
            authType = authType,
            username = if (authType == AuthType.BASIC) username else null,
            password = if (authType == AuthType.BASIC) password else null,
            token = if (authType == AuthType.BEARER || authType == AuthType.APIKEY) token else null
        )
    }

    val leftPane: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Saved Workstations", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "${servers.size} configured",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    servers.forEachIndexed { idx, srv ->
                        val isActive = srv.id == activeServerId
                        val isTesting = testingServerId == srv.id
                        val statusColor = when (srv.status) {
                            ServerStatus.CONNECTED -> StudioColors.Emerald
                            ServerStatus.HOST_ONLY -> StudioColors.Amber
                            ServerStatus.UNREACHABLE -> StudioColors.Rose
                            ServerStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(srv.name, style = MaterialTheme.typography.titleSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        val sIcon = when (srv.status) {
                                            ServerStatus.CONNECTED -> Icons.Default.Wifi
                                            ServerStatus.HOST_ONLY -> Icons.Default.Warning
                                            ServerStatus.UNREACHABLE -> Icons.Default.WifiOff
                                            ServerStatus.UNKNOWN -> null
                                        }
                                        if (sIcon != null) {
                                            Icon(sIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
                                        }
                                        Text(srv.status.label, style = MaterialTheme.typography.labelMedium, color = statusColor)
                                    }
                                    Text(
                                        text = buildString {
                                            append(srv.url)
                                            if (srv.authType != AuthType.NONE) append(" · Auth: ${srv.authType.wire}")
                                            if (!srv.version.isNullOrBlank()) append(" · ComfyUI ${srv.version}")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (servers.size > 1) {
                                    IconButton(onClick = { onDeleteServer(srv.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove workstation", tint = StudioColors.Rose)
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onTestServer(srv) },
                                    enabled = !isTesting,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isTesting) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Text(" Checking...")
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text(" Ping & Check")
                                    }
                                }
                                Button(
                                    onClick = {
                                        onSelectServer(srv.id)
                                        onSelectBackend(ExecutionBackend.COMFYUI)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isActive && backend == ExecutionBackend.COMFYUI) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text(" Active")
                                    } else {
                                        Text("Use")
                                    }
                                }
                            }

                            srv.lastDiagnosis?.let { diag ->
                                DiagnosisBanner(diag)
                            }
                        }

                        if (idx < servers.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }

            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Text("Add a Workstation", style = MaterialTheme.typography.titleSmall)
                }
                Text(
                    "Pings IP first, then verifies ComfyUI port",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workstation Name") },
                    placeholder = { Text("Living Room RTX 4090") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownSelector(
                        label = "Protocol",
                        selected = protocol,
                        options = listOf("http", "https"),
                        optionLabel = { "$it://" },
                        onSelected = {
                            protocol = it
                            draftDiagnosis = null
                        },
                        modifier = Modifier.weight(0.32f)
                    )
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { valStr ->
                            val trimmed = valStr.trim()
                            if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
                                runCatching {
                                    val parsed = URL(trimmed)
                                    protocol = if (parsed.protocol == "https") "https" else "http"
                                    hostInput = parsed.host
                                    if (parsed.port != -1) portInput = parsed.port.toString()
                                    draftDiagnosis = null
                                    return@OutlinedTextField
                                }
                            }
                            hostInput = valStr
                            draftDiagnosis = null
                        },
                        label = { Text("IP / Hostname") },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier
                            .weight(0.45f)
                            .testTag("server_host_input")
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = {
                            portInput = it
                            draftDiagnosis = null
                        },
                        label = { Text("Port") },
                        placeholder = { Text("8188") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier.weight(0.23f)
                    )
                }

                DropdownSelector(
                    label = "Authentication",
                    selected = authType.name,
                    options = AuthType.entries.map { it.name },
                    optionLabel = { AuthType.valueOf(it).label },
                    onSelected = { authType = AuthType.valueOf(it) }
                )

                if (authType == AuthType.BEARER || authType == AuthType.APIKEY) {
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Access Token / Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (authType == AuthType.BASIC) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                draftDiagnosis?.let { diag ->
                    DiagnosisBanner(diag)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val draft = buildDraftProfile()
                            if (draft.url.isBlank()) return@OutlinedButton
                            scope.launch {
                                isDiagnosingDraft = true
                                try {
                                    draftDiagnosis = onDiagnoseTarget(draft)
                                } finally {
                                    isDiagnosingDraft = false
                                }
                            }
                        },
                        enabled = !isDiagnosingDraft && hostInput.isNotBlank(),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ping_check_draft_button")
                    ) {
                        if (isDiagnosingDraft) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(" Checking...")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text(" Ping & Check")
                        }
                    }
                    Button(
                        onClick = {
                            val cleanUrl = buildTargetUrl(protocol, hostInput, portInput)
                            if (cleanUrl.isBlank()) return@Button
                            val defaultLabel = "${hostInput.trim()}:${portInput.trim().ifBlank { "8188" }}"
                            val diag = draftDiagnosis
                            val srv = ComfyServerProfile(
                                id = "srv-${System.currentTimeMillis()}",
                                name = name.trim().ifBlank { "Workstation ($defaultLabel)" },
                                url = cleanUrl,
                                authType = authType,
                                username = if (authType == AuthType.BASIC) username else null,
                                password = if (authType == AuthType.BASIC) password else null,
                                token = if (authType == AuthType.BEARER || authType == AuthType.APIKEY) token else null,
                                autoConnect = true,
                                status = when {
                                    diag?.outcome == DiagnosisOutcome.CONNECTED -> ServerStatus.CONNECTED
                                    diag?.hostReachable == true -> ServerStatus.HOST_ONLY
                                    else -> ServerStatus.UNKNOWN
                                },
                                lastTestedAt = if (diag != null) System.currentTimeMillis() else null,
                                version = diag?.stats?.system?.comfyuiVersion,
                                lastDiagnosis = diag
                            )
                            onAddServer(srv, diag)
                            name = ""
                            draftDiagnosis = null
                        },
                        enabled = hostInput.isNotBlank(),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_workstation_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Add")
                    }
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
                        Icon(Icons.Default.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Workstation Telemetry", style = MaterialTheme.typography.titleSmall)
                    }
                    if (backend == ExecutionBackend.COMFYUI && systemStats != null) {
                        OutlinedButton(onClick = onFreeMemory, shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(14.dp))
                            Text(" Free VRAM")
                        }
                    }
                }

                if (systemStats != null) {
                    val gpu = systemStats.devices.firstOrNull()
                    if (gpu != null) {
                        val usedGb = (gpu.vramTotal - gpu.vramFree) / 1073741824.0
                        val totalGb = gpu.vramTotal / 1073741824.0
                        val pct = ((gpu.vramTotal - gpu.vramFree).toFloat() / max(1L, gpu.vramTotal).toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(gpu.name, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                Text(
                                    String.format(Locale.US, "%.1f / %.1f GB (%d%%)", usedGb, totalGb, (pct * 100).roundToInt()),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    val ramTotal = systemStats.system?.ramTotal ?: 0L
                    val ramFree = systemStats.system?.ramFree ?: 0L
                    if (ramTotal > 0L) {
                        val usedGb = (ramTotal - ramFree) / 1073741824.0
                        val totalGb = ramTotal / 1073741824.0
                        val pct = ((ramTotal - ramFree).toFloat() / ramTotal.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("System Memory", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    String.format(Locale.US, "%.1f / %.1f GB (%d%%)", usedGb, totalGb, (pct * 100).roundToInt()),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pct },
                                color = StudioColors.Emerald,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    Text(
                        "OS: ${systemStats.system?.os ?: "Unknown"} · Python ${systemStats.system?.pythonVersion ?: "—"} · PyTorch ${systemStats.system?.pytorchVersion ?: "—"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .padding(18.dp)
                    ) {
                        Text(
                            "Ping and connect to a live ComfyUI workstation to view real-time GPU VRAM, system RAM, and unload controls.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SectionCard {
                Text("Configuration Backup & License", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Export or restore your saved workstations, workflows, and prompt presets as JSON.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { exportLauncher.launch("comfycouch-backup.json") },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Export JSON")
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(" Restore JSON")
                    }
                    OutlinedButton(
                        onClick = { showLicense = !showLicense },
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(if (showLicense) " Hide GPL-3.0" else " GPL-3.0 License")
                    }
                }
                if (backupNotice != null) {
                    Text(backupNotice.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                }
                AnimatedVisibility(visible = showLicense) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = licenseText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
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
        Text("Workstations & Compute Backends", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Switch between instant Local Dream inference and remote ComfyUI workstations, with two-stage IP ping and port diagnostics.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ExecutionBackend.entries.forEach { b ->
                val selected = backend == b
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectBackend(b) }
                        .testTag("backend_toggle_${b.wire}")
                ) {
                    Text(
                        text = b.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
        }

        if (isExpandedWidth) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                Box(modifier = Modifier.weight(7f)) { leftPane() }
                Box(modifier = Modifier.weight(5f)) { rightPane() }
            }
        } else {
            leftPane()
            rightPane()
        }
    }
}

@Composable
private fun DiagnosisBanner(diag: WorkstationDiagnosis) {
    val accent = when {
        diag.outcome == DiagnosisOutcome.CONNECTED -> StudioColors.Emerald
        diag.hostReachable -> StudioColors.Amber
        else -> StudioColors.Rose
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(diag.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "1. IP Ping (${diag.resolvedIp ?: diag.host}): ${
                    if (diag.hostReachable) "Online${diag.pingLatencyMs?.let { " ($it ms)" } ?: ""}" else "No reply"
                } · 2. Port ${diag.port}: ${
                    when {
                        diag.comfyConfigured -> "ComfyUI Ready"
                        diag.portOpen -> "Open (Non-ComfyUI / Auth)"
                        else -> "Closed / Refused"
                    }
                }",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
