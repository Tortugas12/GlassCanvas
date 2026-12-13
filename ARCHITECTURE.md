# GlassCanvas Architecture

GlassCanvas separates its live wallpaper rendering engine, telemetry/OS-integration layer, persistence layer, and translucent overlay popups into clean unidirectional modules.

---

## High-Level Layers

1. **Domain Layer (`com.glasscanvas.app.domain`)**
   - `model/ModuleModels.kt`: Serializable models for `ModuleInstance`, `ModuleType` (including `GLOBAL_SEARCH`), `ModuleBounds`, `ModuleStyleOverride`, `ModuleConfig` (`dockColumns`, `dockRows`, `showDockLabels`, `weatherIconStyle`, `statsDisplayStyle`, `showBattery`, `popupEnabled`, `searchPlaceholder`, `useAlbumArtBackground`), `DockItem` (`APP`, `SHORTCUT`, `UTILITY`, `FOLDER`, `QS_TILE`), and `UtilityAction`.
   - `model/PresetModels.kt`: Preset, Theme (`glowEnabled`), and Background (`OLED_PURE_BLACK`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`, etc.) configurations.
   - `layout/SnapEngine.kt` & `ProfileClassifier.kt`: Pure-Kotlin magnetic/grid snapping and foldable/tablet profile classification (`COMPACT` / `EXPANDED`).

2. **Persistence Layer (`com.glasscanvas.app.data`)**
   - `db/GlassCanvasDatabase.kt`: Room 3 database configured with `AndroidSQLiteDriver()` storing JSON-serialized presets.
   - `prefs/DeviceDisplayPreferences.kt`, `PinnedNotesStore.kt`, and `BatteryHistoryStore.kt` (24-hour battery ring buffer).

3. **Telemetry & OS Integration Layer (`com.glasscanvas.app.data.telemetry`)**
   - `TelemetryHub.kt`: Aggregates `WeatherState`, `SystemStatsSnapshot`, `MediaState`, `Notifications`, and `SystemToggleStateSnapshot` into `StateFlow<TelemetrySnapshot>`.
   - `CalendarRepository.kt`: Queries Android `CalendarContract.Calendars` and `CalendarContract.Instances` (`READ_CALENDAR`) with UTC-safe `CalendarDateMapper` for all-day spans.
   - `MediaSessionController.kt`: RainDroid-parity multi-source media switching, background warm-up, live playback position interpolation (`interpolatedPositionMs`), `seekTo()`, and `seekBy(-15s / +15s)`.
   - `SystemToggleStateTracker.kt`, `ShizukuBridge.kt`, `QsTileScanner.kt`, `DockUtilityExecutor.kt`, `QuickDockResolver.kt`, `GlobalSearchEngine.kt`.

4. **Wallpaper Engine & Renderers (`com.glasscanvas.app.engine`)**
   - `GlassWallpaperService.kt`, `CanvasSceneRenderer.kt`, `GlassCardRenderer.kt`, `ModuleContentRenderer.kt` (including center-cropped album art background + readability scrim for `MEDIA_PLAYER`), `UtilityIconRenderer.kt`, `WeatherSymbolRenderer.kt`, `WallpaperHitTester.kt`.

5. **Editor & Translucent Overlay Sheets (`com.glasscanvas.app.ui`)**
   - `editor/`: `EditorActivity`, `EditorViewModel`, `FloatingToolPill`, 3-tab `ModuleEditorTabs.kt`, `DockItemsEditorSection.kt`, `MediaSourcesEditorSection.kt`, `ThemePopup.kt`, `BackgroundPopup.kt`, `ColorHuePickerSection.kt`.
   - `sheets/`: Isolated `com.glasscanvas.app.overlay` translucent activities (`MediaHubSheetActivity`, `WeatherForecastSheetActivity`, `NotificationsSheetActivity`, `SystemStatsSheetActivity`, `BatterySheetActivity`, `ClockDetailSheetActivity`, `NotesSheetActivity`, `FolderSheetActivity`, `SearchSheetActivity`) sharing `SheetThemeChrome.kt` with tap-origin zoom animations and universal IME-aware `.imePadding()` lift & recenter behavior.
