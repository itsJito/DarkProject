"""SERVELLO, the Python one. The C++ one in native/src/script does exactly this, and test.py holds them to it.

It never calls the game. run() goes until a script wants something from the game, hands that over and stops; the game
does it, answers with reply(), and calls run() again until there's nothing left this tick. Some commands fill in a variable:
that argument comes out as (OUT, 0), and what goes in it comes back with the reply.
"""
import struct, zlib

INT, FLOAT, VAR, TEXT, LABEL, LOCAL, VAR_OUT, LOCAL_OUT, ARRAY = 1, 2, 3, 4, 5, 6, 7, 8, 9
OUT = VAR
NO, YES, HOLD = 0, 1, 2          # HOLD: not done yet, ask me the same thing next tick
IDLE, CALL, FAULT, BEGAN, ENDED, FAILED = 0, 1, 2, 3, 4, 5
DEPTH, BUDGET, SCRIPTS = 16, 10000, 64
LOCALS, TIMERS = 1024, 2         # the first two of a script's own are TIMERA and TIMERB, and they count milliseconds by themselves


class Fault(Exception): pass

def wrap(n): return (n + 2**31) % 2**32 - 2**31
def f32(x):
    try: return struct.unpack("<f", struct.pack("<f", x))[0]
    except OverflowError: return float("inf") if x > 0 else float("-inf")


class Program:
    def __init__(self, data):
        if len(data) < 26 or data[:4] != b"ASK2": raise ValueError("that's not an .ask file")
        self.crc, = struct.unpack_from("<I", data, 4)
        if zlib.crc32(data[8:]) != self.crc: raise ValueError("the file's damaged")
        try: self.unpack(data)
        except (UnicodeDecodeError, struct.error): raise ValueError("the file's damaged") from None

    def unpack(self, data):
        nv, nt, nl, nf, self.most, nn, size = struct.unpack_from("<HHHHHII", data, 8); at = 26
        def word():
            nonlocal at
            n, = struct.unpack_from("<H", data, at); at += 2 + n; return data[at - n:at].decode("utf-8")
        self.vars = [word() for _ in range(nv)]; self.texts = [word() for _ in range(nt)]; self.labels = {}; self.missions = []
        for _ in range(nl):
            pos, m = struct.unpack_from("<IB", data, at); at += 5; n = word(); self.labels[n] = pos
            if m: self.missions.append(n)
        self.files = [word() for _ in range(nf)]; self.lines = [struct.unpack_from("<IHI", data, at + 10 * i) for i in range(nn)]; at += 10 * nn
        self.code = data[at:]
        if len(self.code) != size or self.most > LOCALS: raise ValueError("the file's damaged")

    def read(self, pc, which=None):
        """One command: its number, what comes with it, where the next one starts. which: finds out which one of a row it's about."""
        if pc + 2 > len(self.code): raise Fault("ran off the end")
        op, = struct.unpack_from("<H", self.code, pc); pc += 2; args = []
        while True:
            if pc >= len(self.code): raise Fault("ran off the end")
            k = self.code[pc]; pc += 1
            if k == 0: return op, args, pc
            if k == ARRAY:
                if pc + 7 > len(self.code) or len(args) == 16: raise Fault("bad code")
                a = struct.unpack_from("<BHHH", self.code, pc); pc += 7
                if a[0] > 7: raise Fault("bad code")
                args.append(which(*a) if which else (ARRAY, a)); continue
            fmt = {INT: "<i", FLOAT: "<f", VAR: "<H", TEXT: "<H", LABEL: "<I", LOCAL: "<H", VAR_OUT: "<H", LOCAL_OUT: "<H"}.get(k)
            if fmt is None or pc + struct.calcsize(fmt) > len(self.code) or len(args) == 16: raise Fault("bad code")
            args.append((k, struct.unpack_from(fmt, self.code, pc)[0])); pc += struct.calcsize(fmt)

    def where(self, pc):
        hit = None
        for at, f, line in self.lines:
            if at > pc: break
            hit = f"{self.files[f]}:{line}" if f < len(self.files) else "?"
        return hit or "?"

    def listing(self, names):
        at = {v: k for k, v in self.labels.items()}; pc, out = 0, []
        show = {INT: str, FLOAT: lambda v: f"{v:g}", VAR: lambda v: self.vars[v], VAR_OUT: lambda v: "->" + self.vars[v], LOCAL: lambda v: f"own{v}", LOCAL_OUT: lambda v: f"->own{v}", TEXT: lambda v: repr(self.texts[v]), LABEL: lambda v: at.get(v, "") + f"({v})", ARRAY: lambda v: ("->" if v[0] & 4 else "") + (f"own{v[1]}" if v[0] & 1 else self.vars[v[1]]) + "[" + (f"own{v[2]}" if v[0] & 2 else self.vars[v[2]]) + f" of {v[3]}]"}
        while pc < len(self.code):
            if pc in at: out.append(f"{at[pc]}:")
            op, args, n = self.read(pc); out.append(f"{pc:6}  {op:04X}  {'NOT ' if op & 0x8000 else ''}{names.get(op & 0x7fff, '?')} " + " ".join(show[k](v) for k, v in args)); pc = n
        return "\n".join(out)


class Thread:
    def __init__(self, id, label, pc, most): self.id, self.label, self.name, self.pc, self.stack, self.wait, self.flag, self.mode, self.left, self.acc, self.held, self.own, self.mission, self.cut = id, label, label.lower(), pc, [], 0, False, 0, 0, False, False, [(INT, 0)] * (TIMERS + most), False, False


class Servello:
    def __init__(self, data, seed=1):
        self.p = Program(data); self.vars = [(INT, 0)] * len(self.p.vars); self.threads, self.next_id, self.rng = [], 1, seed & 0xffffffff or 1
        self.cur, self.steps, self.pending, self.answer, self.error, self.clock, self.tick = None, 0, None, None, "", 0, 0

    def start(self, label):
        at = next((v for k, v in self.p.labels.items() if k.lower() == label.lower()), None)
        if at is None or len(self.threads) >= SCRIPTS: return 0
        t = Thread(self.next_id, label, at, self.p.most); t.held = True; self.next_id += 1; self.threads.append(t); return t.id
    def stop(self, id):
        for i, t in enumerate(self.threads):
            if t.id != id: continue
            del self.threads[i]
            if self.cur is not None and i <= self.cur:
                if i == self.cur: self.pending = self.answer = None; self.steps = 0
                self.cur -= 1 if i < self.cur else 0
            return True
        return False
    def interrupt(self):
        """The player died or got arrested. Every mission drops what it's doing and goes back to where its first GOSUB came from,
        and HAS_DEATHARREST_BEEN_EXECUTED says yes from then on. One that isn't in a GOSUB has nowhere to go back to, so it stops."""
        n = 0
        for t in list(self.threads):
            if not t.mission or t.cut: continue
            n += 1; self.pending = None if self.cur is not None and self.cur < len(self.threads) and self.threads[self.cur] is t else self.pending
            if not t.stack: self.stop(t.id); continue
            t.pc = t.stack[0]; t.stack = []; t.wait = t.left = 0; t.cut = t.held = True
        return n
    def get(self, name): return self.vars[self.p.vars.index(name)][1]
    def set(self, name, v): self.vars[self.p.vars.index(name)] = (FLOAT, f32(v)) if isinstance(v, float) else (INT, wrap(int(v)))

    def advance(self, ms):
        """A new tick. Anything the game never answered counts as HOLD."""
        if self.pending: self.pending = None
        self.clock = (self.clock + ms) & 0xffffffff; self.tick = ms
        for t in self.threads:
            t.wait = max(0, t.wait - ms); t.held = False
            for i in range(TIMERS): t.own[i] = (INT, wrap((t.own[i][1] if t.own[i][0] == INT else 0) + ms))
        self.cur, self.steps = 0, 0
    def reply(self, answer, give=()):
        """give: (kind, value) for each argument that was an OUT, in order. None leaves the variable alone."""
        if not self.pending: raise ValueError("nobody asked")
        t = self.threads[self.cur]; negate, nxt, outs = self.pending; self.pending = None
        if answer == HOLD: t.held = True; return
        for a, v in zip(outs, give):
            if v is not None: self.put(a, v)
        t.pc = nxt
        self.asked(t, (answer == YES) != negate)

    def run(self):
        """(IDLE,) or (CALL, script, number, args) or something that happened: (FAULT | BEGAN | ENDED | FAILED, script, text)."""
        if self.pending: raise ValueError("answer the last one first")
        while self.cur is not None and self.cur < len(self.threads):
            t = self.threads[self.cur]
            if t.wait > 0 or t.held: self.cur += 1; self.steps = 0; continue
            try: r = self.step(t)
            except Fault as e:
                self.error = f"{self.p.where(t.pc)}: {e}"; self.threads.pop(self.cur); self.steps = 0; return FAULT, t.id, self.error
            if r: return r
        self.cur = None; return (IDLE,)

    def value(self, a):
        if a[0] == VAR:
            if a[1] >= len(self.vars): raise Fault("bad code")
            return self.vars[a[1]]
        if a[0] == LOCAL:
            if a[1] >= len(self.t.own): raise Fault("bad code")
            return self.t.own[a[1]]
        if a[0] == TEXT:
            if a[1] >= len(self.p.texts): raise Fault("bad code")
        elif a[0] not in (INT, FLOAT): raise Fault("bad code")
        return a
    def number(self, a):
        v = self.value(a)
        if v[0] == TEXT: raise Fault("that's text, not a number")
        return v
    def which(self, how, base, by, many):
        """names[i]: which one that is right now. Off the end is a mistake in the script, not somebody else's variable."""
        self.t = self.threads[self.cur]; i = self.whole((LOCAL if how & 2 else VAR, by))
        if not 0 <= i < many: raise Fault(f"there's no [{i}], it's {many} of them")
        return (LOCAL if how & 1 else VAR) + (0 if not how & 4 else LOCAL_OUT - LOCAL if how & 1 else VAR_OUT - VAR), base + i
    def asked(self, t, yes):
        if t.left == 0: t.flag = yes; return
        t.acc = (t.acc or yes) if t.mode else (t.acc and yes); t.left -= 1
        if t.left == 0: t.flag = t.acc

    def step(self, t):
        self.steps += 1; self.t = t
        if self.steps > BUDGET: raise Fault("going round and round without a wait")
        full, a, nxt = self.p.read(t.pc, self.which); op, negate = full & 0x7fff, full >= 0x8000
        def need(*kinds):
            if len(a) != len(kinds) or any(k and x[0] != k and not (k == VAR and x[0] == LOCAL) for x, k in zip(a, kinds)): raise Fault("bad code")
        if op >= 0x100:
            out = []
            for x in a:
                if x[0] == TEXT and x[1] >= len(self.p.texts) or x[0] == VAR_OUT and x[1] >= len(self.vars) or x[0] == LOCAL_OUT and x[1] >= len(t.own) or x[0] == LABEL: raise Fault("bad code")
                v = (OUT, 0) if x[0] in (VAR_OUT, LOCAL_OUT) else self.value(x); out.append((TEXT, self.p.texts[v[1]]) if v[0] == TEXT else v)
            self.pending = (negate, nxt, [(VAR if x[0] == VAR_OUT else LOCAL, x[1]) for x in a if x[0] in (VAR_OUT, LOCAL_OUT)]); return CALL, t.id, op, out
        if op in (0x00, 0x65): self.threads.pop(self.cur); self.steps = 0; return None
        if op == 0x01: need(0); t.wait = max(1, int(self.whole(a[0]))); t.pc = nxt; return None   # wait 0 is one tick, same as always
        if op in (0x02, 0x4C, 0x4D):
            need(LABEL)
            t.pc = self.spot(a[0]) if op == 0x02 or t.flag == (op == 0x4C) else nxt; return None
        if op == 0x04: need(VAR, 0); v = self.value(a[1]); self.put(a[0], v)
        elif op in (0x08, 0x0C, 0x10, 0x14):
            need(VAR, 0); (ka, x), (kb, y) = self.number(a[0]), self.number(a[1])
            if op == 0x14 and y == 0: raise Fault("divided by zero")
            if ka == INT and kb == INT: self.put(a[0], (INT, wrap(x + y if op == 8 else x - y if op == 12 else x * y if op == 16 else (abs(x) // abs(y)) * (1 if (x < 0) == (y < 0) else -1))))
            else: self.put(a[0], (FLOAT, f32(float(x) + y if op == 8 else float(x) - y if op == 12 else float(x) * y if op == 16 else float(x) / y)))
        elif 0x38 <= op <= 0x3D:
            need(0, 0); (ka, x), (kb, y) = self.value(a[0]), self.value(a[1])
            if (ka == TEXT) != (kb == TEXT) or ka == TEXT and op > 0x39: self.asked(t, (op == 0x39) != negate); t.pc = nxt; return None   # a line's the same line or it isn't, there's nothing bigger about it
            self.asked(t, [x == y, x != y, x > y, x < y, x >= y, x <= y][op - 0x38] != negate)
        elif op in (0x78, 0x7C):                                      # so much every fiftieth of a second, however long this tick was
            need(VAR, 0); x, y = float(self.number(a[0])[1]), f32(float(self.number(a[1])[1]) * self.tick / 20); self.put(a[0], (FLOAT, f32(x + y if op == 0x78 else x - y)))
        elif op == 0x92: need(VAR, 0); self.put(a[0], (INT, self.whole(a[1])))
        elif op == 0x93: need(VAR, 0); self.put(a[0], (FLOAT, f32(float(self.number(a[1])[1]))))
        elif op == 0x4F:
            if not a or a[0][0] != LABEL: raise Fault("bad code")
            at = self.spot(a[0]); hand = [self.value(x) for x in a[1:]]
            if len(self.threads) >= SCRIPTS: raise Fault("too many scripts at once")
            
            if len(hand) > self.p.most: raise Fault("nowhere to put what it got handed")
            n = Thread(self.next_id, next((l for l, p in self.p.labels.items() if p == at), ""), at, self.p.most); n.held = True; n.own[TIMERS:TIMERS + len(hand)] = hand; self.next_id += 1; self.threads.append(n)   # it runs next tick, and what it got handed is in its first locals
        elif op == 0x50:
            need(LABEL)
            if len(t.stack) >= DEPTH: raise Fault("gosub inside gosub, 16 deep")
            t.stack.append(nxt); t.pc = self.spot(a[0]); return None
        elif op == 0x51:
            if not t.stack: raise Fault("RETURN and nobody called")
            t.pc = t.stack.pop(); return None
        elif op == 0x58:
            need(VAR, 0, 0); lo, hi = self.whole(a[1]), self.whole(a[2])
            if hi < lo: raise Fault("random backwards")
            r = self.rng; r ^= r << 13 & 0xffffffff; r ^= r >> 17; r ^= r << 5 & 0xffffffff; self.rng = r
            self.put(a[0], (INT, wrap(lo + r % (hi - lo + 1))))
        elif op in (0x60, 0x61, 0x62):
            need(TEXT); t.pc = nxt
            if a[0][1] >= len(self.p.texts): raise Fault("bad code")
            t.mission = op == 0x60; return op - 0x60 + BEGAN, t.id, self.p.texts[a[0][1]]
        elif op == 0x66: need(); self.asked(t, t.cut != negate)
        elif op == 0x67: need(VAR); self.put(a[0], (INT, wrap(self.clock)))
        elif op in (0x63, 0x64):
            need(TEXT); t.pc = nxt
            if a[0][1] >= len(self.p.texts): raise Fault("bad code")
            name = self.p.texts[a[0][1]]
            if op == 0x63: t.name = name; return None
            for i in range(len(self.threads) - 1, -1, -1):
                if self.threads[i].name != name: continue
                del self.threads[i]
                if i == self.cur: self.steps = 0
                elif i < self.cur: self.cur -= 1
            return None
        elif op == 0xD6:
            need(INT); n = a[0][1]; any_ = n >= 21; n -= 20 if any_ else 0
            if not 0 <= n <= 7: raise Fault("bad code")
            t.mode, t.left, t.acc = int(any_), n + 1, not any_
        else: raise Fault(f"no such command, {op:04X}")
        t.pc = nxt; return None
    def spot(self, a):
        if a[1] >= len(self.p.code): raise Fault("ran off the end")
        return a[1]
    def whole(self, a):
        k, v = self.number(a)
        if k == INT: return v
        return int(v) if abs(v) < 2**31 else 0        # NaN and the far ends too: abs(nan) < x is false
    def put(self, a, v):
        if a[0] == LOCAL:
            own = self.threads[self.cur].own
            if a[1] >= len(own): raise Fault("bad code")
            own[a[1]] = v; return
        if a[1] >= len(self.vars): raise Fault("bad code")
        self.vars[a[1]] = v

    # ------------------------------------------------------------ saving
    def save(self):
        def own(t): n = len(t.own); n = next((i for i in range(n, TIMERS, -1) if t.own[i - 1] != (INT, 0)), TIMERS); return struct.pack("<H", n) + b"".join(val(*x) for x in t.own[:n])   # most of them are still nothing
        o = bytearray(b"ASKS" + struct.pack("<IIIIHH", self.p.crc, self.rng, self.next_id, self.clock, len(self.vars), len(self.threads)))
        word = lambda s: struct.pack("<H", len(s.encode())) + s.encode()
        val = lambda k, v: struct.pack("<Bf" if k == FLOAT else "<Bi", k, v)
        for n, x in zip(self.p.vars, self.vars): o += word(n) + val(*x)
        for t in self.threads:
            o += struct.pack("<IIIBBBBBBB", t.id, t.pc, t.wait, t.flag, t.mode, t.left, t.acc, t.mission, t.cut, len(t.stack)) + b"".join(struct.pack("<I", s) for s in t.stack) + word(t.label) + word(t.name) + own(t)
        return bytes(o)
    def restore(self, d):
        """Same script: everybody carries on where they were. A changed one: the variables stay, the scripts start over."""
        if d[:4] != b"ASKS": raise ValueError("that's not a saved script")
        crc, rng, nid, clock, nv, nt = struct.unpack_from("<IIIIHH", d, 4); at = 24
        def word():
            nonlocal at
            n, = struct.unpack_from("<H", d, at); at += 2 + n; return d[at - n:at].decode()
        vs = [(INT, 0)] * len(self.p.vars); ts = []
        same = crc == self.p.crc
        def val():
            nonlocal at
            k = d[at]; v, = struct.unpack_from("<f" if k == FLOAT else "<i", d, at + 1); at += 5
            if k not in (INT, FLOAT, TEXT) or k == TEXT and same and not 0 <= v < len(self.p.texts): raise ValueError("the saved script's damaged")
            return (k, v) if k != TEXT or same else (INT, 0)        # a changed script counts its texts differently
        for _ in range(nv):
            n = word(); v = val()
            if n in self.p.vars: vs[self.p.vars.index(n)] = v
        for _ in range(nt):
            id, pc, wait, flag, mode, left, acc, mission, cut, n = struct.unpack_from("<IIIBBBBBBB", d, at); at += 19; st = list(struct.unpack_from(f"<{n}I", d, at)); at += 4 * n; label = word(); name = word()
            n, = struct.unpack_from("<H", d, at); at += 2; own = [val() for _ in range(n)]
            if same and not TIMERS <= n <= TIMERS + self.p.most: raise ValueError("the saved script's damaged")
            t = Thread(id, label, pc, self.p.most)
            if same: t.wait, t.flag, t.mode, t.left, t.acc, t.stack, t.name, t.mission, t.cut = wait, bool(flag), mode, left, bool(acc), st, name, bool(mission), bool(cut); t.own[:n] = own
            elif label not in self.p.labels: continue
            else: t.pc = self.p.labels[label]
            ts.append(t)
        self.vars, self.threads, self.rng, self.next_id, self.clock, self.cur, self.pending = vs, ts, rng, nid, clock, None, None
