package com.glasscanvas.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ScreenProfile {
    COMPACT,
    EXPANDED
}

@Serializable
enum class BackgroundType {
    AURORA_SHADER,
    MESH_GRADIENT,
    LIQUID_GLASS,
    OLED_PURE_BLACK,
    WEATHER_LIVE,
    PRISM_CAUSTICS,
    CYBER_TOPO,
    SILK_RIBBONS,
    SOLID_COLOR,
    CUSTOM_IMAGE
}

@Serializable
enum class CardStyle {
    FROSTED_GLASS,
    ONE_UI_GLASS,
    SOLID_CARD,
    FRAMELESS
}

@Serializable
data class ThemeConfig(
    val cardStyle: CardStyle = CardStyle.ONE_UI_GLASS,
    val cardTintArgb: Long = 0x33141A24L,
    val cardAlpha: Float = 0.28f,
    val blurRadiusDp: Float = 24f,
    val cornerRadiusDp: Float = 26f,
    val borderAlpha: Float = 0.28f,
    val accentArgb: Long = 0xFF7DD3FCL,
    val textPrimaryArgb: Long = 0xFFF8FAFC,
    val textSecondaryArgb: Long = 0xB3E2E8F0L,
    val useDarkGlass: Boolean = true,
    val fontScale: Float = 1.0f,
    val fontFamily: FontFamilyChoice = FontFamilyChoice.SANS,
    val textAlign: TextAlignChoice = TextAlignChoice.LEFT,
    val glowEnabled: Boolean = false
)

@Serializable
data class BackgroundConfig(
    val type: BackgroundType = BackgroundType.AURORA_SHADER,
    val primaryColorArgb: Long = 0xFF0B1120L,
    val secondaryColorArgb: Long = 0xFF1E3A8AL,
    val tertiaryColorArgb: Long = 0xFF0F766EL,
    val imageUri: String? = null,
    val animationSpeed: Float = 1.0f,
    val dimAlpha: Float = 0.12f,
    val oledEdgeGlow: Boolean = false
)

@Serializable
data class SnapSettings(
    val gridEnabled: Boolean = false,
    val gridStepDp: Float = 16f,
    val magneticEnabled: Boolean = true,
    val showSafeAreaGuides: Boolean = true,
    val magneticThresholdDp: Float = 8f,
    val gutterDp: Float = 12f
)

@Serializable
data class PresetConfig(
    val id: String,
    val name: String,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val isBuiltIn: Boolean = false,
    val updatedAtEpochMs: Long = 0L,
    val theme: ThemeConfig = ThemeConfig(),
    val background: BackgroundConfig = BackgroundConfig(),
    val snapSettings: SnapSettings = SnapSettings(),
    val compactModules: List<ModuleInstance> = emptyList(),
    val expandedModules: List<ModuleInstance> = emptyList()
) {
    fun modulesFor(profile: ScreenProfile): List<ModuleInstance> = when (profile) {
        ScreenProfile.COMPACT -> compactModules
        ScreenProfile.EXPANDED -> expandedModules
    }

    fun withModules(
        profile: ScreenProfile,
        modules: List<ModuleInstance>
    ): PresetConfig = when (profile) {
        ScreenProfile.COMPACT -> copy(compactModules = modules)
        ScreenProfile.EXPANDED -> copy(expandedModules = modules)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
