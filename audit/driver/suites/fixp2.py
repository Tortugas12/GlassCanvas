"""Checks for the second batch of fixes: weather recovery, undo, large text, swatches, frame rate."""
from suites.common import *
from suites.dock import dock, slot, U
from suites.looks import ALL
from suites.presets import *
from suites.perf import sample, cards
TOKYO = dict(weatherCity="Tokyo", weatherLat=35.68, weatherLon=139.69)
DEG = lambda l: any(re.search(r"\d+°", x) for x in l)
net = lambda d, on: d.sh(f"svc wifi {'enable' if on else 'disable'}; svc data {'enable' if on else 'disable'}")


def run(d):
    W, H = d.size(); d.editor(); time.sleep(3)
    dens = int(re.findall(r"\d+", d.sh("wm density"))[-1]) / 160; prof = "expanded" if min(W, H) / dens >= 600 else "compact"
    with d.check("built-in-cards-clear", "shipped layouts have no overlapping cards"):
        bad = []
        for p in db(d):
            m = [x["bounds"] | {"t": x["type"]} for x in p["compact"]]
            bad += [(p["name"], a["t"], b["t"]) for i, a in enumerate(m) for b in m[i + 1:] if min(a["x"] + a["width"], b["x"] + b["width"]) - max(a["x"], b["x"]) > .001 and min(a["y"] + a["height"], b["y"] + b["height"]) - max(a["y"], b["y"]) > .001]
        d.snap("built-in"); d.expect(not bad, str(bad))
    apply_wallpaper(d)

    # weather
    WX = [mod("WEATHER", .06, .3, .88, .14, **TOKYO)]
    with d.check("weather-outage-first", "a forecast that never loaded appears by itself once back online"):
        net(d, False); time.sleep(4); d.seed(preset("w", WX)); d.home(); time.sleep(6); d.sheet("WeatherForecast"); time.sleep(2); d.snap("offline-empty"); l = d.labels(); d.note(str(l)); d.expect(not DEG(l), "test setup: already had a forecast"); d.expect(not any(re.search("(?i)hostname|exception|open-meteo", x) for x in l), "technical error shown")
        d.home(); net(d, True); time.sleep(40); d.sheet("WeatherForecast"); time.sleep(2); d.snap("recovered"); d.expect(DEG(d.labels()), "still empty 40 s after the network came back")
    with d.check("weather-restart-offline", "last forecast shown after an offline restart"):
        d.home(); net(d, False); time.sleep(3); d.kill(); time.sleep(4); d.home(); time.sleep(4); d.snap("home-offline-restart"); d.sheet("WeatherForecast"); time.sleep(2); d.snap("sheet-offline-restart"); l = d.labels(); d.note(str(l)); d.expect(DEG(l), "forecast gone")
    net(d, True); d.home(); d.ensure_wallpaper()

    # undo
    with d.check("preset-delete-undo", "a deleted preset can be brought back"):
        seed_editor(d, preset("one", [mod("CLOCK", .1, .1, .8, .18)])); pill(d, "Presets"); d.tap_label("Duplicate"); time.sleep(1.5); d.expect(len(db(d)) == 2, "no copy"); before = sorted((p["name"], json.dumps(p["compact"])) for p in db(d))
        d.tap(*[n for n in d.dump() if n.text == "Delete"][0].c); time.sleep(1); d.snap("deleted"); d.expect(len(db(d)) == 1, "not deleted"); d.tap_label("Undo"); time.sleep(1.5); d.snap("restored"); d.expect(sorted((p["name"], json.dumps(p["compact"])) for p in db(d)) == before, "not the same after undo")
    with d.check("note-delete-undo", "a deleted note can be brought back"):
        d.home(); d.sheet("Notes"); time.sleep(1.5); d.tap_label("+ Note"); field(d, "Title", "Undo-me", False); hide_ime(d); d.tap_label("Save Note", scroll=True); time.sleep(1.5); t = next((x for x in d.labels() if x.endswith("ndo-me")), None); d.note(f"title as typed by the emulator: {t}"); d.expect(t, "not saved")
        d.tap_label("(?i)^(delete|remove)", exact=False); time.sleep(1); d.snap("note-deleted"); d.expect(not d.find(t), "not deleted"); d.tap_label("Undo"); time.sleep(1); d.expect(d.find(t), "not restored"); d.home()
    with d.check("typing-control", "does the emulator double the first capital in Android's own Settings too?"):
        d.sh("am start -a android.settings.APP_SEARCH_SETTINGS"); time.sleep(4); d.text("Undo-me"); time.sleep(2); d.snap("settings-search"); d.note(str([n.text for n in d.dump() if "ndo-me" in n.text])); d.home()

    # add cards, permissions
    with d.check("add-web-shortcuts", "Web Shortcuts is offered and saved"):
        seed_editor(d, preset("e", [])); pill(d, "Cards"); d.tap_label("Web Shortcuts", scroll=True); time.sleep(1.5); d.snap("web-shortcuts"); got = [m["type"] for m in db(d)[0][prof]]; d.expect(got == ["WEB_SHORTCUTS"], str(got))
    with d.check("card-limit-message", "the 65th card is refused with a reason"):
        g = [mod("CLOCK", .02 + (i % 8) * .12, .05 + (i // 8) * .11, .11, .1, i) for i in range(64)]; seed_editor(d, preset("m", g)); pill(d, "Cards"); d.scroll_find("Clock & Date", swipes=45); d.tap_label("Clock & Date"); why = d.find("up to 64", exact=False); d.snap("full"); d.expect(len(db(d)[0][prof]) == 64, "saved a 65th card"); d.expect(why, "no reason given")
    with d.check("auto-rotate-permission", "asks for the right permission, then toggles"):
        d.sh(f"appops set {PKG} WRITE_SETTINGS default"); q = lambda: d.sh("settings get system accelerometer_rotation"); dock(d, [U("AUTO_ROTATE")]); slot(d, 0, 1); time.sleep(1.5); d.snap("write-settings"); d.note(d.top()); d.expect("ettings" in d.top(), "opened " + d.top())
        d.home(); d.sh(f"appops set {PKG} WRITE_SETTINGS allow"); a = q(); slot(d, 0, 1); b = q(); d.expect(a != b, f"{a}->{b}, opened {d.top()}"); d.home()
    with d.check("search-brackets", "10,000 brackets do not crash search"):
        d.sheet("Search"); time.sleep(1.5); f = d.find("(?i)search apps", exact=False); d.tap(*f.c) if f else None; time.sleep(1)
        for _ in range(20): d.sh("input text '" + "(" * 500 + "'")
        time.sleep(4); d.expect("Search" in d.top(), "search closed"); d.home()

    # names and touch size
    with d.check("swatches", "every colour has its own name and a 48 dp touch area"):
        seed_editor(d, preset("s", [mod("CLOCK", .1, .1, .8, .18)])); pill(d, "Global Theme"); time.sleep(1); seen = {}
        for _ in range(7):
            ns = d.dump(); d.snap("swatches")
            sc = max((n for n in ns if n.a.get("scrollable") == "true"), key=lambda n: n.b[3] - n.b[1]).b
            for n in ns:
                if n.pkg == PKG and n.clickable and n.b[1] > sc[1] + 5 and n.b[3] < sc[3] - 5 and not n.cls.endswith("SeekBar"):
                    t = " ".join(m.text or m.desc for m in ns if (m.text or m.desc) and m.b[0] >= n.b[0] and m.b[1] >= n.b[1] and m.b[2] <= n.b[2] and m.b[3] <= n.b[3]); seen[(t, round((n.b[2] - n.b[0]) / dens), round((n.b[3] - n.b[1]) / dens))] = 1
            d.swipe(sc[0] + 12, sc[1] + (sc[3] - sc[1]) * .8, sc[0] + 12, sc[1] + (sc[3] - sc[1]) * .3, 500); time.sleep(1)
        d.save("swatches.txt", "\n".join(map(str, sorted(seen)))); un = [k for k in seen if not k[0]]; d.note(f"{len(seen)} controls"); d.expect(not un, f"unnamed: {un}")
        small = [k for k in seen if min(k[1:]) < 48 and "•" not in k[0]]  # theme packs scroll sideways, so the last one can be cut off
        d.expect(not small, f"below 48 dp: {small}")

    # frame rate
    with d.check("clear-day-rate", "a clear day is drawn a few times a second; other animated weather is not slowed"):
        # Without a saved forecast the background shows its clear-day look, whatever the real weather is.
        r = {}; d.seed(preset("p", cards(6), "WEATHER_LIVE")); d.sh(f"rm -f /data/data/{PKG}/no_backup/weather_forecast.json"); d.kill(); time.sleep(4); d.ensure_wallpaper()
        for bg in ("WEATHER_LIVE", "AURORA_SHADER"): d.seed(preset("p", cards(6), bg)); d.home(); time.sleep(5); r[bg] = sample(d, 6, 3)
        d.metric("clear-day", r); d.note(str(r)); d.expect(r["WEATHER_LIVE"]["fps"]["median"] <= 6, "still drawn at full rate")
    with d.check("clear-day-tap", "a tap still opens its card quickly"): d.seed(preset("p", [mod("BATTERY_CARD", .06, .3, .88, .14)], "WEATHER_LIVE")); d.home(); time.sleep(3); d.tap(W * .5, H * .37); time.sleep(2); d.expect("Battery" in d.top(), d.top()); d.home()

    # large text, for reading by eye
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=5, media=True); d.sh(f"pm grant {PKG} android.permission.READ_CALENDAR")
    M = [dict(m) for m in ALL]; M[1]["config"] = dict(TOKYO)
    with d.check("large-text", "for reading by eye"):
        d.sh("settings put system font_scale 2.0"); time.sleep(3); d.seed(preset("l", M)); d.home(); time.sleep(3); d.snap("f20-home")
        d.seed(preset("st", [mod("SYSTEM_STATS", .06, .1, .88, .11, 0, showThermal=True), mod("SYSTEM_STATS", .06, .3, .88, .3, 1, showThermal=True)])); d.home(); time.sleep(3); d.snap("f20-stats")
        d.seed(preset("l", M)); d.home()
        for s in SHEETS: d.sheet(s); time.sleep(1.5); d.snap("f20-" + s); d.key("KEYCODE_BACK"); time.sleep(.6)
        d.editor()
        for p in ("Cards", "Global Theme", "Presets", "Touch Guard"): pill(d, p); time.sleep(.8); d.snap("f20-" + p); d.key("KEYCODE_BACK"); time.sleep(.5)
        d.tap_label("Edit WEATHER"); time.sleep(.8)
        for t in ("Content", "Theme", "Text"): d.tap_label(t); d.snap("f20-edit-" + t)
    d.sh("settings put system font_scale 1.0"); time.sleep(2)
