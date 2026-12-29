"""KMPYLR and both SERVELLOs. python test.py [path to servello_play.exe]. Without the exe only the Python one plays, and it says so."""
import atexit, random, re, shutil, struct, subprocess, sys, tempfile, zlib
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
import json
import kmpylr, servello as sv
HERE = Path(__file__).resolve().parent; T = HERE / "tests"; GAME = T / "game.json"; TOP = next((q for p in (*HERE.parents, Path.cwd()) for q in (p, p / "Asset Queue") if (q / "AstrattoSkriptExample.txt").is_file()), Path.cwd()); EXAMPLES = sorted(TOP.glob("AstrattoSkriptExample*.txt")); EXAMPLE, MISSION = TOP / "AstrattoSkriptExample.txt", TOP / "AstrattoSkriptExample2.txt"; MORE = T / "example/more.json"; EXE = sys.argv[1] if len(sys.argv) > 1 else None
bad = []; done = 0; tmp = Path(tempfile.mkdtemp()); atexit.register(lambda: tmp.name in str(tmp) and shutil.rmtree(tmp, True))
def need(what, ok, more=""):
    global done; done += 1
    if not ok: bad.append(what); print(f"  [FAIL] {what} {more}")
def build(text, name="t.skript"):
    f = tmp / name; f.write_text(text, encoding="utf-8"); return kmpylr.compile_file(f, GAME)
def refuses(what, text, *says):
    try: build(text); need(what, False, "it took it")
    except kmpylr.ScriptError as e: need(what, all(s in str(e) for s in says), str(e))
def play(code, label, ticks, seed, save_at=-1):
    try: s = sv.Servello(code, seed)
    except ValueError as e: return f"refused: {e}\n"
    die = seed; out = [f"start {s.start(label)}"]
    for tick in range(ticks):
        if tick == save_at: b = s.save(); s = sv.Servello(code, seed); s.restore(b); need("saves the same twice", s.save() == b)
        if tick == 17: out.append(f"cut {s.interrupt()}")
        s.advance(100)
        while (h := s.run())[0] != sv.IDLE:
            if h[0] != sv.CALL: out.append(f"{tick} {h[0]} {h[1]} {h[2]}"); continue
            out.append(f"{tick} 1 {h[1]} {h[2]:04X}" + "".join(f" '{v}'" if k == sv.TEXT else " out" if k == sv.OUT else f" {k}:{struct.pack('>i' if k == sv.INT else '>f', v).hex()}" for k, v in h[3]))
            die = (die * 1103515245 + 12345) & 0xffffffff; a = die >> 16 & 7; s.reply(sv.YES if a < 3 else sv.NO if a < 6 else sv.HOLD, [(sv.INT, die >> 8 & 1023)] * 16)
    return "\n".join(out) + "\n" + s.save().hex() + "\n"
asked = []
def both(what, code, label, ticks, seed, save_at=-1):
    """Python plays it here, the C++ one gets the whole pile at the end."""
    a = play(code, label, ticks, seed, save_at); f = tmp / f"{len(asked)}-{seed}.ask"; f.write_bytes(code); asked.append((what, f"{f}\t{label}\t{ticks}\t{seed}\t{save_at}", a)); return a
def compare(jobs, k):
    if not EXE or not jobs: return []
    l = tmp / f"list{k}.txt"; l.write_text("".join(j[1] + "\n" for j in jobs), encoding="utf-8"); b = subprocess.run([EXE, f"@{l}"], capture_output=True).stdout.decode("utf-8", "replace").replace("\r\n", "\n").split("===\n"); out = []
    for i, (what, _, a) in enumerate(jobs):
        c = b[i] if i < len(b) - 1 else "it died on this one"; same = a == c or a is None and i < len(b) - 1
        out.append((f"{what}: C++ says the same", same, "" if same else next((f"\n    py  {x[:200]}\n    c++ {y[:200]}" for x, y in zip((a or "").split("\n"), c.split("\n")) if x != y), f"lengths {len(a or '')} {len(c)}")))
    return out

# ---- made-up scripts, both machines, and the same ones damaged
def made_up(r):
    v = lambda: r.choice(["a", "b", "own", "part", "row[2]", "row[a]", "mine[own]", "TIMERA", str(r.randint(-9, 9)), str(r.randint(-2**31, 2**31 - 1)), f"{r.uniform(-1e3, 1e3):.4f}"]); n = r.randint(8, 40)
    out = ["VAR_INT a b row[4]", "VAR_TEXT_LABEL $line many[3]", "VAR_FLOAT part2", "MISSION_START", "l0:", "SCRIPT_NAME joe", "{", "LVAR_INT own mine[3]", "LVAR_FLOAT part", "LVAR_TEXT_LABEL $said"]; lab = lambda: f"l{r.randint(0, n // 5)}"; to = lambda: r.choice(["a", "b", "own", "part", "row[1]", "row[own]", "mine[b]", "TIMERB"]); open_ = []
    ask = lambda: r.choice(["", "NOT "]) + (f"{v()} {r.choice(['=', '<', '>', '<=', '>='])} {v()}" if r.random() < .7 else "HAS_MODEL_LOADED phone" if r.random() < .5 else f"LOCATE_PLAYER {v()} {v()} {v()}")
    def asks(w): j = r.choice(["AND", "OR"]); return [w + " " + ask()] + [j + " " + ask() for _ in range(r.randint(0, 3))]
    for i in range(n):
        if i and i % 5 == 0: out.append(f"l{i // 5}:")
        k = r.randint(0, 15)
        if k < 3: out.append(r.choice([f"{to()} {r.choice(['=', '+=', '-=', '*=', '/=', '+=@', '-=@'])} {v()}", f"{to()} ++", f"a = {r.randint(0, 4)}", f"part2 =# {v()}", f"a =# {v()}", f"part2 = {v()} {r.choice('+-*/')} {v()}"]))
        elif k == 14: out += [f"SWITCH {to()}", f"CASE {r.randint(0, 3)}"] + ["a ++", "BREAK"][:r.randint(0, 2)] + [f"CASE {v()}"] + ["DEFAULT"] * r.randint(0, 1) + [f"b = {v()}"]; open_.append("ENDSWITCH")
        elif k == 15: out += r.choice([[f"$line = K{i}"], ["$said = $line"], [f"$many[{r.randint(0, 2)}] = &K{i}"], ["PRINT_NOW $line 1 1"], ["PRINT_NOW $many[a] 1 own"], ["IF $said = $line", "b ++", "ENDIF"], ["own = SOUND_BANG"]])
        elif k == 3: out.append(f"WAIT {r.choice([0, 50, 250])}")
        elif k == 4: out += asks("IF"); open_.append("ENDIF")
        elif k == 5: out += asks("WHILE"); open_.append("ENDWHILE")
        elif k == 6: out.append(f"REPEAT {r.randint(0, 5)} {to()}"); open_.append("ENDREPEAT")
        elif k == 7 and r.random() < .3: out.append(r.choice([f"GET_GAME_TIMER {to()}", "IF HAS_DEATHARREST_BEEN_EXECUTED\nx9 ++\nENDIF"]))
        elif k == 7 and open_: out.append(open_.pop())
        elif k == 8: out.append(r.choice([f"GOTO {lab()}", f"GOSUB {lab()}", f"GOSUB {lab()}", f"START_NEW_SCRIPT {lab()}", f"START_NEW_SCRIPT {lab()} {v()} {v()}"]))
        elif k == 9: out.append("RETURN")
        elif k == 10: out.append(f"GENERATE_RANDOM_INT_IN_RANGE {r.randint(-5, 0)} {r.randint(0, 2**31 - 1)} {to()}")
        elif k == 11: out.append(r.choice([f"GET_CUTSCENE_TIME {to()}", f"ADD_BLIP {v()} {v()} {to()}"]))
        elif k == 12: out.append(r.choice(["SCRIPT_NAME bob", "SCRIPT_NAME JOE", "TERMINATE_ALL_SCRIPTS_WITH_THIS_NAME bob"] + ["TERMINATE_ALL_SCRIPTS_WITH_THIS_NAME JOE"] * (r.random() < .2)))
        else: out.append(f"PRINT_NOW ( K{i} ) {v()} 1")
    out += open_[::-1]
    return "\n".join(out + ["MISSION_HAS_FINISHED", "MISSION_END"] + [f"l{k}:\nTERMINATE_THIS_SCRIPT" for k in range((n - 1) // 5 + 1, n // 5 + 1)] + ["}"])
def one(seed):
    global done; bad.clear(); asked.clear(); done = 0; r = random.Random(seed); code = build(made_up(r), f"r{seed}.skript").code; both(f"made up {seed}", code, "l0", 25, seed + 1, r.choice([-1, 5, 12]))
    c = bytearray(code)                                             # and with bytes knocked over but the sum put right, so it gets past the door
    for _ in range(r.randint(1, 6)): c[r.randrange(24, len(c))] = r.randrange(256)
    c[4:8] = struct.pack("<I", zlib.crc32(bytes(c[8:])))
    try: both(f"damaged {seed}", bytes(c), "l0", 10, seed + 1)
    except (UnicodeDecodeError, struct.error): pass                 # Python's own way of saying no; the C++ one only has to survive
    f = tmp / f"d{seed}.ask"; f.write_bytes(bytes(c)); asked.append((f"damaged {seed}, still standing", f"{f}\tl0\t10\t1", None))
    return done, list(bad), list(asked)

def used_in(f):
    """Every command that's in there, wherever it stands on the line."""
    out = set()
    for l in kmpylr.bare(f.read_text(encoding="utf-8-sig")).splitlines():
        w = l.split()
        while w and w[0] in ("IF", "WHILE", "AND", "OR", "NOT"): w = w[1:]
        if w and w[0].isupper() and w[0] not in kmpylr.WORDS: out.add(w[0])
    return out

def long_ones(s):
    """The four long ones. A made-up game answers whatever, and nothing in there may go wrong, whatever it hears."""
    for name in ("la1fin2", "finaleA", "finaleB", "finaleC"):
        for seed in (1, 2): out = both(f"{name}, {seed}", s.code, name, 220, seed, 90); wrong = [l for l in out.split("\n") if re.match(r"\d+ 2 ", l)]; need(f"{name}: nothing goes wrong", not wrong, wrong[:2])

def mission(s, names, used, table):
    """The second one, a whole mission. A pretend game plays it: once all the way, once with an arrest in the middle, once with the buddy dead."""
    codes = {n: c for c, n in names.items()}; did = set()
    def play(how):
        v = sv.Servello(s.code); v.set("player1", 1); v.set("scplayer", 1); v.set("bud3_garage", 1); v.start("protec3"); said, big, cops, handles, clock, stage, cut, fade, ends, wanted = [], [], 0, 10, 0, "", False, 0, 0, 0
        for tick in range(6000):
            clock += 50; v.advance(50)
            if how == "arrest" and v.get("disguise_goals") == 2 and not cut: cut = True; need("one mission hears about the arrest", v.interrupt() == 1)
            if v.get("disguise_goals") == 2: v.set("flag_player_in_mall", 1)
            while (h := v.run())[0] != sv.IDLE:
                if h[0] != sv.CALL: said.append((h[0], h[2])); continue
                n = names[h[2]]; did.add(n); a = [x[1] for x in h[3]]; outs = sum(x[0] == sv.OUT for x in h[3]); give = []
                for _ in range(outs): handles += 1; give.append((sv.INT, handles))
                goals = v.get("disguise_goals"); yes = False
                if n == "START_CUTSCENE": begun = clock
                elif n == "GET_CUTSCENE_TIME": give = [(sv.INT, clock - begun)]
                elif n == "DO_FADE": fade = clock + a[0]
                elif n == "GET_FADING_STATUS": yes = clock < fade
                elif n == "GET_PLAYER_COORDINATES": give = [(sv.FLOAT, 1.0), (sv.FLOAT, 2.0), (sv.FLOAT, 3.0)]
                elif n == "GET_CAR_SPEED": give = [(sv.FLOAT, 12.0)]
                elif n.startswith("HAS_") or n in ("IS_GARAGE_OPEN", "IS_GARAGE_CLOSED", "IS_CHAR_IN_PLAYERS_GROUP", "IS_CHAR_MODEL", "IS_CHAR_IN_AREA_2D"): yes = tick > 3
                elif n == "IS_CHAR_IN_ANY_CAR": yes = True
                elif n == "IS_CHAR_DEAD": yes = how == "dead" and goals >= 2 and a[0] == v.get("buddy")
                elif n == "IS_WANTED_LEVEL_GREATER": yes = goals == 0
                elif n == "IS_PLAYER_IN_AREA_2D": yes = goals == 0
                elif n == "IS_PLAYER_IN_ANY_CAR": yes = v.get("speech_played") == 0
                elif n == "IS_PLAYER_WEARING": yes = goals < 3
                elif n.startswith("LOCATE_"): yes = not (v.get("timer_flag") == 1 and v.get("speech_played3") == 0) and tick > 5
                elif n == "PRINT_BIG" or n == "PRINT_WITH_NUMBER_BIG": big.append(a[0])
                if how == "dead" and goals == 0 and clock < 150000:              # and everything that can go sideways on the way
                    if n == "IS_CHAR_IN_PLAYERS_GROUP": yes = clock // 4000 % 2 == 0
                    elif n == "IS_CHAR_IN_AREA_2D": yes = clock // 3000 % 2 == 0
                    elif n.startswith("LOCATE_"): yes = n == "LOCATE_PLAYER_ANY_MEANS_CHAR_3D"   # not at the garage yet
                    elif n == "IS_PLAYER_IN_ANY_CAR": yes = True
                    elif n == "IS_PLAYER_IN_AREA_2D": yes = clock > 95000                       # he takes a while getting to the garage
                    if clock > 80000: v.set("flag_player_in_mall", 1)
                v.reply(sv.YES if yes else sv.NO, give)
            if any(e == sv.ENDED for e, _ in said) and not any(t.name == "protec3" for t in v.threads): break
        need(f"{how}: starts, finishes, tidies up", said == [(sv.BEGAN, "protec3"), (sv.ENDED, "protec3")] and v.get("flag_player_on_mission") == 0 and v.error == "", (said, v.error, v.get("disguise_goals"), tick)); return v, big
    v, big = play("passed"); need("passed", v.get("flag_protect_mission3_passed") == 1 and big == ["PRO_AS1", "M_PASS"] and v.get("counter_60_percent") == 1, big)
    v, big = play("arrest"); need("arrested: failed, no reward", big == ["M_FAIL"] and v.get("flag_protect_mission3_passed") == 0, big)
    v, big = play("dead"); need("the buddy's dead: failed", big == ["M_FAIL"], big)
    calls = {c for c in used if codes.get(c, 0) >= 0x100}; miss = calls - did
    need(f"{len(calls & did)} of its {len(calls)} commands got to the game", not miss, miss)

# ---- John's examples. They're the law: the files go in the way John wrote them, next to a main.skript with what the rest of a game would have
def example():
    real = next((p for p in (HERE / "missions/commands.json", HERE.parents[2] / "game/src/main/missions/commands.json") if p.is_file()), None)
    if not (EXAMPLE.is_file() and MISSION.is_file() and real): need("the examples are there to test, run it from the project", False); return
    s = kmpylr.compile_file(T / "example", real, MORE, more=EXAMPLES, text=T / "example/text"); odd = [w for w in s.warnings if "nothing ever gets here" not in w or "Example.txt" in w or "Example2.txt" in w]; need(f"all {len(EXAMPLES)} examples, letter for letter", odd == [] and len(s.warnings) == 5, s.warnings)
    p = sv.Program(s.code); names = {d["code"]: n for n, d in kmpylr.table(real, MORE).items()}; need("its missions", p.missions == ["mission_start_hotel", "hotel", "protec3", "la1fin2", "finalea", "finaleb", "finalec"], p.missions)
    used = used_in(EXAMPLE); did = set()
    v = sv.Servello(s.code); v.set("player1", 1); v.set("scplayer", 1); v.start("main_loop"); said, order, clock, begun, fade, asked, seen = [], [], 0, None, 0, 0, {}
    for tick in range(4000):
        clock += 33; v.advance(33)
        while (h := v.run())[0] != sv.IDLE:
            if h[0] != sv.CALL: said.append((h[0], h[2])); continue
            n = names[h[2]]; did.add(n); a = [x[1] for x in h[3]]; order.append(n) if order[-1:] != [n] else None; give, yes = [], sv.YES
            if n == "START_CUTSCENE": begun = clock
            elif n == "GET_CUTSCENE_TIME": give = [(sv.INT, clock - begun)]
            elif n == "PRINT_NOW": seen[a[0]] = clock - begun
            elif n == "CREATE_CUTSCENE_OBJECT": asked += 1; give = [(sv.INT, 100 + asked)]
            elif n == "ADD_SPRITE_BLIP_FOR_CONTACT_POINT": need("the lawyer's where main.skript put him", a[:3] == [119.5, -827.0, 10.0], a); give = [(sv.INT, 7)]
            elif n == "DO_FADE": fade = clock + a[0]
            elif n == "GET_FADING_STATUS": yes = sv.YES if clock < fade else sv.NO
            elif n.startswith("HAS_"): yes = sv.YES if tick > 5 else sv.NO
            v.reply(yes, give)
        if any(e == sv.ENDED for e, _ in said) and not any(t.name == "hotel" for t in v.threads): break
    need("starts and finishes by its own name", said == [(sv.BEGAN, "hotel"), (sv.ENDED, "hotel")], said); need("nothing went wrong", v.error == "", v.error)
    need("every line's said, in order, on its time", list(seen) == [f"INTB_{c}" for c in "BACDEFGHIJKLMNOPQRSTU"] and 6133 <= seen["INTB_B"] < 6133 + 70 and 72104 <= seen["INTB_U"] < 72104 + 70, seen)
    calls = {c for c in used if c in names.values() and kmpylr.table(real)[c]["code"] >= 0x100}; need(f"every one of its {len(calls)} commands got to the game", calls <= did, calls - did)
    need("the flags", v.get("flag_player_on_mission") == 0 and v.get("flag_hotel_mission1_passed") == 1 and v.get("cs_player") == 101 and v.get("cs_schair") == 106 and v.get("lawyer_contact_blip") == 7)
    need("LAW1 is gone and the new one's running", [t.label for t in v.threads] == ["lawyer_mission1_loop"], [(t.label, t.name) for t in v.threads]); both("the example", s.code, "mission_start_hotel", 300, 3, 40); both("the mission", s.code, "protec3", 400, 5, 60)
    mission(s, names, used_in(MISSION), real); long_ones(s)

if __name__ == "__main__":
    example()
    # ---- mistakes get named
    refuses("two of the same label", "a:\nWAIT 0\na:\nTERMINATE_THIS_SCRIPT", "t.skript:3", "already at t.skript:1")
    refuses("every mistake at once", "WIAT 0\nGOTO no\nx = \nPRINT_NOW 5 1 1\n", "you mean WAIT", "no no:", "t.skript:3", "t.skript:4")
    refuses("the old way", "$X = 1\nTERMINATE_THIS_SCRIPT", "nobody declared $X"); refuses("quotes", 'PRINT_NOW "hi" 1 1', "missions/text")
    refuses("nothing in it", "// hi\n", "nothing in it"); refuses("junk", "WAIT 0 ]", "t.skript:1"); refuses("too big", "WAIT 99999999999\nTERMINATE_THIS_SCRIPT", "too big")
    refuses("a WHILE left open", "WHILE TRUE\nWAIT 0", "never gets closed"); refuses("crossed", "IF 1 = 1\nWHILE TRUE\nENDIF\nENDWHILE", "the WHILE from line 2"); refuses("mixed", "IF 1 = 1\nAND 2 = 2\nOR 3 = 3\nENDIF", "don't mix")
    refuses("a question on its own", "HAS_MODEL_LOADED x\nTERMINATE_THIS_SCRIPT", "is a question"); refuses("no question", "IF PRINT_NOW A 1 1\nENDIF", "isn't a question"); refuses("never set", "WAIT nothing", "nothing ever goes in nothing"); refuses("typo", "cs_time = 1\nWAIT cs_tmie\nTERMINATE_THIS_SCRIPT", "you mean cs_time")
    refuses("a mission with no label", "MISSION_START\nWAIT 0\nMISSION_END", "needs a SCRIPT_NAME"); refuses("local outside", "LVAR_INT x", "between {"); refuses("too many", "{\nLVAR_INT a[1000] b[25]\n}", "1024 of its own")
    for what, text, says in (("nobody declared the row", "x[2] = 1", "VAR_INT x[8]"), ("off the end", "VAR_INT x[2]\nx[2] = 1", "so 0 to 1"), ("which one", "VAR_INT x[2]\nx = 1", "which one"), ("not a row", "VAR_INT x\nx[0] = 1", "not a row"), ("number in a text", "VAR_TEXT_LABEL $x\n$x = 5", "only takes text"), ("not text", "VAR_INT x\nPRINT_NOW $x 1 1", "isn't text"),
            ("CASE on its own", "CASE 1", "belongs in a SWITCH"), ("two DEFAULTs", "SWITCH 1\nDEFAULT\nDEFAULT\nENDSWITCH", "one DEFAULT"), ("BREAK on its own", "BREAK", "nothing to get out of"), ("SWITCH left open", "SWITCH 1\nCASE 1", "never gets closed"), ("twice", "VAR_INT x\nVAR_INT x", "already at t.skript:1")): refuses(what, text, says)
    for what, text, says in (("loop with no wait", "WHILE TRUE\nx ++\nENDWHILE", "without a WAIT"), ("runs off the end", "a:\nWAIT 0", "run off the end"), ("nobody gets there", "TERMINATE_THIS_SCRIPT\nb:\nWAIT 0\nTERMINATE_THIS_SCRIPT", "nothing ever gets here"), ("into a RETURN", "WAIT 0\nRETURN", "without a GOSUB")): need("warns: " + what, any(says in w for w in build(text).warnings), build(text).warnings)
    w = build("a:\nWAIT 0\nIF x = 1\nOR NOT y > 2\nGOSUB s\nGOTO a\nELSE\nx = 2\nENDIF\nREPEAT 5 i\ny ++\nENDREPEAT\nWHILE TRUE\nWAIT 0\nENDWHILE\ns:\nx = 0\nRETURN").warnings; need("no warnings on a good one", w == [], w)

    # ---- what it does, one thing at a time
    def after(text, ticks=3, ms=100, start="m"):
        s = sv.Servello(build("m:\n" + text).code); s.start(start); seen = []
        for _ in range(ticks):
            s.advance(ms)
            while (h := s.run())[0] != sv.IDLE:
                seen.append(h)
                if h[0] == sv.CALL: s.reply(sv.NO, [(sv.INT, 41)])
        return s, seen
    E = "\nTERMINATE_THIS_SCRIPT"
    for text, n, want in (("x = 7\nx /= -2" + E, "x", -3), ("x = 2147483647\nx ++" + E, "x", -2147483648), ("x = 1\nx += 0.5" + E, "x", 1.5), ("n = 3\nWHILE n > 0\nx += n\nn --\nENDWHILE" + E, "x", 6), ("REPEAT 4 i\nx += i\nENDREPEAT" + E, "x", 6), ("a = 5\nx = a - 2" + E, "x", 3), ("x = 5\nx = 2 * x" + E, "x", 10), ("x = 08" + E, "x", 8), ("Cs_Time = 4\nif cs_time = 4\nand not CS_TIME > 5\nx = on\nendif\nwait 0" + E, "x", 1), ("WAIT 200\nGET_GAME_TIMER x" + E, "x", 300),
            ("x = 1\ny = 1\nIF x = 1\nAND y = 0\nz = 1\nELSE\nz = 2\nENDIF" + E, "z", 2), ("x = 1\nIF x = 2\nOR x = 1\nz = 1\nENDIF" + E, "z", 1), ("x = 0\nz = 0\nIF NOT x = 1\nz = 1\nENDIF" + E, "z", 1), ("x = TRUE\nIF x = ON\nz = 3\nENDIF" + E, "z", 3),
            ("WAIT 150\nx = 1" + E, "x", 1), ("WAIT 1000\nx = 1" + E, "x", 0), ("START_NEW_SCRIPT t 4 5\nx = 1" + E + "\nt:\n{\nLVAR_INT p q\n}" + E, "x", 1), ("GET_CUTSCENE_TIME x\nx ++" + E, "x", 42), ("{\nLVAR_INT mine\nGET_CUTSCENE_TIME mine\nx = mine\n}" + E, "x", 41), ("WAIT 200\nx = TIMERA" + E, "x", 300),
            ("VAR_INT r[3]\nREPEAT 3 i\nr[i] = i\nr[i] *= 10\nENDREPEAT\nx = r[1]\nx += r[2]" + E, "x", 30), ("VAR_FLOAT f\nf = 1\nf /= 2\nx = f" + E, "x", .5), ("VAR_FLOAT f\nVAR_INT x\nf = 7.9\nx =# f" + E, "x", 7), ("VAR_FLOAT f\nn = 7\nf =# n\nf /= 2\nx = f" + E, "x", 3.5), ("VAR_FLOAT x\nx +=@ 2.0" + E, "x", 10.0),
            ("n = 2\nSWITCH n\nCASE 1\nx = 1\nBREAK\nCASE 2\nCASE 3\nx = 5\nBREAK\nDEFAULT\nx = 9\nBREAK\nENDSWITCH" + E, "x", 5), ("n = 7\nSWITCH n\nCASE 1\nx = 1\nBREAK\nDEFAULT\nx = 9\nENDSWITCH" + E, "x", 9), ("n = 1\nSWITCH n\nCASE 1\nx = 1\nCASE 2\nx += 5\nBREAK\nCASE 3\nx = 0\nENDSWITCH" + E, "x", 6), ("n = 4\nx = 3\nSWITCH n\nCASE 1\nx = 1\nBREAK\nENDSWITCH" + E, "x", 3),
            ("WHILE TRUE\nx ++\nIF x = 4\nBREAK\nENDIF\nENDWHILE" + E, "x", 4), ("VAR_TEXT_LABEL $t row[2]\n$t = HI\n$row[1] = &HI\nIF $row[1] = $t\nx = 1\nENDIF\nIF NOT $row[0] = $t\nx ++\nENDIF" + E, "x", 2), ("START_NEW_SCRIPT t 4 5\nWAIT 500" + E + "\nt:\n{\nLVAR_INT p q\nx = q\n}" + E, "x", 5), ("{\nx = late\nx ++\nLVAR_INT late\n}" + E, "x", 1),
            ("START_NEW_SCRIPT t\nWAIT 0\nWAIT 0\nTERMINATE_ALL_SCRIPTS_WITH_THIS_NAME BOB\nWAIT 5000" + E + "\nt:\nSCRIPT_NAME bob\nWAIT 0\nx = 1\nWAIT 0\nx = 2" + E, "x", 0)):
        s, _ = after(text); need(f"{text!r} -> {want}", s.get(n) == want, s.get(n))
    for text, says in (("x = 1\nx /= 0" + E, "t.skript:3: divided by zero"), ("l:\nGOTO l", "without a wait"), ("RETURN", "nobody called"), ("VAR_INT r[3]\ni = 3\nr[i] = 1" + E, "there's no [3], it's 3 of them"), ("VAR_TEXT_LABEL $t\n$t = HI\nx = 1\nx += $t" + E, "that's text"), ("l:\nGOSUB l\nRETURN", "16 deep"), ("GENERATE_RANDOM_INT_IN_RANGE 5 1 x" + E, "backwards")):
        _, h = after(text); need("faults: " + says, len(h) == 1 and h[0][0] == sv.FAULT and says in h[0][2], h)
    # dead or arrested: out of whatever it was in, tidy up, gone
    m = build("MISSION_START\nSCRIPT_NAME job\nGOSUB work\nIF HAS_DEATHARREST_BEEN_EXECUTED\nGOSUB lost\nENDIF\nGOSUB tidy\nMISSION_END\n{\nwork:\nGOSUB deep\nRETURN\ndeep:\nWHILE TRUE\nWAIT 5000\nENDWHILE\nlost:\nx = 1\nRETURN\ntidy:\nx += 10\nMISSION_HAS_FINISHED\nRETURN\n}")
    need("says nothing about a mission in GOSUBs", m.warnings == [], m.warnings); s = sv.Servello(m.code); s.start("job"); news = []
    for k in range(6):
        if k == 3: need("one mission got told", s.interrupt() == 1)
        s.advance(100)
        while (h := s.run())[0] != sv.IDLE: news.append(h[0])
    need("arrested: lost, tidied, finished", s.get("x") == 11 and news == [sv.BEGAN, sv.ENDED] and not s.threads, (s.get("x"), news))
    # a script that changed since the save: what it knew stays, the mission starts over
    a = build("m:\nx = 9\nWHILE TRUE\nWAIT 0\nENDWHILE"); s = sv.Servello(a.code); s.start("m"); s.advance(1); s.run(); b = build("m:\nWAIT 0\nq = x\nx = 9" + E); n = sv.Servello(b.code); n.restore(s.save()); n.advance(9); n.run(); n.advance(9); n.run(); need("a changed script keeps its variables", n.get("q") == 9)
    with ProcessPoolExecutor(4) as pool:
        for n, wrong, more in pool.map(one, range(300 if EXE else 60), chunksize=10): done += n; bad += wrong; asked += more
        for l in pool.map(compare, [asked[i::4] for i in range(4)], range(4)):
            for x in l: need(*x)
    print(f"askript: {done - len(bad)} / {done} checks passed" + ("" if EXE else ". Python only, nobody checked the C++")); sys.exit(bool(bad))
