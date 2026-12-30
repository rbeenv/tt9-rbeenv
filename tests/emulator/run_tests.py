#!/usr/bin/env python3
"""
Drives the TT9 Plus keyboard on an emulator like a person would (touches on the on-screen keys) and
writes screenshots, logs, results.json and summary.md. See .github/workflows/emulator-tests.yml.

    run_tests.py --apk new.apk --host host.apk [--old-apk release.apk] --out DIR [--only REGEX]

A failing test never stops the others. Tests marked with feature="v6" cover things that did not
exist in v5.
"""
import argparse
import json
import re
import shlex
import statistics
import subprocess
import sys
import time
import traceback
import unicodedata
from pathlib import Path

import report
from device import (DATA, HOST, IME, IME_WINDOW, PKG, PREFS_ACTIVITY, PREFS_FILE, Logcat, Probe, Screen,
                    adb, edit_prefs, read_prefs, row_counts, shell)

KEYS = {c: d for d, letters in {2: "abc", 3: "def", 4: "ghi", 5: "jkl", 6: "mno", 7: "pqrs", 8: "tuv", 9: "wxyz"}.items() for c in letters}
LEFT_KEYS = ["soft_key_custom_1", "soft_key_custom_2", "soft_key_custom_3", "soft_key_custom_4"]
RIGHT_KEYS = ["soft_key_numpad_backspace", "soft_key_lf4", "soft_key_shift", "soft_key_numpad_ok"]
TOOLBAR = ["soft_key_toolbar_add_word", "soft_key_toolbar_edit_text", "soft_key_toolbar_voice_input",
           "soft_key_toolbar_show_emojis", "soft_key_toolbar_settings", "soft_key_toolbar_forward_delete"]
QWERTY = {"ñ": "soft_key_letter_enie", ",": "soft_key_qwerty_comma", ".": "soft_key_qwerty_period"}
SYMBOL_TABS = ["recent", "symbols", "smileys", "nature", "objects", "travel", "shapes"]

# (text already in the field, last word typed on the keyboard, words a person would expect)
PROBES_ES = [
    ("estoy hasta ", "los", "huevos cojones"),
    ("", "he", "comido ido hecho estado sido visto tenido dicho podido quedado"),
    ("", "buenos", "días"),
    ("", "buenas", "noches tardes"),
    ("", "muchas", "gracias"),
    ("", "por", "favor"),
    ("", "te", "quiero amo echo llamo"),
    ("nos ", "vemos", "mañana luego allí el esta"),
    ("", "hasta", "luego mañana ahora pronto"),
    ("me da ", "igual", "que lo todo"),
    ("", "feliz", "cumpleaños año navidad"),
    ("cómo ", "estás", "tú hoy guapa bien"),
    ("qué ", "tal", "estás todo el te vas"),
    ("voy a ", "ir", "a al"),
    ("", "tengo", "que hambre ganas sueño"),
    ("no me ", "lo", "puedo creo digas esperaba"),
    ("ya he ", "llegado", "a al"),
]
PROBES_EN = [
    ("how ", "are", "you"),
    ("", "thank", "you"),
    ("see ", "you", "later tomorrow soon there at"),
    ("", "good", "morning night luck"),
    ("i love ", "you", "so too"),
    ("let me ", "know", "if when what"),
    ("i have ", "to", "go be do"),
    ("on my ", "way", "to home"),
    ("what are ", "you", "doing up"),
    ("i don't ", "know", "what if how"),
    ("do you ", "want", "to"),
]


def plain(text):
    return "".join(c for c in unicodedata.normalize("NFD", text.lower()) if not unicodedata.combining(c))


def digits(text):
    return "".join(str(KEYS[c]) if c in KEYS else c for c in plain(text))


def ime_selected():
    return IME in shell("settings get secure default_input_method")


def select_ime():
    for _ in range(5):
        if not ime_selected():
            print("  ", shell(f"ime enable {IME}; ime set {IME}"))
        time.sleep(1.5)
        if ime_selected():
            return True
    return False


def poll(what, timeout=5.0, every=0.1):
    """Calls what() until it returns something true; returns the last value."""
    end = time.time() + timeout
    while True:
        value = what()
        if value or time.time() > end:
            return value
        time.sleep(every)


class Keyboard:
    """The on-screen keyboard, seen and used through the probe."""

    def __init__(self, probe):
        self.p = probe
        self.keys = {}

    # -- looking --
    def screen(self):
        return Screen(self.p.call("dump"))

    def state(self, clear=False):
        return self.p.call("state", clear=clear)

    def text(self, field="input"):
        return self.state()[field]["text"]

    def words(self):
        return self.screen().words

    def status(self, screen=None):
        node = (screen or self.screen()).one("status_bar", pkg=PKG)
        return node["text"] if node else ""

    def space(self, screen=None):
        screen = screen or self.screen()
        return (screen.one("soft_key_200", pkg=PKG) or screen.one("soft_key_0", pkg=PKG)
                or screen.one("soft_key_qwerty_space", pkg=PKG))

    def lang(self, screen=None):
        """The language on the space bar; "" when it is not shown (only one language enabled)."""
        node = self.space(screen)
        found = re.search(r"\b([A-Z]{2,3})\b", node["text"]) if node else None
        return found.group(1) if found else ""

    def mode(self, screen=None):
        node = (screen or self.screen()).one("soft_key_lf4", pkg=PKG)
        label = node["text"].strip().upper() if node else ""
        return "T9" if label == "T9" else "123" if "12" in label else "ABC" if label else ""

    def describe(self):
        s = self.screen()
        return {"mode": self.mode(s), "lang": self.lang(s), "status": self.status(s), "suggestions": s.words[:8]}

    # -- touching --
    def node(self, id_, timeout=2.0):
        found = poll(lambda: self.screen().one(id_, pkg=PKG), timeout)
        if not found:
            raise AssertionError(f"the key {id_} is not on the screen")
        return found

    def tap(self, target, hold=40):
        node = self.node(target) if isinstance(target, str) else target
        self.p.call("taps", points=[node.center], hold=hold)

    def hold(self, target, ms=900):
        self.tap(target, hold=ms)

    def press(self, sequence, gap=130, hold=40):
        """Taps the number keys; a space or a 0 is the space bar. All positions are read before."""
        s = self.screen()
        points = []
        for c in sequence:
            node = self.space(s) if c in " 0" else s.one(f"soft_key_{c}", pkg=PKG)
            if not node:
                raise AssertionError(f"the key {c!r} is not on the screen")
            points.append(node.center)
        return self.p.call("taps", points=points, gap=gap, hold=hold)

    def write(self, text, gap=130, hold=40):
        """Taps the letters of the QWERTY keyboard."""
        s = self.screen()
        points = []
        for c in text:
            node = self.space(s) if c == " " else s.one(QWERTY.get(c, f"soft_key_letter_{c}"), pkg=PKG)
            if not node:
                raise AssertionError(f"the key {c!r} is not on the screen")
            points.append(node.center)
        return self.p.call("taps", points=points, gap=gap, hold=hold)

    def rotate(self, landscape):
        self.p.call("rotate", rotation=1 if landscape else 0)
        time.sleep(2)

    def swipe_on(self, node, dx, dy, ms=200):
        x, y = node.center
        self.p.call("swipe", x1=x - dx / 2, y1=y - dy / 2, x2=x + dx / 2, y2=y + dy / 2, ms=ms)

    # -- typing --
    def stable_words(self, timeout=2.5, quiet=0.35):
        """The suggestions, once they stop changing."""
        end, last, since = time.time() + timeout, None, time.time()
        while time.time() < end:
            words = self.words()
            if words != last:
                last, since = words, time.time()
            elif words and time.time() - since >= quiet:
                break
            time.sleep(0.05)
        return last or []

    def type_word(self, word, gap=130):
        """Types the digits of a word and, if it is not the first proposal, picks it like a person would."""
        self.press(digits(word), gap=gap)
        shown = self.stable_words()
        typed = self.text(self.state()["focus"]).split()
        info = {"word": word, "suggestions": shown[:8], "composed": typed[-1] if typed else ""}
        if info["composed"].lower() == word.lower():
            info["rank"] = 1
            return info
        # with accents and all; else the same word without them
        for same in (lambda a, b: a.lower() == b.lower(), lambda a, b: plain(a) == plain(b)):
            for i, node in enumerate(self.screen().suggestions):
                if same(node["text"], word):
                    info["rank"] = i + 1
                    self.tap(node)
                    poll(lambda: plain(self.text(self.state()["focus"])).rstrip().endswith(plain(word)), 1.5)
                    return info
        info["rank"] = None
        return info

    def next_words(self):
        """Presses space and returns the proposals for the next word."""
        field = self.state()["focus"]
        if not self.text(field).endswith(" ") or self.state()[field]["comp"][0] >= 0:
            self.press(" ")
        poll(lambda: self.text(field).endswith(" "), 1.5)
        return self.stable_words()

    # -- situations --
    def open(self, text="", field="input", locale=""):
        """A brand-new chat screen with the given text and the cursor at its end."""
        args = f"am start -W -f 0x10008000 -n {HOST}/.ChatActivity --es field {field}"
        if text:
            args += f" --es text {shlex.quote(text)}"
        if locale:
            args += f" --es locale {locale}"
        for _ in range(3):
            try:
                previous = self.state()["instance"]
            except RuntimeError:
                previous = 0
            answer = shell(args)
            if poll(lambda: self.ready(previous), 8):
                self.state(clear=True)
                return
            if not self.close_dialogs():
                select_ime()
        s = self.screen()
        raise AssertionError(f"the keyboard does not appear; windows: {[(w['type'], w['pkg']) for w in s.windows]}; {answer[-300:]}")

    def ready(self, previous_instance):
        """The new screen is there, and its keyboard has stopped moving (it hides and shows again between screens)."""
        def look():
            try:
                state = self.state()
            except RuntimeError:
                return None
            s = self.screen()
            key = s.one("soft_key_5", pkg=PKG) or s.one("soft_key_letter_g", pkg=PKG)
            return key["b"] if key and state["ime"] and state["instance"] > previous_instance else None
        first = look()
        if not first:
            return False
        time.sleep(0.35)
        return look() == first

    def close_dialogs(self):
        s = self.screen()
        for id_ in ("permission_allow_button", "tutorial_close_button", "aerr_wait"):
            node = s.one(id_)
            if node:
                self.tap(node)
                time.sleep(0.5)
                return id_
        return None

    def wait_dictionary(self, timeout=240):
        """Types until words come up; returns how it went. The first use of a language loads its dictionary."""
        start, seen, end = time.time(), [], time.time() + timeout
        while time.time() < end:
            status = self.status()
            if "%" in status:
                if not seen or seen[-1] != status:
                    seen.append(status)
                time.sleep(1)
                continue
            self.press("4")
            time.sleep(0.6)
            words = self.words()
            for _ in range(2):
                self.tap("soft_key_numpad_backspace")
                time.sleep(0.15)
            if words:
                return {"seconds": round(time.time() - start, 1), "progress": seen[:3] + seen[-1:]}
            time.sleep(1)
        raise AssertionError(f"the dictionary did not load in {timeout} s; status: {self.status()!r}")

    def wait_qwerty_words(self, word, timeout=240):
        """Like wait_dictionary(), but with the QWERTY keyboard."""
        def look():
            self.open()
            self.write(word)
            return len(self.stable_words()) > 1
        if not poll(look, timeout, 2):
            raise AssertionError(f"no suggestions for {word}; status: {self.status()!r}")

    def wait_predictions(self, word="por", timeout=150):
        """The keyboard learns its n-grams after the dictionary, in silence. Returns the seconds it took."""
        start = time.time()
        while time.time() - start < timeout:
            self.open()
            self.type_word(word)
            if self.next_words():
                return round(time.time() - start, 1)
            time.sleep(1)
        raise AssertionError(f"no next word is proposed after {timeout} s")

    def set_mode(self, mode):
        for _ in range(4):
            if self.mode() == mode:
                return
            self.tap("soft_key_lf4")
            time.sleep(0.5)
        raise AssertionError(f"cannot reach the mode {mode}: {self.describe()}")

    def set_lang(self, lang):
        """Not a test: makes sure the language is active, by the long press of the mode key."""
        self.set_mode("T9")
        for _ in range(3):
            if self.lang() == lang:
                break
            self.hold("soft_key_lf4")
            time.sleep(1.0)
            self.pick_in_dialog(lang)
        if self.lang() != lang:
            raise AssertionError(f"cannot switch to {lang}: {self.describe()}")
        self.wait_dictionary()

    def pick_in_dialog(self, lang):
        name = {"ES": "Español", "EN": "English"}[lang]
        s = self.screen()
        if s.one("language_select_list"):
            for node in s.all("radio_label"):
                if name in node["text"]:
                    self.tap(node)
                    time.sleep(0.8)
                    return True
        return False


# ---- test registry ----

TESTS = []


def test(suite, feature=None):
    def add(fn):
        TESTS.append({"name": fn.__name__, "suite": suite, "feature": feature, "fn": fn, "doc": (fn.__doc__ or "").strip()})
        return fn
    return add


class T:
    """What one test records."""

    def __init__(self, runner, name):
        self.r, self.name = runner, name
        self.failures, self.notes, self.shots = [], {}, []

    def check(self, ok, message):
        if not ok:
            self.failures.append(str(message))
        return bool(ok)

    def note(self, key, value):
        self.notes[key] = value

    def shot(self, label=""):
        name = f"{self.name}{'-' + label if label else ''}.png"
        self.r.screenshot(name)
        if name not in self.shots:
            self.shots.append(name)


# ---- fresh install (at the beginning of the suites "typing" and "features") ----

@test("setup")
def fresh_install_defaults(k, t):
    """Fresh install, nothing configured: which languages are there and does the mode key switch them?"""
    k.open()
    t.shot("first-open")
    t.note("first_open", k.describe())
    t.note("dictionary", k.wait_dictionary())
    t.note("languages_in_prefs", read_prefs().get("pref_languages"))
    t.note("mode_key", {x: k.node("soft_key_lf4")[x] for x in ("text", "desc", "enabled")})
    before = k.describe()
    k.hold("soft_key_lf4")
    time.sleep(1.2)
    t.shot("after-hold")
    after = k.describe()
    t.note("hold_mode_key", {"before": before, "after": after})
    t.check(after["lang"] == "EN", f"without touching the settings, holding the mode key does not give English: {after}")
    if after["lang"] == "EN":
        k.set_lang("ES")


@test("setup")
def predictions_ready(k, t):
    """How long after the dictionary has loaded the next word starts to be proposed."""
    seconds = k.wait_predictions()
    t.note("seconds_after_dictionary", seconds)
    t.note("log", [x[31:] for x in k.r.log.since(0, r"Imported \d+ factory|Aborting MindReader")])
    t.shot()
    t.check(seconds <= 10, f"nothing is proposed for {seconds} s after the dictionary has loaded")


@test("setup")
def enable_english_in_settings(k, t):
    """Settings > Languages: turn English on, like the user did."""
    t.note("before", read_prefs().get("pref_languages"))
    shell(f"am start -W -n {PREFS_ACTIVITY} --es screen LanguageSelection")
    time.sleep(1.5)
    t.shot("list")
    row = None
    for _ in range(12):
        s = k.screen()
        titles = [n for n in s.all("title", pkg=PKG) if n["text"] == "English"]
        if titles:
            row = titles[0]
            break
        lst = s.one("recycler_view", pkg=PKG)
        x, y = lst.center if lst else (540, 1200)
        k.p.call("swipe", x1=x, y1=y + 500, x2=x, y2=y - 300, ms=300)
        time.sleep(0.6)
    if t.check(row, "English is not in the list of languages"):
        y = row.center[1]
        switches = [n for n in s.nodes if n["cls"].startswith("Switch") and n["b"][1] <= y <= n["b"][3]]
        t.note("switch_was_on", bool(switches and switches[0]["checked"]))
        t.note("summary", [n["text"] for n in s.all("summary", pkg=PKG) if abs(n.center[1] - y) < 150])
        if not (switches and switches[0]["checked"]):
            k.tap(row)
            time.sleep(1.0)
        t.shot("english-on")
    prefs = read_prefs()
    t.note("after", prefs.get("pref_languages"))
    t.check(len(prefs.get("pref_languages") or []) >= 2, "English was not saved as enabled")
    k.open()
    t.note("keyboard", k.describe())


@test("typing")
def keyboard_layout(k, t):
    """The keyboard renders with the toolbar, the 4 left keys and the right column."""
    k.open()
    time.sleep(0.5)
    t.shot()
    s = k.screen()
    for id_ in TOOLBAR + LEFT_KEYS + RIGHT_KEYS + [f"soft_key_{i}" for i in range(1, 10)]:
        t.check(s.one(id_, pkg=PKG), f"missing: {id_}")
    t.check(k.space(s), "missing: the space bar")
    t.note("labels", {n["id"]: n["text"] or n["desc"] for n in s.all(pkg=PKG) if n["id"].startswith("soft_key") and "wrapper" not in n["id"]})
    kb = s.one("keyboard_container", pkg=PKG)
    t.note("keyboard_height_px", kb.height)


def typing(k, t, phrases):
    for phrase in phrases:
        k.open()
        steps = [k.type_word(w) if i == len(phrase.split()) - 1 else (k.type_word(w), k.next_words())[0]
                 for i, w in enumerate(phrase.split())]
        nxt = k.next_words()
        got = k.text()
        t.note(phrase, {"text": got, "words": steps, "next": nxt[:8]})
        t.shot(plain(phrase).replace(" ", "-"))
        t.check(plain(got).strip() == plain(phrase), f"typed {phrase!r}, got {got!r}")
        # "Qué tal" at the start of a sentence is as good as "que tal": only the accent may differ
        late = [s for s in steps if s["rank"] != 1 and plain((s["suggestions"] or [""])[0]) != plain(s["word"])]
        t.check(not late, f"{phrase!r}: not the first proposal: {[(s['word'], s['rank'], s['suggestions'][:4]) for s in late]}")
        t.check(nxt and all(w[0].isalpha() for w in nxt), f"after {phrase!r} + space the bar shows {nxt[:8]}, not words")


@test("typing")
def type_spanish(k, t):
    """hola / que tal / casa by digits, plus the proposals after the space."""
    k.open()
    k.set_mode("T9")
    if k.lang() not in ("ES", ""):
        k.set_lang("ES")
    typing(k, t, ["hola", "que tal", "casa"])


def probe(k, before, word, expected):
    lost = []
    for _ in range(3):  # letters get lost now and then (see typing_soak): that is not what is asked here
        mark = k.r.log.mark()
        k.open(text=before)
        typed = k.type_word(word)
        if typed["rank"] is not None:
            break
        lost.append(typed)
    words = k.next_words()
    shown = [w.lower() for w in words]
    hits = [w for w in expected.split() if w in shown]
    lists = k.r.log.since(mark, r"MindReader: \[")
    return {"context": before + word, "typed_ok": typed["rank"] is not None,
            "typed": None if typed["rank"] == 1 else {x: typed[x] for x in ("rank", "suggestions", "composed")},
            "failed_attempts": lost, "suggestions": words, "all_guesses": lists[-1].split("MindReader: ", 1)[1][:600] if lists else "",
            "expected_any": expected.split(), "hits": hits, "best_rank": min((shown.index(h) + 1 for h in hits), default=None)}


def probes(k, t, table):
    out = []
    for i, (before, word, expected) in enumerate(table):
        try:
            result = probe(k, before, word, expected)
        except AssertionError as e:
            result = {"context": before + word, "error": str(e), "suggestions": [], "hits": []}
        out.append(result)
        if i < 3:
            t.shot(plain(result["context"]).replace(" ", "-"))
    t.note("probes", out)
    empty = [r["context"] for r in out if not r["suggestions"] or not all(w[0].isalpha() for w in r["suggestions"])]
    hits = sum(1 for r in out if r["hits"])
    t.note("score", f"{hits} of {len(out)} contexts show one of the expected words")
    t.check(not empty, f"no next words after: {empty}")
    t.check(hits >= 0.6 * len(out), f"only {hits} of {len(out)} contexts show an expected word")


@test("typing")
def next_word_hasta_los(k, t):
    """"estoy hasta los " proposes "huevos"."""
    r = probe(k, "estoy hasta ", "los", "huevos")
    t.note("result", r)
    t.shot()
    t.check(r["hits"], f"no \"huevos\" in {r['suggestions']}")


@test("typing")
def next_word_he(k, t):
    """"he " proposes participles (comido, ido, hecho...)."""
    r = probe(k, "", "he", PROBES_ES[1][2])
    t.note("result", r)
    t.shot()
    t.check(r["hits"], f"no participle in {r['suggestions']}")


@test("typing")
def next_word_probes_es(k, t):
    """Proposals after everyday Spanish contexts."""
    probes(k, t, PROBES_ES)


@test("typing")
def tap_next_word(k, t):
    """Tapping a proposed next word writes it, and the chain goes on."""
    words = probe(k, "", "muchas", "gracias")["suggestions"]
    t.note("offered", words)
    if t.check(words, "nothing is offered"):
        node = k.screen().suggestions[0]
        chosen = node["text"]
        k.tap(node)
        time.sleep(0.8)
        text = k.text()
        t.note("text", text)
        t.note("then", k.words())
        t.check(text.strip().lower() == f"muchas {chosen}".lower(), f"tapped {chosen!r}, the text is {text!r}")
    t.shot()


@test("typing")
def typo_tolerance(k, t):
    """"como" with one neighbouring key pressed by mistake (2566 instead of 2666)."""
    out = {}
    for name, seq in {"como, 5 for 6": "2566", "casa, 5 for 2": "2275", "hola, 8 for 5": "4682"}.items():
        k.open()
        k.press(seq)
        out[name] = k.stable_words()
        want = name.split(",")[0]
        t.check(plain(want) in [plain(w) for w in out[name][:4]], f"{name}: {out[name][:6]}")
    t.note("suggestions", out)
    t.shot()


@test("typing")
def fast_typing_80ms(k, t):
    """A sentence with a tap every 80 ms: no key may get lost. Measures the time from finger-up to text."""
    fast(k, t, 80)


@test("typing")
def fast_typing_150ms(k, t):
    """The same at the speed of a quick person."""
    fast(k, t, 150)


def history(state, downs=()):
    """What happened in the field, [ms, text with the unfinished word in brackets], and when the keys were pressed."""
    if not state["changes"] and not downs:
        return []
    zero = min([c[0] for c in state["changes"]] + list(downs))
    events = [(d - zero, "(key)") for d in downs]
    for at, text, start, end in state["changes"]:
        events.append((at - zero, text if start < 0 else f"{text[:start]}[{text[start:end]}]{text[end:]}"))
    return [list(e) for e in sorted(events, key=lambda e: e[0])]


@test("typing")
def typing_soak(k, t):
    """The same words again and again at a normal speed (a key every 180 ms), straight after opening and a bit later."""
    bad = []
    total = 0
    for wait in (0, 1.5):
        for word in ("buenos", "muchas", "hola", "casa", "tengo", "luego", "gracias", "mensaje"):
            k.open()
            time.sleep(wait)
            r = k.press(digits(word) + " ", gap=180)
            time.sleep(0.9)
            state = k.state()
            total += 1
            if digits(state["input"]["text"]).strip() != digits(word):
                bad.append({"word": word, "wait": wait, "text": state["input"]["text"], "history": history(state, r["downs"])})
    t.note("complete", f"{total - len(bad)} of {total}")
    t.note("incomplete", bad)
    t.check(not bad, f"{len(bad)} of {total} words lost letters: {[(b['word'], b['text']) for b in bad]}")


def fast(k, t, gap):
    sentence = "hola que tal estas hoy vamos a comer en casa"
    k.open()
    k.press("4")  # warm up
    time.sleep(0.5)
    k.open()
    sequence = digits(sentence)
    r = k.press(sequence, gap=gap, hold=30)
    time.sleep(1.5)
    state = k.state()
    text = state["input"]["text"]
    ups = [d + r["hold"] for d in r["downs"]]
    lat = []
    for i, up in enumerate(ups):
        after = [c[0] for c in state["changes"] if c[0] >= up and (i + 1 == len(ups) or c[0] <= ups[i + 1])]
        if after:
            lat.append(after[0] - up)
    real_gap = statistics.mean(b - a for a, b in zip(r["downs"], r["downs"][1:]))
    t.note("text", text)
    t.note("history", history(state, r["downs"]))
    t.note("real_gap_ms", round(real_gap))
    if lat:
        lat.sort()
        t.note("latency_ms", {"median": lat[len(lat) // 2], "p95": lat[int(len(lat) * 0.95) - 1], "max": lat[-1],
                              "keys_answered_before_the_next_one": f"{len(lat)} of {len(ups)}"})
    t.check([len(w) for w in text.split()] == [len(w) for w in sentence.split()], f"lost or extra keys: {text!r}")
    t.check(digits(text).strip() == sequence.strip(), f"other keys than the ones pressed: {digits(text)} instead of {sequence}")
    t.shot()


@test("typing")
def record_video(k, t):
    """A short video of a sentence being typed."""
    k.open()
    video = subprocess.Popen(["adb", "shell", "screenrecord", "--size", "540x1170", "--bit-rate", "1500000",
                              "--time-limit", "20", "/sdcard/typing.mp4"])
    time.sleep(1.5)
    for word in ["hola", "que", "tal", "estas"]:
        k.type_word(word, gap=220)
        k.next_words()
        time.sleep(0.4)
    video.wait(40)
    target = k.r.out / "typing.mp4"
    adb("pull", "/sdcard/typing.mp4", str(target))
    size = target.stat().st_size if target.exists() else 0
    t.note("bytes", size)
    t.check(size > 10000, "no video")


@test("features")
def left_keys(k, t):
    """Tap and hold of the 4 keys on the left (the defaults: SYM, ? …, ¿ ?, ¡ !)."""
    out = {}
    for id_, tap, hold in [("soft_key_custom_2", "?", "…"), ("soft_key_custom_3", "¿", "?"), ("soft_key_custom_4", "¡", "!")]:
        for how, want in (("tap", tap), ("hold", hold)):
            k.open()
            k.tap(id_) if how == "tap" else k.hold(id_, 800)
            time.sleep(0.5)
            got = k.text()
            out[f"{id_} {how}"] = got
            t.check(got.strip() == want, f"{id_} {how}: {got!r} instead of {want!r}")
    t.note("typed", out)
    t.shot()


@test("features")
def backspace_only_deletes(k, t):
    """Backspace takes the last letter away and leaves the rest of the word as it was."""
    out = {}

    def delete(name, count):
        for _ in range(count):
            before = k.text()
            k.tap("soft_key_numpad_backspace")
            time.sleep(0.7)
            after = k.text()
            out.setdefault(name, [before]).append(after)
            t.check(after == before[:-1], f"{name}: {before!r} -> {after!r}")

    for word in ("hola", "cosas", "mensaje", "trabajamos"):
        k.open()
        k.press(digits(word))
        k.stable_words()
        delete(f"typing {word}", len(word) - 1)

    # a wrong key at the end of a word: delete it and go on
    k.open()
    k.press(digits("hola") + "9")
    k.stable_words()
    k.tap("soft_key_numpad_backspace")
    time.sleep(0.7)
    out["after a wrong key"] = [k.text(), k.stable_words()[:5]]
    t.check(k.stable_words()[:1] and k.text() == k.stable_words()[0], f"the first proposal is not the word on the screen: {out['after a wrong key']}")

    # words that are already in the text
    for before, word, count in (("vamos a ", "cenar", 3), ("soy ", "Zubieta", 1), ("mira la ", "capa", 2)):
        k.open(text=before + word)
        delete(f"written {word}", count)
        k.press(digits(word[-count:]))
        k.stable_words()
        got = k.text()
        out[f"written {word}"].append(got)
        t.check(got.startswith(before + word[:-count]) and len(got) == len(before + word), f"continuing {word}: {got!r}")

    k.open(text="hola ")
    delete("written with a space", 3)
    t.note("texts", out)
    t.shot()


@test("features")
def forward_delete(k, t):
    """The "Supr" key deletes what is after the cursor, one by one or while held."""
    k.open(text="hola mundo entero")
    field = k.screen().one("input", pkg=HOST)
    left, top, _, bottom = field["b"]
    k.p.call("taps", points=[[left + 6, (top + bottom) / 2]], hold=40)
    time.sleep(0.8)
    got = [k.text()]
    for _ in range(2):
        k.tap("soft_key_toolbar_forward_delete")
        time.sleep(0.5)
        got.append(k.text())
    t.check(got == ["hola mundo entero", "ola mundo entero", "la mundo entero"], f"tapping: {got}")
    k.hold("soft_key_toolbar_forward_delete", 1000)
    time.sleep(0.5)
    got.append(k.text())
    t.check(got[-1] and got[2].endswith(got[-1]) and len(got[-1]) < len(got[2]) - 1, f"holding: {got}")
    t.note("texts", got)
    t.shot()


@test("features")
def done_key(k, t):
    """ "Hecho" leaves the text as it is and closes the keyboard; holding it starts a new line."""
    out = {}
    for name, keys in (("a word", "4652"), ("after a space", "4652 ")):
        k.open()
        k.press(keys)
        k.stable_words()
        before = k.text()
        if name == "a word":
            t.shot("before")
        k.tap("soft_key_numpad_ok")
        hidden = poll(lambda: not k.screen().keyboard_shown, 3)
        out[name] = [before, k.text(), bool(hidden)]
        t.check(hidden, f"{name}: the keyboard is still there")
        t.check(k.text().strip().lower() == "hola", f"{name}: {before!r} -> {k.text()!r}")
    t.shot("hidden")
    k.open()
    k.press("4652")
    k.stable_words()
    k.hold("soft_key_numpad_ok", 800)
    time.sleep(0.6)
    out["hold"] = k.text()
    t.note("texts", out)
    t.check(out["hold"].lower().startswith("hola") and out["hold"].endswith("\n"), f"holding: {out['hold']!r}")


@test("features")
def customize_left_keys(k, t):
    """Hold SYM, choose what button 2 types (a tap and a hold, one of them a phrase), use it and restore it."""
    k.open()
    k.hold("soft_key_custom_1", 900)
    time.sleep(2)
    t.shot("screen")
    row = next((n for n in k.screen().all("title", pkg=PKG) if n["text"].startswith("Botón 2")), None)
    if not t.check(row, "holding SYM does not open the screen of the left buttons"):
        return
    k.tap(row)
    time.sleep(1)
    for id_, text in (("left_key_tap", "vale"), ("left_key_hold", "voy%sde%scamino")):
        k.tap(k.screen().one(id_, pkg=PKG))
        time.sleep(0.8)
        shell("input keyevent KEYCODE_MOVE_END")
        for _ in range(4):
            shell("input keyevent KEYCODE_DEL")
        shell(f"input text '{text}'")
        time.sleep(0.5)
    t.shot("dialog")
    ok = next((n for n in k.screen().nodes if n["id"] == "button1"), None)
    if not t.check(ok, "no OK button in the dialog"):
        return
    k.tap(ok)
    time.sleep(1)
    t.shot("saved")
    t.note("saved", read_prefs().get("pref_custom_key_2"))
    got = []
    for how in ("tap", "hold"):
        k.open()
        k.tap("soft_key_custom_2") if how == "tap" else k.hold("soft_key_custom_2", 800)
        time.sleep(0.6)
        got.append(k.text())
    t.shot("keyboard")
    t.note("typed", got)
    t.check(got == ["vale", "voy de camino"], f"button 2 types {got}")


@test("features")
def modes_cycle(k, t):
    """The mode key goes T9 -> Abc -> 123 -> T9 and each mode types."""
    k.open()
    k.set_mode("T9")
    seen = [k.mode()]
    for _ in range(3):
        k.tap("soft_key_lf4")
        time.sleep(0.6)
        seen.append(k.mode())
        t.shot(k.mode())
    t.note("cycle", seen)
    t.check(seen == ["T9", "ABC", "123", "T9"], f"the cycle is {seen}")

    k.open()
    k.set_mode("ABC")
    k.press("22", gap=150)
    time.sleep(2)
    k.press("5")
    time.sleep(2)
    t.note("abc_text", k.text())
    t.check(k.text().strip().lower() == "bj", f"ABC: 2 2, 5 gave {k.text()!r}")

    k.open()
    k.set_mode("123")
    k.press("2580")
    time.sleep(0.5)
    t.note("123_text", k.text())
    t.check(k.text() == "2580", f"123: 2 5 8 0 gave {k.text()!r}")
    k.set_mode("T9")


@test("features")
def language_long_press(k, t):
    """Holding the mode key switches ES -> EN and back; the space bar shows it."""
    k.open()
    k.set_mode("T9")
    steps = []
    mark = k.r.log.mark()
    for i in range(3):
        k.hold("soft_key_lf4")
        time.sleep(1.2)
        s = k.screen()
        step = {**k.describe(), "dialog": [n["text"] for n in s.all("radio_label")], "pref": read_prefs().get("pref_input_language")}
        steps.append(step)
        t.shot(f"hold-{i + 1}")
        if step["dialog"]:
            k.pick_in_dialog("EN" if i % 2 == 0 else "ES")
    t.note("steps", steps)
    t.note("log", [x[31:] for x in k.r.log.since(mark, r"tt9/") if not re.search(r"Heart|MindReader|Mind", x)][:40])
    langs = [s["lang"] for s in steps]
    t.check(langs in (["EN", "ES", "EN"], ["ES", "EN", "ES"]), f"holding 3 times gives {langs}")


@test("features")
def language_hold_like_a_finger(k, t):
    """The hold that switches the language, as real fingers do it: short, moving a bit, in the middle of a word."""
    k.open()
    k.set_mode("T9")
    key = k.node("soft_key_lf4")
    width, height = key["b"][2] - key["b"][0], key.height
    t.note("key_px", [width, height])
    out = {}

    def attempt(name, ms, dx=0, dy=0, before=None, needed=True):
        k.open()
        k.set_mode("T9")
        if before:
            k.press(before)
            time.sleep(0.5)
        was = k.lang()
        x, y = k.node("soft_key_lf4").center
        k.p.call("swipe", x1=x, y1=y, x2=x + dx, y2=y + dy, ms=ms)
        time.sleep(1.0)
        s = k.screen()
        out[name] = {"from": was, "to": k.lang(s), "mode": k.mode(s), "ime_window": s.keyboard_shown,
                     "windows": [w["pkg"] or w["title"] for w in s.windows if w["pkg"] != HOST]}
        if needed:
            t.check(out[name]["to"] and was != out[name]["to"], f"{name}: {was} -> {out[name]['to']}, mode {out[name]['mode']}")
        if not s.keyboard_shown or not ime_selected():
            t.shot(name.replace(" ", "-"))
            k.p.call("back")
            time.sleep(0.5)
            select_ime()

    attempt("350 ms", 350, needed=False)
    attempt("500 ms", 500, needed=False)
    attempt("700 ms", 700)
    attempt("drifting 25 px down", 900, dy=25)
    attempt("drifting 60 px down", 900, dy=60)
    attempt("drifting 60 px left", 900, dx=-60)
    attempt("in the middle of a word", 900, before="4652")
    t.note("attempts", out)


@test("typing")
def first_switch_to_english(k, t):
    """The first time in English, in the same field: does it propose the next word without leaving the field?"""
    k.open()
    k.set_mode("T9")
    k.hold("soft_key_lf4")
    time.sleep(1)
    t.check(k.lang() == "EN", f"holding the mode key: {k.describe()}")
    t.note("dictionary", k.wait_dictionary())
    start, words = time.time(), []
    while not words and time.time() - start < 40:
        k.type_word("thank")
        words = k.next_words()
    t.note("seconds", round(time.time() - start, 1))
    t.note("suggestions", words)
    t.shot()
    t.check(words, "no next word in English until the field is opened again")


@test("typing")
def type_english(k, t):
    """hello / the / how are in English."""
    k.open()
    k.set_lang("EN")
    typing(k, t, ["hello", "the", "how are"])


@test("typing")
def next_word_probes_en(k, t):
    """Proposals after everyday English contexts."""
    k.open()
    k.set_lang("EN")
    probes(k, t, PROBES_EN)


@test("features")
def two_languages(k, t):
    """English words with Spanish selected, and the other way around, without switching."""
    k.open()
    was = k.lang() or "ES"
    out = {}
    cases = [
        ("ES", "if i write in english", "english"),
        ("ES", "si yo escribo en español me sale el predictivo", "spanish"),
        ("ES", "i love you pero no puedo ir", "both"),
        ("EN", "nos vemos mañana también", "spanish-in-english"),
    ]
    try:
        for lang, phrase, name in cases:
            k.open()
            k.set_lang(lang)
            k.open()
            ranks = {}
            for word in phrase.split():
                info = k.type_word(word)
                ranks[word] = info["rank"]
                if not t.check(info["rank"], f"{name}: {word!r} is not suggested, but {info['suggestions']}"):
                    break
                words = k.next_words()
            t.check(k.text().strip().lower() == phrase, f"{name}: the text is {k.text()!r}")
            t.check(k.lang() == lang, f"{name}: the language has changed to {k.lang()}")
            first = sum(1 for r in ranks.values() if r == 1)
            t.check(first >= len(ranks) - 2, f"{name}: too few words come first: {ranks}")
            t.shot(name)
            out[name] = {"ranks": ranks, "next": words[:6]}

        # what comes next is also in the language of the text
        for lang, before, expected in (("ES", "I want to ", "be go have know see get do"), ("EN", "Tengo ganas de ", "que ir verte ver hacer la el un")):
            k.open()
            k.set_lang(lang)
            k.open(text=before.strip())
            words = [plain(w) for w in k.next_words()]
            out[before] = words
            t.check(set(words) & set(expected.split()), f"after {before!r}: {words}")

        # deleting must keep a word with letters that the selected language does not have
        k.open()
        k.set_lang("EN")
        k.open(text="Nos vemos")
        k.press(" ")
        k.type_word("mañana")
        k.tap("soft_key_numpad_backspace")
        time.sleep(0.6)
        k.tap("soft_key_numpad_backspace")
        time.sleep(0.6)
        out["deleting"] = k.text()
        t.check(k.text().strip().lower() in ("nos vemos mañan", "nos vemos maña"), f"deleting: {k.text()!r}")
    finally:
        t.note("result", out)
        k.open()
        k.set_lang(was)


@test("features")
def language_persists(k, t):
    """English stays after hiding the keyboard, in the second field and in a new screen."""
    k.open()
    k.set_lang("EN")
    k.p.call("back")
    t.check(poll(lambda: not k.screen().keyboard_shown, 4), "the keyboard does not hide with Back")
    k.p.call("focus", field="input")
    poll(lambda: k.screen().keyboard_shown, 5)
    time.sleep(0.6)
    out = {"after_hiding": k.lang()}
    k.p.call("focus", field="second")
    time.sleep(1.5)
    out["second_field"] = k.lang()
    k.open()
    out["new_screen"] = k.lang()
    t.note("language", out)
    t.shot()
    t.check(set(out.values()) == {"EN"}, f"the language is lost: {out}")


@test("features")
def language_in_other_modes(k, t):
    """Holding the mode key also works in ABC, and does nothing odd in 123."""
    out = {}
    for mode in ("ABC", "123"):
        k.open()
        k.set_mode(mode)
        before = k.lang()
        k.hold("soft_key_lf4")
        time.sleep(1.2)
        out[mode] = {"before": before, "after": k.lang(), "mode_after": k.mode()}
        t.shot(mode)
    t.note("result", out)
    t.check(out["ABC"]["after"] and out["ABC"]["after"] != out["ABC"]["before"], f"ABC: {out['ABC']}")
    k.set_mode("T9")


@test("features")
def language_tap_then_hold(k, t):
    """Someone touches the globe (a tap: the mode changes) and then holds it: does the language change?"""
    k.open()
    k.set_mode("T9")
    before = k.describe()
    k.tap("soft_key_lf4")
    time.sleep(0.6)
    tapped = k.describe()
    k.hold("soft_key_lf4")
    time.sleep(1.0)
    held = k.describe()
    t.shot()
    k.set_mode("T9")
    final = k.lang()
    t.note("steps", {"before": before, "after_the_tap": tapped, "after_the_hold": held, "back_in_T9": final})
    t.check(final != before["lang"], f"tap + hold: still {final} (after the tap the mode is {tapped['mode']})")


@test("features")
def language_with_app_hint(k, t):
    """An app that says "this field is in Spanish": can one still write English in it?"""
    k.open(locale="es-ES")
    k.set_mode("T9")
    out = [k.lang()]
    if out[0] == "EN":
        k.hold("soft_key_lf4")
        time.sleep(1)
    k.hold("soft_key_lf4")
    time.sleep(1)
    out.append(k.lang())
    k.p.call("focus", field="second")
    time.sleep(1)
    k.p.call("focus", field="input")
    time.sleep(1.2)
    out.append(k.lang())
    t.note("at_start, after_hold, after_coming_back", out)
    t.check(out[1] == "EN", f"the hold does not change the language: {out}")


@test("features", feature="v6")
def language_swipe_on_space(k, t):
    """Swiping on the space bar changes the language, without writing anything."""
    k.open()
    k.set_mode("T9")
    seen = [k.lang()]
    for dx in (350, -350):
        k.swipe_on(k.space(), dx, 0)
        time.sleep(1.2)
        seen.append(k.lang())
        t.shot("right" if dx > 0 else "left")
    t.note("languages", seen)
    t.note("text", k.text())
    t.check(seen[0] and seen[1] and seen[0] != seen[1], f"swiping right: {seen[:2]}")
    t.check(seen[2] and seen[1] != seen[2], f"swiping left: {seen[1:]}")
    t.check(k.text() == "", f"the swipe wrote {k.text()!r}")


# ---- the symbol panel ----

def panel_open(k):
    s = k.screen()
    return s.one("symbol_panel") or s.one("symbol_grid")


def find_symbol(k, symbol):
    for turn in range(8):
        s = k.screen()
        grid = s.one("symbol_grid")
        for n in s.all(text=symbol, pkg=PKG):
            if not n["id"].startswith("symbol_tab") and (not grid or grid["b"][1] <= n.center[1] <= grid["b"][3]):
                return n
        if not grid:
            return None
        k.swipe_on(grid, 0, -grid.height * 0.6, ms=300)
        time.sleep(0.4)
    return None


def symbols(k, t, mode):
    k.open()
    if k.lang() not in ("ES", ""):
        k.set_lang("ES")
    k.set_mode(mode)
    k.tap("soft_key_custom_1")
    if not poll(lambda: panel_open(k), 2.5):
        t.note("instead", {"key": k.node("soft_key_custom_1")["text"], "suggestions": k.words()})
        t.shot("no-panel")
        t.check(False, "SYM does not open the symbol panel")
        k.set_mode("T9")
        return False
    time.sleep(0.4)
    t.shot("open")
    for symbol, written in (("€", "€"), ("@", "@"), ("⏎", "\n")):
        before = k.text()
        if k.screen().one("symbol_tab_symbols"):
            k.tap("symbol_tab_symbols")  # the panel may open with the recent ones
            time.sleep(0.4)
        node = find_symbol(k, symbol)
        if t.check(node, f"{symbol} is not in the panel"):
            k.tap(node)
            time.sleep(0.5)
            t.check(k.text().rstrip(" ") == before.rstrip(" ") + written or k.text() == before + written,
                    f"{symbol}: the text went from {before!r} to {k.text()!r}")
            if not t.check(panel_open(k), f"the panel closes after {symbol}"):
                k.tap("soft_key_custom_1")
                time.sleep(0.5)
    t.note("text", k.text())
    return True


@test("features", feature="v6")
def symbol_panel_t9(k, t):
    """SYM in T9 mode: write symbols, delete, go through the tabs, come back."""
    if not symbols(k, t, "T9"):
        return
    before = k.text()
    k.tap("symbol_tab_backspace")
    time.sleep(0.5)
    t.check(len(k.text()) < len(before), f"the backspace of the panel does not delete: {before!r} -> {k.text()!r}")
    contents = {}
    for tab in SYMBOL_TABS:
        node = k.screen().one(f"symbol_tab_{tab}")
        if not t.check(node, f"missing tab: {tab}"):
            continue
        k.tap(node)
        time.sleep(0.6)
        s = k.screen()
        grid = s.one("symbol_grid")
        contents[tab] = [n["text"] for n in s.all(pkg=PKG) if grid and n["text"] and not n["id"].startswith("symbol_tab")
                         and grid["b"][1] <= n.center[1] <= grid["b"][3]]
        t.shot(f"tab-{tab}")
        t.check(contents[tab] or tab == "recent", f"the tab {tab} is empty")
    t.note("tabs", {tab: " ".join(x[:40]) for tab, x in contents.items()})
    k.tap("symbol_tab_back")
    time.sleep(0.6)
    t.check(not panel_open(k) and k.screen().one("soft_key_5", pkg=PKG), "back does not return to the keys")
    t.shot("back")
    k.open()
    k.type_word("hola")
    t.check(k.text().lower() == "hola", f"typing after the panel gives {k.text()!r}")


@test("features", feature="v6")
def symbol_panel_abc(k, t):
    """SYM in ABC mode."""
    symbols(k, t, "ABC")


@test("features", feature="v6")
def symbol_panel_123(k, t):
    """SYM in 123 mode."""
    symbols(k, t, "123")


@test("features", feature="v6")
def emoji_key_opens_smileys(k, t):
    """The smiley of the toolbar opens the smileys tab of the panel."""
    k.open()
    k.set_mode("T9")
    k.tap("soft_key_toolbar_show_emojis")
    ok = poll(lambda: panel_open(k), 2.5)
    t.shot()
    t.check(ok, f"no panel; the suggestion bar shows {k.words()[:8]}")
    if ok:
        s = k.screen()
        t.note("content", [n["text"] for n in s.all(pkg=PKG) if n["text"]][:40])
        t.check(any(n["text"] in "😀😃😄😁😆😅😂🙂😊" for n in s.all(pkg=PKG) if n["text"]), "no smileys in it")


def is_qwerty(k):
    s = k.screen()
    return bool(s.one("soft_key_letter_q", pkg=PKG)) and not s.one("soft_key_5", pkg=PKG)


@test("features")
def qwerty_typing(k, t):
    """Landscape: all letters, typed exactly as pressed, with suggestions, accents and predictions."""
    k.open()
    if k.lang() not in ("ES", ""):
        k.set_lang("ES")
    k.set_mode("T9")
    k.rotate(True)
    try:
        k.open()
        if not t.check(is_qwerty(k), "there is no QWERTY keyboard in landscape"):
            t.shot("missing")
            return
        s = k.screen()
        t.check(s.one("soft_key_letter_enie", pkg=PKG), "no ñ in Spanish")
        t.note("missing_keys", [c for c in "qwertyuiopasdfghjklñzxcvbnm,." if not s.one(QWERTY.get(c, f"soft_key_letter_{c}"), pkg=PKG)])
        t.check(not t.notes["missing_keys"], f"missing keys: {t.notes['missing_keys']}")
        t.shot("empty")

        out = {}
        k.write("hola")
        out["hola"] = [k.stable_words()[:6], k.text()]
        t.shot("word")
        t.check(k.text() == "Hola", f"typing hola: {k.text()!r}")
        t.check(all(plain(w).startswith("hola") for w in out["hola"][0]), f"suggestions for hola: {out['hola'][0]}")
        out["after hola"] = k.next_words()[:6]
        t.check(out["after hola"], "no next words after a space")
        t.shot("next")

        # exactly what is typed, quickly too
        for name, gap in (("normal", 130), ("fast", 60)):
            k.open()
            k.write("me gusta el pan con ajo y la xilografia", gap=gap)
            time.sleep(1.5)
            out[name] = k.text()
            t.check(k.text().lower() == "me gusta el pan con ajo y la xilografia", f"{name}: {k.text()!r}")

        # accents: from the suggestions and holding
        k.open(text="esta ")
        k.write("cancion")
        out["cancion"] = k.stable_words()[:5]
        node = next((n for n in k.screen().suggestions if n["text"].lower() == "canción"), None)
        if t.check(node, f"canción is not suggested: {out['cancion']}"):
            k.tap(node)
            time.sleep(0.6)
            t.check(k.text().rstrip() == "esta canción", f"tapping canción: {k.text()!r}")
        k.open(text="bebo ")
        k.write("caf")
        k.hold("soft_key_letter_e", 800)
        time.sleep(0.6)
        out["holding e"] = k.text()
        t.check(k.text() == "bebo café", f"holding e: {k.text()!r}")

        # deleting, and continuing a word that is already there
        for _ in range(2):
            k.tap("soft_key_qwerty_backspace")
            time.sleep(0.6)
        out["deleting"] = k.text()
        t.check(k.text() == "bebo ca", f"deleting: {k.text()!r}")
        k.write("ldo")
        k.stable_words()
        t.check(k.text() == "bebo caldo", f"continuing: {k.text()!r}")
        k.open(text="una casa")
        k.write("s")
        k.stable_words()
        out["continuing casa"] = [k.text(), k.words()[:5]]
        t.check(k.text() == "una casas", f"continuing casa: {k.text()!r}")

        # nothing after the cursor, so "Supr" must do nothing
        k.open(text="una casa")
        k.tap("soft_key_qwerty_forward_delete")
        time.sleep(0.4)
        t.check(k.text() == "una casa", f"Supr at the end: {k.text()!r}")

        # punctuation and Shift
        k.open(text="ya ")
        k.write("voy")
        k.stable_words()
        k.write(",")
        time.sleep(0.5)
        out["comma"] = k.text()
        t.check(k.text().startswith("ya voy,"), f"comma: {k.text()!r}")
        k.open(text="soy ")
        k.tap("soft_key_qwerty_shift")
        time.sleep(0.5)
        k.write("ana")
        k.stable_words()
        out["shift"] = k.text()
        t.check(k.text() == "soy Ana", f"Shift: {k.text()!r}")
        t.note("texts", out)
    finally:
        k.rotate(False)


@test("features")
def qwerty_switching(k, t):
    """From QWERTY to the numbers, the symbols and English; and T9 comes back in portrait."""
    k.open()
    if k.lang() not in ("ES", ""):
        k.set_lang("ES")
    k.set_mode("T9")
    k.press("4652")
    k.stable_words()
    k.rotate(True)
    try:
        t.check(poll(lambda: is_qwerty(k), 4), "rotating does not show the QWERTY keyboard")
        t.check(k.text().lower() == "hola", f"rotating changes the text to {k.text()!r}")
        k.open()
        k.write("tengo ")
        time.sleep(0.8)
        k.tap("soft_key_qwerty_digits")
        t.check(poll(lambda: k.screen().one("soft_key_5", pkg=PKG), 2), "123 does not show the numbers")
        time.sleep(0.4)
        t.shot("numbers")
        k.press("45")
        time.sleep(0.5)
        t.check(k.text().lower() == "tengo 45", f"numbers: {k.text()!r}")
        k.tap("soft_key_lf4")
        t.check(poll(lambda: is_qwerty(k), 2), "the letters do not come back after the numbers")

        k.tap("soft_key_qwerty_symbols")
        if t.check(poll(lambda: panel_open(k), 2.5), "SYM does not open the panel"):
            time.sleep(0.4)
            t.shot("symbols")
            k.tap("symbol_tab_back")
            time.sleep(0.6)
        t.check(is_qwerty(k) and not panel_open(k), "the letters do not come back after the symbols")

        k.open()
        k.write("if i write in en")
        t.note("english_with_spanish", k.stable_words()[:5])
        t.check("English" in t.notes["english_with_spanish"], f"English is not suggested: {t.notes['english_with_spanish']}")
        t.shot("two-languages")

        if k.lang():
            k.hold("soft_key_qwerty_space", 900)
            time.sleep(1.0)
            k.pick_in_dialog("EN")
            t.check(k.lang() == "EN", f"holding space: the language is {k.lang()!r}")
            t.check(not k.screen().one("soft_key_letter_enie", pkg=PKG), "there is ñ in English")
            k.wait_qwerty_words("the")
            k.open(text="i ")
            k.write("dont")
            t.note("dont", k.stable_words()[:5])
            t.check("don't" in t.notes["dont"], f"don't is not suggested: {t.notes['dont']}")
            t.shot("english")
            k.hold("soft_key_qwerty_space", 900)
            time.sleep(1.0)
            k.pick_in_dialog("ES")

        k.open()
        k.write("hol")
        k.stable_words()
        k.rotate(False)
        t.check(poll(lambda: k.screen().one("soft_key_5", pkg=PKG), 4), "T9 does not come back in portrait")
        t.check(k.text().lower() == "hol", f"rotating back changes the text to {k.text()!r}")
        t.shot("portrait")
        k.tap("soft_key_numpad_ok")
        t.check(poll(lambda: not k.screen().keyboard_shown, 3), "Hecho does not close the keyboard")
    finally:
        k.rotate(False)
    k.open()
    t.check(k.space(), "the keyboard does not come back in portrait")
    k.type_word("hola")
    t.check(k.text().lower() == "hola", f"T9 after QWERTY gives {k.text()!r}")


@test("features")
def predictions_survive_a_kill(k, t):
    """Android kills the keyboard right after it has learned its n-grams: are they still there afterwards?"""
    k.open()
    if k.lang() == "EN":
        k.set_lang("ES")
    shell(f"am force-stop {PKG}")
    shell(f"rm -f {DATA}/databases/tt9.mindreader.db*; sed -i '/mind_reader_factory_ngrams_revision/d' {PREFS_FILE}")
    time.sleep(2)
    select_ime()
    t.note("seconds_to_learn", k.wait_predictions())
    t.note("learned_rows_before_the_kill", {x: n for x, n in row_counts().items() if "mind_reader" in x and n})
    shell(f"kill -9 $(pidof {PKG})")
    mark = k.r.log.mark()
    time.sleep(3)
    select_ime()
    try:
        t.note("seconds_after_the_kill", k.wait_predictions(timeout=60))
    except AssertionError as e:
        t.check(False, f"after the kill: {e}")
        t.note("log", [x[31:] for x in k.r.log.since(mark, r"MindReader(Store)?: (Loaded|Factory|Imported|Aborting)")][-6:])
    t.shot()


# ---- update over the public release ----

@test("upgrade")
def old_release_in_use(k, t):
    """The current public release, installed and used for a while: English on, some text."""
    k.open()
    t.note("dictionary", k.wait_dictionary())
    enable_english_in_settings(k, t)
    k.open()
    for _ in range(3):
        for word in ("nos", "vemos", "casa"):
            k.type_word(word)
            k.next_words()
    t.shot("in-use")
    k.set_lang("EN")
    k.set_lang("ES")
    time.sleep(12)  # the keyboard saves what it learned in the background
    k.r.before_upgrade = {"prefs": read_prefs(), "rows": row_counts()}
    t.note("rows", {x: n for x, n in k.r.before_upgrade["rows"].items() if n})


@test("upgrade")
def install_over_old_release(k, t):
    """The new APK installs over the release and nothing is lost."""
    k.p.call("back")
    out = adb("install", "-r", str(k.r.args.apk), timeout=180)
    t.note("install", out[-300:])
    if not t.check("Success" in out, f"cannot update: {out[-300:]}"):
        return
    time.sleep(3)
    t.check(ime_selected(), "it is no longer the selected keyboard")
    before = k.r.before_upgrade
    prefs = read_prefs()
    changed = {x: [v, prefs.get(x)] for x, v in before["prefs"].items() if prefs.get(x) != v}
    rows = row_counts()
    lost = {x: [n, rows.get(x)] for x, n in before["rows"].items() if isinstance(n, int) and n > 0 and (rows.get(x) or 0) < n}
    t.note("changed_settings", changed)
    t.note("tables_with_fewer_rows", lost)
    t.check(not changed, f"settings changed: {changed}")
    t.check(not lost, f"data lost: {lost}")
    t.note("version", re.findall(r"version(?:Code|Name)=\S+", shell(f"dumpsys package {PKG}"))[:2])


@test("upgrade")
def works_after_upgrade(k, t):
    """After the update: typing, next word, languages."""
    k.open()
    t.shot()
    t.note("dictionary", k.wait_dictionary())
    t.note("keyboard", k.describe())
    seconds = k.wait_predictions()
    t.note("seconds_until_predictions", seconds)
    t.check(seconds <= 10, f"after the update nothing is proposed for {seconds} s")
    typing(k, t, ["hola"])
    r = probe(k, "estoy hasta ", "los", "huevos")
    t.note("hasta los", r)
    t.check(r["hits"], f"no \"huevos\" in {r['suggestions']}")
    k.open()
    first = k.lang()
    k.hold("soft_key_lf4")
    time.sleep(1.2)
    second = k.lang()
    t.note("languages", [first, second])
    t.check({first, second} == {"ES", "EN"}, f"holding the mode key: {first} -> {second}")
    k.set_lang("ES")


@test("upgrade", feature="v6")
def symbols_after_upgrade(k, t):
    """After the update: SYM."""
    symbols(k, t, "T9")


# ---- runner ----

class Runner:
    def __init__(self, args):
        self.args = args
        self.out = Path(args.out)
        (self.out / "shots").mkdir(parents=True, exist_ok=True)
        self.results = []
        self.started = time.time()
        self.log = None
        self.before_upgrade = None

    def screenshot(self, name):
        from PIL import Image
        import io
        try:
            raw = adb("exec-out", "screencap", "-p", binary=True, timeout=20)
            image = Image.open(io.BytesIO(raw)).convert("RGB")
            scale = 720 / min(image.size)
            image = image.resize((round(image.width * scale), round(image.height * scale)), Image.LANCZOS)
            image.quantize(192).save(self.out / "shots" / name, optimize=True)
        except Exception as e:
            print("   screenshot failed:", e)

    def prepare_device(self):
        adb("wait-for-device", timeout=120)
        adb("root")
        time.sleep(2)
        adb("wait-for-device", timeout=60)
        if shell("id -u") != "0":
            raise RuntimeError("the emulator has no root")
        for setting in ("global hide_error_dialogs 1", "secure show_ime_with_hard_keyboard 1", "global window_animation_scale 0",
                        "global transition_animation_scale 0", "global animator_duration_scale 0",
                        "system screen_off_timeout 1800000", "system accelerometer_rotation 0"):
            shell(f"settings put {setting}")
        shell("svc power stayon true")
        if shell("getprop persist.sys.locale") != "es-ES":
            shell("setprop persist.sys.locale es-ES; setprop ctl.restart zygote")
            time.sleep(8)
            poll(lambda: shell("getprop sys.boot_completed") == "1" and "Success" not in shell("pm path android") and shell("pm path android"), 120, 1)
            time.sleep(8)
        shell("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
        self.device = {
            "android": shell("getprop ro.build.version.release"), "api": shell("getprop ro.build.version.sdk"),
            "size": shell("wm size"), "density": shell("wm density"), "locale": shell("getprop persist.sys.locale"),
        }
        print(self.device)
        self.log = Logcat()
        print(adb("install", "-r", str(self.args.host), timeout=120, check=True))

    def install(self, apk):
        adb("uninstall", PKG)
        print(adb("install", str(apk), timeout=240, check=True))
        shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
        # The emulator claims to have physical number keys, so the keyboard would choose the tiny layout for
        # such phones. These are the defaults of a phone without keys; all the rest stays untouched.
        edit_prefs(pref_layout_type="4", pref_status_icon=False,
                   pref_log_level="3")  # debug messages in logcat
        poll(lambda: PKG in shell("ime list -a -s"), 20)
        time.sleep(2)  # Android deselects a keyboard some time after it was force-stopped
        if not select_ime():
            raise RuntimeError("the keyboard cannot be selected: " + shell("ime list -a -s"))

    def run(self):
        self.prepare_device()
        only = re.compile(self.args.only) if self.args.only else None
        probe_ = Probe()
        probe_.start()
        k = Keyboard(probe_)
        k.r = self
        for suite in self.args.suite.split(","):
            apk = self.args.old_apk if suite == "upgrade" else self.args.apk
            wanted = ("upgrade",) if suite == "upgrade" else ("setup", suite)
            tests = [x for x in TESTS if x["suite"] in wanted and (not only or only.search(x["name"]) or x["name"] in ("fresh_install_defaults", "predictions_ready", "enable_english_in_settings", "old_release_in_use", "install_over_old_release"))]
            if only and not any(only.search(x["name"]) for x in tests):
                self.write()
                continue
            try:
                self.install(apk)
            except Exception as e:
                self.results.append({"name": f"install_{suite}", "suite": suite, "feature": None, "status": "error",
                                     "doc": "Install the APK", "failures": [str(e)[-1500:]], "notes": {}, "shots": [], "seconds": 0})
                self.write()
                continue
            for i, entry in enumerate(tests):
                self.run_one({**entry, "suite": suite}, k)
                self.write()
                dead = [r for r in self.results if r["suite"] == suite and any("keyboard does not appear" in x for x in r["failures"])]
                if i == 3 and len(dead) == 4:
                    print("   the keyboard never appears: skipping the rest of the suite")
                    break
        probe_.stop()

    def run_one(self, entry, k):
        t = T(self, entry["name"])
        mark, start = self.log.mark(), time.time()
        print(f"-- {entry['name']}", flush=True)
        error = None
        try:
            entry["fn"](k, t)
        except AssertionError as e:
            t.failures.append(str(e))
        except Exception as e:
            error = traceback.format_exc()
            t.failures.append(f"{type(e).__name__}: {e}")
            self.revive(k)
        crashes = self.log.crashes(mark)
        if crashes:
            t.failures.insert(0, f"the keyboard crashed {len(crashes)} time(s)")
            t.notes["crashes"] = crashes
        if t.failures:
            t.shot("at-the-end")
            try:
                nodes = [n for n in k.screen().nodes if n["win"] == IME_WINDOW]
                (self.out / "dumps").mkdir(exist_ok=True)
                (self.out / "dumps" / f"{entry['name']}.json").write_text(json.dumps(
                    [{x: n[x] for x in ("id", "text", "desc", "cls", "b", "visible")} for n in nodes], ensure_ascii=False, indent=0))
            except Exception as e:
                print("   dump failed:", e)
        status = "error" if error else "fail" if t.failures else "pass"
        self.results.append({
            "name": entry["name"], "suite": entry["suite"], "feature": entry["feature"], "status": status, "doc": entry["doc"],
            "failures": t.failures, "traceback": error, "notes": t.notes, "shots": t.shots, "seconds": round(time.time() - start, 1),
        })
        print(f"   {status} ({self.results[-1]['seconds']} s) {'; '.join(t.failures)[:600]}", flush=True)

    @staticmethod
    def revive(k):
        """The probe may have died with the error: the next test gets a working one."""
        try:
            k.p.call("ping")
        except Exception:
            try:
                k.p.start()
            except Exception as e:
                print("   the probe is dead:", e)

    def write(self):
        report.write(self.out, {"sha": self.args.sha, "branch": self.args.branch, "device": getattr(self, "device", {}),
                                "seconds": round(time.time() - self.started)}, self.results)
        if self.log:
            keep = [x for x in self.log.since(0, r"tt9|AndroidRuntime|ANR in|Fatal signal|InputMethodManagerService") if "tt9probe" not in x]
            (self.out / "logcat.txt").write_text("\n".join(keep[-20000:]) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--host", required=True, type=Path)
    parser.add_argument("--old-apk", type=Path)
    parser.add_argument("--out", required=True)
    parser.add_argument("--suite", default="typing,features,upgrade", help="comma-separated")
    parser.add_argument("--only", help="regular expression on the test names")
    parser.add_argument("--sha", default="local")
    parser.add_argument("--branch", default="local")
    runner = Runner(parser.parse_args())
    try:
        runner.run()
    except Exception as e:
        traceback.print_exc()
        runner.results.append({"name": "harness", "suite": "-", "feature": None, "status": "error", "doc": "", "failures": [repr(e)],
                               "traceback": traceback.format_exc(), "notes": {}, "shots": [], "seconds": 0})
        runner.write()
        return 2
    return 0 if all(r["status"] == "pass" for r in runner.results) else 1


if __name__ == "__main__":
    sys.exit(main())
