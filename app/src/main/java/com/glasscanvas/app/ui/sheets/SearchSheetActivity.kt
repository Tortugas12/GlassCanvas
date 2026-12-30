package com.glasscanvas.app.ui.sheets

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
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
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.core.net.toUri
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
            val accentColor = SheetColors.of(theme).accent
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

            val resultsListState = rememberLazyListState()
            LaunchedEffect(query) {
                if (query.isBlank()) {
                    results = GlobalSearchResults()
                } else {
                    delay(75)
                    results = app.globalSearchEngine.search(query)
                    // The list would otherwise stay on the row it showed and hide an answer above it.
                    resultsListState.requestScrollToItem(0)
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
                                color = sheetInk(0x88 / 255f),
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
                                        tint = sheetInk(0xCC / 255f)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runWebSearch(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = sheetInk(),
                            unfocusedTextColor = sheetInk(),
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = sheetInk(0x44 / 255f),
                            cursorColor = accentColor
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SearchFilterTab.entries.forEach { tab ->
                            val selected = tab == selectedTab
                            FilterChip(
                                selected = selected,
                                onClick = { selectedTabName = tab.name },
                                label = { Text(tab.label, fontSize = 12.sp, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor.copy(alpha = 0.28f),
                                    selectedLabelColor = sheetInk(),
                                    containerColor = sheetInk(0x18 / 255f),
                                    labelColor = sheetInk(0xBB / 255f)
                                )
                            )
                        }
                    }

                    val showFilesAccessHint = !Environment.isExternalStorageManager() && !bannerDismissed &&
                        (selectedTab == SearchFilterTab.FILES || (selectedTab == SearchFilterTab.ALL && query.isNotBlank()))
                    val filesAccessHint: LazyListScope.() -> Unit = {
                        item(key = "files_access") {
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
                                        color = sheetInk(),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Find APKs, zips, and project files in Downloads/Documents",
                                        color = sheetInk(0xB3 / 255f),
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
                                            tint = sheetInk(0x99 / 255f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    LazyColumn(
                        state = resultsListState,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                    ) {
                        if (query.isBlank()) {
                            if (showFilesAccessHint) filesAccessHint()
                            if (recentQueries.isEmpty()) {
                                item {
                                    Text(
                                        text = "Type to search installed apps, device files, math (e.g. 24*1.08), or Chrome.",
                                        color = sheetInk(0x99 / 255f),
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
                                            color = sheetInk(0xB3 / 255f),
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
                                            .background(sheetInk(0x18 / 255f), RoundedCornerShape(12.dp))
                                            .border(1.dp, sheetInk(0x28 / 255f), RoundedCornerShape(12.dp))
                                            .clickable { query = recent }
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = sheetInk(0x99 / 255f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = recent,
                                            color = sheetInk(),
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
                                            Text("Instant Calculation", color = sheetInk(0xCC / 255f), fontSize = 11.sp)
                                            Text(
                                                text = "= $mathResult",
                                                color = sheetInk(),
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy result",
                                            tint = sheetInk(),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Below the answer, which has to fit above the keyboard on short screens.
                            if (showFilesAccessHint) filesAccessHint()

                            if (selectedTab == SearchFilterTab.ALL || selectedTab == SearchFilterTab.WEB) {
                                item(key = "web") {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(sheetInk(0x20 / 255f), RoundedCornerShape(14.dp))
                                            .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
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
                                                tint = sheetInk(),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (results.isDirectUrl) "Open URL in Chrome" else "Search Chrome for \"${query.trim()}\"",
                                                color = sheetInk(),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (results.isDirectUrl) "Direct link" else "Google Web Search",
                                                color = sheetInk(0x99 / 255f),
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
                                            color = sheetInk(0xB3 / 255f),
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
                                            color = sheetInk(0x99 / 255f),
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
                                            color = sheetInk(0xB3 / 255f),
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
                                            color = sheetInk(0x99 / 255f),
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
            .background(sheetInk(0x18 / 255f), RoundedCornerShape(12.dp))
            .border(1.dp, sheetInk(0x28 / 255f), RoundedCornerShape(12.dp))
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
                    color = sheetInk(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appEntry.label,
                color = sheetInk(),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = appEntry.packageName,
                color = sheetInk(0x88 / 255f),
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
            .background(sheetInk(0x18 / 255f), RoundedCornerShape(12.dp))
            .border(1.dp, sheetInk(0x28 / 255f), RoundedCornerShape(12.dp))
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
                color = sheetInk(),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.displayName,
                color = sheetInk(),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.folderSubtitle,
                color = sheetInk(0x99 / 255f),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
