# GlassCanvas

**A pro-grade, customizable interactive live wallpaper studio for Android 13–17 — built around a single 1:1 hardware-accelerated rendering engine (Canvas + AGSL `RuntimeShader` + per-card `RenderEffect` frosted glass), foldable dual-screen layouts, a streamlined floating toolbar, RainDroid-style card design & media switching, and tap-origin center-zoom detail popups.**

## Highlights

- **1:1 Full-Screen Live Editor & Streamlined Floating Toolbar:** The main screen *is* your live edge-to-edge wallpaper canvas. The draggable, edge-snapping **black-with-white-outline** toolbar is the single home for **Add / Remove Cards**, independent **Magnetic Snap ON/OFF**, **Snap to Grid ON/OFF + inline Grid Size (`8 / 16 / 24 / 32 dp`)**, Background, Global Theme, Presets, Undo/Redo, and Apply.
- **On-Card Edit Button & 3-Tab Card Design Menu:** Every card displays a compact Edit button directly on the canvas that opens a 3-tab **Card Design Menu** (**Content** | **Theme** | **Text**) with per-card font family, text scale, alignment, colors, surface style, opacity, corners, Z-order, lock, duplicate, and delete — plus 1-tap **Apply to All Cards** and **Reset to Global Theme** so every card stays cohesive.
- **Tap-Origin Center-Zoom Detail Popups:** Tapping any module on the home screen flies and zooms its translucent detail popup from the exact tap coordinates to the center of the screen, and smoothly fades out on dismissal.
- **Zero-Leak Wallpaper Touch Guard:** Visibility, preview, foreground-overlay, multi-touch, tap-duration, and post-transition settle guards prevent stray touches from leaking through open apps or gestures to the live wallpaper.
- **Auto Device, Display & Foldable Detection:** Automatically reads your device model, exact screen resolution(s), density, refresh rate (`Display.Mode`), and foldable/dual-screen hardware, maintaining independent **Compact (Cover)** and **Expanded (Unfolded)** layouts per preset.
- **Real Per-Card Frosted Glass & On-Demand Rendering:** Dedicated per-card `RenderNode` backdrop blur caches eliminate multi-card blur overlap, while on-demand `Choreographer` scheduling avoids 60/120fps battery drain on static wallpapers.
- **Interactive Modules:**
  - **Quick Dock, App Folders & Web Shortcuts:** Unified **Apps + Web/Deep-Link Shortcuts + System Utilities** (Flashlight, Wi-Fi/Internet, Bluetooth, Volume/Sound, Settings, Camera, GlassCanvas Editor) manager with real app icons and cached favicons.
  - **Media Player & RainDroid-Parity Media Hub:** Direct on-wallpaper controls plus a Media Hub app switcher (`InstalledMediaAppScanner` + Manage Sources picker) that pauses the current player, locks control to the newly selected app with a 15-second grace period, and wakes it in the background ready for Play.
  - **Clock, Date & Live Weather (Open-Meteo):** Searchable Open-Meteo city picker in both the Card Design menu and Weather popup, optional coarse **Use Current Location**, and automatic background refresh (zero API key required).
  - **System Stats & Battery:** Battery/Wattage/Temp, RAM, Storage, Network/Wi-Fi, and Thermal Status.
  - **Notifications:** Priority-sorted unread app badges + translucent swipe-to-dismiss & tap-to-open popup.
- **Presets, Starter Templates & JSON Sharing:** Save multiple presets locally in Room, start from built-in templates, and export/import single-file `.json` presets.

## Build & Verification

```bash
# Linux / macOS
./gradlew testDebugUnitTest lintDebug assembleDebug

# Windows PowerShell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for system design and [`docs/integrations/open-meteo-weather.md`](docs/integrations/open-meteo-weather.md) for weather API details.
