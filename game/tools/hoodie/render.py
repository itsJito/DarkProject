"""Render the seven Hoodie plates through Astratto's desktop GL backend."""
import argparse
import os
from pathlib import Path
import subprocess

here = Path(__file__).resolve().parent
game = here.parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("width", type=int, nargs="?", default=1400)
parser.add_argument("frames", type=int, nargs="?", default=24)
parser.add_argument("scenes", nargs="?", default="all", help="comma-separated basenames")
parser.add_argument("stress", type=int, nargs="?", default=0, help="moving camera and aperture sweep frames")
args = parser.parse_args()
if args.width < 320 or args.frames < 1 or args.stress < 0:
    parser.error("Invalid dimensions or frame counts")
java, _, cp = (game / "build/city-launch.txt").read_text().splitlines()[:3]
classes = game / "build/hoodie"
classes.mkdir(exist_ok=True)
subprocess.run([Path(java).with_name("javac.exe"), "-cp", cp, "-d", classes, *here.glob("*.java")],
               cwd=game, check=True)
subprocess.run([java, "--enable-native-access=ALL-UNNAMED", "-Xmx2g", "-cp", str(classes)+os.pathsep+cp,
                "Hoodie", str(args.width), str(args.frames), args.scenes, str(args.stress)],
               cwd=game, check=True, env=dict(os.environ, ASTRATTO_NOVSYNC="1"))
