"""Build a local screenshot viewer after the package and street checks finish."""
import json
import re
from pathlib import Path

build = Path(__file__).resolve().parents[1] / "build"
shots = build / "combined8-shots"
moves = build / "combined8-moves"
street = build / "combined8-street-shots"
groups = {}
def add(group, title, path):
    if not path.is_file() or path.stat().st_size < 100:
        raise FileNotFoundError(path)
    groups.setdefault(group, []).append([title, path.relative_to(build).as_posix()])

for title, file in [
        ("General Store", "city-03-store"), ("Store interior", "city-20-store-interior"),
        ("Checkout", "city-20b-store-checkout"), ("Open drawer", "register-open"),
        ("ATM", "city-02b-atm-closeup"), ("ATM interface", "city-02c-atm-interface"),
        ("Seven sectors", "wheel-melee"), ("Pause menu", "city-pause")]:
    add("Highlights", title, shots / (file + ".png"))
for title, file in [
        ("Plaza", "city-01-spawn"), ("Store", "city-03-store"), ("Apartments", "city-04-apartments"),
        ("Police", "city-05-police"), ("Restaurant", "city-09-restaurant"), ("Downtown", "city-15-devcity-street"),
        ("Store shelves", "city-20-store-interior"), ("Suit", "fit-4-0"), ("Hoodie", "back-2-0")]:
    old = build / "rc7-shots" / (file + ".png")
    if old.exists():
        add("Revisions", title + " / Earlier", old)
        add("Revisions", title + " / Current", shots / (file + ".png"))
for title, file in [("Morning", "city-15-devcity-street"), ("Night", "city-15b-night")]:
    add("Street lighting", title, shots / (file + ".png"))
for k, outfit in enumerate(["White tee", "Green polo", "Hoodie", "Leather jacket", "Pinstripe suit",
                            "Cap and shorts", "Camel coat", "Suit vest"]):
    for sex, rig in enumerate(["Men", "Women"]):
        for prefix, angle in [("fit", "Front"), ("back", "Back")]:
            add("Wardrobe", f"{outfit} / {rig} / {angle}", shots / f"{prefix}-{k}-{sex}.png")
for prefix, group in [("005-", "Hair and masks"), ("city-63-", "Uniforms"),
                      ("bed-", "Sleeping poses"), ("city-", "City")]:
    for path in sorted(shots.glob(prefix + "*.png")):
        if any(path.relative_to(build).as_posix() == name for rows in groups.values() for _, name in rows):
            continue
        add(group, path.stem[len(prefix):].replace("-", " ").replace("_", " ").title(), path)
for place in ["store", "police", "hospital"]:
    add("Street cover", place.title(), street / f"street-cover-{place}.png")
for t in range(0, 41, 10):
    add("Inquiry", f"{t} seconds", street / f"inquiry-{t}.png")
for title, prefix, root, stop in [("Cover entry", "attach", street, 70), ("Cash up", "cash-up", shots, 43), ("Cash down", "cash-down", shots, 43)]:
    for frame in range(1, stop + 1, 3):
        add(title, f"Frame {frame:02d}", root / f"{prefix}-{frame}.png")
for title, name in [("Drawer pull", "pull"), ("Cash pickup", "cash"), ("Drawer push", "push"),
                    ("ATM keypad", "keypad"), ("Door handle", "handle"), ("Panel", "switch")]:
    for frame in range(1, 41, 3):
        add(title, f"Frame {frame:02d}", moves / f"reach-{name}-{frame}.png")
for frame in (20, 170, 330):
    add("Pursuit", f"Moving target / {frame}", moves / f"wanted-prompt-{frame}.png")
for title, file in [("Ledge", "cover-ledge"), ("Wall end", "city-52-cover-corner")]:
    add("Street cover", title, moves / (file + ".png"))
for key, label in [("scene-01-warning", "First warning"), ("scene-02-cleared", "Final warning"),
                   ("emergency-contacts-POLICE", "Contacts"), ("emergency-POLICE", "Service selection"),
                   ("emergency-connected-POLICE", "Call connected")]:
    add("Dispatch", label, build / "call16-shots" / (key + ".png"))
add("Materials", "64 px world layers", build / "materials-fit.png")
html = """<!doctype html>
<html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>DarkProject / Visual review 0.0.0.7</title>
<style>
*{box-sizing:border-box}body{background:#0d1116;color:#edf2f6;font:15px system-ui;margin:auto;max-width:1640px;padding:24px}
h1{font-size:clamp(1.6rem,3vw,2.2rem);letter-spacing:-.035em;margin:4px 0}
small,output{color:#a3cbeb;font-weight:600;letter-spacing:.06em}
nav,footer{display:flex;flex-wrap:wrap;gap:8px;margin:18px 0;align-items:center}
button,a{color:inherit;font:inherit;background:#202931;border:1px solid #35414c;padding:8px 12px;border-radius:6px;text-decoration:none;cursor:pointer}
button[aria-pressed=true],button:hover,a:hover{background:#bfe1fb;color:#142434}figure{margin:0}
img{display:block;max-width:100%;max-height:68vh;margin:auto;object-fit:contain}
figure{background:#06090c;border:1px solid #293744}input{flex:1;min-width:120px;accent-color:#8ac7fa}
#caption{flex:auto;font-weight:600}p{color:#a5b3bd;line-height:1.55}kbd{font-family:inherit;color:white}
</style>
<small> DARKPROJECT &nbsp; / &nbsp; ALPHA 0.0.0.7 </small>
<h1>Visual review</h1>
<nav aria-label="Capture sets"></nav>
<figure><img id="image" alt=""></figure>
<footer><button id="prev" aria-label="Previous capture">&#8592;</button><button id="next" aria-label="Next capture">&#8594;</button>
<button id="play" hidden>Play</button>
<span id="caption" aria-live="polite"></span><output id="count"></output>
<input id="scrub" type="range" min="0" step="1" aria-label="Capture number"><a id="native" target="_blank" rel="noopener">Open original</a></footer>
<p>Use <kbd>←</kbd> and <kbd>→</kbd> to step through a set. Motion sets show every third frame. Play loops the samples at half speed.
Wardrobe pairs show each outfit from both sides on three builds. These captures document the review in progress.</p>
<script>
const sets=DATA, get=id=>document.getElementById(id), slider=get('scrub')
let rows=[], index=0, timer=null, frames=[]
function stop(){
 clearInterval(timer)
 timer=null
 get('play').textContent='Play'
}
get('play').onclick=()=>{
 if(timer){stop();return}
 get('play').textContent='Pause'
 timer=setInterval(()=>{if(get('image').complete)show(index+1)},100)
}
function show(n){
 index=(Number(n)+rows.length)%rows.length
 const [label,path]=rows[index]
 get('image').src=path
 get('image').alt=label
 get('caption').textContent=label
 get('native').href=path
 get('count').textContent=(index+1)+' / '+rows.length
 slider.value=index
}
for(const [group,list] of Object.entries(sets)){
 const b=document.createElement('button')
 b.textContent=group
 b.onclick=()=>{
  document.querySelectorAll('nav button').forEach(el=>el.setAttribute('aria-pressed',el===b))
  stop()
  rows=list
  const sequence=list.every(([label])=>label.startsWith('Frame '))
  get('play').hidden=!sequence
  frames=sequence ? rows.map(([,url])=>{const img=new Image();img.src=url;return img}) : []
  slider.max=list.length-1
  show(0)
 }
 document.querySelector('nav').append(b)
}
get('prev').onclick=()=>show(index-1)
get('next').onclick=()=>show(index+1)
slider.oninput=()=>{stop();show(slider.value)}
document.addEventListener('keydown',e=>{
 if(e.key==='ArrowRight'||e.key==='ArrowLeft'){e.preventDefault();stop();show(index+(e.key==='ArrowRight'?1:-1))}
})
document.querySelector('nav button').click()
</script></html>"""
(build / "Review-0.0.0.7.html").write_text(html.replace("DATA", json.dumps(groups)), encoding="utf-8")
print(sum(map(len, groups.values())), "verified images in", len(groups), "sets")
