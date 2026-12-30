"""Fold and unfold behaviour."""
from suites.common import *
from suites.looks import ALL


def states(d):
    s = d.sh("cmd device_state print-states"); d.save("states.txt", s); return {n: i for i, n in re.findall(r"identifier=(\d+), name='([A-Z_]+)'", s)}


def run(d):
    st = states(d); d.metric("states", st); cl = st.get("CLOSED"); op = st.get("OPENED") or st.get("OPEN")
    fold = lambda s: (d.sh(f"cmd device_state state {s}"), time.sleep(3), d.key("KEYCODE_WAKEUP"), d.sh("wm dismiss-keyguard"), time.sleep(1))
    with d.check("states-available"):
        if cl is None or op is None: raise Blocked("emulator exposes no fold states: " + str(st))
    d.editor(); apply_wallpaper(d)
    C = [mod("CLOCK", .06, .1, .88, .15, 0)]; E = [mod("BATTERY_CARD", .04, .1, .44, .3, 0), mod("CLOCK", .52, .1, .44, .3, 1)]
    for name, c, e in (("both", C, E), ("compact-only", C, []), ("expanded-only", [], E)):
        with d.check("layout-" + name, "right layout on each screen"):
            d.seed(preset("f-" + name, c, "MESH_GRADIENT", expanded=e)); d.home(); 
            for nm, s in (("open", op), ("closed", cl)): fold(s); d.home(); time.sleep(3); d.snap(f"{name}-{nm}-home"); d.editor(); time.sleep(2); d.snap(f"{name}-{nm}-editor"); d.note(f"{nm}: size {d.size()} labels {d.labels()[:8]}")
            fold(op)
    with d.check("editor-matches-wallpaper-when-projected", "editor lets you edit what the wallpaper shows"):
        d.seed(preset("pr", ALL, expanded=[])); d.home(); d.editor(); time.sleep(2); d.snap("projected-editor"); d.expect(not d.find("Tap the tool button", exact=False), "wallpaper shows projected cards but the editor shows an empty canvas")
    with d.check("copy-projected-layout", "Copy this layout here saves an editable copy"):
        d.tap_label("Copy this layout here"); time.sleep(2); d.snap("copied"); p = db(d)[0]; d.expect(len(p["expanded"]) == len(p["compact"]) > 0, "nothing copied"); d.expect(d.find("^Edit ", exact=False), "copied cards have no edit buttons")
    with d.check("undo-survives-fold", "undo history kept"):
        fold(op); W, H = d.size(); seed_editor(d, preset("un", C, expanded=[mod("CLOCK", .3, .4, .4, .15)])); W, H = d.size(); d.tap(W * .5, H * .475); d.swipe(W * .5, H * .475, W * .5, H * .3, 500); time.sleep(1); fold(cl); fold(op); d.editor(); time.sleep(1.5); pill(d); d.snap("undo-after-fold"); d.tap_label("Undo"); time.sleep(.8); b = one(d, prof="expanded")["bounds"]; d.note(str(b)); d.expect(abs(b["y"] - .4) < .01, str(b))
    with d.check("sheet-across-fold", "open sheet adapts"): d.home(); d.sheet("Battery"); time.sleep(1); d.snap("sheet-open"); fold(cl); d.snap("sheet-closed"); d.note("top=" + d.top()); fold(op); d.home()
    with d.check("fold-200", "200 cycles"):
        d.seed(preset("f2", C, "LIQUID_GLASS", expanded=E)); d.home(); a = d.mem()
        for i in range(100): d.sh(f"cmd device_state state {cl}; sleep .8; input keyevent 224; cmd device_state state {op}; sleep .8; input keyevent 224")
        time.sleep(4); d.sh("wm dismiss-keyguard"); d.home(); time.sleep(3); d.snap("after-200"); b = d.mem(); d.metric("mem-fold", [a, b]); d.expect(d.wallpaper_active() and d.pid(), "wallpaper died"); d.tap(d.size()[0] * .25, d.size()[1] * .25); time.sleep(3); d.note("tap -> " + d.top())
    d.sh("cmd device_state state reset")
