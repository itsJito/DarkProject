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
