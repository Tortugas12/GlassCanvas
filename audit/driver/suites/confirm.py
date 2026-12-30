"""Second look at every failure that had been seen only once, plus tests that separate likely causes."""
from suites.common import *
from suites.dock import dock, slot, U
from suites.sheets import cal
Y, HT = .30, .14


def home_with(d, mods, bg="SOLID_COLOR", **k): d.seed(preset("c", mods, bg, **k)); d.home(); time.sleep(3)


def region(d, box=None):
    W, H = d.size(); d.snap("region"); x0, y0, x1, y1 = box or (.08, Y + .01, .92, Y + HT - .01); return d.last.crop((int(W * x0), int(H * y0), int(W * x1), int(H * y1)))


def differs(a, b): return sum(1 for p, q in zip(a.resize((90, 40)).getdata(), b.resize((90, 40)).getdata()) if max(abs(i - j) for i, j in zip(p, q)) > 30)


def track_shown(d):
    """The fixture's album art has a khaki border; the empty card's art is teal."""
    im = region(d); n = sum(1 for r, g, b in im.resize((200, 60)).getdata() if r > 120 and g > 110 and b < 140 and r > b + 20); return n > 100


def sheets_opened(d, n=5):
    W, H = d.size(); ok = 0
    for _ in range(n):
        d.tap(W * .5, H * .4); time.sleep(2.2); hit = "Sheet" in d.top(); ok += hit
        if hit: d.key("KEYCODE_BACK")
        time.sleep(1.3)
    return ok


def run(d):
    W, H = d.size(); d.editor(); apply_wallpaper(d)
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
    M = [mod("MEDIA_PLAYER", .06, Y, .88, HT)]
    with d.check("media-after-process-start", "playing track is on the card after the app process starts"):
        d.fixture(media=True, title="Track 1"); home_with(d, M); time.sleep(10); d.expect(track_shown(d), "music is playing, card shows No Active Media")
    with d.check("media-after-app-switch", "card catches up after leaving home and coming back"):
        d.sh("am start -a android.settings.SETTINGS"); time.sleep(5); d.home(); time.sleep(4); d.expect(track_shown(d), "still No Active Media after an app switch")
    with d.check("media-started-later", "card notices music that starts while the wallpaper runs"):
        d.fixture(mediastop=True); time.sleep(3); d.fixture(media=True, title="Track 1"); time.sleep(5); d.expect(track_shown(d), "started playback never appears on the card")
    with d.check("media-after-sheet", "card is right once the media sheet has been opened"):
        d.sheet("MediaHub"); time.sleep(3); d.snap("mediahub"); d.home(); time.sleep(3); d.expect(track_shown(d), "still empty")
    with d.check("media-track-change", "a new track replaces the old one on the card"):
        if not track_shown(d): raise Blocked("card is empty")
        a = region(d, (.38, Y + .02, .9, Y + .07)); d.fixture(media=True, title="Completely Different Name"); time.sleep(6); b = region(d, (.38, Y + .02, .9, Y + .07)); d.expect(differs(a, b) > 15, "old title still shown")
    with d.check("media-buttons", "previous, play/pause, next reach the player"):
        if not track_shown(d): raise Blocked("card is empty")
        rx, ry, rw, rh = .06 * W, Y * H, .88 * W, HT * H; slot3 = rw * .6 / 3; bad = []
        for i, want in ((2, "next"), (0, "previous"), (1, "pause")):
            d.adb("logcat", "-c"); d.tap(rx + rw * .34 + slot3 * (i + .5), ry + rh * .73); time.sleep(2.5); l = d.adb("logcat", "-d", "-s", "AUDIT")
            if "media:" + want not in l: bad.append(want)
        d.expect(not bad, f"no effect: {bad}")
    CARD = [mod("CLOCK", .0, .12, 1.0, .72)]; comp = f"{PKG}/{PKG}.engine.GlassLauncherGuardService"
    def guard(on): d.sh(f"settings put secure enabled_accessibility_services '{comp if on else ''}'; settings put secure accessibility_enabled {int(on)}"); time.sleep(2)
    with d.check("guard-control-off", "taps open cards with the guard off"): guard(False); home_with(d, CARD); n = sheets_opened(d); d.expect(n >= 4, f"{n}/5")
    with d.check("guard-on-fresh", "taps open cards with the guard on"):
        guard(True); d.home(); time.sleep(3); n = sheets_opened(d); d.note(d.sh("dumpsys accessibility | grep -iE 'Bound services|Crashed|Binding' | cut -c1-300")); d.expect(n >= 4, f"only {n}/5 taps worked, no drawer opened yet")
    with d.check("guard-on-after-drawer", "taps work again after the app drawer closes"):
        d.home(); d.swipe(W * .5, H * .8, W * .5, H * .25, 250); time.sleep(2); d.snap("drawer"); d.home(); time.sleep(3); n = sheets_opened(d); d.expect(n >= 4, f"only {n}/5 taps worked")
    with d.check("guard-on-after-app", "taps work after returning from another app"):
        d.sh("am start -a android.settings.SETTINGS"); time.sleep(4); d.home(); time.sleep(3); n = sheets_opened(d); d.expect(n >= 4, f"only {n}/5 taps worked")
    with d.check("guard-recovers-when-off", "turning the guard off restores taps"):
        d.home(); d.dump(); d.save("launcher-home.xml", d.xml); d.note(str(sorted({x.id.split("/")[-1] for x in d.dump() if x.id}))); guard(False); d.home(); time.sleep(3); n = sheets_opened(d); d.expect(n >= 4, f"{n}/5")
    with d.check("sheet-leak", "repeated sheets release their files and screens"):
        home_with(d, CARD); r = []; hist = lambda: d.sh(f"ls -l /proc/{d.pid()}/fd | sed 's/.*-> //; s/[0-9]\\+/N/g' | sort | uniq -c | sort -rn | head -12")
        def cyc(s, n): d.sh(f"for i in $(seq {n}); do am start -W -n {PKG}/.ui.sheets.{s}SheetActivity >/dev/null; sleep .5; input keyevent 4; sleep .5; done; sleep 4; am send-trim-memory {PKG} COMPLETE; kill -10 $(pidof {PKG}); sleep 4; kill -10 $(pidof {PKG}); sleep 3", timeout=600)
        cyc("Battery", 3); d.save("fds-before.txt", hist())
        for s in ("Battery", "Battery", "Battery", "Notes", "Notes", "ClockDetail", "ClockDetail"):
            m0 = d.mem(); cyc(s, 40); m1 = d.mem(); act = re.search(r"Activities:\s+(\d+)", d.sh(f"dumpsys meminfo {PKG}")); r.append([s, m0["fds"], m1["fds"], m0["pss_kb"], m1["pss_kb"], int(act.group(1)) if act else None])
        d.save("fds-after.txt", hist()); d.metric("sheet-leak", r); d.note(str(r)); d.note(d.sh("dumpsys activity activities | grep -c 'Hist .*Sheet'")); d.expect(r[-1][2] < r[0][1] + 60, "file handles keep growing")
    with d.check("full-storage-recovery", "a full disk never takes the wallpaper down", allow_crash=True):
        seed_editor(d, preset("fs", [mod("CLOCK", .3, .4, .4, .15)])); free = int(d.sh("df /data | tail -1").split()[3]); d.sh(f"fallocate -l {max(free-200,1)}K /data/local/tmp/fill; dd if=/dev/zero of=/data/local/tmp/fill2 bs=4k 2>/dev/null", timeout=300)
        d.tap(W * .5, H * .475)
        for i in range(6):
            if "EditorActivity" not in d.top(): break
            d.swipe(W * .5, H * (.475 if i % 2 == 0 else .575), W * .5, H * (.575 if i % 2 == 0 else .475), 400); time.sleep(1)
        time.sleep(12); d.snap("while-full"); up = "EditorActivity" in d.top(); c = "\n".join(d.crashes()[:12]); d.sh("rm -f /data/local/tmp/fill /data/local/tmp/fill2"); time.sleep(4); act = d.wallpaper_active(); d.editor(); time.sleep(3); d.snap("after-freed"); names = [p["name"] for p in db(d)]
        d.note(f"editor survived: {up}; wallpaper still set: {act}; presets after: {names}\n{c}"); d.home(); time.sleep(2); d.snap("home-after"); d.expect(up and act, "app crashed on a full disk" + ("" if act else " and Android removed the wallpaper"))
    d.ensure_wallpaper()
    with d.check("add-65th-card", "UI stops at the 64 cards its own import accepts"):
        g = [mod("CLOCK", .02 + (i % 8) * .12, .05 + (i // 8) * .11, .11, .1, i) for i in range(64)]; seed_editor(d, preset("m", g)); pill(d, "Cards"); d.scroll_find("Clock & Date", swipes=45); d.tap_label("Clock & Date"); time.sleep(1.5); n = len(db(d)[0]["compact"]); d.expect(n <= 64, f"{n} cards saved, import limit is 64")
    with d.check("auto-rotate-one-tap", "toggles once the system allows it"):
        d.sh(f"appops set {PKG} WRITE_SETTINGS allow"); q = lambda: d.sh("settings get system accelerometer_rotation"); dock(d, [U("AUTO_ROTATE")]); a = q(); slot(d, 0, 1); b = q(); d.expect(a != b, f"{a}->{b}, opened {d.top()}"); d.home()
    with d.check("missing-app-tap", "a removed app is explained"): dock(d, [{"id": "a", "label": "Gone", "packageName": "com.not.installed", "itemType": "APP"}]); slot(d, 0, 1); d.snap("gone"); d.expect("auncher" not in d.top(), "tap does nothing, no message")
    for n in (100, 500, 2000, 10000):
        with d.check(f"search-brackets-{n}", "long nested brackets do not crash search"):
            d.sheet("Search"); time.sleep(1.5); f = d.find("(?i)search apps", exact=False); d.tap(*f.c) if f else None; time.sleep(1)
            for _ in range(n // 100): d.sh("input text '" + "(" * 100 + "'")
            time.sleep(4); d.expect("Search" in d.top(), "search closed"); d.home()
    with d.check("calendar-open-event", "tapping an event opens it"):
        d.sh(f"pm grant {PKG} android.permission.READ_CALENDAR"); cal(d, 60); d.home(); d.sheet("ClockDetail"); time.sleep(2.5); n = d.find("15"); d.tap(*n.c); time.sleep(1.5); d.snap("day-15"); n = d.scroll_find("Audit-event", exact=False); d.tap(*n.c); time.sleep(4); d.snap("event-open"); d.expect("ClockDetail" not in d.top(), "nothing opened: " + d.top()); d.home()
    with d.check("magnetic-snap", "card aligns to a neighbour's edge when dropped within 8 dp"):
        p = preset("mag", [mod("CLOCK", .2, .15, .4, .12, 0), mod("BATTERY_CARD", .3, .5, .4, .12, 1)]); p["snapSettings"] = {"magneticEnabled": True, "magneticThresholdDp": 8.0}; got = []
        for extra in (0, -10, -20, -30):
            seed_editor(d, p); d.tap(W * .4, H * .58); time.sleep(.5); d.swipe(W * .5, H * .58, W * .4 + extra, H * .63, 2000); time.sleep(1.2); got.append(round(one(d, 1)["bounds"]["x"], 4))
        d.note(f"x after drops: {got}"); d.expect(any(abs(x - .2) < .002 for x in got), f"never aligned to x=0.2: {got}")
    with d.check("weather-after-outage", "forecast returns by itself; Refresh works"):
        w = [mod("WEATHER", .06, Y, .88, HT, weatherCity="Tokyo", weatherLat=35.68, weatherLon=139.69)]; d.sh("svc wifi disable; svc data disable"); time.sleep(3); home_with(d, w); time.sleep(5); d.sh("svc wifi enable; svc data enable"); time.sleep(180); d.snap("after-180s"); d.sheet("WeatherForecast"); time.sleep(3); l = d.labels(); auto = any(re.search(r"\d+°", x) for x in l); d.snap("sheet"); d.tap_label("Refresh"); time.sleep(5); man = any(re.search(r"\d+°", x) for x in d.labels()); d.snap("refreshed"); d.home(); d.note(f"recovered by itself after 180 s: {auto}; after Refresh: {man}"); d.expect(auto, "needs a manual Refresh" if man else "Refresh does not help either")
    with d.check("first-start", "five first launches without a freeze"):
        n = 0; v = []
        for i in range(5):
            d.home(); d.sh(f"pm clear {PKG}"); time.sleep(3); d.adb("logcat", "-b", "events", "-c"); o = d.sh(f"am start -W -n {EDITOR}"); time.sleep(12); m = re.search(r"TotalTime: (\d+)", o); v.append(int(m.group(1)) if m else 0); n += len([x for x in d.adb("logcat", "-b", "events", "-d").splitlines() if "am_anr" in x and PKG in x])
        d.metric("first-start-ms", v); d.note(f"{v} freezes {n}"); d.expect(n == 0, f"{n}/5 froze")
