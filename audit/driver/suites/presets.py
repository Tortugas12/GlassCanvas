"""Preset management, import/export, hostile files."""
from suites.common import *


def saf_open(d, name):
    """Picks a file from Downloads in the system file picker."""
    time.sleep(3)
    if not d.find(name):
        d.snap("saf")
        for lab in ("Show roots",):
            n = d.find(lab)
            if n: d.tap(*n.c); time.sleep(1.5); m = [q for q in d.dump() if q.text == "Downloads"]; m and d.tap(*m[-1].c); time.sleep(2)
    d.tap_label(name, scroll=True); time.sleep(3)


def push_json(d, name, text):
    p = f"/tmp/{name}"; open(p, "w").write(text); d.adb("push", p, f"/sdcard/Download/{name}"); d.sh(f"content call --method scan_file --uri content://media --arg /sdcard/Download/{name}"); time.sleep(1)


def imp(d, name):
    pill(d, "Presets"); d.tap_label("Import"); saf_open(d, name)


def nested(n):
    s = '{"id":"leaf","label":"leaf"}'
    for i in range(n): s = '{"id":"f%d","label":"f","itemType":"FOLDER","folderItems":[%s]}' % (i, s)
    return s


def run(d):
    with d.check("built-in-presets", "four built-ins are present on first run"):
        d.editor(); time.sleep(2); n = [p["name"] for p in db(d)]; d.note(str(n)); d.expect(len(n) == 4, str(n)); pill(d, "Presets"); d.snap("presets")
    for name in ("Aurora HUD", "Minimal Frosted", "Fold Pro Bento", "One UI Glass"):
        with d.check("switch-" + name, "switches layout"):
            if not d.find("Duplicate"): pill(d, "Presets")
            d.tap_label(name, scroll=True); time.sleep(3); d.snap("preset-" + name)
    with d.check("built-in-card-overlap", "shipped layouts have no overlapping cards"):
        bad = []
        for p in db(d):
            for prof in ("compact", "expanded"):
                ms = p[prof]
                for i, a in enumerate(ms):
                    for b in ms[i + 1:]:
                        A, B = a["bounds"], b["bounds"]; ox = min(A["x"] + A["width"], B["x"] + B["width"]) - max(A["x"], B["x"]); oy = min(A["y"] + A["height"], B["y"] + B["height"]) - max(A["y"], B["y"])
                        if ox > .001 and oy > .001: bad.append(f"{p['name']}/{prof}: {a['type']} x {b['type']} overlap {oy*100:.1f}% of height")
        d.expect(not bad, "; ".join(bad))
    with d.check("duplicate", "copy created and active"):
        if not d.find("Duplicate"): pill(d, "Presets")
        d.tap_label("Duplicate"); time.sleep(1.5); d.expect(len(db(d)) == 5, str(len(db(d)))); d.snap("duplicated")
    with d.check("duplicate-names", "copies of copies stay distinguishable"):
        d.tap_label("Duplicate"); time.sleep(1); d.tap_label("Duplicate"); time.sleep(1); d.snap("many-copies"); d.note(str([p["name"] for p in db(d)]))
    with d.check("delete-is-guarded", "delete asks first or offers undo"):
        k = len(db(d)); ds = [n for n in d.dump() if n.text == "Delete"]; d.tap(*ds[0].c); time.sleep(1.2); d.snap("after-delete"); lab = d.labels(); d.expect(len(db(d)) == k or any(re.search("(?i)undo|cancel|sure", x) for x in lab), "deleted immediately with no confirmation or undo")
    with d.check("delete-to-last", "app keeps a usable preset"):
        for _ in range(12):
            ds = [n for n in d.dump() if n.text == "Delete"]
            if not ds: break
            d.tap(*ds[0].c); time.sleep(1)
        time.sleep(1); d.snap("deleted-all"); d.note(str([p["name"] for p in db(d)])); d.expect(len(db(d)) >= 1, "no presets left"); d.key("KEYCODE_BACK"); d.snap("canvas-after-delete-all")
    with d.check("export-import-round-trip", "exported file imports identically"):
        d.sh("rm -f /sdcard/Download/*"); seed_editor(d, preset("Round Trip", [mod("CLOCK", .1, .1, .8, .2, 0, use24HourClock=True), mod("QUICK_DOCK", .1, .7, .8, .1, 1, items=[{"id": "a", "label": "Ünï ✓", "url": "https://example.com", "itemType": "SHORTCUT"}])], "CYBER_TOPO", animationSpeed=1.7, theme={"accentArgb": 4294198070, "useDarkGlass": False}))
        a = db(d)[0]; pill(d, "Presets"); d.tap_label("Export"); time.sleep(3); d.snap("export-saf"); d.tap_label(r"(?i)^save$", exact=False); time.sleep(3); d.snap("exported"); f = d.sh("ls /sdcard/Download"); d.note(f); d.expect("json" in f, "no file written: " + f)
        d.key("KEYCODE_BACK"); fn = f.splitlines()[0]; imp(d, fn); d.snap("imported"); ps = db(d); d.expect(len(ps) == 2, f"{len(ps)} presets"); b = [p for p in ps if p["id"] != a["id"]][0]
        for k in ("theme", "background", "compact"): d.expect(b[k] == json.loads(json.dumps(a[k])) or all(b[k].get(q) == v for q, v in a[k].items()) if isinstance(a[k], dict) else len(b[k]) == len(a[k]), f"{k} differs")
    H = {"empty": "", "not-json": "hello", "truncated": '{"id":"x","name":', "wrong-types": '{"id":5,"name":[],"compactModules":"no"}', "future-version": '{"id":"x","name":"X","schemaVersion":99}',
         "blank-name": '{"id":"x","name":" "}', "65-cards": json.dumps(preset("c65", [mod("CLOCK", .1, .1, .2, .1, i) for i in range(65)])), "oversize": '{"id":"x","name":"' + "A" * 600000 + '"}',
         "unknown-enum": '{"id":"ue","name":"UE","background":{"type":"NOPE"},"compactModules":[{"id":"a","type":"NOPE","bounds":{"x":0,"y":0,"width":1,"height":1}}]}',
         "extreme-values": json.dumps(preset("ext", [mod("CLOCK", -5, 9, 50, .0001, 0, style={"customFontScale": 9999, "customCornerRadiusDp": -50}), mod("SYSTEM_STATS", .1, .4, .5, .2, 1, style={"customFontScale": -3})], "MESH_GRADIENT", animationSpeed=1e30, dimAlpha=-4, theme={"blurRadiusDp": 1e9, "cornerRadiusDp": -99, "fontScale": 0, "borderAlpha": 55})),
         "nested-20": '{"id":"n20","name":"N20","compactModules":[{"id":"q","type":"QUICK_DOCK","bounds":{"x":0.1,"y":0.4,"width":0.8,"height":0.2},"config":{"items":[%s]}}]}' % nested(20),
         "nested-4000": '{"id":"n4k","name":"N4K","compactModules":[{"id":"q","type":"QUICK_DOCK","bounds":{"x":0.1,"y":0.4,"width":0.8,"height":0.2},"config":{"items":[%s]}}]}' % nested(4000)}
    for k, txt in H.items():
        with d.check("import-hostile-" + k, "clear message, no crash, app still opens"):
            d.sh("rm -f /sdcard/Download/*"); push_json(d, f"h-{k}.json", txt); seed_editor(d, preset("safe", [mod("CLOCK", .1, .1, .8, .2)])); imp(d, f"h-{k}.json"); d.snap("import-" + k); d.note("presets now: " + str([p["name"][:20] for p in db(d)]))
            d.key("KEYCODE_BACK"); time.sleep(1); d.home(); d.editor(); time.sleep(1); d.snap("reopen-" + k); d.expect("EditorActivity" in d.top(), "editor does not reopen: " + d.top())
    with d.check("import-malicious-shortcut", "imported shortcut cannot start private screens"):
        d.note("covered in dock suite with intent: URIs")
