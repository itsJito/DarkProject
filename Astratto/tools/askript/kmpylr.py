"""KMPYLR: reads mission scripts, writes main.ask.

    python kmpylr.py missions -o main.ask --commands commands.json [--text missions/text] [--list]

Give it a folder and it takes main.skript first, that's where the shared variables are, and then everybody else's.
Text in, tokens, commands, then two passes: the first finds where every label ends up, the second writes the numbers.
Every mistake in every file gets named with its line before it quits, nobody's fixing these one at a time.
The bytes are laid out in FORMAT.md. SERVELLO reads them, the Python one and the C++ one, and they have to agree.
The AstrattoSkriptExample files are what a script looks like. If one doesn't compile the way it is, this file's wrong and
not that one. Capitals don't matter anywhere, John writes timera and on.
Hoodie
"""
import argparse, difflib, json, re, struct, sys, zlib
from dataclasses import dataclass, field
from pathlib import Path

INT, FLOAT, VAR, TEXT, LABEL, LOCAL, VAR_OUT, LOCAL_OUT, ARRAY = 1, 2, 3, 4, 5, 6, 7, 8, 9
NOT, LOCALS = 0x8000, 1024
TIMERS = {"TIMERA": 0, "TIMERB": 1}                  # a script's own variables start after those two
CONSTS = {"NULL": 0, "TRUE": 1, "FALSE": 0, "ON": 1, "OFF": 0}
HERE = Path(__file__).resolve().parent
TOKEN = re.compile(r'''\s*(?:(-?\d+\.\d*\.?|-?\d+)(?![\w.])|([A-Za-z_]\w*:)(?!\S)|([$&]?[A-Za-z_]\w*(?:\.[A-Za-z]\w*)*(?:\[\w+\])?)|(\+\+|--|\+=@|-=@|=#|\+=|-=|\*=|/=|>=|<=|==|=|<|>|\+|-|\*|/)|([(){}])|(\S))''')
KINDS = [None, "number", "label", "word", "op", "mark", "bad"]
SETS = {"+=@": "add_timed", "-=@": "sub_timed", "=#": "convert", "+=": "add", "-=": "sub", "*=": "mul", "/=": "div", "+": "add", "-": "sub", "*": "mul", "/": "div"}
TESTS = {"=": "equal", "==": "equal", ">": "more", "<": "less", ">=": "at_least", "<=": "at_most"}
WORDS = {"IF", "ELSE", "ENDIF", "WHILE", "ENDWHILE", "REPEAT", "ENDREPEAT", "SWITCH", "CASE", "DEFAULT", "BREAK", "ENDSWITCH", "AND", "OR", "NOT", "VAR_INT", "VAR_FLOAT", "VAR_TEXT_LABEL", "LVAR_INT", "LVAR_FLOAT", "LVAR_TEXT_LABEL"}
DECLARES = {"VAR_INT", "VAR_FLOAT", "VAR_TEXT_LABEL", "LVAR_INT", "LVAR_FLOAT", "LVAR_TEXT_LABEL"}
UPPER = re.compile(r"[A-Z][A-Z0-9_]*")


class ScriptError(Exception):
    """Everything that's wrong, one a line."""


@dataclass
class Tok:
    kind: str
    text: str
    @property
    def big(self): return self.text.upper()

@dataclass
class Arg:
    kind: int
    value: object

@dataclass
class Label:
    name: str
    file: str
    line: int
    at: int = 0

@dataclass
class Command:
    name: str
    args: list
    file: str
    line: int
    negate: bool = False
    at: int = 0

@dataclass
class Block:
    word: str
    file: str
    line: int
    begin: str = ""
    end: str = ""
    other: str = ""
    count: list = field(default_factory=list)
    what: list = field(default_factory=list)     # SWITCH: what it's asking about
    open: bool = False                           # SWITCH: the CASE before this one never said BREAK

@dataclass
class Var:
    """slot: where its own ones start. None: everybody's."""
    name: str
    kind: str
    many: int
    slot: object
    where: str

@dataclass
class Script:
    items: list = field(default_factory=list)
    warnings: list = field(default_factory=list)
    later: dict = field(default_factory=dict)    # what the game hasn't got yet, and who wants it
    code: bytes = b""
    most: int = 0                                # how many of its own the biggest script has


def table(*paths):
    """The engine's commands plus the game's. Two commands on one number is somebody's typo, so it stops here."""
    out, seen = {}, {}
    for p in (HERE / "opcodes.json", *paths):
        for name, d in json.loads(Path(p).read_text(encoding="utf-8")).items():
            if name.startswith("_"): continue
            code = int(d["code"], 16)
            if name in out: raise ScriptError(f"{p}: {name} is in there twice")
            if code in seen: raise ScriptError(f"{p}: {name} and {seen[code]} both want {code:04X}")
            if p != HERE / "opcodes.json" and not 0x100 <= code < NOT: raise ScriptError(f"{p}: {name} has {code:04X}, a game's commands go from 0100 to 7FFF")
            if p != HERE / "opcodes.json" and name in WORDS: raise ScriptError(f"{p}: {name} means something already")
            for a in [a for l in [d["args"], *d.get("also", [])] for a in l]:
                if a not in ("value", "out", "text", "key", "label", "var", "mission", "rest", "name", "watch") and a not in words(*paths): raise ScriptError(f"{p}: {name} wants a {a} and there's no list of those")
            out[name] = dict(d, code=code); seen[code] = name
    return out

def constants(*paths):
    out = dict(CONSTS)
    for p in paths: out.update(json.loads(Path(p).read_text(encoding="utf-8")).get("_constants", {}))
    return out

def words(*paths):
    """Lists of names: a command that wants a WEAPONTYPE only takes one of those."""
    out = {}
    for p in paths:
        for n, l in json.loads(Path(p).read_text(encoding="utf-8")).get("_words", {}).items(): out[n] = out.get(n, []) + l
    return out

def lines(folder):
    """What's under every key, a line each. The game gets these next to main.ask: the bytecode only ever says which one."""
    out, k = {}, None
    for f in sorted(Path(folder).glob("*.txt")):
        k = None
        for line in f.read_text(encoding="utf-8-sig").splitlines():
            m = re.fullmatch(r"\[(\w+)\]\s*", line)
            if m: k = m[1].upper(); out[k] = ""
            elif k and line.strip(): out[k] = (out[k] + " " + line.strip()).strip()
    return out

def keys(folder):
    """Every line anybody can say: [INTB_A] and under it what it says, up to the next one."""
    out = {}
    for f in sorted(Path(folder).glob("*.txt")):
        for n, line in enumerate(f.read_text(encoding="utf-8-sig").splitlines(), 1):
            m = re.fullmatch(r"\[(\w+)\]\s*", line)
            if not m: continue
            if m[1].upper() in out: raise ScriptError(f"{f.name}:{n}: {m[1]} is already at {out[m[1].upper()]}")
            out[m[1].upper()] = f"{f.name}:{n}"
    return out


# ---------------------------------------------------------------- lexer
def bare(text):
    """Takes the comments out and leaves the lines where they were."""
    return re.sub(r"//[^\n]*|/\*.*?\*/", lambda m: "\n" * m[0].count("\n") or " ", text, flags=re.S)

def lex(line):
    toks, i, line = [], 0, line.rstrip()
    while i < len(line):
        m = TOKEN.match(line, i); i = m.end(); toks.append(Tok(KINDS[m.lastindex], m[m.lastindex]))
    return toks


# ---------------------------------------------------------------- parser
class Parser:
    def __init__(self, commands, consts, texts=None, lists=None):
        self.commands, self.consts, self.texts, self.lists, self.spelled = commands, consts, texts, lists or {}, {}
        self.errors, self.out, self.blocks, self.made = [], Script(), [], 0
        self.globals, self.written, self.read, self.locals, self.scopes = {}, {}, {}, None, {}   # name: where it was first seen

    def wrong(self, file, line, what): self.errors.append(f"{file}:{line}: {what}")
    def name(self, t): return self.spelled.setdefault(t.lower(), t)   # however it was written the first time
    def label(self): self.made += 1; return f"#{self.made}"
    def put(self, name, args, file, n, negate=False): self.out.items.append(Command(name, args, file, n, negate))

    def look(self, path, name):
        """First time through: only who's declared. A variable's there for the whole { }, wherever in it somebody wrote it down."""
        rows = [(n, lex(l)) for n, l in enumerate(bare(Path(path).read_text(encoding="utf-8-sig", errors="replace")).splitlines(), 1)]; rows = [r for r in rows if r[1]]; self.locals = None; self.scopes[name] = []
        for n, toks in rows:
            w = toks[0].big
            if w == "{" and self.locals is None: self.locals = {}; self.scopes[name].append(self.locals)
            elif w == "}": self.locals = None
            elif w in DECLARES: self.declare(w, toks[1:], name, n)
        self.locals = None; return rows, name

    def file(self, rows, name):
        self.locals = None; i = 0; braces = iter(self.scopes[name]); self.scope = lambda: next(braces, {})
        while i < len(rows):
            n, toks = rows[i]; i += 1
            bad = next((t for t in toks if t.kind == "bad"), None)
            if bad: self.wrong(name, n, f"can't read this from {bad.text!r} on" + (". Texts go in missions/text and get called by their name" if bad.text == '"' else "")); continue
            if toks[0].big in ("IF", "WHILE"):                         # the questions go on for as long as lines start with AND or OR
                asks = [(n, toks[1:])]; joins = []
                while i < len(rows) and rows[i][1][0].big in ("AND", "OR"): joins.append(rows[i][1][0].big); asks.append((rows[i][0], rows[i][1][1:])); i += 1
                self.ask(toks[0].big, asks, joins, name, n)
            else: self.line(toks, name, n)
        for b in self.blocks: self.wrong(b.file, b.line, f"{b.word} never gets closed")
        self.blocks = []

    def ask(self, word, asks, joins, file, n):
        b = Block(word, file, n, self.label(), self.label(), self.label()); self.blocks.append(b)
        if word == "WHILE": self.out.items.append(Label(b.begin, file, n))
        if len(set(joins)) > 1: self.wrong(file, n, "AND and OR don't mix, put one of them in an IF of its own"); return
        if len(asks) > 8: self.wrong(file, n, f"{len(asks)} questions, 8 is the most"); return
        self.put("if", [Arg(INT, (20 if "OR" in joins else 0) + len(asks) - 1)], file, n)
        for line, toks in asks: self.question(toks, file, line)
        self.put("unless", [Arg(LABEL, b.other if word == "IF" else b.end)], file, n)

    def question(self, toks, file, n):
        negate = bool(toks) and toks[0].big == "NOT"
        if negate: toks = toks[1:]
        if not toks: self.wrong(file, n, "nothing's being asked here"); return
        if len(toks) == 3 and toks[1].kind == "op":
            if toks[1].text not in TESTS: self.wrong(file, n, f"{toks[1].text} isn't a question. = < > <= >= are, and NOT goes in front"); return
            a, c = self.value(toks[0], file, n), self.value(toks[2], file, n)
            if a and c: self.put(TESTS[toks[1].text], [a, c], file, n, negate)
            return
        if len(toks) == 1 and toks[0].big in ("TRUE", "FALSE"): self.put("equal", [Arg(INT, 1), Arg(INT, self.consts[toks[0].big])], file, n, negate); return
        self.command(toks, file, n, negate, True)

    def close(self, word, opens, file, n):
        if not self.blocks or self.blocks[-1].word not in opens:
            self.wrong(file, n, f"{word} and no {opens[0]} open" + (f", the {self.blocks[-1].word} from line {self.blocks[-1].line} is" if self.blocks else "")); return None
        return self.blocks.pop()

    def line(self, toks, file, n):
        first, items = toks[0], self.out.items
        if first.kind == "label":
            if len(toks) > 1: self.wrong(file, n, f"{first.text} gets a line to itself"); return
            items.append(Label(self.name(first.text[:-1]), file, n)); return
        w = first.big
        if w in ("{", "}"):
            if len(toks) > 1: self.wrong(file, n, f"{w} gets a line to itself"); return
            if w == "{":
                if self.locals is not None: self.wrong(file, n, "one { at a time"); return
                self.blocks.append(Block("{", file, n)); self.locals = self.scope()
            elif self.close("}", ("{",), file, n): self.locals = None
            return
        if w in ("ELSE", "ENDIF", "ENDWHILE", "ENDREPEAT"):
            if len(toks) > 1: self.wrong(file, n, f"{w} gets a line to itself"); return
            b = self.close(w, {"ELSE": ("IF",), "ENDIF": ("IF", "ELSE"), "ENDWHILE": ("WHILE",), "ENDREPEAT": ("REPEAT",)}[w], file, n)
            if b is None: return
            if w == "ELSE": self.put("GOTO", [Arg(LABEL, b.end)], file, n); items.append(Label(b.other, file, n)); b.word = "ELSE"; self.blocks.append(b)
            elif w == "ENDIF":
                if b.word == "IF": items.append(Label(b.other, file, n))
                items.append(Label(b.end, file, n))
            elif w == "ENDWHILE": self.put("GOTO", [Arg(LABEL, b.begin)], file, n); items.append(Label(b.end, file, n))
            elif b.count: v, most = b.count; self.put("add", [v, Arg(INT, 1)], file, n); self.put("GOTO", [Arg(LABEL, b.begin)], file, n); items.append(Label(b.end, file, n))
            return
        if w == "REPEAT":                                               # REPEAT 5 i: i goes 0 1 2 3 4
            b = Block("REPEAT", file, n, self.label(), self.label()); self.blocks.append(b)
            if len(toks) != 3: self.wrong(file, n, "REPEAT takes how often and a variable to count in: REPEAT 5 i"); return
            most, v = self.value(toks[1], file, n), self.variable(toks[2], file, n)
            if most and v: b.count = [v, most]; self.put("set", [v, Arg(INT, 0)], file, n); items.append(Label(b.begin, file, n)); self.put("if", [Arg(INT, 0)], file, n); self.put("less", [v, most], file, n); self.put("unless", [Arg(LABEL, b.end)], file, n)
            return
        if w in ("SWITCH", "CASE", "DEFAULT", "BREAK", "ENDSWITCH"): self.switch(w, toks, file, n); return
        if w in DECLARES: return                                        # look() took care of those
        if w in ("AND", "OR", "NOT"): self.wrong(file, n, f"{w} belongs right under an IF or a WHILE"); return
        if any(t.kind == "op" for t in toks): self.sums(toks, file, n); return
        if first.kind != "word": self.wrong(file, n, f"a line doesn't start with {first.text}"); return
        self.command(toks, file, n, False, False)

    def switch(self, w, toks, file, n):
        items = self.out.items; top = self.blocks[-1] if self.blocks else None
        if len(toks) != (2 if w in ("SWITCH", "CASE") else 1): self.wrong(file, n, f"{w} takes one thing" if w in ("SWITCH", "CASE") else f"{w} gets a line to itself"); return
        if w == "SWITCH":
            b = Block("SWITCH", file, n, "", self.label(), self.label()); self.blocks.append(b); v = self.value(toks[1], file, n); b.what = [v] if v else []; b.begin = ""; return
        if w == "BREAK":                                                # gets out of whatever's closest
            b = next((b for b in reversed(self.blocks) if b.word in ("SWITCH", "WHILE", "REPEAT")), None)
            if b is None: self.wrong(file, n, "BREAK and nothing to get out of"); return
            self.put("GOTO", [Arg(LABEL, b.end)], file, n)
            if b is top: b.open = False
            return
        if w == "ENDSWITCH":
            b = self.close(w, ("SWITCH",), file, n)
            if b is None: return
            if b.open and b.begin: self.put("GOTO", [Arg(LABEL, b.end)], file, n)
            items.append(Label(b.other, file, n))
            if b.begin: self.put("GOTO", [Arg(LABEL, b.begin)], file, n)
            items.append(Label(b.end, file, n)); return
        if top is None or top.word != "SWITCH": self.wrong(file, n, f"{w} belongs in a SWITCH" + (f", and the {top.word} from line {top.line} is still open" if top else "")); return
        body = self.label()
        if top.open: self.put("GOTO", [Arg(LABEL, body)], file, n)      # two CASEs on one answer, or one that runs on into the next
        items.append(Label(top.other, file, n)); top.other = self.label(); top.open = True
        if w == "DEFAULT":
            if top.begin: self.wrong(file, n, "one DEFAULT's enough")
            top.begin = body; self.put("GOTO", [Arg(LABEL, top.other)], file, n)
        else:
            x = self.value(toks[1], file, n)
            if x and top.what: self.put("if", [Arg(INT, 0)], file, n); self.put("equal", [top.what[0], x], file, n); self.put("unless", [Arg(LABEL, top.other)], file, n)
        items.append(Label(body, file, n))

    def free(self, t): return t.kind == "word" and t.text[0] != "&" and "." not in t.text and not (t.big in self.consts or t.big in self.commands or t.big in WORDS or t.big in TIMERS)

    def declare(self, w, toks, file, n):
        mine = w[0] == "L"; kind = w.split("_", 1)[1]
        if mine and self.locals is None: self.wrong(file, n, f"{w} only works between {{ and }}"); return
        if not toks: self.wrong(file, n, f"{w} and no names"); return
        for t in toks:
            m = re.fullmatch(r"\$?(\w+?)(?:\[(\d+)\])?", t.text)
            if not self.free(t) or m is None or m[1].upper() in self.commands: self.wrong(file, n, f"a variable can't be called {t.text}"); continue
            if m[2] is not None and not 1 <= int(m[2]) <= LOCALS: self.wrong(file, n, f"{t.text}: from 1 to {LOCALS} of them"); continue
            if t.text[0] == "$" and kind != "TEXT_LABEL": self.wrong(file, n, f"{t.text} is for text, that's a {w[:-len(kind)]}TEXT_LABEL"); continue
            v = self.name(m[1]); many = int(m[2]) if m[2] else 0; all_ = self.locals if mine else self.globals
            if v in all_: self.wrong(file, n, f"{t.text} is already at {all_[v].where}"); continue
            at = 2 + sum(max(1, x.many) for x in all_.values()) if mine else None
            if mine and at - 2 + max(1, many) > LOCALS: self.wrong(file, n, f"{LOCALS} of its own is the most a script gets"); continue
            all_[v] = Var(v, kind, many, at, f"{file}:{n}")
            if mine: self.out.most = max(self.out.most, at - 2 + max(1, many))

    def known(self, t):
        """The variable this is about, if somebody declared it."""
        if t.kind != "word" or t.text[0] == "&": return None
        v = self.spelled.get(t.text.lstrip("$").split("[")[0].lower()); return (self.locals or {}).get(v) or self.globals.get(v)
    def slot(self, t, file, n):
        """Where a variable is: its own or everybody's, one or one of many."""
        m = re.fullmatch(r"(\$?)(\w+)(?:\[(\w+)\])?", t.text); v = self.name(m[2]); d = self.known(t)
        if d is None and (m[3] or m[1]): self.wrong(file, n, f"nobody declared {m[1]}{m[2]}" + (", and one with [ ] has to be: VAR_INT " + m[2] + "[8]" if m[3] else "")); return None
        if d is None: return Arg(VAR, v)
        if m[1] and d.kind != "TEXT_LABEL": self.wrong(file, n, f"{t.text} isn't text, it's from {d.where}"); return None
        if bool(d.many) != (m[3] is not None): self.wrong(file, n, f"{m[2]} is {d.many} of them, which one?" if d.many else f"there's one {m[2]}, not a row of them"); return None
        if not d.many: return Arg(VAR, v) if d.slot is None else Arg(LOCAL, d.slot)
        if m[3].isdigit():
            i = int(m[3])
            if i >= d.many: self.wrong(file, n, f"{t.text}: {d.many} of them, so 0 to {d.many - 1}"); return None
            return Arg(VAR, f"{v}[{i}]") if d.slot is None else Arg(LOCAL, d.slot + i)
        i = self.value(Tok("word", m[3]), file, n)
        if i is None: return None
        if i.kind not in (VAR, LOCAL): self.wrong(file, n, f"{t.text}: the number goes in there, or a variable"); return None
        return Arg(ARRAY, (d.slot is not None, i.kind == LOCAL, False, f"{v}[0]" if d.slot is None else d.slot, i.value, d.many))

    def sums(self, toks, file, n):
        t = [x.text for x in toks]
        if len(t) == 2 and t[0] in ("++", "--"): t = [t[1], t[0]]; toks = [toks[1], toks[0]]
        if len(t) == 2 and t[1] in ("++", "--"):
            v = self.variable(toks[0], file, n)
            if v: self.put("add" if t[1] == "++" else "sub", [v, Arg(INT, 1)], file, n)
            return
        if len(t) == 3 and (t[1] == "=" or t[1] in SETS and len(t[1]) > 1):
            v, x = self.variable(toks[0], file, n), self.text(toks[0], toks[2], file, n) if t[1] == "=" else self.value(toks[2], file, n)
            if not (v and x): return
            op = "set" if t[1] == "=" else SETS[t[1]]; d = self.known(toks[0])
            if op == "convert":
                if d is None or d.kind == "TEXT_LABEL": self.wrong(file, n, f"=# goes by what {t[0]} was declared as, and nobody did"); return
                op = "to_float" if d.kind == "FLOAT" else "to_int"
            self.put(op, [v, self.like(toks[0], x)], file, n); return
        if len(t) == 5 and t[1] == "=" and t[3] in ("+", "-", "*", "/"):  # a = b + c
            v, x, y = self.variable(toks[0], file, n), self.value(toks[2], file, n), self.value(toks[4], file, n)
            if not (v and x and y): return
            if y == v and x != v:
                if t[3] in "+*": x, y = y, x
                else: self.wrong(file, n, f"{t[0]} gets overwritten before it's used, put it in another variable first"); return
            if x != v: self.put("set", [v, self.like(toks[0], x)], file, n)
            self.put(SETS[t[3]], [v, self.like(toks[0], y)], file, n); return
        self.wrong(file, n, "sums go a = b, a += b, a ++ or a = b + c, one a line")

    def like(self, t, x):
        """health = 5 on a VAR_FLOAT means 5.0, or half of it's nothing."""
        d = self.known(t); return Arg(FLOAT, float(x.value)) if d and d.kind == "FLOAT" and x.kind == INT else x
    def text(self, to, t, file, n):
        """What goes in a variable. $line = INTB_A and $line = &INTB_A put a line in, sound = SOUND_X a sound."""
        d = self.known(to)
        if t.kind == "word" and t.text[0] == "&": return Arg(TEXT, t.text[1:].upper())
        if to.text[0] == "$" and t.kind == "word" and t.text[0] != "$" and not self.known(t): return self.key(t, file, n)
        if d and d.kind == "TEXT_LABEL" and not ((x := self.known(t)) and x.kind == "TEXT_LABEL"): self.wrong(file, n, f"{to.text} only takes text"); return None
        return self.value(t, file, n)
    def key(self, t, file, n):
        k = t.big.lstrip("&")
        if self.texts is None or k in self.texts: return Arg(TEXT, k)
        near = difflib.get_close_matches(k, self.texts, 1); self.wrong(file, n, f"no text is called {t.text}" + (f", you mean {near[0]}?" if near else "")); return None

    def variable(self, t, file, n):
        """Something that gets a value put in it. Nobody has to declare one: put something in it and it's there, for everybody."""
        if t.big in TIMERS: return Arg(LOCAL, TIMERS[t.big])
        if not self.free(t): self.wrong(file, n, f"{t.text} isn't a variable"); return None
        a = self.slot(t, file, n)
        if a and a.kind == VAR: self.written.setdefault(a.value, (file, n))
        return a
    def value(self, t, file, n):
        if t.kind == "number":
            if "." in t.text: return Arg(FLOAT, float(t.text.rstrip(".") if t.text.count(".") > 1 else t.text))
            if -2**31 <= int(t.text) < 2**31: return Arg(INT, int(t.text))
            self.wrong(file, n, f"{t.text} is too big"); return None
        if t.big in self.consts: v = self.consts[t.big]; return Arg(FLOAT if isinstance(v, float) else INT, v)
        if t.big in TIMERS: return Arg(LOCAL, TIMERS[t.big])
        if t.kind == "word" and t.big.startswith("SOUND_") and not self.known(t): return Arg(TEXT, t.big)
        if not self.free(t): self.wrong(file, n, f"wanted a number or a variable where it says {t.text}"); return None
        a = self.slot(t, file, n)
        if a and a.kind == VAR and not self.known(t): self.read.setdefault(a.value, (file, n))
        return a

    def command(self, toks, file, n, negate, asked):
        name = toks[0].big; d = self.commands.get(name)
        if d is None:
            near = difflib.get_close_matches(name, [c for c in self.commands if c.isupper()], 1, .75)
            self.wrong(file, n, f"nobody knows {name}" + (f", you mean {near[0]}?" if near else "")); return
        if asked and not d.get("cond"): self.wrong(file, n, f"{name} isn't a question"); return
        if d.get("cond") and not asked and not d.get("either"): self.wrong(file, n, f"{name} is a question, it goes after IF or WHILE"); return
        toks = [t for t in toks[1:] if t.text not in ("(", ")")]; want = d["args"]; rest = want[-1:] == ["rest"]
        if want == ["mission"]: want = []
        if len(toks) != len(want): want = next((l for l in d.get("also", []) if len(l) == len(toks)), want)
        if rest: want = want[:-1] + ["value"] * (len(toks) - len(want) + 1)
        if len(toks) != len(want): self.wrong(file, n, f"{name} takes {len(want)}: {' '.join(want) or 'nothing'}. This has {len(toks)}"); return
        if len(want) > 16: self.wrong(file, n, "16 is the most"); return
        out = []
        for w, t in zip(want, toks):
            a = None
            if w == "value": a = self.value(t, file, n)
            elif w == "out":
                a = self.variable(t, file, n)
                if a and d["code"] >= 0x100: a = Arg(ARRAY, (*a.value[:2], True, *a.value[3:])) if a.kind == ARRAY else Arg(VAR_OUT if a.kind == VAR else LOCAL_OUT, a.value)
            elif w == "name" and (t.kind == "number" or t.big in self.consts or self.known(t)): a = self.value(t, file, n)
            elif w == "watch":                                          # the game keeps an eye on this one, so it gets told which and not how much
                v = self.known(t); a = self.slot(t, file, n)
                if a and (v is None or a.kind != VAR): self.wrong(file, n, f"{name} only works on a VAR_INT, one of everybody's"); a = None
                elif a: a = Arg(TEXT, a.value)
            elif t.kind != "word": self.wrong(file, n, f"{name} wants a {w} where it says {t.text}")
            elif w == "label": a = Arg(LABEL, self.name(t.text))
            elif w == "key": a = self.value(t, file, n) if t.text[0] == "$" else self.key(t, file, n)
            elif w in ("text", "name"): a = Arg(TEXT, t.text.lower() if d["code"] in (0x63, 0x64) else t.text)
            elif t.big in self.lists[w]: a = Arg(TEXT, t.big)
            elif self.known(t): a = self.value(t, file, n)
            else: near = difflib.get_close_matches(t.big, self.lists[w], 1); self.wrong(file, n, f"{t.text} isn't a {w}" + (f", you mean {near[0]}?" if near else ""))
            if a is None: return
            out.append(a)
        if d.get("later"): self.out.later.setdefault(d["later"], []).append(f"{file}:{n}")
        if name == "GENERATE_RANDOM_INT_IN_RANGE": out = [out[2], out[0], out[1]]
        self.put(name, out, file, n, negate)


# ---------------------------------------------------------------- compiler
def size(c): return 2 + sum(5 if a.kind in (INT, FLOAT, LABEL) else 8 if a.kind == ARRAY else 3 for a in c.args) + 1

def files(path):
    path = Path(path)
    if path.is_file(): return [(path, path.name)]
    all_ = sorted(path.rglob("*.skript"), key=lambda p: (p != path / "main.skript", p.relative_to(path).as_posix()))
    return [(p, p.relative_to(path).as_posix()) for p in all_]

def compile_file(path, *tables, more=(), text=None):
    commands = table(*tables); p = Parser(commands, constants(*tables), keys(text) if text else None, words(*tables))
    for f in [p.look(*x) for q in (path, *more) for x in files(q)]: p.file(*f)
    s = p.out; missions(s, p)
    for v, (f, n) in p.read.items():
        if v not in p.written and v not in p.globals:
            near = difflib.get_close_matches(v, list(p.written) + list(p.globals), 1); p.wrong(f, n, f"nothing ever goes in {v}" + (f", you mean {near[0]}?" if near else ""))
    # pass one: where does everything land
    at, labels = 0, {}
    for i in s.items:
        i.at = at
        if isinstance(i, Label):
            if i.name in labels: p.wrong(i.file, i.line, f"{i.name}: is already at {labels[i.name].file}:{labels[i.name].line}")
            else: labels[i.name] = i
        else: at += size(i)
    # pass two: numbers
    every = [n for v in p.globals.values() for n in ([f"{v.name}[{i}]" for i in range(v.many)] or [v.name])]   # a row of them has to be in a row
    names, texts, code, lines = {n: k for k, n in enumerate(every)}, {}, bytearray(), []
    sources = {f: n for n, f in enumerate(dict.fromkeys(i.file for i in s.items))}
    for i in s.items:
        if isinstance(i, Label): continue
        lines.append((i.at, sources[i.file], i.line)); code += struct.pack("<H", commands[i.name]["code"] | (NOT if i.negate else 0))
        for a in i.args:
            if a.kind == LABEL:
                if a.value not in labels:
                    near = difflib.get_close_matches(a.value, [l for l in labels if l[0] != "#"], 1)
                    p.wrong(i.file, i.line, f"there's no {a.value}:" + (f", you mean {near[0]}?" if near else "")); continue
                code += struct.pack("<BI", LABEL, labels[a.value].at)
            elif a.kind == INT: code += struct.pack("<Bi", INT, a.value)
            elif a.kind == FLOAT: code += struct.pack("<Bf", FLOAT, a.value)
            elif a.kind == ARRAY:
                mine, by, out, base, i, many = a.value; code += struct.pack("<BBHHH", ARRAY, mine | by << 1 | out << 2, base if mine else names[base], i if by else names.setdefault(i, len(names)), many)
            elif a.kind in (LOCAL, LOCAL_OUT): code += struct.pack("<BH", a.kind, a.value)
            else:
                pool = texts if a.kind == TEXT else names
                code += struct.pack("<BH", a.kind, pool.setdefault(a.value, len(pool)))
        code.append(0)
    if not p.errors and not code: p.errors.append(f"{path}: there's nothing in it")
    if len(names) > 65535 or len(texts) > 65535: p.errors.append("more than 65535 variables or texts")
    if p.errors: raise ScriptError("\n".join(p.errors))
    s.warnings = paths(s, labels, commands)
    said = {n: l for n, l in labels.items() if n[0] != "#"}
    body = bytearray(struct.pack("<HHHHHII", len(names), len(texts), len(said), len(sources), s.most, len(lines), len(code)))
    for pool in (names, texts):
        for n in pool: body += word(n)
    begins = {i.at for i in s.items if isinstance(i, Command) and i.name == "MISSION_START"}
    for n, l in said.items(): body += struct.pack("<IB", l.at, l.at in begins) + word(n)
    for f in sources: body += word(f)
    for l in lines: body += struct.pack("<IHI", *l)
    body += code
    s.code = b"ASK2" + struct.pack("<I", zlib.crc32(body)) + bytes(body)
    return s

def word(s):
    b = s.encode("utf-8")
    if len(b) > 65535: raise ScriptError("a name longer than 65535 bytes, that's a book")
    return struct.pack("<H", len(b)) + b

def named(s, k):
    """No SCRIPT_NAME up front: it can be in the first thing the mission goes and does."""
    go = next((i for i in s.items[k + 1:] if isinstance(i, Command) and i.name in ("GOSUB", "MISSION_END")), None)
    if go is None or go.name != "GOSUB": return ""
    at = next((n for n, i in enumerate(s.items) if isinstance(i, Label) and i.name == go.args[0].value), len(s.items))
    for i in s.items[at:]:
        if isinstance(i, Command) and i.name in ("SCRIPT_NAME", "RETURN", "MISSION_START"): return i.args[0].value if i.name == "SCRIPT_NAME" else ""
    return ""

def missions(s, p):
    """A mission goes by its SCRIPT_NAME, or by the label under MISSION_START if it hasn't got one, and the game can start it by either.
    Both get put in front of the MISSION_START, so wherever it's started from the game hears about it."""
    k = 0; name = ""; have = {i.name for i in s.items if isinstance(i, Label)}
    while k < len(s.items):
        i = s.items[k]
        if isinstance(i, Command) and i.name == "MISSION_START":
            name = ""
            if k + 1 < len(s.items) and isinstance(s.items[k + 1], Label) and s.items[k + 1].file == i.file: s.items[k], s.items[k + 1] = s.items[k + 1], i; k += 1; name = s.items[k - 1].name
            for q in s.items[k + 1:]:
                if q.file != i.file or isinstance(q, Command) and q.name in ("MISSION_START", "MISSION_END"): break
                if isinstance(q, Command) and q.name == "SCRIPT_NAME": name = q.args[0].value; break
            else: q = None
            if q is None or not (isinstance(q, Command) and q.name == "SCRIPT_NAME"): name = named(s, k) or name
            if not name: p.wrong(i.file, i.line, "MISSION_START needs a SCRIPT_NAME or a label: under it"); return
            if p.name(name) not in have: s.items.insert(k, Label(p.name(name), i.file, i.line)); k += 1
            i.args = [Arg(TEXT, name)]
        elif isinstance(i, Command) and i.name in ("MISSION_HAS_FINISHED", "MISSION_HAS_FAILED"):
            if not name: p.wrong(i.file, i.line, f"{i.name} and no MISSION_START before it")
            i.args = [Arg(TEXT, name)]
        k += 1

def paths(s, labels, commands):
    """Walks every way through the script. These compile fine and bite you later, so they're warnings."""
    cmds = [i for i in s.items if isinstance(i, Command)]; where = {c.at: k for k, c in enumerate(cmds)}; out = []
    if not cmds: return out
    to = lambda c: where.get(labels[c.args[0].value].at) if c.args and c.args[0].kind == LABEL else None
    ends = ("TERMINATE_THIS_SCRIPT", "MISSION_END", "RETURN")
    sure = {}                                                       # WHILE TRUE only stops from the inside
    for k, c in enumerate(cmds):
        if c.name == "unless" and k > 1 and cmds[k - 2].name == "if" and cmds[k - 1].name == "equal" and all(a.kind == INT for a in cmds[k - 1].args): sure[k] = (cmds[k - 1].args[0].value == cmds[k - 1].args[1].value) != cmds[k - 1].negate
    def after(k):
        c = cmds[k]
        if c.name in ends: return []
        if c.name == "GOTO": return [to(c)]
        if k in sure: return [k + 1 if sure[k] else to(c)]
        return [k + 1] + ([to(c)] if c.name == "unless" else [])
    begin = {to(c) for c in cmds if c.name == "START_NEW_SCRIPT"} | {k for k, c in enumerate(cmds) if c.name == "MISSION_START"} | {k for k in (where.get(l.at) for l in labels.values()) if k is not None and cmds[k].name == "SCRIPT_NAME"} | {0}   # a label right on a SCRIPT_NAME is somewhere the game starts one
    def reach(todo):
        seen, todo = set(), list(todo)
        while todo:
            k = todo.pop()
            if k is None or k in seen or k >= len(cmds):
                if k is None or k == len(cmds): seen.add(len(cmds))
                continue
            seen.add(k); todo += after(k)
        return seen
    top = reach(begin); sub = reach({to(c) for c in cmds if c.name == "GOSUB"}); ever = top | sub
    for k in sorted(top):
        if k < len(cmds) and cmds[k].name == "RETURN": out.append(f"{cmds[k].file}:{cmds[k].line}: a script can walk into this RETURN without a GOSUB, and then it's got nowhere to go")
    if len(cmds) in ever: out.append(f"{cmds[-1].file}:{cmds[-1].line}: a script can run off the end here, it needs a GOTO, RETURN, MISSION_END or TERMINATE_THIS_SCRIPT")
    for k, c in enumerate(cmds):
        if k in ever or not (k == 0 or k - 1 in ever): continue
        if k and cmds[k - 1].name in ("MISSION_END", "RETURN", "GOTO") and (c.name == "RETURN" or cmds[k - 1].name == "MISSION_END") or c.name == "GOTO" and labels[c.args[0].value].name[0] == "#": continue   # John closes his files with one, sometimes two, and an IF makes the other. What's between MISSION_END and the first label never runs, it's only there to say what's what
        out.append(f"{c.file}:{c.line}: nothing ever gets here")
    # a loop nobody waits in stops the script dead: peel off everything that isn't in a loop, what's left is one
    stops = lambda k: cmds[k].name == "WAIT" or commands[cmds[k].name].get("holds")
    left = {k: [n for n in after(k) if n is not None and n < len(cmds) and not stops(n)] for k in ever if k < len(cmds) and not stops(k)}
    counted = {labels[c.args[0].value].at for c, d in zip(cmds[1:], cmds) if c.name == "GOTO" and c.args[0].value[0] == "#" and d.name == "add" and d.line == c.line}
    for k in list(left):                                            # so does a WHILE that changes what it's asking about
        c = cmds[k]; b = to(c) if c.name == "GOTO" else None
        if b is None or b >= k or cmds[b].name != "if": continue
        what = [a for q in cmds[b + 1:b + 2 + cmds[b].args[0].value % 20] for a in q.args if a.kind in (VAR, LOCAL)] + [Arg(LOCAL if a.value[1] else VAR, a.value[4]) for q in cmds[b + 1:b + 2 + cmds[b].args[0].value % 20] for a in q.args if a.kind == ARRAY]
        if any(q.name in ("set", *SETS.values()) and q.args[0] in what for q in cmds[b:k]): left[k] = []
    for k in list(left):                                            # a REPEAT ends by itself
        if cmds[k].name == "GOTO" and labels[cmds[k].args[0].value].at in counted: left[k] = []
    back = {k: [] for k in left}; count = {k: sum(x in left for x in n) for k, n in left.items()}
    for k, n in left.items():
        for x in n:
            if x in back: back[x].append(k)
    gone = [k for k, c in count.items() if c == 0]
    while gone:
        k = gone.pop(); del left[k]
        for x in back[k]:
            count[x] -= 1
            if count[x] == 0: gone.append(x)
    if left:
        k = min((k for k, n in left.items() if any(x in left and x <= k for x in n)), default=min(left))
        out.append(f"{cmds[k].file}:{cmds[k].line}: this goes round and round without a WAIT, it'll get shut off")
    return out


def main():
    a = argparse.ArgumentParser(description="KMPYLR, the AstrattoSkript compiler"); a.add_argument("scripts", nargs="+"); a.add_argument("-o", "--out", default="main.ask")
    a.add_argument("--commands", action="append", default=[], help="the game's own command table"); a.add_argument("--text", help="the folder with what people say, so a wrong key gets caught here")
    a.add_argument("--lines", help="writes every key and its line here, as JSON, for the game to look up"); a.add_argument("--list", action="store_true", help="show the bytecode"); a.add_argument("--strict", action="store_true", help="warnings stop it too")
    o = a.parse_args()
    try: s = compile_file(o.scripts[0], *o.commands, more=o.scripts[1:], text=o.text)
    except (ScriptError, OSError) as e: print(e, file=sys.stderr); return 1
    for w in s.warnings: print("watch it: " + w, file=sys.stderr)
    for what, l in s.later.items(): print(f"the game has no {what} yet: {len(l)} lines wait for that, the first at {l[0]}", file=sys.stderr)
    if s.warnings and o.strict: return 2
    Path(o.out).write_bytes(s.code); print(f"{o.out}: {len(s.code)} bytes")
    if o.lines: Path(o.lines).write_text(json.dumps(lines(o.text) if o.text else {}, ensure_ascii=False, indent=1), encoding="utf-8")
    if o.list:
        from servello import Program; print(Program(s.code).listing({d["code"]: n for n, d in table(*o.commands).items()}))
    return 0

if __name__ == "__main__": sys.exit(main())
