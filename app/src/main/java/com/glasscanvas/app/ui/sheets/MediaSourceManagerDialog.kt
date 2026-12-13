package com.glasscanvas.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.MediaAppInfo
import com.glasscanvas.app.ui.editor.MediaSourcesEditorSection

object MediaSourceManagerReducer {
    fun moveUp(currentOrder: List<String>, packageName: String): List<String> {
        val index = currentOrder.indexOf(packageName)
        if (index <= 0) return currentOrder
        return currentOrder.toMutableList().apply { add(index - 1, removeAt(index)) }
    }

    fun moveDown(currentOrder: List<String>, packageName: String): List<String> {
        val index = currentOrder.indexOf(packageName)
        if (index < 0 || index >= currentOrder.lastIndex) return currentOrder
        return currentOrder.toMutableList().apply { add(index + 1, removeAt(index)) }
    }
}

@Composable
fun MediaSourceManagerDialog(
    visibleApps: List<MediaAppInfo>,
    hiddenPackages: Set<String>,
    installedApps: List<InstalledAppEntry>,
    accentColor: Color,
    onUpdatePinned: (List<String>) -> Unit,
    onUpdateHidden: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .background(Color(0xF0121824), RoundedCornerShape(20.dp))
                .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Manage Media Sources", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) { Text("Done", color = accentColor, fontWeight = FontWeight.SemiBold) }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                MediaSourcesEditorSection(
                    visibleApps = visibleApps,
                    hiddenPackages = hiddenPackages,
                    installedApps = installedApps,
                    accentColor = accentColor,
                    onUpdatePinned = onUpdatePinned,
                    onUpdateHidden = onUpdateHidden
                )
            }
        }
    }
}
