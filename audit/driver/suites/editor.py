"""Every card type and every editor tool."""
from suites.common import *
ADD = {"CLOCK": "Clock & Date", "WEATHER": "Weather (Open-Meteo)", "SYSTEM_STATS": "System Stats (Battery/RAM/Storage)", "BATTERY_CARD": "Battery Ring & Wattage",
       "MEDIA_PLAYER": "Media Player Controls", "NOTIFICATIONS": "Notifications Feed", "QUICK_DOCK": "Quick Dock", "APP_FOLDER": "App Folder", "CALENDAR_DATE": "Calendar Day Card", "GLOBAL_SEARCH": "Global Search Bar",
       "WEB_SHORTCUTS": "Web Shortcuts"}
NOSNAP = {"magneticEnabled": False, "gridEnabled": False, "showSafeAreaGuides": True}


def P(name, mods, **kw):
    p = preset(name, mods, **kw); p["snapSettings"] = dict(NOSNAP); return p


def run(d):
    W, H = d.size()
    # --- add each card type through Manage Cards
    for t in MODULES:
        with d.check(f"add-card-{t}", "card is added, saved and editable"):
            seed_editor(d, P("empty", []))
            if t == "CLOCK":
                d.wait("Tap the tool button", exact=False); d.snap("empty-canvas")
            pill(d, "Cards")
            d.tap_label(ADD[t], scroll=True)
            time.sleep(1)
            m = one(d)
            d.expect(m and m["type"] == t, f"stored: {m}")
            d.snap("added-" + t)
            d.tap_label("Edit " + t); time.sleep(.8)
            for tab in ("Content", "Theme", "Text"):
                d.tap_label(tab); d.snap(f"{t}-{tab}")
    # --- gestures
    base = dict(x=.3, y=.4, w=.4, h=.15)
    cx, cy = W * .5, H * .475
    with d.check("select-and-drag", "card follows the finger"):
        seed_editor(d, P("drag", [mod("CLOCK", .3, .4, .4, .15)]))
        d.tap(cx, cy); time.sleep(.5); d.snap("selected")
        d.swipe(cx, cy, cx - W * .15, cy - H * .15, 800); time.sleep(1)
        b = one(d)["bounds"]; d.note(f"bounds {b}"); d.snap("dragged")
        d.expect(abs(b["x"] - .15) < .05 and abs(b["y"] - .25) < .04, f"expected about (0.15,0.25), got {b}")
    handles = {"TOP_LEFT": (0, 0), "TOP": (.5, 0), "TOP_RIGHT": (1, 0), "RIGHT": (1, .5), "BOTTOM_RIGHT": (1, 1), "BOTTOM": (.5, 1), "BOTTOM_LEFT": (0, 1), "LEFT": (0, .5)}
    for name, (fx, fy) in handles.items():
        with d.check("resize-" + name, "edge moves outward"):
            seed_editor(d, P("rs", [mod("CLOCK", .3, .4, .4, .15)]))
            d.tap(cx, cy); time.sleep(.5)
            x, y = W * (.3 + .4 * fx), H * (.4 + .15 * fy)
            dx, dy = (fx - .5) * 2 * W * .12, (fy - .5) * 2 * H * .08
            d.swipe(x, y, x + dx, y + dy, 800); time.sleep(1)
            b = one(d)["bounds"]; d.note(str(b))
            if fx != .5: d.expect(b["width"] > .45, f"width did not grow: {b}")
            if fy != .5: d.expect(b["height"] > .19, f"height did not grow: {b}")
    with d.check("resize-tiny-and-huge", "size stays inside safe limits"):
        seed_editor(d, P("rs2", [mod("CLOCK", .3, .4, .4, .15)]))
        d.tap(cx, cy); d.swipe(W * .7, H * .55, W * .31, H * .41, 700); time.sleep(1); d.snap("tiny"); d.note("tiny " + str(one(d)["bounds"]))
        b = one(d)["bounds"]
        d.swipe(W * (b["x"] + b["width"]), H * (b["y"] + b["height"]), W - 5, H - 200, 900); time.sleep(1); d.snap("huge"); d.note("huge " + str(one(d)["bounds"]))
    with d.check("drag-offscreen", "card cannot leave the screen"):
        seed_editor(d, P("off", [mod("CLOCK", .3, .4, .4, .15)]))
        d.tap(cx, cy); d.swipe(cx, cy, W - 5, H - 100, 700); time.sleep(1)
        b = one(d)["bounds"]; d.note(str(b)); d.snap("corner")
        d.expect(b["x"] + b["width"] <= 1.001 and b["y"] + b["height"] <= 1.001, str(b))
    for step in (8, 16, 24, 32):
        with d.check(f"grid-snap-{step}dp", "position lands on the grid"):
            p = preset("grid", [mod("CLOCK", .3, .4, .4, .15)]); p["snapSettings"] = {"magneticEnabled": False, "gridEnabled": False}
            seed_editor(d, p)
            pill(d, "Grid OFF"); d.tap_label(f"{step}dp"); d.snap(f"grid-{step}"); d.key("KEYCODE_BACK"); time.sleep(.5)
            d.expect(db(d)[0]["snap"]["gridStepDp"] == step and db(d)[0]["snap"]["gridEnabled"], str(db(d)[0]["snap"]))
            d.tap(cx, cy); d.swipe(cx, cy, cx - 137, cy - 211, 800); time.sleep(1)
            b = one(d)["bounds"]; dens = int(re.findall(r"\d+", d.sh("wm density"))[-1]) / 160
            off = (b["x"] * W / dens) % step; off = min(off, step - off); d.note(f"x remainder {off:.2f} dp, {b}")
            d.expect(off < 1.5, f"not on grid, off by {off:.2f} dp")
    with d.check("magnetic-snap", "card aligns to a neighbour's edge"):
        p = preset("mag", [mod("CLOCK", .2, .15, .4, .12, 0), mod("BATTERY_CARD", .3, .5, .4, .12, 1)]); p["snapSettings"] = {"magneticEnabled": True, "magneticThresholdDp": 8.0}
        seed_editor(d, p); d.tap(W * .5, H * .56); d.swipe(W * .5, H * .56, W * .4 + 12, H * .6, 1500); time.sleep(1)
        b = one(d, 1)["bounds"]; d.note(str(b)); d.expect(abs(b["x"] - .2) < .003, f"x={b['x']}, neighbour x=0.2")
    with d.check("toggles-magnetic-guides", "toggles are saved"):
        seed_editor(d, P("tg", [])); pill(d, "Magnetic OFF"); d.wait("Magnetic ON"); d.tap_label("Guides ON"); d.wait("Guides OFF")
        s = db(d)[0]["snap"]; d.expect(s["magneticEnabled"] and not s["showSafeAreaGuides"], str(s))
    # --- tool pill
    with d.check("tool-pill-drag", "pill can be moved and stays on screen"):
        seed_editor(d, P("pill", [])); n = d.wait("Open Editor Tools"); d.swipe(*n.c, 120, 500, 700); time.sleep(1); n2 = d.wait("Open Editor Tools"); d.note(f"{n.c}->{n2.c}")
        d.snap("pill-left"); d.expect(n2.c[0] < W / 2, "pill did not dock left"); d.tap(*n2.c); time.sleep(1); d.snap("pill-expanded-left"); d.wait("Apply")
        ap = d.wait("Apply"); d.expect(ap.b[3] <= H, f"Apply cut off: {ap.b}")
    with d.check("tool-pill-bottom-expand", "expanded pill fits when anchored at the bottom"):
        seed_editor(d, P("pill2", [])); d.tap_label("Open Editor Tools"); time.sleep(1); d.snap("pill-default-expanded"); ap = d.wait("Apply"); d.note(str(ap.b))
        d.expect(ap.b[3] <= H and ap.b[3] - ap.b[1] > 60, f"'Apply' bounds {ap.b} on height {H}")
    with d.check("grid-32dp-reachable-on-right", "all four grid sizes fit when the menu is on the right, its default side"):
        seed_editor(d, P("g32", [])); n = d.wait("Open Editor Tools"); d.swipe(n.c[0], n.c[1], n.c[0], 60, 900); time.sleep(1); d.tap_label("Open Editor Tools"); d.tap_label("Grid OFF"); d.snap("grid-right"); s = [x for x in (8, 16, 24, 32) if d.find(f"{x}dp")]; d.expect(32 in s, f"visible: {s}")
    # --- layout actions
    def theme_tab(card="CLOCK"):
        d.tap_label("Edit " + card); d.tap_label("Theme")
    two = [mod("CLOCK", .2, .2, .5, .15, 0), mod("BATTERY_CARD", .3, .5, .5, .15, 1)]
    with d.check("z-order", "Forward and Back reorder cards"):
        seed_editor(d, P("z", two)); theme_tab(); d.tap_label("Forward", scroll=True)
        z = {m["type"]: m["zIndex"] for m in db(d)[0]["compact"]}; d.expect(z["CLOCK"] > z["BATTERY_CARD"], str(z)); d.tap_label("Back", scroll=True)
        z = {m["type"]: m["zIndex"] for m in db(d)[0]["compact"]}; d.expect(z["CLOCK"] < z["BATTERY_CARD"], str(z))
    with d.check("lock-blocks-drag", "locked card does not move"):
        seed_editor(d, P("lk", two)); theme_tab(); d.tap_label("Lock", scroll=True); d.tap_label("Done")
        x, y = W * .4, H * .27; d.tap(x, y); time.sleep(.4); d.snap("locked"); d.swipe(x, y, x + 200, y + 300, 600); time.sleep(.8)
        m = [q for q in db(d)[0]["compact"] if q["type"] == "CLOCK"][0]; d.expect(m["locked"] and abs(m["bounds"]["y"] - .2) < .001, str(m["bounds"]))
    with d.check("duplicate-delete-undo", "copy, delete, undo restore the card"):
        seed_editor(d, P("dd", two)); theme_tab(); d.tap_label("Copy", scroll=True); d.expect(len(db(d)[0]["compact"]) == 3, "no copy")
        if not d.find("Delete"): d.note("editor jumped back to the Content tab after Copy"); d.tap_label("Theme")
        d.tap_label("Delete", scroll=True); time.sleep(.6); d.expect(len(db(d)[0]["compact"]) == 2, "not deleted"); pill(d, "Undo"); time.sleep(.6)
        d.expect(len(db(d)[0]["compact"]) == 3, "undo did not restore"); d.tap_label("Redo"); time.sleep(.6); d.expect(len(db(d)[0]["compact"]) == 2, "redo failed")
    with d.check("undo-depth", "25 separate edits can be undone"):
        seed_editor(d, P("ud", [mod("CLOCK", .2, .4, .4, .15)]))
        xs = [.2]
        d.tap(W * .4, H * .475)
        for i in range(28):
            y0 = .475 if i % 2 == 0 else .575; d.swipe(W * .4, H * y0, W * .4, H * (1.05 - y0), 350); time.sleep(.45)
        d.key("KEYCODE_BACK"); pill(d); n = 0
        while n < 40:
            u = d.find("Undo"); par = [q for q in d.dump() if q.clickable and q.b[0] <= u.c[0] <= q.b[2] and q.b[1] <= u.c[1] <= q.b[3]]
            if par and par[-1].a.get("enabled") == "false": break
            d.tap(*u.c); n += 1; time.sleep(.25)
        d.note(f"undo steps available: {n}"); d.expect(20 <= n <= 30, f"{n} steps")
    with d.check("undo-after-slider", "one slider drag costs one undo step"):
        seed_editor(d, P("us", two)); d.tap(W * .4, H * .27); theme_tab(); d.scroll_find("Card Opacity", exact=False)
        nodes = d.dump(); s = min((q for q in nodes if q.cls.endswith("SeekBar")), key=lambda q: q.b[1]); y = s.c[1]
        d.swipe(s.b[0] + 40, y, s.b[2] - 40, y, 1500); time.sleep(1); after = db(d)[0]["compact"][0]["styleOverride"].get("customAlpha"); d.snap("slider")
        d.tap_label("Done"); pill(d); k = 0
        while k < 30:
            a = db(d)[0]["compact"][0]["styleOverride"].get("customAlpha")
            if a is None: break
            u = d.find("Undo"); d.tap(*u.c); time.sleep(.4); k += 1
            if db(d)[0]["compact"][0]["styleOverride"].get("customAlpha") == a: break
        final = db(d)[0]["compact"][0]["styleOverride"].get("customAlpha"); d.note(f"alpha after drag {after}; undo presses {k}; alpha now {final}")
        d.expect(k <= 2 and final is None, f"needed {k} undos, value now {final} (original: none)")
    # --- content tab controls
    TOG = {"CLOCK": [("24-Hour Clock", "use24HourClock"), ("Show Seconds", "showSeconds"), ("Tap to Open Popup", "popupEnabled")],
           "WEATHER": [("Use Fahrenheit (°F)", "useFahrenheit")], "SYSTEM_STATS": [("Show Battery", "showBattery"), ("Show Wattage", "showBatteryWattage"), ("Show RAM", "showRam"), ("Show Storage", "showStorage"), ("Show Thermal", "showThermal")],
           "BATTERY_CARD": [("Show Wattage", "showBatteryWattage"), ("Show RAM", "showRam"), ("Show Storage", "showStorage"), ("Show Thermal", "showThermal")], "QUICK_DOCK": [("Show Labels", "showDockLabels")], "MEDIA_PLAYER": [("Album Art Background", "useAlbumArtBackground")]}
    for t, togs in TOG.items():
        with d.check("content-toggles-" + t, "each switch changes the setting and the card"):
            seed_editor(d, P("ct", [mod(t, .1, .1, .8, .18)])); d.shot(f"{t}-before"); before = d.last.crop((int(W * .1), int(H * .1), int(W * .75), int(H * .28)))
            nochange = []
            for label, key in togs:
                d.tap_label("Edit " + t); sw = switch_for(d, label); old = one(d)["config"].get(key); d.tap(*sw.c); time.sleep(.8); new = one(d)["config"].get(key)
                d.expect(new is not None and new != old, f"{label}: {old}->{new}"); d.tap_label("Done"); time.sleep(.6); d.snap(f"{t}-{key}")
                now = d.last.crop(before.size and (int(W * .1), int(H * .1), int(W * .75), int(H * .28)))
                if list(now.getdata()) == list(before.getdata()): nochange.append(label)
                before = now
            if nochange: d.note("no visible change on card: " + ", ".join(nochange))
    with d.check("content-stats-rings", "Rings style"):
        seed_editor(d, P("sr", [mod("SYSTEM_STATS", .1, .1, .8, .18)])); d.tap_label("Edit SYSTEM_STATS"); d.tap_label("Rings"); d.expect(one(d)["config"]["statsDisplayStyle"] == "RINGS", ""); d.tap_label("Done"); d.snap("rings")
    with d.check("content-notifications-max", "slider 1..12"):
        seed_editor(d, P("nm", [mod("NOTIFICATIONS", .1, .1, .8, .3)])); d.tap_label("Edit NOTIFICATIONS")
        for f in (0, 1): slider_after(d, "Max Items", f); d.note(str(one(d)["config"]["maxNotificationItems"]))
    with d.check("content-dock-grid", "columns, rows, icon size"):
        seed_editor(d, P("dg", [mod("QUICK_DOCK", .05, .1, .9, .2, items=[{"id": str(i), "label": f"I{i}", "itemType": "UTILITY", "utilityAction": "SYSTEM_SETTINGS"} for i in range(12)])]))
        d.snap("dock-12-auto"); d.tap_label("Edit QUICK_DOCK"); n = d.scroll_find("Columns: Auto"); ns = d.dump(); n = d.find("Columns: Auto", ns)
        c = [q for q in ns if q.text == "4" and q.c[1] > n.c[1]][0]; d.tap(*c.c); time.sleep(.6); d.expect(one(d)["config"]["dockColumns"] == 4, "columns not saved"); d.tap_label("Done"); d.snap("dock-4-cols")
    with d.check("custom-title-typing", "every typed character is kept"):
        seed_editor(d, P("ty", [mod("CLOCK", .1, .1, .8, .18)])); d.tap_label("Edit CLOCK"); d.tap_label("Text"); s = "The quick brown fox jumps over 42 dogs"
        field(d, "Custom Header Label", s); time.sleep(1); got = one(d)["styleOverride"].get("customTitle"); d.snap("typed"); d.note(f"stored: {got!r}"); d.expect(got == s, f"typed {s!r}, stored {got!r}")
    with d.check("custom-title-fast-typing", "burst typing keeps text and order"):
        s2 = "abcdefghijklmnopqrstuvwxyz0123456789"
        bad = []
        for i in range(5):
            field(d, "Custom Header Label", s2); time.sleep(1.5); got = one(d)["styleOverride"].get("customTitle"); n = d.find(s2)
            if got != s2 or not n: bad.append(got)
        d.expect(not bad, f"{len(bad)}/5 bursts corrupted: {bad}")
    with d.check("text-tab-controls", "fonts, scale, align, colours"):
        hide_ime(d)
        for lab, key, val in [("Serif", "customFontFamily", "SERIF"), ("Mono", "customFontFamily", "MONO"), ("Rounded", "customFontFamily", "ROUNDED"), ("Center", "textAlign", "CENTER"), ("Right", "textAlign", "RIGHT")]:
            d.tap_label(lab, scroll=True); v = one(d)["styleOverride"].get(key); d.expect(v == val, f"{lab}: {v}")
        slider_after(d, "Text Scale", 1); d.note("scale " + str(one(d)["styleOverride"].get("customFontScale")))
        d.tap_label("Reset to Global", scroll=True); d.note("after reset " + json.dumps(one(d)["styleOverride"])); d.tap_label("Done"); d.snap("text-reset")
    with d.check("apply-style-to-all", "style copied to other cards"):
        seed_editor(d, P("as", two)); theme_tab(); d.tap_label("SOLID", scroll=True); d.tap_label("Apply Style to All", scroll=True); st = db(d)[0]["theme"].get("cardStyle"); d.expect(st == "SOLID_CARD", str(st))
    with d.check("back-button", "Back closes popup, pill, selection, then exits"):
        seed_editor(d, P("bk", two)); d.tap(W * .4, H * .27); d.tap_label("Edit CLOCK"); d.key("KEYCODE_BACK"); time.sleep(.6); d.expect("EditorActivity" in d.top(), "exited early"); d.key("KEYCODE_BACK"); time.sleep(.5); d.expect("EditorActivity" in d.top(), "exited early 2")
        d.key("KEYCODE_BACK"); time.sleep(1); d.expect("EditorActivity" not in d.top(), "did not exit")
    with d.check("overlapping-edit-badges", "bottom card of a stack is still selectable"):
        seed_editor(d, P("ov", [mod("CLOCK", .2, .3, .5, .15, 0), mod("BATTERY_CARD", .2, .3, .5, .15, 1)])); d.snap("stacked"); d.tap_label("Edit CLOCK"); d.snap("which-editor"); d.expect(d.find("CLOCK"), f"opened something else: {d.labels()}")
    with d.check("process-death-in-editor", "edits survive a process kill"):
        seed_editor(d, P("pd", [mod("CLOCK", .3, .4, .4, .15)])); d.tap(cx, cy); d.swipe(cx, cy, cx, cy - H * .2, 500); time.sleep(.3); d.kill(); time.sleep(1); d.editor(); d.snap("after-kill")
        b = one(d)["bounds"]; d.expect(abs(b["y"] - .2) < .05, str(b))
    with d.check("weather-city-search", "search, pick, forecast loads"):
        seed_editor(d, P("wc", [mod("WEATHER", .1, .1, .8, .18)])); d.snap("weather-unset"); d.tap_label("Edit WEATHER"); field(d, "Search city", "Lisbon"); time.sleep(3); d.snap("city-results"); hide_ime(d)
        d.tap_label("Select", scroll=True); c = one(d)["config"]; d.expect(c["weatherLat"] is not None, str(c)); d.tap_label("Done"); time.sleep(5); d.snap("weather-loaded")
    with d.check("weather-city-offline", "offline search says there is no connection"):
        d.sh("svc wifi disable; svc data disable"); time.sleep(3); d.tap_label("Edit WEATHER"); field(d, "Search city", "Berlin"); time.sleep(5); d.snap("offline-search"); l = d.labels(); d.sh("svc wifi enable; svc data enable")
        d.expect("No matching cities" not in l, "shows 'No matching cities' while offline")
