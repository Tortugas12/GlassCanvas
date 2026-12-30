"""All ten sheets with empty, normal and overloaded data, plus every permission path."""
from suites.common import *
import calendar, datetime


def cal(d, n):
    d.sh("content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=audit&account_type=LOCAL' --bind account_name:s:audit --bind account_type:s:LOCAL --bind name:s:Audit --bind calendar_displayName:s:'Audit Calendar' --bind calendar_color:i:-65536 --bind calendar_access_level:i:700 --bind ownerAccount:s:audit --bind visible:i:1 --bind sync_events:i:1")
    i = re.search(r"_id=(\d+)", d.sh("content query --uri content://com.android.calendar/calendars --projection _id")).group(1)
    first = datetime.date.today().replace(day=1); s = []
    for k in range(n):
        t = int(datetime.datetime.combine(first + datetime.timedelta(days=k % 28), datetime.time(k % 23)).timestamp() * 1000)
        s.append(f"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{i} --bind title:s:Audit-event-{k} --bind dtstart:l:{t} --bind dtend:l:{t+3600000} --bind eventTimezone:s:UTC")
    open("/tmp/cal.sh", "w").write("\n".join(s)); d.adb("push", "/tmp/cal.sh", "/data/local/tmp/cal.sh"); d.sh("sh /data/local/tmp/cal.sh", timeout=1500)


def close(d): d.key("KEYCODE_BACK"); time.sleep(1)


def run(d):
    W, H = d.size(); d.editor(); d.seed(preset("s", [mod("CLOCK", .06, .3, .88, .14), mod("QUICK_DOCK", .06, .6, .88, .1, 1), mod("WEATHER", .06, .1, .8, .1, 2)])); 
    try: apply_wallpaper(d)
    except AuditFail: pass
    d.home()
    # notifications
    with d.check("notif-no-access", "explains and links to settings"):
        d.sheet("Notifications"); d.wait("Enable Notification Access"); d.snap("notif-noaccess"); d.tap_label("Enable Notification Access"); time.sleep(2); d.snap("notif-settings"); d.expect("ettings" in d.top(), d.top()); d.home()
    d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); time.sleep(2)
    with d.check("notif-empty"): d.fixture(cancel=True); d.sheet("Notifications"); time.sleep(1); d.snap("notif-empty"); close(d)
    with d.check("notif-open", "tapping an item opens its app"):
        d.fixture(notify=5); d.sheet("Notifications"); n = d.wait("Audit message", exact=False); d.snap("notif-5"); d.adb("logcat", "-c"); d.tap(*n.c); time.sleep(2.5); d.expect("helper-opened extra=notification" in d.adb("logcat", "-d", "-s", "AUDIT"), "app not opened, top=" + d.top()); d.home()
    with d.check("notif-overload-300", "300 items stay usable"):
        d.fixture(notify=300); time.sleep(6); d.note("posted " + d.sh(f"dumpsys notification --noredact | grep -c 'pkg={HELPER}'")); t = time.time(); d.sheet("Notifications"); d.wait("Audit message", exact=False, timeout=30); d.note(f"first item after {time.time()-t:.1f}s"); d.snap("notif-300")
        for _ in range(5): d.swipe(W / 2, H * .7, W / 2, H * .4, 200)
        d.snap("notif-300-scrolled"); d.note(str(d.mem())); close(d)
    with d.check("notif-clear-all", "removes them"):
        d.sheet("Notifications"); d.tap_label("Clear All"); time.sleep(3); d.snap("notif-cleared"); left = d.sh(f"dumpsys notification --noredact | grep 'NotificationRecord' | grep -c 'pkg={HELPER}'"); d.note("left " + left); close(d)
    # media
    with d.check("media-none"): d.fixture(mediastop=True); time.sleep(1); d.sheet("MediaHub"); time.sleep(1.5); d.snap("media-none"); close(d)
    with d.check("media-controls", "every button reaches the player"):
        d.fixture(media=True); d.sheet("MediaHub"); time.sleep(2); d.snap("media"); bad = []
        for lab, want in (("Next Track", "next"), ("Previous Track", "previous"), ("+15s", "seek"), ("-15s", "seek"), ("(?i)^(pause|play)$", "p")):
            d.adb("logcat", "-c"); d.tap_label(lab, exact=not lab.startswith("("), scroll=True); time.sleep(1.2); l = d.adb("logcat", "-d", "-s", "AUDIT")
            if "media:" + want not in l: bad.append(lab)
        d.expect(not bad, f"no effect: {bad}"); d.snap("media-after")
    with d.check("media-seek-bar", "dragging seeks"):
        s = [n for n in d.dump() if n.cls.endswith("SeekBar")]; d.expect(s, "no seek bar"); b = s[0].b; d.adb("logcat", "-c"); d.tap(b[0] + (b[2] - b[0]) * .75, (b[1] + b[3]) / 2); time.sleep(1); l = d.adb("logcat", "-d", "-s", "AUDIT"); d.note(l[-100:]); d.expect("seek 1" in l or "seek 2" in l, "no seek")
    with d.check("media-long-title"): d.fixture(media=True, title="An extremely long track title that goes on and on " * 4); time.sleep(1); d.snap("media-long"); close(d)
    # calendar
    with d.check("calendar-permission-grant", "granting access shows the agenda straight away"):
        d.sh(f"pm revoke {PKG} android.permission.READ_CALENDAR"); time.sleep(1); d.sheet("ClockDetail"); time.sleep(1); d.snap("cal-noperm"); d.tap_label("Grant Calendar Access", scroll=True); time.sleep(2); d.snap("cal-dialog"); d.tap_label(r"(?i)^allow$", exact=False); time.sleep(2.5); d.snap("cal-after-grant")
        g = "granted=true" in d.sh(f"dumpsys package {PKG} | grep 'READ_CALENDAR: granted'"); d.note(f"granted={g} top={d.top()}"); d.expect("ClockDetail" in d.top(), "sheet closed itself after the permission dialog; top=" + d.top()); d.expect(not d.find("Grant Calendar Access"), "still asks for access")
        close(d)
    with d.check("calendar-permission-deny", "denial leaves a working calendar"):
        d.sh(f"pm revoke {PKG} android.permission.READ_CALENDAR; pm clear-permission-flags {PKG} android.permission.READ_CALENDAR user-set user-fixed"); time.sleep(1); d.sheet("ClockDetail"); time.sleep(1); d.tap_label("Grant Calendar Access", scroll=True); time.sleep(1.5); d.tap_label(r"(?i)don.t allow", exact=False); time.sleep(2); d.snap("cal-denied"); d.note("top=" + d.top()); d.expect("ClockDetail" in d.top(), "sheet closed itself; top=" + d.top()); d.home()
    d.sh(f"pm grant {PKG} android.permission.READ_CALENDAR")
    with d.check("calendar-1000-events", "agenda and dots with 1,000 events"):
        cal(d, 1000); d.sheet("ClockDetail"); time.sleep(3); d.snap("cal-1000"); d.scroll_find("Audit-event", exact=False); d.snap("cal-agenda"); 
    with d.check("calendar-months", "month navigation"):
        d.home(); d.sheet("ClockDetail"); time.sleep(1.5)
        for _ in range(14): d.tap_label(">")
        d.snap("cal-next-14"); d.tap_label("Today"); d.snap("cal-today"); d.expect(d.find(calendar.month_name[datetime.date.today().month], exact=False), "Today did not return")
    with d.check("calendar-open-event", "event opens the calendar app or explains"):
        n = d.scroll_find("Audit-event", exact=False); d.tap(*n.c); time.sleep(3); d.snap("cal-event-open"); d.expect("ClockDetail" not in d.top(), "nothing happened, top=" + d.top()); d.home()
    # weather, stats, battery
    with d.check("weather-unset", "sheet with no city explains what to do"): d.sheet("WeatherForecast"); time.sleep(2); d.snap("weather-unset"); d.note(str(d.labels())); close(d)
    with d.check("weather-loaded", "5-day forecast"):
        d.seed(preset("w", [mod("WEATHER", .06, .3, .88, .14, weatherCity="Tokyo", weatherLat=35.68, weatherLon=139.69)])); d.home(); time.sleep(6); d.snap("home-weather"); d.sheet("WeatherForecast"); time.sleep(2); d.snap("weather-tokyo"); l = d.labels(); d.note(str(l)); d.expect(any("°" in x and "--" not in x for x in l), "no temperature"); close(d)
    with d.check("weather-survives-restart-offline", "last forecast shown when offline, as documented"):
        d.sh("svc wifi disable; svc data disable"); d.sh(f"kill -9 $(pidof {PKG})"); time.sleep(3); d.home(); time.sleep(4); d.snap("home-weather-offline"); d.sheet("WeatherForecast"); time.sleep(3); d.snap("weather-offline"); l = d.labels(); d.note(str(l)); d.expect(any(re.search(r"\d+°", x) for x in l), "cached forecast is gone after a restart")
    with d.check("weather-recovers", "forecast loads when the network returns"):
        close(d); d.home(); d.sh("svc wifi enable; svc data enable"); time.sleep(45); d.snap("home-weather-online"); d.sheet("WeatherForecast"); time.sleep(3); l = d.labels(); d.snap("weather-recovered"); d.expect(any(re.search(r"\d+°", x) for x in l), "still empty 45 s after the network came back"); close(d)
    with d.check("system-stats"): d.sheet("SystemStats"); time.sleep(1.5); d.snap("stats"); d.note(str(d.labels())); close(d)
    with d.check("battery-states", "charging, low, hot"):
        d.sheet("Battery"); time.sleep(1); d.snap("battery")
        for c in ("set level 5", "unplug", "set temp 520", "set status 2"): d.sh("dumpsys battery " + c)
        time.sleep(2); d.snap("battery-low-hot"); d.note(str(d.labels())); d.sh("dumpsys battery reset"); d.tap_label("Android Battery Usage", scroll=True); time.sleep(2); d.snap("battery-usage"); d.note(d.top()); d.home()
    # alarms
    with d.check("alarm-quick-set", "+15m really creates an alarm"):
        d.sheet("Alarms"); time.sleep(1.5); d.snap("alarms"); d.tap_label("+15m", scroll=True); time.sleep(1); d.snap("alarm-set"); l = d.labels(); time.sleep(2); a = d.sh("dumpsys alarm | grep -i 'Next alarm clock' -A4"); d.note(a[:300] + " | " + str(l)); claims = any("Alarm set" in x for x in l); real = "trigger" in a.lower() and "null" not in a.lower(); d.note(f"claims={claims} real={real} clock app={d.sh('pm list packages | grep -i clock')}")
        d.expect(real or not claims, "says the alarm is set but the system has none"); d.home()
    # notes
    with d.check("notes-create", "note with checklist is kept"):
        d.sheet("Notes"); time.sleep(1); d.snap("notes-empty"); d.tap_label("+ Note"); field(d, "Title", "Groceries", False); field(d, "Note body", "Remember bags", False); d.snap("notes-keyboard"); hide_ime(d); d.tap_label("Save Note", scroll=True); time.sleep(1); d.snap("note-saved"); d.wait("Groceries")
    with d.check("notes-draft-lost-on-home", "a half-written note survives leaving the sheet"):
        d.tap_label("+ Note"); field(d, "Title", "Important draft", False); d.home(); d.sheet("Notes"); time.sleep(1.5); d.snap("notes-after-home"); d.expect(d.find("Important draft"), "draft discarded without warning"); 
    with d.check("notes-draft-lost-on-outside-tap", "a stray tap outside does not discard text"):
        d.home(); d.sheet("Notes"); time.sleep(1); d.tap_label("+ Note"); field(d, "Title", "Draft two", False); hide_ime(d); d.tap(W * .5, H * .05); time.sleep(1.2); d.snap("notes-outside"); gone = "Notes" not in d.top(); d.expect(not gone, "sheet closed and the draft is gone")
    with d.check("notes-rotate", "draft survives rotation"):
        d.home(); d.sheet("Notes"); time.sleep(1); d.tap_label("+ Note"); field(d, "Title", "Rotating", False); hide_ime(d); d.sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); d.snap("notes-land"); d.sh("settings put system user_rotation 0"); time.sleep(3); d.expect(d.find("Rotating"), "draft lost"); d.home()
    with d.check("notes-delete-guard", "delete confirms or can be undone"): d.sheet("Notes"); time.sleep(1); d.tap_label("Delete"); time.sleep(1); l = d.labels(); d.snap("note-deleted"); d.expect("Groceries" in l or any(re.search("(?i)undo|sure", x) for x in l), "deleted at once, no undo"); close(d)
    # search
    with d.check("search-app", "find and open an app"): d.sheet("Search"); time.sleep(2); d.snap("search-empty"); d.text("Audit"); time.sleep(2.5); d.snap("search-app"); d.tap_label("Audit Helper", scroll=True); time.sleep(2.5); d.expect(HELPER in d.top(), d.top()); d.home()
    for q, want in (("12*(3+4)/2", "42"), ("1/0", None), ("0.1+0.2", "0.3"), ("2^10", "1024"), ("5%", None), ("2(3)", "6"), ("1,000+1", "1001"), ("-5+3", "-2")):
        with d.check("search-math-" + q, f"= {want}"):
            d.sheet("Search"); time.sleep(1.5); d.text(q); time.sleep(1.5); l = d.labels(); d.snap("math"); d.note(str(l[:12])); d.home()
            if want: d.expect(any(re.search(r"(^|[^\d.])" + re.escape(want) + r"($|[^\d.])", x) for x in l), f"no {want} in {l[:12]}")
    with d.check("search-deep-brackets", "absurd input never crashes"):
        d.sheet("Search"); time.sleep(1.5)
        for _ in range(12): d.sh("input text '" + "(" * 900 + "'")
        time.sleep(4); d.snap("brackets"); d.expect("Search" in d.top(), "search closed: " + d.top()); d.home()
    with d.check("search-web", "web search opens a browser"):
        d.note("browsers: " + d.sh("pm list packages | grep -iE 'chrome|browser|firefox'")); d.sheet("Search"); time.sleep(1.5); d.text("weather in paris"); time.sleep(1); d.key("KEYCODE_ENTER"); time.sleep(5); d.snap("search-web"); d.note("top=" + d.top()); d.expect(PKG not in d.top() and "auncher" not in d.top(), "nothing opened, top=" + d.top())
    with d.check("search-web-without-chrome", "falls back to another browser or explains"):
        d.home(); d.sh("pm disable-user com.android.chrome"); d.sheet("Search"); time.sleep(1.5); d.text("weather in rome"); time.sleep(1); d.key("KEYCODE_ENTER"); time.sleep(4); d.snap("search-nochrome"); d.note("top=" + d.top() + " " + str(d.labels()[:10])); ok = "Search" in d.top() or (PKG not in d.top() and "auncher" not in d.top()); d.sh("pm enable com.android.chrome"); d.expect(ok, "search sheet closed and nothing opened"); d.home()
    d.sh("mkdir -p /sdcard/Documents/a/b; for i in $(seq 1 5000); do echo x > /sdcard/Documents/a/audit_file_$i.txt; done; content call --method scan_volume --uri content://media --arg external_primary", timeout=400); time.sleep(5)
    with d.check("search-files-no-access", "explains file access"): d.sheet("Search"); time.sleep(1.5); d.text("audit_file"); time.sleep(3); d.snap("files-noaccess"); d.note(str(d.labels())); d.home()
    with d.check("search-files-5000", "5,000 files searched quickly"):
        d.sh(f"appops set {PKG} MANAGE_EXTERNAL_STORAGE allow"); d.sheet("Search"); time.sleep(1.5); d.text("audit_file_49"); time.sleep(4); d.snap("files"); d.expect(d.find("audit_file_49", exact=False), "none found"); n = [x for x in d.dump() if re.match(r"audit_file_\d+\.txt", x.text)]; d.expect(n, "no rows"); d.tap(*n[0].c); time.sleep(3); d.snap("file-open"); d.note("top=" + d.top()); d.home()
    # permissions revoked while running
    with d.check("revoke-listener-live", "losing notification access is handled"): d.fixture(notify=3); d.sheet("Notifications"); time.sleep(1); d.sh(f"cmd notification disallow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); time.sleep(2); d.snap("listener-revoked"); d.note(str(d.labels()[:6])); close(d)
    with d.check("location-deny", "city picker explains denial"):
        seed_editor(d, preset("l", [mod("WEATHER", .1, .1, .8, .18)])); d.tap_label("Edit WEATHER"); d.tap_label("Use Current Location"); time.sleep(2); d.snap("loc-dialog"); d.tap_label(r"(?i)don.t allow", exact=False); time.sleep(1); d.snap("loc-denied"); d.wait("Location unavailable", exact=False)
    with d.check("location-allow", "resolves a city"):
        d.sh(f"pm grant {PKG} android.permission.ACCESS_COARSE_LOCATION"); d.adb("emu", "geo", "fix", "-0.1276", "51.5072"); d.tap_label("Use Current Location", scroll=True); time.sleep(12); d.snap("loc-allowed"); d.note(str(one(d)["config"].get("weatherCity")) + str(d.labels()[-4:]))
