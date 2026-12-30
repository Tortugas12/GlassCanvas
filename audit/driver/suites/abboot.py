"""Startup freeze again, on the first launch after the emulator boots, which is when it was seen."""
from suites.abstart import *


def reboot(d):
    d.adb("reboot"); time.sleep(10); d.adb("wait-for-device", timeout=180)
    end = time.time() + 240
    while time.time() < end and d.sh("getprop sys.boot_completed").strip() != "1": time.sleep(2)
    for _ in range(10):
        d.adb("root"); time.sleep(3); d.adb("wait-for-device", timeout=60)
        if d.sh("id -u").strip() == "0": break
    d.sh("wm dismiss-keyguard; svc power stayon true"); time.sleep(20)


def run(d):
    apks = {"base": f"{d.apks}/app-base.apk", "new": f"{d.apks}/app-debug.apk"}
    order = ["base", "new"] if int(d.variant or 0) % 2 == 0 else ["new", "base"]; out = {"base": [], "new": []}
    with d.check("compare-after-boot", "same number of freezes before and after", allow_crash=True):
        for i in range(6):
            for k in order: reboot(d); r = fresh_start(d, apks[k]); r["i"] = i; out[k].append(r); d.metric("starts", out)
            order.reverse()
        d.note(str({k: f"{sum(r['freeze'] for r in v)}/{len(v)} freezes" for k, v in out.items()}))
