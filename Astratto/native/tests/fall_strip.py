# Draws what fall_lab dumped: one row per file, so two engines or two settings sit over each other on the same clock.
#   python fall_strip.py out.png FROM TO EVERY scene side|game label=dump.txt [label=dump.txt ...]
# side: square on to the way he falls, the camera nailed down. game: over a player's shoulder, 4 m off, 1.65 m up.
# Adam: read the feet and the hips off "side", and believe "game". If it only looks right from one of them it isn't right.
import math, sys
from PIL import Image, ImageDraw, ImageFont
out, t0, t1, every, scene, cam = sys.argv[1], float(sys.argv[2]), float(sys.argv[3]), int(sys.argv[4]), sys.argv[5], sys.argv[6]
rows = [a.split('=', 1) for a in sys.argv[7:]]
W, H, F = 230, 230, 4.0
STATE = ['stand', 'step', 'fall', 'down', 'getup', 'dead']
HEAD, NECK, PEL, LS, LE, LW, RS, RE, RW, LH, LK, LA, RH, RK, RA = range(15)
BONES = [(NECK, PEL, .15, 0), (LS, RS, .07, 0), (LH, RH, .1, 0), (LS, LE, .05, 1), (LE, LW, .045, 1), (RS, RE, .05, 2), (RE, RW, .045, 2), (LH, LK, .075, 1), (LK, LA, .055, 1), (RH, RK, .075, 2), (RK, RA, .055, 2), (LA, LA, .05, 1), (RA, RA, .05, 2), (NECK, HEAD, .06, 0), (HEAD, HEAD, .11, 3)]
SKIN = [(196, 188, 172), (110, 158, 205), (214, 134, 92), (232, 206, 176)]      # his left's blue, his right's orange

def load(path):
    fr = []
    for line in open(path):
        v = line.split(); p = list(map(float, v[2:])); fr.append((float(v[0]), int(v[1]), [tuple(p[i:i + 3]) for i in range(0, 45, 3)]))
    return fr

def scenery():
    b = []
    if scene == 'wall': b.append([(18, 4, 20), (18, 8, 20), (23, 8, 20), (23, 4, 20)])
    if scene == 'ledge': b.append([(32, 4, 23), (32, 7, 23), (32, 7, 28), (32, 4, 28)])
    if scene == 'ramp':
        a = -.245; n = lambda z: 4 + 1.3 + .2 * math.cos(a) - (z - 20.7) * math.sin(a) + .2 * 0
        b.append([(19, n(16.5), 16.5), (22, n(16.5), 16.5), (22, n(24), 24), (19, n(24), 24)])
    if scene == 'stairs':
        for i in range(10):
            y = 4 + 1.8 - .18 * i; z = 20.2 - .28 * i
            b.append([(19.6, y, z + (2 if i == 0 else .28)), (21.4, y, z + (2 if i == 0 else .28)), (21.4, y, z), (19.6, y, z)])
    return b

data = [(n, load(p)) for n, p in rows]
start = data[0][1][0][2][PEL]
# square on to where the first one ends up going
end = data[0][1][min(len(data[0][1]) - 1, 90)][2][NECK]; dx, dz = end[0] - start[0], end[2] - start[2]; l = math.hypot(dx, dz) or 1; dx, dz = dx / l, dz / l
if cam == 'side': eye = (start[0] - dz * 6 + dx * .8, F + 1.1, start[2] + dx * 6 + dz * .8); at = (start[0] + dx * .8, F + .75, start[2] + dz * .8); zoom = 2.3
else: eye = (start[0] + 2.4, F + 1.65, start[2] - 3.6); at = (start[0], F + .6, start[2]); zoom = 1.7
if scene in ('stairs', 'ledge', 'ramp'): zoom *= .7; at = (at[0], at[1] + .6, at[2]); eye = (eye[0], eye[1] + 1, eye[2])
f = [at[i] - eye[i] for i in range(3)]; n = math.sqrt(sum(c * c for c in f)); f = [c / n for c in f]
r = (-f[2], 0, f[0]); n = math.hypot(r[0], r[2]); r = (r[0] / n, 0, r[2] / n); u = (r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
def proj(p):
    d = [p[i] - eye[i] for i in range(3)]; z = max(.1, sum(d[i] * f[i] for i in range(3))); s = zoom * W / 2 / z
    return W / 2 + s * sum(d[i] * r[i] for i in range(3)), H / 2 - s * sum(d[i] * u[i] for i in range(3)), z, s

def cell(frame, label):
    im = Image.new('RGB', (W, H), (52, 56, 62)); g = ImageDraw.Draw(im)
    for k in range(-8, 9):      # half metres on the road
        for a, b in (((start[0] + k * .5, F, start[2] - 4), (start[0] + k * .5, F, start[2] + 4)), ((start[0] - 4, F, start[2] + k * .5), (start[0] + 4, F, start[2] + k * .5))):
            p, q = proj(a), proj(b)
            if p[2] > .3 and q[2] > .3: g.line([p[:2], q[:2]], fill=(74, 80, 88))
    for poly in scenery(): g.polygon([proj(p)[:2] for p in poly], fill=(84, 82, 78), outline=(130, 126, 118))
    t, st, p = frame
    for a, b, rad, c in BONES:      # the shadow, so floating shows
        q = [proj((p[i][0], F + .002, p[i][2])) for i in (a, b)] if scene not in ('stairs', 'ledge', 'ramp') else None
        if q: g.line([q[0][:2], q[1][:2]], fill=(36, 38, 42), width=max(2, int(rad * 1.6 * q[0][3])))
    for a, b, rad, c in sorted(BONES, key=lambda x: -(proj(p[x[0]])[2] + proj(p[x[1]])[2])):
        q0, q1 = proj(p[a]), proj(p[b]); w = max(2, rad * (q0[3] + q1[3]) / 2)
        shade = max(.55, min(1.1, 1.6 - (q0[2] + q1[2]) / 2 / math.dist(eye, at) * .65)); col = tuple(min(255, int(v * shade)) for v in SKIN[c])
        for grow, colour in ((1.5, (24, 26, 30)), (0, col)):
            if a != b: g.line([q0[:2], q1[:2]], fill=colour, width=int(2 * (w + grow)))
            for q in (q0, q1): g.ellipse([q[0] - w - grow, q[1] - w - grow, q[0] + w + grow, q[1] + w + grow], fill=colour)
    g.text((5, 4), f'{label}  {t:.2f} s  {STATE[st]}', fill=(240, 240, 235)); return im

times = []; t = t0
while t <= t1 + 1e-6: times.append(t); t += every / 60
cols = min(len(times), 8); lines = (len(times) + cols - 1) // cols
sheet = Image.new('RGB', (cols * (W + 3), lines * len(data) * (H + 3) + (lines - 1) * 8), (20, 20, 22))
for k, t in enumerate(times):
    for i, (name, fr) in enumerate(data):
        sheet.paste(cell(fr[min(len(fr) - 1, max(0, round(t * 60) - 1))], name), ((k % cols) * (W + 3), (k // cols) * (len(data) * (H + 3) + 8) + i * (H + 3)))
sheet.save(out); print(out, sheet.size)
