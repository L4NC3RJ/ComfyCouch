package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.StudioTab
import com.example.ui.components.QueueSheet
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.WorkflowsScreen
import com.example.ui.theme.ComfyCouchTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ComfyCouchApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComfyCouchApp(vm: StudioViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.clearToast()
        }
    }

    if (state.activeTab != StudioTab.STUDIO) {
        BackHandler {
            vm.setActiveTab(StudioTab.STUDIO)
        }
    }

    ComfyCouchTheme(darkTheme = state.darkMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            val isMedium = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(StudioColors.SkyAccent)
                                )
                                Text("ComfyCouch", style = MaterialTheme.typography.titleMedium)
                            }
                        },
                        actions = {
                            OutlinedButton(
                                onClick = { vm.setQueueOpen(true) },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .testTag("queue_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.FormatListBulleted,
                                    contentDescription = "Execution Queue",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = " Queue (${state.activeQueueCount})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = vm::toggleDarkMode,
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (state.darkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Toggle color theme"
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isMedium) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            StudioTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { vm.setActiveTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (tab == StudioTab.SERVERS) "Servers" else tab.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    if (isMedium) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            StudioTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { vm.setActiveTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (tab == StudioTab.SERVERS) "Servers" else tab.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (state.activeTab) {
                            StudioTab.STUDIO -> StudioScreen(
                                params = state.params,
                                workflows = state.workflows,
                                presets = state.presets,
                                gallery = state.gallery,
                                backend = state.backend,
                                objectSummary = state.objectSummary,
                                isGenerating = state.isGenerating,
                                generationStatusText = state.generationStatusText,
                                isExpandedWidth = isExpanded,
                                onSwitchMode = vm::switchMode,
                                onUpdateParams = vm::updateParams,
                                onSavePreset = vm::savePreset,
                                onApplyPreset = vm::applyPreset,
                                onAddLora = vm::addLora,
                                onUpdateLora = vm::updateLora,
                                onRemoveLora = vm::removeLora,
                                onGenerate = vm::generate,
                                onCopySourceUri = vm::copyUriToInternalFile,
                                onNavigateTab = vm::setActiveTab
                            )
                            StudioTab.WORKFLOWS -> WorkflowsScreen(
                                workflows = state.workflows,
                                isExpandedWidth = isExpanded,
                                onSaveWorkflow = vm::saveWorkflow,
                                onDeleteWorkflow = vm::deleteWorkflow,
                                onUseInStudio = vm::useWorkflowInStudio
                            )
                            StudioTab.GALLERY -> GalleryScreen(
                                items = state.gallery,
                                canUndoDelete = state.deletedHistory.isNotEmpty(),
                                isExpandedWidth = isExpanded,
                                onDeleteItems = vm::deleteGalleryItems,
                                onUndoDelete = vm::undoDeleteGallery,
                                onSaveItemToDevice = vm::saveGalleryItemToDevice,
                                onSendToStudio = vm::sendToStudio
                            )
                            StudioTab.MODELS -> ModelsScreen(
                                localModels = state.localModels,
                                objectSummary = state.objectSummary,
                                engineSettings = state.engineSettings,
                                isExpandedWidth = isExpanded,
                                onAddLocalModel = vm::addLocalModel,
                                onToggleModelInstalled = vm::toggleModelInstalled,
                                onUpdateSettings = vm::updateEngineSettings
                            )
                            StudioTab.SERVERS -> ServersScreen(
                                servers = state.servers,
                                activeServerId = state.activeServerId,
                                backend = state.backend,
                                systemStats = state.systemStats,
                                testingServerId = state.testingServerId,
                                licenseText = state.licenseText,
                                isExpandedWidth = isExpanded,
                                onSelectBackend = vm::selectBackend,
                                onSelectServer = vm::selectServer,
                                onAddServer = vm::addServer,
                                onDeleteServer = vm::deleteServer,
                                onTestServer = vm::testServer,
                                onDiagnoseTarget = vm::diagnoseDraftTarget,
                                onFreeMemory = vm::freeRemoteMemory,
                                onExportBackupJson = vm::exportBackupJsonString,
                                onImportBackupJson = vm::importBackupJson
                            )
                        }
                    }
                }
            }

            if (state.queueOpen) {
                QueueSheet(
                    jobs = state.jobs,
                    backend = state.backend,
                    onDismiss = { vm.setQueueOpen(false) },
                    onCancelJob = vm::cancelJob,
                    onClearCompleted = vm::clearCompletedJobs,
                    onSyncComfyQueue = vm::syncComfyQueue,
                    onInterruptComfy = vm::interruptComfy
                )
            }
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.STUDIO -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    StudioTab.WORKFLOWS -> if (selected) Icons.Filled.AccountTree else Icons.Outlined.AccountTree
    StudioTab.GALLERY -> if (selected) Icons.Filled.PhotoLibrary else Icons.Outlined.PhotoLibrary
    StudioTab.MODELS -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    StudioTab.SERVERS -> if (selected) Icons.Filled.Dns else Icons.Outlined.Dns
}
