"""Shadow 0.0.2.1 · height signals for triplanar strata, turf, gravel and surf."""
import register
import numpy as np
from PIL import Image
from scipy import ndimage as nd
from scipy.spatial import cKDTree

F = np.float32
N = 1024
z,x = np.mgrid[0:N,0:N].astype(F)/N
rng = np.random.default_rng(83126)


def noise(k):
    return nd.map_coordinates(rng.standard_normal((k,k),dtype=F), [z*k,x*k], order=3,mode="grid-wrap")


def fractures(k, roughness):
    jitter = np.stack((noise(k)*.19+noise(k*5)*.04,noise(k)*.20+noise(k*6)*.036),axis=-1)
    p = np.stack((x,z),axis=-1) + jitter*(roughness/k)
    cloud = cKDTree(rng.random((k*k,2)),boxsize=1)
    dist,ids = cloud.query(p%1,k=2)
    step = (dist[:,:,1]-dist[:,:,0])*k
    shape = np.minimum(1.,np.sqrt(step)*1.41)
    facet = rng.uniform(-.22,.22,k*k)[ids[:,:,0]]
    return (shape-.5)*.69+facet


def build():
    f = [.96*noise(6), .68*noise(14), .50*noise(29), .39*noise(53), .34*noise(121), .32*noise(241), .24*noise(477)]
    red = .49+sum(f)*.14
    green = .46+fractures(13,.46)*.65+fractures(32,.57)*.37+.11*sum(f[3:])
    blue = .45+fractures(83, .29)*.46+.17*sum(f[2:])+.10*noise(355)
    alpha = .5+.16*noise(461)+.13*rng.standard_normal(x.shape)
    rgba = np.clip(np.stack([red,green,blue,alpha],axis=-1)*255,0,255).astype('uint8')
    Image.fromarray(rgba).save(register.GAME/"relief.png")


if __name__=="__main__":
    build()
