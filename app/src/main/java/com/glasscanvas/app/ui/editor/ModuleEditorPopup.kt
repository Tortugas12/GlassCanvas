package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ThemeConfig

private enum class CardDesignTab(val label: String) {
    CONTENT("Content"),
    THEME("Theme"),
    TEXT("Text")
}

@Composable
fun ModuleEditorPopup(
    module: ModuleInstance,
    theme: ThemeConfig,
    installedApps: List<InstalledAppEntry>,
    mediaApps: List<MediaAppInfo>,
    hiddenMediaPackages: Set<String>,
    onUpdatePinnedMedia: (List<String>) -> Unit,
    onUpdateHiddenMedia: (Set<String>) -> Unit,
    weatherRepository: WeatherRepository,
    locationResolver: LocationResolver,
    onMutate: ((ModuleInstance) -> ModuleInstance) -> Unit,
    onShiftZOrder: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onApplyStyleToAll: () -> Unit,
    onApplyTextToAll: () -> Unit,
    onResetToGlobal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(module.id) { mutableStateOf(CardDesignTab.CONTENT) }
    val accentColor = Color((module.styleOverride.customAccentArgb ?: theme.accentArgb).toInt())

    GlassPopupContainer(
        title = module.type.name.replace('_', ' '),
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CardDesignTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) accentColor.copy(alpha = 0.25f) else Color(0x18FFFFFF),
                                RoundedCornerShape(10.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) accentColor else Color(0x33FFFFFF),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedTab = tab }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) accentColor else Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            when (selectedTab) {
                CardDesignTab.CONTENT -> ModuleContentTab(
                    module = module,
                    accentColor = accentColor,
                    installedApps = installedApps,
                    mediaApps = mediaApps,
                    hiddenMediaPackages = hiddenMediaPackages,
                    onUpdatePinnedMedia = onUpdatePinnedMedia,
                    onUpdateHiddenMedia = onUpdateHiddenMedia,
                    weatherRepository = weatherRepository,
                    locationResolver = locationResolver,
                    onMutate = onMutate
                )
                CardDesignTab.THEME -> ModuleThemeTab(
                    module = module,
                    theme = theme,
                    onMutate = onMutate,
                    onShiftZOrder = onShiftZOrder,
                    onDuplicate = onDuplicate,
                    onDelete = onDelete,
                    onApplyStyleToAll = onApplyStyleToAll,
                    onResetToGlobal = onResetToGlobal
                )
                CardDesignTab.TEXT -> ModuleTextTab(
                    module = module,
                    theme = theme,
                    onMutate = onMutate,
                    onApplyTextToAll = onApplyTextToAll,
                    onResetToGlobal = onResetToGlobal
                )
            }
        }
    }
}
