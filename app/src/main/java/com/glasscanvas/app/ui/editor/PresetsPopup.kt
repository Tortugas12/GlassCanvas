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
    var homeGuardEnabled by remember {
        mutableStateOf(ApplyWallpaperHelper.isHomeGuardAccessibilityEnabled(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                homeGuardEnabled = ApplyWallpaperHelper.isHomeGuardAccessibilityEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    GlassPopupContainer(title = "Presets", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (homeGuardEnabled) Color(0x2E34D399) else Color(0x1AFFFFFF),
                        RoundedCornerShape(12.dp)
                    )
                    .border(
                        1.dp,
                        if (homeGuardEnabled) Color(0xFF34D399) else Color(0x33FFFFFF),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { ApplyWallpaperHelper.openAccessibilitySettings(context) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = if (homeGuardEnabled) "Home Screen Guard Active" else "Zoom Guard Active (Default)",
                    color = if (homeGuardEnabled) Color(0xFFA7F3D0) else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (homeGuardEnabled) {
                        "Blocks App Drawer & folder taps across all launchers. Tap to manage."
                    } else {
                        "Tap to enable optional Accessibility Home Guard if your launcher still lets App Drawer taps through."
                    },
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
