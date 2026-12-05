package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BackupPayload
import com.example.model.ComfyServerProfile
import com.example.model.ExecutionBackend
import com.example.model.GalleryItem
import com.example.model.LocalEngineSettings
import com.example.model.LocalModelProfile
import com.example.model.PromptPreset
import com.example.model.WorkflowTemplate
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.flow.first

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "comfycouch_studio_v2")

data class PersistedStudioState(
    val servers: List<ComfyServerProfile> = Presets.DEFAULT_SERVERS,
    val activeServerId: String = Presets.DEFAULT_SERVERS.first().id,
    val backend: ExecutionBackend = ExecutionBackend.LOCAL,
    val workflows: List<WorkflowTemplate> = Presets.DEFAULT_WORKFLOWS,
    val presets: List<PromptPreset> = Presets.DEFAULT_PROMPT_PRESETS,
    val localModels: List<LocalModelProfile> = Presets.DEFAULT_LOCAL_MODELS,
    val engineSettings: LocalEngineSettings = LocalEngineSettings(),
    val gallery: List<GalleryItem> = Presets.initialGallery(),
    val darkMode: Boolean = true
)

class StudioRepository(private val context: Context) {

    private val stateKey = stringPreferencesKey("studio_state_json")
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun loadState(): PersistedStudioState {
        return try {
            val prefs = context.studioDataStore.data.first()
            val raw = prefs[stateKey] ?: return PersistedStudioState()
            val parsed = gson.fromJson(raw, PersistedStudioState::class.java)
            PersistedStudioState(
                servers = parsed.servers.ifEmpty { Presets.DEFAULT_SERVERS },
                activeServerId = parsed.activeServerId.ifBlank { Presets.DEFAULT_SERVERS.first().id },
                backend = parsed.backend,
                workflows = parsed.workflows.ifEmpty { Presets.DEFAULT_WORKFLOWS },
                presets = parsed.presets.ifEmpty { Presets.DEFAULT_PROMPT_PRESETS },
                localModels = parsed.localModels.ifEmpty { Presets.DEFAULT_LOCAL_MODELS },
                engineSettings = parsed.engineSettings,
                gallery = parsed.gallery.ifEmpty { Presets.initialGallery() },
                darkMode = parsed.darkMode
            )
        } catch (_: Exception) {
            PersistedStudioState()
        }
    }

    suspend fun saveState(state: PersistedStudioState) {
        val persistedGallery = if (state.engineSettings.keepMediaInMemoryOnly) {
            state.gallery.filter { it.imageUri.startsWith("drawable://") }
        } else {
            state.gallery.take(40)
        }
        val toStore = state.copy(gallery = persistedGallery)
        context.studioDataStore.edit { prefs ->
            prefs[stateKey] = gson.toJson(toStore)
        }
    }

    fun exportBackupJson(state: PersistedStudioState): String {
        val payload = BackupPayload(
            servers = state.servers,
            workflows = state.workflows,
            presets = state.presets,
            localModels = state.localModels,
            engineSettings = state.engineSettings
        )
        return gson.toJson(payload)
    }

    fun parseBackupJson(jsonText: String): BackupPayload {
        return gson.fromJson(jsonText, BackupPayload::class.java)
            ?: throw IllegalArgumentException("Empty backup JSON")
    }

    fun readLicenseText(): String {
        return runCatching {
            context.assets.open("LICENSE").bufferedReader().use { it.readText() }
        }.getOrElse {
            "GNU General Public License v3.0 (GPL-3.0)"
        }
    }
}
