"""Does the wallpaper come back after a reboot? The app at compare_with against the current one, in turn on one emulator."""
from suites.common import *


def run(d):
    apks = {"base": f"{d.apks}/app-base.apk", "new": f"{d.apks}/app-debug.apk"}; W, H = d.size()
    order = ["base", "new"] if int(d.variant or 0) % 2 == 0 else ["new", "base"]; out = {"base": [], "new": []}; apply_wallpaper(d)
    with d.check("compare-reboots", "the wallpaper always comes back", allow_crash=True):
        for i in range(6):
            for k in order:
                d.install(apks[k]); time.sleep(3)
                if not d.wallpaper_active(): apply_wallpaper(d)
                d.seed(preset("w", [mod("CLOCK", .06, .30, .88, .14)], "SOLID_COLOR")); d.home(); time.sleep(3)
                r = after_boot(d, W * .5, H * .37, f"{k}-{i}"); out[k].append(r); d.metric("reboots", out)
                if not (r["drawn"] and r["tap"]): d.snap(f"{k}-{i}-dead")
            order.reverse()
        d.note("\n".join(f"{k}: {sum(not (r['drawn'] and r['tap']) for r in v)} of {len(v)} dead, {sum(r['freeze'] for r in v)} froze" for k, v in out.items()))
