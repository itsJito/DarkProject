#include "include/climate_map.glsl"
uniform vec4 uCanopyWind; // wind bearing in XZ, seconds, normalized gust

// One deformation for the visible mesh and all shadow cascades. Signed per-vertex travel in
// metres keeps roots fixed. Negative weights are woody supports, positive weights can flutter.
void canopyWind(inout vec3 p,inout vec3 n,vec4 data) {
    float travel=abs(data.w);
    if (uClimateOn==0 || travel<=.0001) return;
    float speed=textureLod(uClimateTerrain,climateUV(p.xz),0.).a*20.;
    float gust=uCanopyWind.w*2.-1.;
    float force=clamp(speed*(1.+.15*gust)/11.,0.,1.);
    vec2 direction=uCanopyWind.xy/max(length(uCanopyWind.xy),.01);
    vec2 across=vec2(-direction.y,direction.x);
    vec2 flow=vec2(dot(p.xz,direction),dot(p.xz,across));
    // Frequencies are integer multiples of a 4096 s loop, so wrapping the clock cannot pop a branch.
    float time=uCanopyWind.z*.00153398079;
    float swell=sin(time*1007.-flow.x*.145+flow.y*.039);
    float counter=sin(time*1609.-flow.x*.247-flow.y*.094+.035*p.y);
    float wave=.63*swell+.37*counter;
    vec2 lean=direction*(.56+.32*wave+.065*gust)+across*.115*counter;
    float drop=-.062*force*dot(lean,lean);
    float flutter=0.;
    if (data.w>0.) {
        vec4 climate=climateAt(p.xz);
        float phase=dot(p,vec3(.73,.96,.84));
        flutter=(.63*sin(time*4249.+phase)+.37*sin(time*7243.-phase*1.7))*(1.-.24*climate.a);
        lean+=across*.055*flutter;
        drop+=.12*flutter-.071*climate.a-.03*climate.g;
    }
    float amplitude=travel*force;
    p+=vec3(lean.x,drop,lean.y)*amplitude;
    // Rotate the normal with the local bend. The linearized tilt keeps back and face lighting paired.
    vec2 tilt=force*(lean*.16+across*(.095*flutter))*smoothstep(0.,.17,travel);
    n=normalize(n+vec3(tilt.x*n.y,-dot(tilt,n.xz),tilt.y*n.y));
}
