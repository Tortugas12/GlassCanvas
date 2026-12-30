package com.glasscanvas.app.ui.editor

import android.content.Intent
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.InstalledQsTileEntry
import com.glasscanvas.app.data.telemetry.QsTileScanner
import com.glasscanvas.app.data.telemetry.QuickDockResolver
import com.glasscanvas.app.data.telemetry.ShizukuBridge
import com.glasscanvas.app.data.telemetry.ShizukuStatus
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.UtilityAction
import com.glasscanvas.app.ui.sheets.sheetInk
import com.glasscanvas.app.ui.sheets.sheetTone
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private enum class DockAddMode(val label: String) {
    APP("App"),
    SHORTCUT("Shortcut"),
    UTILITY("Utility"),
    QS_TILE("QS Tiles"),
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
    var qsQuery by remember { mutableStateOf("") }
    var qsTiles by remember { mutableStateOf<List<InstalledQsTileEntry>>(emptyList()) }
    var qsLoaded by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as? GlassCanvasApp }
    val qsTileScanner = remember(context, app) { app?.qsTileScanner ?: QsTileScanner(context) }
    val shizukuBridge = remember(context, app) { app?.shizukuBridge ?: ShizukuBridge(context) }
    var shizukuStatus by remember(shizukuBridge) { mutableStateOf(shizukuBridge.status()) }

    DisposableEffect(shizukuBridge) {
        val listener = Shizuku.OnRequestPermissionResultListener { _, _ ->
            shizukuStatus = shizukuBridge.status()
        }
        runCatching { Shizuku.addRequestPermissionResultListener(listener) }
        onDispose {
            runCatching { Shizuku.removeRequestPermissionResultListener(listener) }
        }
    }

    LaunchedEffect(addMode) {
        shizukuStatus = shizukuBridge.status()
        if (addMode == DockAddMode.QS_TILE && !qsLoaded) {
            qsTiles = withContext(Dispatchers.IO) { qsTileScanner.listInstalledQsTiles() }
            qsLoaded = true
        }
    }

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
                color = sheetInk(0x99 / 255f),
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
                            .background(sheetInk(0x18 / 255f), RoundedCornerShape(10.dp))
                            .border(1.dp, sheetInk(0x28 / 255f), RoundedCornerShape(10.dp))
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
                                    color = sheetInk(),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isFolder) "FOLDER (${item.folderItems.size})" else item.itemType.name,
                                    color = sheetInk(0x99 / 255f),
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
                                ) { Text("↑", color = if (index > 0) sheetInk() else sheetInk(0x44 / 255f)) }
                                TextButton(
                                    enabled = index < items.lastIndex,
                                    onClick = {
                                        val mutable = items.toMutableList()
                                        val moved = mutable.removeAt(index)
                                        mutable.add(index + 1, moved)
                                        onItemsChanged(mutable)
                                    }
                                ) { Text("↓", color = if (index < items.lastIndex) sheetInk() else sheetInk(0x44 / 255f)) }
                                TextButton(
                                    onClick = {
                                        if (expandedFolderId == item.id) expandedFolderId = null
                                        onItemsChanged(items.filterIndexed { i, _ -> i != index })
                                    }
                                ) { Text("×", color = sheetTone(Color(0xFFFF8A80))) }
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
                                .heightIn(min = 48.dp)
                                .background(sheetInk(0x14 / 255f), RoundedCornerShape(8.dp))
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
                                color = sheetInk(),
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
                ShizukuStatusBanner(
                    status = shizukuStatus,
                    shizukuBridge = shizukuBridge,
                    onRefreshStatus = { shizukuStatus = shizukuBridge.status() }
                )
                val popups = remember { UtilityAction.entries.filter { it.isPopupLauncher } }
                val deviceUtils = remember { UtilityAction.entries.filter { !it.isPopupLauncher } }
                Text("Popup Launchers", color = sheetInk(0xCC / 255f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                Text("Device Toggles", color = sheetInk(0xCC / 255f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
            DockAddMode.QS_TILE -> {
                ShizukuStatusBanner(
                    status = shizukuStatus,
                    shizukuBridge = shizukuBridge,
                    onRefreshStatus = { shizukuStatus = shizukuBridge.status() }
                )
                OutlinedTextField(
                    value = qsQuery,
                    onValueChange = { qsQuery = it },
                    label = { Text("Filter QS tiles or packages") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val filteredTiles = remember(qsTiles, qsQuery) {
                    val q = qsQuery.trim().lowercase()
                    if (q.isEmpty()) qsTiles else qsTiles.filter {
                        it.label.lowercase().contains(q) ||
                            it.packageName.lowercase().contains(q) ||
                            it.componentName.lowercase().contains(q)
                    }
                }
                if (!qsLoaded) {
                    Text("Scanning Quick Settings tiles...", color = sheetInk(0x99 / 255f), fontSize = 12.sp)
                } else if (filteredTiles.isEmpty()) {
                    Text("No matching Quick Settings tiles found.", color = sheetInk(0x99 / 255f), fontSize = 12.sp)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        items(filteredTiles, key = { it.componentName }) { tile ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .background(sheetInk(0x14 / 255f), RoundedCornerShape(8.dp))
                                    .clickable {
                                        onItemsChanged(
                                            items + DockItem(
                                                id = UUID.randomUUID().toString(),
                                                label = tile.label,
                                                packageName = tile.packageName,
                                                qsComponentName = tile.componentName,
                                                itemType = DockItemType.QS_TILE
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                QsTilePreviewIcon(
                                    componentName = tile.componentName,
                                    qsTileScanner = qsTileScanner
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tile.label,
                                        color = sheetInk(),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tile.packageName,
                                        color = sheetInk(0x88 / 255f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text("+ Add", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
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

@Composable
private fun ShizukuStatusBanner(
    status: ShizukuStatus,
    shizukuBridge: ShizukuBridge,
    onRefreshStatus: () -> Unit
) {
    val context = LocalContext.current
    val (text, textColor, borderColor, bgColor) = when (status) {
        ShizukuStatus.READY -> BannerStyle(
            text = "Shizuku Ready — 1-tap toggles & QS tiles active",
            textColor = sheetTone(Color(0xFF6EE7B7)),
            borderColor = Color(0x5534D399),
            bgColor = Color(0x1E10B981)
        )
        ShizukuStatus.PERMISSION_NEEDED -> BannerStyle(
            text = "Tap to Grant Shizuku Permission",
            textColor = sheetTone(Color(0xFFFDE68A)),
            borderColor = Color(0x66FBBF24),
            bgColor = Color(0x22F59E0B)
        )
        ShizukuStatus.NOT_RUNNING -> BannerStyle(
            text = "Shizuku installed — tap to open & start service",
            textColor = sheetTone(Color(0xFFBAE6FD)),
            borderColor = Color(0x557DD3FC),
            bgColor = Color(0x1A38BDF8)
        )
        ShizukuStatus.NOT_INSTALLED -> BannerStyle(
            text = "Optional: Install Shizuku for 1-tap toggles",
            textColor = sheetInk(0xCC / 255f),
            borderColor = sheetInk(0x33 / 255f),
            bgColor = sheetInk(0x14 / 255f)
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable {
                when (status) {
                    ShizukuStatus.PERMISSION_NEEDED -> {
                        shizukuBridge.requestPermission()
                        onRefreshStatus()
                    }
                    ShizukuStatus.NOT_RUNNING -> {
                        val launchIntent = context.packageManager
                            .getLaunchIntentForPackage(ShizukuBridge.SHIZUKU_MANAGER_PACKAGE)
                        if (launchIntent != null) {
                            runCatching { context.startActivity(launchIntent) }
                        }
                        onRefreshStatus()
                    }
                    ShizukuStatus.NOT_INSTALLED -> {
                        val storeIntent = Intent(
                            Intent.ACTION_VIEW,
                            "https://shizuku.rikka.app/".toUri()
                        )
                        runCatching { context.startActivity(storeIntent) }
                    }
                    ShizukuStatus.READY -> onRefreshStatus()
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

private data class BannerStyle(
    val text: String,
    val textColor: Color,
    val borderColor: Color,
    val bgColor: Color
)

@Composable
private fun QsTilePreviewIcon(
    componentName: String,
    qsTileScanner: QsTileScanner
) {
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, componentName) {
        value = withContext(Dispatchers.IO) {
            qsTileScanner.loadTileIcon(componentName)
                ?.toBitmap(width = 48, height = 48)
                ?.asImageBitmap()
        }
    }
    val bmp = iconBitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            colorFilter = ColorFilter.tint(sheetInk()),
            modifier = Modifier.size(20.dp)
        )
    }
}
