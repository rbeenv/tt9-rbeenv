"""adb + probe plumbing for run_tests.py: everything that touches the emulator lives here."""
import io
import json
import re
import socket
import subprocess
import threading
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PKG = "io.github.sspanak.tt9.plus"
IME = PKG + "/io.github.sspanak.tt9.ime.TraditionalT9"
PREFS_ACTIVITY = PKG + "/io.github.sspanak.tt9.preferences.PreferencesActivity"
HOST = "com.tt9plus.testhost"
PORT = 9017
IME_WINDOW = 2  # AccessibilityWindowInfo.TYPE_INPUT_METHOD


def sh(*args, timeout=60, check=False, binary=False):
    p = subprocess.run(args, capture_output=True, timeout=timeout)
    if check and p.returncode:
        raise RuntimeError(f"{' '.join(args)}: {p.stdout.decode(errors='replace')}{p.stderr.decode(errors='replace')}")
    return p.stdout if binary else (p.stdout + p.stderr).decode(errors="replace").strip()


def adb(*args, **kw):
    return sh("adb", *args, **kw)


def shell(cmd, **kw):
    return adb("shell", cmd, **kw)


class Node(dict):
    @property
    def center(self):
        l, t, r, b = self["b"]
        return [(l + r) / 2, (t + b) / 2]

    @property
    def height(self):
        return self["b"][3] - self["b"][1]


class Screen:
    """One snapshot of all windows."""

    def __init__(self, raw):
        self.windows = raw["windows"]
        self.nodes = []
        for w in self.windows:
            for n in w["nodes"]:
                n["pkg"] = w["pkg"]
                n["win"] = w["type"]
                self.nodes.append(Node(n))

    def all(self, id_=None, text=None, pkg=None, visible=True):
        return [n for n in self.nodes
                if (id_ is None or n["id"] == id_)
                and (text is None or n["text"] == text)
                and (pkg is None or n["pkg"] == pkg)
                and (not visible or (n["visible"] and n["b"][2] > n["b"][0] and n["b"][3] > n["b"][1]))]

    def one(self, id_=None, **kw):
        found = self.all(id_, **kw)
        return found[0] if found else None

    @property
    def keyboard_shown(self):
        return self.one("keyboard_container", pkg=PKG) is not None

    @property
    def suggestions(self):
        items = [n for n in self.all("suggestion_list_item", pkg=PKG) if n["text"]]
        return sorted(items, key=lambda n: n["b"][0])

    @property
    def words(self):
        return [n["text"] for n in self.suggestions]


class Probe:
    """The instrumentation in the test host (hostapp/src/.../Probe.java)."""

    def __init__(self):
        self.process = None
        self.sock = None

    def start(self):
        self.stop()
        shell(f"am force-stop {HOST}")
        self.process = subprocess.Popen(
            ["adb", "shell", "am", "instrument", "-w", f"{HOST}/.Probe"],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        adb("forward", f"tcp:{PORT}", "localabstract:tt9probe", check=True)
        end = time.time() + 40
        while True:
            try:
                self.connect()
                self.call("ping")
                return
            except (OSError, ValueError):
                if time.time() > end:
                    raise RuntimeError("the probe does not answer")
                time.sleep(0.5)

    def connect(self):
        if self.sock:
            self.sock.close()
        self.sock = socket.create_connection(("127.0.0.1", PORT), timeout=40)
        self.reader = self.sock.makefile("r", encoding="utf-8")

    def stop(self):
        if self.sock:
            self.sock.close()
            self.sock = None
        if self.process:
            self.process.terminate()
            self.process = None

    def call(self, cmd, **args):
        self.sock.sendall((json.dumps({"cmd": cmd, **args}) + "\n").encode())
        line = self.reader.readline()
        if not line:
            raise OSError("probe connection closed")
        answer = json.loads(line)
        if "error" in answer:
            raise RuntimeError(f"probe {cmd}: {answer['error']}")
        return answer


class Logcat(threading.Thread):
    """Keeps the whole log, so that every test can look at its own part."""
    CRASH = re.compile(r"FATAL EXCEPTION|ANR in |Fatal signal")

    def __init__(self):
        super().__init__(daemon=True)
        self.lines = []
        adb("logcat", "-G", "8M")
        adb("logcat", "-c")
        self.process = subprocess.Popen(["adb", "logcat", "-v", "threadtime", "-b", "main,system,crash"],
                                        stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.start()

    def run(self):
        for line in io.TextIOWrapper(self.process.stdout, encoding="utf-8", errors="replace"):
            self.lines.append(line.rstrip("\n"))

    def mark(self):
        return len(self.lines)

    def since(self, mark, pattern=None):
        lines = self.lines[mark:]
        return [x for x in lines if re.search(pattern, x)] if pattern else lines

    def crashes(self, mark):
        """The crash reports of the keyboard since the mark, with their stack traces."""
        lines, found = self.lines[mark:], []
        for i, line in enumerate(lines):
            if self.CRASH.search(line):
                block = lines[i:i + 40]
                if any(PKG in x for x in block[:6]):
                    found.append("\n".join(x for x in block if "AndroidRuntime" in x or "ActivityManager" in x or "DEBUG" in x)[:4000])
        return found


# ---- preferences and data of the keyboard (the emulator image is rootable) ----

DATA = f"/data/data/{PKG}"
PREFS_FILE = f"{DATA}/shared_prefs/{PKG}_preferences.xml"


def read_prefs():
    raw = shell(f"cat {PREFS_FILE} 2>/dev/null")
    if "<map" not in raw:
        return {}
    out = {}
    for el in ET.fromstring(raw[raw.index("<map"):raw.rindex(">") + 1]):
        name = el.get("name")
        if el.tag == "set":
            out[name] = sorted(x.text for x in el)
        elif el.tag == "string":
            out[name] = el.text or ""
        elif el.tag == "boolean":
            out[name] = el.get("value") == "true"
        else:
            out[name] = int(float(el.get("value")))
    return out


def edit_prefs(**values):
    """Stops the keyboard and sets preferences (strings or booleans) behind its back."""
    shell(f"am force-stop {PKG}")
    raw = shell(f"cat {PREFS_FILE} 2>/dev/null")
    root = ET.fromstring(raw[raw.index("<map"):raw.rindex(">") + 1]) if "<map" in raw else ET.Element("map")
    for name, value in values.items():
        for old in [e for e in root if e.get("name") == name]:
            root.remove(old)
        if isinstance(value, bool):
            ET.SubElement(root, "boolean", name=name, value=str(value).lower())
        else:
            ET.SubElement(root, "string", name=name).text = value
    tmp = Path("/tmp/tt9-prefs.xml")
    tmp.write_bytes(b"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + ET.tostring(root, encoding="utf-8"))
    adb("push", str(tmp), "/data/local/tmp/tt9-prefs.xml", check=True)
    shell(f"mkdir -p {DATA}/shared_prefs && cp /data/local/tmp/tt9-prefs.xml {PREFS_FILE} "
          f"&& chown -R $(stat -c %u:%g {DATA}) {DATA}/shared_prefs && chmod 771 {DATA}/shared_prefs "
          f"&& chmod 660 {PREFS_FILE} && restorecon -R {DATA}/shared_prefs", check=True)


def row_counts():
    """{database/table: rows}, to see that an update keeps the user's data."""
    import sqlite3
    import tempfile
    out = {}
    with tempfile.TemporaryDirectory() as tmp:
        adb("pull", f"{DATA}/databases", tmp)
        for f in sorted(Path(tmp).rglob("*.db")):
            try:
                db = sqlite3.connect(f)
                for (table,) in db.execute("select name from sqlite_master where type='table'").fetchall():
                    out[f"{f.name}/{table}"] = db.execute(f'select count(*) from "{table}"').fetchone()[0]
                db.close()
            except sqlite3.Error as e:
                out[f.name] = str(e)
    return out
