#include "include/climate_map.glsl"
layout(binding=8) uniform sampler3D uCloudNoise;
uniform vec2 uClimateDrift;
const float cloudBottom=.49, cloudTop=2.32;

// The terrain exposure field lowers condensation onto high ground. World coordinates never
// follow the observer. A rising windward parcel can merge into the free deck above the ridge.
float coarseCloud(vec3 p,vec4 local,float lift,out float height) {
    float h=p.y/uClimatePeak;
    float base=1.25-.32*local.x-.13*local.y-.49*lift;
    base=max(base,cloudBottom);
    float top=min(cloudTop,base+.56+.36*local.x+.27*local.y+.21*lift);
    height=(h-base)/(top-base);
    if (height<=0. || height>=1.) return -1.;
    vec3 q=p;
    q.xz-=uClimateDrift;
    q.y*=1.34;
    q.x+=.21*p.y;
    vec4 shape=textureLod(uCloudNoise,q/2048.,0.);
    float billow=dot(shape,vec4(.72,.15,.09,.04));
    float cover=clamp(local.r+lift*(.35+.09*local.r),0.,1.);
    float cap=smoothstep(.40,1.,height);
    float profile=.37*(1.-smoothstep(0.,.17,height))+.42*cap;
    float threshold=mix(.748,.208,cover)+profile;
    return billow-threshold;
}

// Erode only occupied samples. Differing advection at the rim changes the silhouette in flight.
float fineCloud(vec3 p,float coarse,float height,float distanceToEye) {
    float detail=1.-smoothstep(1050.,4900.,distanceToEye);
    if (coarse<=0. || detail<=.0) return smoothstep(.0,.14,coarse);
    vec3 q=vec3(p.xz-uClimateDrift*.9375,p.y);
    vec4 n=textureLod(uCloudNoise,q/512.,0.);
    float rim=dot(n.gba,vec3(.59,.26,.15));
    rim=mix(1.-rim,rim,smoothstep(.08,.42,height));
    return smoothstep(0.,.12,coarse-detail*.105*rim);
}
