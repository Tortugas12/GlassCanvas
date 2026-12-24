package com.glasscanvas.app.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.GlobalSearchResults
import com.glasscanvas.app.data.telemetry.InstalledAppEntry
import com.glasscanvas.app.data.telemetry.SearchFileResult
import com.glasscanvas.app.domain.model.DockItem
import com.glasscanvas.app.domain.model.DockItemType
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SearchFilterTab(val label: String) {
    ALL("All"),
    APPS("Apps"),
    FILES("Files"),
    WEB("Web")
}

class SearchSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val moduleId = intent.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID)
        val profileName = intent.getStringExtra(GlassWallpaperService.EXTRA_PROFILE)
        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val recentQueries by app.globalSearchEngine.recentQueriesFlow.collectAsState(initial = emptyList())
            val iconVersion by app.dockIconCache.versionFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = Color(theme.accentArgb.toInt())
            val module = FolderSheetResolver.resolveFolderModule(activePreset, moduleId, profileName)
            val placeholder = module?.config?.searchPlaceholder
                ?.takeIf { it.isNotBlank() }
                ?: "Search apps, files, or Chrome..."

            var query by rememberSaveable { mutableStateOf("") }
            var selectedTabName by rememberSaveable { mutableStateOf(SearchFilterTab.ALL.name) }
            val selectedTab = remember(selectedTabName) {
                runCatching { SearchFilterTab.valueOf(selectedTabName) }.getOrDefault(SearchFilterTab.ALL)
            }
            var results by remember { mutableStateOf(GlobalSearchResults()) }
            var bannerDismissed by rememberSaveable { mutableStateOf(false) }

            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                delay(120)
                runCatching {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            }

            LaunchedEffect(query) {
                if (query.isBlank()) {
                    results = GlobalSearchResults()
                } else {
                    delay(75)
                    results = app.globalSearchEngine.search(query)
                }
            }

            val runWebSearch: (String) -> Unit = { q ->
                val trimmed = q.trim()
                if (trimmed.isNotEmpty()) {
                    scope.launch { app.globalSearchEngine.recordQuery(trimmed) }
                    if (app.globalSearchEngine.launchWebSearchOrUrl(trimmed)) {
                        finishWithoutWindowTransition()
                    }
                }
            }

            TranslucentSheetScaffold(
                title = "Global Search",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = if (query.isNotBlank()) "Clear" else null,
                onHeaderAction = if (query.isNotBlank()) {
                    { query = "" }
                } else null
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = placeholder,
                                color = Color(0x88FFFFFF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = accentColor
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear query",
                                        tint = Color(0xCCFFFFFF)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runWebSearch(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = Color(0x44FFFFFF),
                            cursorColor = accentColor
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SearchFilterTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            FilterChip(
                                selected = selected,
                                onClick = { selectedTabName = tab.name },
                                label = { Text(tab.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor.copy(alpha = 0.28f),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color(0x18FFFFFF),
                                    labelColor = Color(0xBBFFFFFF)
                                )
                            )
                        }
                    }

                    val hasAllFilesAccess = Environment.isExternalStorageManager()
                    if (!hasAllFilesAccess && !bannerDismissed &&
                        (selectedTab == SearchFilterTab.FILES || (selectedTab == SearchFilterTab.ALL && query.isNotBlank()))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable All Files Access",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Find APKs, zips, and project files in Downloads/Documents",
                                    color = Color(0xB3FFFFFF),
                                    fontSize = 11.sp
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { openAllFilesAccessSettings() }) {
                                    Text("Allow", color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { bannerDismissed = true },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = Color(0x99FFFFFF),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        if (query.isBlank()) {
                            if (recentQueries.isEmpty()) {
                                item {
                                    Text(
                                        text = "Type to search installed apps, device files, math (e.g. 24*1.08), or Chrome.",
                                        color = Color(0x99FFFFFF),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    )
                                }
                            } else {
                                item {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Recent Searches",
                                            color = Color(0xB3FFFFFF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        TextButton(onClick = {
                                            scope.launch { app.globalSearchEngine.clearHistory() }
                                        }) {
                                            Text("Clear", color = accentColor, fontSize = 11.sp)
                                        }
                                    }
                                }
                                items(recentQueries, key = { "recent:$it" }) { recent ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
                                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
                                            .clickable { query = recent }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = Color(0x99FFFFFF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = recent,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            val mathResult = results.mathResult
                            if (mathResult != null && selectedTab == SearchFilterTab.ALL) {
                                item(key = "math") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(accentColor.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                                            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                            .clickable { copyToClipboard(mathResult) }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Instant Calculation", color = Color(0xCCFFFFFF), fontSize = 11.sp)
                                            Text(
                                                text = "= $mathResult",
                                                color = Color.White,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy result",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (selectedTab == SearchFilterTab.ALL || selectedTab == SearchFilterTab.WEB) {
                                item(key = "web") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0x20FFFFFF), RoundedCornerShape(14.dp))
                                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                                            .clickable { runWebSearch(query) }
                                            .padding(horizontal = 12.dp, vertical = 11.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(accentColor.copy(alpha = 0.28f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Public,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (results.isDirectUrl) "Open URL in Chrome" else "Search Chrome for \"${query.trim()}\"",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (results.isDirectUrl) "Direct link" else "Google Web Search",
                                                color = Color(0x99FFFFFF),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }

                            if (selectedTab == SearchFilterTab.ALL || selectedTab == SearchFilterTab.APPS) {
                                if (results.apps.isNotEmpty()) {
                                    item(key = "apps_header") {
                                        Text(
                                            text = "Apps (${results.apps.size})",
                                            color = Color(0xB3FFFFFF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    items(results.apps, key = { "app:${it.packageName}" }) { appEntry ->
                                        AppSearchRow(
                                            appEntry = appEntry,
                                            iconVersion = iconVersion,
                                            accentColor = accentColor,
                                            app = app,
                                            onClick = {
                                                scope.launch { app.globalSearchEngine.recordQuery(query) }
                                                if (app.globalSearchEngine.launchApp(appEntry.packageName)) {
                                                    finishWithoutWindowTransition()
                                                }
                                            }
                                        )
                                    }
                                } else if (selectedTab == SearchFilterTab.APPS) {
                                    item(key = "apps_empty") {
                                        Text(
                                            text = "No matching apps found.",
                                            color = Color(0x99FFFFFF),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }

                            if (selectedTab == SearchFilterTab.ALL || selectedTab == SearchFilterTab.FILES) {
                                if (results.files.isNotEmpty()) {
                                    item(key = "files_header") {
                                        Text(
                                            text = "Files (${results.files.size})",
                                            color = Color(0xB3FFFFFF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    items(results.files, key = { "file:${it.dedupKey}" }) { file ->
                                        FileSearchRow(
                                            file = file,
                                            accentColor = accentColor,
                                            onClick = {
                                                scope.launch { app.globalSearchEngine.recordQuery(query) }
                                                if (!app.globalSearchEngine.openFile(file)) {
                                                    Toast.makeText(
                                                        this@SearchSheetActivity,
                                                        "No app available to open ${file.displayName}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        )
                                    }
                                } else if (selectedTab == SearchFilterTab.FILES) {
                                    item(key = "files_empty") {
                                        Text(
                                            text = "No matching files found.",
                                            color = Color(0x99FFFFFF),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun copyToClipboard(value: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("Calculation Result", value))
        Toast.makeText(this, "Copied $value", Toast.LENGTH_SHORT).show()
    }

    private fun openAllFilesAccessSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            "package:$packageName".toUri()
        )
        if (!BalLaunchHelper.startActivitySafely(this, intent)) {
            BalLaunchHelper.startActivitySafely(
                this,
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            )
        }
    }
}

@Composable
private fun AppSearchRow(
    appEntry: InstalledAppEntry,
    iconVersion: Int,
    accentColor: Color,
    app: GlassCanvasApp,
    onClick: () -> Unit
) {
    val iconBitmap = remember(appEntry.packageName, iconVersion) {
        app.dockIconCache.getOrLoadIcon(
            DockItem(
                id = "search:${appEntry.packageName}",
                label = appEntry.label,
                packageName = appEntry.packageName,
                itemType = DockItemType.APP
            )
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.28f))
        ) {
            if (iconBitmap != null && !iconBitmap.isRecycled) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = appEntry.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Text(
                    text = appEntry.label.take(2).uppercase(Locale.ROOT),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appEntry.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = appEntry.packageName,
                color = Color(0x88FFFFFF),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FileSearchRow(
    file: SearchFileResult,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accentColor.copy(alpha = 0.24f))
        ) {
            Text(
                text = file.extensionBadge,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.displayName,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.folderSubtitle,
                color = Color(0x99FFFFFF),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
