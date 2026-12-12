# GlassCanvas Architecture

## 1. Core Architectural Principle: One Shared Renderer

GlassCanvas eliminates Compose-vs-Glance parity drift by rendering the **exact same `CanvasSceneRenderer`** in both:
1. **`GlassWallpaperService.Engine`** (system live wallpaper surface via `SurfaceHolder.lockHardwareCanvas()`), and
2. **`LiveCanvasSurface`** inside the unified 1:1 full-screen Jetpack Compose editor (`EditorActivity`).

Every module's geometry, typography, per-card frosted-glass blur, Accent Rim Glow, custom vector weather symbols, AGSL shader backdrop, dock icons/mini-folder previews, and safe-area layout is rendered identically on the home screen, lock screen, and editor canvas.

## 2. Layered Package Structure (`com.glasscanvas.app`)

- `domain/model/` — Immutable `@Serializable` models (`PresetConfig`, `ModuleInstance`, `ModuleBounds`, `ModuleStyleOverride`, `DockItem`, `DockItemType` including `FOLDER`, `UtilityAction` including system utilities & popup launchers, `FontFamilyChoice`, `TextAlignChoice`, `ScreenProfile`, `ThemeConfig`, `BackgroundConfig`, `BackgroundType`, `SnapSettings`, `DeviceDisplayProfile`).
- `domain/template/` — `BuiltInTemplates` (4 starter layouts) and `BuiltInThemes` (8 premade visual theme packs including **OLED Obsidian**, **Liquid Frost**, **Cyberpunk Neon**, **Sunset Synth**, **Nordic Minimal**, **Emerald Matrix**, **Solar Glass Light**, and **Ghost Frameless**).
- `domain/layout/` — Pure-Kotlin `SnapEngine` (independently toggleable freeform magnetic smart guides and resizable grid snapping) and `ProfileClassifier` (Compact vs. Expanded foldable screen classification).
- `data/db/` — Room 3 (`androidx.room3`) database storing `PresetEntity` records + `PresetRepository`.
- `data/prefs/` — DataStore preferences (`DeviceDisplayPreferences`) persisting active preset ID, observed Compact/Expanded pixel dimensions and refresh rates, editor flags, user-managed media sources (`pinnedMediaPackages`/`hiddenMediaPackages`), and `PinnedNotesStore` (local quick notes & checklists JSON).
- `data/preset/` — `PresetJsonCodec` for versioned `.json` preset export/import with schema validation and backward-compatible defaults.
- `data/telemetry/` — Isolated reactive streams (`StateFlow`) and platform bridges:
  - `SystemStatsProvider`, `DeviceDisplayInspector`, `GlassNotificationListenerService`, `TelemetryHub` (auto-fetches weather when active preset weather config changes).
  - `WeatherRepository` (Open-Meteo forecast & geocoding) + `LocationResolver` (coarse network/GPS location).
  - `MediaSessionController`, `InstalledMediaAppScanner`, `MediaBackgroundWaker` (RainDroid-parity app chooser, 15s switch grace period, pause-other-sources, background warm-up staying paused until Play).
  - `QuickDockResolver`, `DockUtilityExecutor` (system utilities + direct popup sheet launchers), `DockIconCache`, `FaviconFetcher`.
- `engine/` — `AgslShaders` (Aurora Mesh, Liquid Glass Flow, Starfield Drift, Weather-Reactive Atmosphere, Prism Caustics, Cyber Topography, Bioluminescent Silk), `GlassCardRenderer` (per-card cached `RenderNode` + `RenderEffect.createBlurEffect` + Accent Rim Glow), `WeatherSymbolRenderer` (multi-layered Canvas vector weather graphics), `ModuleContentRenderer` (capped Quick Dock icon sizing, centered rows, 2×2 mini-icon folder previews), `CanvasSceneRenderer`, `WallpaperHitTester`, `ForegroundOverlayTracker`, `BalLaunchHelper`, and `GlassWallpaperService`.
- `ui/editor/` — Unified 1:1 full-screen `EditorActivity`, `EditorViewModel` (unsnapped `rawGestureRect` drag/resize accumulation for clean magnetic/grid breakout, live preset sync, undo/redo) + `EditorCardStyleActions`, `LiveCanvasSurface`, `SelectionOverlay` (on-card Edit badge + 8 resize handles + smart guides + micro-haptics), `FloatingToolPill`, `ModuleEditorPopup` + `ModuleEditorTabs` (3-tab `Content | Theme | Text` including inline `MediaSourcesEditorSection`, `DockItemsEditorSection` with nested folders & popup launchers, `WeatherCityPickerSection`), `ColorHuePickerSection`, `BackgroundPopup`, `ThemePopup`, and `PresetsPopup`.
- `ui/sheets/` — Lightweight, card-matched translucent center-screen popups (`NotificationsSheetActivity`, `FolderSheetActivity` with nested-folder `EXTRA_DOCK_ITEM_ID` support, `WeatherForecastSheetActivity`, `SystemStatsSheetActivity`, `MediaHubSheetActivity`, `ClockDetailSheetActivity` with interactive Month Calendar grid, and `NotesSheetActivity` for Pinned Notes & Checklists) using `TranslucentSheetScaffold` with tap-origin fly/zoom enter animation and fade-out dismissal.

## 3. OS-Boundary & Performance Invariants

- **Zero-Leak Touch Gating (`GlassWallpaperService`):** `onTouchEvent()` drops all events when `!isVisible`, `isPreview`, `ForegroundOverlayTracker.hasActiveOverlay()`, within `350ms` of visibility resume, on multi-pointer events (`pointerCount > 1`), or when touch duration exceeds `450ms`.
- **AGSL Shader Uniform Contract (`AgslShaders`):** Every `ShaderProgram` declares `layout(color) uniform half4 uPrimary;`, `uSecondary;`, and `uAccent;`. `WEATHER_LIVE` additionally accepts `uniform float uWeatherMode;` (`0` clear day, `1` clear night, `2` cloudy/fog, `3` rain, `4` storm, `5` snow) mapped from `TelemetrySnapshot.weather.snapshot`.
- **On-Demand Frame Loop (`GlassWallpaperService`):** `OLED_PURE_BLACK`, `SOLID_COLOR`, and `CUSTOM_IMAGE` run strictly on-demand (zero continuous `Choreographer` drain unless an active ripple is animating); animated AGSL shaders (`AURORA_SHADER`, `LIQUID_GLASS`, `MESH_GRADIENT`, `WEATHER_LIVE`, `PRISM_CAUSTICS`, `CYBER_TOPO`, `SILK_RIBBONS`) animate smoothly via `Choreographer`.
- **Per-Card Blur Isolation (`GlassCardRenderer`):** Maintains a `HashMap<String, RenderNode>` keyed by `module.id` so hardware `RecordingCanvas` flush execution never overwrites another card's backdrop blur slice.
- **Unsnapped Gesture Accumulation (`EditorViewModel`):** `beginGesture()` snapshots `rawGestureRect`; `dragSelected()` and `resizeSelected()` accumulate deltas onto `rawGestureRect` and pass the true finger rect to `SnapEngine`, preventing snap-lock on slow drags.
