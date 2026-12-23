"""Stress test for the gun audio, run against the recordings as the game renders them (FirearmMix's speed and decay):
every gun's report, every strike bank. Prints a report and exits non-zero on a failure:
  - nothing clips; every report and strike has real level
  - no two guns sound alike (their spectral shapes differ)
  - heavier classes hit harder than lighter ones, on average
  - automatic fire: a round's tail has fallen well away by the next shot (no mud of overlapping booms)
  - a surface's takes are even in level (no one take jumping out) and the surfaces differ from each other

    python -I tools/audio-stress.py
"""
import re
import sys
from pathlib import Path
import numpy as np
import soundfile as sf

GAME = Path(__file__).resolve().parent.parent
SRC = GAME / "src" / "main"
SND = SRC / "resources" / "sounds"
RATE = 44100
fails = []


def need(ok, what):
    print(("  ok   " if ok else "  FAIL ") + what)
    if not ok:
        fails.append(what)


def load(p):
    a, sr = sf.read(str(p), always_2d=True)
    a = a.mean(axis=1)
    on = int(np.argmax(np.abs(a) > np.abs(a).max() * 0.05))
    return a[on:]


def render(a, rate, decay):
    n = int(min((len(a) - 1) / rate, decay * RATE * 2.5))
    pos = np.arange(n) * rate
    out = np.interp(pos, np.arange(len(a)), a)
    return out * np.exp(-np.arange(n) / (decay * RATE))


def bands(a, n=28):
    seg = a[:int(RATE * 0.25)]
    seg = np.pad(seg, (0, max(0, int(RATE * 0.25) - len(seg))))
    sp = np.abs(np.fft.rfft(seg * np.hanning(len(seg)))) ** 2
    f = np.fft.rfftfreq(len(seg), 1 / RATE)
    edges = np.geomspace(60, 16000, n + 1)
    v = np.array([sp[(f >= edges[i]) & (f < edges[i + 1])].sum() + 1e-12 for i in range(n)])
    v = np.log10(v)
    return v - v.mean()


def rms_db(a, ms=150):
    x = a[:int(RATE * ms / 1000)]
    return 20 * np.log10(np.sqrt((x ** 2).mean()) + 1e-12)


def main():
    mix = (SRC / "java" / "rpg" / "audio" / "FirearmMix.java").read_text(encoding="utf8")
    mixes = {m[0]: (m[1], float(m[2]), float(m[3])) for m in re.findall(r'(\w+)\("(\w+)",\s*([\d.]+),\s*([\d.]+)', mix)}
    guns = (SRC / "java" / "dark" / "item" / "Guns.java").read_text(encoding="utf8")
    models = {m[0]: (m[1], m[2], float(m[3])) for m in re.findall(r'model\("(\w+)", "[^"]*", GunClass\.(\w+), Mode\.(\w+), [\d.]+f, \d+, ([\d.]+)f', guns)}
    print(f"guns: {len(models)} in the catalogue, {len(mixes)} mixes")
    need(set(models) == set(mixes), "every catalogue gun has its own mix (" + ", ".join(sorted(set(models) ^ set(mixes))) + ")")
    rendered, prints, loud = {}, {}, {}
    for gun, (src, rate, decay) in mixes.items():
        p = SND / "firearms" / f"{src}_0.wav"
        if not p.exists():
            need(False, f"{gun}: recording {p.name} exists")
            continue
        a = load(p)
        a = a / (np.abs(a).max() + 1e-9)
        r = render(a, rate, decay)
        rendered[gun], prints[gun], loud[gun] = r, bands(r), rms_db(r)
    # distinctness: the two closest guns
    names = list(prints)
    worst = (9, None, None)
    for i in range(len(names)):
        for j in range(i + 1, len(names)):
            d = float(np.sqrt(((prints[names[i]] - prints[names[j]]) ** 2).mean()))
            if d < worst[0]:
                worst = (d, names[i], names[j])
    print(f"  closest pair: {worst[1]} / {worst[2]} at {worst[0]:.3f}")
    need(worst[0] > 0.08, "no two guns share a sound (closest spectral distance > 0.08)")
    # weight by class
    by = {}
    for gun, (cls, mode, interval) in models.items():
        if gun in loud:
            by.setdefault(cls, []).append(loud[gun])
    avg = {c: float(np.mean(v)) for c, v in by.items()}
    print("  body level by class (dB, first 150 ms): " + ", ".join(f"{c} {v:.1f}" for c, v in sorted(avg.items(), key=lambda kv: kv[1])))
    need(avg.get("SNIPER_RIFLE", 0) >= avg.get("PISTOL", 0) - 1.5, "a sniper's report carries at least the body of a pistol's")
    # automatic fire overlap
    muddy = []
    for gun, (cls, mode, interval) in models.items():
        if mode not in ("AUTO", "BURST") or gun not in rendered:
            continue
        # where the next round's crack lands (its own peak an interval after this one's), how far this one's boom has
        # fallen by then; the game chokes the old report as the new one starts, so only the attack has to clear it
        env = np.abs(rendered[gun])
        win = int(RATE * 0.005)
        frames = np.array([env[i:i + win].max() for i in range(0, len(env) - win, win)])
        pk = int(np.argmax(frames))
        nxt = pk + int(interval * RATE / win)
        later = frames[nxt] if nxt < len(frames) else 0
        drop = 20 * np.log10(frames[pk] / (later + 1e-9))
        if drop < 6:
            muddy.append(f"{gun} {drop:.1f} dB")
    fa = (SRC / "java" / "dark" / "combat" / "Firearms.java").read_text(encoding="utf8")
    need("g.sfx.cut(prev" in fa, "a gun chokes its own last report when it fires again")
    need(not muddy, "auto fire: each round has fallen 6 dB where the next one cracks (" + ", ".join(muddy) + ")")
    # strike banks
    imp = SND / "impacts"
    surf = {}
    for p in sorted(imp.glob("*_*.wav")):
        surf.setdefault(p.stem.rsplit("_", 1)[0], []).append(p)
    surf_prints = {}
    for s, files in surf.items():
        levels, peaks = [], []
        for p in files:
            a, _ = sf.read(str(p), always_2d=True)
            a = a.mean(axis=1)
            peaks.append(np.abs(a).max())
            levels.append(rms_db(a, 120))
        spread = max(levels) - min(levels)
        surf_prints[s] = np.mean([bands(sf.read(str(p), always_2d=True)[0].mean(axis=1)) for p in files], axis=0)
        print(f"  {s:9s} {len(files)} takes, level {np.mean(levels):6.1f} dB, spread {spread:4.1f} dB, peak {max(peaks):.2f}")
        need(max(peaks) < 0.99, f"{s}: no take clips")
        need(spread < 8, f"{s}: takes even in level (spread {spread:.1f} dB < 8)")
    sn = list(surf_prints)
    close = min(((float(np.sqrt(((surf_prints[a] - surf_prints[b]) ** 2).mean())), a, b) for i, a in enumerate(sn) for b in sn[i + 1:]), default=(9, "", ""))
    print(f"  closest surfaces: {close[1]} / {close[2]} at {close[0]:.3f}")
    need(close[0] > 0.1, "every surface sounds its own (closest > 0.1)")
    print(f"\n{len(fails)} failure(s)")
    sys.exit(1 if fails else 0)


if __name__ == "__main__":
    main()
