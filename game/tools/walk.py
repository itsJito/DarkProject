"""Walks everybody in a scene through the map without the game, and names whatever they'd bump into. About two seconds.

    python game/tools/walk.py [intro] [--all]

Reads missions/NAME.skript, data/stages.json and the DevMap. !!! is somebody walking into a block, a lamp, water or each other, or
standing in one. --all prints everybody's comings and goings too. It knows the commands the intro uses, a new one that moves people has to be added.
Hoodie: made this after giving David hell for a lamp post, and then it found eleven in mine
"""
import json,re,sys,math,subprocess
from pathlib import Path
G=Path(__file__).resolve().parents[1]; NAME=next((a for a in sys.argv[1:] if a[0]!='-'),'intro'); ALL='--all' in sys.argv
S=json.load(open(G/'src/main/resources/data/stages.json',encoding='utf-8')); PLAN=G/'build/tmp/walk-plan.txt'; CLS=G/'build/tmp/jc/dark/world/DevCity.class'
if not PLAN.is_file() or PLAN.stat().st_mtime<CLS.stat().st_mtime:
    java,_,cp=[l.strip().strip('"') for l in open(G/'build/city-launch.txt',encoding='utf-8').read().split('\n')[:3]]
    subprocess.run([java,'-Xmx400m','-cp',f"{G/'build/tmp/jc'};{cp}",str(G/'tools/walk/Plan.java'),str(PLAN)],check=True)
solid=set()
for l in open(PLAN):
    p=l.split()
    if len(p)==2 or int(p[0])>2: solid.add((int(p[0]),int(p[1])))   # the sea by the ferry's got a dock over it
def world(o,r,a): return o[0]+a,o[1]+r
up={}
def raise_(n):
    o=S['maps']['devcity'][n]; s=set()
    for b in S['sets'][n]['blocks']:
        for r in range(b[1],b[4]+1):
            for y in range(b[2],b[5]+1):
                for a in range(b[3],b[6]+1):
                    x,z=world(o,r,a)
                    if y in(0,1): s.add((math.floor(x),math.floor(z)))
    up[n]=s
cur=None; pos={}; go={}; t=0.; nxt=0; var={'scplayer':'scplayer'}; hit={}; out=[]; near={}
def mark(n): m=S['sets'][cur]['marks'][n]; return world(S['maps']['devcity'][cur],m[0],m[1])
DT=1/60
def blocked(p,n):
    for i in range(math.floor(p[0]-.3),math.floor(p[0]+.3)+1):
        for j in range(math.floor(p[1]-.3),math.floor(p[1]+.3)+1):
            if (i,j) in solid or any((i,j) in u for u in up.values()):
                dx=max(i-p[0],0,p[0]-i-1); dz=max(j-p[1],0,p[1]-j-1)
                if math.hypot(dx,dz)<.28: return i,j
def step():
    global t
    t+=DT
    for n in list(go):
        x,z,v=go[n]; p=pos[n]; d=math.hypot(x-p[0],z-p[1])
        if d<v*DT*1.2: pos[n]=(x,z); del go[n]; out.append(f'{t:6.2f}  {n} there'); continue
        pos[n]=(p[0]+(x-p[0])/d*v*DT,p[1]+(z-p[1])/d*v*DT); b=blocked(pos[n],n)
        if b and (n,b) not in hit: hit[n,b]=t; out.append(f'{t:6.2f}  !!! {n} walks into {b} at ({pos[n][0]:.1f},{pos[n][1]:.1f})')
    l=list(pos)
    for i in range(len(l)):
        for j in range(i):
            d=math.dist(pos[l[i]],pos[l[j]]); k=(l[i],l[j])
            if d<.62 and (l[i] in go or l[j] in go) and k not in near: near[k]=1; out.append(f'{t:6.2f}  !!! {k[0]} and {k[1]} bump, {d:.2f} m')
def until(f,n=60*30):
    while not f():
        step(); n-=1
        if n<0: out.append(f'{t:6.2f}  !!! waited forever'); return
body=open(G/f'src/main/missions/{NAME}.skript',encoding='utf-8').read(); body=body[re.search(r'^LOAD_CUTSCENE',body,re.M).start():body.index('intro_wait:') if 'intro_wait:' in body else len(body)]
rolling=None
for l in body.split('\n'):
    w=l.split('//')[0].split()
    if not w: continue
    c=w[0]
    if c=='SET_AREA_VISIBLE': cur=w[1][4:].lower(); raise_(cur)
    elif c=='REQUEST_IPL': raise_(w[1])
    elif c=='REMOVE_IPL': up.pop(w[1])
    elif c=='START_CUTSCENE': t=0.
    elif c=='CREATE_CUTSCENE_CHAR': pos[w[3]]=mark(w[2]); b=blocked(pos[w[3]],w[3]); out.append(f'{t:6.2f}  {w[3]} at {w[2]}'+(f' !!! INSIDE {b}' if b else ''))
    elif c=='SET_CHAR_AT_MARK': pos[w[1]]=mark(w[2]); go.pop(w[1],0); b=blocked(pos[w[1]],w[1]); out.append(f'{t:6.2f}  {w[1]} put at {w[2]}'+(f' !!! INSIDE {b}' if b else ''))
    elif c=='DELETE_CHAR': pos.pop(w[1]); go.pop(w[1],0)
    elif c=='SET_CHAR_OBJ_GOTO_MARK': go[w[1]]=(*mark(w[2]),float(w[3]))
    elif c=='CARRY_CUTSCENE_TO_AREA':
        o=S['maps']['devcity'][cur]; n=w[1][4:].lower(); q=S['maps']['devcity'][n]; dx,dz=q[0]-o[0],q[1]-o[1]; p=pos['scplayer']; pos['scplayer']=(p[0]+dx,p[1]+dz); g=go['scplayer']; go['scplayer']=(g[0]+dx,g[1]+dz,g[2]); cur=n; out.append(f'{t:6.2f}  == carried to {n}')
    elif c=='WAIT' and w[1]!='0': e=t+int(w[1])/1000; until(lambda:t>=e)
    elif c=='cs_next': nxt=int(w[2])/1000
    elif c=='GOSUB' and w[1]=='intro_wait':
        if t>nxt+.05: out.append(f'{t:6.2f}  !!! late, wanted {nxt}')
        until(lambda:t>=nxt)
    elif c=='WHILE' and 'HAS_CHAR_ARRIVED' in w: n=w[-1]; until(lambda:n not in go)
    elif c=='WHILE' and 'LOCATE_CHAR_AT_MARK' in w: n,m,r=w[3],mark(w[4]),float(w[5]); until(lambda:math.dist(pos[n],m)<=r)
    elif c in('CHAR_SAY','CHAR_SHOUT'):
        p=pos['scplayer']; q=pos[w[1]]; out.append(f'{t:6.2f}  {w[1]} says {w[2]}, {math.dist(p,q):.1f} m from the player ({q[0]-p[0]:+.1f} ahead, {q[1]-p[1]:+.1f} right)')
print('\n'.join(l for l in out if ALL or '!!!' in l)); print(f'{t:.1f} s, player at {pos["scplayer"]}')
