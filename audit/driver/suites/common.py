"""Shared flows."""
import time
from lib import *


def apply_wallpaper(d):
    """Applies the wallpaper through the app's own Apply button and the system picker."""
    d.editor()
    d.tap_label("Open Editor Tools")
    d.tap_label("Apply", scroll=False)
    time.sleep(4)
    d.snap("picker-preview")
    d.save("picker.xml", (d.dump(), d.xml)[1])
    for _ in range(4):
        nodes = d.dump()
        n = None
        for rx in (r"(?i)^home and lock screens?$", r"(?i)^home screen (&|and) lock screen$", r"(?i)^set wallpaper$", r"(?i)^set$", r"(?i)^apply$", r"(?i)^done$"):
            n = d.find(rx, nodes, exact=False)
            if n:
                break
        if not n:
            break
        d.tap(*n.c)
        time.sleep(3)
        d.snap("picker-step")
        if d.wallpaper_active() and PKG not in d.top():
            pass
    d.home()
    d.expect(d.wallpaper_active(), "wallpaper not active after picker; saw " + str(d.labels()))


def direct_wallpaper(d):
    """Fallback used only for setup."""
    d.sh(f"cmd wallpaper set-live-wallpaper {PKG}/.engine.GlassWallpaperService")
