"""Brings the loading screen art in from the asset queue: every PNG under 'Asset Queue/Loading Screen/Background'
(bar the main menu's own backdrop) and '.../Foreground' is copied into resources/ui/skaletech/back and /front under a
tidy lowercase name, and reel.json lists them for the loading screen. Run it after dropping new art in the queue:

    python -I tools/skaletech-sync.py

Pictures already in resources that the queue no longer has are removed, so the reel and the queue always agree.
"""
import json
import re

import numpy as np
from PIL import Image
import shutil
import sys
from pathlib import Path

GAME = Path(__file__).resolve().parent.parent
QUEUE = GAME.parent / "Asset Queue" / "Loading Screen"
OUT = GAME / "src" / "main" / "resources" / "ui" / "skaletech"


def tidy(stem: str) -> str:
    s = re.sub(r"[_\-\s]*\d+$", "", stem)            # Demonios_1 -> Demonios, Background-3 keeps its number below
    s = re.sub(r"(?<=[a-z])(?=[A-Z])", "_", s)       # TanktopMan -> Tanktop_Man
    return re.sub(r"[^a-z0-9]+", "_", s.lower()).strip("_")


def sync(kind: str, folder: str, numbered: bool) -> list:
    src, dst = QUEUE / folder, OUT / kind
    dst.mkdir(parents=True, exist_ok=True)
    names = []
    for p in sorted(src.glob("*.png")):
        if p.stem.lower() == "mainmenu":
            continue
        name = (kind + "_" + re.sub(r"\D", "", p.stem)) if numbered and re.search(r"\d", p.stem) else tidy(p.stem)
        if name in names:
            sys.exit(f"two pictures would both be called {name}: rename one in the queue")
        names.append(name)
        shutil.copyfile(p, dst / (name + ".png"))
    for old in dst.glob("*.png"):
        if old.stem not in names:
            old.unlink()
    return names


def panel(path: Path) -> list:
    """The coloured panel's four corners (tl, tr, br, bl), each as a fraction of the picture's width and height.
    The fronds are painted in the panel's own colour, so: the panel's colour is read off the middle of the picture,
    the matching pixels are eroded until the thin leaves fall away, only the piece holding the middle is kept, and
    each edge is a straight line fitted through the middle of that side with stray points thrown out and the line
    refitted. The corners are where those lines cross."""
    from PIL import ImageDraw, ImageFilter
    rgb = Image.open(path).convert("RGB")
    im = np.asarray(rgb, dtype=np.int32)
    h, w, _ = im.shape
    core = im[int(h * .4):int(h * .6), int(w * .4):int(w * .6)].reshape(-1, 3)
    ref = np.median(core, axis=0)
    raw = Image.fromarray(((np.abs(im - ref).sum(axis=2) < 60) * 255).astype(np.uint8))
    er = 15
    m = raw.filter(ImageFilter.MinFilter(er))
    ImageDraw.floodfill(m, (w // 2, h // 2), 128)
    mask = np.asarray(m) == 128
    grow = er // 2  # the erosion ate this much off every real edge: given back below

    def fit(points):
        a, b = np.polyfit(points[:, 0], points[:, 1], 1)
        for _ in range(4):
            keep = np.abs(points[:, 1] - (a * points[:, 0] + b)) < 4
            if keep.sum() < len(points) * 0.3:
                break
            a, b = np.polyfit(points[keep, 0], points[keep, 1], 1)
        return a, b

    cols = np.arange(int(w * .25), int(w * .75))
    rows = np.arange(int(h * .25), int(h * .75))
    top = np.array([(x, np.argmax(mask[:, x]) - grow) for x in cols if mask[:, x].any()])
    bot = np.array([(x, h - 1 - np.argmax(mask[::-1, x]) + grow) for x in cols if mask[:, x].any()])
    left = np.array([(y, np.argmax(mask[y]) - grow) for y in rows if mask[y].any()])
    right = np.array([(y, w - 1 - np.argmax(mask[y, ::-1]) + grow) for y in rows if mask[y].any()])
    t, b, l, r = fit(top), fit(bot), fit(left), fit(right)  # y = a x + b for top/bottom; x = a y + b for left/right

    def cross(hz, vt):
        a1, b1 = hz; a2, b2 = vt  # y = a1 x + b1, x = a2 y + b2
        y = (a1 * b2 + b1) / (1 - a1 * a2)
        return [round(float(a2 * y + b2) / w, 4), round(float(y) / h, 4)]

    return cross(t, l) + cross(t, r) + cross(b, r) + cross(b, l)


def main():
    if not QUEUE.is_dir():
        sys.exit(f"no loading screen art at {QUEUE}")
    backs, fronts = sync("back", "Background", True), sync("front", "Foreground", False)
    menu = QUEUE / "Background" / "MainMenu.png"
    if menu.is_file():
        shutil.copyfile(menu, OUT / "main_menu.png")
    panels = {n: panel(OUT / "back" / (n + ".png")) for n in backs}
    (OUT / "reel.json").write_text(json.dumps({"backs": backs, "fronts": fronts, "panels": panels}, indent=2) + "\n", encoding="utf-8")
    print(f"{len(backs)} backgrounds, {len(fronts)} figures: {', '.join(fronts)}")


if __name__ == "__main__":
    main()
