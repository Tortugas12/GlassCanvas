package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.layout.ProfileFallbackProjector
import com.glasscanvas.app.domain.layout.SnapGuide
import com.glasscanvas.app.domain.model.DeviceDisplayProfile
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.template.BuiltInTemplates

enum class ActivePopup {
    ADD_MODULE,
    BACKGROUND,
    THEME,
    PRESETS,
    TOUCH_GUARD,
    MODULE_EDITOR
}

data class EditorUiState(
    /** False until the saved preset replaces the placeholder below, so the editor can wait for it. */
    val isPresetLoaded: Boolean = false,
    val preset: PresetConfig = BuiltInTemplates.defaultPreset(),
    val presets: List<PresetConfig> = emptyList(),
    val activeProfile: ScreenProfile = ScreenProfile.COMPACT,
    val displayProfile: DeviceDisplayProfile = DeviceDisplayProfile(),
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val selectedModuleId: String? = null,
    val isToolPillExpanded: Boolean = false,
    val activePopup: ActivePopup? = null,
    val activeGuides: List<SnapGuide> = emptyList(),
    val snapTick: Int = 0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusBanner: String? = null,
    /** The preset that the banner's Undo button brings back. */
    val deletedPreset: PresetConfig? = null,
    val canvasWidthPx: Float = 1080f,
    val canvasHeightPx: Float = 2400f,
    val density: Float = 2.5f,
    val safeAreaPx: CanvasRect = CanvasRect(0f, 96f, 1080f, 2208f)
) {
    val activeModules: List<ModuleInstance>
        get() = preset.modulesFor(activeProfile)

    /** True when the wallpaper fills this empty screen with the other screen's cards. */
    val showsOtherScreensLayout: Boolean
        get() = activeModules.isEmpty() && ProfileFallbackProjector.resolveModules(preset, activeProfile).isNotEmpty()

    val selectedModule: ModuleInstance?
        get() = selectedModuleId?.let { id -> activeModules.firstOrNull { it.id == id } }
}
