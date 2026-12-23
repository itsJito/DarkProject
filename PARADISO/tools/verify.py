"""Measure the exported surface using the same two alternating triangle planes as Astratto."""
import gzip
import json
import struct

import register
from register import GAME, QA, require
from terrain import geometry
import numpy as np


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
        parts,regions=[],[]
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
                    ok=(t*length>r+1)&((1-t)*length>r+1)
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
        report[name]=record
        print(name," ".join(f"{k}={v:.3f}" if isinstance(v,float) else f"{k}={v}" for k,v in record.items()))
    (QA/"water.json").write_text(json.dumps(dict(build=register.BUILD,author="Shadow",spacing_m=.25,
        bank_test_offset_m=.75,bank_end_exclusion="half width plus 1 m from each control",results=report),
        indent=2)+"\n",encoding="utf8")
    require(np.isfinite(terrain).all() and abs(terrain.max()-480)<.01,"height")
    require(all(row.get("dry_axis",0)==0 for row in report.values()),"disconnected channel")


if __name__=="__main__":
    verify()
