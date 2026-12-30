"""Backup and restore, special permissions, and the Shizuku hand-off."""
from suites.common import *


def run(d):
    with d.check("backup-restore", "layouts, notes and settings all come back on a new phone"):
        d.seed(preset("BackupMe", [mod("CLOCK", .1, .1, .8, .18)])); d.editor("Edit CLOCK")
        d.sheet("Notes"); d.tap_label("+ Note"); field(d, "Title", "BackupNote", False); hide_ime(d); d.tap_label("Save Note", scroll=True); time.sleep(1.5); d.wait("BackupNote"); d.snap("before"); d.home()
        d.note(d.sh(f"ls -R /data/data/{PKG}/files /data/data/{PKG}/databases /data/data/{PKG}/shared_prefs"))
        d.sh("bmgr enable true"); d.note(d.sh("bmgr transport com.android.localtransport/.LocalTransport")); o = d.sh(f"bmgr backupnow {PKG}", timeout=300); d.note(o[-300:])
        if "Success" not in o: raise Blocked("backup did not run: " + o[-300:])
        d.adb("uninstall", PKG); time.sleep(3); d.install(f"{d.apks}/app-{d.build}.apk"); time.sleep(6)
        d.note(d.sh(f"bmgr restore 1 {PKG}", timeout=200)[-300:]); time.sleep(3)
        d.note("after restore: " + d.sh(f"ls -R /data/data/{PKG}/files /data/data/{PKG}/databases /data/data/{PKG}/shared_prefs"))
        names = [p["name"] for p in db(d)]; d.editor(); d.snap("editor-after"); d.sheet("Notes"); time.sleep(2); d.snap("notes-after"); note = bool(d.find("BackupNote")); d.home(); d.note(f"presets restored {names}; note restored {note}")
        if "BackupMe" not in names: raise Blocked("control failed: the preset database was not restored either")
        d.expect(note, "the layout came back, the note did not")
    with d.check("special-permissions-declared", "the app can be granted what its toggles need"):
        t = d.sh(f"dumpsys package {PKG}"); m = [p for p in ("android.permission.WRITE_SETTINGS", "android.permission.ACCESS_NOTIFICATION_POLICY") if p not in t]; d.expect(not m, f"not requested, so Android never offers them: {m}")
    with d.check("dnd-access-list", "GlassCanvas is listed where its Do Not Disturb button sends the user"):
        d.sh("am start -a android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS"); time.sleep(3); d.snap("dnd-list"); d.note(str(d.labels()))
        try: d.scroll_find("GlassCanvas", swipes=5)
        finally: d.snap("dnd-list-end"); d.home()
    with d.check("shizuku-provider", "Shizuku has somewhere to deliver its connection"):
        o = d.sh(f"content call --uri content://{PKG}.shizuku --method sendBinder"); d.note(o[:400]); c = d.sh(f"content call --uri content://{PKG}.fileprovider --method x"); d.note("control, a provider that exists: " + c[:200])
        d.expect("Could not find provider" not in o, "no provider at the address Shizuku uses, so its service can never connect")
