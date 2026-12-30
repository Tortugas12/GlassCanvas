import argparse, importlib, os, sys, time
sys.path.insert(0, os.path.dirname(__file__))
from lib import Dev, HELPER, PKG
p = argparse.ArgumentParser()
for a in ("suite", "device", "apks", "out"):
    p.add_argument("--" + a, required=True)
a = p.parse_args()
d = Dev(a.out, a.device)
d.apks = a.apks
a.suite, _, d.variant = a.suite.partition("@")  # "suite@2" repeats a suite as a separate job
for c in ("settings put global window_animation_scale 1", "settings put global heads_up_notifications_enabled 0", "svc power stayon true",
          "settings put system screen_off_timeout 1800000", "wm dismiss-keyguard", "settings put secure immersive_mode_confirmations confirmed"):
    d.sh(c)
d.adb("logcat", "-G", "8M")
release = a.suite.startswith("rel_")
d.build = "release" if release else "debug"
d.install(f"{a.apks}/app-{'release' if release else 'debug'}.apk")
d.install(f"{a.apks}/helper.apk")
d.sh(f"pm grant {HELPER} android.permission.POST_NOTIFICATIONS")
d.save("device.txt", "\n".join(d.sh(x) for x in ("getprop ro.build.fingerprint", "wm size", "wm density", f"dumpsys package {PKG} | grep -E 'versionName|targetSdk'")))
importlib.import_module("suites." + a.suite.removeprefix("rel_")).run(d)
bad = [r for r in d.results if r["status"] != "pass"]
print(f"\n==== {len(d.results)} checks, {len(bad)} not passing ====")
for r in bad:
    print(r["status"], r["id"], "|", r["notes"][:300].replace("\n", " "))
