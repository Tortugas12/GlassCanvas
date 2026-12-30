"""Checks for the fixes in the editor and the sheets: tool menu, note drafts, light themes."""
from suites.common import *
from suites.looks import ALL
SH = ("Notifications", "Folder", "WeatherForecast", "SystemStats", "MediaHub", "ClockDetail", "Alarms", "Notes", "Battery", "Search")
P = lambda n, m: preset(n, m)


def menu_fits(d, tag):
    W, H = d.size(); d.tap_label("Open Editor Tools"); time.sleep(1.2); d.snap(tag); c, a = d.wait("Close"), d.wait("Apply")
    d.note(f"{W}x{H} Close {c.b} Apply {a.b}"); d.expect(c.b[1] >= 0 and a.b[3] <= H and a.b[2] <= W and a.b[3] - a.b[1] > 20, "menu does not fit")
    d.scroll_find("Presets"); d.snap(tag + "-scrolled"); d.tap_label("Presets"); time.sleep(1); d.expect(d.find("Duplicate") or d.find("Import"), "Presets did not open"); d.key("KEYCODE_BACK"); time.sleep(.6)


def run(d):
    W, H = d.size(); d.editor(); d.sh("settings put system accelerometer_rotation 0")
    with d.check("menu-default-position", "menu opens fully on screen where the button starts"): seed_editor(d, P("m", [])); menu_fits(d, "menu")
    with d.check("menu-apply-works"): seed_editor(d, P("m", [])); d.tap_label("Open Editor Tools"); time.sleep(1); d.tap_label("Apply"); time.sleep(4); d.snap("apply"); d.expect(PKG not in d.top(), d.top()); d.home()
    with d.check("menu-large-text"): d.sh("settings put system font_scale 2.0"); time.sleep(3); seed_editor(d, P("m", [])); menu_fits(d, "menu-font20")
    d.sh("settings put system font_scale 1.0"); time.sleep(3)
    with d.check("menu-other-orientation"): d.sh("settings put system user_rotation 1"); time.sleep(3); seed_editor(d, P("m", [])); menu_fits(d, "menu-rotated")
    d.sh("settings put system user_rotation 0"); time.sleep(3)
    with d.check("menu-right-to-left"): d.sh("settings put global debug.force_rtl 1; setprop debug.force_rtl 1"); d.kill(); time.sleep(2); seed_editor(d, P("m", [])); menu_fits(d, "menu-rtl")
    d.sh("settings put global debug.force_rtl 0; setprop debug.force_rtl 0"); d.kill(); time.sleep(2)

    def typed(t): d.home(); d.sheet("Notes"); time.sleep(1.5); d.tap_label("+ Note"); field(d, "Title", t, False)
    def reopen(): d.home(); time.sleep(1); d.sheet("Notes"); time.sleep(2)
    with d.check("draft-home"): typed("Draft-one"); t = next(x for x in d.labels() if "raft-one" in x); d.note("typed " + t); reopen(); d.snap("draft-home"); d.expect(d.find(t), "draft lost")
    with d.check("draft-cancel", "Cancel really discards"): hide_ime(d); d.tap_label("Cancel"); time.sleep(1); reopen(); d.expect(not any("raft-one" in x for x in d.labels()) and d.find("+ Note"), "cancelled draft came back")
    with d.check("draft-outside-tap"): typed("Draft-two"); hide_ime(d); d.tap(W * .5, H * .05); time.sleep(1.5); reopen(); d.snap("draft-outside"); d.expect(d.find("Draft-two"), "draft lost")
    with d.check("draft-process-killed"): d.kill(); time.sleep(2); reopen(); d.expect(d.find("Draft-two"), "draft lost")
    with d.check("draft-save", "saving keeps the note once and clears the draft"):
        hide_ime(d); d.tap_label("Save Note", scroll=True); time.sleep(1.5); reopen(); d.snap("draft-saved"); l = d.labels(); d.expect(l.count("Draft-two") == 1 and "+ Note" in l, str(l)[:300])
    with d.check("draft-rotate"): typed("Draft-three"); hide_ime(d); d.sh("settings put system user_rotation 1"); time.sleep(3); d.sh("settings put system user_rotation 0"); time.sleep(3); d.expect(d.find("Draft-three"), "draft lost"); hide_ime(d); d.tap_label("Cancel"); d.home()

    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=5, media=True); d.sh(f"pm grant {PKG} android.permission.READ_CALENDAR")
    M = [dict(m) for m in ALL]; M[1]["config"] = {"weatherCity": "Tokyo", "weatherLat": 35.68, "weatherLon": 139.69}
    MF = {"accentArgb": 0xFFE2E8F0, "useDarkGlass": False}; SO = {"accentArgb": 0xFF4F46E5, "useDarkGlass": False}
    for tag, th in (("minimal", MF), ("solar", SO), ("dark", {})):
        with d.check("sheets-" + tag, "for reading by eye"):
            d.seed(preset("s", M, "SOLID_COLOR", theme=th))
            for s in SH: d.sheet(s); time.sleep(1.5); d.snap(f"{tag}-{s}"); d.key("KEYCODE_BACK"); time.sleep(.6)
            d.sheet("Notes"); time.sleep(1); d.tap_label("+ Note"); time.sleep(1); d.snap(tag + "-note-editor"); hide_ime(d); d.tap_label("Cancel"); d.home()
