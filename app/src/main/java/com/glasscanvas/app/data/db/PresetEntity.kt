package com.glasscanvas.app.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.SnapSettings
import com.glasscanvas.app.domain.model.ThemeConfig

@Entity(tableName = "presets")
data class PresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val schemaVersion: Int,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val theme: ThemeConfig,
    val background: BackgroundConfig,
    val snapSettings: SnapSettings,
    val compactModules: List<ModuleInstance>,
    val expandedModules: List<ModuleInstance>
) {
    fun toDomain(): PresetConfig = PresetConfig(
        id = id,
        name = name,
        schemaVersion = schemaVersion,
        isBuiltIn = isBuiltIn,
        updatedAtEpochMs = updatedAtEpochMs,
        theme = theme,
        background = background,
        snapSettings = snapSettings,
        compactModules = compactModules,
        expandedModules = expandedModules
    )

    companion object {
        fun fromDomain(preset: PresetConfig): PresetEntity = PresetEntity(
            id = preset.id,
            name = preset.name,
            schemaVersion = preset.schemaVersion,
            isBuiltIn = preset.isBuiltIn,
            updatedAtEpochMs = preset.updatedAtEpochMs,
            theme = preset.theme,
            background = preset.background,
            snapSettings = preset.snapSettings,
            compactModules = preset.compactModules,
            expandedModules = preset.expandedModules
        )
    }
}
