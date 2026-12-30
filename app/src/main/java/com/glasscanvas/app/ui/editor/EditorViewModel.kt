package com.glasscanvas.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.glasscanvas.app.data.preset.PresetDecodeResult
import com.glasscanvas.app.data.preset.PresetJsonCodec
import com.glasscanvas.app.data.preset.PresetRepository
import com.glasscanvas.app.data.telemetry.TelemetrySnapshot
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.layout.ProfileFallbackProjector
import com.glasscanvas.app.domain.layout.ResizeHandle
import com.glasscanvas.app.domain.layout.SnapEngine
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.DeviceDisplayProfile
import com.glasscanvas.app.domain.model.ModuleBounds
import com.glasscanvas.app.domain.model.ModuleConfig
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.model.ThemeConfig
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditorViewModel(
    private val presetRepository: PresetRepository,
    private val scope: CoroutineScope? = null,
    private val idGenerator: () -> String = { "mod-${UUID.randomUUID().toString().take(8)}" }
) : ViewModel() {
    private val activeScope: CoroutineScope
        get() = scope ?: viewModelScope

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<PresetConfig>()
    private val redoStack = ArrayDeque<PresetConfig>()
    private var editGroup = EditGroup.NONE
    private var editGroupSettleJob: Job? = null
    private var hasGroupUndoStep = false
    private var unsavedGroupPreset: PresetConfig? = null
    private var unsavedPreset: PresetConfig? = null
    private var saveRetryJob: Job? = null
    private var wasDeletedPresetActive = false
    private var preGesturePreset: PresetConfig? = null
    private var rawGestureRect: CanvasRect? = null
    private var sourcesObserved = false
    private var lastPhysicalProfile: ScreenProfile? = null

    fun observeSources(telemetryFlow: StateFlow<TelemetrySnapshot>? = null) {
        if (sourcesObserved) return
        sourcesObserved = true
        activeScope.launch {
            presetRepository.ensureSeeded()
        }
        activeScope.launch {
            // A failing disk may never deliver a preset; the default one is still usable then.
            delay(PRESET_LOAD_TIMEOUT_MS)
            _state.update { it.copy(isPresetLoaded = true) }
        }
        activeScope.launch {
            presetRepository.presetsFlow.collect { list ->
                _state.update { it.copy(presets = list) }
            }
        }
        activeScope.launch {
            presetRepository.activePresetFlow.collect { active ->
                if (active != null && active.id != _state.value.preset.id) {
                    undoStack.clear()
                    redoStack.clear()
                    _state.update {
                        it.copy(
                            isPresetLoaded = true,
                            preset = active,
                            selectedModuleId = null,
                            canUndo = false,
                            canRedo = false
                        )
                    }
                } else if (active != null && !_state.value.isPresetLoaded) {
                    _state.update { it.copy(isPresetLoaded = true, preset = active) }
                } else if (active != null && (_state.value.presets.isEmpty() || active.updatedAtEpochMs > _state.value.preset.updatedAtEpochMs)) {
                    _state.update { it.copy(preset = active) }
                }
            }
        }
        if (telemetryFlow != null) {
            activeScope.launch {
                telemetryFlow.collect { snap ->
                    updateDisplayProfile(snap.displayProfile)
                    _state.update { it.copy(telemetry = snap) }
                }
            }
        }
    }

    fun updateDisplayProfile(displayProfile: DeviceDisplayProfile) {
        val physicalChanged = lastPhysicalProfile != displayProfile.activeProfile
        lastPhysicalProfile = displayProfile.activeProfile
        _state.update { s ->
            if (physicalChanged && s.activeProfile != displayProfile.activeProfile) {
                s.copy(
                    displayProfile = displayProfile,
                    activeProfile = displayProfile.activeProfile,
                    selectedModuleId = null,
                    activeGuides = emptyList()
                )
            } else {
                s.copy(displayProfile = displayProfile)
            }
        }
    }

    fun updateCanvasGeometry(widthPx: Float, heightPx: Float, density: Float, safeAreaPx: CanvasRect) {
        if (widthPx <= 0f || heightPx <= 0f) return
        _state.update {
            it.copy(
                canvasWidthPx = widthPx,
                canvasHeightPx = heightPx,
                density = density.coerceAtLeast(1f),
                safeAreaPx = safeAreaPx
            )
        }
    }

    fun setActiveProfile(profile: ScreenProfile) {
        _state.update {
            it.copy(
                activeProfile = profile,
                selectedModuleId = null,
                activeGuides = emptyList()
            )
        }
    }

    fun selectModule(moduleId: String?) {
        _state.update { it.copy(selectedModuleId = moduleId, activeGuides = emptyList()) }
    }

    fun setToolPillExpanded(expanded: Boolean) {
        _state.update { it.copy(isToolPillExpanded = expanded) }
    }

    fun openPopup(popup: ActivePopup?) {
        _state.update {
            it.copy(
                activePopup = popup,
                isToolPillExpanded = if (popup != null) false else it.isToolPillExpanded
            )
        }
    }

    fun handleBackPress(): Boolean {
        val s = _state.value
        return when {
            s.activePopup != null -> {
                openPopup(null)
                true
            }
            s.isToolPillExpanded -> {
                setToolPillExpanded(false)
                true
            }
            s.selectedModuleId != null -> {
                selectModule(null)
                true
            }
            else -> false
        }
    }

    fun addModule(type: ModuleType) {
        val current = _state.value
        val existing = current.activeModules
        if (isLayoutFull(existing)) return
        val nextZ = (existing.maxOfOrNull { it.zIndex } ?: -1) + 1
        val bounds = defaultBoundsFor(type, existing.size)
        val newModule = ModuleInstance(
            id = idGenerator(),
            type = type,
            bounds = bounds,
            zIndex = nextZ,
            config = defaultConfigFor(type)
        )
        commitPresetChange(current.preset.withModules(current.activeProfile, existing + newModule))
        _state.update { it.copy(selectedModuleId = newModule.id, activePopup = null) }
    }

    /** Turns the cards borrowed from the other screen into this screen's own, editable layout. */
    fun copyLayoutFromOtherScreen() {
        val s = _state.value
        if (!s.showsOtherScreensLayout) return
        val copies = ProfileFallbackProjector.resolveModules(s.preset, s.activeProfile)
            .map { it.copy(id = idGenerator()) }
        commitPresetChange(s.preset.withModules(s.activeProfile, copies))
        setStatusBanner("Layout copied. Changes here won't affect your other screen.")
    }

    fun beginGesture() {
        val s = _state.value
        preGesturePreset = s.preset
        rawGestureRect = s.selectedModule?.bounds?.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx)
    }

    fun dragSelected(dxPx: Float, dyPx: Float) {
        val s = _state.value
        val mod = s.selectedModule ?: return
        if (mod.locked) return
        val baseRect = rawGestureRect ?: mod.bounds.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx)
        val maxX = (s.canvasWidthPx - baseRect.width).coerceAtLeast(0f)
        val maxY = (s.canvasHeightPx - baseRect.height).coerceAtLeast(0f)
        val updatedRaw = baseRect.copy(
            x = (baseRect.x + dxPx).coerceIn(0f, maxX),
            y = (baseRect.y + dyPx).coerceIn(0f, maxY)
        )
        rawGestureRect = updatedRaw
        val siblings = s.activeModules.filter { it.id != mod.id && it.visible }
            .map { it.bounds.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx) }
        val snap = s.preset.snapSettings
        val result = SnapEngine.snapDrag(
            raw = updatedRaw,
            canvasW = s.canvasWidthPx,
            canvasH = s.canvasHeightPx,
            safeArea = s.safeAreaPx,
            siblings = siblings,
            gridEnabled = snap.gridEnabled,
            gridStepPx = snap.gridStepDp * s.density,
            magneticEnabled = snap.magneticEnabled,
            thresholdPx = snap.magneticThresholdDp * s.density,
            gutterPx = snap.gutterDp * s.density
        )
        applyTransientBounds(mod.id, ModuleBounds.fromCanvasRect(result.rect, s.canvasWidthPx, s.canvasHeightPx), result.guides, result.snappedX || result.snappedY)
    }

    fun resizeSelected(handle: ResizeHandle, dxPx: Float, dyPx: Float) {
        val s = _state.value
        val mod = s.selectedModule ?: return
        if (mod.locked) return
        val baseRect = rawGestureRect ?: mod.bounds.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx)
        val minSize = SnapEngine.MIN_MODULE_SIZE_PX
        var left = baseRect.x
        var top = baseRect.y
        var right = baseRect.right
        var bottom = baseRect.bottom
        when (handle) {
            ResizeHandle.TOP_LEFT -> { left += dxPx; top += dyPx }
            ResizeHandle.TOP -> { top += dyPx }
            ResizeHandle.TOP_RIGHT -> { right += dxPx; top += dyPx }
            ResizeHandle.RIGHT -> { right += dxPx }
            ResizeHandle.BOTTOM_RIGHT -> { right += dxPx; bottom += dyPx }
            ResizeHandle.BOTTOM -> { bottom += dyPx }
            ResizeHandle.BOTTOM_LEFT -> { left += dxPx; bottom += dyPx }
            ResizeHandle.LEFT -> { left += dxPx }
        }
        left = left.coerceIn(0f, (right - minSize).coerceAtLeast(0f))
        right = right.coerceIn((left + minSize).coerceAtMost(s.canvasWidthPx), s.canvasWidthPx)
        top = top.coerceIn(0f, (bottom - minSize).coerceAtLeast(0f))
        bottom = bottom.coerceIn((top + minSize).coerceAtMost(s.canvasHeightPx), s.canvasHeightPx)
        val updatedRaw = CanvasRect(left, top, right - left, bottom - top)
        rawGestureRect = updatedRaw

        val siblings = s.activeModules.filter { it.id != mod.id && it.visible }
            .map { it.bounds.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx) }
        val snap = s.preset.snapSettings
        val result = SnapEngine.snapResize(
            original = updatedRaw,
            handle = handle,
            dx = 0f,
            dy = 0f,
            canvasW = s.canvasWidthPx,
            canvasH = s.canvasHeightPx,
            safeArea = s.safeAreaPx,
            siblings = siblings,
            gridEnabled = snap.gridEnabled,
            gridStepPx = snap.gridStepDp * s.density,
            magneticEnabled = snap.magneticEnabled,
            thresholdPx = snap.magneticThresholdDp * s.density
        )
        applyTransientBounds(mod.id, ModuleBounds.fromCanvasRect(result.rect, s.canvasWidthPx, s.canvasHeightPx), result.guides, result.snappedX || result.snappedY)
    }

    fun endGesture() {
        val before = preGesturePreset
        preGesturePreset = null
        rawGestureRect = null
        val after = _state.value.preset
        if (before != null && before != after) {
            pushUndo(before)
            persistAsync(after)
        }
        _state.update {
            it.copy(
                activeGuides = emptyList(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    /**
     * Starts grouping: until the finger lifts, every change counts as one undo step and is saved
     * once. Without this a single slider drag fills the whole undo history.
     */
    fun beginEditGroup() {
        closeEditGroup()
        editGroup = EditGroup.HELD
    }

    /** Ends grouping. A slider can report its last value just after the finger lifts. */
    fun endEditGroup() {
        if (editGroup != EditGroup.HELD) return
        editGroup = EditGroup.SETTLING
        saveGroupedChange()
        editGroupSettleJob = activeScope.launch {
            delay(EDIT_GROUP_SETTLE_MS)
            closeEditGroup()
        }
    }

    private fun closeEditGroup() {
        editGroupSettleJob?.cancel()
        editGroupSettleJob = null
        saveGroupedChange()
        editGroup = EditGroup.NONE
        hasGroupUndoStep = false
    }

    private fun saveGroupedChange() {
        unsavedGroupPreset?.let(::persistAsync)
        unsavedGroupPreset = null
    }

    fun nudgeSelected(dxDp: Float, dyDp: Float) {
        val s = _state.value
        val mod = s.selectedModule ?: return
        if (mod.locked) return
        val rect = mod.bounds.toCanvasRect(s.canvasWidthPx, s.canvasHeightPx)
        val nx = (rect.x + dxDp * s.density).coerceIn(0f, (s.canvasWidthPx - rect.width).coerceAtLeast(0f))
        val ny = (rect.y + dyDp * s.density).coerceIn(0f, (s.canvasHeightPx - rect.height).coerceAtLeast(0f))
        val updatedBounds = ModuleBounds.fromCanvasRect(rect.copy(x = nx, y = ny), s.canvasWidthPx, s.canvasHeightPx)
        val updatedModules = s.activeModules.map { if (it.id == mod.id) it.copy(bounds = updatedBounds) else it }
        commitPresetChange(s.preset.withModules(s.activeProfile, updatedModules))
    }

    fun mutateSelectedModule(transform: (ModuleInstance) -> ModuleInstance) {
        val s = _state.value
        val id = s.selectedModuleId ?: return
        val updated = s.activeModules.map { if (it.id == id) transform(it) else it }
        commitPresetChange(s.preset.withModules(s.activeProfile, updated))
    }

    fun shiftSelectedZOrder(bringForward: Boolean) {
        val s = _state.value
        val id = s.selectedModuleId ?: return
        val sorted = s.activeModules.sortedBy { it.zIndex }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == id }
        if (idx < 0) return
        val swapIdx = if (bringForward) idx + 1 else idx - 1
        if (swapIdx !in sorted.indices) return
        val item = sorted.removeAt(idx)
        sorted.add(swapIdx, item)
        val normalized = sorted.mapIndexed { index, mod -> mod.copy(zIndex = index) }
        commitPresetChange(s.preset.withModules(s.activeProfile, normalized))
    }

    fun duplicateSelected() {
        val s = _state.value
        val mod = s.selectedModule ?: return
        if (isLayoutFull(s.activeModules)) return
        val nextZ = (s.activeModules.maxOfOrNull { it.zIndex } ?: 0) + 1
        val copy = mod.copy(
            id = idGenerator(),
            bounds = mod.bounds.copy(x = mod.bounds.x + 0.03f, y = mod.bounds.y + 0.03f).clamped(),
            zIndex = nextZ,
            locked = false
        )
        commitPresetChange(s.preset.withModules(s.activeProfile, s.activeModules + copy))
        _state.update { it.copy(selectedModuleId = copy.id) }
    }

    fun deleteSelected() {
        val id = _state.value.selectedModuleId ?: return
        deleteModule(id)
    }

    fun deleteModule(moduleId: String) {
        val s = _state.value
        val remaining = s.activeModules.filterNot { it.id == moduleId }
        if (remaining.size == s.activeModules.size) return
        commitPresetChange(s.preset.withModules(s.activeProfile, remaining))
        if (s.selectedModuleId == moduleId) {
            _state.update { it.copy(selectedModuleId = null, activePopup = null) }
        }
    }

    fun updateTheme(transform: (ThemeConfig) -> ThemeConfig) {
        val current = _state.value.preset
        commitPresetChange(current.copy(theme = transform(current.theme)))
    }

    fun applyThemePack(
        pack: com.glasscanvas.app.domain.template.ThemePackPreset,
        applyBackground: Boolean
    ) {
        val current = _state.value.preset
        commitPresetChange(
            current.copy(
                theme = pack.theme,
                background = if (applyBackground) pack.background else current.background
            )
        )
        setStatusBanner("Applied ${pack.name}")
    }

    fun applySelectedStyleToAll() {
        val s = _state.value
        val mod = s.selectedModule ?: return
        commitPresetChange(EditorCardStyleActions.applyCardStyleToAll(s.preset, mod))
        setStatusBanner("Applied card style to all cards")
    }

    fun applySelectedTextToAll() {
        val s = _state.value
        val mod = s.selectedModule ?: return
        commitPresetChange(EditorCardStyleActions.applyCardTextToAll(s.preset, mod))
        setStatusBanner("Applied text style to all cards")
    }

    fun resetSelectedToGlobalTheme() {
        val s = _state.value
        val id = s.selectedModuleId ?: return
        commitPresetChange(EditorCardStyleActions.resetCardToGlobalTheme(s.preset, s.activeProfile, id))
        setStatusBanner("Reset card to global theme")
    }

    fun resetAllOverridesToGlobalTheme() {
        val s = _state.value
        commitPresetChange(EditorCardStyleActions.resetAllCardsToGlobalTheme(s.preset))
        setStatusBanner("Reset all cards to global theme")
    }

    fun updateBackground(transform: (BackgroundConfig) -> BackgroundConfig) {
        val current = _state.value.preset
        commitPresetChange(current.copy(background = transform(current.background)))
    }

    fun toggleMagneticSnap() {
        val current = _state.value.preset
        val snap = current.snapSettings
        commitPresetChange(current.copy(snapSettings = snap.copy(magneticEnabled = !snap.magneticEnabled)))
    }

    fun toggleGridSnap() {
        val current = _state.value.preset
        val snap = current.snapSettings
        commitPresetChange(current.copy(snapSettings = snap.copy(gridEnabled = !snap.gridEnabled)))
    }

    fun setGridStepDp(stepDp: Float) {
        val current = _state.value.preset
        commitPresetChange(
            current.copy(snapSettings = current.snapSettings.copy(gridStepDp = stepDp.coerceIn(4f, 64f)))
        )
    }

    fun toggleSafeAreaGuides() {
        val current = _state.value.preset
        val snap = current.snapSettings
        commitPresetChange(current.copy(snapSettings = snap.copy(showSafeAreaGuides = !snap.showSafeAreaGuides)))
    }

    fun undo() {
        closeEditGroup()
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_state.value.preset)
        _state.update {
            it.copy(
                preset = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistAsync(prev)
    }

    fun redo() {
        closeEditGroup()
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_state.value.preset)
        _state.update {
            it.copy(
                preset = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistAsync(next)
    }

    fun switchPreset(presetId: String) {
        activeScope.launch {
            if (!presetRepository.setActivePreset(presetId)) {
                setStatusBanner(STORAGE_FAILED)
                return@launch
            }
            _state.update { it.copy(activePopup = null) }
        }
    }

    fun duplicateCurrentPreset() {
        activeScope.launch {
            val copy = presetRepository.duplicatePreset(_state.value.preset.id)
            if (copy != null && presetRepository.setActivePreset(copy.id)) {
                setStatusBanner("Duplicated as ${copy.name}")
            } else {
                setStatusBanner(STORAGE_FAILED)
            }
        }
    }

    fun deletePreset(presetId: String) {
        activeScope.launch {
            val deleted = presetRepository.getById(presetId) ?: return@launch
            wasDeletedPresetActive = _state.value.preset.id == presetId
            if (presetRepository.deletePreset(presetId) == null) {
                setStatusBanner(STORAGE_FAILED)
                return@launch
            }
            _state.update { it.copy(statusBanner = "Deleted ${deleted.name}", deletedPreset = deleted) }
        }
    }

    fun undoDeletePreset() {
        val deleted = _state.value.deletedPreset ?: return
        setStatusBanner(null)
        activeScope.launch {
            if (presetRepository.restorePreset(deleted, activate = wasDeletedPresetActive)) {
                setStatusBanner("Restored ${deleted.name}")
            } else {
                // Keep the offer open: this is the only copy left.
                _state.update { it.copy(statusBanner = STORAGE_FAILED, deletedPreset = deleted) }
            }
        }
    }

    fun importPresetJson(rawJson: String) {
        activeScope.launch {
            when (val res = presetRepository.importJson(rawJson, activate = true)) {
                is PresetDecodeResult.Success -> setStatusBanner("Imported ${res.preset.name}")
                is PresetDecodeResult.Failure -> setStatusBanner(res.reason)
            }
        }
    }

    suspend fun exportCurrentPresetJson(): String? = presetRepository.exportJson(_state.value.preset.id)

    fun setStatusBanner(message: String?) {
        _state.update { it.copy(statusBanner = message, deletedPreset = null) }
    }

    private fun applyTransientBounds(
        moduleId: String,
        bounds: ModuleBounds,
        guides: List<com.glasscanvas.app.domain.layout.SnapGuide>,
        snapped: Boolean
    ) {
        _state.update { s ->
            val updated = s.activeModules.map { if (it.id == moduleId) it.copy(bounds = bounds) else it }
            s.copy(
                preset = s.preset.withModules(s.activeProfile, updated),
                activeGuides = guides,
                snapTick = if (snapped) s.snapTick + 1 else s.snapTick
            )
        }
    }

    private fun commitPresetChange(updated: PresetConfig) {
        val current = _state.value.preset
        if (current == updated) return
        val stamped = if (updated.updatedAtEpochMs > current.updatedAtEpochMs) {
            updated
        } else {
            updated.copy(updatedAtEpochMs = maxOf(current.updatedAtEpochMs + 1L, System.currentTimeMillis()))
        }
        if (!hasGroupUndoStep) pushUndo(current)
        hasGroupUndoStep = editGroup != EditGroup.NONE
        _state.update {
            it.copy(
                preset = stamped,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        if (editGroup == EditGroup.HELD) unsavedGroupPreset = stamped else persistAsync(stamped)
    }

    private fun pushUndo(snapshot: PresetConfig) {
        undoStack.addLast(snapshot)
        while (undoStack.size > MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    private fun persistAsync(preset: PresetConfig) {
        unsavedPreset = preset
        activeScope.launch {
            if (presetRepository.savePreset(preset) != null) {
                if (unsavedPreset == preset) unsavedPreset = null
            } else {
                setStatusBanner(SAVE_FAILED)
                keepTryingToSave()
            }
        }
    }

    /** The edit stays on screen, so save it as soon as there is room again. */
    private fun keepTryingToSave() {
        if (saveRetryJob?.isActive == true) return
        saveRetryJob = activeScope.launch {
            while (true) {
                delay(SAVE_RETRY_MS)
                val pending = unsavedPreset ?: return@launch
                if (presetRepository.savePreset(pending) != null) {
                    if (unsavedPreset == pending) unsavedPreset = null
                    setStatusBanner("Your changes are saved.")
                    return@launch
                }
            }
        }
    }

    /** Holds the editor to the same limit as import, so every layout it saves can be shared. */
    private fun isLayoutFull(modules: List<ModuleInstance>): Boolean {
        if (modules.size < PresetJsonCodec.MAX_MODULES_PER_PROFILE) return false
        setStatusBanner("A layout can hold up to ${PresetJsonCodec.MAX_MODULES_PER_PROFILE} cards. Remove one to add another.")
        return true
    }

    private fun defaultBoundsFor(type: ModuleType, count: Int): ModuleBounds {
        val yOffset = (0.10f + (count % 5) * 0.14f).coerceAtMost(0.74f)
        return when (type) {
            ModuleType.QUICK_DOCK -> ModuleBounds(0.06f, 0.82f, 0.88f, 0.10f)
            ModuleType.GLOBAL_SEARCH -> ModuleBounds(0.06f, 0.08f, 0.88f, 0.08f)
            ModuleType.CLOCK, ModuleType.MEDIA_PLAYER, ModuleType.NOTIFICATIONS ->
                ModuleBounds(0.06f, yOffset, 0.88f, 0.16f)
            else -> ModuleBounds(0.08f, yOffset, 0.44f, 0.16f)
        }.clamped()
    }

    private fun defaultConfigFor(type: ModuleType): ModuleConfig = when (type) {
        ModuleType.APP_FOLDER -> ModuleConfig(folderName = "Favorites")
        ModuleType.WEB_SHORTCUTS -> ModuleConfig(title = "Web Shortcuts")
        else -> ModuleConfig()
    }

    private enum class EditGroup { NONE, HELD, SETTLING }

    companion object {
        const val MAX_UNDO_STEPS = 25
        private const val EDIT_GROUP_SETTLE_MS = 150L
        private const val SAVE_RETRY_MS = 10_000L
        private const val PRESET_LOAD_TIMEOUT_MS = 3_000L
        internal const val SAVE_FAILED = "Couldn't save your change. Free up some storage and it will be saved."
        internal const val STORAGE_FAILED = "That didn't work. Free up some storage and try again."
    }
}
