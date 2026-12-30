"""Checks for the fixes that live on the wallpaper: media card, launcher guard, notification text while locked."""
import io
from suites.confirm import *


def pixels(d, box):
    """A crop held in memory only; nothing from the lock screen is ever saved."""
    raw = d.adb("exec-out", "screencap", "-p", binary=True); im = Image.open(io.BytesIO(raw[raw.index(b"\x89PNG"):])).convert("RGB")
    W, H = im.size; x0, y0, x1, y1 = box; return im.crop((int(W * x0), int(H * y0), int(W * x1), int(H * y1)))


def changed(a, b): return sum(1 for p, q in zip(a.getdata(), b.getdata()) if max(abs(i - j) for i, j in zip(p, q)) > 40)


def post(d, title): d.fixture(notify=1, ntitle=title); d.sh(f"am stopservice -n {HELPER}/.Fixture"); time.sleep(2)


def unlock(d):
    d.key("KEYCODE_WAKEUP"); d.sh("input keyevent 82"); time.sleep(1.5); d.sh("input text 1234"); d.key("KEYCODE_ENTER"); time.sleep(2.5)


def run(d):
    W, H = d.size(); d.editor(); apply_wallpaper(d)
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
    M = [mod("MEDIA_PLAYER", .06, Y, .88, HT)]
    with d.check("media-control-nothing-playing", "the test sees an empty card as empty"): d.fixture(mediastop=True); home_with(d, M); d.expect(not track_shown(d), "test cannot tell an empty card from a playing one")
    with d.check("media-after-process-start"): d.fixture(media=True, title="Track 1"); home_with(d, M); time.sleep(8); d.expect(track_shown(d), "music is playing, card shows No Active Media")
    with d.check("media-after-app-switch"): d.sh("am start -a android.settings.SETTINGS"); time.sleep(5); d.home(); time.sleep(4); d.expect(track_shown(d), "still empty")
    with d.check("media-started-later"): d.fixture(mediastop=True); time.sleep(3); d.fixture(media=True, title="Track 1"); time.sleep(5); d.expect(track_shown(d), "started playback never appears")
    with d.check("media-track-change"):
        b = (.38, Y + .02, .9, Y + .07); a = region(d, b); d.fixture(media=True, title="Completely Different Name"); time.sleep(6); d.expect(differs(a, region(d, b)) > 15, "old title still shown")
    with d.check("media-buttons"):
        rx, ry, rw, rh = .06 * W, Y * H, .88 * W, HT * H; bad = []
        for i, want in ((2, "next"), (0, "previous"), (1, "pause")):
            d.adb("logcat", "-c"); d.tap(rx + rw * .34 + rw * .2 * (i + .5), ry + rh * .73); time.sleep(2.5)
            if "media:" + want not in d.adb("logcat", "-d", "-s", "AUDIT"): bad.append(want)
        d.expect(not bad, f"no effect: {bad}")
    with d.check("media-after-access-returns", "card works again after notification access is turned off and on"):
        L = f"{PKG}/.data.telemetry.GlassNotificationListenerService"; d.fixture(media=True, title="Track 1"); d.sh(f"cmd notification disallow_listener {L}"); time.sleep(3); d.sh(f"cmd notification allow_listener {L}"); time.sleep(5); d.expect(track_shown(d), "stays empty")
    d.fixture(mediastop=True)
    # launcher guard: must allow the resting home screen and still block the drawer
    CARD = [mod("CLOCK", .0, .12, 1.0, .72)]; comp = f"{PKG}/{PKG}.engine.GlassLauncherGuardService"
    def guard(on): d.sh(f"settings put secure enabled_accessibility_services '{comp if on else ''}'; settings put secure accessibility_enabled {int(on)}"); time.sleep(3)
    home_with(d, CARD); guard(True); d.home(); time.sleep(3)
    with d.check("guard-on-fresh"): n = sheets_opened(d); d.expect(n >= 4, f"{n}/5 taps")
    with d.check("guard-on-after-drawer"): d.home(); d.swipe(W * .5, H * .8, W * .5, H * .25, 250); time.sleep(2); d.snap("drawer"); d.tap(W * .97, H * .5); time.sleep(2); t = d.top(); d.home(); time.sleep(3); n = sheets_opened(d); d.expect("Sheet" not in t and n >= 4, f"over the drawer: {t}; {n}/5 taps after")
    with d.check("guard-on-after-app"): d.sh("am start -a android.settings.SETTINGS"); time.sleep(4); d.home(); time.sleep(3); n = sheets_opened(d); d.expect(n >= 4, f"{n}/5 taps")
    guard(False)
    # notification text while locked: pass or fail only, no pictures and no logs
    B = (.08, .64, .92, .80); L = {"notif": [mod("NOTIFICATIONS", .06, .62, .88, .20)], "none": [mod("CLOCK", .06, .05, .5, .1)]}; out = {}
    d.fixture(cancel=True)
    def locked_diff(allow):
        d.sh(f"settings put secure lock_screen_show_notifications 1; settings put secure lock_screen_allow_private_notifications {allow}"); shots = []
        for title in ("AAAAAAAA", "WWWWWWWW"):
            post(d, title); d.key("KEYCODE_SLEEP"); time.sleep(3); d.key("KEYCODE_WAKEUP"); time.sleep(3)
            if "showing=true" not in d.sh("dumpsys window policy") and "mDreamingLockscreen=true" not in d.sh("dumpsys window"): raise Blocked("device did not lock")
            shots.append(pixels(d, B)); unlock(d)
        return changed(*shots)
    with d.check("notification-card-unlocked", "a new message reaches the card on the open home screen"):
        home_with(d, L["notif"]); post(d, "AAAAAAAA"); a = pixels(d, B); d.snap("card-first"); post(d, "WWWWWWWW"); d.snap("card-second"); n = changed(a, pixels(d, B)); d.expect(n > 100, f"changed pixels: {n}")
    with d.check("system-setting-for-notification-text", "matches Android's own setting", private=True):
        try:
            home_with(d, L["notif"]); post(d, "AAAAAAAA"); a = pixels(d, B); post(d, "WWWWWWWW"); out["unlocked"] = changed(a, pixels(d, B))
            d.sh("locksettings set-pin 1234"); out["hidden"] = locked_diff(0); out["shown"] = locked_diff(1)
            home_with(d, L["none"]); out["no card"] = locked_diff(1)
        finally: unlock(d); d.sh("locksettings clear --old 1234"); d.sh("settings put secure lock_screen_allow_private_notifications 1"); d.sh("wm dismiss-keyguard"); d.home(); time.sleep(2)
        d.note(f"changed pixels between two messages: {out}")
        if out["no card"] >= 20: raise Blocked("something other than the card changes in that area")
        d.expect(out["hidden"] < 20 and out["shown"] > 100 and out["unlocked"] > 100, f"does not follow the setting: {out}")
