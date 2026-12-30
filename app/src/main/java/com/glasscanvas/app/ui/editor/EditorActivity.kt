package com.glasscanvas.app.ui.editor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.ui.sheets.SheetColors
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EditorActivity : ComponentActivity() {

    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }
    private val viewModel: EditorViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return EditorViewModel(presetRepository = app.presetRepository) as T
            }
        }
    }

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.updateBackground {
                it.copy(type = BackgroundType.CUSTOM_IMAGE, imageUri = uri.toString())
            }
        }
    }

    private val importJsonLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val text = runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                viewModel.setStatusBanner("Could not read JSON file.")
            } else {
                viewModel.importPresetJson(text)
            }
        }
    }

    private val exportJsonLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            val payload = viewModel.exportCurrentPresetJson()
            if (payload == null) {
                viewModel.setStatusBanner("Nothing to export.")
                return@launch
            }
            val ok = runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(StandardCharsets.UTF_8))
                }
            }.isSuccess
            viewModel.setStatusBanner(if (ok) "Preset exported" else "Failed to export preset")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModel.observeSources(app.telemetryHub.snapshotFlow)

        lifecycleScope.launch {
            app.displayInspector.observeFoldingFeatures(this@EditorActivity).collect { }
        }

        val colorScheme = SheetColors.Dark.toMaterialColorScheme()
        setContent {
            MaterialTheme(colorScheme = colorScheme) {
                EditorScreen(
                    app = app,
                    viewModel = viewModel,
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/plain")) },
                    onExportJson = { exportJsonLauncher.launch("${viewModel.state.value.preset.name}.json") },
                    onApplyWallpaper = {
                        val launched = ApplyWallpaperHelper.launchLiveWallpaperPicker(this)
                        if (!launched) {
                            viewModel.setStatusBanner("Open Android Wallpaper Picker to apply GlassCanvas")
                        }
                    },
                    onGeometryObserved = { w, h, density, safeArea ->
                        viewModel.updateCanvasGeometry(w, h, density, safeArea)
                        val refreshHz = display?.refreshRate ?: 60f
                        lifecycleScope.launch(Dispatchers.IO) {
                            app.displayInspector.recordSurfaceObservation(w.toInt(), h.toInt(), density, refreshHz)
                        }
                    },
                    onExit = { finish() }
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        app.telemetryHub.start()
    }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }
}

@Composable
private fun EditorScreen(
    app: GlassCanvasApp,
    viewModel: EditorViewModel,
    onPickPhoto: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onApplyWallpaper: () -> Unit,
    onGeometryObserved: (Float, Float, Float, com.glasscanvas.app.domain.layout.CanvasRect) -> Unit,
    onExit: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val installedApps = remember { app.quickDockResolver.listLaunchableApps() }
    val prefs by app.displayPreferences.snapshotFlow.collectAsState(
        initial = com.glasscanvas.app.data.prefs.EditorDisplayPrefsSnapshot()
    )
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    val mediaApps = remember(prefs.pinnedMediaPackages, prefs.hiddenMediaPackages, state.telemetry.media.packageName) {
        val activePkgs = app.mediaSessionController.activeSessionPackages() +
            setOfNotNull(state.telemetry.media.packageName.takeIf { it.isNotBlank() })
        app.installedMediaAppScanner.scanInstalledMediaApps(
            pinned = prefs.pinnedMediaPackages,
            hidden = prefs.hiddenMediaPackages,
            activePackages = activePkgs
        )
    }

    BackHandler(enabled = true) {
        if (!viewModel.handleBackPress()) {
            onExit()
        }
    }

    LaunchedEffect(state.statusBanner, state.deletedPreset) {
        state.statusBanner?.let { banner ->
            delay(bannerDurationMs(banner, hasUndo = state.deletedPreset != null))
            viewModel.setStatusBanner(null)
        }
    }

    if (!state.isPresetLoaded) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiveCanvasSurface(
            preset = state.preset,
            profile = state.activeProfile,
            telemetry = state.telemetry,
            onGeometryChanged = onGeometryObserved
        )

        SelectionOverlay(
            state = state,
            onSelectModule = viewModel::selectModule,
            onEditModule = { id ->
                viewModel.selectModule(id)
                viewModel.openPopup(ActivePopup.MODULE_EDITOR)
            },
            onBeginGesture = viewModel::beginGesture,
            onDragSelected = viewModel::dragSelected,
            onResizeSelected = viewModel::resizeSelected,
            onEndGesture = viewModel::endGesture,
            onCopyLayoutHere = viewModel::copyLayoutFromOtherScreen
        )

        FloatingToolPill(
            state = state,
            onExpandedChange = viewModel::setToolPillExpanded,
            onOpenPopup = viewModel::openPopup,
            onToggleMagnetic = viewModel::toggleMagneticSnap,
            onToggleGrid = viewModel::toggleGridSnap,
            onSetGridStepDp = viewModel::setGridStepDp,
            onToggleGuides = viewModel::toggleSafeAreaGuides,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onToggleFoldProfile = {
                val next = if (state.activeProfile == ScreenProfile.COMPACT) {
                    ScreenProfile.EXPANDED
                } else {
                    ScreenProfile.COMPACT
                }
                viewModel.setActiveProfile(next)
            },
            onApplyWallpaper = onApplyWallpaper
        )

        val selected = state.selectedModule
        // One undo step per slider drag, however many values it passes through.
        val groupedEdits = Modifier.trackPress(viewModel::beginEditGroup, viewModel::endEditGroup)
        when (state.activePopup) {
            ActivePopup.ADD_MODULE -> AddModulePopup(
                activeModules = state.activeModules,
                onAddModule = viewModel::addModule,
                onRemoveModule = viewModel::deleteModule,
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
            )
            ActivePopup.BACKGROUND -> BackgroundPopup(
                background = state.preset.background,
                onUpdateBackground = viewModel::updateBackground,
                onPickPhoto = onPickPhoto,
                onDismiss = { viewModel.openPopup(null) },
                modifier = groupedEdits.align(Alignment.Center)
            )
            ActivePopup.THEME -> ThemePopup(
                theme = state.preset.theme,
                hasCustomCardOverrides = EditorCardStyleActions.hasAnyCustomStyleOverrides(state.preset),
                onUpdateTheme = viewModel::updateTheme,
                onApplyThemePack = viewModel::applyThemePack,
                onResetAllCardsToGlobal = viewModel::resetAllOverridesToGlobalTheme,
                onDismiss = { viewModel.openPopup(null) },
                modifier = groupedEdits.align(Alignment.Center)
            )
            ActivePopup.PRESETS -> PresetsPopup(
                presets = state.presets,
                activePresetId = state.preset.id,
                onSelectPreset = viewModel::switchPreset,
                onDuplicateCurrent = viewModel::duplicateCurrentPreset,
                onDeletePreset = viewModel::deletePreset,
                onImportJson = onImportJson,
                onExportJson = onExportJson,
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
            )
            ActivePopup.TOUCH_GUARD -> TouchGuardPopup(
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
            )
            ActivePopup.MODULE_EDITOR -> selected?.let { mod ->
                ModuleEditorPopup(
                    module = mod,
                    theme = state.preset.theme,
                    installedApps = installedApps,
                    mediaApps = mediaApps,
                    hiddenMediaPackages = prefs.hiddenMediaPackages,
                    onUpdatePinnedMedia = { updated ->
                        coroutineScope.launch { app.displayPreferences.setPinnedMediaPackages(updated) }
                    },
                    onUpdateHiddenMedia = { updated ->
                        coroutineScope.launch { app.displayPreferences.setHiddenMediaPackages(updated) }
                    },
                    weatherRepository = app.weatherRepository,
                    locationResolver = app.locationResolver,
                    onMutate = viewModel::mutateSelectedModule,
                    onShiftZOrder = viewModel::shiftSelectedZOrder,
                    onDuplicate = viewModel::duplicateSelected,
                    onDelete = viewModel::deleteSelected,
                    onApplyStyleToAll = viewModel::applySelectedStyleToAll,
                    onApplyTextToAll = viewModel::applySelectedTextToAll,
                    onResetToGlobal = viewModel::resetSelectedToGlobalTheme,
                    onDismiss = { viewModel.openPopup(null) },
                    modifier = groupedEdits.align(Alignment.Center)
                )
            }
            null -> Unit
        }

        state.statusBanner?.let { banner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 16.dp, end = 16.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(16.dp))
                    .border(1.dp, Color.White, RoundedCornerShape(16.dp))
                    .clickable { viewModel.setStatusBanner(null) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = banner,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (state.deletedPreset != null) {
                    TextButton(onClick = viewModel::undoDeletePreset) {
                        Text(text = "Undo", color = Color(0xFF7DD3FC), fontWeight = FontWeight.Bold, softWrap = false)
                    }
                }
            }
        }
    }
}

/** Long enough to read the message, or to decide on an Undo. */
internal fun bannerDurationMs(banner: String, hasUndo: Boolean): Long = when {
    hasUndo -> 8_000L
    banner.length > 40 -> 6_500L
    else -> 3_200L
}
