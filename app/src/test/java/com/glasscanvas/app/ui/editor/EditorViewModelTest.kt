package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.data.db.PresetDao
import com.glasscanvas.app.data.db.PresetEntity
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.data.prefs.EditorDisplayPrefsSnapshot
import com.glasscanvas.app.data.preset.PresetJsonCodec
import com.glasscanvas.app.data.preset.PresetRepository
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.layout.ResizeHandle
import com.glasscanvas.app.domain.model.DisplayMetricsSnapshot
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.ScreenProfile
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    private class FakePresetDao : PresetDao {
        private val items = MutableStateFlow<List<PresetEntity>>(emptyList())
        override fun observeAll(): Flow<List<PresetEntity>> = items
        override suspend fun getAll(): List<PresetEntity> = items.value
        override suspend fun getById(id: String): PresetEntity? = items.value.firstOrNull { it.id == id }
        var saveCount = 0
        var isDiskFull = false
        override suspend fun upsert(entity: PresetEntity) {
            if (isDiskFull) throw IOException("No space left on device")
            saveCount++
            items.value = items.value.filterNot { it.id == entity.id } + entity
        }
        override suspend fun upsertAll(entities: List<PresetEntity>) {
            var list = items.value
            for (e in entities) {
                list = list.filterNot { it.id == e.id } + e
            }
            items.value = list
        }
        override suspend fun deleteById(id: String) {
            items.value = items.value.filterNot { it.id == id }
        }
        override suspend fun count(): Int = items.value.size
    }

    private class FakePrefsStore : DisplayPreferencesStore {
        private val state = MutableStateFlow(EditorDisplayPrefsSnapshot())
        override val snapshotFlow: Flow<EditorDisplayPrefsSnapshot> = state
        override val activePresetIdFlow: Flow<String?> = state.map { it.activePresetId }
        override suspend fun getActivePresetId(): String? = state.value.activePresetId
        override suspend fun setActivePresetId(presetId: String) {
            state.value = state.value.copy(activePresetId = presetId)
        }
        override suspend fun recordObservedMetrics(profile: ScreenProfile, metrics: DisplayMetricsSnapshot) = Unit
        override suspend fun setGridSettings(enabled: Boolean, stepDp: Float) = Unit
        override suspend fun setShowSafeAreaGuides(show: Boolean) = Unit
    }

    private fun createVm(scope: TestScope, dao: FakePresetDao = FakePresetDao()): EditorViewModel {
        val repo = PresetRepository(dao, FakePrefsStore())
        var counter = 0
        return EditorViewModel(repo, scope) { "test-mod-${++counter}" }.apply {
            updateCanvasGeometry(1000f, 2000f, 2f, CanvasRect(0f, 80f, 1000f, 1840f))
        }
    }

    @Test
    fun `add module undo and redo restore exact state`() = runTest {
        val vm = createVm(this)
        val initialCount = vm.state.value.activeModules.size

        vm.addModule(ModuleType.WEATHER)
        advanceUntilIdle()
        assertEquals(initialCount + 1, vm.state.value.activeModules.size)
        assertTrue(vm.state.value.canUndo)

        vm.undo()
        advanceUntilIdle()
        assertEquals(initialCount, vm.state.value.activeModules.size)
        assertTrue(vm.state.value.canRedo)

        vm.redo()
        advanceUntilIdle()
        assertEquals(initialCount + 1, vm.state.value.activeModules.size)
    }

    @Test
    fun `drag and resize commit pushes undo and respects lock`() = runTest {
        val vm = createVm(this)
        val targetId = vm.state.value.activeModules.first().id
        vm.selectModule(targetId)
        val origBounds = vm.state.value.selectedModule!!.bounds

        vm.beginGesture()
        vm.dragSelected(40f, 60f)
        vm.endGesture()
        advanceUntilIdle()
        val afterDrag = vm.state.value.selectedModule!!.bounds
        assertNotEquals(origBounds, afterDrag)
        assertTrue(vm.state.value.canUndo)

        vm.beginGesture()
        vm.resizeSelected(ResizeHandle.BOTTOM_RIGHT, 30f, 40f)
        vm.endGesture()
        advanceUntilIdle()
        val afterResize = vm.state.value.selectedModule!!.bounds
        assertNotEquals(afterDrag, afterResize)

        // Lock prevents both drag and fine nudge
        vm.mutateSelectedModule { it.copy(locked = true) }
        val lockedBounds = vm.state.value.selectedModule!!.bounds
        vm.dragSelected(50f, 50f)
        vm.nudgeSelected(10f, 10f)
        assertEquals(lockedBounds, vm.state.value.selectedModule!!.bounds)
    }

    @Test
    fun `fine nudge moves module by 1dp increments`() = runTest {
        val vm = createVm(this)
        val targetId = vm.state.value.activeModules.first().id
        vm.selectModule(targetId)
        val before = vm.state.value.selectedModule!!.bounds

        vm.nudgeSelected(dxDp = 5f, dyDp = 0f)
        advanceUntilIdle()
        val after = vm.state.value.selectedModule!!.bounds
        assertTrue(after.x > before.x)
    }

    @Test
    fun `zOrder swap reorders selected module`() = runTest {
        val vm = createVm(this)
        val first = vm.state.value.activeModules.minBy { it.zIndex }
        vm.selectModule(first.id)

        vm.shiftSelectedZOrder(bringForward = true)
        advanceUntilIdle()
        val updated = vm.state.value.activeModules.first { it.id == first.id }
        assertEquals(1, updated.zIndex)
    }

    @Test
    fun `foldable profile switch swaps module list and clears selection`() = runTest {
        val vm = createVm(this)
        vm.selectModule(vm.state.value.activeModules.first().id)

        vm.setActiveProfile(ScreenProfile.EXPANDED)
        assertEquals(ScreenProfile.EXPANDED, vm.state.value.activeProfile)
        assertNull(vm.state.value.selectedModuleId)
        assertEquals(vm.state.value.preset.expandedModules, vm.state.value.activeModules)
    }

    @Test
    fun `back press cascades popup then pill then selection then exit`() = runTest(StandardTestDispatcher()) {
        val vm = createVm(this)
        vm.selectModule(vm.state.value.activeModules.first().id)
        vm.setToolPillExpanded(true)
        vm.openPopup(ActivePopup.THEME)

        assertTrue(vm.handleBackPress())
        assertNull(vm.state.value.activePopup)

        vm.setToolPillExpanded(true)
        assertTrue(vm.handleBackPress())
        assertFalse(vm.state.value.isToolPillExpanded)

        assertTrue(vm.handleBackPress())
        assertNull(vm.state.value.selectedModuleId)

        assertFalse(vm.handleBackPress())
    }

    @Test
    fun `toggleMagneticSnap and deleteModule update preset state`() = runTest {
        val vm = createVm(this)
        val initialMagnetic = vm.state.value.preset.snapSettings.magneticEnabled
        vm.toggleMagneticSnap()
        advanceUntilIdle()
        assertEquals(!initialMagnetic, vm.state.value.preset.snapSettings.magneticEnabled)

        val targetId = vm.state.value.activeModules.first().id
        val initialCount = vm.state.value.activeModules.size
        vm.selectModule(targetId)
        vm.deleteModule(targetId)
        advanceUntilIdle()
        assertEquals(initialCount - 1, vm.state.value.activeModules.size)
        assertNull(vm.state.value.selectedModuleId)
    }

    @Test
    fun `applySelectedStyleToAll applySelectedTextToAll and reset to global theme work across modules`() = runTest {
        val vm = createVm(this)
        val firstId = vm.state.value.activeModules.first().id
        vm.selectModule(firstId)
        vm.mutateSelectedModule { mod ->
            mod.copy(
                styleOverride = mod.styleOverride.copy(
                    customCardStyle = com.glasscanvas.app.domain.model.CardStyle.SOLID_CARD,
                    customAlpha = 0.72f,
                    customCornerRadiusDp = 14f,
                    customAccentArgb = 0xFF34D399L,
                    customFontFamily = com.glasscanvas.app.domain.model.FontFamilyChoice.MONO,
                    customFontScale = 1.25f,
                    textAlign = com.glasscanvas.app.domain.model.TextAlignChoice.CENTER
                )
            )
        }
        advanceUntilIdle()

        vm.applySelectedStyleToAll()
        advanceUntilIdle()
        assertEquals(com.glasscanvas.app.domain.model.CardStyle.SOLID_CARD, vm.state.value.preset.theme.cardStyle)
        assertEquals(0.72f, vm.state.value.preset.theme.cardAlpha, 0.001f)
        assertEquals(14f, vm.state.value.preset.theme.cornerRadiusDp, 0.001f)
        assertEquals(0xFF34D399L, vm.state.value.preset.theme.accentArgb)
        assertTrue(vm.state.value.activeModules.all { it.styleOverride.customCardStyle == null && it.styleOverride.customAlpha == null })

        vm.applySelectedTextToAll()
        advanceUntilIdle()
        assertEquals(com.glasscanvas.app.domain.model.FontFamilyChoice.MONO, vm.state.value.preset.theme.fontFamily)
        assertEquals(1.25f, vm.state.value.preset.theme.fontScale, 0.001f)
        assertEquals(com.glasscanvas.app.domain.model.TextAlignChoice.CENTER, vm.state.value.preset.theme.textAlign)
        assertTrue(vm.state.value.activeModules.all { it.styleOverride.customFontFamily == null && it.styleOverride.textAlign == null })

        vm.mutateSelectedModule { mod ->
            mod.copy(styleOverride = mod.styleOverride.copy(customAlpha = 0.55f, customTitle = "Custom"))
        }
        advanceUntilIdle()
        assertTrue(EditorCardStyleActions.hasAnyCustomStyleOverrides(vm.state.value.preset))

        vm.resetSelectedToGlobalTheme()
        advanceUntilIdle()
        assertEquals(com.glasscanvas.app.domain.model.ModuleStyleOverride(), vm.state.value.selectedModule?.styleOverride)

        vm.mutateSelectedModule { mod ->
            mod.copy(styleOverride = mod.styleOverride.copy(customCornerRadiusDp = 8f))
        }
        advanceUntilIdle()
        vm.resetAllOverridesToGlobalTheme()
        advanceUntilIdle()
        assertFalse(EditorCardStyleActions.hasAnyCustomStyleOverrides(vm.state.value.preset))
    }

    @Test
    fun `observeSources syncs preset when repository emits newer updatedAtEpochMs`() = runTest(kotlinx.coroutines.test.UnconfinedTestDispatcher()) {
        var now = 1_000L
        val repo = PresetRepository(FakePresetDao(), FakePrefsStore(), clockMs = { now })
        val vm = EditorViewModel(repo, backgroundScope)
        vm.observeSources()
        advanceUntilIdle()

        val current = vm.state.value.preset
        val updatedModules = current.compactModules.mapIndexed { index, mod ->
            if (index == 0) mod.copy(config = mod.config.copy(weatherCity = "Tokyo")) else mod
        }
        now += 5_000L
        val externalUpdate = current.copy(compactModules = updatedModules)
        repo.savePreset(externalUpdate)
        advanceUntilIdle()

        assertEquals("Tokyo", vm.state.value.preset.compactModules.first().config.weatherCity)
    }

    @Test
    fun `ten consecutive 4px drags break cleanly past magnetic snap threshold`() = runTest {
        val vm = createVm(this)
        val mod = vm.state.value.activeModules.first()
        vm.selectModule(mod.id)
        // Place module flush against left edge (x = 0, a magnetic snap target)
        vm.mutateSelectedModule {
            it.copy(bounds = com.glasscanvas.app.domain.model.ModuleBounds(0f, 0.2f, 0.4f, 0.2f))
        }
        advanceUntilIdle()

        vm.beginGesture()
        repeat(10) {
            vm.dragSelected(4f, 0f)
        }
        val xAfter = vm.state.value.selectedModule!!.bounds.x * 1000f
        vm.endGesture()

        assertTrue("Expected accumulated 40px drag to break 16px magnetic lock, got $xAfter", xAfter > 30f)
    }

    @Test
    fun `ten consecutive 4px resizes break cleanly past magnetic snap threshold`() = runTest {
        val vm = createVm(this)
        val mod = vm.state.value.activeModules.first()
        vm.selectModule(mod.id)
        // Right edge at 500px (canvas center, a magnetic snap target)
        vm.mutateSelectedModule {
            it.copy(bounds = com.glasscanvas.app.domain.model.ModuleBounds(0.1f, 0.2f, 0.4f, 0.2f))
        }
        advanceUntilIdle()

        vm.beginGesture()
        repeat(10) {
            vm.resizeSelected(ResizeHandle.RIGHT, 4f, 0f)
        }
        val rightAfter = vm.state.value.selectedModule!!.bounds.let { (it.x + it.width) * 1000f }
        vm.endGesture()

        assertTrue("Expected accumulated 40px resize to break 16px magnetic lock at 500px, got $rightAfter", rightAfter > 530f)
    }

    @Test
    fun `applySelectedStyleToAll promotes customGlowEnabled to global theme`() = runTest {
        val vm = createVm(this)
        val mod = vm.state.value.activeModules.first()
        vm.selectModule(mod.id)
        vm.mutateSelectedModule {
            it.copy(styleOverride = it.styleOverride.copy(customGlowEnabled = true))
        }
        advanceUntilIdle()

        vm.applySelectedStyleToAll()
        advanceUntilIdle()

        assertTrue(vm.state.value.preset.theme.glowEnabled)
        assertNull(vm.state.value.selectedModule!!.styleOverride.customGlowEnabled)
    }

    @Test
    fun `applyThemePack applies matching background only when requested`() = runTest {
        val vm = createVm(this)
        val originalBg = vm.state.value.preset.background
        val pack = com.glasscanvas.app.domain.template.BuiltInThemes.all.first { it.id == "oled_obsidian" }

        vm.applyThemePack(pack, applyBackground = false)
        advanceUntilIdle()
        assertEquals(pack.theme, vm.state.value.preset.theme)
        assertEquals(originalBg, vm.state.value.preset.background)

        vm.applyThemePack(pack, applyBackground = true)
        advanceUntilIdle()
        assertEquals(pack.theme, vm.state.value.preset.theme)
        assertEquals(pack.background, vm.state.value.preset.background)
    }

    @Test
    fun `physical fold and unfold posture updates activeProfile`() = runTest {
        val vm = createVm(this)
        advanceUntilIdle()

        vm.updateDisplayProfile(
            com.glasscanvas.app.domain.model.DeviceDisplayProfile(
                activeProfile = ScreenProfile.EXPANDED,
                isFoldable = true
            )
        )
        assertEquals(ScreenProfile.EXPANDED, vm.state.value.activeProfile)

        vm.updateDisplayProfile(
            com.glasscanvas.app.domain.model.DeviceDisplayProfile(
                activeProfile = ScreenProfile.COMPACT,
                isFoldable = true
            )
        )
        assertEquals(ScreenProfile.COMPACT, vm.state.value.activeProfile)
    }

    @Test
    fun `adding and copying cards stop at the limit that import accepts`() = runTest {
        val vm = createVm(this)
        repeat(100) { vm.addModule(ModuleType.CLOCK) }
        assertEquals(64, vm.state.value.activeModules.size)
        assertTrue(vm.state.value.statusBanner!!.contains("64"))

        vm.duplicateSelected()
        advanceUntilIdle()
        assertEquals(64, vm.state.value.activeModules.size)
    }

    @Test
    fun `every card type can be added`() = runTest {
        assertEquals(ModuleType.entries.toSet(), ADDABLE_CARDS.map { it.first }.toSet())

        val vm = createVm(this)
        vm.addModule(ModuleType.WEB_SHORTCUTS)
        assertEquals("Web Shortcuts", vm.state.value.selectedModule!!.config.title)
    }

    @Test
    fun `a slider drag is one undo step and is saved once`() = runTest {
        val dao = FakePresetDao()
        val vm = createVm(this, dao)
        vm.updateTheme { it.copy(cardAlpha = 0.10f) }
        advanceUntilIdle()
        val savesBefore = dao.saveCount

        vm.beginEditGroup()
        repeat(40) { step -> vm.updateTheme { it.copy(cardAlpha = 0.20f + step * 0.01f) } }
        vm.endEditGroup()
        vm.updateTheme { it.copy(cardAlpha = 0.80f) }
        advanceUntilIdle()
        assertEquals(savesBefore + 2, dao.saveCount)
        assertEquals(0.80f, dao.getAll().single().theme.cardAlpha, 0.001f)

        vm.undo()
        assertEquals(0.10f, vm.state.value.preset.theme.cardAlpha, 0.001f)
    }

    @Test
    fun `separate taps stay separate undo steps`() = runTest {
        val vm = createVm(this)
        listOf(0.3f, 0.5f).forEach { alpha ->
            vm.beginEditGroup()
            vm.updateTheme { it.copy(cardAlpha = alpha) }
            vm.endEditGroup()
        }
        vm.undo()
        assertEquals(0.3f, vm.state.value.preset.theme.cardAlpha, 0.001f)
    }

    @Test
    fun `a deleted preset can be brought back unchanged and active`() = runTest {
        val dao = FakePresetDao()
        val vm = createVm(this, dao)
        PresetRepository(dao, FakePrefsStore()).ensureSeeded()
        vm.observeSources()
        runCurrent()
        val before = dao.getAll().toSet()
        val victim = vm.state.value.presets.last()
        vm.switchPreset(victim.id)
        runCurrent()

        vm.deletePreset(victim.id)
        runCurrent()
        assertFalse(dao.getAll().any { it.id == victim.id })
        assertNotEquals(victim.id, vm.state.value.preset.id)
        assertEquals(victim, vm.state.value.deletedPreset)

        vm.undoDeletePreset()
        runCurrent()
        assertEquals(before, dao.getAll().toSet())
        assertEquals(victim.id, vm.state.value.preset.id)
        assertNull(vm.state.value.deletedPreset)
        coroutineContext.cancelChildren()
    }

    @Test
    fun `a borrowed layout can be copied to the empty screen and edited`() = runTest {
        val vm = createVm(this)
        val source = vm.state.value.activeModules
        vm.setActiveProfile(ScreenProfile.EXPANDED)
        vm.state.value.activeModules.forEach { vm.deleteModule(it.id) }
        assertTrue(vm.state.value.showsOtherScreensLayout)

        vm.copyLayoutFromOtherScreen()
        val copied = vm.state.value.activeModules
        assertEquals(source.map { it.type to it.bounds.clamped() }, copied.map { it.type to it.bounds })
        assertTrue(source.none { s -> copied.any { it.id == s.id } })
        assertFalse(vm.state.value.showsOtherScreensLayout)

        vm.selectModule(copied.first().id)
        vm.mutateSelectedModule { it.copy(locked = true) }
        assertEquals(source, vm.state.value.preset.modulesFor(ScreenProfile.COMPACT))

        vm.undo()
        vm.undo()
        assertTrue(vm.state.value.showsOtherScreensLayout)
    }

    @Test
    fun `an empty preset offers no layout to copy`() = runTest {
        val vm = createVm(this)
        ScreenProfile.entries.forEach { profile ->
            vm.setActiveProfile(profile)
            vm.state.value.activeModules.forEach { vm.deleteModule(it.id) }
        }
        assertFalse(vm.state.value.showsOtherScreensLayout)
    }

    @Test
    fun `an edit on a full disk stays on screen and is saved once there is room`() = runTest {
        val dao = FakePresetDao()
        val vm = createVm(this, dao)
        dao.isDiskFull = true
        vm.updateTheme { it.copy(cardAlpha = 0.77f) }
        runCurrent()
        assertEquals(EditorViewModel.SAVE_FAILED, vm.state.value.statusBanner)
        vm.updateTheme { it.copy(cardAlpha = 0.78f) }
        advanceTimeBy(25_000L)
        assertEquals(0.78f, vm.state.value.preset.theme.cardAlpha, 0.001f)
        assertTrue(dao.getAll().isEmpty())

        dao.isDiskFull = false
        advanceUntilIdle()
        assertEquals(0.78f, dao.getAll().single().theme.cardAlpha, 0.001f)
    }

    @Test
    fun `preset actions on a full disk report it instead of crashing`() = runTest {
        val dao = FakePresetDao()
        val vm = createVm(this, dao)
        vm.updateTheme { it.copy(cardAlpha = 0.5f) }
        advanceUntilIdle()
        dao.isDiskFull = true
        vm.duplicateCurrentPreset()
        advanceUntilIdle()
        assertEquals(EditorViewModel.STORAGE_FAILED, vm.state.value.statusBanner)
        vm.importPresetJson(PresetJsonCodec.encode(vm.state.value.preset))
        advanceUntilIdle()
        assertTrue(vm.state.value.statusBanner!!.contains("storage"))
        assertEquals(1, dao.getAll().size)
    }

    @Test
    fun `messages that ask for action stay up longer`() {
        assertEquals(3_200L, bannerDurationMs("Restored One UI Glass", hasUndo = false))
        assertEquals(6_500L, bannerDurationMs(EditorViewModel.SAVE_FAILED, hasUndo = false))
        assertEquals(6_500L, bannerDurationMs(EditorViewModel.STORAGE_FAILED, hasUndo = false))
        assertEquals(8_000L, bannerDurationMs("Deleted Copy", hasUndo = true))
    }

    @Test
    fun `the editor waits for the saved preset instead of showing the default one`() = runTest {
        val dao = FakePresetDao()
        val vm = EditorViewModel(PresetRepository(dao, FakePrefsStore()), backgroundScope)
        assertFalse(vm.state.value.isPresetLoaded)

        PresetRepository(dao, FakePrefsStore()).ensureSeeded()
        vm.observeSources()
        runCurrent()

        assertTrue(vm.state.value.isPresetLoaded)
        assertEquals(dao.getAll().first().id, vm.state.value.preset.id)
    }

    @Test
    fun `the editor opens with the default preset when the saved one never arrives`() = runTest {
        val unreadable = object : PresetDao by FakePresetDao() {
            override fun observeAll(): Flow<List<PresetEntity>> = MutableStateFlow(emptyList())
        }
        val vm = EditorViewModel(PresetRepository(unreadable, FakePrefsStore()), backgroundScope)
        vm.observeSources()
        runCurrent()
        assertFalse(vm.state.value.isPresetLoaded)

        advanceTimeBy(3_001L)
        assertTrue(vm.state.value.isPresetLoaded)
    }
}
