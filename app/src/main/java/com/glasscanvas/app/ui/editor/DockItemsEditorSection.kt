package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.QuickDockResolver
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.UtilityAction
import java.util.UUID

private enum class DockAddMode(val label: String) {
    APP("App"),
    SHORTCUT("Shortcut"),
    UTILITY("Utility"),
    FOLDER("Folder")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DockItemsEditorSection(
    items: List<DockItem>,
    installedApps: List<InstalledAppEntry>,
    accentColor: Color,
    onItemsChanged: (List<DockItem>) -> Unit,
    modifier: Modifier = Modifier,
    allowNestedFolders: Boolean = true
) {
    var addMode by remember { mutableStateOf(DockAddMode.APP) }
    var appQuery by remember { mutableStateOf("") }
    var shortcutLabel by remember { mutableStateOf("") }
    var shortcutUrl by remember { mutableStateOf("") }
    var folderLabel by remember { mutableStateOf("") }
    var expandedFolderId by remember { mutableStateOf<String?>(null) }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "Items (${items.size})",
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (items.isEmpty()) {
            Text(
                text = "No items yet — add an app, shortcut, or utility below.",
                color = Color(0x99FFFFFF),
                fontSize = 12.sp
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEachIndexed { index, item ->
                    val isFolder = item.itemType == DockItemType.FOLDER
                    val isExpanded = isFolder && expandedFolderId == item.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label.ifBlank { item.packageName ?: item.url.orEmpty() },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isFolder) "FOLDER (${item.folderItems.size})" else item.itemType.name,
                                    color = Color(0x99FFFFFF),
                                    fontSize = 10.sp
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isFolder && allowNestedFolders) {
                                    TextButton(
                                        onClick = { expandedFolderId = if (isExpanded) null else item.id }
                                    ) {
                                        Text(if (isExpanded) "Done" else "Edit", color = accentColor, fontSize = 11.sp)
                                    }
                                }
                                TextButton(
                                    enabled = index > 0,
                                    onClick = {
                                        val mutable = items.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index - 1, moved)
                                        onItemsChanged(mutable)
                                    }
                                ) { Text("↑", color = if (index > 0) Color.White else Color(0x44FFFFFF)) }
                                TextButton(
                                    enabled = index < items.lastIndex,
                                    onClick = {
                                        val mutable = items.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index + 1, moved)
                                        onItemsChanged(mutable)
                                    }
                                ) { Text("↓", color = if (index < items.lastIndex) Color.White else Color(0x44FFFFFF)) }
                                TextButton(
                                    onClick = {
                                        if (expandedFolderId == item.id) expandedFolderId = null
                                        onItemsChanged(items.filterIndexed { i, _ -> i != index })
                                    }
                                ) { Text("×", color = Color(0xFFFF8A80)) }
                            }
                        }

                        if (isExpanded && allowNestedFolders) {
                            DockItemsEditorSection(
                                items = item.folderItems,
                                installedApps = installedApps,
                                accentColor = accentColor,
                                onItemsChanged = { subItems ->
                                    onItemsChanged(
                                        items.map { if (it.id == item.id) it.copy(folderItems = subItems) else it }
                                    )
                                },
                                allowNestedFolders = false,
                                modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        val visibleModes = if (allowNestedFolders) DockAddMode.entries else DockAddMode.entries.filter { it != DockAddMode.FOLDER }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            visibleModes.forEach { mode ->
                FilterChip(
                    selected = addMode == mode,
                    onClick = { addMode = mode },
                    label = { Text(mode.label, fontSize = 12.sp) }
                )
            }
        }

        when (addMode) {
            DockAddMode.APP -> {
                OutlinedTextField(
                    value = appQuery,
                    onValueChange = { appQuery = it },
                    label = { Text("Search installed apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val filtered = remember(installedApps, appQuery) {
                    val q = appQuery.trim().lowercase()
                    if (q.isEmpty()) installedApps else installedApps.filter {
                        it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                ) {
                    items(filtered, key = { it.packageName }) { appEntry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x14FFFFFF), RoundedCornerShape(8.dp))
                                .clickable {
                                    onItemsChanged(
                                        items + DockItem(
                                            id = UUID.randomUUID().toString(),
                                            label = appEntry.label,
                                            packageName = appEntry.packageName,
                                            itemType = DockItemType.APP
                                        )
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = appEntry.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("+ Add", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            DockAddMode.SHORTCUT -> {
                OutlinedTextField(
                    value = shortcutLabel,
                    onValueChange = { shortcutLabel = it },
                    label = { Text("Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortcutUrl,
                    onValueChange = { shortcutUrl = it },
                    label = { Text("URL or intent:/deep-link URI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val normalized = QuickDockResolver.normalizeShortcutUri(shortcutUrl)
                Button(
                    enabled = normalized != null,
                    onClick = {
                        val uri = normalized ?: return@Button
                        val label = shortcutLabel.trim().ifBlank { QuickDockResolver.extractHostLabel(uri) }
                        onItemsChanged(
                            items + DockItem(
                                id = UUID.randomUUID().toString(),
                                label = label,
                                url = uri,
                                itemType = DockItemType.SHORTCUT
                            )
                        )
                        shortcutLabel = ""
                        shortcutUrl = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Shortcut")
                }
            }
            DockAddMode.UTILITY -> {
                val popups = remember { UtilityAction.entries.filter { it.isPopupLauncher } }
                val deviceUtils = remember { UtilityAction.entries.filter { !it.isPopupLauncher } }
                Text("Popups", color = Color(0xCCFFFFFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                UtilityChipGroup(popups) { action ->
                    onItemsChanged(
                        items + DockItem(
                            id = UUID.randomUUID().toString(),
                            label = action.displayName,
                            itemType = DockItemType.UTILITY,
                            utilityAction = action
                        )
                    )
                }
                Text("Device Utilities", color = Color(0xCCFFFFFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                UtilityChipGroup(deviceUtils) { action ->
                    onItemsChanged(
                        items + DockItem(
                            id = UUID.randomUUID().toString(),
                            label = action.displayName,
                            itemType = DockItemType.UTILITY,
                            utilityAction = action
                        )
                    )
                }
            }
            DockAddMode.FOLDER -> {
                OutlinedTextField(
                    value = folderLabel,
                    onValueChange = { folderLabel = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = folderLabel.isNotBlank(),
                    onClick = {
                        val newFolder = DockItem(
                            id = UUID.randomUUID().toString(),
                            label = folderLabel.trim(),
                            itemType = DockItemType.FOLDER,
                            folderItems = emptyList()
                        )
                        onItemsChanged(items + newFolder)
                        expandedFolderId = newFolder.id
                        folderLabel = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Folder")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UtilityChipGroup(
    actions: List<UtilityAction>,
    onSelect: (UtilityAction) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        actions.forEach { action ->
            FilterChip(
                selected = false,
                onClick = { onSelect(action) },
                label = { Text("+ ${action.displayName}", fontSize = 12.sp) }
            )
        }
    }
}
