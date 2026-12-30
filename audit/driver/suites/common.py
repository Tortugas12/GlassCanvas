"""Shared flows."""
import os
import re
import time
from lib import *


def apply_wallpaper(d):
    for i in range(3):
        try:
            return apply_once(d)
        except (AuditFail, Blocked) as e:
            if i == 2:
                raise
            d.note(f"HARNESS: apply attempt {i + 1} failed: {str(e)[:200]}")
            d.home()


def apply_once(d):
    """Applies the wallpaper through the app's own Apply button and the system picker."""
    d.editor()
    pill(d)
    n = d.find("Apply")
    if n:
        d.tap(*n.c)
    else:
        d.note("HARNESS: Apply is unreachable on this screen even with the menu moved to the top; opened the system picker directly")
        d.key("KEYCODE_BACK")
        d.sh(f"am start -a android.service.wallpaper.CHANGE_LIVE_WALLPAPER --ecn android.service.wallpaper.extra.LIVE_WALLPAPER_COMPONENT {PKG}/.engine.GlassWallpaperService")
    time.sleep(4)
    d.snap("picker-preview")
    d.save("picker.xml", (d.dump(), d.xml)[1])
    for _ in range(4):
        nodes = d.dump()
        n = None
        for rx in (r"(?i)^home and lock screens?$", r"(?i)^home screen (&|and) lock screen$", r"(?i)^set wallpaper$", r"(?i)^set$", r"(?i)^apply$", r"(?i)^done$"):
            n = d.find(rx, nodes, exact=False)
            if n:
                break
        if not n:
            break
        d.tap(*n.c)
        time.sleep(3)
        d.snap("picker-step")
        if d.wallpaper_active() and PKG not in d.top():
            pass
    d.home()
    d.expect(d.wallpaper_active(), "wallpaper not active after picker; saw " + str(d.labels()))
    d.want_wall, d.reapply = True, apply_wallpaper


def direct_wallpaper(d):
    """Fallback used only for setup."""
    d.sh(f"cmd wallpaper set-live-wallpaper {PKG}/.engine.GlassWallpaperService")


def db(d):
    """The stored presets, decoded. This is the ground truth for what an edit really saved."""
    raw = d.sh(f"sqlite3 -separator '|~|' {DB} \"SELECT id,name,isBuiltIn,theme,background,snapSettings,compactModules,expandedModules FROM presets;\"")
    out = []
    for ln in raw.splitlines():
        p = ln.split("|~|")
        if len(p) == 8:
            out.append(dict(id=p[0], name=p[1], builtin=p[2], theme=json.loads(p[3]), background=json.loads(p[4]), snap=json.loads(p[5]), compact=json.loads(p[6]), expanded=json.loads(p[7])))
    return out


def one(d, i=0, prof="compact"):
    p = db(d)
    if not p or not p[0][prof]:
        return None
    return p[0][prof][i]


def pill(d, item=None):
    """Opens the tool menu. It opens past the bottom edge from its default spot, so it is first dragged up, as a user would have to."""
    nodes = d.dump()
    if not d.find("Cards", nodes) or not d.find("Close", nodes):
        n = d.wait("Open Editor Tools", 40)
        if n.c[1] > d.size()[1] * .15:
            d.swipe(n.c[0], n.c[1], 110, 60, 900)
            time.sleep(.8)
        d.tap_label("Open Editor Tools")
        time.sleep(.8)
    if item:
        d.tap_label(item)
        time.sleep(.6)


def switch_for(d, label):
    """Switch on the same row as a text label (labels and switches are separate nodes)."""
    n = d.scroll_find(label)
    nodes = d.dump()
    n = d.find(label, nodes)
    sw = [x for x in nodes if x.a.get("checkable") == "true" and x.b[1] - 25 <= n.c[1] <= x.b[3] + 25]
    if not sw:
        raise AuditFail(f"no switch on the row '{label}'")
    return sw[0]


def slider_after(d, label_rx, frac):
    """Taps/drags the slider directly below a label to a fraction of its width."""
    n = d.scroll_find(label_rx, exact=False)
    nodes = d.dump()
    n = d.find(label_rx, nodes, exact=False)
    if not any(x.cls.endswith("SeekBar") and x.b[1] >= n.b[1] for x in nodes):
        sc = max((x for x in nodes if x.a.get("scrollable") == "true"), key=lambda x: x.b[3] - x.b[1]).b
        d.swipe(sc[0] + 12, sc[1] + (sc[3] - sc[1]) * .7, sc[0] + 12, sc[1] + (sc[3] - sc[1]) * .4, 500)
        time.sleep(1.2)
        nodes = d.dump()
        n = d.find(label_rx, nodes, exact=False)
        if not n:
            raise AuditFail(f"'{label_rx}' scrolled away")
    sl = sorted((x for x in nodes if x.cls.endswith("SeekBar") and x.b[1] >= n.b[1]), key=lambda x: x.b[1])
    if not sl:
        raise AuditFail(f"no slider under '{label_rx}'")
    b = sl[0].b
    y = (b[1] + b[3]) // 2
    d.tap(b[0] + (b[2] - b[0]) * min(max(frac, .02), .98), y)
    time.sleep(.7)
    return b


def seed_editor(d, p):
    d.seed(p, wait=1)
    d.home()
    t = {m["type"] for m in p["compactModules"] + p["expandedModules"] if m.get("visible", True)}
    d.editor("^Edit (" + "|".join(t) + ")$" if t else "Tap the tool button")
    time.sleep(1.5)


def field(d, label, text, clear=True):
    n = d.scroll_find(label)
    d.tap(*n.c)
    time.sleep(1)
    if clear:
        d.key("KEYCODE_MOVE_END")
        d.sh("input keyevent " + " ".join(["67"] * 60))
    d.text(text)
    time.sleep(1.2)


def hide_ime(d):
    if "mInputShown=true" in d.sh("dumpsys input_method | grep mInputShown"):
        d.key("KEYCODE_BACK")
        time.sleep(.8)


def toast_shown(d, secs=4):
    end = time.time() + secs
    while time.time() < end:
        if re.search(r"Window\{\S+ u\d+ Toast\}", d.sh("dumpsys window windows")): return True
    return False


SERVICE = f"{PKG}/.engine.GlassWallpaperService"


def after_boot(d, x, y, name, limit=90):
    """Reboots. Seconds until the wallpaper has its colour back and until a tap on the card at x, y opens it, plus what Android thinks of the wallpaper."""
    W, H = d.size(); at = (int(W * .5), int(H * .55)); d.shot("tmp"); os.remove(f"{d.out}/{d.n:03d}-tmp.jpg"); want = d.last.getpixel(at)
    d.sh("setprop persist.logd.size 16M"); d.adb("reboot"); time.sleep(12); d.adb("wait-for-device", timeout=300); end = time.time() + 300
    while time.time() < end and d.sh("getprop sys.boot_completed") != "1": time.sleep(2)
    t = time.time(); sec = lambda: round(time.time() - t)
    for _ in range(10):
        d.adb("root"); time.sleep(3); d.adb("wait-for-device", timeout=60)
        if d.sh("id -u") == "0": break
    d.sh("wm dismiss-keyguard"); d.home(); drawn = tap = None
    while sec() < limit and not (drawn and tap):
        f = d.shot("tmp")
        if f.startswith("("): time.sleep(2); continue
        os.remove(f"{d.out}/{f}"); got = d.last.getpixel(at)
        if not drawn and all(abs(a - b) < 12 for a, b in zip(got, want)): drawn = sec()
        d.tap(x, y); time.sleep(2.5)
        if "Sheet" in d.top(): tap = tap or sec(); d.key("KEYCODE_BACK"); time.sleep(1.5)
        elif PKG not in d.top() and "auncher" not in d.top(): d.home()
    state = d.sh(f"dumpsys activity service {SERVICE}"); log = d.sh(f"logcat -d -v time --pid {d.pid() or 0}"); ev = d.sh(f"logcat -d -b events -v time | grep -i '{PKG}'")
    d.save(name + "-app.txt", "\n".join([state, "=== window", d.sh("dumpsys window windows | grep -A40 -i 'GlassWallpaperService}'"), "=== display", d.sh("dumpsys display | grep -i 'mState=\\|state ON\\|state OFF' | head"), "=== app", log[-40000:], "=== events", ev[-15000:]]))
    return {"want": want, "got": got, "drawn": drawn, "tap": tap, "freeze": "am_anr" in ev, "engine": re.findall(r"m(?:Reported)?Visible=\w+|mDisplayState=\w+", state), "ever_drew": bool(re.search(r"EGL|HWUI|OpenGLRenderer", log))}
