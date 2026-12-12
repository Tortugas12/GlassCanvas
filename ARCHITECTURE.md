# GlassCanvas Architecture

GlassCanvas separates its live wallpaper rendering engine, telemetry/OS-integration layer, persistence layer, and translucent overlay popups into clean unidirectional modules.

---

## High-Level Layers

1. **Domain Layer (`com.glasscanvas.app.domain`)**
   - `model/ModuleModels.kt`: Serializable models for `ModuleInstance`, `ModuleType` (including `GLOBAL_SEARCH`), `ModuleBounds`, `ModuleStyleOverride`, `ModuleConfig` (`dockColumns`, `dockRows`, `showDockLabels`, `weatherIconStyle`, `statsDisplayStyle`, `showBattery`, `popupEnabled`, `searchPlaceholder`), `DockItem` (`APP`, `SHORTCUT`, `UTILITY`, `FOLDER`, `QS_TILE`), and `UtilityAction` (hardware toggles + popup launchers).
   - `model/PresetModels.kt`: Preset, Theme (`glowEnabled`), and Background (`OLED_PURE_BLACK`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`, etc.) configurations.
   - `layout/SnapEngine.kt` & `ProfileClassifier.kt`: Pure-Kotlin magnetic/grid snapping and foldable/tablet profile classification (`COMPACT` / `EXPANDED`).
   - `template/BuiltInTemplates.kt` & `BuiltInThemes.kt`: Seeded layouts and 8 curated Theme Studio packs.

2. **Persistence Layer (`com.glasscanvas.app.data`)**
   - `db/GlassCanvasDatabase.kt`: Room 3 database configured with `AndroidSQLiteDriver()` storing JSON-serialized presets.
   - `prefs/DeviceDisplayPreferences.kt`: Active preset ID and display profile preferences.
   - `prefs/PinnedNotesStore.kt`: DataStore-backed checklist & pinned notes for `NotesSheetActivity`.
   - `prefs/BatteryHistoryStore.kt`: Lightweight DataStore ring buffer (up to 144 samples, 24-hour sliding window) powering the Battery Manager usage graph.

3. **Telemetry & OS Integration Layer (`com.glasscanvas.app.data.telemetry`)**
   - `TelemetryHub.kt`: Aggregates live `WeatherState`, `SystemStatsSnapshot`, `MediaState`, `Notifications`, and `SystemToggleStateSnapshot` into a single `StateFlow<TelemetrySnapshot>`.
   - `SystemToggleStateTracker.kt`: Tracks live ON/OFF state for Wi-Fi, Bluetooth, Flashlight, VPN (`TRANSPORT_VPN`), DND, Location, Auto-Rotate, Power Saving, Airplane Mode, and Sound/Mute via visible-only `BroadcastReceiver`s and `ConnectivityManager.NetworkCallback` for instant tile updates even on static/OLED wallpapers.
   - `ShizukuBridge.kt`: Optional privileged shell bridge (`dev.rikka.shizuku:api:13.1.5`) using guarded reflection for `newProcess()` with hard timeouts; falls back cleanly to standard Android actions when Shizuku is unavailable or unauthorized.
   - `QsTileScanner.kt`: Discovers installed `android.service.quicksettings.action.QS_TILE` services via `<queries>` and extracts their monochrome icons and labels.
   - `DockUtilityExecutor.kt` & `QuickDockResolver.kt`: Executes hardware toggles (Shizuku-first + standard Android fallback), 3rd-party QS tiles, apps, web shortcuts, nested folders, and tap-origin overlay sheets.
   - `GlobalSearchEngine.kt`: Provides fuzzy launchable app search, `MediaStore` + optional `MANAGE_EXTERNAL_STORAGE` file search, Chrome web search / direct URL launching, recent query history, and a pure-Kotlin instant math evaluator.
   - `MediaSessionController.kt`, `InstalledMediaAppScanner.kt`, `MediaBackgroundWaker.kt`: RainDroid-parity multi-source media switching and background warm-up.

4. **Wallpaper Engine & Renderers (`com.glasscanvas.app.engine`)**
   - `GlassWallpaperService.kt`: Hardware-accelerated `WallpaperService` with strict touch-leak guards, on-demand `Choreographer` loop (paused on static/OLED backgrounds), per-card `popupEnabled` enforcement, `DockOverflow` routing, and tap-origin coordinate forwarding.
   - `CanvasSceneRenderer.kt` & `GlassCardRenderer.kt`: Renders AGSL shaders / OLED backgrounds, per-card cached `RenderNode` glass blur, and optional Accent Rim Glow.
   - `ModuleContentRenderer.kt`: Draws all module types including text-pinned Weather icons (`VECTOR`/`EMOJI`/`NONE`), System Monitor (`BARS`/`RINGS` + `showBattery`), Quick Dock (`DockGridLayout` with explicit `Columns`×`Rows`, centered last row, optional labels, and `+N` overflow pill), 2×2 folder previews, and `GLOBAL_SEARCH`.
   - `UtilityIconRenderer.kt` & `WeatherSymbolRenderer.kt`: Pure Canvas vector renderers for One UI–style circular monochrome active/inactive tiles and multi-layered WMO weather symbols.
   - `WallpaperHitTester.kt`: Resolves hit targets (`MediaControl`, `DockSlot`, `DockOverflow`, `ModuleBody`) and computes `DockGridLayout` with tappable-floor auto-reduction.

5. **Editor & Translucent Overlay Sheets (`com.glasscanvas.app.ui`)**
   - `editor/`: `EditorActivity`, `EditorViewModel` (unsnapped `rawGestureRect` drag/resize breakout), `FloatingToolPill`, 3-tab Card Design Menu (`ModuleEditorTabs.kt`), `DockItemsEditorSection.kt` (Apps, Shortcuts, Utilities, QS Tiles, Folders + Shizuku status), `MediaSourcesEditorSection.kt`, `ThemePopup.kt`, `BackgroundPopup.kt`, `ColorHuePickerSection.kt`.
   - `sheets/`: Isolated `com.glasscanvas.app.overlay` translucent activities (`MediaHubSheetActivity`, `WeatherForecastSheetActivity`, `NotificationsSheetActivity`, `SystemStatsSheetActivity`, `BatterySheetActivity`, `ClockDetailSheetActivity`, `NotesSheetActivity`, `FolderSheetActivity`, `SearchSheetActivity`) sharing `SheetThemeChrome` tap-origin zoom animations.
