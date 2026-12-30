"""Checks for F21 to F32: messages, calculator, stacked cards, battery saver, photo decode, colours."""
from suites.common import *
from suites.dock import dock, slot
from suites.presets import *
from suites.perf import sample, cards
net = lambda d, on: d.sh(f"svc wifi {'enable' if on else 'disable'}; svc data {'enable' if on else 'disable'}")
RED = 0xFFB00020


def toast_shown(d, secs=4):
    end = time.time() + secs
    while time.time() < end:
        if re.search(r"Window\{\S+ u\d+ Toast\}", d.sh("dumpsys window windows")): return True
    return False


def purple(im):
    """Share of pixels in Material's default purple hues."""
    px = list(im.resize((im.width // 3, im.height // 3)).getdata())
    near = lambda p, q: all(abs(a - b) < 14 for a, b in zip(p, q))
    return sum(any(near(p, q) for q in ((208, 188, 255), (103, 80, 164), (74, 68, 88), (56, 30, 114), (232, 222, 248))) for p in px) / len(px)


def skipped(d): return [int(x) for x in re.findall(r"Skipped (\d+) frames", d.adb("logcat", "-d", "-s", "Choreographer"))]


def run(d):
    W, H = d.size(); d.editor(); time.sleep(3); apply_wallpaper(d)

    with d.check("F21-offline", "offline search says there is no connection; it works again online"):
        seed_editor(d, preset("wx", [mod("WEATHER", .1, .1, .8, .18)])); net(d, False); time.sleep(4)
        try:
            d.tap_label("Edit WEATHER"); field(d, "Search city", "Berlin"); time.sleep(4); hide_ime(d); d.snap("offline-search"); l = d.labels(); d.expect(any("internet connection" in x for x in l) and "No matching cities" not in l, str(l))
        finally: net(d, True)
        time.sleep(15); field(d, "Search city", "Xqzzyqx"); time.sleep(5); hide_ime(d); d.snap("no-such-city"); d.expect(d.find("No matching cities"), str(d.labels()))
        field(d, "Search city", "Lisbon"); time.sleep(5); hide_ime(d); d.snap("online-search"); d.expect(d.find("Select"), str(d.labels()))
    for scale in ("1.0", "2.0"):
        with d.check("F22-grid-sizes-text-" + scale, "all four grid sizes are fully visible with the menu on the right"):
            d.sh("settings put system font_scale " + scale); time.sleep(2); seed_editor(d, preset("g", [])); n = d.wait("Open Editor Tools"); d.swipe(n.c[0], n.c[1], W - 60, 60, 900); time.sleep(1); d.tap_label("Open Editor Tools"); d.tap_label("Grid OFF", scroll=True); d.scroll_find("32dp"); d.snap("grid"); ns = d.dump()
            b = {s: n.b for s in (8, 16, 24, 32) if (n := d.find(f"{s}dp", ns))}; d.note(str(b)); d.expect(len(b) == 4, "missing sizes"); w = [x[2] - x[0] for x in b.values()]; d.expect(max(x[2] for x in b.values()) <= W and min(w) > .75 * max(w), "cut off")
    d.sh("settings put system font_scale 1.0"); time.sleep(2)
    with d.check("F23-first-frames", "no default layout before the saved one, for reading by eye"):
        from PIL import Image
        d.seed(preset("mine", [mod("CLOCK", .1, .4, .8, .18)], primaryColorArgb=RED)); bad = 0
        for r in range(3):
            d.home(); d.kill(); time.sleep(3); d.sh(f"am start -n {EDITOR}"); fr = []
            for _ in range(14): d.shot("tmp"); os.remove(f"{d.out}/{d.n:03d}-tmp.jpg"); fr.append(d.last.resize((180, int(180 * d.last.height / d.last.width))))
            sheet = Image.new("RGB", (180 * 14, fr[0].height)); [sheet.paste(f, (i * 180, 0)) for i, f in enumerate(fr)]; sheet.save(f"{d.out}/first-frames-{r}.jpg", quality=80)
            last = fr[-1].getpixel((90, int(fr[-1].height * .8))); d.note(f"end colour {last}"); d.expect(last[0] > 120 and last[1] < 60, f"saved layout not shown at the end: {last}")
    with d.check("F24-removed-app", "a message says the app may have been removed"):
        dock(d, [{"id": "a", "label": "Gone", "packageName": "com.not.installed", "itemType": "APP"}]); d.tap(W * .5, H * .37); t = toast_shown(d); d.snap("removed-app"); d.expect(t, "no message")
    with d.check("F24-installed-app", "an installed app still opens without a message"):
        dock(d, [{"id": "a", "label": "Helper", "packageName": HELPER, "itemType": "APP"}]); d.tap(W * .5, H * .37); d.expect(not toast_shown(d, 3), "unexpected message"); d.expect(HELPER in d.top(), d.top()); d.home()
    for q, a in (("2^10", "1024"), ("2(3)", "6"), ("1,000+1", "1001"), ("6/2(3)", "9"), ("2^100", "1.2676506E+30")):
        with d.check("F25-" + re.sub(r"\W+", "-", q), f"{q} = {a}"):
            d.home(); d.sheet("Search"); time.sleep(1.5); f = d.find("(?i)search apps", exact=False); d.tap(*f.c) if f else None; time.sleep(1); d.text(q); time.sleep(2); d.snap("calc"); d.expect(d.find(rf"(^|[^\d.]){re.escape(a)}$", exact=False), str(d.labels()))
    d.home()
    with d.check("F26-stacked-cards", "every card of a stack can be opened"):
        ts = ["CLOCK", "BATTERY_CARD", "WEATHER"]; seed_editor(d, preset("ov", [mod(t, .2, .3, .5, .15, i) for i, t in enumerate(ts)])); d.snap("stacked")
        want = {"CLOCK": "Show Seconds", "BATTERY_CARD": "Show Wattage", "WEATHER": "Search city"}
        for t in ts: d.tap_label("Edit " + t); d.scroll_find(want[t]); d.snap("opened-" + t); d.key("KEYCODE_BACK"); time.sleep(1)
    with d.check("F28-battery-switches", "only switches that do something"):
        seed_editor(d, preset("b", [mod("BATTERY_CARD", .1, .1, .8, .18)])); d.tap_label("Edit BATTERY_CARD"); d.wait("Show Wattage"); d.snap("battery-content"); l = d.labels(); d.expect(not {"Show RAM", "Show Storage", "Show Thermal"} & set(l), str(l))
    with d.check("F27-copy-names", "copies are numbered"):
        seed_editor(d, preset("Night", [mod("CLOCK", .1, .1, .8, .18)])); pill(d, "Presets")
        for _ in range(3): d.tap_label("Duplicate"); time.sleep(2)
        d.snap("copies"); n = sorted(p["name"] for p in db(d)); d.expect(n == ["Night", "Night Copy", "Night Copy 2", "Night Copy 3"], str(n))
    with d.check("F30-battery-saver", "animation slows in battery saver and recovers"):
        d.seed(preset("bs", cards(2), "AURORA_SHADER")); d.home(); time.sleep(4); x = sample(d, 5, 3); d.sh("dumpsys battery unplug; settings put global low_power 1"); time.sleep(4)
        try: on = d.sh("dumpsys power | grep -i 'mBatterySaverEnabled\\|mIsBatterySaver\\|Battery Saver is'"); y = sample(d, 5, 3); d.snap("saver")
        finally: d.sh("settings put global low_power 0; dumpsys battery reset")
        time.sleep(4); z = sample(d, 5, 3); d.metric("battery-saver", [x, y, z]); d.note(f"{x}\n{y}\n{z}\n{on[:200]}"); d.expect(y["fps"]["median"] <= 17, f"still {y['fps']['median']} fps"); d.expect(z["fps"]["median"] > y["fps"]["median"] * 1.2 or x["fps"]["median"] <= 17, "did not recover")
    with d.check("F31-huge-photo", "a 108-megapixel photo does not stall the editor"):
        from PIL import Image
        Image.effect_noise((3000, 2250), 60).convert("RGB").resize((12000, 9000)).save("/tmp/h.jpg", quality=85); d.adb("push", "/tmp/h.jpg", "/sdcard/Pictures/h.jpg"); d.sh("content call --method scan_volume --uri content://media --arg external_primary"); time.sleep(5); i = re.search(r"_id=(\d+)", d.sh("content query --uri content://media/external/images/media --projection _id")); d.sh(f"pm grant {PKG} android.permission.READ_MEDIA_IMAGES"); r = {}
        for nm, bg, kw in (("black", "OLED_PURE_BLACK", {}), ("photo", "CUSTOM_IMAGE", {"imageUri": "content://media/external/images/media/" + i.group(1)}), ("black2", "OLED_PURE_BLACK", {}), ("photo2", "CUSTOM_IMAGE", {"imageUri": "content://media/external/images/media/" + i.group(1)})):
            d.seed(preset("hp", cards(6), bg, **kw)); d.home(); time.sleep(4); d.snap("home-" + nm); d.adb("logcat", "-c"); d.sh(f"am start -W -n {EDITOR}"); time.sleep(7); r[nm] = skipped(d); d.snap("editor-" + nm)
            if nm == "photo": e = d.last.convert("L").resize((60, 120)).crop((0, 108, 60, 116)); d.expect(sum(e.getdata()) / 480 > 40, "photo not drawn")
        d.metric("skipped-frames", r); d.note(str(r)); m = lambda *k: max([x for q in k for x in r[q]] or [0]); d.expect(m("photo", "photo2") <= m("black", "black2") + 25, "the photo adds a stall")
    with d.check("F32-colours", "no default purple left; for reading by eye"):
        seed_editor(d, preset("c", [mod("CLOCK", .1, .1, .8, .18)])); bad = {}
        def look(n): d.snap(n); s = purple(d.last); bad.update({n: round(s, 4)} if s > .0005 else {})
        for p in ("Cards", "Background", "Global Theme", "Presets", "Touch Guard"): pill(d, p); time.sleep(1); look("popup-" + p); d.key("KEYCODE_BACK"); time.sleep(.6)
        d.tap_label("Edit CLOCK"); time.sleep(1)
        for t in ("Content", "Theme", "Text"): d.tap_label(t); look("edit-" + t)
        for nm, th in (("dark", {}), ("light", {"useDarkGlass": False, "cardTintArgb": 0xFFFFFFFF, "textPrimaryArgb": 0xFF0F172A})):
            d.seed(preset("c", [mod("CLOCK", .1, .1, .8, .18)], theme=th)); d.home()
            for s in SHEETS: d.sheet(s); time.sleep(1.5); look(f"{nm}-{s}"); d.key("KEYCODE_BACK"); time.sleep(.6)
        d.expect(not bad, f"purple found: {bad}")
