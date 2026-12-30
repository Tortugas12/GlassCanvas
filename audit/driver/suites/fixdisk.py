"""A full disk: the app stays up, says so, and saves the edit once there is room."""
from suites.common import *


def run(d):
    W, H = d.size(); d.editor(); apply_wallpaper(d)
    clean = lambda: d.sh("rm -f /data/local/tmp/fill /data/local/tmp/fill2")
    def fill():
        free = int(d.sh("df /data | tail -1").split()[3]); d.sh(f"fallocate -l {max(free - 200, 1)}K /data/local/tmp/fill; dd if=/dev/zero of=/data/local/tmp/fill2 bs=4k 2>/dev/null", timeout=300)
    y = lambda: round(one(d)["bounds"]["y"], 4)
    for n in range(3):
        with d.check(f"full-disk-{n + 1}", "app and wallpaper stay up, the edit is saved after space returns"):
            seed_editor(d, preset("fs", [mod("CLOCK", .3, .4, .4, .15)])); y0 = y(); pid = d.pid(); fill()
            try:
                d.tap(W * .5, H * .475)
                for i in range(5): d.swipe(W * .5, H * (.475 if i % 2 == 0 else .575), W * .5, H * (.575 if i % 2 == 0 else .475), 400); time.sleep(1)
                d.snap("while-full"); l = d.labels(); time.sleep(8); up = d.pid() == pid and "EditorActivity" in d.top(); d.home(); time.sleep(4); d.snap("home-while-full"); alive = d.pid() == pid
            finally: clean()
            time.sleep(25); y1 = y(); act = d.wallpaper_active(); d.editor(); time.sleep(2); d.snap("after"); d.note(f"y {y0}->{y1}; same process in editor {up}, on home {alive}; wallpaper {act}; labels {l}")
            d.expect(up and alive and act, "process died or wallpaper removed"); d.expect(abs(y1 - y0) > .05, "edit was not saved after space returned")
    with d.check("full-disk-note", "a note that can't be saved stays in the editor"):
        d.home(); d.sheet("Notes"); time.sleep(1.5); d.tap_label("+ Note"); field(d, "Title", "Disk-note", False); hide_ime(d); save = d.wait("Save Note").c; fill()
        try: d.tap(*save); time.sleep(1.5); d.snap("note-while-full")
        finally: clean()
        time.sleep(2); full = bool(d.find("Save Note")); d.snap("note-space-back")
        if full: d.tap_label("Save Note", scroll=True); time.sleep(1.5)
        l = d.labels(); d.snap("note-after"); d.note(f"stayed open {full}: {l}"); d.expect("Disk-note" in l and "+ Note" in l, "note lost")
