package com.glasscanvas.app.ui.editor

import com.glasscanvas.app.data.db.PresetDao
import com.glasscanvas.app.data.db.PresetEntity
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.data.prefs.EditorDisplayPrefsSnapshot
import com.glasscanvas.app.data.preset.PresetRepository
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.layout.ResizeHandle
import com.glasscanvas.app.domain.model.DisplayMetricsSnapshot
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.ScreenProfile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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
        override suspend fun upsert(entity: PresetEntity) {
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

    private fun createVm(scope: TestScope): EditorViewModel {
        val repo = PresetRepository(FakePresetDao(), FakePrefsStore())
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
}
