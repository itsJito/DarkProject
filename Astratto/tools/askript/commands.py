"""Writes COMMANDS.md, every command there is. python commands.py [the game's commands.json]. Hoodie"""
import json, sys
from pathlib import Path
HERE = Path(__file__).resolve().parent; game = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE.parents[2] / "game/src/main/missions/commands.json"
load = lambda p: {k: v for k, v in json.loads(p.read_text(encoding="utf-8")).items() if k[0] != "_"}
core, ours = load(HERE / "opcodes.json"), load(game); works = {k: v for k, v in ours.items() if "later" not in v}; later = {k: v for k, v in ours.items() if "later" in v}
def takes(v): return " or ".join("`" + " ".join(l) + "`" if l else "nothing" for l in [v["args"], *v.get("also", [])])
def rows(d): return [f"| `{k}` | {v['code']} | {takes(v)} | {'yes' if v.get('cond') else ''} |" for k, v in sorted(d.items())]
o = ["# Every command", "", "Written by `commands.py`, don't change it by hand. What the words in the third column mean is in `Astratto/docs/ASTRATTOSKRIPT.md`, chapter 11.", "",
     f"## The machine's own ({sum(k.isupper() for k in core)})", "", "| Command | Number | Takes | Question |", "|---|---|---|---|", *rows({k: v for k, v in core.items() if k.isupper()}), "",
     f"## The game's ({len(works)})", "", "| Command | Number | Takes | Question |", "|---|---|---|---|", *rows(works), "",
     f"## Known, but the game can't do it yet ({len(later)})", "", "They compile, do nothing, and the log says so once.", "", "| Command | Number | What's missing |", "|---|---|---|", *[f"| `{k}` | {v['code']} | {v['later']} |" for k, v in sorted(later.items())]]
(HERE / "COMMANDS.md").write_text("\n".join(o) + "\n", encoding="utf-8", newline="\n"); print(f"{len(core) + len(ours)} commands")
