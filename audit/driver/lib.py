"""Small adb driver for the GlassCanvas audit."""
import contextlib, json, os, re, shlex, subprocess, time, traceback
import xml.etree.ElementTree as ET
from PIL import Image

PKG = "com.glasscanvas.app"
HELPER = "com.glasscanvas.audit"
EDITOR = f"{PKG}/.ui.editor.EditorActivity"
DB = f"/data/data/{PKG}/databases/glasscanvas.db"
SHEETS = ["Notifications", "Folder", "WeatherForecast", "SystemStats", "MediaHub", "ClockDetail", "Alarms", "Notes", "Battery", "Search"]
MODULES = ["CLOCK", "WEATHER", "SYSTEM_STATS", "NOTIFICATIONS", "MEDIA_PLAYER", "QUICK_DOCK", "APP_FOLDER", "WEB_SHORTCUTS", "BATTERY_CARD", "CALENDAR_DATE", "GLOBAL_SEARCH"]
BACKGROUNDS = ["AURORA_SHADER", "MESH_GRADIENT", "LIQUID_GLASS", "OLED_PURE_BLACK", "WEATHER_LIVE", "PRISM_CAUSTICS", "CYBER_TOPO", "SILK_RIBBONS", "SOLID_COLOR", "CUSTOM_IMAGE"]


class AuditFail(Exception):
    """An expectation about the app did not hold."""


class Blocked(Exception):
    """The check could not be performed here."""


class Node:
    def __init__(self, e):
        self.a = e.attrib
        self.text, self.desc = e.get("text", ""), e.get("content-desc", "")
        self.pkg, self.cls, self.id = e.get("package", ""), e.get("class", ""), e.get("resource-id", "")
        self.b = tuple(map(int, re.findall(r"-?\d+", e.get("bounds", "[0,0][0,0]"))))
        self.clickable = e.get("clickable") == "true"
        self.checked = e.get("checked") == "true"

    @property
    def c(self):
        return (self.b[0] + self.b[2]) // 2, (self.b[1] + self.b[3]) // 2


class Dev:
    def __init__(self, out, device):
        self.out, self.device = out, device
        os.makedirs(out, exist_ok=True)
        self.results, self.n = [], 0
        self.metrics = {}
        self.t0 = time.time()
        self.cur = {"id": "setup", "notes": "", "shots": []}
        self.last_kill, self.want_wall, self.reapply = 0, False, None

    # --- shell
    def adb(self, *a, timeout=120, binary=False):
        r = subprocess.run(["adb", *a], capture_output=True, timeout=timeout)
        return r.stdout if binary else (r.stdout + r.stderr).decode("utf-8", "replace")

    def sh(self, cmd, timeout=120):
        return self.adb("shell", cmd, timeout=timeout).replace("\r", "").strip()

    def pid(self, pkg=PKG):
        p = self.sh(f"pidof {pkg}").split()
        return p[0] if p else None

    # --- UI tree
    def dump(self, tries=4):
        err = ""
        for _ in range(tries):
            self.sh("rm -f /sdcard/ui.xml")
            err = self.sh("uiautomator dump /sdcard/ui.xml", timeout=60)
            raw = self.adb("exec-out", "cat", "/sdcard/ui.xml", binary=True)
            if raw.startswith(b"<?xml"):
                self.xml = raw
                return [Node(e) for e in ET.fromstring(raw).iter("node")]
            time.sleep(1)
        raise Blocked(f"UI tree unavailable: {err[-200:]}")

    def find(self, label, nodes=None, exact=True):
        for n in nodes if nodes is not None else self.dump():
            for v in (n.text, n.desc):
                if v and (v == label if exact else re.search(label, v)):
                    return n
        return None

    def wait(self, label, timeout=15, exact=True):
        end = time.time() + timeout
        while True:
            n = self.find(label, exact=exact)
            if n:
                return n
            if time.time() > end:
                raise AuditFail(f"'{label}' not on screen; saw {self.labels()}")
            time.sleep(0.7)

    def labels(self):
        try:
            return [t for n in self.dump(1) for t in (n.text or n.desc,) if t][:40]
        except Blocked:
            return ["<no tree>"]

    def scroll_find(self, label, exact=True, swipes=10):
        moved = False
        for _ in range(swipes):
            nodes = self.dump()
            n = self.find(label, nodes, exact)
            if n and not moved:
                return n
            if n:
                time.sleep(.7)
                n = self.find(label, exact=exact)
                if n:
                    return n
            moved = True
            sc = [x for x in nodes if x.a.get("scrollable") == "true"]
            if not sc:
                break
            b = max(sc, key=lambda x: (x.b[3] - x.b[1])).b
            x = b[0] + 12
            self.swipe(x, b[1] + (b[3] - b[1]) * 0.75, x, b[1] + (b[3] - b[1]) * 0.35, 350)
            time.sleep(0.6)
        raise AuditFail(f"'{label}' not found after scrolling; saw {self.labels()}")

    def tap(self, x, y):
        self.sh(f"input tap {int(x)} {int(y)}")

    def tap_label(self, label, exact=True, scroll=False, timeout=15):
        n = self.scroll_find(label, exact) if scroll else self.wait(label, timeout, exact)
        self.tap(*n.c)
        time.sleep(0.8)
        return n

    def swipe(self, x1, y1, x2, y2, ms=300):
        self.sh(f"input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} {int(ms)}")

    def key(self, k):
        self.sh(f"input keyevent {k}")

    def home(self):
        self.key("KEYCODE_HOME")
        time.sleep(1.5)

    def text(self, s):
        self.sh("input text " + shlex.quote(s.replace(" ", "%s")))

    def size(self):
        s = re.findall(r"(\d+)x(\d+)", self.sh("wm size"))
        w, h = map(int, s[-1])
        rot = re.search(r"mCurrentRotation=\w*?(\d+)", self.sh("dumpsys window displays | grep mCurrentRotation"))
        return (h, w) if rot and rot.group(1) in ("90", "270", "1", "3") else (w, h)

    def top(self):
        m = re.findall(r"topResumedActivity=.*? ([\w.]+/[\w.$]+)", self.sh("dumpsys activity activities | grep topResumedActivity"))
        return m[0] if m else ""

    # --- evidence
    def shot(self, name):
        raw = self.adb("exec-out", "screencap", "-p", binary=True)
        self.n += 1
        fn = f"{self.n:03d}-{re.sub(r'[^A-Za-z0-9_-]+', '-', name)[:70]}.jpg"
        p = os.path.join(self.out, "tmp.png")
        try:
            i = raw.index(b"\x89PNG")
            open(p, "wb").write(raw[i:])
            im = Image.open(p).convert("RGB")
            self.last = im
            k = 720 / min(im.size) if min(im.size) > 720 else 1
            im.resize((int(im.width * k), int(im.height * k))).save(os.path.join(self.out, fn), quality=72)
        except Exception as e:
            return f"(screenshot failed: {e})"
        finally:
            if os.path.exists(p):
                os.remove(p)
        return fn

    def save(self, name, data):
        open(os.path.join(self.out, name), "wb" if isinstance(data, bytes) else "w").write(data)

    def crashes(self):
        """Crash / ANR records since the last clear."""
        c = self.adb("logcat", "-b", "crash", "-d", "-v", "brief")
        a = self.adb("logcat", "-b", "events", "-d", "-v", "brief")
        out = [ln for ln in c.splitlines() if re.search(r"FATAL EXCEPTION|Process: |^\S+\s*\(\s*\d+\): (java|kotlin|android)\.|at com\.glasscanvas", ln)]
        out += [ln for ln in a.splitlines() if "am_anr" in ln]
        return out

    def clear_logs(self):
        self.adb("logcat", "-b", "all", "-c")

    @contextlib.contextmanager
    def check(self, id, expect="", allow_crash=False, private=False):
        """Runs one check and records pass / fail / blocked with evidence. Never aborts the suite."""
        self.clear_logs()
        r = {"id": id, "expect": expect, "status": "pass", "notes": "", "shots": []}
        t = time.time()
        self.cur = r
        try:
            yield r
        except AuditFail as e:
            r["status"], r["notes"] = "fail", str(e)
        except Blocked as e:
            r["status"], r["notes"] = "blocked", str(e)
        except Exception as e:
            r["status"], r["notes"] = "harness-error", f"{e}\n{traceback.format_exc()[-600:]}"
        try:
            cr = [x for x in self.crashes()]
            # Emulator system apps crash and freeze now and then. Only this app's count.
            mine = [x for x in cr if PKG in x]
            if mine and not allow_crash:
                r["status"] = "fail"
                r["notes"] += "\nCRASH/ANR: " + "\n".join(cr[:14])
                if any("am_anr" in x for x in mine):
                    f = self.sh("ls -t /data/anr | head -1")
                    self.save(f"anr-{re.sub(r'[^A-Za-z0-9_-]+', '-', id)}.txt", self.sh(f"head -c 400000 /data/anr/{f}"))
            if r["status"] != "pass" and not private:
                r["shots"].append(self.shot(id + "-end"))
                self.save(f"log-{re.sub(r'[^A-Za-z0-9_-]+', '-', id)}.txt", self.adb("logcat", "-d", "-v", "time")[-60000:])
        except Exception as e:
            r["notes"] += f"\nevidence error: {e}"
        r["sec"] = round(time.time() - t, 1)
        self.results.append(r)
        print(f"[{r['status'].upper():7}] {id} ({r['sec']}s) {r['notes'][:900]}", flush=True)
        self.flush()

    def expect(self, cond, msg):
        if not cond:
            raise AuditFail(msg)

    def note(self, m):
        self.cur["notes"] += m + "\n"

    def snap(self, name):
        f = self.shot(name)
        self.cur["shots"].append(f)
        return f

    def metric(self, k, v):
        self.metrics[k] = v
        print(f"[METRIC ] {k} = {json.dumps(v)}", flush=True)
        self.flush()

    def flush(self):
        self.save("results.json", json.dumps({"device": self.device, "elapsed": round(time.time() - self.t0), "results": self.results, "metrics": self.metrics}, indent=1))

    # --- app state
    def install(self, apk):
        o = self.adb("install", "-r", "-g", apk, timeout=300) if False else self.adb("install", "-r", apk, timeout=300)
        if "Success" not in o:
            raise RuntimeError(o)

    def editor(self, label=None):
        """Opens the editor and waits until it is drawn. The app shows its default layout until the saved one is
        loaded, so pass a label of the expected layout before acting on it."""
        self.sh(f"am start -W -n {EDITOR}")
        end = time.time() + 45
        while time.time() < end:
            try:
                nodes = self.dump(2)
            except Blocked:
                continue
            w = self.find("Wait", nodes)
            if w and self.find("isn't responding", nodes, exact=False):
                self.note("ANR dialog while the editor was starting")
                self.tap(*w.c)
                time.sleep(2)
                continue
            if self.find(label, nodes, exact=False) if label else any(n.pkg == PKG and (n.text or n.desc) for n in nodes):
                break
            time.sleep(.5)
        time.sleep(1)

    def kill(self):
        """Android drops a live wallpaper whose process dies twice within 10 s, so kills are spaced out."""
        gap = 13 - (time.time() - self.last_kill)
        if gap > 0:
            time.sleep(gap)
        self.sh(f"kill -9 $(pidof {PKG})")
        self.last_kill = time.time()

    def ensure_wallpaper(self):
        if self.want_wall and not self.wallpaper_active():
            self.note("HARNESS: wallpaper was gone, applied again")
            self.reapply(self)

    def sheet(self, name, **extras):
        ex = " ".join(f"--{'ei' if isinstance(v, int) else 'es'} {k} {shlex.quote(str(v))}" for k, v in extras.items())
        return self.sh(f"am start -W -n {PKG}/.ui.sheets.{name}SheetActivity {ex}")

    def fixture(self, **kw):
        ex = " ".join(f"--{'ez' if isinstance(v, bool) else 'ei' if isinstance(v, int) else 'es'} {k} {shlex.quote(str(v).lower() if isinstance(v, bool) else str(v))}" for k, v in kw.items())
        self.sh(f"am start-foreground-service -n {HELPER}/.Fixture {ex}")
        time.sleep(1.5)

    def seed(self, preset, wait=3.0):
        """Replaces every stored preset with this one, then restarts the app process."""
        if "No such" in self.sh(f"ls {DB}"):
            self.editor()
            time.sleep(4)
        q = lambda s: "'" + s.replace("'", "''") + "'"
        j = lambda k, d: q(json.dumps(preset.get(k, d)))
        sql = ("BEGIN; DELETE FROM presets; INSERT INTO presets(id,name,schemaVersion,isBuiltIn,updatedAtEpochMs,theme,background,snapSettings,compactModules,expandedModules) VALUES("
               f"{q(preset['id'])},{q(preset['name'])},1,0,{int(time.time()*1000)},{j('theme', {})},{j('background', {})},{j('snapSettings', {})},{j('compactModules', [])},{j('expandedModules', [])}); COMMIT;")
        self.save("seed.sql", sql)
        self.adb("push", os.path.join(self.out, "seed.sql"), "/data/local/tmp/seed.sql")
        os.remove(os.path.join(self.out, "seed.sql"))
        o = self.sh(f"sqlite3 {DB} < /data/local/tmp/seed.sql")
        if o:
            raise RuntimeError("seed failed: " + o)
        self.kill()
        time.sleep(wait)
        self.ensure_wallpaper()

    def wallpaper(self):
        return self.sh("dumpsys wallpaper")

    def wallpaper_active(self):
        return "GlassWallpaperService" in self.wallpaper()

    def frames(self, seconds):
        """Frames SurfaceFlinger received per app-related layer over a window."""
        self.sh("dumpsys SurfaceFlinger --timestats -clear -enable")
        time.sleep(seconds)
        t = self.sh("dumpsys SurfaceFlinger --timestats -dump")
        self.sh("dumpsys SurfaceFlinger --timestats -disable")
        self.last_timestats = t
        out = {}
        for blk in re.split(r"\n(?=layerName = )", t):
            m = re.match(r"layerName = (.+)", blk)
            f = re.search(r"totalFrames = (\d+)", blk)
            if m and f:
                out[m.group(1).strip()] = int(f.group(1))
        return out

    def cpu_ticks(self, pkg=PKG):
        p = self.pid(pkg)
        if not p:
            return None
        s = self.sh(f"cat /proc/{p}/stat").rsplit(")", 1)[-1].split()
        return int(s[11]) + int(s[12])

    def mem(self, pkg=PKG):
        t = self.sh(f"dumpsys meminfo {pkg}")
        g = lambda p: int(m.group(1)) if (m := re.search(p, t)) else None
        p = self.pid(pkg)
        return {"pss_kb": g(r"TOTAL PSS:\s+(\d+)"), "java_kb": g(r"Java Heap:\s+(\d+)"), "native_kb": g(r"Native Heap:\s+(\d+)"), "graphics_kb": g(r"Graphics:\s+(\d+)"),
                "threads": len(self.sh(f"ls /proc/{p}/task").split()) if p else None, "fds": len(self.sh(f"ls /proc/{p}/fd").split()) if p else None}


def mod(type, x, y, w, h, z=0, id=None, style=None, **config):
    return {"id": id or f"{type.lower()}-{z}", "type": type, "bounds": {"x": x, "y": y, "width": w, "height": h}, "zIndex": z, "styleOverride": style or {}, "config": config}


def preset(name, mods, bg="SOLID_COLOR", expanded=None, theme=None, **bgkw):
    return {"id": "audit-" + re.sub(r"\W+", "-", name.lower()), "name": name, "schemaVersion": 1, "theme": theme or {}, "background": {"type": bg, **bgkw},
            "snapSettings": {}, "compactModules": mods, "expandedModules": expanded if expanded is not None else mods}
