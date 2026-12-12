package com.glasscanvas.app.domain.model

import com.glasscanvas.app.domain.layout.CanvasRect
import kotlinx.serialization.Serializable

@Serializable
enum class ModuleType {
    CLOCK,
    WEATHER,
    SYSTEM_STATS,
    NOTIFICATIONS,
    MEDIA_PLAYER,
    QUICK_DOCK,
    APP_FOLDER,
    WEB_SHORTCUTS,
    BATTERY_CARD,
    CALENDAR_DATE
}

@Serializable
data class ModuleBounds(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float
) {
    fun clamped(): ModuleBounds {
        val safeW = width.coerceIn(0.05f, 1f)
        val safeH = height.coerceIn(0.04f, 1f)
        val safeX = x.coerceIn(0f, (1f - safeW).coerceAtLeast(0f))
        val safeY = y.coerceIn(0f, (1f - safeH).coerceAtLeast(0f))
        return ModuleBounds(safeX, safeY, safeW, safeH)
    }

    fun toCanvasRect(canvasW: Float, canvasH: Float): CanvasRect = CanvasRect(
        x = x * canvasW,
        y = y * canvasH,
        width = width * canvasW,
        height = height * canvasH
    )

    companion object {
        fun fromCanvasRect(rect: CanvasRect, canvasW: Float, canvasH: Float): ModuleBounds {
            if (canvasW <= 0f || canvasH <= 0f) {
                return ModuleBounds(0f, 0f, 0.4f, 0.2f)
            }
            return ModuleBounds(
                x = rect.x / canvasW,
                y = rect.y / canvasH,
                width = rect.width / canvasW,
                height = rect.height / canvasH
            ).clamped()
        }
    }
}

@Serializable
enum class DockItemType {
    APP,
    SHORTCUT,
    UTILITY,
    FOLDER
}

@Serializable
enum class UtilityAction(
    val displayName: String,
    val isPopupLauncher: Boolean = false
) {
    FLASHLIGHT("Flashlight"),
    WIFI_PANEL("Wi-Fi & Internet"),
    BLUETOOTH_SETTINGS("Bluetooth"),
    VOLUME_PANEL("Volume & Sound"),
    SYSTEM_SETTINGS("Settings"),
    CAMERA("Camera"),
    GLASS_EDITOR("GlassCanvas Editor"),
    OPEN_MEDIA_HUB("Media Hub", isPopupLauncher = true),
    OPEN_WEATHER("Weather Forecast", isPopupLauncher = true),
    OPEN_NOTIFICATIONS("Notifications", isPopupLauncher = true),
    OPEN_SYSTEM_STATS("System Stats", isPopupLauncher = true),
    OPEN_CALENDAR("Month Calendar", isPopupLauncher = true),
    OPEN_NOTES("Pinned Notes", isPopupLauncher = true)
}

@Serializable
enum class FontFamilyChoice(val displayName: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono"),
    ROUNDED("Rounded")
}

@Serializable
enum class TextAlignChoice(val displayName: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

@Serializable
data class ModuleStyleOverride(
    val customCardStyle: CardStyle? = null,
    val customAlpha: Float? = null,
    val customCornerRadiusDp: Float? = null,
    val customTintArgb: Long? = null,
    val showBorder: Boolean = true,
    val customTitle: String? = null,
    val customAccentArgb: Long? = null,
    val customTextPrimaryArgb: Long? = null,
    val customTextSecondaryArgb: Long? = null,
    val customFontScale: Float? = null,
    val customFontFamily: FontFamilyChoice? = null,
    val textAlign: TextAlignChoice? = null,
    val customGlowEnabled: Boolean? = null
)

@Serializable
data class DockItem(
    val id: String,
    val label: String,
    val packageName: String? = null,
    val url: String? = null,
    val iconKey: String? = null,
    val itemType: DockItemType = DockItemType.APP,
    val utilityAction: UtilityAction? = null,
    val folderItems: List<DockItem> = emptyList()
)

@Serializable
data class ModuleConfig(
    val title: String = "",
    val use24HourClock: Boolean = false,
    val showSeconds: Boolean = false,
    val weatherCity: String = "",
    val weatherLat: Double? = null,
    val weatherLon: Double? = null,
    val useFahrenheit: Boolean = false,
    val maxNotificationItems: Int = 4,
    val folderName: String = "Apps",
    val items: List<DockItem> = emptyList(),
    val showBatteryWattage: Boolean = true,
    val showRam: Boolean = true,
    val showStorage: Boolean = true,
    val showThermal: Boolean = true,
    val dockIconSizeDp: Float = 0f,
    val showWeatherSymbol: Boolean = true
)

@Serializable
data class ModuleInstance(
    val id: String,
    val type: ModuleType,
    val bounds: ModuleBounds,
    val zIndex: Int = 0,
    val pageIndex: Int = 0,
    val locked: Boolean = false,
    val visible: Boolean = true,
    val hideOnLockScreen: Boolean = false,
    val styleOverride: ModuleStyleOverride = ModuleStyleOverride(),
    val config: ModuleConfig = ModuleConfig()
)
