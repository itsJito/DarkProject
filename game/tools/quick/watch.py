#!/usr/bin/env python
"""Watch a run instead of reading it: lays its pictures out in order as film strips and calls out the ones with bugger all in them.
   python tools/quick/watch.py NAME [word] [every]     e.g. watch.py cd4 raid-entry 1
   Strips land in build/watch/NAME-1.png and so on, nine to a page. Exit 1 if any picture's empty."""
import glob, os, sys
from PIL import Image, ImageDraw, ImageFilter, ImageStat
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..'))
name = sys.argv[1]; word = sys.argv[2] if len(sys.argv) > 2 else ''; every = int(sys.argv[3]) if len(sys.argv) > 3 else 1
F = sorted((f for f in glob.glob(f'build/city-shots-{name}/*.png') if word in os.path.basename(f) and 'spawn' not in f), key=os.path.getmtime)[::every]
if not F: sys.exit(f'no pictures for {name} {word}')
os.makedirs('build/watch', exist_ok=True); empty = []; W = 620; tiles = []
for f in F:
    i = Image.open(f).convert('RGB'); i = i.resize((W, i.height * W // i.width))
    low = i.crop((0, i.height * 45 // 100, W, i.height)).convert('L')   # sky always has clouds in it, so judge what's under it
    detail = ImageStat.Stat(low.filter(ImageFilter.FIND_EDGES).crop((2, 2, W - 2, low.height - 2))).mean[0]
    bad = detail < 2.0
    if bad: empty.append(os.path.basename(f))
    d = ImageDraw.Draw(i); d.rectangle((0, 0, W, 16), fill=(150, 0, 0) if bad else (0, 0, 0)); d.text((4, 2), f"{os.path.basename(f)}  detail {detail:.1f}{'  EMPTY' if bad else ''}", fill=(255, 255, 255))
    tiles.append(i)
for p in range(0, len(tiles), 9):
    t = tiles[p:p + 9]; h = max(x.height for x in t); s = Image.new('RGB', (W * 3, h * ((len(t) + 2) // 3)))
    for k, x in enumerate(t): s.paste(x, (k % 3 * W, k // 3 * h))
    out = f'build/watch/{name}-{p // 9 + 1}.png'; s.save(out); print(os.path.abspath(out))
print(f'{len(F)} pictures, {len(empty)} empty', empty); sys.exit(1 if empty else 0)
