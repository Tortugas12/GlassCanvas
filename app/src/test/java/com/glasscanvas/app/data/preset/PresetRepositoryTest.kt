package com.glasscanvas.app.data.preset

import com.glasscanvas.app.data.db.PresetDao
import com.glasscanvas.app.data.db.PresetEntity
import com.glasscanvas.app.data.prefs.DisplayPreferencesStore
import com.glasscanvas.app.data.prefs.EditorDisplayPrefsSnapshot
import com.glasscanvas.app.domain.model.DisplayMetricsSnapshot
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.template.BuiltInTemplates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetRepositoryTest {

    @Test
    fun ensureSeeded_populatesAllFourBuiltInTemplatesAndSelectsFirst() = runTest {
        val dao = FakePresetDao()
        val prefs = FakeDisplayPreferencesStore()
        val repo = PresetRepository(dao, prefs, clockMs = { 1000L })

        val seeded = repo.ensureSeeded()

        assertEquals(4, seeded.size)
        assertEquals(BuiltInTemplates.ONE_UI_GLASS_ID, prefs.getActivePresetId())
        assertEquals(BuiltInTemplates.ONE_UI_GLASS_ID, repo.activePresetFlow.first()?.id)

        // Second call is idempotent
        val second = repo.ensureSeeded()
        assertEquals(4, second.size)
    }

    @Test
    fun duplicatePreset_createsEditableCopyWithUniqueId() = runTest {
        val dao = FakePresetDao()
        val prefs = FakeDisplayPreferencesStore()
        var counter = 0
        val repo = PresetRepository(
            presetDao = dao,
            preferences = prefs,
            clockMs = { 2000L },
            idGenerator = { "copy-${++counter}" }
        )
        repo.ensureSeeded()

        val duplicated = repo.duplicatePreset(BuiltInTemplates.AURORA_HUD_ID, "My Aurora")

        assertNotNull(duplicated)
        assertEquals("copy-1", duplicated!!.id)
        assertEquals("My Aurora", duplicated.name)
        assertFalse(duplicated.isBuiltIn)
        assertEquals(5, dao.count())
    }

    @Test
    fun deleteActivePreset_switchesToRemainingPresetAndReSeedsIfLastDeleted() = runTest {
        val dao = FakePresetDao()
        val prefs = FakeDisplayPreferencesStore()
        val repo = PresetRepository(dao, prefs, clockMs = { 3000L })
        repo.ensureSeeded()

        val initialActive = prefs.getActivePresetId()!!
        val nextActive = repo.deletePreset(initialActive)

        assertNotNull(nextActive)
        assertNotEquals(initialActive, nextActive!!.id)
        assertEquals(nextActive.id, prefs.getActivePresetId())

        // Delete all remaining presets -> repository must guarantee non-empty fallback
        val remainingIds = dao.getAll().map { it.id }
        var lastFallback = nextActive
        for (id in remainingIds) {
            lastFallback = repo.deletePreset(id)!!
        }
        assertEquals(1, dao.count())
        assertEquals(BuiltInTemplates.ONE_UI_GLASS_ID, lastFallback.id)
        assertEquals(BuiltInTemplates.ONE_UI_GLASS_ID, prefs.getActivePresetId())
    }

    @Test
    fun importAndExportJson_handlesIdCollisionGracefully() = runTest {
        val dao = FakePresetDao()
        val prefs = FakeDisplayPreferencesStore()
        val repo = PresetRepository(
            presetDao = dao,
            preferences = prefs,
            clockMs = { 4000L },
            idGenerator = { "imported-unique" }
        )
        repo.ensureSeeded()

        val exported = repo.exportJson(BuiltInTemplates.ONE_UI_GLASS_ID)
        assertNotNull(exported)

        val result = repo.importJson(exported!!, activate = true)
        assertTrue(result is PresetDecodeResult.Success)
        val imported = (result as PresetDecodeResult.Success).preset
        assertEquals("imported-unique", imported.id)
        assertEquals("imported-unique", prefs.getActivePresetId())
    }

    private class FakePresetDao : PresetDao {
        private val items = MutableStateFlow<LinkedHashMap<String, PresetEntity>>(linkedMapOf())

        override fun observeAll(): Flow<List<PresetEntity>> = items.map { it.values.toList() }

        override suspend fun getAll(): List<PresetEntity> = items.value.values.toList()

        override suspend fun getById(id: String): PresetEntity? = items.value[id]

        override suspend fun count(): Int = items.value.size

        override suspend fun upsert(entity: PresetEntity) {
            val copy = LinkedHashMap(items.value)
            copy[entity.id] = entity
            items.value = copy
        }

        override suspend fun upsertAll(entities: List<PresetEntity>) {
            val copy = LinkedHashMap(items.value)
            entities.forEach { copy[it.id] = it }
            items.value = copy
        }

        override suspend fun deleteById(id: String) {
            val copy = LinkedHashMap(items.value)
            copy.remove(id)
            items.value = copy
        }
    }

    private class FakeDisplayPreferencesStore : DisplayPreferencesStore {
        private val state = MutableStateFlow(EditorDisplayPrefsSnapshot())

        override val snapshotFlow: Flow<EditorDisplayPrefsSnapshot> = state
        override val activePresetIdFlow: Flow<String?> = state.map { it.activePresetId }

        override suspend fun getActivePresetId(): String? = state.value.activePresetId

        override suspend fun setActivePresetId(presetId: String) {
            state.value = state.value.copy(activePresetId = presetId)
        }

        override suspend fun recordObservedMetrics(
            profile: ScreenProfile,
            metrics: DisplayMetricsSnapshot
        ) {
            state.value = when (profile) {
                ScreenProfile.COMPACT -> state.value.copy(compactMetrics = metrics)
                ScreenProfile.EXPANDED -> state.value.copy(expandedMetrics = metrics)
            }
        }

        override suspend fun setGridSettings(enabled: Boolean, stepDp: Float) {
            state.value = state.value.copy(gridEnabled = enabled, gridStepDp = stepDp)
        }

        override suspend fun setShowSafeAreaGuides(show: Boolean) {
            state.value = state.value.copy(showSafeAreaGuides = show)
        }
    }

    @Test
    fun duplicatePreset_numbersCopiesInsteadOfRepeatingTheWord() = runTest {
        var counter = 0
        val repo = PresetRepository(
            presetDao = FakePresetDao(),
            preferences = FakeDisplayPreferencesStore(),
            idGenerator = { "copy-${++counter}" }
        )
        repo.ensureSeeded()
        val original = repo.getById(BuiltInTemplates.AURORA_HUD_ID)!!

        val first = repo.duplicatePreset(original.id)!!
        val second = repo.duplicatePreset(first.id)!!
        val third = repo.duplicatePreset(original.id)!!

        assertEquals(
            listOf("${original.name} Copy", "${original.name} Copy 2", "${original.name} Copy 3"),
            listOf(first.name, second.name, third.name)
        )
        // Names piled up by earlier versions are tidied too.
        assertEquals("Night Copy", nextCopyName("Night Copy Copy Copy", emptySet()))
    }
}
