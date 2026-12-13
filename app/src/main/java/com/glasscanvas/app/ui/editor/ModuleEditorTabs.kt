package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.LocationResolver
import com.glasscanvas.app.data.telemetry.MediaAppInfo
import com.glasscanvas.app.data.telemetry.WeatherRepository
import com.glasscanvas.app.domain.model.CardStyle
import com.glasscanvas.app.domain.model.FontFamilyChoice
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.StatsDisplayStyle
import com.glasscanvas.app.domain.model.TextAlignChoice
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.model.WeatherIconStyle
import java.util.Locale
import kotlin.math.roundToInt

private val CARD_ACCENTS = listOf(0xFF7DD3FCL, 0xFF34D399L, 0xFFA78BFAL, 0xFFF472B6L, 0xFFFBBF24L, 0xFFFFFFFFL)
private val TEXT_SWATCHES = listOf(0xFFF8FAFCL, 0xFFE2E8F0L, 0xB3E2E8F0L, 0xFF7DD3FCL, 0xFFFBBF24L, 0xFF0F172AL)

@Composable
internal fun ModuleContentTab(
    module: ModuleInstance,
    accentColor: Color,
    installedApps: List<InstalledAppEntry>,
    mediaApps: List<MediaAppInfo>,
    hiddenMediaPackages: Set<String>,
    onUpdatePinnedMedia: (List<String>) -> Unit,
    onUpdateHiddenMedia: (Set<String>) -> Unit,
    weatherRepository: WeatherRepository,
    locationResolver: LocationResolver,
    onMutate: ((ModuleInstance) -> ModuleInstance) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (module.type == ModuleType.APP_FOLDER) {
            OutlinedTextField(
                value = module.config.folderName,
                onValueChange = { name -> onMutate { it.copy(config = it.config.copy(folderName = name)) } },
                label = { Text("Folder Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (module.type in setOf(ModuleType.WEB_SHORTCUTS, ModuleType.QUICK_DOCK)) {
            OutlinedTextField(
                value = module.config.title,
                onValueChange = { title -> onMutate { it.copy(config = it.config.copy(title = title)) } },
                label = { Text("Card Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        ModuleToggleRow("Tap to Open Popup", module.config.popupEnabled) { v ->
            onMutate { it.copy(config = it.config.copy(popupEnabled = v)) }
        }

        when (module.type) {
            ModuleType.QUICK_DOCK, ModuleType.APP_FOLDER, ModuleType.WEB_SHORTCUTS -> {
                if (module.type == ModuleType.QUICK_DOCK) {
                    val sizeLabel = if (module.config.dockIconSizeDp <= 0f) "Auto (≤52dp)" else "${module.config.dockIconSizeDp.toInt()} dp"
                    Text("Icon Size: $sizeLabel", color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = if (module.config.dockIconSizeDp <= 0f) 28f else module.config.dockIconSizeDp,
                        onValueChange = { v ->
                            val next = if (v < 32f) 0f else v.roundToInt().toFloat()
                            onMutate { it.copy(config = it.config.copy(dockIconSizeDp = next)) }
                        },
                        valueRange = 28f..64f
                    )
                    DockGridOptionRow(
                        label = "Columns: ${if (module.config.dockColumns <= 0) "Auto" else module.config.dockColumns}",
                        selectedValue = module.config.dockColumns,
                        options = (0..8).toList(),
                        onSelect = { cols -> onMutate { it.copy(config = it.config.copy(dockColumns = cols)) } }
                    )
                    DockGridOptionRow(
                        label = "Rows: ${if (module.config.dockRows <= 0) "Auto" else module.config.dockRows}",
                        selectedValue = module.config.dockRows,
                        options = (0..6).toList(),
                        onSelect = { rows -> onMutate { it.copy(config = it.config.copy(dockRows = rows)) } }
                    )
                    ModuleToggleRow("Show Labels", module.config.showDockLabels) { v ->
                        onMutate { it.copy(config = it.config.copy(showDockLabels = v)) }
                    }
                }
                DockItemsEditorSection(
                    items = module.config.items,
                    installedApps = installedApps,
                    accentColor = accentColor,
                    onItemsChanged = { items -> onMutate { it.copy(config = it.config.copy(items = items)) } },
                    allowNestedFolders = module.type == ModuleType.QUICK_DOCK
                )
            }
            ModuleType.MEDIA_PLAYER -> {
                ModuleToggleRow("Album Art Background", module.config.useAlbumArtBackground) { checked ->
                    onMutate { it.copy(config = it.config.copy(useAlbumArtBackground = checked)) }
                }
                Text("Media Sources", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                MediaSourcesEditorSection(
                    visibleApps = mediaApps,
                    hiddenPackages = hiddenMediaPackages,
                    installedApps = installedApps,
                    accentColor = accentColor,
                    onUpdatePinned = onUpdatePinnedMedia,
                    onUpdateHidden = onUpdateHiddenMedia
                )
            }
            ModuleType.WEATHER -> {
                WeatherCityPickerSection(
                    currentCity = module.config.weatherCity,
                    weatherRepository = weatherRepository,
                    locationResolver = locationResolver,
                    accentColor = accentColor,
                    onLocationSelected = { city, lat, lon ->
                        onMutate { it.copy(config = it.config.copy(weatherCity = city, weatherLat = lat, weatherLon = lon)) }
                    }
                )
                Text("Icon Style", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                val activeStyle = module.config.resolvedWeatherIconStyle()
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    WeatherIconStyle.entries.forEach { style ->
                        ActionChip(
                            label = style.displayName,
                            selected = activeStyle == style,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onMutate {
                                    it.copy(
                                        config = it.config.copy(
                                            weatherIconStyle = style,
                                            showWeatherSymbol = style != WeatherIconStyle.NONE
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
                ModuleToggleRow("Use Fahrenheit (°F)", module.config.useFahrenheit) { v ->
                    onMutate { it.copy(config = it.config.copy(useFahrenheit = v)) }
                }
            }
            ModuleType.CLOCK -> {
                ModuleToggleRow("24-Hour Clock", module.config.use24HourClock) { v ->
                    onMutate { it.copy(config = it.config.copy(use24HourClock = v)) }
                }
                ModuleToggleRow("Show Seconds", module.config.showSeconds) { v ->
                    onMutate { it.copy(config = it.config.copy(showSeconds = v)) }
                }
            }
            ModuleType.SYSTEM_STATS, ModuleType.BATTERY_CARD -> {
                if (module.type == ModuleType.SYSTEM_STATS) {
                    Text("Display Style", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        StatsDisplayStyle.entries.forEach { style ->
                            ActionChip(
                                label = style.displayName,
                                selected = module.config.statsDisplayStyle == style,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onMutate { it.copy(config = it.config.copy(statsDisplayStyle = style)) }
                                }
                            )
                        }
                    }
                    ModuleToggleRow("Show Battery", module.config.showBattery) { v ->
                        onMutate { it.copy(config = it.config.copy(showBattery = v)) }
                    }
                }
                ModuleToggleRow("Show Wattage", module.config.showBatteryWattage) { v ->
                    onMutate { it.copy(config = it.config.copy(showBatteryWattage = v)) }
                }
                ModuleToggleRow("Show RAM", module.config.showRam) { v ->
                    onMutate { it.copy(config = it.config.copy(showRam = v)) }
                }
                ModuleToggleRow("Show Storage", module.config.showStorage) { v ->
                    onMutate { it.copy(config = it.config.copy(showStorage = v)) }
                }
                ModuleToggleRow("Show Thermal", module.config.showThermal) { v ->
                    onMutate { it.copy(config = it.config.copy(showThermal = v)) }
                }
            }
            ModuleType.GLOBAL_SEARCH -> {
                OutlinedTextField(
                    value = module.config.searchPlaceholder,
                    onValueChange = { text -> onMutate { it.copy(config = it.config.copy(searchPlaceholder = text)) } },
                    label = { Text("Placeholder Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ModuleType.NOTIFICATIONS -> {
                Text("Max Items: ${module.config.maxNotificationItems}", color = Color.White, fontSize = 12.sp)
                Slider(
                    value = module.config.maxNotificationItems.toFloat(),
                    onValueChange = { v ->
                        onMutate { it.copy(config = it.config.copy(maxNotificationItems = v.roundToInt().coerceIn(1, 12))) }
                    },
                    valueRange = 1f..12f,
                    steps = 10
                )
            }
            else -> Unit
        }
    }
}

@Composable
internal fun ModuleThemeTab(
    module: ModuleInstance,
    theme: ThemeConfig,
    onMutate: ((ModuleInstance) -> ModuleInstance) -> Unit,
    onShiftZOrder: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onApplyStyleToAll: () -> Unit,
    onResetToGlobal: () -> Unit
) {
    val ov = module.styleOverride
    val activeStyle = ov.customCardStyle ?: theme.cardStyle
    val activeAlpha = ov.customAlpha ?: theme.cardAlpha
    val activeCorner = ov.customCornerRadiusDp ?: theme.cornerRadiusDp
    val activeAccent = ov.customAccentArgb ?: theme.accentArgb
    val activeGlow = ov.customGlowEnabled ?: theme.glowEnabled

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Card Surface", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            CardStyle.entries.forEach { style ->
                ActionChip(style.name.substringBefore('_'), Modifier.weight(1f), selected = activeStyle == style) {
                    onMutate { it.copy(styleOverride = it.styleOverride.copy(customCardStyle = style)) }
                }
            }
        }
        Text("Card Opacity: ${(activeAlpha * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
        Slider(
            value = activeAlpha,
            onValueChange = { v -> onMutate { it.copy(styleOverride = it.styleOverride.copy(customAlpha = v)) } },
            valueRange = 0.05f..0.95f
        )
        Text("Corner Radius: ${activeCorner.toInt()} dp", color = Color.White, fontSize = 12.sp)
        Slider(
            value = activeCorner,
            onValueChange = { v -> onMutate { it.copy(styleOverride = it.styleOverride.copy(customCornerRadiusDp = v)) } },
            valueRange = 0f..40f
        )
        ColorHuePickerSection(
            label = "Card Accent",
            selectedArgb = activeAccent,
            onColorSelected = { argb -> onMutate { it.copy(styleOverride = it.styleOverride.copy(customAccentArgb = argb)) } },
            swatches = CARD_ACCENTS
        )
        ModuleToggleRow("Accent Rim Glow", activeGlow) { v ->
            onMutate { it.copy(styleOverride = it.styleOverride.copy(customGlowEnabled = v)) }
        }
        ModuleToggleRow("Show Card Border", ov.showBorder) { v ->
            onMutate { it.copy(styleOverride = it.styleOverride.copy(showBorder = v)) }
        }
        ModuleToggleRow("Hide on Lock Screen", module.hideOnLockScreen) { v ->
            onMutate { it.copy(hideOnLockScreen = v) }
        }
        Text("Layout Actions", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ActionChip("Forward", Modifier.weight(1f)) { onShiftZOrder(true) }
            ActionChip("Back", Modifier.weight(1f)) { onShiftZOrder(false) }
            ActionChip(if (module.locked) "Unlock" else "Lock", Modifier.weight(1f)) {
                onMutate { it.copy(locked = !it.locked) }
            }
            ActionChip("Copy", Modifier.weight(1f), onClick = onDuplicate)
            ActionChip("Delete", Modifier.weight(1f), tint = Color(0xFFF87171), onClick = onDelete)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onApplyStyleToAll, modifier = Modifier.weight(1f)) {
                Text("Apply Style to All", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = onResetToGlobal, modifier = Modifier.weight(1f)) {
                Text("Reset to Global", color = Color.White, fontSize = 11.sp)
            }
        }
    }
}

@Composable
internal fun ModuleTextTab(
    module: ModuleInstance,
    theme: ThemeConfig,
    onMutate: ((ModuleInstance) -> ModuleInstance) -> Unit,
    onApplyTextToAll: () -> Unit,
    onResetToGlobal: () -> Unit
) {
    val ov = module.styleOverride
    val activeFont = ov.customFontFamily ?: theme.fontFamily
    val activeScale = ov.customFontScale ?: theme.fontScale
    val activeAlign = ov.textAlign ?: theme.textAlign
    val activePrimary = ov.customTextPrimaryArgb ?: theme.textPrimaryArgb
    val activeSecondary = ov.customTextSecondaryArgb ?: theme.textSecondaryArgb

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = ov.customTitle.orEmpty(),
            onValueChange = { label ->
                onMutate { it.copy(styleOverride = it.styleOverride.copy(customTitle = label.ifBlank { null })) }
            },
            label = { Text("Custom Header Label") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("Font Family", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            FontFamilyChoice.entries.forEach { choice ->
                ActionChip(choice.displayName, Modifier.weight(1f), selected = activeFont == choice) {
                    onMutate { it.copy(styleOverride = it.styleOverride.copy(customFontFamily = choice)) }
                }
            }
        }
        Text("Text Scale: ${String.format(Locale.US, "%.2fx", activeScale)}", color = Color.White, fontSize = 12.sp)
        Slider(
            value = activeScale,
            onValueChange = { v -> onMutate { it.copy(styleOverride = it.styleOverride.copy(customFontScale = v)) } },
            valueRange = 0.75f..1.40f
        )
        Text("Text Alignment", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            TextAlignChoice.entries.forEach { align ->
                ActionChip(align.displayName, Modifier.weight(1f), selected = activeAlign == align) {
                    onMutate { it.copy(styleOverride = it.styleOverride.copy(textAlign = align)) }
                }
            }
        }
        Text("Primary Text Color", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        SwatchRow(TEXT_SWATCHES, activePrimary) { argb ->
            onMutate { it.copy(styleOverride = it.styleOverride.copy(customTextPrimaryArgb = argb)) }
        }
        Text("Secondary Text Color", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        SwatchRow(TEXT_SWATCHES, activeSecondary) { argb ->
            onMutate { it.copy(styleOverride = it.styleOverride.copy(customTextSecondaryArgb = argb)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onApplyTextToAll, modifier = Modifier.weight(1f)) {
                Text("Apply Text to All", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = onResetToGlobal, modifier = Modifier.weight(1f)) {
                Text("Reset to Global", color = Color.White, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun SwatchRow(swatches: List<Long>, selectedArgb: Long, onSelect: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        swatches.forEach { argb ->
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(Color(argb.toInt()), CircleShape)
                    .border(if (selectedArgb == argb) 2.5.dp else 1.dp, Color.White, CircleShape)
                    .clickable { onSelect(argb) }
            )
        }
    }
}

@Composable
private fun ActionChip(label: String, modifier: Modifier = Modifier, selected: Boolean = false, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp)
    ) { Text(text = label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun ModuleToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(text = label, color = Color.White, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DockGridOptionRow(
    label: String,
    selectedValue: Int,
    options: List<Int>,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text = label, color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            options.forEach { value ->
                ActionChip(
                    label = if (value == 0) "Auto" else value.toString(),
                    selected = selectedValue == value,
                    modifier = Modifier.padding(horizontal = 2.dp),
                    onClick = { onSelect(value) }
                )
            }
        }
    }
}
