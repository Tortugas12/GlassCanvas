# GlassCanvas Architecture

## 1. Core Architectural Principle: One Shared Renderer

GlassCanvas eliminates Compose-vs-Glance parity drift by rendering the **exact same `CanvasSceneRenderer`** in both:
1. **`GlassWallpaperService.Engine`** (system live wallpaper surface via `SurfaceHolder.lockHardwareCanvas()`), and
2. **`LiveCanvasSurface`** inside the unified 1:1 full-screen Jetpack Compose editor (`EditorActivity`).

Every module's geometry, typography, frosted-glass blur, AGSL shader backdrop, and safe-area layout is rendered identically on the home screen, lock screen, and editor canvas.

## 2. Layered Package Structure (`com.glasscanvas.app`)

- `domain/model/` — Immutable `@Serializable` models (`PresetConfig`, `ModuleInstance`, `ModuleBounds`, `ScreenProfile`, `ThemeConfig`, `BackgroundConfig`, `SnapSettings`, `DeviceDisplayProfile`). Includes reserved `pageIndex: Int = 0` on `ModuleInstance` for future v2 multi-page support.
- `domain/layout/` — Pure-Kotlin `SnapEngine` (freeform magnetic smart guides, resizable grid snapping, safe-area anchors, sibling edge/center/gutter/size matching) and `ProfileClassifier` (Compact vs. Expanded foldable screen classification).
- `data/db/` — Room 3 (`androidx.room3`) database storing `PresetEntity` records + `PresetRepository` + `BuiltInTemplates` (4 curated starter presets).
- `data/prefs/` — DataStore preferences (`DeviceDisplayPreferences`) persisting active preset ID, observed Compact/Expanded pixel dimensions and refresh rates, and editor flags.
- `data/preset/` — `PresetJsonCodec` for versioned `.json` preset export/import with schema validation and graceful error recovery.
- `data/telemetry/` — Isolated reactive streams (`StateFlow`) for `SystemStatsProvider`, `WeatherRepository` (Open-Meteo), `GlassNotificationListenerService` (`RankingMap` priority order), `MediaSessionController`, `QuickDockResolver`, `FaviconFetcher`, and `DeviceDisplayInspector`.
- `engine/` — `AgslShaders`, `GlassCardRenderer` (`RenderNode` + `RenderEffect.createBlurEffect` with software fallback), `ModuleContentRenderer`, `CanvasSceneRenderer`, `WallpaperHitTester`, and `GlassWallpaperService`.
- `ui/editor/` — Unified 1:1 full-screen `EditorActivity`, `EditorViewModel` (with undo/redo stack), `LiveCanvasSurface`, `SelectionOverlay` (8 handles + smart guides + micro-haptics + mini-bar), `FloatingToolPill`, and semi-transparent tool/module popups.
- `ui/sheets/` — Lightweight, card-matched translucent overlay sheets (`NotificationsSheetActivity`, `FolderSheetActivity`, `WeatherForecastSheetActivity`) launched via BAL-safe intents from the wallpaper for rich scroll/swipe views.

## 3. Foldable & Dual-Screen Handling

Each `PresetConfig` stores `compactModules: List<ModuleInstance>` and `expandedModules: List<ModuleInstance>`.
- In `GlassWallpaperService.Engine.onSurfaceChanged`, `ProfileClassifier` determines `ScreenProfile.EXPANDED` when `min(width, height) / density >= 600f || aspectRatio >= 0.72f`, otherwise `ScreenProfile.COMPACT`.
- If a preset's target profile list is empty, `ProfileFallbackProjector` proportionally projects the populated profile using normalized `[0..1]` bounds so folding/unfolding never renders a blank screen.
- `DeviceDisplayInspector` detects foldable/dual-screen hardware via `PackageManager.FEATURE_SENSOR_HINGE_ANGLE`, `DisplayManager`, and Jetpack `WindowInfoTracker`, recording exact observed resolutions and `Display.Mode` refresh rates per profile.

## 4. OS-Boundary & Performance Invariants

- **Zero Idle Battery Drain:** `GlassWallpaperService.Engine.onVisibilityChanged(false)` immediately cancels the `Choreographer` / coroutine frame loop and unregisters high-frequency broadcast/sensor listeners.
- **Hardware Blur Safety:** `RenderNode` backdrop blur runs only when `canvas.isHardwareAccelerated` is `true`; software canvases (emulators/tests) fall back cleanly to frosted translucent fills without crashing.
- **Android 14–17 BAL Compliance:** Notification `PendingIntent` launches opt into `ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE` (API 36+) with `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` fallback on API 34–35.
- **Touch Forwarding:** `setTouchEventsEnabled(true)` is explicitly called in `Engine.onCreate`, and taps distinguish quick clicks (`< 250ms`, `< touchSlop`) from launcher drags.
