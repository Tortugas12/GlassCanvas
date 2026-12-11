package com.glasscanvas.app.ui.sheets

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.QuickDockResolver
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.Locale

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val moduleId = intent.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID)
        val profileName = intent.getStringExtra(GlassWallpaperService.EXTRA_PROFILE)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val theme = activePreset?.theme ?: ThemeConfig()
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val title = FolderSheetResolver.resolveTitle(module)
            val items = module?.config?.items.orEmpty()

            TranslucentSheetScaffold(
                title = title,
                theme = theme,
                onDismiss = { finish() }
            ) {
                if (items.isEmpty()) {
                    Text(
                        text = "No apps or links configured in this folder yet.",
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
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .background(Color(0x1FFFFFFF), RoundedCornerShape(14.dp))
                                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                                    .clickable { launchItem(item) }
                                    .padding(10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color(theme.accentArgb.toInt()).copy(alpha = 0.35f), CircleShape)
                                ) {
                                    Text(
                                        text = item.label.trim().take(2).uppercase(Locale.ROOT).ifBlank { "?" },
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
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

    private fun launchItem(item: DockItem) {
        val pkg = item.packageName?.takeIf { it.isNotBlank() }
        if (pkg != null) {
            app.quickDockResolver.buildLaunchIntent(pkg)?.let { intent ->
                if (BalLaunchHelper.startActivitySafely(this, intent)) finish()
            }
            return
        }
        val url = item.url?.let { QuickDockResolver.normalizeWebUrl(it) } ?: return
        val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        if (BalLaunchHelper.startActivitySafely(this, intent)) finish()
    }
}
