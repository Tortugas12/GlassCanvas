# GlassCanvas

**A pro-grade, customizable interactive live wallpaper studio for Android 13–17 — built around a single 1:1 hardware-accelerated rendering engine (Canvas + AGSL `RuntimeShader` + `RenderEffect` frosted glass), foldable dual-screen layouts, a collapsible floating tool pill, and Figma-style freeform snapping.**

## Highlights

- **1:1 Full-Screen Live Editor & Collapsible Floating Tool Pill:** The main screen *is* your live edge-to-edge wallpaper canvas. A draggable, edge-snapping **black-with-white-outline** tool button sits at low opacity (~28%) when collapsed so it stays visible over any wallpaper without blocking your art, expanding into an opaque vertical pill whose tools open semi-transparent popups over the live canvas.
- **Pro Freeform Layout, Resizable Grid & Magnetic Smart Guides:** Drag and resize freely with 8 handles (4 corners + 4 edges with 40dp touch targets), toggleable resizable snap-to-grid (`8dp–32dp`), soft magnetic smart guides (screen & safe-area Top/Center/Bottom × Left/Center/Right, sibling edges/centers, equal gutter spacing, matching width/height), micro-haptics, live `X,Y / W×H` readout, and a selected-module mini-bar (Edit, Z-order, Lock, 1dp Fine Nudge, Duplicate, Delete).
- **Auto Device, Display & Foldable Detection:** Automatically reads your device model, exact screen resolution(s), density, refresh rate (`Display.Mode`), and foldable/dual-screen hardware. On foldables (such as the Samsung Galaxy Z Fold 7), each preset maintains independent **Compact (Cover)** and **Expanded (Unfolded)** layouts that auto-switch seamlessly on fold/unfold.
- **Real Frosted Glass & AGSL Procedural Shaders:** Render genuine hardware-accelerated `RenderNode` backdrop blur and crisp 1dp specular glass rims over gallery photos, gradients, or live AGSL shaders (*Aurora Mesh*, *Liquid Glass Flow*, *Starfield Drift*).
- **Five Interactive v1 Modules:**
  - **Clock, Date & Live Weather** (Open-Meteo — zero API key required)
  - **System Stats** (Battery/Wattage/Temp, RAM, Storage, Network/Wi-Fi, Thermal Status)
  - **Media Player** (Album art, progress, direct on-wallpaper Play/Pause/Prev/Next)
  - **Notifications** (Priority-sorted unread app badges + translucent swipe-to-dismiss & tap-to-open sheet)
  - **Quick Dock** (Direct-tap app launchers, web/LAN shortcuts with favicon fetching, and folders)
- **Presets, Starter Templates & JSON Sharing:** Save multiple presets locally in Room, start from built-in templates, and export/import single-file `.json` presets.

## Build & Verification

```bash
# Linux / macOS
./gradlew testDebugUnitTest lintDebug assembleDebug

# Windows PowerShell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

See [`ARCHITECTURE.md`](ARCHITECTURE.md) for system design and [`docs/integrations/open-meteo-weather.md`](docs/integrations/open-meteo-weather.md) for weather API details.
