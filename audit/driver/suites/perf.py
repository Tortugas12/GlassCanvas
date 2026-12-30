"""Release-build performance. Numbers are comparisons on a software-rendered emulator."""
import statistics as st
from suites.common import *


def md(v): return {"median": round(st.median(v), 1), "min": min(v), "max": max(v), "n": len(v)}


def cards(n, blur=True):
    c = 2 if n <= 6 else 4; r = max(1, -(-n // c)); hh = .8 / r
    return [mod(["CLOCK", "BATTERY_CARD", "SYSTEM_STATS", "CALENDAR_DATE"][i % 4], .02 + (i % c) * (.96 / c), .08 + (i // c) * hh, .96 / c - .02, hh - .015, i) for i in range(n)]


def sample(d, secs=8, reps=3):
    fr, cp, rt = [], [], []
    for _ in range(reps):
        a = d.cpu_ticks(); f = d.frames(secs); b = d.cpu_ticks()
        fr.append(round(sum(v for k, v in f.items() if "allpaper" in k) / secs, 2)); cp.append(round((b - a) / secs, 1))
    return {"fps": md(fr), "cpu_pct_of_core": md(cp)}


def run(d):
    d.editor(); time.sleep(3); apply_wallpaper(d); d.sh(f"cmd package compile -m speed-profile -f {PKG}")
    with d.check("cold-start", "editor cold start"):
        v = []
        for _ in range(7): d.home(); d.sh(f"am force-stop {PKG}"); time.sleep(2); o = d.sh(f"am start -W -n {EDITOR}"); v.append(int(re.search(r"TotalTime: (\d+)", o).group(1))); time.sleep(2)
        d.metric("cold-start-ms", md(v[1:])); v = []
        d.note("wallpaper still set after force-stop: " + str(d.wallpaper_active()))
        for _ in range(6): d.key("KEYCODE_BACK"); d.home(); o = d.sh(f"am start -W -n {EDITOR}"); m = re.search(r"TotalTime: (\d+)", o); v.append(int(m.group(1)) if m else 0); time.sleep(1.5)
        d.metric("warm-start-ms", md(v))
    with d.check("restore-wallpaper"):
        if not d.wallpaper_active(): apply_wallpaper(d)
    with d.check("editor-main-thread-start", "main-thread stalls at start"):
        d.home(); d.sh(f"kill -9 $(pidof {PKG})"); time.sleep(2); d.adb("logcat", "-c"); d.editor(); time.sleep(3); s = re.findall(r"Skipped (\d+) frames", d.adb("logcat", "-d", "-s", "Choreographer")); d.metric("editor-start-skipped-frames", s)
        g = d.sh(f"dumpsys gfxinfo {PKG} | head -40"); d.save("gfx-start.txt", g)
    with d.check("trace-editor-start", "where start time goes"):
        d.home(); d.sh(f"kill -9 $(pidof {PKG})"); time.sleep(2); d.sh("atrace --async_start -a " + PKG + " -b 16384 view gfx am wm res dalvik sched"); d.editor(); time.sleep(3); t = d.sh("atrace --async_stop", timeout=120); lines = [l for l in t.splitlines() if "tracing_mark_write" in l]; d.save("trace-start.txt", "\n".join(lines)[:1500000])
    with d.check("sheet-open-time", "launch time of each sheet"):
        r = {}
        for s in SHEETS:
            v = []
            for _ in range(4): d.home(); o = d.sheet(s); m = re.search(r"TotalTime: (\d+)", o); v.append(int(m.group(1)) if m else 0); time.sleep(.8); d.key("KEYCODE_BACK"); time.sleep(.6)
            r[s] = md(v[1:])
        d.metric("sheet-open-ms", r)
    with d.check("background-matrix", "10 backgrounds x 0/6/20 cards x blur on/off"):
        r = {}
        for bg in BACKGROUNDS:
            for n in (0, 6, 20):
                for blur in ((26, 0) if n else (26,)):
                    d.seed(preset("pm", cards(n), bg, theme={"blurRadiusDp": blur, "cardStyle": "FROSTED_GLASS"})); d.home(); time.sleep(4); r[f"{bg}/{n}/{'blur' if blur else 'noblur'}"] = sample(d, 6, 3); d.metric("matrix", r)
    six = cards(6)
    with d.check("idle-black", "README: true 0 fps idle on pure black"):
        d.seed(preset("ib", [m for m in six if m["type"] != "CLOCK"], "OLED_PURE_BLACK")); d.home(); time.sleep(10); v = []
        for _ in range(3): f = d.frames(60); v.append(sum(x for k, x in f.items() if "allpaper" in k))
        d.metric("idle-black-frames-per-min", v); d.expect(max(v) == 0, f"frames per idle minute: {v}")
    with d.check("hidden-wallpaper", "no drawing while another app covers it"):
        d.seed(preset("hw", six, "LIQUID_GLASS")); d.home(); time.sleep(3); d.sh("am start -a android.settings.SETTINGS"); time.sleep(6); a = d.cpu_ticks(); f = d.frames(30); b = d.cpu_ticks(); n = sum(v for k, v in f.items() if "allpaper" in k); d.metric("hidden", {"frames30s": n, "cpu_ticks": b - a}); d.expect(n == 0, f"{n} frames"); d.home()
    with d.check("editor-in-background", "editor stops animating after leaving it"):
        d.seed(preset("eb", six, "OLED_PURE_BLACK")); d.home(); d.sh("am start -a android.settings.SETTINGS"); time.sleep(8); a = d.cpu_ticks(); time.sleep(30); b0 = d.cpu_ticks() - a
        d.home(); d.seed(preset("eb2", six, "LIQUID_GLASS")); d.home(); d.sh("am start -a android.settings.SETTINGS"); time.sleep(8); a = d.cpu_ticks(); time.sleep(30); b1 = d.cpu_ticks() - a
        d.editor(); time.sleep(3); d.sh("am start -a android.settings.SETTINGS"); time.sleep(8); a = d.cpu_ticks(); time.sleep(30); b2 = d.cpu_ticks() - a
        d.metric("bg-cpu-ticks-30s", {"never-opened-editor-black": b0, "never-opened-editor-animated": b1, "after-editor-animated": b2}); d.expect(b2 < b1 + 15, f"CPU ticks in 30 s hidden: {b1} before opening the editor, {b2} after")
        t = d.sh("atrace -t 3 -a " + PKG + " view gfx sched"); d.note("Choreographer callbacks from app in 3 s: " + str(len(re.findall(r"Choreographer#doFrame", "\n".join(l for l in t.splitlines() if f"-{d.pid()} " in l or f"|{d.pid()}|" in l)))))
    with d.check("screen-off", "nothing runs with the screen off"): d.home(); d.sh("svc power stayon false"); d.key("KEYCODE_SLEEP"); time.sleep(6); a = d.cpu_ticks(); f = d.frames(30); b = d.cpu_ticks(); n = sum(v for k, v in f.items() if "allpaper" in k); d.metric("screen-off", {"frames30s": n, "cpu_ticks": b - a}); d.key("KEYCODE_WAKEUP"); d.sh("wm dismiss-keyguard; svc power stayon true"); d.expect(n == 0 and b - a < 30, f"{n} frames, {b-a} ticks")
    with d.check("battery-saver", "animation slows in battery saver"):
        d.home(); time.sleep(3); x = sample(d, 6, 3); d.sh("dumpsys battery unplug; settings put global low_power 1"); time.sleep(4); y = sample(d, 6, 3); d.sh("settings put global low_power 0; dumpsys battery reset"); d.metric("battery-saver", [x, y]); d.expect(y["fps"]["median"] < x["fps"]["median"] * .7, f"fps {x['fps']['median']} -> {y['fps']['median']}")
    with d.check("huge-photo-decode", "photo background decode does not stall the UI"):
        from PIL import Image
        Image.effect_noise((3000, 2250), 60).convert("RGB").resize((12000, 9000)).save("/tmp/h.jpg", quality=85); d.adb("push", "/tmp/h.jpg", "/sdcard/Pictures/h.jpg"); d.sh("content call --method scan_volume --uri content://media --arg external_primary"); time.sleep(4); i = re.search(r"_id=(\d+)", d.sh("content query --uri content://media/external/images/media --projection _id")); d.sh(f"pm grant {PKG} android.permission.READ_MEDIA_IMAGES")
        d.seed(preset("hp", six, "CUSTOM_IMAGE", imageUri="content://media/external/images/media/" + i.group(1))); d.adb("logcat", "-c"); d.home(); d.editor(); time.sleep(5); s = [int(x) for x in re.findall(r"Skipped (\d+) frames", d.adb("logcat", "-d", "-s", "Choreographer"))]; d.metric("photo-108MP-skipped-frames", s); d.metric("photo-mem", d.mem()); d.expect(max(s or [0]) < 60, f"main thread skipped {s} frames")
    with d.check("editor-drag-jank", "dragging a card"):
        W, H = d.size(); r = {}
        for n in (6, 20):
            seed_editor(d, preset("dj", cards(n), "LIQUID_GLASS")); time.sleep(2); m = cards(n)[0]["bounds"]; x, y = W * (m["x"] + m["width"] / 2), H * (m["y"] + m["height"] / 2); d.tap(x, y); d.sh(f"dumpsys gfxinfo {PKG} reset"); d.swipe(x, y, W * .6, H * .6, 2500); d.swipe(W * .6, H * .6, x, y, 2500); g = d.sh(f"dumpsys gfxinfo {PKG} | head -40"); r[n] = re.findall(r"(?:Total frames rendered: \d+|Janky frames: [^\n]*|\d+th percentile: \d+ms)", g)[:7]
        d.metric("drag-jank", r)
