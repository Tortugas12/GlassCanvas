package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glasscanvas.app.domain.model.PresetConfig

@Composable
fun PresetsPopup(
    presets: List<PresetConfig>,
    activePresetId: String,
    onSelectPreset: (String) -> Unit,
    onDuplicateCurrent: () -> Unit,
    onDeletePreset: (String) -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var homeGuardStatus by remember {
        mutableStateOf(ApplyWallpaperHelper.getHomeGuardStatus(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                homeGuardStatus = ApplyWallpaperHelper.getHomeGuardStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val bannerFillColor = when (homeGuardStatus) {
        HomeGuardStatus.ACTIVE -> Color(0x2E34D399)
        HomeGuardStatus.NEEDS_REENABLE -> Color(0x2EF59E0B)
        HomeGuardStatus.OFF -> Color(0x1AFFFFFF)
    }
    val bannerBorderColor = when (homeGuardStatus) {
        HomeGuardStatus.ACTIVE -> Color(0xFF34D399)
        HomeGuardStatus.NEEDS_REENABLE -> Color(0xFFF59E0B)
        HomeGuardStatus.OFF -> Color(0x33FFFFFF)
    }
    val bannerTitleColor = when (homeGuardStatus) {
        HomeGuardStatus.ACTIVE -> Color(0xFFA7F3D0)
        HomeGuardStatus.NEEDS_REENABLE -> Color(0xFFFDE68A)
        HomeGuardStatus.OFF -> Color.White
    }
    val bannerTitle = when (homeGuardStatus) {
        HomeGuardStatus.ACTIVE -> "Home Screen Guard Active"
        HomeGuardStatus.NEEDS_REENABLE -> "Home Guard Needs Re-enable"
        HomeGuardStatus.OFF -> "Zoom Guard Active (Default)"
    }
    val bannerSubtitle = when (homeGuardStatus) {
        HomeGuardStatus.ACTIVE ->
            "Blocks App Drawer, folders, Finder & overlays. Tap to manage."
        HomeGuardStatus.NEEDS_REENABLE ->
            "Android paused the service after an update. Tap to toggle it off and back on in Accessibility."
        HomeGuardStatus.OFF ->
            "Tap to enable optional Accessibility Home Guard to block One UI App Drawer & folder taps."
    }

    GlassPopupContainer(title = "Presets", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(bannerFillColor, RoundedCornerShape(12.dp))
                    .border(1.dp, bannerBorderColor, RoundedCornerShape(12.dp))
                    .clickable { ApplyWallpaperHelper.openAccessibilitySettings(context) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = bannerTitle,
                    color = bannerTitleColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = bannerSubtitle,
                    color = Color(0xCCFFFFFF),
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onDuplicateCurrent, modifier = Modifier.weight(1f)) {
                    Text(text = "Duplicate", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                    Text(text = "Import", color = Color.White, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                    Text(text = "Export", color = Color.White, fontSize = 12.sp)
                }
            }

            presets.forEach { preset ->
                val isActive = preset.id == activePresetId
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isActive) Color(0x3D7DD3FC) else Color(0x1FFFFFFF),
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            if (isActive) Color(0xFF7DD3FC) else Color(0x33FFFFFF),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectPreset(preset.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column {
                        Text(
                            text = preset.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = if (preset.isBuiltIn) "Built-in template" else "Custom preset",
                            color = Color(0xB3FFFFFF),
                            fontSize = 11.sp
                        )
                    }
                    if (!preset.isBuiltIn) {
                        TextButton(onClick = { onDeletePreset(preset.id) }) {
                            Text(text = "Delete", color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
