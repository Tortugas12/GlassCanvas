# GlassCanvas

**A pro-grade, customizable interactive live wallpaper studio for Android 13–17 — built around a single 1:1 hardware-accelerated rendering engine (Canvas + AGSL `RuntimeShader` + per-card `RenderEffect` frosted glass), foldable dual-screen layouts, signature OLED & weather-reactive shaders, premade theme packs, nested Quick Dock folders & popup launchers, RainDroid-style media switching, and tap-origin center-zoom detail popups.**

## Highlights

- **Signature AGSL Live Shaders & True OLED Mode:** Go beyond static photos with hardware-accelerated procedural shaders — **True OLED Pure Black** (pixel-off zero-drain with optional subtle edge/horizon glow), **Weather-Reactive Atmosphere** (live shader shifting with real-time Open-Meteo weather & day/night), **Prism Caustics**, **Cyber Topography**, **Bioluminescent Silk**, **Aurora Mesh**, **Liquid Glass Flow**, and **Starfield Drift**.
- **8 Premade Theme Packs & Custom Hue Studio:** 1-tap complete visual makeovers (**OLED Obsidian**, **Liquid Frost**, **Cyberpunk Neon**, **Sunset Synth**, **Nordic Minimal**, **Emerald Matrix**, **Solar Glass Light**, and **Ghost Frameless**) with **Theme Only** vs. **Theme + Matching Background** mode, luminous **Accent Rim Glow** for cards, and a full custom **Hue/Color picker**.
- **1:1 Full-Screen Live Editor & Streamlined Floating Toolbar:** Drag and resize freely with true unsnapped gesture accumulation (smooth magnetic & grid snap breakout), independent **Magnetic Snap ON/OFF**, **Snap to Grid ON/OFF + inline Grid Size (`8 / 16 / 24 / 32 dp`)**, Add/Remove Cards, Undo/Redo, and on-card Edit badges opening the 3-tab **Card Design Menu** (**Content** | **Theme** | **Text**) with 1-tap **Apply to All Cards** and **Reset to Global Theme**.
- **Quick Dock, Nested Folders & Popup Launchers:** Launch **Apps**, **Web/Deep-Link Shortcuts**, **System Utilities** (Flashlight, Wi-Fi, Bluetooth, Volume, Settings, Camera, Editor), **Nested Folders** (with 2×2 mini-icon previews), and **Card Popup Launchers** (open **Media Hub**, **Weather Forecast**, **Notifications**, **System Stats**, **Month Calendar**, or **Pinned Notes** directly from any dock or folder without needing those cards on your wallpaper).
- **Tap-Origin Center-Zoom Detail Popups & Zero-Leak Touch Guard:** Every popup flies and zooms in from your exact tap coordinates to the center of the screen and smoothly fades out on dismissal, protected by visibility, preview, foreground-overlay, multi-touch, tap-duration, and post-transition settle guards.
- **Custom Vector Weather Symbols & Open-Meteo City Picker:** Multi-layered Canvas atmospheric weather icons (Sun, Moon+Stars, Partly Cloudy, Overcast, Rain, Thunderstorm, Snow, Fog), searchable Open-Meteo city picker, optional coarse **Use Current Location**, and automatic background refresh.
- **RainDroid-Parity Media Hub & Editor Source Picker:** Pick, reorder, hide, and add media sources in both the Editor and Media Hub popup; switching apps pauses the current player, locks control with a 15-second grace period, and warms the new app in the background ready for Play.
- **Auto Device, Display & Foldable Detection:** Independent **Compact (Cover)** and **Expanded (Unfolded)** layouts per preset with Room persistence and single-file `.json` preset export/import.

## Build & Verification

```bash
# Linux / macOS
./gradlew testDebugUnitTest lintDebug assembleDebug

# Windows PowerShell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for system design and [`docs/integrations/open-meteo-weather.md`](docs/integrations/open-meteo-weather.md) for weather API details.
