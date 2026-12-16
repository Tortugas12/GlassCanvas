# GlassCanvas Architecture

GlassCanvas separates its live wallpaper rendering engine, telemetry/OS-integration layer, persistence layer, and translucent overlay popups into clean unidirectional modules.

## High-Level Layers

1. **Domain Layer (`com.glasscanvas.app.domain`)**
   - `model/ModuleModels.kt` & `PresetModels.kt`: Serializable models for modules, bounds, style overrides, dock items (`APP`, `SHORTCUT`, `UTILITY`, `FOLDER`, `QS_TILE`), themes (`useDarkGlass`, `glowEnabled`), and backgrounds (`OLED_PURE_BLACK`, `MESH_GRADIENT`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`, etc.).
   - `layout/SnapEngine.kt` & `ProfileClassifier.kt`: Pure-Kotlin magnetic/grid snapping, `COMPACT`/`EXPANDED` classification, and `ProfileFallbackProjector` (wired into both `CanvasSceneRenderer` and `GlassWallpaperService`).

2. **Persistence Layer (`com.glasscanvas.app.data`)**
   - `db/GlassCanvasDatabase.kt`: Room 3 database with `AndroidSQLiteDriver()`.
   - `preset/PresetRepository.kt`: Exposes both `activePresetFlow` and an eagerly shared hot `activePresetStateFlow` (`StateFlow<PresetConfig?>`) so overlay sheets render frame 0 from memory with zero cold DB/JSON latency.
   - `prefs/DeviceDisplayPreferences.kt`, `PinnedNotesStore.kt`, and `BatteryHistoryStore.kt` (24h ring buffer).

3. **Telemetry & OS Integration Layer (`com.glasscanvas.app.data.telemetry`)**
   - `TelemetryHub.kt`: Combines `activePresetFlow` with `displayInspector.profileFlow` to prioritize active-profile Weather targets alongside live system stats, media, notifications, and toggle states.
   - `CalendarRepository.kt`: Queries `CalendarContract.Calendars` and `CalendarContract.Instances` (`READ_CALENDAR`) with UTC-safe `CalendarDateMapper`.
   - `MediaSessionController.kt`: Multi-source media switching, live position interpolation, `seekTo()`, and `seekBy(-15s / +15s)`.
   - `SystemToggleStateTracker.kt` (`RECEIVER_NOT_EXPORTED`), `ShizukuBridge.kt` (explicit ProGuard keep rules in `proguard-rules.pro`), `QsTileScanner.kt`, `DockUtilityExecutor.kt`, `QuickDockResolver.kt` (sanitized URI intents + pending-launch lock), and `GlobalSearchEngine.kt` (`MediaStore` + `FileProvider`-backed external storage BFS search + calculator).

4. **Wallpaper Engine & Renderers (`com.glasscanvas.app.engine`)**
   - `GlassWallpaperService.kt`: Hardware-canvas live wallpaper engine with calibrated `onZoomChanged` (`0.15f` threshold + `200 ms` settle), `onOffsetsChanged` (`120 ms` swipe-settle), `ACTION_DOWN`/`ACTION_UP`-only Home Guard IPC, and launch-time Choreographer pause to prevent main-thread contention when opening popups.
   - `ForegroundOverlayTracker.kt`: Reference-counted overlay tracker with auto-expiring `markLaunchPending()` (`1,200 ms`), post-close settle window (`150 ms`), and state-change listeners.
   - `HomeScreenGuardTracker.kt` & `GlassHomeGuardAccessibilityService.kt`: Opt-in `TYPE_WINDOW_STATE_CHANGED` + `TYPE_WINDOWS_CHANGED` (`flagRetrieveInteractiveWindows` + `flagReportViewIds`) classifier that ignores `selfPackage`, verifies live interactive `AccessibilityWindowInfo` metadata and targeted launcher container view IDs (`apps_screen`, `vertical_applist_container`, `folder_container`, `open_folder_cell_layout`, `gesture_control_layout`, `recentContainer`, `home_screen`, plus AOSP/Pixel equivalents — never inspecting non-launcher view trees or text content), self-heals stale blocked state on bare home workspace, and fails open to Layer 1 zoom/scroll guards when disabled.
   - `CanvasSceneRenderer.kt`, `GlassCardRenderer.kt`, `ModuleContentRenderer.kt`, `AgslShaders.kt`, `UtilityIconRenderer.kt`, `WeatherSymbolRenderer.kt`, `WallpaperHitTester.kt`.

5. **Editor & Translucent Overlay Sheets (`com.glasscanvas.app.ui`)**
   - `editor/`: `EditorActivity` (`adjustResize`), lifecycle-aware `EditorViewModel : ViewModel`, idle-gated `LiveCanvasSurface`, bottom-right anchored `FloatingToolPill`, IME-aware `GlassPopupContainer`, `PresetsPopup.kt` (with 3-state Accessibility Home Guard status banner distinguishing `ACTIVE`, `NEEDS_REENABLE` after APK updates, and `OFF`), `ApplyWallpaperHelper.kt`, 3-tab `ModuleEditorTabs.kt`, `DockItemsEditorSection.kt`, `ThemePopup.kt`, `BackgroundPopup.kt`.
   - `sheets/`: Isolated `com.glasscanvas.app.overlay` translucent activities sharing `SheetThemeChrome.kt` (`prepareTranslucentSheetWindow()` clearing API 34+ open transitions, single-pass Compose backdrop scrim with `backgroundDimEnabled="false"`, snappy 140 ms enter / 100 ms exit, adaptive `82%` height cap, and `.imePadding()` lift/recenter).
