# GlassCanvas

**GlassCanvas** is a high-craft Android 13–17 interactive live wallpaper studio built with Jetpack Compose, AGSL `RuntimeShader`, hardware-accelerated `RenderEffect` blur, Room 3, and DataStore.

Design freeform frosted-glass home screens with live telemetry, One UI–style active quick toggles, 3rd-party Android Quick Settings tile imports, custom docks & nested folders, global search, and zero-drain OLED backgrounds—all rendered directly on the live wallpaper canvas without home-screen widget grid limitations.

---

## Key Features

- **One UI–Style Active Monochrome Tiles & 3rd-Party QS Tile Import:**
  - Built-in circular monochrome vector toggles (**Wi-Fi, Bluetooth, Flashlight, VPN, Do Not Disturb, Location, Auto-Rotate, Power Saving, Airplane Mode, Volume, Camera, Settings**) that light up with your theme's accent fill when **Active** and dim to frosted dark gray when **Inactive**, refreshing instantly via live system broadcasts and network callbacks.
  - Import installed **Android Quick Settings tiles** (e.g., Tailscale, Windscribe, Teleport, Quick Share) with their official monochrome icons and labels.
  - **Optional Shizuku Bridge:** Uses Shizuku (`dev.rikka.shizuku:api:13.1.5`) when active for 1-tap silent QS tile and system toggling, automatically falling back to standard Android panels, broadcasts, or app launch when Shizuku isn't running.
- **Flexible Quick Dock & Nested Folders:**
  - Mix Apps, Web/Intent Shortcuts, System Toggles, 3rd-party QS Tiles, **Nested Folders** (2×2 mini-icon preview), and **Popup Launchers** (Media Hub, Weather, Notifications, System Stats, Battery Manager, Month Calendar, Pinned Notes, Global Search).
  - Explicit **Columns** (`Auto`, `1–8`) and **Rows** (`Auto`, `1–6`) controls with tappable-floor auto-reduction, a tappable **`+N` overflow pill**, adjustable icon size, and a **Show Labels** toggle.
- **Global Search Card & Tap-Zoom Popup:**
  - Frosted-glass search bar card (plus a Quick Dock / Folder popup launcher) opening a centered tap-zoom popup with auto-focused keyboard.
  - Searches **Apps** (fuzzy), **Files** (`MediaStore` + optional "All Files Access" toggle for custom folders/APKs/zips), and **Chrome** (web search, direct URL open, recent queries), plus an **instant math calculator** row with 1-tap copy.
- **Weather, System Monitor & Dedicated Battery Manager:**
  - Open-Meteo weather with searchable City Picker, optional coarse GPS, and switchable **Vector / Classic Emoji / Hidden** weather icons pinned directly beside the temperature text (zero overlap at any alignment or font size).
  - System Monitor with **Bars** or **Rings** display modes and an independent **Show Battery** toggle.
  - Dedicated **Battery Manager** popup featuring a live ring, wattage/voltage/temperature/health readout, **24-hour battery level graph**, and a **Power Saving** toggle.
- **Per-Card Popup Control & Magnetic Studio Editor:**
  - Per-card **Tap to Open Popup** toggle so you can keep static info cards on your wallpaper while triggering popups exclusively from your dock.
  - Smooth magnetic & grid snap with unsnapped `rawGestureRect` breakout, 3-tab Card Design Menu (`Content | Theme | Text`), Accent Rim Glow, custom Hue/Color picker, 8 premade Theme Studio packs, **OLED Pure Black** (zero animation loop drain), and live AGSL shaders (**Weather-Reactive Live, Prism Caustics, Cyber Topography, Bioluminescent Silk**).

---

## Tech Stack & Requirements

- **Android:** 13–17 (`minSdk = 33`, `compileSdk = 37.1`, `targetSdk = 37`)
- **UI & Graphics:** Jetpack Compose, Material 3, Android `Canvas` + `RenderNode` blur cache, AGSL `RuntimeShader`
- **Persistence:** Room 3 (`AndroidSQLiteDriver`), Jetpack DataStore Preferences, `kotlinx.serialization`
- **Optional Privileged Bridge:** Shizuku API & Provider (`13.1.5`)

---

## Building Locally

```bash
# Run unit tests, strict lint (warningsAsErrors = true), and debug APK build
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```
