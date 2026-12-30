# GlassCanvas audit

**App code tested:** `9b72bad` (`main`), debug and minified release builds
**Dates:** 29–30 December 2026
**Devices:** GitHub-hosted emulators only (Pixel-style launcher, software-rendered graphics)
**Evidence:** [`audit-evidence`](https://github.com/Tortugas12/GlassCanvas/tree/audit-evidence), one folder per run. Findings cite runs 6 to 9.

## Update, 30 December 2026: F1 to F32 are fixed

The fixes are on this branch, not on `main`, and were checked in runs 11 to 21. Everything below describes `main` as first tested, except what is marked "Fixed in" and the section on reboots.

- **Also fixed (`9541f50`):** while the phone is locked with a PIN or similar, notification cards follow Android's own setting. If Android hides sensitive notifications, cards show only app names and counts. Checked on three devices (API 33 and 36) and the release build.
- **Regressions:** none found. The smoke suite passes on all six device setups and the release build, apart from the startup freeze below and, in the first batch, one freeze of Android's own launcher on the foldable and tablet.
- **Startup freeze:** still seen, and only on API 36, almost always on the first launch on a brand-new emulator. It appeared in 9 of the 22 API 36 test jobs since the F8 to F20 fixes, against 8 of 55 before, so the two versions were compared directly. Installed in turn on the same emulators, launch times match (about 2.55 s). Freezes: 0 of 144 fresh installs before the fixes and 1 of 144 after, then 0 of 96 for each version when the emulator was rebooted before every launch ([one of the results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-18/phone36/abboot@0/results.json)). The fixes are therefore unlikely to be the cause. App traces show the drawing thread in the emulator's graphics path. A real phone has to settle it.
- **Typing on the tablet:** the emulator twice entered a doubled first letter ("UUndo-me") in a note title, and did not on a third try. The cause was not found.
- **Unit tests:** 189 pass, up from 127, and lint is clean.
- **Reboots:** the wallpaper does not always come back cleanly on the emulators. The original app does the same, so this is not caused by the fixes. See [Unresolved: wallpaper after a reboot](#unresolved-wallpaper-after-a-reboot).
- **Still open:** the startup freeze, the reboot problem, and the real phone checks below.

## Verdict

The core is solid. The wallpaper draws correctly on every device tested, survives folding and heavy random input, does not grow in memory, and stops drawing when hidden. All 10 pop-up sheets and all 22 dock actions open something useful.

It is not ready for a wide release. Several headline features fail in normal use: the media card does not notice music, Launcher Guard blocks every tap on the home screen tested, one built-in preset has unreadable pop-ups, and notes do not survive moving to a new phone. Most of these look like small fixes.

| Area | Rating | Why |
|---|---|---|
| Performance | Good, relative numbers only | Zero frames while hidden. Memory flat. Glass blur is the main cost. |
| UI/UX | Needs work | Unreadable light theme, tool menu running off screen, little protection against losing work |
| Features | Needs work | Most work. Media card, Launcher Guard, Shizuku and notes backup do not. |
| Stability | Good | Crashes only on a full disk or absurd input. One startup freeze is unresolved. |

## Fix these first

1. **F2 and F3** (media card, Launcher Guard): broken features with probable fixes of a few lines.
2. **F1** (notes backup): a small rules change. Every phone move until then loses notes.
3. **F4 and F5** (light theme, tool menu): the first things a new user can trip over.
4. **F6** (lost note drafts) and **F7** (Shizuku).
5. **F8** (full disk), then P2 in order.

## Findings

**Severity:** P0 data loss in ordinary use · P1 a main feature is broken, or work is lost · P2 clear defect with a workaround, or rare trigger · P3 polish.
Crashes that need an extreme condition are ranked below P0 because few users will meet them.

**Effort:** S under half a day · M one to two days. These are estimates, and suggested fixes have not been tried.

"Confirmed" means seen on at least two clean emulators. Paths are relative to `app/src/main/java/com/glasscanvas/app/` unless they start with `app/`.

### P0

#### F1. Notes are lost when moving to a new phone
- **Fixed in `a5195a2`:** the note and layout both came back on API 33 and 36, debug and release. App settings are now included too. Search and battery history are left out on purpose. [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-12/phone36/extras/003-notes-after.jpg) (notes after restore).
- **Steps:** save a note and a layout, back up, uninstall, reinstall, restore.
- **Result:** the layout returns, the note does not.
- **Seen on:** phone API 36 (debug, release) and API 33. Confirmed.
- **Cause:** `app/src/main/res/xml/data_extraction_rules.xml` includes only `sharedpref` and `database`. Notes are DataStore files, stored under `files/`. App settings, search history and battery history use the same storage, so they are probably lost too; only notes were checked.
- **Fix:** include the DataStore files in both sections. **Effort: S**
- **Evidence:** [before](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_extras/001-before.jpg), [after](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_extras/003-notes-after.jpg)

### P1

#### F2. The media card says "No Active Media" while music is playing
- **Fixed in `6bc2b61`:** the card shows music after a start, after switching apps, when music starts later, and after notification access is turned off and on. API 33 and 36, debug and release. [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-13/phone36/fixcards/results.json) (results).
- **Steps:** allow notification access, play music, look at the media card.
- **Result:** the card stays empty after the app starts, after switching apps, and when music starts later. Opening the media sheet once corrects it. After that, track changes and all three buttons work.
- **Seen on:** API 33 and 36, debug and release. The empty card also appears on API 37 and the small phone. Confirmed.
- **Likely cause:** `data/telemetry/TelemetryHub.kt:66` starts the media controller on a background thread with no Looper, and `data/telemetry/MediaSessionController.kt` registers its listeners there without a Handler. `runCatching` hides any error. Not proven by a trace.
- **Fix:** pass a main-thread Handler when registering both the session listener and the controller callback, and log failures. **Effort: S**
- **Evidence:** [card while playing](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_confirm/004-region.jpg), [after opening the sheet](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_confirm/011-region.jpg)

#### F3. Launcher Guard blocks every tap
- **Fixed in `c9cdb77`:** at least 4 of 5 taps work at rest, after the drawer and after an app, and a tap over the open drawer is still blocked. API 33 and 36, debug and release. **Samsung One UI is still untested.** [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-13/phone36/fixcards/results.json) (results).
- **Steps:** turn on the guard's accessibility service, go home, tap a card.
- **Result:** 0 of 5 taps work, on a resting home screen, after closing the app drawer and after returning from an app. Turning it off restores all taps.
- **Seen on:** API 33 and 36, debug and release. Confirmed.
- **Cause:** proven from a memory dump. The guard believes the home app is `com.android.settings`, so it reports the real launcher as an "App overlay". The manifest's `<queries>` has no entry for the HOME category, so Android hides the launcher from the app and returns Settings' fallback home (`engine/GlassLauncherGuardService.kt`, `resolveHomePackage`).
- **Fix:** add an intent with `ACTION_MAIN` and `CATEGORY_HOME` to `<queries>`. Also treat a Settings result as "unknown" and allow taps. **Effort: S**
- **Not known:** whether Samsung One UI is affected. It is the guard's main audience, so test it first.
- **Evidence:** [recorded state](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-9/phone36/guardwhy/results.json)

#### F4. Pop-ups are unreadable in light themes
- **Fixed in `1e3ea12`:** unit tests hold text to at least 4.5:1 contrast in every built-in preset and theme pack. Phone screenshots were read by eye; dark sheets look unchanged. [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-12/phone36/fixui/results.json) (results and screenshots).
- **Steps:** choose the built-in preset "Minimal Frosted" or the theme pack "Solar Glass (Light)", then open any sheet.
- **Result:** white text on a near-white panel.
- **Seen on:** API 33, 36 and tablet layouts. The preset was checked through the real menu. Confirmed.
- **Cause:** `ui/sheets/SheetThemeChrome.kt:106` switches the panel to light, but the sheets hard-code `Color.White` text (for example `ClockDetailSheetActivity.kt:216`).
- **Fix:** take sheet text colours from the theme. **Effort: M**
- **Evidence:** [calendar](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-9/phone36/guardwhy/012-light-ClockDetail.jpg), [stats](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-9/phone36/guardwhy/013-light-SystemStats.jpg)

#### F5. The tool menu opens off the bottom of the screen
- **Fixed in `9db7955`:** the whole menu fits on the phones, small phone, foldable and tablet, in both orientations, at 200% text and right to left. The undo and redo icons, cut in half before, are whole (`1a331c2`). [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-12/phone36/fixui/001-menu.jpg) (default position).
- **Steps:** open the editor and tap the tool button where it starts.
- **Result:** only Close and Cards are visible. You must close it and drag the button to the top to reach Apply. In phone landscape, and on a small phone with text at 200%, Apply is unreachable from any position.
- **Seen on:** API 36 phone, small phone, foldable. Confirmed.
- **Cause:** `ui/editor/FloatingToolPill.kt` limits the menu's position using the 52 dp button height, not the open menu's height, and the menu does not scroll.
- **Fix:** clamp by the measured height and make the menu scroll. **Effort: S**
- **Evidence:** [default position](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/editor/054-pill-default-expanded.jpg), [landscape](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/ux/110-land-pill.jpg), [small phone, 200% text](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/small33/ux/068-font20-pill.jpg)

#### F6. Unsaved notes are thrown away
- **Fixed in `109a339`:** drafts survive Home, a tap outside, rotation and the app being killed. Save and Cancel clear them. Five device setups, plus the release build. [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-12/tablet36/fixui/010-draft-home.jpg) (after Home).
- **Steps:** type a note, then press Home or tap outside the sheet.
- **Result:** the text is gone with no warning. Rotation is safe.
- **Seen on:** API 33, 36 and 37. Confirmed.
- **Cause:** the draft lives only in the screen (`ui/sheets/NotesSheetActivity.kt:75-79`), which closes when you leave it.
- **Fix:** save drafts automatically. **Effort: S**
- **Evidence:** [after Home](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/sheets/042-notes-after-home.jpg), [after tapping outside](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/sheets/044-notes-outside.jpg)

#### F7. Shizuku can never connect
- **Fixed in `be94f63`:** the provider is now in the installed app on API 33 and 36, debug and release. **Connecting to the real Shizuku app is still untested.** [Evidence](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-12/phone36/extras/results.json) (results).
- **Result:** the provider that Shizuku delivers its connection to does not exist in the installed app.
- **Seen on:** API 33 and 36, debug and release. Confirmed. The real Shizuku app was not installed, so the full hand-off was not tried.
- **Cause:** `AndroidManifest.xml` does not declare `rikka.shizuku.ShizukuProvider`, and the libraries do not add it.
- **Fix:** declare the provider as Shizuku's documentation describes, then test with Shizuku running. **Effort: S**
- **Evidence:** [results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_extras/results.json)

### P2

#### F8. A full disk crashes the app and removes the wallpaper
- **Result:** saving an edit crashes the app, it crashes again on restart, and Android goes back to the stock wallpaper. The layout is intact once space is freed.
- **Seen on:** API 33 and 36, debug and release. Confirmed.
- **Cause:** database errors from `data/preset/PresetRepository.kt` are not caught.
- **Fix:** catch them, keep the last layout in memory, and tell the user. **Effort: M**
- **Evidence:** [home screen afterwards](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_confirm/022-home-after.jpg)
- **Fixed in `739c665`, `a528996`:** nine full-disk edits and three full-disk notes, on API 33 and 36 plus the release build. The app and wallpaper stayed up, a message explains the problem, and the edit was saved by itself once there was room. An unsaved note stays open. Evidence: [message](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone36/fixdisk/006-while-full.jpg)

#### F9. Weather does not recover from an outage
- **Result:** after a restart offline the forecast is gone, although `docs/integrations/open-meteo-weather.md` promises a saved copy. When the network returns, the error stays for at least 5 minutes until you tap Refresh. The error shows raw technical text.
- **Seen on:** API 33, 36 and 37. Confirmed.
- **Cause:** `data/telemetry/WeatherRepository.kt` caches in memory only and has no retry when the network returns.
- **Fix:** store the last forecast, retry on reconnect, use plain wording. **Effort: M**
- **Evidence:** [sheet after 5 minutes](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-9/phone36/guardwhy/009-sheet.jpg)
- **Fixed in `27c1f4d`:** the last forecast survives an offline restart. A forecast that never loaded appeared within 40 seconds of the network returning, and errors are in plain words. Four device setups plus the release build. Evidence: [results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-17/small33/fixp2/results.json)

#### F10. Auto-rotate and Do Not Disturb cannot get their permissions
- **Result:** auto-rotate opens Settings and never toggles. Do Not Disturb sends you to a list that does not contain GlassCanvas. It does toggle once access is forced from a computer.
- **Seen on:** API 33 and 36. Confirmed.
- **Cause:** `WRITE_SETTINGS` and `ACCESS_NOTIFICATION_POLICY` are missing from the manifest (`data/telemetry/DockUtilityExecutor.kt:181`, `:208`).
- **Fix:** declare both and send users to the right grant screens. **Effort: S**
- **Evidence:** [Do Not Disturb list](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_extras/007-dnd-list-end.jpg)
- **Fixed in `ca8b4d4`:** auto-rotate opens the page for its own permission and toggles once allowed. GlassCanvas is now on the Do Not Disturb access list. Evidence: [list](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-18/phone36/extras/005-dnd-list.jpg)

#### F11. Deleting is instant, with no undo
- Applies to presets (`ui/editor/PresetsPopup.kt:84`) and notes (`ui/sheets/NotesSheetActivity.kt:215`).
- **Seen on:** presets on API 36 (two runs), notes on API 33, 36 and 37. Confirmed.
- **Fix:** offer Undo. **Effort: S**
- **Evidence:** [preset](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/presets/009-after-delete.jpg), [note](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/sheets/047-note-deleted.jpg)
- **Fixed in `23c44b1`:** deleted presets and notes come back exactly as they were. Undo is offered for 8 seconds for presets and 10 for notes. Four device setups plus the release build. Evidence: [preset](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone36/fixp2/011-deleted.jpg)

#### F12. One slider drag uses most of the undo history
- **Result:** a single opacity drag took 19 to 21 undos to reverse. The limit is 25.
- **Seen on:** API 36, two runs. Confirmed.
- **Cause:** every slider movement saves an undo step (`ui/editor/EditorViewModel.kt:265`).
- **Fix:** record one step per drag. **Effort: S**
- **Evidence:** [results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/editor/results.json)
- **Fixed in `afdf15f`:** one drag now takes one undo. API 36. Evidence: [results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone36/editor/results.json)

#### F13. Large text breaks layouts
- **Result:** at 200% text, "Close" becomes a vertical column of letters, calendar dates are cut off, and button labels split mid-word. On the small phone, stats labels overlap their bars even at normal size.
- **Seen on:** phone and small phone, one run each.
- **Cause:** fixed-width rows, a fixed calendar cell height, and a 12 dp minimum stats row that is smaller than its content (`engine/ModuleContentRenderer.kt`, `drawSystemStats`).
- **Fix:** let headers wrap, let cells grow, hide stats that do not fit. **Effort: M**
- **Evidence:** [sheet header](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/ux/078-font20-Notifications.jpg), [calendar](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/ux/083-font20-ClockDetail.jpg), [small phone stats](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/small33/ux/014-dark-home.jpg)
- **Fixed in `faaa6b3`, `c3529fd`:** screenshots at 200% text were read by eye on the phone and small phone. Labels stay whole, calendar days fit, and the stats card drops its last rows when there is no room. Evidence: [theme editor](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/small33/fixp2/044-f20-edit-Theme.jpg)

#### F14. Colour swatches are invisible to screen readers
- **Result:** colour swatches have no spoken label and are 34 to 38 dp wide, below the recommended 48 dp. On the phone, 151 of 1,327 tappable items sampled across all screens had no label.
- **Cause:** no content description in `ui/editor/ColorHuePickerSection.kt:94`.
- **Fix:** name each colour and widen the touch area. **Effort: S**
- **Evidence:** [item list](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/ux/targets.json)
- **Fixed in `7db2b0c`:** every colour in the theme editor has its own name and a 48 dp touch area. TalkBack itself has not been tried. Evidence: [item list](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/phone36/fixp2/swatches.txt)

#### F15. Foldables: borrowed cards cannot be edited
- **Result:** when only one screen has a layout, the wallpaper adapts it to the other. The editor draws those cards without edit buttons and covers them with "Tap the tool button to add a module".
- **Seen on:** foldable, two runs. Confirmed.
- **Fix:** offer "Copy this layout here". **Effort: M**
- **Evidence:** [editor](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/fold36/fold/016-projected-editor.jpg)
- **Fixed in `902ce23`, `868b017`:** "Copy this layout here" makes an editable copy for the current screen. Evidence: [before](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/fold36/fold/018-projected-editor.jpg), [after](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/fold36/fold/019-copied.jpg)

#### F16. Three of the four built-in presets overlap
- **Result:** cards run 3 to 6% of the screen height into the dock in One UI Glass, Aurora HUD and Fold Pro Bento. One UI Glass is the default.
- **Cause:** positions in `domain/template/BuiltInTemplates.kt`. Confirmed.
- **Fix:** adjust positions and add a unit test for overlaps. **Effort: S**
- **Evidence:** [default preset](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/wallpaper/004-default-on-home.jpg)
- **Fixed in `48a54a5`:** no overlaps on any of four device setups, and a unit test keeps it that way. **Only new installs get the corrected layouts.** Existing presets are left as they are. Evidence: [default preset](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone36/fixp2/001-built-in.jpg)

#### F17. Web Shortcuts cannot be added
- The card type works in presets but is missing from the add list in `ui/editor/AddModulePopup.kt:73`. Confirmed.
- **Fix:** add it. **Effort: S**
- **Evidence:** [add list](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/editor/031-add-card-WEB_SHORTCUTS-end.jpg)
- **Fixed in `08210f9`:** it is in the add list and is saved. Four device setups plus the release build. Evidence: [card](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/phone36/fixp2/015-web-shortcuts.jpg)

#### F18. Extreme input crashes the app
- **Preset file with 4,000 nested folders:** crashes on import, API 36 debug and release. Existing presets survive. Confirmed.
- **Search with 10,000 opening brackets:** crashes on API 33 and 37, not on 36. 2,000 brackets were fine.
- **Cause:** unlimited recursion in the preset reader and in `data/telemetry/GlobalSearchEngine.kt:394`.
- **Fix:** cap nesting depth in both. **Effort: S**
- **Evidence:** [import](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-7/phone36/presets/results.json), [search](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone33/confirm/results.json)
- **Fixed in `ac5f6d7`:** 4,000 nested folders are refused with a message, and 10,000 brackets no longer close search, including on API 33. Evidence: [import](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone36/presets/results.json), [search](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-15/phone33/fixp2/results.json)

#### F19. You can build a preset that cannot be re-imported
- The editor saves a 65th card, but import rejects more than 64 (`data/preset/PresetJsonCodec.kt:15`). API 33 and 36. Confirmed.
- **Fix:** apply the same limit when adding. **Effort: S**
- **Evidence:** [results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone33/confirm/results.json)
- **Fixed in `d703855`, `a528996`:** the 65th card is refused with a reason. Four device setups plus the release build. Evidence: [message](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-16/phone36/fixp2/016-full.jpg)

#### F20. Clear-sky live weather works hard for no visible change
- **Result:** no movement detected in two runs, yet it redraws as often as other animated backgrounds and uses about half a processor core on the emulator.
- **Cause:** the clear-day effect changes only a faint ray pattern (`engine/AgslShaders.kt:134`).
- **Fix:** draw it at a very low rate, or make the movement visible. **Effort: S**
- **Evidence:** [measurements](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_perfmatrix/results.json)
- **Fixed in `2cb45a6`:** a clear day is drawn about 3.5 times a second. On the small phone it uses 27% of a core. Taps still open cards at once, and other weather keeps its full rate. Evidence: [measurements](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-17/small33/fixp2/results.json)

### P3

The fixes were checked on five device setups (API 33, 36 and 37, small phone, tablet) and the release build.

| # | Finding | Suggested fix | Effort | Fixed in, and what was seen |
|---|---|---|---|---|
| F21 | City search while offline says "No matching cities" | Say there is no connection | S | `6010340`: The message says there is no connection, and search works again once online. [Offline](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/006-offline-search.jpg) |
| F22 | The 32 dp grid option is cut off when the menu is on the right | Wrap the row | S | `655159c`: All four sizes fit at 100% and 200% text. The earlier tool menu fix (F5) had already solved it at normal size. [200% text](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/010-grid.jpg) |
| F23 | The editor briefly shows the default layout before yours loads | Wait for the saved layout | S | `5af8d20`: Black, then your layout, in frames read by eye. [Frames](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/first-frames-0.jpg) |
| F24 | Tapping a shortcut to a removed app does nothing | Show a message | S | `07b460c`, `8916625`: A message says the app may have been removed. Other dock messages, such as "Flashlight unavailable", were hidden by Android too and now use the same way round it. [Message](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-20/phone36/fixp3/053-removed-app.jpg) |
| F25 | Calculator does not understand `2^10`, `2(3)` or `1,000+1` | Support them | S | `fdc8b9d`, `0934033`, `d8e72b0`: Correct on every device. On short screens the answer was first out of view, now fixed. [Small phone](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-21/small33/fixp3/054-calc.jpg) |
| F26 | Stacked cards hide the lower card's edit button | Offset the buttons | S | `b4b276e`: Three stacked cards can each be opened. [Buttons](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/060-stacked.jpg) |
| F27 | Copies pile up as "Copy Copy Copy" | Number them | S | `5096d14`: "Night Copy", "Night Copy 2" and so on. [Copies](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/065-copies.jpg) |
| F28 | Battery card shows RAM, storage and thermal switches that do nothing (from code) | Remove them | S | `84df715`: The three switches are gone. [Card](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/064-battery-content.jpg) |
| F29 | Black background with a stats card redraws twice a minute, so "0 fps idle" is not exact | Reword the claim | S | `f16d6e6`: README reworded. Nothing to run. |
| F30 | No reduced animation in battery saver | Lower the frame rate | S | `c1e6381`: Small phone: 20 to 15 frames a second, and 75% to 51% of a core. **Shown there only:** the other emulators draw fewer than 15 anyway. [Results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-20/small33/fixp3/results.json) |
| F31 | A 108-megapixel photo stalled the editor (63 and 117 frames skipped in two runs) | Decode off the main thread | S | `35f284d`: Opening the editor skips at most about 25 more frames with the photo than with a black background. [Results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-20/phone36/fixp3/results.json) |
| F32 | Purple controls clash with the cyan accent | Use the accent colour | S | `918082a`: No purple controls left in the editor or any pop-up, dark or light, read by eye. [Dark](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/086-dark-SystemStats.jpg), [light](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-19/phone36/fixp3/096-light-SystemStats.jpg) |

## Unresolved: startup freeze

"GlassCanvas isn't responding" appeared at the first launch in 4 of 35 jobs in runs 7 and 8, including one release build that stayed stuck through several checks. A further 15 first launches in a row were clean.

Both traces examined show the app waiting for the graphics system to finish drawing. The emulator draws on the processor and was heavily loaded, so this is probably not an app bug, but that is not proven. **Check cold starts on a real mid-range phone before release.**

## Unresolved: wallpaper after a reboot

Found while checking F21 to F32. The first audit rebooted too rarely to see it. The original app (`9b72bad`) and the fixed one were then rebooted in turn on the same emulators, with a tap on a card as soon as the home screen appeared.

| | Original app | Fixed app |
|---|---|---|
| API 33: black for 90 seconds, taps ignored | 2 of 24 reboots | 0 of 24 (but 1 of 3 in the run before) |
| API 36: "isn't responding" soon after the reboot | 11 of 12 | 10 of 12 |

- **API 33:** Android itself lists the wallpaper as not visible, so it is never asked to draw ([state after a bad reboot](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-21/phone33/reboots@0/base-3-app.txt)). It is not known whether a real phone does this, or what brings it back; the test stopped after 90 seconds.
- **API 36:** the traces read show the app waiting for Android's drawing thread, as in the startup freeze ([trace](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-20/phone36/wallpaper/anr-reboot-1.txt)). In most cases the card worked again within about 35 seconds.
- **Next step:** reboot a real phone ten times.

## Performance

Release build. **These numbers compare modes with each other. They are not real-phone frame rates or battery figures.**

### Backgrounds
Median frames per second, with processor use as a share of one core. Five samples each.

| Background | No cards | 6 cards, blur | 6 cards, no blur | 20 cards, blur | 20 cards, no blur |
|---|---|---|---|---|---|
| Liquid Glass | 10.8 (46%) | 4.3 (63%) | 8.7 (52%) | 3.8 (74%) | 8 (60%) |
| Mesh Gradient | 10.2 (46%) | 4.3 (63%) | 8 (52%) | 3.7 (76%) | 7.3 (59%) |
| Cyber Topo | 9.8 (46%) | 4.2 (62%) | 7.8 (53%) | 3.5 (74%) | 7.3 (60%) |
| Live weather, clear | 9.3 (50%) | 4 (65%) | 7.5 (54%) | 3.5 (75%) | 7.2 (60%) |
| Aurora | 8.8 (21%) | 4.5 (61%) | 8.8 (47%) | 3.7 (72%) | 8 (55%) |
| Silk Ribbons | 8.7 (48%) | 3.8 (64%) | 7.5 (53%) | 3.2 (69%) | 6.8 (57%) |
| Prism Caustics | 7.7 (49%) | 3.5 (63%) | 6.5 (55%) | 3 (72%) | 6.3 (60%) |
| Black | 0 (0%) | 0 (0%) | 0 (0%) | 0 (0%) | 0 (0%) |
| Solid colour | 0 (0%) | 0 (0%) | 0 (0%) | 0 (0%) | 0 (0%) |
| Photo | 0 (0%) | 0 (0%) | 0 (1%) | 0 (0%) | 0 (0%) |

- **Blur is the largest cost.** With six cards it roughly halves the frame rate on every animated background.
- **More cards cost less than blur.** Going from 6 to 20 cards takes off about a sixth.
- **Still backgrounds are almost free.**
- Spread for every sample is in the [raw results](https://github.com/Tortugas12/GlassCanvas/blob/audit-evidence/run-8/phone36/rel_perfmatrix/results.json).

### Other measurements

| Measure | Result |
|---|---|
| Editor cold start, median of 6 | 1.9 s and 1.8 s (two runs) |
| Editor warm start, median of 6 | 3.6 s and 2.5 s. Slower than cold, which is unexpected and worth a look on a real phone. |
| Sheet opening, medians | 0.8 to 1.4 s |
| Wallpaper hidden behind an app, 30 s | 0 frames |
| Screen off, 30 s | 0 frames |
| Editor left in background, 30 s | 0.15 to 0.28 s of processor time, small but above the near-zero baseline |
| Memory drift in soak, about 17 minutes per background | 0.7 MB or less |
| 280 sheet openings | No activity left in memory, at most 8 more file handles |
| Release download size | 3.7 MB |

One earlier run showed file handles rising from 160 to 471 over 200 openings. Three clean repeats did not, so it is not listed as a leak.

## Coverage

Results on `main`, before the fixes.

✅ passed · ⚠️ works with the findings listed · ❌ broken · – not run

| Area | Phone 36 | Phone 33 | Phone 37 | Fold 36 | Tablet 36 | Small 33 | Findings |
|---|---|---|---|---|---|---|---|
| Launch, apply, 10 backgrounds | ⚠️ | ✅ | ✅ | ⚠️ | ✅ | ✅ | F20, startup freeze |
| All 11 cards open their sheet | ✅ | ✅ | ✅ | ✅ | ✅ | ✅ | |
| Editor menus, edit and save | ⚠️ | ✅ | ✅ | ⚠️ | ✅ | ⚠️ | F5 |
| Drag, 8-way resize, snapping, undo, layers, lock | ⚠️ | – | – | – | – | – | F12, F22, F26 |
| Theme packs, card styles, fonts, photo | ⚠️ | – | – | – | – | – | F4, F31 |
| Presets, export and import | ⚠️ | ✅ | ✅ | ✅ | ✅ | ✅ | F11, F16, F18, F19 |
| Sheets in depth, with overload and denied permissions | ⚠️ | ⚠️ | ⚠️ | – | – | – | F6, F9, F11, F18, F25 |
| Dock: 22 actions, 5 item types, nested folders, bad links | ⚠️ | – | – | – | – | – | F10, F24 |
| Media card | ❌ | ❌ | ❌ | – | – | ❌ | F2 |
| Launcher Guard on | ❌ | ❌ | – | – | – | – | F3 |
| Taps with guard off: drawer, shade, swipe, long press | ✅ | – | – | – | – | – | |
| Fold and unfold, 200 cycles | – | – | – | ⚠️ | – | – | F15 |
| Backup and restore | ❌ | ❌ | – | – | – | – | F1 |
| Large text, right-to-left, landscape, light theme | ⚠️ | – | – | – | ⚠️ | ⚠️ | F4, F5, F13, F14 |
| Reboot, low memory, languages, time zone | ⚠️ | ⚠️ | – | – | – | – | Reboot: unresolved |

**Existing checks:** all 127 unit tests pass and lint reports no errors or warnings.

**Random input:** 5,000 events in the editor and 10,000 across the sheets, with no GlassCanvas crash. Android's own permission screen crashed once during the editor run. Smaller than the 70,000 planned, because the emulator was too slow. The soak was also shortened, from 60 to about 17 minutes per background.

**Handled safely:** 64 cards, 300 notifications, 5,000 files, 300 rapid taps, 100 app switches, 20 network drops, 10 malformed preset files and 6 hostile links.

### Not tested, or inconclusive
- **100 rapid preset switches:** blocked by a test-script problem.
- **Opening a calendar event:** the Calendar app opens, but on one device it said the event was not found. The test events may be the reason.
- **Shizuku with the real app running**, and TalkBack in use.
- **Live weather** other than clear sky.

## Check on a real phone

1. Launcher Guard on Samsung One UI: resting home, app drawer, folders, Finder, Edge Panel.
2. Ten cold starts after a fresh install, watching for a freeze.
3. Smoothness with six blurred cards, and battery use over a day for Liquid Glass against black.
4. Media card with Spotify or YouTube Music, after a reboot.
5. Fold and unfold on a real hinge.
6. Heat after 30 minutes on the home screen.
7. Shizuku with its real app, now that F7 is fixed.
8. Moving to a second phone, now that F1 is fixed.
9. Auto-rotate and Do Not Disturb from the dock, granting access when asked.
10. TalkBack in the theme editor, now that F14 is fixed.
11. Ten reboots, checking each time that the wallpaper appears and a tap on a card opens it.

## Running this again

Edit `audit/run.json` to choose suites and devices, then push. `compare_with` can name an older commit to build beside the current one, for the `abstart`, `abboot` and `reboots` suites. The workflow is [`emulator-audit.yml`](../.github/workflows/emulator-audit.yml) and the tests are in [`audit/driver`](driver).
