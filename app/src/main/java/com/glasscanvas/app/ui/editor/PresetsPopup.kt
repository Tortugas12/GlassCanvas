package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    GlassPopupContainer(title = "Presets", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onDuplicateCurrent, modifier = Modifier.weight(1f)) {
                    Text(text = "Duplicate", fontSize = 12.sp, softWrap = false)
                }
                OutlinedButton(onClick = onImportJson, modifier = Modifier.weight(1f)) {
                    Text(text = "Import", color = Color.White, fontSize = 12.sp, softWrap = false)
                }
                OutlinedButton(onClick = onExportJson, modifier = Modifier.weight(1f)) {
                    Text(text = "Export", color = Color.White, fontSize = 12.sp, softWrap = false)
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
                    Column(modifier = Modifier.weight(1f)) {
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
                            Text(text = "Delete", color = Color(0xFFF87171), fontSize = 12.sp, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
