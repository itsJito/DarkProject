"""Build an offline gallery from a packaged skyLook, coastLook, scenarioPoints and walkQa run."""
from pathlib import Path
import sys
from html import escape

folder = Path(sys.argv[1]).resolve()
if not folder.is_dir():
    raise SystemExit('Pass the packaged screenshot directory')
html = ['''<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Tropica | Lighting and motion</title>
<style>
body{background:#10171c;color:#eef5f9;margin:4vw;font:16px system-ui}
h1{font-size:clamp(26px,4vw,54px);letter-spacing:-.04em;margin-bottom:0}
p,figcaption{color:#b6c7d3} a{color:#8ae4cf} h2{margin:2em 0 .5em}
nav{display:flex;gap:1em;flex-wrap:wrap}
section{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(360px,100%),1fr));gap:12px}
figure{margin:0} img{display:block;width:100%;aspect-ratio:16/9;object-fit:contain;background:#090f13}
figcaption{margin:6px 0 12px} .motion{grid-template-columns:repeat(auto-fill,minmax(210px,1fr))}
</style><h1>Tropica</h1><p>Alpha 0.0.1.6 &nbsp; / &nbsp; Lighting and motion review</p>
<nav><a href="#day">Day cycle</a><a href="#coast">Shoreline</a><a href="#life">Street life</a>
<a href="#motion">Motion on threes</a></nav>''']

def group(label, files, motion=False):
    items=[]
    for title,path in files:
        if not path.is_file():
            continue
        url=escape(path.name)
        caption=escape(title)
        items.append(f'<figure><a href="{url}"><img loading="lazy" src="{url}" alt="{caption}"></a><figcaption>{caption}</figcaption></figure>')
    if items:
        css='motion' if motion else 'scene'
        html.append(f'<h2>{escape(label)}</h2><section class="{css}">'+''.join(items)+'</section>')

html.append('<div id="day"></div>')
for name,clock in [('sunrise','06:12'),('morning','08:30'),('day','12:00'),('golden','17:12'),
                   ('late-golden','17:48'),('sunset','18:18'),('afterglow','18:33'),('twilight','18:51'),
                   ('dusk','19:12'),('blue-hour','19:48'),('night','23:00'),('cloudy','12:00'),('rain','13:00')]:
    group(clock+'  /  '+name.replace('-',' ').title(),
          [(view.title(),folder/f'sky-{name}-{view}.png') for view in ('street','high')])
html.append('<div id="coast"></div>')
for name in ('sunrise','day','sunset','dusk','cloudy','storm'):
    group(name.title(),[(view.title(),folder/f'{view}-{name}.png') for view in ('coast','beach')])
html.append('<div id="life"></div>')
group('Street life',[(p.stem.replace('-',' ').title(),p) for pat in ('walk-*','phone-*','city-*') for p in sorted(folder.glob(pat+'.png'))])
html.append('<div id="motion"></div>')
for title,prefix in [('Dog','pet-omar'),('Cat','pet-grace'),('Walk','stride')]:
    group(title,[('Frame '+p.stem.split('-')[-1],p) for p in sorted(folder.glob(prefix+'-*.png'))],True)
(folder/'review.html').write_text('\n'.join(html)+'</html>',encoding='utf-8')
