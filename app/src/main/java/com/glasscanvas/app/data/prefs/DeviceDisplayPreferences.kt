package com.glasscanvas.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.glasscanvas.app.data.retryOnStorageFailure
import com.glasscanvas.app.data.storageWrite
import com.glasscanvas.app.domain.model.DisplayMetricsSnapshot
import com.glasscanvas.app.domain.model.ScreenProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.glassCanvasPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "glasscanvas_display_prefs"
)

data class EditorDisplayPrefsSnapshot(
    val activePresetId: String? = null,
    val compactMetrics: DisplayMetricsSnapshot? = null,
    val expandedMetrics: DisplayMetricsSnapshot? = null,
    val gridEnabled: Boolean = false,
    val gridStepDp: Float = 16f,
    val showSafeAreaGuides: Boolean = true,
    val pinnedMediaPackages: List<String> = emptyList(),
    val hiddenMediaPackages: Set<String> = emptySet(),
    val lastMediaPackage: String? = null
)

interface DisplayPreferencesStore {
    val snapshotFlow: Flow<EditorDisplayPrefsSnapshot>
    val activePresetIdFlow: Flow<String?>
    suspend fun getActivePresetId(): String?
    suspend fun setActivePresetId(presetId: String)
    suspend fun recordObservedMetrics(profile: ScreenProfile, metrics: DisplayMetricsSnapshot)
    suspend fun setGridSettings(enabled: Boolean, stepDp: Float)
    suspend fun setShowSafeAreaGuides(show: Boolean)
    suspend fun setPinnedMediaPackages(packages: List<String>) {}
    suspend fun setHiddenMediaPackages(packages: Set<String>) {}
    suspend fun setLastMediaPackage(packageName: String?) {}
}

class DeviceDisplayPreferences(
    private val dataStore: DataStore<Preferences>
) : DisplayPreferencesStore {

    constructor(context: Context) : this(context.applicationContext.glassCanvasPrefsDataStore)

    private val json = Json { ignoreUnknownKeys = true }

    override val snapshotFlow: Flow<EditorDisplayPrefsSnapshot> = dataStore.data.map { prefs ->
        EditorDisplayPrefsSnapshot(
            activePresetId = prefs[KEY_ACTIVE_PRESET_ID],
            compactMetrics = prefs[KEY_COMPACT_METRICS]?.let(::decodeMetrics),
            expandedMetrics = prefs[KEY_EXPANDED_METRICS]?.let(::decodeMetrics),
            gridEnabled = prefs[KEY_GRID_ENABLED] ?: false,
            gridStepDp = prefs[KEY_GRID_STEP_DP] ?: DEFAULT_GRID_STEP_DP,
            showSafeAreaGuides = prefs[KEY_SHOW_SAFE_AREA_GUIDES] ?: true,
            pinnedMediaPackages = prefs[KEY_PINNED_MEDIA_PACKAGES]?.let(::decodeStringList).orEmpty(),
            hiddenMediaPackages = prefs[KEY_HIDDEN_MEDIA_PACKAGES].orEmpty(),
            lastMediaPackage = prefs[KEY_LAST_MEDIA_PACKAGE]
        )
    }.retryOnStorageFailure()

    override val activePresetIdFlow: Flow<String?> = snapshotFlow.map { it.activePresetId }

    override suspend fun getActivePresetId(): String? = activePresetIdFlow.first()

    override suspend fun setActivePresetId(presetId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_PRESET_ID] = presetId
        }
    }

    override suspend fun recordObservedMetrics(
        profile: ScreenProfile,
        metrics: DisplayMetricsSnapshot
    ) {
        if (!metrics.isValid) return
        val encoded = json.encodeToString(metrics)
        editIfPossible { prefs ->
            when (profile) {
                ScreenProfile.COMPACT -> prefs[KEY_COMPACT_METRICS] = encoded
                ScreenProfile.EXPANDED -> prefs[KEY_EXPANDED_METRICS] = encoded
            }
        }
    }

    override suspend fun setGridSettings(enabled: Boolean, stepDp: Float) {
        editIfPossible { prefs ->
            prefs[KEY_GRID_ENABLED] = enabled
            prefs[KEY_GRID_STEP_DP] = stepDp.coerceIn(4f, 64f)
        }
    }

    override suspend fun setShowSafeAreaGuides(show: Boolean) {
        editIfPossible { prefs ->
            prefs[KEY_SHOW_SAFE_AREA_GUIDES] = show
        }
    }

    override suspend fun setPinnedMediaPackages(packages: List<String>) {
        val cleaned = packages.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        editIfPossible { prefs ->
            prefs[KEY_PINNED_MEDIA_PACKAGES] = json.encodeToString(cleaned)
        }
    }

    override suspend fun setHiddenMediaPackages(packages: Set<String>) {
        val cleaned = packages.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        editIfPossible { prefs ->
            prefs[KEY_HIDDEN_MEDIA_PACKAGES] = cleaned
        }
    }

    override suspend fun setLastMediaPackage(packageName: String?) {
        val cleaned = packageName?.trim()?.takeIf { it.isNotBlank() }
        editIfPossible { prefs ->
            if (cleaned == null) {
                prefs.remove(KEY_LAST_MEDIA_PACKAGE)
            } else {
                prefs[KEY_LAST_MEDIA_PACKAGE] = cleaned
            }
        }
    }

    /** These can all be set again, so a full disk must not take the wallpaper down over them. */
    private suspend fun editIfPossible(transform: (MutablePreferences) -> Unit) {
        storageWrite { dataStore.edit { transform(it) } }
    }

    private fun decodeMetrics(raw: String): DisplayMetricsSnapshot? = runCatching {
        json.decodeFromString<DisplayMetricsSnapshot>(raw)
    }.getOrNull()?.takeIf { it.isValid }

    private fun decodeStringList(raw: String): List<String> = runCatching {
        json.decodeFromString<List<String>>(raw)
    }.getOrDefault(emptyList())

    companion object {
        private const val DEFAULT_GRID_STEP_DP = 16f
        private val KEY_ACTIVE_PRESET_ID = stringPreferencesKey("active_preset_id")
        private val KEY_COMPACT_METRICS = stringPreferencesKey("compact_metrics_json")
        private val KEY_EXPANDED_METRICS = stringPreferencesKey("expanded_metrics_json")
        private val KEY_GRID_ENABLED = booleanPreferencesKey("grid_enabled")
        private val KEY_GRID_STEP_DP = floatPreferencesKey("grid_step_dp")
        private val KEY_SHOW_SAFE_AREA_GUIDES = booleanPreferencesKey("show_safe_area_guides")
        private val KEY_PINNED_MEDIA_PACKAGES = stringPreferencesKey("pinned_media_packages_json")
        private val KEY_HIDDEN_MEDIA_PACKAGES = stringSetPreferencesKey("hidden_media_packages")
        private val KEY_LAST_MEDIA_PACKAGE = stringPreferencesKey("last_media_package")
    }
}
