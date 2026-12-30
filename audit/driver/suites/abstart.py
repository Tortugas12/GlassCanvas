"""Startup freeze: the app before a set of fixes against the app with them, as fresh installs taken in turn on one emulator."""
import os
from suites.common import *


def fresh_start(d, apk):
    d.sh(f"am force-stop {PKG}"); d.adb("uninstall", PKG); d.install(apk)
    d.sh("sync; echo 3 > /proc/sys/vm/drop_caches"); d.home(); time.sleep(6); d.clear_logs()
    t = time.time(); o = d.sh(f"am start -W -n {EDITOR}", timeout=90); m = re.search(r"TotalTime: (\d+)", o); time.sleep(max(0, 16 - (time.time() - t)))
    ev = d.adb("logcat", "-b", "events", "-d", "-v", "brief"); frz = [l for l in ev.splitlines() if "am_anr" in l and PKG in l]
    sk = [int(x) for x in re.findall(r"Skipped (\d+) frames", d.adb("logcat", "-d", "-s", "Choreographer"))]
    if frz: d.sh("am force-stop " + PKG); time.sleep(2)
    return {"freeze": bool(frz), "ms": int(m.group(1)) if m else None, "skipped": sum(sk), "cpu_ticks": d.cpu_ticks()}


def run(d):
    apks = {"base": f"{d.apks}/app-base.apk", "new": f"{d.apks}/app-debug.apk"}
    order = ["base", "new"] if int(d.variant or 0) % 2 == 0 else ["new", "base"]; out = {"base": [], "new": []}
    with d.check("compare", "same number of freezes before and after", allow_crash=True):
        for i in range(12):
            for k in order: r = fresh_start(d, apks[k]); r["i"] = i; out[k].append(r); d.metric("starts", out)
            order.reverse()
        d.note(str({k: f"{sum(r['freeze'] for r in v)}/{len(v)} freezes" for k, v in out.items()}))
