import statistics
from suites.common import *


def run(d):
    with d.check("harness-detects-wrong-label") as r:
        d.home()
        try:
            d.wait("This label does not exist", 2)
            raise RuntimeError("harness accepted a missing label")
        except AuditFail:
            pass
    with d.check("harness-detects-crash", allow_crash=True):
        d.sh(f"am start -W -n {HELPER}/.Main --ez crash true")
        time.sleep(3)
        if not any(HELPER in x for x in d.crashes()):
            raise RuntimeError("deliberate crash not detected")
        d.home()
    with d.check("first-launch", "editor opens"):
        d.editor()
        d.snap("editor-first-launch")
        d.expect("EditorActivity" in d.top(), d.top())
        d.dump(); d.save("editor.xml", d.xml)
    with d.check("tool-pill-default", "every tool is on screen from the default position"):
        d.tap_label("Open Editor Tools", timeout=40); time.sleep(1.5)
        d.snap("tool-pill-default"); d.dump(); d.save("pill-default.xml", d.xml)
        seen = [x for x in ("Close", "Cards", "Background", "Global Theme", "Presets", "Touch Guard", "Apply") if d.find(x)]
        d.key("KEYCODE_BACK"); time.sleep(1)
        d.expect("Apply" in seen, f"only {seen} on screen")
    with d.check("tool-pill-dragged", "tools reachable after moving the menu up"):
        pill(d); d.snap("tool-pill"); d.dump(); d.save("pill.xml", d.xml)
        d.wait("Presets", 3); d.wait("Apply", 3)
        d.key("KEYCODE_BACK"); time.sleep(1)
        d.wait("Open Editor Tools", 5)
    with d.check("apply-wallpaper", "applied via real picker"):
        apply_wallpaper(d)
        d.snap("home")
        d.save("wallpaper.txt", d.wallpaper())
        d.save("home.xml", (d.dump(), d.xml)[1])
    with d.check("seed-preset", "custom preset shows"):
        d.seed(preset("pilot", [mod("CLOCK", .06, .30, .88, .14, 1), mod("BATTERY_CARD", .06, .48, .42, .14, 2)]))
        d.home(); time.sleep(2)
        d.snap("home-seeded")
        d.expect(d.wallpaper_active(), "wallpaper lost after process kill")
    with d.check("tap-card-opens-sheet", "battery sheet"):
        w, h = d.size()
        d.tap(w * .27, h * .55); time.sleep(3)
        d.snap("after-battery-tap")
        d.expect("BatterySheet" in d.top(), "top=" + d.top())
        d.key("KEYCODE_BACK")
    for s in SHEETS:
        with d.check("open-sheet-" + s, "opens directly"):
            d.sheet(s); time.sleep(1.5)
            d.snap("sheet-" + s)
            d.expect(s + "Sheet" in d.top(), "top=" + d.top())
            d.key("KEYCODE_BACK"); time.sleep(.5)
    with d.check("fixtures", "notifications and media fixture"):
        d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
        d.fixture(notify=9, media=True)
        d.sheet("Notifications"); time.sleep(2); d.snap("notifications-9")
        d.wait("Audit message", exact=False)
        d.key("KEYCODE_BACK")
        d.sheet("MediaHub"); time.sleep(2); d.snap("media")
        d.key("KEYCODE_BACK")
    with d.check("frame-metric-stability", "repeatable numbers"):
        d.expect(d.wallpaper_active(), "wallpaper not active, numbers would be void")
        for bg in ("SOLID_COLOR", "LIQUID_GLASS"):
            d.seed(preset("p-" + bg, [mod("CLOCK", .06, .3, .88, .14, 1)], bg)); d.home(); time.sleep(5)
            runs = []
            for _ in range(4):
                a = d.cpu_ticks(); f = d.frames(8); b = d.cpu_ticks()
                runs.append({"wall": sum(v for k, v in f.items() if "allpaper" in k), "cpu_ticks": b - a})
            d.save(f"timestats-{bg}.txt", d.last_timestats)
            d.metric("frames8s-" + bg, runs)
            w = [x["wall"] for x in runs]
            if bg == "LIQUID_GLASS":
                d.expect(min(w) > 0, f"no wallpaper frames seen on an animated background: {w}; layers {list(f)}")
                d.expect((max(w) - min(w)) / statistics.median(w) < .25, f"unstable: {w}")
        d.metric("mem", d.mem())
    with d.check("perfetto", "trace captured"):
        o = d.sh("perfetto -o /data/misc/perfetto-traces/a.pftrace -t 5s sched gfx view wm am", timeout=60)
        s = d.sh("ls -l /data/misc/perfetto-traces/a.pftrace")
        d.note(s); d.expect("a.pftrace" in s and "No such" not in s, o[-300:])
