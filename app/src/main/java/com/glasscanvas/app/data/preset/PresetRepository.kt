package com.glasscanvas.app.data.preset

import com.glasscanvas.app.data.db.PresetDao
import com.glasscanvas.app.data.db.PresetEntity
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.template.BuiltInTemplates
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PresetRepository(
    private val presetDao: PresetDao,
    private val preferences: DisplayPreferencesStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "preset-${UUID.randomUUID()}" },
    private val scope: CoroutineScope? = null
) {
    val presetsFlow: Flow<List<PresetConfig>> = presetDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    val activePresetFlow: Flow<PresetConfig?> = combine(
        presetsFlow,
        preferences.activePresetIdFlow
    ) { presets, activeId ->
        presets.firstOrNull { it.id == activeId } ?: presets.firstOrNull()
    }

    val activePresetStateFlow: StateFlow<PresetConfig?> = if (scope != null) {
        activePresetFlow.stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )
    } else {
        MutableStateFlow(null)
    }

    suspend fun ensureSeeded(): List<PresetConfig> {
        val existingCount = presetDao.count()
        if (existingCount == 0) {
            val templates = BuiltInTemplates.all(nowEpochMs = clockMs())
            presetDao.upsertAll(templates.map(PresetEntity::fromDomain))
            preferences.setActivePresetId(templates.first().id)
            return templates
        }

        val all = presetDao.getAll().map { it.toDomain() }
        val activeId = preferences.getActivePresetId()
        if (activeId == null || all.none { it.id == activeId }) {
            all.firstOrNull()?.let { preferences.setActivePresetId(it.id) }
        }
        return all
    }

    suspend fun getById(id: String): PresetConfig? = presetDao.getById(id)?.toDomain()

    suspend fun savePreset(preset: PresetConfig): PresetConfig {
        val updated = preset.copy(
            name = preset.name.trim().ifBlank { "Untitled Preset" },
            updatedAtEpochMs = clockMs()
        )
        presetDao.upsert(PresetEntity.fromDomain(updated))
        return updated
    }

    suspend fun setActivePreset(presetId: String): Boolean {
        val exists = presetDao.getById(presetId) != null
        if (!exists) return false
        preferences.setActivePresetId(presetId)
        return true
    }

    suspend fun duplicatePreset(sourceId: String, newName: String? = null): PresetConfig? {
        val source = presetDao.getById(sourceId)?.toDomain() ?: return null
        val copyName = newName?.trim()?.takeIf { it.isNotEmpty() } ?: "${source.name} Copy"
        val duplicated = source.copy(
            id = idGenerator(),
            name = copyName,
            isBuiltIn = false,
            updatedAtEpochMs = clockMs()
        )
        presetDao.upsert(PresetEntity.fromDomain(duplicated))
        return duplicated
    }

    suspend fun importJson(rawJson: String, activate: Boolean = true): PresetDecodeResult {
        val decoded = PresetJsonCodec.decode(rawJson)
        if (decoded !is PresetDecodeResult.Success) return decoded

        val collision = presetDao.getById(decoded.preset.id) != null
        val imported = decoded.preset.copy(
            id = if (collision) idGenerator() else decoded.preset.id,
            isBuiltIn = false,
            updatedAtEpochMs = clockMs()
        )
        presetDao.upsert(PresetEntity.fromDomain(imported))
        if (activate) {
            preferences.setActivePresetId(imported.id)
        }
        return PresetDecodeResult.Success(imported)
    }

    suspend fun exportJson(presetId: String): String? {
        val preset = presetDao.getById(presetId)?.toDomain() ?: return null
        return PresetJsonCodec.encode(preset)
    }

    suspend fun deletePreset(presetId: String): PresetConfig? {
        val activeId = preferences.getActivePresetId()
        presetDao.deleteById(presetId)

        var remaining = presetDao.getAll().map { it.toDomain() }
        if (remaining.isEmpty()) {
            val fallback = BuiltInTemplates.defaultPreset(nowEpochMs = clockMs())
            presetDao.upsert(PresetEntity.fromDomain(fallback))
            remaining = listOf(fallback)
        }

        val resolvedActive = if (activeId == presetId || remaining.none { it.id == activeId }) {
            val next = remaining.first()
            preferences.setActivePresetId(next.id)
            next
        } else {
            remaining.firstOrNull { it.id == activeId } ?: remaining.first()
        }
        return resolvedActive
    }
}
