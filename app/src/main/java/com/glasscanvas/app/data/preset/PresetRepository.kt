package com.glasscanvas.app.data.preset

import com.glasscanvas.app.data.db.PresetDao
import com.glasscanvas.app.data.db.PresetEntity
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.data.retryOnStorageFailure
import com.glasscanvas.app.data.storageOrNull
import com.glasscanvas.app.data.storageWrite
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.template.BuiltInTemplates
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Stores presets. A full or failing disk never throws from here: calls report failure in their
 * result, and flows keep their last value until the disk recovers.
 */
class PresetRepository(
    private val presetDao: PresetDao,
    private val preferences: DisplayPreferencesStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "preset-${UUID.randomUUID()}" }
) {
    val presetsFlow: Flow<List<PresetConfig>> = presetDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }.retryOnStorageFailure()

    val activePresetFlow: Flow<PresetConfig?> = combine(
        presetsFlow,
        preferences.activePresetIdFlow
    ) { presets, activeId ->
        presets.firstOrNull { it.id == activeId } ?: presets.firstOrNull()
    }.retryOnStorageFailure()

    /** Returns the stored presets, or an empty list when the disk is failing. */
    suspend fun ensureSeeded(): List<PresetConfig> = storageOrNull { seedOrLoad() }.orEmpty()

    private suspend fun seedOrLoad(): List<PresetConfig> {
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

    suspend fun getById(id: String): PresetConfig? = storageOrNull { presetDao.getById(id)?.toDomain() }

    /** Returns the preset as stored, or `null` when it could not be saved. */
    suspend fun savePreset(preset: PresetConfig): PresetConfig? = storageOrNull {
        val updated = preset.copy(
            name = preset.name.trim().ifBlank { "Untitled Preset" },
            updatedAtEpochMs = clockMs()
        )
        presetDao.upsert(PresetEntity.fromDomain(updated))
        updated
    }

    suspend fun setActivePreset(presetId: String): Boolean {
        val exists = getById(presetId) != null
        return exists && storageWrite { preferences.setActivePresetId(presetId) }
    }

    suspend fun duplicatePreset(sourceId: String, newName: String? = null): PresetConfig? = storageOrNull {
        val source = presetDao.getById(sourceId)?.toDomain() ?: return@storageOrNull null
        val copyName = newName?.trim()?.takeIf { it.isNotEmpty() } ?: nextCopyName(
            sourceName = source.name,
            takenNames = presetDao.getAll().map { it.name }.toSet()
        )
        val duplicated = source.copy(
            id = idGenerator(),
            name = copyName,
            isBuiltIn = false,
            updatedAtEpochMs = clockMs()
        )
        presetDao.upsert(PresetEntity.fromDomain(duplicated))
        duplicated
    }

    suspend fun importJson(rawJson: String, activate: Boolean = true): PresetDecodeResult {
        val decoded = PresetJsonCodec.decode(rawJson)
        if (decoded !is PresetDecodeResult.Success) return decoded

        return storageOrNull { storeImported(decoded.preset, activate) }
            ?: PresetDecodeResult.Failure("Couldn't save the preset. Free up some storage and try again.")
    }

    private suspend fun storeImported(preset: PresetConfig, activate: Boolean): PresetDecodeResult {
        val collision = presetDao.getById(preset.id) != null
        val imported = preset.copy(
            id = if (collision) idGenerator() else preset.id,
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
        val preset = getById(presetId) ?: return null
        return PresetJsonCodec.encode(preset)
    }

    /** Puts back a preset exactly as it was before [deletePreset]. */
    suspend fun restorePreset(preset: PresetConfig, activate: Boolean): Boolean = storageWrite {
        presetDao.upsert(PresetEntity.fromDomain(preset))
        if (activate) preferences.setActivePresetId(preset.id)
    }

    /** Returns the preset that is active afterwards, or `null` when the disk is failing. */
    suspend fun deletePreset(presetId: String): PresetConfig? = storageOrNull {
        val activeId = preferences.getActivePresetId()
        presetDao.deleteById(presetId)

        var remaining = presetDao.getAll().map { it.toDomain() }
        if (remaining.isEmpty()) {
            val fallback = BuiltInTemplates.defaultPreset(nowEpochMs = clockMs())
            presetDao.upsert(PresetEntity.fromDomain(fallback))
            remaining = listOf(fallback)
        }

        if (activeId == presetId || remaining.none { it.id == activeId }) {
            val next = remaining.first()
            preferences.setActivePresetId(next.id)
            next
        } else {
            remaining.firstOrNull { it.id == activeId } ?: remaining.first()
        }
    }
}

private val COPY_SUFFIX = Regex("""( Copy( \d+)?)+$""")

/** "Night" gives "Night Copy", then "Night Copy 2", also when the copy itself is duplicated. */
internal fun nextCopyName(sourceName: String, takenNames: Set<String>): String {
    val firstCopy = sourceName.replace(COPY_SUFFIX, "") + " Copy"
    return generateSequence(1) { it + 1 }
        .map { number -> if (number == 1) firstCopy else "$firstCopy $number" }
        .first { it !in takenNames }
}
