"""Dock items: all utility actions, item types, nested folders, tiles, hostile links."""
from suites.common import *
ACTIONS = {"FLASHLIGHT": None, "WIFI_PANEL": "", "BLUETOOTH_SETTINGS": "", "VOLUME_PANEL": "", "SYSTEM_SETTINGS": "", "CAMERA": "", "GLASS_EDITOR": "Editor", "OPEN_MEDIA_HUB": "MediaHub", "OPEN_WEATHER": "WeatherForecast", "OPEN_NOTIFICATIONS": "Notifications",
           "OPEN_SYSTEM_STATS": "SystemStats", "OPEN_CALENDAR": "ClockDetail", "OPEN_NOTES": "Notes", "DND_TOGGLE": "", "LOCATION_SETTINGS": "", "AUTO_ROTATE": "", "POWER_SAVER": "", "AIRPLANE_MODE": "", "VPN_SETTINGS": "", "OPEN_BATTERY": "Battery",
           "OPEN_GLOBAL_SEARCH": "Search", "OPEN_ALARMS": "Alarms"}


def dock(d, items, **k):
    d.seed(preset("dk", [mod("QUICK_DOCK", .06, .30, .88, .14, items=items, dockColumns=len(items) if len(items) < 6 else 0, dockRows=1 if len(items) < 6 else 0, showDockLabels=True, **k)])); d.home(); time.sleep(2.5)


def slot(d, i, n):
    W, H = d.size(); d.tap(W * (.06 + .88 * (.04 + .92 * (i + .5) / n)), H * .37); time.sleep(3)


def U(a, i=0): return {"id": f"u{i}", "label": a.title(), "itemType": "UTILITY", "utilityAction": a}


def run(d):
    d.editor(); apply_wallpaper(d)
    with d.check("all-utility-icons", "22 actions draw distinct icons"): d.seed(preset("ic", [mod("QUICK_DOCK", .03, .15, .94, .45, items=[U(a, i) for i, a in enumerate(ACTIONS)], dockColumns=5, dockRows=5, showDockLabels=True)])); d.home(); time.sleep(3); d.snap("icons")
    for a, want in ACTIONS.items():
        with d.check("utility-" + a, "opens or toggles, or explains why not"):
            dock(d, [U(a)]); before = d.top(); d.adb("logcat", "-c"); slot(d, 0, 1); d.snap(a); top = d.top(); ui = d.sh("dumpsys window | grep mCurrentFocus"); d.note(f"top={top} {ui}")
            if want is None: d.note(d.adb("logcat", "-d")[-0:]); t = d.sh("dumpsys media.camera | grep -i torch"); d.note(t[:200])
            elif want: d.expect(want in top, top)
            else: d.expect(top != before or "auncher" not in ui, f"nothing opened: {top}")
            d.home()
    for perm, a in (("cmd notification allow_dnd " + PKG, "DND_TOGGLE"), (f"appops set {PKG} WRITE_SETTINGS allow", "AUTO_ROTATE")):
        with d.check("one-tap-" + a, "toggles directly once allowed"):
            d.sh(perm); q = (lambda: d.sh("settings get global zen_mode")) if a == "DND_TOGGLE" else (lambda: d.sh("settings get system accelerometer_rotation"))
            dock(d, [U(a)]); x = q(); slot(d, 0, 1); y = q(); d.snap("on-" + a); slot(d, 0, 1); z = q(); d.note(f"{x}->{y}->{z}; top={d.top()}"); d.expect(x != y and x == z, f"{x}->{y}->{z}; top={d.top()}"); d.home()
    with d.check("item-app", "app opens"): dock(d, [{"id": "a", "label": "Helper", "packageName": HELPER, "itemType": "APP"}]); d.snap("app"); slot(d, 0, 1); d.expect(HELPER in d.top(), d.top()); d.home()
    with d.check("item-app-uninstalled", "a removed app is explained"): dock(d, [{"id": "a", "label": "Gone", "packageName": "com.not.installed", "itemType": "APP"}]); d.snap("gone"); slot(d, 0, 1); d.snap("gone-tap"); d.expect("auncher" not in d.top() or "Toast" in d.sh("dumpsys notification | grep -i toast"), "tap does nothing, no message")
    with d.check("item-shortcut", "web link opens"): dock(d, [{"id": "a", "label": "Web", "url": "https://example.com", "itemType": "SHORTCUT"}]); slot(d, 0, 1); d.snap("web"); d.expect("auncher" not in d.top(), d.top()); d.home()
    with d.check("item-qs-tile", "imported tile responds"): dock(d, [{"id": "a", "label": "Audit Tile", "packageName": HELPER, "qsComponentName": HELPER + "/" + HELPER + ".Tile", "itemType": "QS_TILE"}]); d.snap("tile"); slot(d, 0, 1); d.snap("tile-tap"); d.note("top=" + d.top() + d.adb("logcat", "-d", "-s", "AUDIT")[-200:]); d.home()
    nest = [{"id": "f1", "label": "Outer", "itemType": "FOLDER", "folderItems": [{"id": "f2", "label": "Inner", "itemType": "FOLDER", "folderItems": [U("OPEN_BATTERY", 9)]}, U("OPEN_NOTES", 8)]}]
    with d.check("nested-folders", "open, go in, go back"):
        dock(d, nest); slot(d, 0, 1); d.snap("outer"); d.expect("Folder" in d.top(), d.top()); d.tap_label("Inner", scroll=True); time.sleep(1); d.snap("inner"); d.key("KEYCODE_BACK"); time.sleep(1); d.snap("back-from-inner"); d.expect("Folder" in d.top(), "Back from an inner folder closes the whole sheet"); d.home()
    with d.check("folder-from-dock-sheet", "utility inside folder works"): dock(d, nest); slot(d, 0, 1); d.tap_label("(?i)open_notes|notes", exact=False, scroll=True); time.sleep(2.5); d.expect("Notes" in d.top(), d.top()); d.home()
    with d.check("empty-dock", "empty dock explains itself"): dock(d, []); d.snap("empty-dock"); slot(d, 0, 1); d.snap("empty-dock-tap"); d.home()
    with d.check("folder-sheet-manage"): 
        dock(d, nest); W, H = d.size(); d.sheet("Folder", extra_module_id="quick_dock-0", extra_profile="COMPACT"); time.sleep(1.5); d.snap("folder-sheet"); d.tap_label("Manage"); time.sleep(1.5); d.snap("folder-manage"); d.home()
    for nm, uri in {"private-activity": f"intent:#Intent;component={PKG}/.ui.sheets.NotesSheetActivity;end", "javascript": "javascript:alert(1)", "file": "file:///data/data/com.glasscanvas.app/databases/glasscanvas.db", "bad-intent": "intent:#Intent;garbage", "tel": "tel:123", "selector": f"intent:#Intent;action=x;SEL;component={PKG}/.ui.sheets.NotesSheetActivity;end"}.items():
        with d.check("hostile-link-" + nm, "handled safely"): dock(d, [{"id": "a", "label": nm, "url": uri, "itemType": "SHORTCUT"}]); slot(d, 0, 1); d.snap("link-" + nm); d.note("top=" + d.top()); d.home()
    # adding through the editor UI
    with d.check("dock-editor-add-each-type", "all five kinds can be added"):
        seed_editor(d, preset("ed", [mod("QUICK_DOCK", .06, .1, .88, .12)])); d.tap_label("Edit QUICK_DOCK"); d.snap("dock-editor"); field(d, "Search installed apps", "Audit"); hide_ime(d); d.tap_label("+ Add", scroll=True); d.expect(len(one(d)["config"]["items"]) == 1, "app not added")
        d.tap_label("Shortcut", scroll=True); field(d, "URL or intent:/deep-link URI", "example.com"); hide_ime(d); d.tap_label("Add Shortcut", scroll=True); d.expect(len(one(d)["config"]["items"]) == 2, "shortcut not added"); d.note(one(d)["config"]["items"][1]["url"])
        d.tap_label("Utility", scroll=True); d.tap_label("+ Flashlight", scroll=True); d.expect(len(one(d)["config"]["items"]) == 3, "utility not added"); d.snap("dock-editor-utility")
        d.tap_label("QS Tiles", scroll=True); time.sleep(3); field(d, "Filter QS tiles or packages", "Audit"); hide_ime(d); d.snap("qs-list"); d.tap_label("+ Add", scroll=True); d.expect(len(one(d)["config"]["items"]) == 4, "tile not added")
        d.tap_label("Folder", scroll=True); field(d, "Folder Name", "Work"); hide_ime(d); d.tap_label("Add Folder", scroll=True); d.expect(len(one(d)["config"]["items"]) == 5, "folder not added"); d.snap("dock-editor-folder"); d.tap_label("Done"); d.snap("dock-built")
