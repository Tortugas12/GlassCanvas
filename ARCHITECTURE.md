# GlassCanvas Architecture

## 1. Core Architectural Principle: One Shared Renderer

GlassCanvas eliminates Compose-vs-Glance parity drift by rendering the **exact same `CanvasSceneRenderer`** in both:
1. **`GlassWallpaperService.Engine`** (system live wallpaper surface via `SurfaceHolder.lockHardwareCanvas()`), and
2. **`LiveCanvasSurface`** inside the unified 1:1 full-screen Jetpack Compose editor (`EditorActivity`).

Every module's geometry, typography, per-card frosted-glass blur, AGSL shader backdrop, dock icons, and safe-area layout is rendered identically on the home screen, lock screen, and editor canvas.

## 2. Layered Package Structure (`com.glasscanvas.app`)

- `domain/model/` — Immutable `@Serializable` models (`PresetConfig`, `ModuleInstance`, `ModuleBounds`, `ModuleStyleOverride`, `DockItem`, `DockItemType`, `UtilityAction`, `FontFamilyChoice`, `TextAlignChoice`, `ScreenProfile`, `ThemeConfig`, `BackgroundConfig`, `SnapSettings`, `DeviceDisplayProfile`). Includes reserved `pageIndex: Int = 0` on `ModuleInstance` for future multi-page support.
- `domain/layout/` — Pure-Kotlin `SnapEngine` (independently toggleable freeform magnetic smart guides and resizable grid snapping, safe-area anchors, sibling edge/center/gutter/size matching) and `ProfileClassifier` (Compact vs. Expanded foldable screen classification).
- `data/db/` — Room 3 (`androidx.room3`) database storing `PresetEntity` records + `PresetRepository` + `BuiltInTemplates` (4 curated starter presets).
- `data/prefs/` — DataStore preferences (`DeviceDisplayPreferences`) persisting active preset ID, observed Compact/Expanded pixel dimensions and refresh rates, editor flags, and user-managed media source preferences (pinned/hidden packages).
- `data/preset/` — `PresetJsonCodec` for versioned `.json` preset export/import with schema validation and graceful error recovery.
- `data/telemetry/` — Isolated reactive streams (`StateFlow`) and platform bridges:
  - `SystemStatsProvider`, `DeviceDisplayInspector`, `GlassNotificationListenerService` (`RankingMap` priority order), `TelemetryHub` (auto-fetches weather when active preset weather config changes).
  - `WeatherRepository` (Open-Meteo forecast & geocoding) + `LocationResolver` (coarse network/GPS location).
  - `MediaSessionController`, `InstalledMediaAppScanner`, `MediaBackgroundWaker` (RainDroid-parity app chooser, 15s switch grace period, pause-other-sources, Stage 1 `MediaBrowserService` & Stage 2 `MediaSessionService` background warm-up).
  - `QuickDockResolver`, `DockUtilityExecutor`, `DockIconCache`, `FaviconFetcher` (Apps, Web/Intent Shortcuts, System Utilities, and real icon/favicon rendering).
- `engine/` — `AgslShaders`, `GlassCardRenderer` (per-card cached `RenderNode` + `RenderEffect.createBlurEffect` with software fallback), `ModuleContentRenderer`, `CanvasSceneRenderer` (downsampled custom image decoding), `WallpaperHitTester`, `ForegroundOverlayTracker`, `BalLaunchHelper`, and `GlassWallpaperService` (visibility/preview/overlay/gesture touch guards + on-demand `Choreographer` loop).
- `ui/editor/` — Unified 1:1 full-screen `EditorActivity`, `EditorViewModel` + `EditorCardStyleActions` (live preset sync + undo/redo + Apply-to-All / Reset-to-Global), `LiveCanvasSurface`, `SelectionOverlay` (on-card Edit badge + 8 resize handles + smart guides + micro-haptics), streamlined `FloatingToolPill` (Add/Remove Cards, Magnetic Snap, Grid Snap + Grid Size), `ModuleEditorPopup` (3-tab `Content | Theme | Text` Card Design Menu), `DockItemsEditorSection`, `WeatherCityPickerSection`, and global popups (`BackgroundPopup`, `ThemePopup`, `PresetsPopup`).
- `ui/sheets/` — Lightweight, card-matched translucent center-screen popups (`NotificationsSheetActivity`, `FolderSheetActivity`, `WeatherForecastSheetActivity`, `SystemStatsSheetActivity`, `MediaHubSheetActivity`, `ClockDetailSheetActivity`) using `TranslucentSheetScaffold` with tap-origin fly/zoom enter animation and fade-out dismissal, plus `MediaSourceManagerDialog`.

## 3. Foldable & Dual-Screen Handling

Each `PresetConfig` stores `compactModules: List<ModuleInstance>` and `expandedModules: List<ModuleInstance>`.
- In `GlassWallpaperService.Engine.onSurfaceChanged`, `ProfileClassifier` determines `ScreenProfile.EXPANDED` when `min(width, height) / density >= 600f || aspectRatio >= 0.72f`, otherwise `ScreenProfile.COMPACT`.
- `DeviceDisplayInspector` detects foldable/dual-screen hardware via `PackageManager.FEATURE_SENSOR_HINGE_ANGLE`, `DisplayManager`, and Jetpack `WindowInfoTracker`, recording exact observed resolutions and `Display.Mode` refresh rates per profile.

## 4. OS-Boundary & Performance Invariants

- **Zero-Leak Touch Gating (`GlassWallpaperService`):** `onTouchEvent()` drops all events when `!isVisible`, `isPreview`, `ForegroundOverlayTracker.hasActiveOverlay`, within `350ms` of visibility resume, on multi-pointer events (`pointerCount > 1`), or when touch duration exceeds `450ms` (rejecting long-presses and app-close gesture tails).
- **Per-Card Blur Isolation (`GlassCardRenderer`):** Maintains a `HashMap<String, RenderNode>` keyed by `module.id` (pruned when modules are removed) so hardware `RecordingCanvas` flush execution never overwrites another card's backdrop blur slice.
- **On-Demand Frame Loop (`GlassWallpaperService`):** Runs continuous `Choreographer` frames only when an animated AGSL shader (`AURORA_SHADER`, `LIQUID_GLASS`, `MESH_GRADIENT`) or active touch ripple is running; static `SOLID_COLOR` and `CUSTOM_IMAGE` backgrounds render strictly on visibility, offset, preset, telemetry, or clock-tick changes.
- **Downsampled Image Decode (`CanvasSceneRenderer`):** Uses two-pass `BitmapFactory.Options` (`inJustDecodeBounds` + power-of-two `inSampleSize`) against the surface dimensions so 50MP+ photos never OOM or stall the render thread.
- **BAL-Safe Launches (`BalLaunchHelper`):** Wraps `startActivity` / `PendingIntent.send` with API 34+ / API 36+ `ActivityOptions` background-activity-start modes.
- **Cold-Start Media Warm-Up (`MediaBackgroundWaker`):** Switching media apps pauses all other active `MediaController` sessions, pins the target package for 15 seconds, and binds `MediaBrowserService` / `MediaSessionService` in the background without launching a foreground Activity or auto-playing until Play is pressed.
