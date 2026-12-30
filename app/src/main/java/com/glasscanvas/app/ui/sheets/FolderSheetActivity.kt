package com.glasscanvas.app.ui.sheets

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.model.UtilityAction
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.ui.editor.DockItemsEditorSection
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object FolderSheetResolver {
    fun resolveFolderModule(
        preset: PresetConfig?,
        moduleId: String?,
        profileName: String?
    ): ModuleInstance? {
        if (preset == null || moduleId.isNullOrBlank()) return null
        val profile = runCatching { ScreenProfile.valueOf(profileName.orEmpty()) }
            .getOrDefault(ScreenProfile.COMPACT)
        return preset.modulesFor(profile).firstOrNull { it.id == moduleId }
            ?: preset.compactModules.firstOrNull { it.id == moduleId }
            ?: preset.expandedModules.firstOrNull { it.id == moduleId }
    }

    fun resolveTitle(module: ModuleInstance?): String {
        if (module == null) return "Folder"
        return when (module.type) {
            ModuleType.QUICK_DOCK -> module.config.title.ifBlank { "Quick Dock" }
            ModuleType.WEB_SHORTCUTS -> module.config.title.ifBlank { "Web Shortcuts" }
            ModuleType.APP_FOLDER -> module.config.folderName.ifBlank {
                module.config.title.ifBlank { "Folder" }
            }
            else -> module.config.title.ifBlank {
                module.config.folderName.ifBlank { "Folder" }
            }
        }
    }
}

private data class FolderLaunchParams(
    val moduleId: String? = null,
    val profileName: String? = null,
    val dockItemId: String? = null,
    val overflowStartIndex: Int = -1,
    val originX: Float = 0.5f,
    val originY: Float = 0.5f
)

class FolderSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }
    private var launchParams by mutableStateOf(FolderLaunchParams())

    private fun extractLaunchParams(source: Intent): FolderLaunchParams = FolderLaunchParams(
        moduleId = source.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID),
        profileName = source.getStringExtra(GlassWallpaperService.EXTRA_PROFILE),
        dockItemId = source.getStringExtra(GlassWallpaperService.EXTRA_DOCK_ITEM_ID),
        overflowStartIndex = source.getIntExtra(GlassWallpaperService.EXTRA_OVERFLOW_START_INDEX, -1),
        originX = source.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f),
        originY = source.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchParams = extractLaunchParams(intent)
    }

    override fun onStart() {
        super.onStart()
        app.telemetryHub.start()
    }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        launchParams = extractLaunchParams(intent)

        setContent {
            val params = launchParams
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val telemetry by app.telemetryHub.snapshotFlow.collectAsState()
            val iconVersion by app.dockIconCache.versionFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val module = FolderSheetResolver.resolveFolderModule(activePreset, params.moduleId, params.profileName)
            val rootFolder = remember(module, params.dockItemId) {
                if (!params.dockItemId.isNullOrBlank()) {
                    module?.config?.items?.firstOrNull { it.id == params.dockItemId }
                } else {
                    null
                }
            }
            val folderStack = remember(params.moduleId, params.dockItemId, params.overflowStartIndex) {
                mutableStateListOf<String>()
            }
            var activeFolder: DockItem? = rootFolder
            var rawItems: List<DockItem> = rootFolder?.folderItems ?: module?.config?.items.orEmpty()
            for (folderId in folderStack) {
                val next = rawItems.firstOrNull { it.id == folderId && it.itemType == DockItemType.FOLDER }
                if (next != null) {
                    activeFolder = next
                    rawItems = next.folderItems
                } else {
                    break
                }
            }
            val isInNestedFolder = folderStack.isNotEmpty()
            val isOverflow = !isInNestedFolder && params.overflowStartIndex >= 0 && rootFolder == null
            val items = if (isOverflow) {
                rawItems.drop(params.overflowStartIndex.coerceAtMost(rawItems.size))
            } else {
                rawItems
            }
            val baseTitle = activeFolder?.label?.takeIf { it.isNotBlank() }
                ?: FolderSheetResolver.resolveTitle(module)
            val title = if (isOverflow) "$baseTitle • More" else baseTitle
            var isManaging by remember { mutableStateOf(false) }
            val installedApps = remember { app.quickDockResolver.listLaunchableApps() }
            val scope = rememberCoroutineScope()

            TranslucentSheetScaffold(
                title = title,
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = params.originX,
                originYFraction = params.originY,
                headerActionLabel = when {
                    isInNestedFolder -> "← Back"
                    module != null && !isOverflow -> if (isManaging) "Done" else "Manage"
                    else -> null
                },
                onHeaderAction = when {
                    isInNestedFolder -> {
                        {
                            isManaging = false
                            if (folderStack.isNotEmpty()) {
                                folderStack.removeAt(folderStack.lastIndex)
                            }
                        }
                    }
                    module != null && !isOverflow -> {
                        { isManaging = !isManaging }
                    }
                    else -> null
                }
            ) {
                BackHandler(enabled = isInNestedFolder) {
                    isManaging = false
                    if (folderStack.isNotEmpty()) {
                        folderStack.removeAt(folderStack.lastIndex)
                    }
                }
                if (isManaging && activePreset != null && module != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        DockItemsEditorSection(
                            items = rawItems,
                            installedApps = installedApps,
                            accentColor = accentColor,
                            onItemsChanged = { updatedItems ->
                                val preset = activePreset ?: return@DockItemsEditorSection
                                val profile = runCatching { ScreenProfile.valueOf(params.profileName.orEmpty()) }
                                    .getOrDefault(ScreenProfile.COMPACT)
                                val updatedList = preset.modulesFor(profile).map { m ->
                                    if (m.id == module.id) {
                                        if (rootFolder != null) {
                                            val updatedDock = m.config.items.map { d ->
                                                if (d.id == rootFolder.id) d.copy(folderItems = updatedItems) else d
                                            }
                                            m.copy(config = m.config.copy(items = updatedDock))
                                        } else {
                                            m.copy(config = m.config.copy(items = updatedItems))
                                        }
                                    } else {
                                        m
                                    }
                                }
                                val updatedPreset = preset
                                    .withModules(profile, updatedList)
                                    .copy(updatedAtEpochMs = System.currentTimeMillis())
                                scope.launch(Dispatchers.IO) {
                                    app.presetRepository.savePreset(updatedPreset)
                                }
                            }
                        )
                    }
                } else if (items.isEmpty()) {
                    Text(
                        text = "No items yet — tap Manage to add apps, shortcuts, or utilities.",
                        color = sheetInk(0xB3 / 255f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(items, key = { it.id }) { item ->
                            val iconBitmap = remember(item.id, item.packageName, item.url, item.qsComponentName, iconVersion) {
                                app.dockIconCache.getOrLoadIcon(item)
                            }
                            val isUtilityActive = item.itemType == DockItemType.UTILITY &&
                                item.utilityAction != null &&
                                telemetry.toggleState.isUtilityActive(item.utilityAction)
                            val isQsActive = item.itemType == DockItemType.QS_TILE &&
                                telemetry.toggleState.isQsTileActive(item)
                            val isTileActive = isUtilityActive || isQsActive
                            val isPopup = item.itemType == DockItemType.UTILITY &&
                                item.utilityAction?.isPopupLauncher == true

                            val pillBg = when {
                                isPopup -> accentColor.copy(alpha = 0.28f)
                                item.itemType == DockItemType.UTILITY || item.itemType == DockItemType.QS_TILE -> {
                                    if (isTileActive) accentColor.copy(alpha = 0.90f) else Color(0x80262A34)
                                }
                                else -> accentColor.copy(alpha = 0.35f)
                            }
                            val pillBorderColor = when {
                                isPopup -> accentColor.copy(alpha = 0.85f)
                                (item.itemType == DockItemType.UTILITY || item.itemType == DockItemType.QS_TILE) && !isTileActive ->
                                    sheetInk(0x38 / 255f)
                                else -> Color.Transparent
                            }
                            val glyphTint = when {
                                isPopup -> sheetInk()
                                isTileActive -> if (accentColor.luminance() > 0.62f) Color(0xFF10131A) else Color.White
                                item.itemType == DockItemType.UTILITY || item.itemType == DockItemType.QS_TILE ->
                                    if (LocalSheetColors.current.isDark) Color(0xDCEBF0FA) else sheetInk()
                                else -> sheetInk()
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .background(sheetInk(0x1F / 255f), RoundedCornerShape(14.dp))
                                    .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (item.itemType == DockItemType.FOLDER) {
                                            isManaging = false
                                            folderStack.add(item.id)
                                        } else {
                                            launchItem(
                                                item = item,
                                                moduleId = params.moduleId,
                                                profileName = params.profileName,
                                                vpnActive = telemetry.toggleState.vpnActive
                                            )
                                        }
                                    }
                                    .padding(10.dp)
                            ) {
                                val notifBadgeText = if (
                                    item.itemType == DockItemType.UTILITY &&
                                    item.utilityAction == UtilityAction.OPEN_NOTIFICATIONS
                                ) {
                                    com.glasscanvas.app.engine.UtilityIconRenderer.formatBadgeCount(
                                        telemetry.notifications.sumOf { it.count }
                                    )
                                } else {
                                    null
                                }
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(pillBg, CircleShape)
                                            .then(
                                                if (pillBorderColor != Color.Transparent) {
                                                    Modifier.border(1.dp, pillBorderColor, CircleShape)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    ) {
                                        if (item.itemType == DockItemType.QS_TILE) {
                                            if (iconBitmap != null && !iconBitmap.isRecycled) {
                                                Image(
                                                    bitmap = iconBitmap.asImageBitmap(),
                                                    contentDescription = item.label.ifBlank { "Quick Tile" },
                                                    colorFilter = ColorFilter.tint(glyphTint),
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = item.label.trim().take(2).uppercase(Locale.ROOT).ifBlank { "QS" },
                                                    color = glyphTint,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        } else if (iconBitmap != null && !iconBitmap.isRecycled) {
                                            Image(
                                                bitmap = iconBitmap.asImageBitmap(),
                                                contentDescription = item.label.ifBlank { item.packageName ?: "App icon" },
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                        } else if (item.itemType == DockItemType.UTILITY && item.utilityAction != null) {
                                            Icon(
                                                imageVector = utilityIcon(item.utilityAction),
                                                contentDescription = item.utilityAction.displayName,
                                                tint = glyphTint,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else if (item.itemType == DockItemType.FOLDER) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = item.label,
                                                tint = sheetInk(),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        } else {
                                            Text(
                                                text = item.label.trim().take(2).uppercase(Locale.ROOT).ifBlank { "?" },
                                                color = sheetInk(),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    if (notifBadgeText != null) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .background(Color(0xFFEF4444), RoundedCornerShape(999.dp))
                                                .border(1.dp, Color(0xCC0D111A), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = notifBadgeText,
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.label.ifBlank { item.packageName ?: item.url.orEmpty() },
                                    color = sheetInk(),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun utilityIcon(action: UtilityAction): ImageVector = when (action) {
        UtilityAction.FLASHLIGHT -> Icons.Rounded.FlashlightOn
        UtilityAction.WIFI_PANEL -> Icons.Rounded.Wifi
        UtilityAction.BLUETOOTH_SETTINGS -> Icons.Rounded.Bluetooth
        UtilityAction.VOLUME_PANEL -> Icons.AutoMirrored.Rounded.VolumeUp
        UtilityAction.SYSTEM_SETTINGS -> Icons.Rounded.Settings
        UtilityAction.CAMERA -> Icons.Rounded.CameraAlt
        UtilityAction.GLASS_EDITOR -> Icons.Rounded.Edit
        UtilityAction.OPEN_MEDIA_HUB -> Icons.Rounded.MusicNote
        UtilityAction.OPEN_WEATHER -> Icons.Rounded.WbSunny
        UtilityAction.OPEN_NOTIFICATIONS -> Icons.Rounded.Notifications
        UtilityAction.OPEN_SYSTEM_STATS -> Icons.Rounded.Speed
        UtilityAction.OPEN_CALENDAR -> Icons.Rounded.CalendarMonth
        UtilityAction.OPEN_NOTES -> Icons.AutoMirrored.Rounded.StickyNote2
        UtilityAction.DND_TOGGLE -> Icons.Rounded.DoNotDisturbOn
        UtilityAction.LOCATION_SETTINGS -> Icons.Rounded.LocationOn
        UtilityAction.AUTO_ROTATE -> Icons.Rounded.ScreenRotation
        UtilityAction.POWER_SAVER -> Icons.Rounded.BatterySaver
        UtilityAction.AIRPLANE_MODE -> Icons.Rounded.AirplanemodeActive
        UtilityAction.VPN_SETTINGS -> Icons.Rounded.VpnKey
        UtilityAction.OPEN_BATTERY -> Icons.Rounded.BatteryChargingFull
        UtilityAction.OPEN_GLOBAL_SEARCH -> Icons.Rounded.Search
        UtilityAction.OPEN_ALARMS -> Icons.Rounded.Alarm
    }

    private fun launchItem(item: DockItem, moduleId: String?, profileName: String?, vpnActive: Boolean) {
        if (item.itemType == DockItemType.FOLDER) return
        if (app.quickDockResolver.launchDockItem(
                context = this,
                item = item,
                utilityExecutor = app.dockUtilityExecutor,
                shizukuBridge = app.shizukuBridge,
                vpnActive = vpnActive,
                moduleId = moduleId,
                profileName = profileName,
                originX = 0.5f,
                originY = 0.5f
            )
        ) {
            if (item.itemType != DockItemType.UTILITY || item.utilityAction != UtilityAction.FLASHLIGHT) {
                finish()
            }
        }
    }
}
