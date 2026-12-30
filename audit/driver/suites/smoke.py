"""Broad pass used on every other device / OS version and on the release build."""
from suites.common import *
from suites.looks import ALL
from suites.wallpaper import ST


def run(d):
    W, H = d.size()
    with d.check("launch"): d.editor(); time.sleep(3); d.snap("launch"); d.expect("EditorActivity" in d.top(), d.top())
    with d.check("apply"): apply_wallpaper(d); d.snap("home-default")
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=5, media=True)
    for bg in BACKGROUNDS:
        with d.check("bg-" + bg): d.seed(preset("sm", ALL, bg)); d.home(); time.sleep(3); d.snap("home-" + bg)
    for t, sh in ST:
        with d.check("tap-" + t, "opens " + sh): d.seed(preset("st", [mod(t, .06, .3, .88, .14)])); d.home(); time.sleep(2.5); d.tap(W * .5, H * .37); time.sleep(2.5); d.snap("sheet-" + sh + "-" + t); d.expect(sh + "Sheet" in d.top(), "top=" + d.top()); d.key("KEYCODE_BACK"); time.sleep(.8)
    with d.check("edit-and-save"):
        seed_editor(d, preset("ed", [mod("CLOCK", .1, .1, .8, .18)])); d.tap_label("Edit CLOCK"); sw = switch_for(d, "Show Seconds"); d.tap(*sw.c); time.sleep(.8); d.expect(any(m["config"].get("showSeconds") for p in ("compact", "expanded") for m in db(d)[0][p]), "not saved"); d.tap_label("Done"); d.snap("edited")
    with d.check("editor-popups"):
        for p in ("Cards", "Background", "Global Theme", "Presets", "Touch Guard"): pill(d, p); time.sleep(.6); d.snap("popup-" + p); d.key("KEYCODE_BACK"); time.sleep(.5)
    with d.check("import-export-serialisation"):
        pill(d, "Presets"); d.tap_label("Export"); time.sleep(3); d.tap_label(r"(?i)^save$", exact=False); time.sleep(3); f = d.sh("ls /sdcard/Download"); d.expect("json" in f, f); t = d.sh(f"cat '/sdcard/Download/{f.splitlines()[0]}'"); d.expect(json.loads(t)["compactModules"][0]["type"] == "CLOCK", t[:200])
    with d.check("calendar-permission"):
        d.home(); d.sheet("ClockDetail"); time.sleep(1); d.tap_label("Grant Calendar Access", scroll=True); time.sleep(2); d.tap_label(r"(?i)^allow$", exact=False); time.sleep(2); d.snap("cal-grant"); d.expect("ClockDetail" in d.top(), "sheet closed after the dialog; top=" + d.top()); d.home()
    with d.check("volume-and-wifi-panels"):
        for a in ("VOLUME_PANEL", "WIFI_PANEL", "CAMERA"): d.seed(preset("u", [mod("QUICK_DOCK", .06, .3, .88, .14, items=[{"id": "u", "label": a, "itemType": "UTILITY", "utilityAction": a}])])); d.home(); time.sleep(2.5); d.tap(W * .5, H * .37); time.sleep(3); d.snap(a); d.note(a + " " + d.sh("dumpsys window | grep mCurrentFocus")); d.home()
    d.metric("mem", d.mem())
