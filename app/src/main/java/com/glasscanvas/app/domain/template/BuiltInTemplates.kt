package com.glasscanvas.app.domain.template

import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.model.UtilityAction

object BuiltInTemplates {
    const val ONE_UI_GLASS_ID = "builtin-one-ui-glass"
    const val AURORA_HUD_ID = "builtin-aurora-hud"
    const val MINIMAL_FROSTED_ID = "builtin-minimal-frosted"
    const val FOLD_PRO_BENTO_ID = "builtin-fold-pro-bento"

    fun all(nowEpochMs: Long = 0L): List<PresetConfig> = listOf(
        oneUiGlass(nowEpochMs),
        auroraHud(nowEpochMs),
        minimalFrosted(nowEpochMs),
        foldProBento(nowEpochMs)
    )

    fun defaultPreset(nowEpochMs: Long = 0L): PresetConfig = oneUiGlass(nowEpochMs)

    private fun oneUiGlass(nowEpochMs: Long): PresetConfig = PresetConfig(
        id = ONE_UI_GLASS_ID,
        name = "One UI Glass",
        isBuiltIn = true,
        updatedAtEpochMs = nowEpochMs,
        theme = ThemeConfig(
            cardTintArgb = 0x38151C28L,
            cardAlpha = 0.28f,
            blurRadiusDp = 26f,
            cornerRadiusDp = 28f,
            borderAlpha = 0.30f,
            accentArgb = 0xFF60A5FAL
        ),
        background = BackgroundConfig(
            type = BackgroundType.LIQUID_GLASS,
            primaryColorArgb = 0xFF0A1224L,
            secondaryColorArgb = 0xFF1E3A8AL,
            tertiaryColorArgb = 0xFF0E7490L
        ),
        compactModules = listOf(
            mod("oneui-c-clock", ModuleType.CLOCK, 0.06f, 0.08f, 0.88f, 0.16f, 0),
            mod("oneui-c-weather", ModuleType.WEATHER, 0.06f, 0.26f, 0.42f, 0.16f, 1),
            mod("oneui-c-stats", ModuleType.SYSTEM_STATS, 0.52f, 0.26f, 0.42f, 0.16f, 2),
            mod("oneui-c-media", ModuleType.MEDIA_PLAYER, 0.06f, 0.44f, 0.88f, 0.14f, 3),
            mod("oneui-c-notif", ModuleType.NOTIFICATIONS, 0.06f, 0.60f, 0.88f, 0.19f, 4),
            mod("oneui-c-dock", ModuleType.QUICK_DOCK, 0.06f, 0.74f, 0.88f, 0.10f, 5, defaultDockConfig())
        ),
        expandedModules = listOf(
            mod("oneui-e-clock", ModuleType.CLOCK, 0.04f, 0.07f, 0.44f, 0.22f, 0),
            mod("oneui-e-weather", ModuleType.WEATHER, 0.52f, 0.07f, 0.44f, 0.22f, 1),
            mod("oneui-e-stats", ModuleType.SYSTEM_STATS, 0.04f, 0.32f, 0.44f, 0.22f, 2),
            mod("oneui-e-media", ModuleType.MEDIA_PLAYER, 0.52f, 0.32f, 0.44f, 0.22f, 3),
            mod("oneui-e-notif", ModuleType.NOTIFICATIONS, 0.04f, 0.57f, 0.58f, 0.24f, 4),
            mod("oneui-e-web", ModuleType.WEB_SHORTCUTS, 0.65f, 0.57f, 0.31f, 0.24f, 5, defaultWebConfig()),
            mod("oneui-e-dock", ModuleType.QUICK_DOCK, 0.14f, 0.76f, 0.72f, 0.09f, 6, defaultDockConfig())
        )
    )

    private fun auroraHud(nowEpochMs: Long): PresetConfig = PresetConfig(
        id = AURORA_HUD_ID,
        name = "Aurora HUD",
        isBuiltIn = true,
        updatedAtEpochMs = nowEpochMs,
        theme = ThemeConfig(
            cardTintArgb = 0x3D0B1324L,
            cardAlpha = 0.32f,
            blurRadiusDp = 28f,
            cornerRadiusDp = 22f,
            borderAlpha = 0.34f,
            accentArgb = 0xFF34D399L
        ),
        background = BackgroundConfig(
            type = BackgroundType.AURORA_SHADER,
            primaryColorArgb = 0xFF04101CL,
            secondaryColorArgb = 0xFF0D9488L,
            tertiaryColorArgb = 0xFF4F46E5L,
            animationSpeed = 1.15f
        ),
        compactModules = listOf(
            mod("aurora-c-clock", ModuleType.CLOCK, 0.06f, 0.08f, 0.88f, 0.15f, 0, ModuleConfig(use24HourClock = true)),
            mod("aurora-c-stats", ModuleType.SYSTEM_STATS, 0.06f, 0.25f, 0.88f, 0.16f, 1),
            mod("aurora-c-weather", ModuleType.WEATHER, 0.06f, 0.43f, 0.42f, 0.16f, 2),
            mod("aurora-c-battery", ModuleType.BATTERY_CARD, 0.52f, 0.43f, 0.42f, 0.16f, 3),
            mod("aurora-c-notif", ModuleType.NOTIFICATIONS, 0.06f, 0.61f, 0.88f, 0.20f, 4),
            mod("aurora-c-dock", ModuleType.QUICK_DOCK, 0.06f, 0.75f, 0.88f, 0.09f, 5, defaultDockConfig())
        ),
        expandedModules = listOf(
            mod("aurora-e-clock", ModuleType.CLOCK, 0.04f, 0.07f, 0.30f, 0.22f, 0, ModuleConfig(use24HourClock = true)),
            mod("aurora-e-stats", ModuleType.SYSTEM_STATS, 0.37f, 0.07f, 0.30f, 0.22f, 1),
            mod("aurora-e-battery", ModuleType.BATTERY_CARD, 0.70f, 0.07f, 0.26f, 0.22f, 2),
            mod("aurora-e-weather", ModuleType.WEATHER, 0.04f, 0.32f, 0.44f, 0.22f, 3),
            mod("aurora-e-media", ModuleType.MEDIA_PLAYER, 0.52f, 0.32f, 0.44f, 0.22f, 4),
            mod("aurora-e-notif", ModuleType.NOTIFICATIONS, 0.04f, 0.57f, 0.92f, 0.23f, 5),
            mod("aurora-e-dock", ModuleType.QUICK_DOCK, 0.16f, 0.75f, 0.68f, 0.09f, 6, defaultDockConfig())
        )
    )

    private fun minimalFrosted(nowEpochMs: Long): PresetConfig = PresetConfig(
        id = MINIMAL_FROSTED_ID,
        name = "Minimal Frosted",
        isBuiltIn = true,
        updatedAtEpochMs = nowEpochMs,
        theme = ThemeConfig(
            cardTintArgb = 0x26FFFFFFL,
            cardAlpha = 0.20f,
            blurRadiusDp = 30f,
            cornerRadiusDp = 32f,
            borderAlpha = 0.24f,
            accentArgb = 0xFFE2E8F0L,
            useDarkGlass = false
        ),
        background = BackgroundConfig(
            type = BackgroundType.MESH_GRADIENT,
            primaryColorArgb = 0xFF1E293BL,
            secondaryColorArgb = 0xFF475569L,
            tertiaryColorArgb = 0xFF334155L
        ),
        compactModules = listOf(
            mod("min-c-clock", ModuleType.CLOCK, 0.10f, 0.12f, 0.80f, 0.18f, 0),
            mod("min-c-weather", ModuleType.WEATHER, 0.10f, 0.34f, 0.80f, 0.15f, 1),
            mod("min-c-dock", ModuleType.QUICK_DOCK, 0.10f, 0.74f, 0.80f, 0.10f, 2, defaultDockConfig())
        ),
        expandedModules = listOf(
            mod("min-e-clock", ModuleType.CLOCK, 0.12f, 0.14f, 0.36f, 0.24f, 0),
            mod("min-e-weather", ModuleType.WEATHER, 0.52f, 0.14f, 0.36f, 0.24f, 1),
            mod("min-e-media", ModuleType.MEDIA_PLAYER, 0.20f, 0.46f, 0.60f, 0.20f, 2),
            mod("min-e-dock", ModuleType.QUICK_DOCK, 0.20f, 0.74f, 0.60f, 0.10f, 3, defaultDockConfig())
        )
    )

    private fun foldProBento(nowEpochMs: Long): PresetConfig = PresetConfig(
        id = FOLD_PRO_BENTO_ID,
        name = "Fold Pro Bento",
        isBuiltIn = true,
        updatedAtEpochMs = nowEpochMs,
        theme = ThemeConfig(
            cardTintArgb = 0x40101624L,
            cardAlpha = 0.30f,
            blurRadiusDp = 24f,
            cornerRadiusDp = 24f,
            borderAlpha = 0.32f,
            accentArgb = 0xFFA78BFAL
        ),
        background = BackgroundConfig(
            type = BackgroundType.AURORA_SHADER,
            primaryColorArgb = 0xFF090D1AL,
            secondaryColorArgb = 0xFF312E81L,
            tertiaryColorArgb = 0xFF1D4ED8L
        ),
        compactModules = listOf(
            mod("bento-c-clock", ModuleType.CLOCK, 0.05f, 0.07f, 0.56f, 0.15f, 0),
            mod("bento-c-date", ModuleType.CALENDAR_DATE, 0.64f, 0.07f, 0.31f, 0.15f, 1),
            mod("bento-c-weather", ModuleType.WEATHER, 0.05f, 0.24f, 0.43f, 0.16f, 2),
            mod("bento-c-stats", ModuleType.SYSTEM_STATS, 0.52f, 0.24f, 0.43f, 0.16f, 3),
            mod("bento-c-notif", ModuleType.NOTIFICATIONS, 0.05f, 0.42f, 0.90f, 0.20f, 4),
            mod("bento-c-folder", ModuleType.APP_FOLDER, 0.05f, 0.64f, 0.43f, 0.16f, 5, defaultFolderConfig()),
            mod("bento-c-web", ModuleType.WEB_SHORTCUTS, 0.52f, 0.64f, 0.43f, 0.16f, 6, defaultWebConfig()),
            mod("bento-c-dock", ModuleType.QUICK_DOCK, 0.05f, 0.75f, 0.90f, 0.09f, 7, defaultDockConfig())
        ),
        expandedModules = listOf(
            mod("bento-e-clock", ModuleType.CLOCK, 0.04f, 0.06f, 0.30f, 0.22f, 0),
            mod("bento-e-weather", ModuleType.WEATHER, 0.36f, 0.06f, 0.28f, 0.22f, 1),
            mod("bento-e-stats", ModuleType.SYSTEM_STATS, 0.66f, 0.06f, 0.30f, 0.22f, 2),
            mod("bento-e-notif", ModuleType.NOTIFICATIONS, 0.04f, 0.31f, 0.45f, 0.28f, 3),
            mod("bento-e-media", ModuleType.MEDIA_PLAYER, 0.51f, 0.31f, 0.45f, 0.16f, 4),
            mod("bento-e-folder", ModuleType.APP_FOLDER, 0.51f, 0.50f, 0.21f, 0.28f, 5, defaultFolderConfig()),
            mod("bento-e-web", ModuleType.WEB_SHORTCUTS, 0.75f, 0.50f, 0.21f, 0.28f, 6, defaultWebConfig()),
            mod("bento-e-battery", ModuleType.BATTERY_CARD, 0.04f, 0.62f, 0.45f, 0.16f, 7),
            mod("bento-e-dock", ModuleType.QUICK_DOCK, 0.14f, 0.75f, 0.72f, 0.10f, 8, defaultDockConfig())
        )
    )

    private fun mod(
        id: String,
        type: ModuleType,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        zIndex: Int,
        config: ModuleConfig = ModuleConfig()
    ): ModuleInstance = ModuleInstance(
        id = id,
        type = type,
        bounds = ModuleBounds(x, y, w, h).clamped(),
        zIndex = zIndex,
        config = config
    )

    private fun defaultDockConfig(): ModuleConfig = ModuleConfig(
        title = "Quick Dock",
        items = listOf(
            DockItem(
                id = "dock-search",
                label = "Search",
                iconKey = "search",
                itemType = DockItemType.UTILITY,
                utilityAction = UtilityAction.OPEN_GLOBAL_SEARCH
            ),
            DockItem(
                id = "dock-notes",
                label = "Notes",
                iconKey = "notes",
                itemType = DockItemType.UTILITY,
                utilityAction = UtilityAction.OPEN_NOTES
            ),
            DockItem(
                id = "dock-battery",
                label = "Battery",
                iconKey = "battery",
                itemType = DockItemType.UTILITY,
                utilityAction = UtilityAction.OPEN_BATTERY
            ),
            DockItem(
                id = "dock-camera",
                label = "Camera",
                iconKey = "camera",
                itemType = DockItemType.UTILITY,
                utilityAction = UtilityAction.CAMERA
            )
        )
    )

    private fun defaultFolderConfig(): ModuleConfig = ModuleConfig(
        folderName = "Workspace",
        items = listOf(
            DockItem(id = "folder-mail", label = "Mail", iconKey = "mail"),
            DockItem(id = "folder-notes", label = "Notes", iconKey = "notes"),
            DockItem(id = "folder-calendar", label = "Calendar", iconKey = "calendar"),
            DockItem(id = "folder-files", label = "Files", iconKey = "folder")
        )
    )

    private fun defaultWebConfig(): ModuleConfig = ModuleConfig(
        title = "Web Links",
        items = listOf(
            DockItem(id = "web-github", label = "GitHub", url = "https://github.com"),
            DockItem(id = "web-weather", label = "Open-Meteo", url = "https://open-meteo.com")
        )
    )
}
