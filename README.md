# GlassCanvas

**GlassCanvas** is a high-craft Android 13–17 interactive live wallpaper studio built with Jetpack Compose, AGSL `RuntimeShader`, hardware-accelerated `RenderEffect` blur, Room 3, and DataStore.

Design freeform frosted-glass home screens with live telemetry, One UI–style active quick toggles, 3rd-party Android Quick Settings tile imports, custom docks & nested folders, personal calendar agenda, global search, and zero-drain OLED backgrounds—all rendered directly on the live wallpaper canvas without home-screen widget grid limitations.

---

## Key Features

- **One UI–Style Active Monochrome Tiles & 3rd-Party QS Tile Import:**
  - Built-in circular monochrome vector toggles (**Wi-Fi, Bluetooth, Flashlight, VPN, Do Not Disturb, Location, Auto-Rotate, Power Saving, Airplane Mode, Volume, Camera, Settings**) that light up with your theme's accent fill when **Active** and dim to frosted dark gray when **Inactive**, refreshing instantly via live system broadcasts and network callbacks.
  - Import installed **Android Quick Settings tiles** (e.g., Tailscale, Windscribe, Teleport, Quick Share) with their official monochrome icons and labels.
  - **Optional Shizuku Bridge:** Uses Shizuku (`dev.rikka.shizuku:api:13.1.5`) when active for 1-tap silent QS tile and system toggling, automatically falling back to standard Android panels, broadcasts, or app launch when Shizuku isn't running.
- **Flexible Quick Dock & Nested Folders:**
  - Mix Apps, Web/Intent Shortcuts, System Toggles, 3rd-party QS Tiles, **Nested Folders** (2×2 mini-icon preview), and **Popup Launchers** (Media Hub, Weather, Notifications, System Stats, Battery Manager, Month Calendar, Pinned Notes, Global Search).
  - Explicit **Columns** (`Auto`, `1–8`) and **Rows** (`Auto`, `1–6`) controls with tappable-floor auto-reduction, a tappable **`+N` overflow pill**, adjustable icon size, and a **Show Labels** toggle.
- **Personal Calendar & Media Hub (RainDroid Parity):**
  - **Month Calendar Popup:** Connects to your personal Android calendars (`READ_CALENDAR`), displays colored event dots on the month grid, lists selected-day events with calendar filter chips, and opens events in Android Calendar on tap.
  - **Media Hub & Album Art Card:** Interactive seekable progress bar with live elapsed/total timestamps, `-15s` / `+15s` skip buttons alongside Prev / Play-Pause / Next, multi-source media switcher, and an optional **Album Art Background** mode on the wallpaper Media card.
- **Global Search Card & Keyboard-Aware Popups:**
  - Frosted-glass search bar card (plus dock launcher) opening a centered tap-zoom popup that searches **Apps**, **Files** (`MediaStore` + optional All Files Access), **Chrome** (web search, direct URL, recent queries), and an **instant math calculator**.
  - **Universal IME-Aware Popups:** Every popup automatically lifts cleanly above the soft keyboard when typing and recenters when the keyboard closes.
- **Weather, System Monitor, Battery Manager & Magnetic Studio Editor:**
  - Open-Meteo weather with searchable City Picker, optional coarse GPS, and switchable **Vector / Classic Emoji / Hidden** weather icons pinned directly beside the temperature text.
  - System Monitor with **Bars** or **Rings** display modes and an independent **Show Battery** toggle, plus a dedicated **Battery Manager** popup with a 24-hour usage graph and Power Saving toggle.
  - Per-card **Tap to Open Popup** toggle, unsnapped `rawGestureRect` magnetic/grid breakout, 3-tab Card Design Menu, Accent Rim Glow, 8 Theme Studio packs, **OLED Pure Black**, and live AGSL shaders.

---

## Building Locally

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```
