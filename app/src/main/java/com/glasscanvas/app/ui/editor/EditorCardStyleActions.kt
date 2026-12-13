package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleStyleOverride
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile

object EditorCardStyleActions {

    fun applyCardStyleToAll(
        preset: PresetConfig,
        source: ModuleInstance,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PresetConfig {
        val ov = source.styleOverride
        val updatedTheme = preset.theme.copy(
            cardStyle = ov.customCardStyle ?: preset.theme.cardStyle,
            cardAlpha = ov.customAlpha ?: preset.theme.cardAlpha,
            cornerRadiusDp = ov.customCornerRadiusDp ?: preset.theme.cornerRadiusDp,
            cardTintArgb = ov.customTintArgb ?: preset.theme.cardTintArgb,
            accentArgb = ov.customAccentArgb ?: preset.theme.accentArgb,
            glowEnabled = ov.customGlowEnabled ?: preset.theme.glowEnabled
        )
        fun clearSurfaceOverrides(mod: ModuleInstance): ModuleInstance = mod.copy(
            styleOverride = mod.styleOverride.copy(
                customCardStyle = null,
                customAlpha = null,
                customCornerRadiusDp = null,
                customTintArgb = null,
                customAccentArgb = null,
                customGlowEnabled = null,
                showBorder = ov.showBorder
            )
        )
        return preset.copy(
            theme = updatedTheme,
            updatedAtEpochMs = maxOf(preset.updatedAtEpochMs + 1L, nowEpochMs),
            compactModules = preset.compactModules.map(::clearSurfaceOverrides),
            expandedModules = preset.expandedModules.map(::clearSurfaceOverrides)
        )
    }

    fun applyCardTextToAll(
        preset: PresetConfig,
        source: ModuleInstance,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PresetConfig {
        val ov = source.styleOverride
        val updatedTheme = preset.theme.copy(
            fontFamily = ov.customFontFamily ?: preset.theme.fontFamily,
            fontScale = ov.customFontScale ?: preset.theme.fontScale,
            textAlign = ov.textAlign ?: preset.theme.textAlign,
            textPrimaryArgb = ov.customTextPrimaryArgb ?: preset.theme.textPrimaryArgb,
            textSecondaryArgb = ov.customTextSecondaryArgb ?: preset.theme.textSecondaryArgb
        )
        fun clearTextOverrides(mod: ModuleInstance): ModuleInstance = mod.copy(
            styleOverride = mod.styleOverride.copy(
                customFontFamily = null,
                customFontScale = null,
                textAlign = null,
                customTextPrimaryArgb = null,
                customTextSecondaryArgb = null
            )
        )
        return preset.copy(
            theme = updatedTheme,
            updatedAtEpochMs = maxOf(preset.updatedAtEpochMs + 1L, nowEpochMs),
            compactModules = preset.compactModules.map(::clearTextOverrides),
            expandedModules = preset.expandedModules.map(::clearTextOverrides)
        )
    }

    fun resetCardToGlobalTheme(
        preset: PresetConfig,
        profile: ScreenProfile,
        moduleId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PresetConfig {
        val updatedList = preset.modulesFor(profile).map { mod ->
            if (mod.id == moduleId) mod.copy(styleOverride = ModuleStyleOverride()) else mod
        }
        return preset.withModules(profile, updatedList).copy(
            updatedAtEpochMs = maxOf(preset.updatedAtEpochMs + 1L, nowEpochMs)
        )
    }

    fun resetAllCardsToGlobalTheme(
        preset: PresetConfig,
        nowEpochMs: Long = System.currentTimeMillis()
    ): PresetConfig {
        val defaultOverride = ModuleStyleOverride()
        return preset.copy(
            updatedAtEpochMs = maxOf(preset.updatedAtEpochMs + 1L, nowEpochMs),
            compactModules = preset.compactModules.map { it.copy(styleOverride = defaultOverride) },
            expandedModules = preset.expandedModules.map { it.copy(styleOverride = defaultOverride) }
        )
    }

    fun hasAnyCustomStyleOverrides(preset: PresetConfig): Boolean {
        val defaultOverride = ModuleStyleOverride()
        return (preset.compactModules + preset.expandedModules).any { it.styleOverride != defaultOverride }
    }
}
