"""Seeded random input. Runs inside the app only."""
from suites.common import *


def burst(d, name, start, seeds, n):
    for seed in seeds:
        with d.check(f"monkey-{name}-seed{seed}", f"{n} random events, no crash or ANR"):
            d.sh("cmd statusbar collapse"); start(); time.sleep(1)
            o = d.sh(f"monkey -p {PKG} -s {seed} --throttle 15 --pct-syskeys 0 --pct-appswitch 1 --pct-anyevent 0 --pct-touch 55 --pct-motion 30 --pct-nav 0 --pct-majornav 0 --pct-trackball 0 --pct-pinchzoom 6 --pct-rotation 3 --pct-flip 0 --kill-process-after-error -c android.intent.category.LAUNCHER {n}", timeout=1500)
            inj = re.findall(r"Events injected: (\d+)", o); d.note(f"injected {inj}; pid {d.pid()}")
            if "CRASH" in o or "NOT RESPONDING" in o: d.save(f"monkey-{name}-{seed}.txt", o[-20000:]); raise AuditFail("monkey: " + " | ".join(x for x in o.splitlines() if "CRASH" in x or "Short Msg" in x or "NOT RESP" in x)[:600])
    d.metric("mem-after-" + name, d.mem())


def run(d):
    d.editor(); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=12, media=True)
    d.sh("settings put system accelerometer_rotation 1"); burst(d, "editor", d.editor, (11, 22, 33, 44, 55), 10000)
    for i, s in enumerate(SHEETS): burst(d, s, lambda: d.sheet(s), (100 + i,), 2000)
