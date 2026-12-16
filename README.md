# GlassCanvas

**GlassCanvas** is a high-craft Android 13–17 interactive live wallpaper studio built with Jetpack Compose, AGSL `RuntimeShader`, hardware-accelerated `RenderEffect` blur, Room 3, and DataStore.

Design freeform frosted-glass home screens with live telemetry, One UI–style active quick toggles, 3rd-party Android Quick Settings tile imports, custom docks & nested folders, personal calendar agenda, global search, and zero-drain OLED backgrounds—all rendered directly on the live wallpaper canvas without home-screen widget grid limitations.

## Key Features

- **Foldable-First Continuity (`COMPACT` ↔ `EXPANDED`):** Seamless cover-to-inner transitions across both the live wallpaper and `EditorActivity` (preserving Undo/Redo stacks across fold/unfold, auto-projecting single-profile presets via `ProfileFallbackProjector`, and prioritizing active-profile telemetry).
- **Home-Screen Touch Guard & Zero-Lag Popups:**
  - **2-Layer Non-Home Touch Guard:** Zero-permission `onZoomChanged` (`0.15f` threshold) + settle windows and `onOffsetsChanged` swipe protection for standard Android launchers—plus an optional **Accessibility Home Screen Guard** (`TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOWS_CHANGED`, and targeted launcher container view-ID checks via `flagReportViewIds` for One UI `apps_screen`, `folder_container`, `gesture_control_layout`, and AOSP/Pixel equivalents, never reading text fields or app content) with live active vs. needs-re-enable status in the Editor.
  - **Instant Popup Fast-Path:** Shared hot `StateFlow` preset caching, main-thread wallpaper frame pause during launch, cleared API 34+ open transitions, single-pass backdrop scrim, and crisp 140 ms sheet entrances eliminate popup launch lag.
- **One UI–Style Active Monochrome Tiles & 3rd-Party QS Tile Import:**
  - Built-in circular monochrome vector toggles (**Wi-Fi, Bluetooth, Flashlight, VPN, Do Not Disturb, Location, Auto-Rotate, Power Saving, Airplane Mode, Volume, Camera, Settings**) with instant live active/inactive accent highlights via `BroadcastReceiver` (`RECEIVER_NOT_EXPORTED`) and `NetworkCallback`.
  - Import installed **Android Quick Settings tiles** (e.g., Tailscale, Windscribe, Teleport, Quick Share) with optional **Shizuku (`13.1.5`)** 1-tap toggling (with explicit R8/ProGuard keep rules) and graceful standard Android fallbacks.
- **Flexible Quick Dock & In-Sheet Nested Folders:**
  - Mix Apps, Web/Intent Shortcuts, System Toggles, 3rd-party QS Tiles, **Nested Folders** (with in-sheet breadcrumb navigation), and **Popup Launchers** with explicit `Columns`×`Rows`, `+N` overflow pills, and `Show Labels`.
- **Personal Calendar & Media Hub (RainDroid Parity):**
  - **Month Calendar Popup:** Personal Android calendars (`READ_CALENDAR`), colored event dots, filter chips, selected-day agenda, and direct Calendar deep-linking with begin/end instance extras.
  - **Media Hub & Album Art Card:** Scrollable layout (`1.25x` font-scale safe), live seekable progress bar, `-15s`/`+15s` skip controls, multi-source switcher, and high-contrast **Album Art Background** mode with full-opacity gradient scrim.
- **Global Search & Universal Keyboard-Aware Popups:**
  - Searches **Apps**, **Files** (`MediaStore` + `FileProvider`-backed All Files Access), **Chrome** (web search & direct URLs), and an **instant math calculator**, with `.imePadding()` lift & recenter across both overlay sheets and Editor popups.
- **Zero-Drain OLED, Light/Dark Glass & Organic Shaders:**
  - True 0-fps idle on `OLED_PURE_BLACK` in both the wallpaper engine and `EditorActivity`, full light/dark contrast across **Solar Glass (Light)** and dark themes, true multi-point **Organic Mesh Gradient** + live AGSL shaders, and a dedicated **Battery Manager** popup with 24-hour signed `%` delta graph.

## Building Locally

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```
