"""Load, churn and environment stress."""
import threading
from suites.common import *
from suites.presets import nested


def grid(n, types=MODULES):
    c = 6; return [mod(types[i % len(types)], .01 + (i % c) * .163, .04 + (i // c) * .083, .155, .075, i) for i in range(n)]


def run(d):
    W, H = d.size(); d.editor(); apply_wallpaper(d); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=20, media=True)
    base = d.mem(); d.metric("mem-base", base)
    with d.check("64-cards-wallpaper", "the maximum layout renders"): d.seed(preset("m64", grid(64), "LIQUID_GLASS")); d.home(); time.sleep(6); d.snap("64-home"); d.metric("mem-64", d.mem()); f = d.frames(8); d.metric("frames-64", {k: v for k, v in f.items() if "allpaper" in k})
    with d.check("64-cards-editor", "editor stays usable"): d.editor(); time.sleep(4); d.snap("64-editor"); d.sh(f"dumpsys gfxinfo {PKG} reset"); d.tap(W * .1, H * .08); d.swipe(W * .1, H * .08, W * .5, H * .6, 1500); time.sleep(1); g = d.sh(f"dumpsys gfxinfo {PKG} | head -40"); d.save("gfx-64.txt", g); d.note(" ".join(re.findall(r"(?:Janky frames: .*|\d+th percentile: \d+ms)", g)[:6]))
    with d.check("add-65th-card", "UI prevents a preset that cannot be re-imported"):
        pill(d, "Cards"); d.tap_label("Clock & Date", scroll=True, ) if False else d.scroll_find("Clock & Date", swipes=45); d.tap_label("Clock & Date"); time.sleep(1.5); n = len(db(d)[0]["compact"]); d.note(f"{n} cards"); d.expect(n <= 64, f"{n} cards saved; export of this preset is rejected on import (limit 64)")
    with d.check("preset-switch-100", "100 rapid switches"):
        d.sh(f"pm clear {PKG}"); d.editor(); time.sleep(3); apply_wallpaper(d); d.editor(); names = ["Aurora HUD", "Minimal Frosted", "Fold Pro Bento", "One UI Glass"]
        pill(d, "Presets"); pos = {n: d.wait(n).c for n in names}; op = None; d.key("KEYCODE_BACK"); time.sleep(.6)
        p = d.wait("Open Editor Tools").c; d.tap(*p); time.sleep(1); pr = d.wait("Presets").c; d.key("KEYCODE_BACK"); time.sleep(.5)
        for i in range(100): x = pos[names[i % 4]]; d.sh(f"input tap {p[0]} {p[1]}; sleep .35; input tap {pr[0]} {pr[1]}; sleep .35; input tap {x[0]} {x[1]}; sleep .35")
        time.sleep(2); d.snap("after-100"); d.expect("EditorActivity" in d.top(), d.top()); d.metric("mem-after-100-switches", d.mem())
    with d.check("sheet-cycles-200", "200 open/close cycles do not leak"):
        d.home(); m0 = d.mem(); 
        for i in range(200):
            s = SHEETS[i % 10]; d.sh(f"am start -W -n {PKG}/.ui.sheets.{s}SheetActivity; sleep .3; input keyevent 4; sleep .2")
        time.sleep(5); d.sh(f"am send-trim-memory {PKG} RUNNING_CRITICAL"); d.sh(f"kill -10 $(pidof {PKG})"); time.sleep(4); m1 = d.mem(); d.metric("mem-sheet-cycles", [m0, m1]); act = re.findall(r"Activities:\s+(\d+)", d.sh(f"dumpsys meminfo {PKG}")); d.note(f"live activities {act}"); d.expect(int((act or ["0"])[0]) <= 2, f"{act} activities still in memory"); d.expect(m1["fds"] < m0["fds"] + 60 and m1["threads"] < m0["threads"] + 30, f"{m0}->{m1}")
    with d.check("tap-storm", "300 rapid taps on the wallpaper"): d.home(); d.sh("for i in $(seq 1 300); do input tap $((60+i*3)) $((600+i*2)); done", timeout=300); time.sleep(3); d.snap("tap-storm"); d.home()
    with d.check("wallpaper-visibility-storm", "100 app switches keep the wallpaper alive"):
        for i in range(100): d.sh("am start -a android.settings.SETTINGS >/dev/null; sleep .25; input keyevent 3; sleep .25")
        time.sleep(3); d.snap("visibility-storm"); d.expect(d.wallpaper_active() and d.pid(), "wallpaper died")
    with d.check("network-flap", "20 network drops"): 
        for i in range(20): d.sh("svc wifi disable; svc data disable; sleep 1; svc wifi enable; svc data enable; sleep 2")
        d.snap("after-flap")
    for loc in ("ar-EG", "de-DE", "ja-JP", "th-TH"):
        with d.check("locale-" + loc, "numbers, dates and saved data survive"):
            d.sh(f"cmd locale set-app-locales {PKG} --user 0 --locales {loc}"); d.seed(preset("lo", [mod("CLOCK", .06, .2, .88, .14, 0), mod("CALENDAR_DATE", .06, .36, .42, .14, 1), mod("SYSTEM_STATS", .52, .36, .42, .14, 2), mod("WEATHER", .06, .52, .88, .14, 3, weatherCity="Tokyo", weatherLat=35.68, weatherLon=139.69)])); d.editor(); time.sleep(4); d.snap("loc-" + loc); d.sheet("ClockDetail"); time.sleep(1.5); d.snap("cal-" + loc); d.sheet("WeatherForecast"); time.sleep(1.5); d.snap("wx-" + loc); d.home()
    d.sh(f"cmd locale set-app-locales {PKG} --user 0 --locales ''")
    with d.check("timezone-change", "clock follows the new zone"): d.home(); time.sleep(2); d.snap("tz0"); d.sh("cmd alarm set-timezone Pacific/Auckland"); time.sleep(3); d.snap("tz1"); d.note(d.sh("date")); d.sh("cmd alarm set-timezone Etc/UTC")
    with d.check("system-24h-setting", "new clocks follow the phone's 24-hour setting"): d.sh("settings put system time_12_24 24"); d.seed(preset("h", [mod("CLOCK", .06, .3, .88, .14)])); d.home(); time.sleep(2); d.snap("sys24"); d.note("manual review; use24HourClock default is false")
    with d.check("low-memory", "recovers after being killed for memory"): d.home(); d.sh(f"am send-trim-memory {PKG} COMPLETE; am kill {PKG}; kill -9 $(pidof {PKG})"); time.sleep(5); d.expect(d.wallpaper_active() and d.pid(), "not restarted"); d.snap("restarted")
    with d.check("full-storage", "edits on a full disk never corrupt presets"):
        seed_editor(d, preset("fs", [mod("CLOCK", .3, .4, .4, .15)])); free = int(d.sh("df /data | tail -1").split()[3]); d.sh(f"fallocate -l {max(free-200,1)}K /data/local/tmp/fill; dd if=/dev/zero of=/data/local/tmp/fill2 bs=4k 2>/dev/null", timeout=300); d.note(d.sh("df /data | tail -1"))
        d.tap(W * .5, H * .475)
        for i in range(15): d.swipe(W * .5, H * (.475 if i % 2 == 0 else .575), W * .5, H * (.575 if i % 2 == 0 else .475), 300); time.sleep(.3)
        time.sleep(2); d.note("top=" + d.top()); d.sh("rm -f /data/local/tmp/fill /data/local/tmp/fill2"); time.sleep(2); d.editor(); time.sleep(2); d.snap("after-full"); d.expect("EditorActivity" in d.top() and db(d), "editor or data lost")
    with d.check("dark-text-zoom", "display size and font changes while running"):
        for c in ("settings put system font_scale 2.0", "wm density 560", "wm density reset", "settings put system font_scale 1.0"): d.sh(c); time.sleep(3)
        d.snap("after-density"); d.expect("EditorActivity" in d.top(), d.top())
