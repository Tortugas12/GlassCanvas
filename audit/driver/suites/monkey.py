"""Seeded random input. Events go only to the app: it is brought back whenever it is left."""
import random
from suites.common import *


def burst(d, name, start, seed, n):
    W, H = d.size()
    with d.check(f"random-{name}-seed{seed}", f"{n} random events, no crash or ANR"):
        r = random.Random(seed); start(); sent = left = 0; words = ["a", "9", "(", "%", "zz", "\\'", "hello"]
        while sent < n:
            c = []
            for _ in range(100):
                x, y, k = r.randint(5, W - 5), r.randint(int(H * .03), int(H * .96)), r.random()
                if k < .68: c.append(f"input tap {x} {y}")
                elif k < .90: c.append(f"input swipe {x} {y} {r.randint(5, W-5)} {r.randint(int(H*.03), int(H*.96))} {r.randint(40, 300)}")
                elif k < .93: c.append(f"input swipe {x} {y} {x} {y} 700")
                elif k < .97: c.append("input text " + shlex.quote(r.choice(words)))
                else: c.append("input keyevent 4")
            d.sh("\n".join(c), timeout=300); sent += len(c)
            if PKG not in d.top(): left += 1; d.sh("cmd statusbar collapse"); start()
            if d.crashes() and any(PKG in x for x in d.crashes()): break
        d.note(f"{sent} events sent; brought back {left} times")
    d.metric("mem-after-" + name + str(seed), d.mem())


def run(d):
    d.editor(); d.sh(f"cmd notification allow_listener {PKG}/.data.telemetry.GlassNotificationListenerService"); d.fixture(notify=12, media=True)
    go = lambda: d.sh(f"am start -W -n {EDITOR}")
    end = time.time() + 45 * 60
    for i, s in enumerate(SHEETS): burst(d, s, lambda: d.sheet(s), 100 + i, 1000)
    for seed in (11, 22, 33, 44, 55):
        if time.time() < end: burst(d, "editor", go, seed, 5000)
