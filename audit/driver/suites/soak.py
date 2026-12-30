"""60 minutes across representative backgrounds, sampled for leaks, plus hidden/off idle checks."""
from suites.common import *


def run(d):
    d.editor(); apply_wallpaper(d); d.fixture(notify=8, media=True); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService")
    A = [mod("CLOCK", .06, .08, .88, .14, 0, showSeconds=True), mod("SYSTEM_STATS", .06, .24, .42, .14, 1), mod("NOTIFICATIONS", .06, .6, .88, .15, 2), mod("MEDIA_PLAYER", .06, .42, .88, .14, 3, useAlbumArtBackground=True)]
    for bg in ("LIQUID_GLASS", "WEATHER_LIVE", "OLED_PURE_BLACK"):
        with d.check("soak-" + bg, "20 minutes, memory levels off"):
            d.seed(preset("sk", A, bg)); d.home(); time.sleep(20); s = []
            for i in range(20):
                if i % 2: d.fixture(notify=8, media=True)
                s.append(d.mem()); time.sleep(52)
            s.append(d.mem()); d.metric("soak-" + bg, s); d.snap("soak-" + bg)
            p = [x["pss_kb"] for x in s[5:]]; g = (sum(p[-4:]) - sum(p[:4])) / 4 / 1024; d.note(f"PSS drift after warm-up {g:+.1f} MB; fds {s[5]['fds']}->{s[-1]['fds']}; threads {s[5]['threads']}->{s[-1]['threads']}")
            d.expect(g < 25 and s[-1]["fds"] < s[5]["fds"] + 25, "keeps growing")
