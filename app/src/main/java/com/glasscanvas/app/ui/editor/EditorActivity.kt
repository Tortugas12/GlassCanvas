package com.glasscanvas.app.ui.editor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.domain.layout.ProfileClassifier
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.ScreenProfile
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EditorActivity : ComponentActivity() {

    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }
    private lateinit var viewModel: EditorViewModel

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

        viewModel = EditorViewModel(
            presetRepository = app.presetRepository,
            scope = lifecycleScope
        )
        viewModel.observeSources(app.telemetryHub.snapshotFlow)

        lifecycleScope.launch {
            app.displayInspector.observeFoldingFeatures(this@EditorActivity).collect { }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                EditorScreen(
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
                        val profile = ProfileClassifier.classify(w.toInt(), h.toInt(), density)
                        val refreshHz = display?.refreshRate ?: 60f
                        lifecycleScope.launch(Dispatchers.IO) {
                            app.displayInspector.recordSurfaceObservation(w.toInt(), h.toInt(), density, refreshHz)
                        }
                        if (viewModel.state.value.activeProfile != profile && !viewModel.state.value.displayProfile.isFoldable) {
                            viewModel.setActiveProfile(profile)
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

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }
}

@Composable
private fun EditorScreen(
    viewModel: EditorViewModel,
    onPickPhoto: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onApplyWallpaper: () -> Unit,
    onGeometryObserved: (Float, Float, Float, com.glasscanvas.app.domain.layout.CanvasRect) -> Unit,
    onExit: () -> Unit
) {
    val state by viewModel.state.collectAsState()

    BackHandler(enabled = true) {
        if (!viewModel.handleBackPress()) {
            onExit()
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(3_200L)
            viewModel.setStatusBanner(null)
        }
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
            onBeginGesture = viewModel::beginGesture,
            onDragSelected = viewModel::dragSelected,
            onResizeSelected = viewModel::resizeSelected,
            onEndGesture = viewModel::endGesture
        )

        val selected = state.selectedModule
        if (selected != null && state.activePopup == null) {
            SelectedModuleMiniBar(
                module = selected,
                onEdit = { viewModel.openPopup(ActivePopup.MODULE_EDITOR) },
                onBringForward = { viewModel.shiftSelectedZOrder(bringForward = true) },
                onSendBackward = { viewModel.shiftSelectedZOrder(bringForward = false) },
                onToggleLock = { viewModel.mutateSelectedModule { it.copy(locked = !it.locked) } },
                onNudge = viewModel::nudgeSelected,
                onDuplicate = viewModel::duplicateSelected,
                onDelete = viewModel::deleteSelected,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp)
            )
        }

        FloatingToolPill(
            state = state,
            onExpandedChange = viewModel::setToolPillExpanded,
            onOpenPopup = viewModel::openPopup,
            onToggleGrid = viewModel::toggleGridSnap,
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

        when (state.activePopup) {
            ActivePopup.ADD_MODULE -> AddModulePopup(
                onAddModule = viewModel::addModule,
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
            )
            ActivePopup.BACKGROUND -> BackgroundPopup(
                background = state.preset.background,
                onUpdateBackground = viewModel::updateBackground,
                onPickPhoto = onPickPhoto,
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
            )
            ActivePopup.THEME -> ThemePopup(
                theme = state.preset.theme,
                snapSettings = state.preset.snapSettings,
                onUpdateTheme = viewModel::updateTheme,
                onSetGridStepDp = viewModel::setGridStepDp,
                onDismiss = { viewModel.openPopup(null) },
                modifier = Modifier.align(Alignment.Center)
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
            ActivePopup.MODULE_EDITOR -> selected?.let { mod ->
                ModuleEditorPopup(
                    module = mod,
                    onMutate = viewModel::mutateSelectedModule,
                    onDismiss = { viewModel.openPopup(null) },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            null -> Unit
        }

        state.statusBanner?.let { banner ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(16.dp))
                    .border(1.dp, Color.White, RoundedCornerShape(16.dp))
                    .clickable { viewModel.setStatusBanner(null) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text = banner, color = Color.White, fontSize = 13.sp)
            }
        }
    }
}
