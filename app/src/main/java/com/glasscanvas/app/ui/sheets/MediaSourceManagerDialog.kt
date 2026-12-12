package com.glasscanvas.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.MediaAppInfo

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
    var showAppPicker by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val currentOrder = remember(visibleApps) { visibleApps.map { it.packageName } }
    val visibleSet = remember(currentOrder) { currentOrder.toSet() }
    val installedByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }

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
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                if (visibleApps.isEmpty()) {
                    Text("No media apps visible. Add an app below.", color = Color(0xB3FFFFFF), fontSize = 13.sp)
                } else {
                    visibleApps.forEachIndexed { index, appInfo ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x1EFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = appInfo.displayName,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { onUpdatePinned(MediaSourceManagerReducer.moveUp(currentOrder, appInfo.packageName)) },
                                    enabled = index > 0
                                ) { Text("↑", color = if (index > 0) Color.White else Color(0x44FFFFFF)) }
                                TextButton(
                                    onClick = { onUpdatePinned(MediaSourceManagerReducer.moveDown(currentOrder, appInfo.packageName)) },
                                    enabled = index < visibleApps.lastIndex
                                ) { Text("↓", color = if (index < visibleApps.lastIndex) Color.White else Color(0x44FFFFFF)) }
                                TextButton(
                                    onClick = {
                                        onUpdateHidden(hiddenPackages + appInfo.packageName)
                                        onUpdatePinned(currentOrder - appInfo.packageName)
                                    }
                                ) { Text("×", color = Color(0xFFF87171), fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }

                if (hiddenPackages.isNotEmpty()) {
                    Text("Hidden", color = Color(0xB3FFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                    hiddenPackages.sorted().forEach { pkg ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x14FFFFFF), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = installedByPkg[pkg]?.label ?: pkg,
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onUpdateHidden(hiddenPackages - pkg) }) {
                                Text("Restore", color = accentColor, fontSize = 12.sp)
                            }
                        }
                    }
                }

                TextButton(onClick = { showAppPicker = !showAppPicker }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (showAppPicker) "Hide Installed Apps" else "+ Add Installed App",
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (showAppPicker) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter apps...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val query = searchQuery.trim().lowercase()
                    installedApps.filter { entry ->
                        entry.packageName !in visibleSet &&
                            (query.isBlank() || entry.label.lowercase().contains(query) || entry.packageName.lowercase().contains(query))
                    }.take(25).forEach { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x16FFFFFF), RoundedCornerShape(10.dp))
                                .clickable {
                                    onUpdateHidden(hiddenPackages - entry.packageName)
                                    onUpdatePinned((currentOrder + entry.packageName).distinct())
                                    showAppPicker = false
                                    searchQuery = ""
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = entry.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("Add", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
