"""Backgrounds, theme packs, card styles, fonts, photo backgrounds."""
from suites.common import *
PACKS = ["OLED Obsidian", "Liquid Frost", "Cyberpunk Neon", "Sunset Synth", "Nordic Minimal", "Emerald Matrix", "Solar Glass (Light)", "Ghost Frameless"]
ALL = [mod("CLOCK", .06, .07, .88, .13, 0), mod("WEATHER", .06, .22, .42, .13, 1), mod("SYSTEM_STATS", .52, .22, .42, .13, 2), mod("MEDIA_PLAYER", .06, .37, .88, .13, 3),
       mod("NOTIFICATIONS", .06, .52, .88, .15, 4), mod("CALENDAR_DATE", .06, .69, .42, .11, 5), mod("BATTERY_CARD", .52, .69, .42, .11, 6), mod("GLOBAL_SEARCH", .06, .82, .74, .06, 7)]


def variance(im):
    from PIL import ImageStat
    return round(sum(ImageStat.Stat(im).stddev), 1)


def find_pack(d, pk):
    """The packs sit in a sideways list."""
    for _ in range(8):
        n = d.find(pk)
        if n: return d.tap(*n.c)
        y = max(x.c[1] for x in d.dump() if x.text in PACKS); W = d.size()[0]
        d.swipe(W * .8, y, W * .35, y, 500); time.sleep(1)
    raise AuditFail(pk + " not found")


def run(d):
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
    d.fixture(notify=4, media=True)
    with d.check("background-picker", "every background can be chosen in the UI"):
        seed_editor(d, preset("bg", [mod("CLOCK", .06, .3, .88, .13)], "SOLID_COLOR")); pill(d, "Background"); d.snap("bg-popup")
        d.dump(); d.save("bg-popup.xml", d.xml); seen = set()
        for _ in range(8):
            for n in d.dump():
                if n.text: seen.add(n.text)
            sc = [x for x in d.dump() if x.a.get("scrollable") == "true"]
            if not sc: break
            b = sc[0].b; d.swipe(b[0] + 12, b[3] - 100, b[0] + 12, b[1] + 100, 400); time.sleep(.4)
        d.note(" | ".join(sorted(seen))); d.snap("bg-popup-end")
    for bg in BACKGROUNDS:
        for prof in ("editor",):
            with d.check(f"background-{bg}", "renders and animates only if it should"):
                seed_editor(d, preset("b", ALL, bg, **({"oledEdgeGlow": True} if bg.startswith("OLED") else {}))); time.sleep(3); d.snap("bg-" + bg); a = d.last; d.note(f"image variance {variance(a)}")
                time.sleep(2); d.shot(bg + "-later"); from PIL import ImageChops
                w, h = a.size; box = (0, int(h * .9), w, int(h * .97)); diff = ImageChops.difference(a.crop(box), d.last.crop(box)).getbbox() is not None
                d.note(f"background moves: {diff}"); d.expect(diff == (bg not in ("OLED_PURE_BLACK", "SOLID_COLOR", "CUSTOM_IMAGE")), f"moving={diff}")
    for pk in PACKS:
        with d.check("theme-pack-" + pk, "applies theme and matching background"):
            seed_editor(d, preset("t", ALL)); before = db(d)[0]["theme"]; pill(d, "Global Theme")
            if pk == PACKS[0]: d.snap("theme-popup")
            find_pack(d, pk); time.sleep(.8); d.expect(db(d)[0]["theme"] != before, "theme unchanged"); d.wait("Done"); d.tap_label("Done"); time.sleep(4); d.snap("pack-" + pk)
    with d.check("theme-sliders-extremes", "min and max of each slider"):
        seed_editor(d, preset("ts", ALL, "MESH_GRADIENT"))
        for f in (0, 1):
            pill(d, "Global Theme")
            for lab in ("Card Opacity", "Backdrop Blur", "Corner Radius"): slider_after(d, lab, f)
            t = db(d)[0]["theme"]; d.note(f"{t['cardAlpha']:.2f} {t['blurRadiusDp']:.0f} {t['cornerRadiusDp']:.0f}"); d.tap_label("Done"); time.sleep(1); d.snap(f"sliders-{f}")
    for st in ("FROSTED_GLASS", "ONE_UI_GLASS", "SOLID_CARD", "FRAMELESS"):
        with d.check("card-style-" + st): seed_editor(d, preset("cs", ALL, "SILK_RIBBONS", theme={"cardStyle": st, "glowEnabled": True})); time.sleep(2); d.snap("style-" + st)
    for f in ("SANS", "SERIF", "MONO", "ROUNDED"):
        with d.check("font-" + f): seed_editor(d, preset("fo", ALL, theme={"fontFamily": f, "fontScale": 1.4, "textAlign": {"SANS": "LEFT", "SERIF": "CENTER"}.get(f, "RIGHT")})); d.snap("font-" + f)
    # photo background
    from PIL import Image
    for name, size in (("photo", (3000, 4000)), ("huge", (12000, 9000))):
        Image.effect_mandelbrot((size[0] // 10, size[1] // 10), (-2, -1.5, 1, 1.5), 60).convert("RGB").resize(size).save(f"/tmp/{name}.jpg", quality=80); d.adb("push", f"/tmp/{name}.jpg", f"/sdcard/Pictures/{name}.jpg")
    d.sh("content call --method scan_volume --uri content://media --arg external_primary"); time.sleep(4)
    for name in ("photo", "huge"):
        with d.check("photo-background-" + name, "photo decodes and shows"):
            u = d.sh(f"content query --uri content://media/external/images/media --projection _id --where \"_display_name='{name}.jpg'\""); i = re.search(r"_id=(\d+)", u); d.expect(i, "not indexed: " + u)
            d.sh(f"pm grant {PKG} android.permission.READ_MEDIA_IMAGES"); d.seed(preset("ph", ALL, "CUSTOM_IMAGE", imageUri=f"content://media/external/images/media/{i.group(1)}")); d.adb("logcat", "-c"); d.home(); d.editor(); time.sleep(4); d.snap("photo-" + name)
            d.note(" ".join(re.findall(r"Skipped \d+ frames.*", d.adb("logcat", "-d", "-s", "Choreographer")))[:300]); d.note(str(d.mem()))
    with d.check("photo-picker", "photo chosen through the picker survives a restart"):
        d.sh(f"pm revoke {PKG} android.permission.READ_MEDIA_IMAGES"); seed_editor(d, preset("pp", [mod("CLOCK", .06, .3, .88, .13)])); pill(d, "Background"); 
        for n in d.dump():
            if re.search(r"(?i)photo|custom image|gallery", n.text): d.tap(*n.c); break
        time.sleep(1); d.snap("bg-photo-choice"); d.tap_label("Pick Wallpaper Photo", scroll=True); time.sleep(4); d.snap("picker"); ph = [n for n in d.dump() if re.search(r"(?i)^photo taken|^media|\.jpg", n.desc)]
        if not ph: raise Blocked("no photo node in system picker: " + str(d.labels()))
        d.tap(*ph[0].c); time.sleep(3); b = db(d)[0]["background"]; d.note(str(b.get("imageUri"))); d.expect(b.get("imageUri"), "no uri saved"); d.key("KEYCODE_BACK"); d.snap("photo-applied"); v = variance(d.last)
        d.kill(); time.sleep(2); d.editor(); time.sleep(3); d.snap("photo-after-restart"); d.note(f"variance {v} -> {variance(d.last)}"); d.expect(abs(v - variance(d.last)) < 25, "photo gone after restart")
    with d.check("photo-deleted", "missing photo falls back without a crash"):
        d.sh("rm /sdcard/Pictures/*.jpg"); seed_editor(d, preset("pd", ALL, "CUSTOM_IMAGE", imageUri="content://media/external/images/media/999999")); time.sleep(2); d.snap("photo-missing")
