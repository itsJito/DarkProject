"""Measure the exported surface using the same two alternating triangle planes as Astratto."""
import csv
import gzip
import json
import struct

import register
from register import GAME, QA, geometry, require
import numpy as np
from shapely import LineString, Polygon, contains_xy, union_all, points, distance


def read():
    with gzip.open(GAME/"terrain.pdt","rb") as f:
        magic,w,d,step,x0,z0=struct.unpack("<4siii2f",f.read(24))
        require(magic==b"PDT1" and step==2,"bad terrain format")
        h=np.frombuffer(f.read((w+1)*(d+1)*2),dtype="<u2").reshape(d+1,w+1)
        h=h.astype(np.float32)*.01-80
    def sample(x,z):
        i=np.floor(x-x0).astype(int)
        j=np.floor(z-z0).astype(int)
        u,v=x-x0-i,z-z0-j
        a,b,c,e=h[j,i],h[j,i+1],h[j+1,i],h[j+1,i+1]
        return np.where((i^j)&1,np.where(u+v<1,a+u*(b-a)+v*(c-a),e+(1-u)*(c-e)+(1-v)*(b-e)),
                        np.where(u>=v,a+u*(b-a)+v*(e-b),a+v*(c-a)+u*(e-c)))
    return h,sample


def terrain_grades(geo, sample, routes, output):
    """Undeveloped ground, including steep approaches. No grade or access claim."""
    def percentiles(grade):
        return list(np.round(np.percentile(grade,[50,95,100])*100, 2))

    cities = {}
    for key, region in geo.items():
        if region["kind"] not in ("city", "district"):
            continue
        polygon = Polygon(region["points"])
        x0,z0,x1,z1 = polygon.bounds
        x,z = np.meshgrid(np.arange(x0,x1,2),np.arange(z1,z0,-2))
        mask = contains_xy(polygon,x,z)
        h = sample(x,z)
        dz,dx = np.gradient(h,2)
        grade = np.hypot(dz,dx)[mask]
        cities[key] = dict(samples=int(mask.sum()), min_max_m=np.round([h[mask].min(),h[mask].max()],2).tolist(),
                           median_p95_max_pct=percentiles(grade))
        if region["kind"] == "city":
            print(key,"median, p95, max undeveloped grade (%)",cities[key]["median_p95_max_pct"])
    summary = dict(version=register.VERSION, axes="X=E, Y=H, Z=-N", sampling_m=2,
                   source="Unbuilt ground on the 1 m terrain. Includes banks and beaches.", regions=cities)
    (output/"urban-relief.json").write_text(json.dumps(summary,indent=2)+"\n",encoding="utf8")
    if not routes:
        return
    channels = union_all([LineString(g["points"]).buffer(g["width"]*.5) for g in geo.values()
                          if g["kind"] in ("river","canal")])
    with (output/"route-ground-grades.csv").open("w", encoding="utf8", newline="") as f:
        table = csv.writer(f, lineterminator="\n")
        table.writerow(["route","region","length_m","height_min_m","height_max_m","on_water_samples",
                        "median_grade_pct","p95_grade_pct","max_grade_pct","max_dry_10m_grade_pct",
                        "worst_dry_E","worst_dry_N"])
        for route in routes:
            line = np.asarray(route["points"],dtype=float)
            chain = np.r_[0.,np.cumsum(np.linalg.norm(np.diff(line,axis=0),axis=1))]
            require(chain[-1] > 0, "Empty centerline "+route["id"])
            d = np.linspace(0,chain[-1],int(np.ceil(chain[-1]))+1)
            x,n = (np.interp(d,chain,axis) for axis in line.T)
            h = sample(x,-n)
            wet = distance(channels,points(x,-n)) <= 0
            span = min(10,len(d)-1)
            dry = np.convolve(wet,np.ones(span+1),"valid") == 0
            grade = np.abs(np.diff(h)/np.diff(d))
            long = np.abs((h[span:]-h[:-span]) / (d[span:]-d[:-span]))
            k = int(np.argmax(np.where(dry,long,-1)))
            k0 = k+span//2
            worst = [round(long[k]*100,2),round(x[k0],3),round(n[k0],3)] if dry.any() else ["","",""]
            table.writerow([route["id"],route["region"],round(chain[-1],2),round(h.min(),2),round(h.max(),2),
                            wet.sum(),*percentiles(grade),*worst])
    print(len(routes),"route profiles. Heights include the bed at reserved crossings. Dry grades exclude water.")


def verify():
    terrain,sample=read()
    geo=geometry()
    report={}
    for name,water in geo.items():
        if water["kind"] not in ("island","lake","river","canal"):
            continue
        profile=water.get("profile")
        channels=profile is not None
        r=water.get("width",0)*.5
        parts=[]
        controls=water.get("controls",range(len(water["points"])))
        for i,(a,b) in enumerate(zip(water["points"],water["points"][1:])):
            vec=b-a
            length=np.linalg.norm(vec)
            t=np.arange(0,length,.25)/length
            q=a+np.outer(t,vec)
            right=np.array([-vec[1],vec[0]])/length
            if channels:
                w,bed=(np.array(profile[i])[:,None]+np.outer(np.subtract(profile[i+1],profile[i]),t))
                depth=w-sample(*q.T)
                for side in (-1,1):
                    rim=sample(*(q+side*r*right).T)-w
                    bank=sample(*(q+side*(r+.75)*right).T)-w
                    interior=sample(*(q+side*(r-.75)*right).T)-w
                    # A sample added to round a bend is not a new river mouth.
                    ok=(t*length>(r+1 if i in controls else 0))&((1-t)*length>(r+1 if i+1 in controls else 0))
                    parts.append(np.stack([depth,rim,bank,interior,ok,*q.T],axis=-1))
            else:
                level=water.get("surface",0.)
                parts.append(np.stack([sample(*q.T)-level,*q.T],axis=-1))
        values=np.concatenate(parts)
        if channels:
            depth,rim,bank,inland,ok,x,z=values.T
            k=ok.astype(bool)
            record=dict(samples=len(depth)//2, min_depth_m=float(depth.min()),max_depth_m=float(depth.max()),
                        dry_axis=int(np.sum(depth<=0)//2), wet_outer_bank=int(np.sum(bank[k]<0)),
                        exposed_inner_bank=int(np.sum(inland[k]>0)), bank_checks=int(k.sum()),
                        max_bank_vertical_error_m=float(np.max(abs(rim[k]))), p99_bank_vertical_error_m=float(np.percentile(abs(rim[k]),99)))
            u=int(np.argmin(depth))
            record["min_depth_EN"]=[round(x[u],3),round(-z[u],3)]
        else:
            e,x,z=values.T
            record=dict(samples=len(x),p99_vertical_error_m=float(np.percentile(abs(e),99)),
                        max_vertical_error_m=float(abs(e).max()),mean_vertical_error_m=float(abs(e).mean()))
            k=int(np.argmax(abs(e)))
            record["largest_offset_EN"]=[round(x[k],3),round(-z[k],3)]
            # The channel bed must remain submerged where the river meets a
            # shoreline. Report those openings separately from bank errors.
            clear = np.ones(len(x),dtype=bool)
            for r in geo.values():
                if r["kind"] != "river":
                    continue
                for u,v in r["points"][[0,-1]]:
                    clear &= np.hypot(x-u,z-v) > r["width"] + 2
            record["away_from_mouths"] = dict(samples=int(clear.sum()),
                p99_vertical_error_m=float(np.percentile(abs(e[clear]),99)),
                max_vertical_error_m=float(abs(e[clear]).max()))
        report[name]=record
        print(name," ".join(f"{k}={v:.3f}" if isinstance(v,float) else f"{k}={v}" for k,v in record.items()))
    (QA/"water.json").write_text(json.dumps(dict(build=register.BUILD,version=register.VERSION,author="Shadow",spacing_m=.25,
        bank_test_offset_m=.75,bank_end_exclusion="half width plus 1 m from each control",results=report),
        indent=2)+"\n",encoding="utf8")
    require(np.isfinite(terrain).all() and abs(terrain.max()-480)<.01,"height")
    require(all(row.get("dry_axis",0)==0 for row in report.values()),"disconnected channel")
    require(all(row.get("wet_outer_bank",0)==row.get("exposed_inner_bank",0)==0 for row in report.values()),
            "bank width")
    path = GAME/"routes.json"
    routes = json.loads(path.read_text(encoding="utf8"))["routes"] if path.is_file() else []
    terrain_grades(geo,sample,routes,QA)


if __name__=="__main__":
    verify()
