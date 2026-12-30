"""Every background x card count x blur, on the release build."""
from suites.perf import *


def run(d):
    apply_wallpaper(d); d.sh(f"cmd package compile -m speed-profile -f {PKG}")
    with d.check("background-matrix", "10 backgrounds x 0/6/20 cards x blur on/off"):
        r = {}
        for bg in BACKGROUNDS:
            for n in (0, 6, 20):
                for blur in ((26, 0) if n else (26,)):
                    d.seed(preset("pm", cards(n), bg, theme={"blurRadiusDp": blur, "cardStyle": "FROSTED_GLASS"})); d.home(); time.sleep(4); r[f"{bg}/{n}/{'blur' if blur else 'noblur'}"] = sample(d, 6, 5); d.metric("matrix", r)
