"""Bakes the bullet-strike banks (sounds/impacts/<surface>_NN.wav) from recordings only - nothing synthesized.

A round hitting something is two events heard as one: the crack of the strike itself (a short, hard transient) and the
material answering it (stone spalling, steel ringing, wood splitting, glass ticking, earth thumping, a body taking it).
Each take here layers the first instant of a recorded impact (the crack) over a recorded strike on the right material,
both sped up a touch because a bullet is smaller and faster than whatever made the material recording, with the layer
choices, speeds and balance varied take to take so no two hits in a row sound the same.

    python -I tools/impact-bake.py <folder with the CC0 'Impacts' pack (Eldritch Grim)> <folder with Kenney's impact_glass_*.ogg>

Sources (see sounds/CREDITS.txt): "Impacts/Gun/sfx" by Eldritch Grim (opengameart.org/content/impactsgunsfx, CC0);
"Impact Sounds" by Kenney (kenney.nl, CC0) - already in sounds/foley/, glass from the same pack; the 0 A.D. flesh
strikes already in sounds/combat/ (Wildfire Games, CC BY-SA 3.0); the water from sounds/elements/.
"""
import random
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

GAME = Path(__file__).resolve().parent.parent
SOUNDS = GAME / "src" / "main" / "resources" / "sounds"
OUT = SOUNDS / "impacts"
RATE = 44100
TAKES = 8


def load(p: Path) -> np.ndarray:
    a, sr = sf.read(str(p), always_2d=True)
    a = a.mean(axis=1).astype(np.float64)
    if sr != RATE:
        a = speed(a, sr / RATE)
    on = int(np.argmax(np.abs(a) > np.abs(a).max() * 0.08))  # from the first real sound, no dead lead-in
    a = a[max(0, on - 32):]
    return a / (np.abs(a).max() + 1e-9)


def speed(a: np.ndarray, k: float) -> np.ndarray:
    """Played k times faster (higher and shorter), by resampling."""
    n = int(len(a) / k)
    return np.interp(np.arange(n) * k, np.arange(len(a)), a)


def fade(a: np.ndarray, seconds: float) -> np.ndarray:
    n = min(len(a), int(seconds * RATE))
    if n <= 0:
        return a
    a = a[:n].copy()
    tail = min(n, int(0.04 * RATE))
    a[-tail:] *= np.linspace(1, 0, tail) ** 2
    return a


def highpass(a: np.ndarray, k: float) -> np.ndarray:
    """A gentle one-pole high pass (k near 1 keeps more low end): takes the boom out of a crack."""
    out = np.empty_like(a)
    prev_in = prev_out = 0.0
    for i, x in enumerate(a):
        prev_out = k * (prev_out + x - prev_in)
        prev_in = x
        out[i] = prev_out
    return out


def mix(*layers):
    n = max(len(l) for l, _ in layers)
    out = np.zeros(n)
    for l, g in layers:
        out[:len(l)] += l * g
    return out


def save(a: np.ndarray, name: str):
    a = a / (np.abs(a).max() + 1e-9) * 0.89
    sf.write(str(OUT / name), a.astype(np.float32), RATE, subtype="PCM_16")


def body_db(a: np.ndarray) -> float:
    x = a[:int(RATE * 0.12)]
    return 20 * np.log10(np.sqrt((x ** 2).mean()) + 1e-12)


def level(surface: str):
    """Evens a surface's takes: each one's body brought toward the bank's median, never past a 0.89 peak (a take that
    can't come up that far without clipping is brought down to meet it instead), so no round sounds a different size."""
    files = sorted(OUT.glob(surface + "_*.wav"))
    takes = [sf.read(str(p))[0] for p in files]
    target = float(np.median([body_db(t) for t in takes]))
    # the loudest any take can sit without clipping caps where the bank can meet
    reach = min(body_db(t) + 20 * np.log10(0.89 / (np.abs(t).max() + 1e-9)) for t in takes)
    target = min(target, reach + 3)
    for p, t in zip(files, takes):
        t = t * 10 ** ((target - body_db(t)) / 20)
        over = np.abs(t).max()
        if over > 0.89:
            # a soft knee: the top of the transient rounded off, the peak landing exactly on 0.89
            t = np.tanh(t / over * 1.5) / np.tanh(1.5) * 0.89
        sf.write(str(p), t.astype(np.float32), RATE, subtype="PCM_16")


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    pack, glass = Path(sys.argv[1]), Path(sys.argv[2])
    cracks = [load(p) for p in sorted(pack.glob("Impact [0-9]*.wav"))]
    if not cracks:
        sys.exit(f"no 'Impact N.wav' recordings under {pack}")
    foley = SOUNDS / "foley"

    def kenney(*stems):
        return [load(p) for s in stems for p in sorted(foley.glob(s + "_*.ogg"))]

    surfaces = {
        # surface: (material layers, crack level, material speed range, length in seconds, crack high-pass)
        "concrete": (kenney("impactMining") + kenney("footstep_concrete"), 0.85, (1.15, 1.45), 0.42, 0.93),
        "metal": (kenney("impactMetal_light", "impactMetal_medium", "impactPlate_light", "impactTin_medium"), 0.6, (1.05, 1.3), 0.75, 0.95),
        "wood": (kenney("impactWood_light", "impactWood_medium", "impactPlank_medium"), 0.55, (1.1, 1.35), 0.45, 0.93),
        "glass": ([load(p) for p in sorted(glass.glob("impact_glass_*.ogg"))], 0.45, (1.0, 1.25), 0.6, 0.96),
        "dirt": (kenney("footstep_grass", "footstep_snow", "impactSoft_medium"), 0.3, (0.85, 1.05), 0.35, 0.9),
        "soft": (kenney("impactSoft_medium", "impactSoft_heavy", "footstep_carpet"), 0.15, (1.0, 1.2), 0.3, 0.9),
        "flesh": (kenney("impactPunch_medium", "impactPunch_heavy") + [load(p) for p in sorted((SOUNDS / "combat").glob("fleshimp_1*.ogg"))], 0.25, (0.95, 1.15), 0.4, 0.9),
        "water": ([load(p) for p in sorted((SOUNDS / "elements").glob("water*.ogg"))], 0.1, (1.3, 1.7), 0.45, 0.9),
    }
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.wav"):
        old.unlink()
    rng = random.Random(1987)
    for name, (mats, crack_level, (s0, s1), length, hp) in surfaces.items():
        if not mats:
            print(f"  {name}: no material recordings found - left out (the game falls back for it)")
            continue
        for take in range(TAKES):
            c = cracks[rng.randrange(len(cracks))]
            crack = highpass(fade(speed(c, rng.uniform(1.25, 1.6)), 0.07), hp)
            m = mats[take % len(mats)] if take < len(mats) else mats[rng.randrange(len(mats))]
            body = fade(speed(m, rng.uniform(s0, s1)), length)
            # the material comes a hair after the crack, as it does when a round arrives and then the surface gives
            lag = np.zeros(int(rng.uniform(0.002, 0.006) * RATE))
            save(mix((crack, crack_level * rng.uniform(0.85, 1.1)), (np.concatenate([lag, body]), 1.0)), f"{name}_{take + 1:02d}.wav")
        level(name)
        print(f"  {name}: {TAKES} takes from {len(mats)} material recordings")


if __name__ == "__main__":
    if sys.argv[1:2] == ["--level"]:
        # re-level the banks already baked, without the source packs
        for surface in sorted({p.stem.rsplit("_", 1)[0] for p in OUT.glob("*_*.wav")}):
            level(surface)
            print(f"  {surface}: levelled")
    else:
        main()
