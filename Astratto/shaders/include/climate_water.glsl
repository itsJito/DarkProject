// Water is forward rendered after the opaque atmosphere. Restore the volume between the eye and the
// water, and sample the actual cloud radiance above it for the reflected sky where the camera sees it.
layout(binding=5) uniform sampler2D uClimateFog;
vec3 weatherOverWater(vec3 colour,vec2 screen) {
    if (uVolumeOn==0) return colour;
    vec4 air=textureLod(uClimateFog,screen,0.);
    return air.rgb+air.a*colour;
}
vec3 reflectedWeather(vec3 position,vec3 direction,vec3 sky,mat4 viewProjection,sampler2D sceneDepth) {
    if (uVolumeOn==0) return sky;
    vec3 point=position+direction*min(5400.,max(0.,1.34*uClimatePeak-position.y)/max(.02,direction.y));
    vec4 projected=viewProjection*vec4(point,1.);
    vec2 uv=projected.xy/max(.01,projected.w)*.5+.5;
    vec2 edge=min(uv,1.-uv);
    float inView=smoothstep(.0,.062,min(edge.x,edge.y));
    if (inView>0. && textureLod(sceneDepth,uv,0.).r>=1.) {
        vec4 reflected=textureLod(uClimateFog,uv,0.);
        sky=mix(sky,reflected.rgb+sky*reflected.a,inView);
    }
    return sky;
}

#include "include/rain_hit.glsl"
uniform vec4 uCanopyWind; // shares the wrapped weather clock with precipitation
vec2 impactSlope(vec2 xz,float distanceMetres,float rain) {
    if (rain<.001 || distanceMetres>15.) return vec2(0.);
    vec4 hit=rainHit(floor(xz*2.),uCanopyWind.z);
    if (hit.w>rain || hit.z<=0. || hit.z>.35) return vec2(0.);
    vec2 radius=xz-hit.xy;
    float r=length(radius);
    // Two damped capillary waves. Stay inside the cell even at maximum radius.
    float front=r-.36*hit.z;
    float wave=clamp(1.-abs(front)*58.,0.,1.)-.63*clamp(1.-abs(front+.023)*60.,0.,1.);
    return radius/max(.004,r)*(.14*wave*(1.-smoothstep(.06,.35,hit.z))*(1.-smoothstep(5.,15.,distanceMetres)));
}
