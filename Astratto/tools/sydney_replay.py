"""Run deterministic 60 Hz Sydney replays and compare saved poses and outcomes."""
import argparse, json, math, pathlib, subprocess, os
from pathlib import Path

HERE=Path(__file__).resolve().parents[1]
LAB=HERE/'native/bin/windows-x64/astratto_sydney_lab.exe'
CASES=['push','walkhit','runhit','wall','stairs','slope','getup','die']
BONES=[(0,1),(1,2),(1,3),(3,4),(4,5),(1,6),(6,7),(7,8),(2,9),(9,10),(10,11),(2,12),(12,13),(13,14)]

def floor(case,p):
    z=p[2]
    if case=='stairs': return 4+min(3,max(0,int(z)-17))
    if case=='slope' and abs(z-20.7)<4.8: return max(4,5.3+.2/math.cos(.245)+(z-20.7)*math.tan(.245))
    return 4

def metrics(case,frames):
    # Landmarks are centres, not the collision hull. Penetration is a lower bound.
    base=frames[0][2]
    rest=[math.dist(base[a],base[b]) for a,b in BONES]
    contact=settled=None
    slide=penetration=stretch=rebound=0
    quiet=0
    last=base
    first=None
    for t,state,p in frames:
        assert all(math.isfinite(x) for v in p for x in v)
        for i,(a,b) in enumerate(BONES):
            stretch=max(stretch,math.dist(p[a],p[b])-rest[i])
        penetration=max(penetration,max(floor(case,v)-v[1] for v in p))
        if contact is None and state in (2,3,5) and any(p[i][1]-floor(case,p[i])<.14 for i in (0,1,2,5,8)):
            contact=t
            first=p[2][1]
        if contact is not None and state in (2,3,5):
            if p[2][1]-floor(case,p[2])<.24:
                slide+=math.hypot(p[2][0]-last[2][0],p[2][2]-last[2][2])
            first=min(first,p[2][1])
            if t-contact<.5: rebound=max(rebound,p[2][1]-first)
            quiet=quiet+1 if max(map(math.dist,last,p))<.003 else 0
            if quiet>=12 and settled is None: settled=t-.1833
        last=p
    if len(frames)<60 or any(not 0 < b[0]-a[0] < .018 for a,b in zip(frames,frames[1:])):
        raise ValueError(f'{case}: incomplete 60 Hz capture')
    falls=sum(b[1]==2 and a[1]!=2 for a,b in zip(frames,frames[1:]))
    return dict(falls=falls,contact_s=contact,settled_s=settled,slide_m=round(slide,4),penetration_m=round(penetration,4),
                stretch_m=round(stretch,4),rebound_m=round(rebound,4),end_state=frames[-1][1])

def run(out,config):
    out.mkdir(exist_ok=True,parents=True)
    env={k:v for k,v in os.environ.items() if not k.startswith('LAB_')}
    env.update(config)
    results={}
    for case in CASES:
        dump=out/(case+'.txt')
        args=[LAB,case,'--dir','0','-1','--impulse','210','--dump',dump]
        log=subprocess.run(args,env=env,capture_output=True,text=True,check=True).stdout
        (out/(case+'.log')).write_text(log)
        if 'INVALID' in log: raise RuntimeError(log)
        frames=[]
        for row in dump.read_text().splitlines():
            v=list(map(float,row.split()))
            frames.append([v[0],int(v[1]),[v[i:i+3] for i in range(3,48,3)]])
        results[case]=metrics(case,frames)
        (out/(case+'.json')).write_text(json.dumps(frames))
        print(case,results[case])
    (out/'results.json').write_text(json.dumps(dict(config=config,metrics=results),indent=2))

    return results

def check(results):
    limits=dict(push=.10, walkhit=.20, runhit=.75, wall=.60, stairs=.50, slope=.45, getup=.25, die=.25)
    errors=[]
    for case,r in results.items():
        if r['stretch_m']>.035 or r['penetration_m']>.03 or r['slide_m']>limits[case] or r['rebound_m']>.18:
            errors.append(case+' contact limits')
        if case!='wall' and r['contact_s'] is None: errors.append(case+' missing contact')
        if case in ('push','walkhit','runhit','wall','getup') and (r['end_state']!=0 or r['falls']!=1):
            errors.append(case+' failed recovery')
        if case=='die' and (r['end_state']!=5 or r['settled_s'] is None): errors.append('death did not settle')
    if errors: raise SystemExit(', '.join(errors))

if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('out',type=Path)
    p.add_argument('--config',type=Path)
    p.add_argument('--compare',type=Path)
    p.add_argument('--check',action='store_true')
    a=p.parse_args()
    results=run(a.out,json.loads(a.config.read_text()) if a.config else {})
    if a.compare:
        data=[{k:json.loads((base/(k+'.json')).read_text()) for k in CASES} for base in (a.compare,a.out)]
        template=Path(__file__).with_suffix('.html').read_text()
        (a.out/'compare.html').write_text(template.replace('/*DATA*/',json.dumps(data)).replace('/*BONES*/',json.dumps(BONES)),encoding='utf8')
    if a.check: check(results)
