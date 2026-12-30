"""Every screen across theme, font size, RTL and orientation, plus touch-target and label measurements."""
from suites.common import *
from suites.looks import ALL


def audit_tree(d, name, acc):
    dens = int(re.findall(r"\d+", d.sh("wm density"))[-1]) / 160
    try: ns = d.dump()
    except Blocked: return
    d.save(re.sub(r"\W+", "-", name) + ".xml", d.xml)
    for n in ns:
        if n.pkg != PKG or not n.clickable: continue
        w, h = (n.b[2] - n.b[0]) / dens, (n.b[3] - n.b[1]) / dens
        if w <= 1 or h <= 1: continue
        inner = [m.text or m.desc for m in ns if (m.text or m.desc) and m.b[0] >= n.b[0] and m.b[1] >= n.b[1] and m.b[2] <= n.b[2] and m.b[3] <= n.b[3]]
        acc.append({"screen": name, "label": " / ".join(inner)[:60], "w": round(w), "h": round(h), "small": min(w, h) < 47.5, "unlabelled": not inner})


def screens(d, tag, acc):
    d.editor(); time.sleep(2); d.snap(tag + "-editor"); audit_tree(d, tag + "-editor", acc); pill(d); d.snap(tag + "-pill"); audit_tree(d, tag + "-pill", acc); d.key("KEYCODE_BACK"); time.sleep(.4)
    for p in ("Cards", "Background", "Global Theme", "Presets", "Touch Guard"):
        try: pill(d, p); time.sleep(.6); d.snap(f"{tag}-{p}"); audit_tree(d, f"{tag}-{p}", acc)
        except AuditFail as e: d.note(f"{p}: {str(e)[:150]}")
        d.key("KEYCODE_BACK"); time.sleep(.5)
    try:
        d.tap_label("Edit WEATHER"); time.sleep(.6)
        for t in ("Content", "Theme", "Text"): d.tap_label(t); d.snap(f"{tag}-edit-{t}"); audit_tree(d, f"{tag}-edit-{t}", acc)
    except AuditFail as e: d.note(str(e)[:150])
    d.home(); d.snap(tag + "-home")
    for s in SHEETS: d.sheet(s); time.sleep(1.3); d.snap(f"{tag}-{s}"); audit_tree(d, f"{tag}-{s}", acc); d.key("KEYCODE_BACK"); time.sleep(.6)


def run(d):
    d.editor(); apply_wallpaper(d); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=6, media=True); d.sh(f"pm grant {PKG} android.permission.READ_CALENDAR")
    M = [dict(m) for m in ALL]; M[1]["config"] = {"weatherCity": "Tokyo", "weatherLat": 35.68, "weatherLon": 139.69}; acc = []
    LIGHT = {"cardStyle": "FROSTED_GLASS", "cardTintArgb": 0xCCFFFFFF, "cardAlpha": .6, "accentArgb": 0xFF0369A1, "textPrimaryArgb": 0xFF0F172A, "textSecondaryArgb": 0xCC334155, "useDarkGlass": False}
    CFG = [("dark", {}, None), ("light", LIGHT, None), ("font13", {}, "settings put system font_scale 1.3"), ("font20", {}, "settings put system font_scale 2.0"), ("rtl", {}, "settings put global debug.force_rtl 1; setprop debug.force_rtl 1"), ("land", {}, "settings put system accelerometer_rotation 0; settings put system user_rotation 1")]
    for tag, th, cmd in CFG:
        with d.check("screens-" + tag, "all screens captured"):
            if cmd: d.sh(cmd); time.sleep(3)
            d.seed(preset("ux", M, "MESH_GRADIENT" if tag != "light" else "SOLID_COLOR", theme=th, **({"primaryColorArgb": 0xFFE8EEF7} if tag == "light" else {}))); d.home(); time.sleep(4); screens(d, tag, acc)
            d.sh("settings put system font_scale 1.0; settings put global debug.force_rtl 0; setprop debug.force_rtl 0; settings put system user_rotation 0"); time.sleep(2)
    d.save("targets.json", json.dumps(acc, indent=0)); s = [a for a in acc if a["small"]]; u = [a for a in acc if a["unlabelled"]]
    d.metric("touch-targets", {"clickable": len(acc), "under48dp": len(s), "unlabelled": len(u)})
    with d.check("cutout", "display cutout"): d.sh("cmd overlay enable com.android.internal.display.cutout.emulation.tall"); time.sleep(4); d.editor(); time.sleep(2); d.snap("cutout"); d.sh("cmd overlay disable com.android.internal.display.cutout.emulation.tall")
