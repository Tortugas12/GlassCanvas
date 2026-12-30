"""Why taps stop with the launcher guard on, and home-screen checks that a removed wallpaper had voided."""
from suites.confirm import *
from hprof_statics import statics


def why(d, tag):
    d.sh("rm -f /data/local/tmp/h.hprof"); d.sh(f"am dumpheap {d.pid()} /data/local/tmp/h.hprof", timeout=200); time.sleep(12); d.adb("pull", "/data/local/tmp/h.hprof", "/tmp/h.hprof", timeout=300)
    try: r = statics("/tmp/h.hprof", f"{PKG}.engine.LauncherOverlayTracker")
    except Exception as e: r = {"error": repr(e)}
    keep = {k: v for k, v in r.items() if k in ("error", "guardConnected", "homeObstructed", "lastStateReason", "lastHomePackage")}; d.note(f"{tag}: {keep}"); return keep


def run(d):
    d.editor(); apply_wallpaper(d); CARD = [mod("CLOCK", .0, .12, 1.0, .72)]; home_with(d, CARD); comp = f"{PKG}/{PKG}.engine.GlassLauncherGuardService"
    with d.check("control"): why(d, "guard off"); n = sheets_opened(d); d.expect(n >= 4, f"{n}/5")
    d.sh(f"settings put secure enabled_accessibility_services '{comp}'; settings put secure accessibility_enabled 1"); time.sleep(4)
    with d.check("guard-reason-on-home", "guard sees the resting home screen as unobstructed"):
        d.home(); time.sleep(4); r = why(d, "resting home"); d.save("a11y.txt", d.sh("dumpsys accessibility")); d.save("windows.txt", d.sh("dumpsys window windows")); n = sheets_opened(d); d.note(f"{n}/5 taps opened"); r2 = why(d, "after five taps"); d.expect(n >= 4 and not r.get("homeObstructed"), f"{r} {r2} {n}/5")
    with d.check("guard-reason-second-try", "same after leaving and returning"):
        d.sh("am start -a android.settings.SETTINGS"); time.sleep(4); d.home(); time.sleep(5); r = why(d, "back home"); n = sheets_opened(d); d.expect(n >= 4, f"{r} {n}/5")
    d.sh("settings put secure enabled_accessibility_services ''"); time.sleep(2)
    with d.check("missing-app-tap", "a removed app is explained"): dock(d, [{"id": "a", "label": "Gone", "packageName": "com.not.installed", "itemType": "APP"}]); slot(d, 0, 1); d.snap("gone"); d.expect("auncher" not in d.top(), "tap does nothing, no message")
    with d.check("weather-after-outage", "forecast returns by itself; Refresh works"):
        w = [mod("WEATHER", .06, Y, .88, HT, weatherCity="Tokyo", weatherLat=35.68, weatherLon=139.69)]; d.sh("svc wifi disable; svc data disable"); time.sleep(3); home_with(d, w); time.sleep(5); d.sh("svc wifi enable; svc data enable"); time.sleep(300); d.snap("home-after-300s"); d.sheet("WeatherForecast"); time.sleep(3); auto = any(re.search(r"\d+°", x) for x in d.labels()); d.snap("sheet"); d.tap_label("Refresh"); time.sleep(5); man = any(re.search(r"\d+°", x) for x in d.labels()); d.home(); d.expect(auto, "needs a manual Refresh" if man else "Refresh does not help either")
    with d.check("light-preset-sheets", "a built-in preset's sheets are readable"):
        d.sh(f"pm clear {PKG}"); d.editor(); time.sleep(3); pill(d, "Presets"); d.tap_label("Minimal Frosted"); time.sleep(2); d.home()
        for s in ("WeatherForecast", "ClockDetail", "SystemStats", "Alarms"): d.sheet(s); time.sleep(2); d.snap("light-" + s); d.key("KEYCODE_BACK"); time.sleep(1)
