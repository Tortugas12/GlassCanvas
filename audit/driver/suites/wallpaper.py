"""The live wallpaper itself: taps, guards, lifecycle."""
from suites.common import *
ST = [("CLOCK", "Alarms"), ("WEATHER", "WeatherForecast"), ("SYSTEM_STATS", "SystemStats"), ("NOTIFICATIONS", "Notifications"), ("MEDIA_PLAYER", "MediaHub"), ("QUICK_DOCK", "Folder"),
      ("APP_FOLDER", "Folder"), ("WEB_SHORTCUTS", "Folder"), ("BATTERY_CARD", "Battery"), ("CALENDAR_DATE", "ClockDetail"), ("GLOBAL_SEARCH", "Search")]
Y, HT = .30, .14   # an area of the first home page that holds no icons


def onhome(d, mods, bg="SOLID_COLOR", **k):
    d.seed(preset("w", mods, bg, **k)); d.home(); time.sleep(2.5)
    if not d.wallpaper_active(): raise Blocked("wallpaper is not active")


def tapcard(d, x=.5, y=Y + HT / 2, wait=2.5):
    W, H = d.size(); d.tap(W * x, H * y); time.sleep(wait)


def run(d):
    W, H = d.size()
    with d.check("setup"): apply_wallpaper(d); d.snap("default-on-home")
    d.fixture(notify=3, media=True); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
    for t, sh in ST:
        with d.check(f"tap-{t}", f"opens {sh}"):
            onhome(d, [mod(t, .06, Y, .88, HT)]); d.snap("home-" + t); tapcard(d); d.snap("tap-" + t); d.expect(sh + "Sheet" in d.top(), "top=" + d.top())
            d.key("KEYCODE_BACK"); time.sleep(1); d.expect("Sheet" not in d.top(), "Back did not close it")
    with d.check("popup-disabled", "card with popup off does nothing"):
        onhome(d, [mod("CLOCK", .06, Y, .88, HT, popupEnabled=False)]); tapcard(d); d.expect("Sheet" not in d.top(), d.top())
    with d.check("media-buttons", "previous, play/pause, next reach the player"):
        d.fixture(media=True); onhome(d, [mod("MEDIA_PLAYER", .06, Y, .88, HT)]); time.sleep(3); d.snap("media-card")
        rx, ry, rw, rh = .06 * W, Y * H, .88 * W, HT * H; cy = ry + rh * .54 + rh * .38 / 2; slot = rw * .6 / 3
        for i, want in ((2, "next"), (0, "previous"), (1, "pause")):
            d.adb("logcat", "-c"); d.tap(rx + rw * .34 + slot * (i + .5), cy); time.sleep(2); l = d.adb("logcat", "-d", "-s", "AUDIT"); d.expect("media:" + want in l, f"{want}: got {l[-200:]}"); d.snap("media-" + want)
        r = min(slot, rh * .38) * .36; dens = int(re.findall(r"\d+", d.sh("wm density"))[-1]) / 160; d.note(f"button size {2*r/dens:.0f} dp")
    with d.check("dock-overflow", "+N opens the remaining items"):
        items = [{"id": str(i), "label": f"Item{i}", "itemType": "UTILITY", "utilityAction": "SYSTEM_SETTINGS"} for i in range(9)]
        onhome(d, [mod("QUICK_DOCK", .06, Y, .88, .09, items=items, dockColumns=4, dockRows=1)]); d.snap("overflow"); d.tap(W * (.06 + .88 * .04 + .88 * .92 * .875), H * (Y + .045)); time.sleep(2.5); d.snap("overflow-open"); d.expect("Folder" in d.top(), d.top()); d.wait("Item3", 4); d.key("KEYCODE_BACK")
    with d.check("ripple-then-idle", "tap ripple ends"):
        onhome(d, [mod("CLOCK", .06, Y, .88, HT, popupEnabled=False)]); tapcard(d, wait=.05); d.snap("ripple"); f = d.frames(6); d.note(str({k: v for k, v in f.items() if "allpaper" in k}))
    # guards
    CARD = [mod("CLOCK", .0, .12, 1.0, .72)]
    def no_open(what): d.expect("Sheet" not in d.top(), f"{what}: card opened behind it ({d.top()})")
    for svc in ("off", "on"):
        with d.check(f"guard-{svc}-app-drawer", "taps in the app drawer never reach cards"):
            comp = f"{PKG}/{PKG}.engine.GlassLauncherGuardService"
            d.sh(f"settings put secure enabled_accessibility_services '{comp if svc == 'on' else ''}'"); d.sh(f"settings put secure accessibility_enabled {1 if svc == 'on' else 0}"); onhome(d, CARD); time.sleep(3)
            for _ in range(4):
                d.swipe(W * .5, H * .8, W * .5, H * .25, 250); time.sleep(2)
                if d.find("(?i)all apps|audit helper", exact=False): break
            else: raise Blocked("the app drawer did not open")
            d.snap(f"drawer-{svc}"); hits = 0
            for x, y in ((.02, .3), (.98, .5), (.02, .7), (.5, .13)):
                d.tap(W * x, H * y); time.sleep(1.5)
                if "Sheet" in d.top(): hits += 1; d.key("KEYCODE_BACK"); time.sleep(1)
                if PKG not in d.top() and "auncher" not in d.top(): d.home(); d.swipe(W * .5, H * .8, W * .5, H * .25, 250); time.sleep(1.5)
            d.note(f"bleed-through taps {hits}/4"); d.expect(hits == 0, f"{hits}/4 drawer taps opened a card"); d.home()
        with d.check(f"guard-{svc}-home-still-works", "normal taps are not blocked"):
            d.home(); time.sleep(2); ok = 0
            for _ in range(5):
                d.tap(W * .5, H * .4); time.sleep(2); ok += "Sheet" in d.top(); d.key("KEYCODE_BACK"); time.sleep(1.5)
            d.note(f"{ok}/5 opened"); d.expect(ok >= 4, f"only {ok}/5 taps worked")
    d.sh("settings put secure enabled_accessibility_services ''")
    with d.check("guard-notification-shade", "shade taps do not bleed"): onhome(d, CARD); d.sh("cmd statusbar expand-notifications"); time.sleep(2); d.tap(W * .5, H * .8); time.sleep(1.5); no_open("shade"); d.sh("cmd statusbar collapse")
    with d.check("guard-long-press", "long press opens launcher menu, not a card"): onhome(d, CARD); d.swipe(W * .5, H * .4, W * .5, H * .4, 900); time.sleep(1.5); d.snap("longpress"); no_open("long press"); d.home()
    with d.check("guard-recents", "recents"): onhome(d, CARD); d.key("KEYCODE_APP_SWITCH"); time.sleep(2); d.tap(W * .5, H * .06); time.sleep(1.5); d.snap("recents"); no_open("recents"); d.home()
    with d.check("guard-page-swipe", "swiping pages opens nothing"):
        onhome(d, CARD)
        for a, b in ((.85, .15), (.15, .85)) * 5: d.swipe(W * a, H * .4, W * b, H * .4, 200); time.sleep(.4)
        no_open("swipe"); d.home()
    with d.check("double-tap-one-sheet", "a fast double tap opens one sheet"):
        onhome(d, CARD); d.sh(f"input tap {W//2} {int(H*.4)} & input tap {W//2} {int(H*.4)}"); time.sleep(3); n = len(re.findall(r"Hist .*SheetActivity", d.sh("dumpsys activity activities | grep Hist"))); d.note(f"sheets {n}"); d.expect(n == 1, str(n)); d.key("KEYCODE_BACK")
    # lifecycle
    with d.check("clock-updates", "clock with seconds ticks"):
        onhome(d, [mod("CLOCK", .06, Y, .88, HT, showSeconds=True)]); d.shot("t0"); a = d.last; time.sleep(2.2); d.snap("t1"); d.expect(list(a.crop((60, int(H * Y), W - 60, int(H * (Y + HT)))).getdata()) != list(d.last.crop((60, int(H * Y), W - 60, int(H * (Y + HT)))).getdata()), "clock frozen")
    with d.check("telemetry-after-quick-hide-show", "live data still updates after fast app switches"):
        onhome(d, [mod("BATTERY_CARD", .06, Y, .88, HT)]); d.sh("dumpsys battery set level 80"); time.sleep(3); bad = []; prev = None
        for i in range(12):
            d.sh(f"am start -W -a android.settings.SETTINGS"); time.sleep([2.0, 2.2, 1.8, 2.5][i % 4]); d.key("KEYCODE_HOME"); time.sleep(3); lv = 20 + i * 5; d.sh(f"dumpsys battery set level {lv}"); time.sleep(3)
            d.shot(f"bat-{lv}"); im = d.last.crop((60, int(H * Y), W - 60, int(H * (Y + HT))))
            if prev is not None and list(im.getdata()) == list(prev.getdata()): bad.append(i)
            prev = im
        d.sh("dumpsys battery reset"); d.expect(not bad, f"battery card did not change after cycles {bad}")
    for r in range(3):
        with d.check(f"reboot-{r + 1}", "wallpaper returns after a reboot, within 90 s"):
            onhome(d, [mod("CLOCK", .06, Y, .88, HT)]); d.snap("before-reboot"); want = d.last.getpixel((int(W * .5), int(H * .55)))
            d.sh("setprop persist.logd.size 16M"); d.adb("reboot"); time.sleep(20); d.adb("wait-for-device", timeout=300)
            for _ in range(100):
                if d.sh("getprop sys.boot_completed") == "1": break
                time.sleep(3)
            booted = time.time(); d.adb("root"); time.sleep(5); d.adb("wait-for-device"); d.sh("wm dismiss-keyguard"); d.home(); drawn = opened = None
            while time.time() - booted < 90 and not (opened and drawn):
                f = d.shot("tmp"); got = d.last.getpixel((int(W * .5), int(H * .55)))
                if f.startswith("("): time.sleep(2); continue
                os.remove(f"{d.out}/{f}")
                if not drawn and all(abs(a - b) < 12 for a, b in zip(got, want)): drawn = round(time.time() - booted)
                tapcard(d)
                if "Sheet" in d.top(): opened = opened or round(time.time() - booted); d.key("KEYCODE_BACK"); time.sleep(1.5)
                elif PKG not in d.top() and "auncher" not in d.top(): d.home()
            d.snap("after-reboot"); d.note(f"background {want}, last seen {got}; seconds after boot: drawn {drawn}, tap works {opened}; pid {d.pid()}; wallpaper active {d.wallpaper_active()}")
            open(f"{d.out}/reboot-{r + 1}-app.txt", "w").write(d.sh(f"logcat -d -v time --pid {d.pid() or 0} | tail -400") + "\n=== events\n" + d.sh(f"logcat -d -b events -v time | grep -i '{PKG}' | tail -80") + "\n=== system\n" + d.sh("logcat -d -v time | grep -i 'wallpaper\\|ANR in' | tail -120"))
            d.expect(opened, "tap dead 90 s after boot"); d.expect(drawn, "background never drawn"); d.home()
