package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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

class FolderSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onStart() {
        super.onStart()
        ForegroundOverlayTracker.onOverlayStarted()
    }

    override fun onStop() {
        ForegroundOverlayTracker.onOverlayStopped()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val moduleId = intent.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID)
        val profileName = intent.getStringExtra(GlassWallpaperService.EXTRA_PROFILE)
        val dockItemId = intent.getStringExtra(GlassWallpaperService.EXTRA_DOCK_ITEM_ID)
        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val iconVersion by app.dockIconCache.versionFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val nestedFolder = remember(module, dockItemId) {
                if (!dockItemId.isNullOrBlank()) {
                    module?.config?.items?.firstOrNull { it.id == dockItemId }
                } else {
                    null
                }
            }
            val title = nestedFolder?.label?.takeIf { it.isNotBlank() }
                ?: FolderSheetResolver.resolveTitle(module)
            val items = nestedFolder?.folderItems ?: module?.config?.items.orEmpty()
            var isManaging by remember { mutableStateOf(false) }
            val installedApps = remember { app.quickDockResolver.listLaunchableApps() }
            val scope = rememberCoroutineScope()

            TranslucentSheetScaffold(
                title = title,
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = if (module != null) {
                    if (isManaging) "Done" else "Manage"
                } else null,
                onHeaderAction = if (module != null) {
                    { isManaging = !isManaging }
                } else null
            ) {
                if (isManaging && activePreset != null && module != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        DockItemsEditorSection(
                            items = items,
                            installedApps = installedApps,
                            accentColor = Color(theme.accentArgb.toInt()),
                            onItemsChanged = { updatedItems ->
                                val preset = activePreset ?: return@DockItemsEditorSection
                                val profile = runCatching { ScreenProfile.valueOf(profileName.orEmpty()) }
                                    .getOrDefault(ScreenProfile.COMPACT)
                                val updatedList = preset.modulesFor(profile).map { m ->
                                    if (m.id == module.id) {
                                        if (nestedFolder != null) {
                                            val updatedDock = m.config.items.map { d ->
                                                if (d.id == nestedFolder.id) d.copy(folderItems = updatedItems) else d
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
                        color = Color(0xB3FFFFFF),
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
                            val iconBitmap = remember(item.id, item.packageName, item.url, iconVersion) {
                                app.dockIconCache.getOrLoadIcon(item)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .background(Color(0x1FFFFFFF), RoundedCornerShape(14.dp))
                                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                                    .clickable { launchItem(item, moduleId, profileName) }
                                    .padding(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(theme.accentArgb.toInt()).copy(alpha = 0.35f), CircleShape)
                                ) {
                                    if (iconBitmap != null && !iconBitmap.isRecycled) {
                                        Image(
                                            bitmap = iconBitmap.asImageBitmap(),
                                            contentDescription = item.label.ifBlank { item.packageName ?: "App icon" },
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    } else if (item.itemType == DockItemType.UTILITY && item.utilityAction != null) {
                                        Text(
                                            text = utilitySymbol(item.utilityAction),
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else if (item.itemType == DockItemType.FOLDER) {
                                        Text(
                                            text = "⊞",
                                            color = Color.White,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Text(
                                            text = item.label.trim().take(2).uppercase(Locale.ROOT).ifBlank { "?" },
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = item.label.ifBlank { item.packageName ?: item.url.orEmpty() },
                                    color = Color.White,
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

    private fun utilitySymbol(action: UtilityAction): String = when (action) {
        UtilityAction.FLASHLIGHT -> "⚡"
        UtilityAction.WIFI_PANEL -> "◈"
        UtilityAction.BLUETOOTH_SETTINGS -> "ᛒ"
        UtilityAction.VOLUME_PANEL -> "♪"
        UtilityAction.SYSTEM_SETTINGS -> "⚙"
        UtilityAction.CAMERA -> "◉"
        UtilityAction.GLASS_EDITOR -> "✎"
        UtilityAction.OPEN_MEDIA_HUB -> "♫"
        UtilityAction.OPEN_WEATHER -> "☀"
        UtilityAction.OPEN_NOTIFICATIONS -> "🔔"
        UtilityAction.OPEN_SYSTEM_STATS -> "⚡"
        UtilityAction.OPEN_CALENDAR -> "📅"
        UtilityAction.OPEN_NOTES -> "📝"
    }

    private fun launchItem(item: DockItem, moduleId: String?, profileName: String?) {
        if (app.quickDockResolver.launchDockItem(
                context = this,
                item = item,
                utilityExecutor = app.dockUtilityExecutor,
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
