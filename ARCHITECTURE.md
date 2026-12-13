# GlassCanvas Architecture

GlassCanvas separates its live wallpaper rendering engine, telemetry/OS-integration layer, persistence layer, and translucent overlay popups into clean unidirectional modules.

---

## High-Level Layers

1. **Domain Layer (`com.glasscanvas.app.domain`)**
   - `model/ModuleModels.kt` & `PresetModels.kt`: Serializable models for modules, bounds, style overrides, dock items (`APP`, `SHORTCUT`, `UTILITY`, `FOLDER`, `QS_TILE`), themes (`useDarkGlass`, `glowEnabled`), and backgrounds (`OLED_PURE_BLACK`, `MESH_GRADIENT`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`, etc.).
   - `layout/SnapEngine.kt` & `ProfileClassifier.kt`: Pure-Kotlin magnetic/grid snapping, `COMPACT`/`EXPANDED` classification, and `ProfileFallbackProjector` (wired into both `CanvasSceneRenderer` and `GlassWallpaperService`).

2. **Persistence Layer (`com.glasscanvas.app.data`)**
   - `db/GlassCanvasDatabase.kt`: Room 3 database with `AndroidSQLiteDriver()`.
   - `prefs/DeviceDisplayPreferences.kt`, `PinnedNotesStore.kt`, and `BatteryHistoryStore.kt` (24h ring buffer).

3. **Telemetry & OS Integration Layer (`com.glasscanvas.app.data.telemetry`)**
   - `TelemetryHub.kt`: Combines `activePresetFlow` with `displayInspector.profileFlow` to prioritize active-profile Weather targets alongside live system stats, media, notifications, and toggle states.
   - `CalendarRepository.kt`: Queries `CalendarContract.Calendars` and `CalendarContract.Instances` (`READ_CALENDAR`) with UTC-safe `CalendarDateMapper`.
   - `MediaSessionController.kt`: Multi-source media switching, live position interpolation, `seekTo()`, and `seekBy(-15s / +15s)`.
   - `SystemToggleStateTracker.kt` (`RECEIVER_NOT_EXPORTED`), `ShizukuBridge.kt` (explicit ProGuard keep rules in `proguard-rules.pro`), `QsTileScanner.kt`, `DockUtilityExecutor.kt`, `QuickDockResolver.kt` (sanitized URI intents), and `GlobalSearchEngine.kt` (`MediaStore` + `FileProvider`-backed external storage BFS search + calculator).

4. **Wallpaper Engine & Renderers (`com.glasscanvas.app.engine`)**
   - `GlassWallpaperService.kt`, `CanvasSceneRenderer.kt` (with negative-caching for invalid `CUSTOM_IMAGE` URIs), `GlassCardRenderer.kt` (light/dark specular borders, skips blur on solid/OLED backgrounds), `ModuleContentRenderer.kt` (reset-alpha album-art scrim, light/dark tracks), `AgslShaders.kt` (`ORGANIC_MESH`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`), `UtilityIconRenderer.kt`, `WeatherSymbolRenderer.kt`, `WallpaperHitTester.kt`.

5. **Editor & Translucent Overlay Sheets (`com.glasscanvas.app.ui`)**
   - `editor/`: `EditorActivity` (`adjustResize`), lifecycle-aware `EditorViewModel : ViewModel` (preserving Undo/Redo and tracking physical fold/unfold transitions), idle-gated `LiveCanvasSurface`, bottom-right anchored `FloatingToolPill`, IME-aware `GlassPopupContainer`, 3-tab `ModuleEditorTabs.kt`, `DockItemsEditorSection.kt`, `ThemePopup.kt` (luminance-aware preview text), `BackgroundPopup.kt`.
   - `sheets/`: Isolated `com.glasscanvas.app.overlay` translucent activities sharing `SheetThemeChrome.kt` (light/dark glass chrome, adaptive `82%` screen height cap, tap-origin zoom, and `.imePadding()` lift/recenter), including in-sheet nested folder navigation in `FolderSheetActivity`, scrollable `MediaHubSheetActivity`, `rememberSaveable` drafts in `NotesSheetActivity`, and begin/end Calendar extras in `ClockDetailSheetActivity`.
