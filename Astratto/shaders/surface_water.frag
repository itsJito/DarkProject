#include "include/head.glsl"
#include "include/sky.glsl"
#include "include/climate_water.glsl"
#include "include/bank.glsl"
uniform sampler2D uScene, uDepth, uDetail;
uniform vec2 uScreen;
uniform vec3 uCam,uAmbient;
uniform mat4 uInvPV, uPV;
in vec3 vP,vN;
in vec4 vData;
layout(location = 0) out vec4 oColor;

vec3 scenePoint(vec2 uv,float d) {
    vec4 p = uInvPV*vec4(uv*2.-1.,d*2.-1.,1.);
    return p.xyz/p.w;
}
vec4 mirror(vec3 dir, float offset) {
    float stride = .36+offset*.25;
    vec3 p = vP+dir*stride;
    for (int i=0;i<22;i++) {
        vec4 clip = uPV*vec4(p,1.);
        if (clip.w<.1) break;
        vec2 uv = clip.xy/clip.w*.5+.5;
        if (any(lessThanEqual(uv,vec2(.001)))||any(greaterThanEqual(uv,vec2(.999)))) break;
        float d = textureLod(uDepth,uv,0.).r;
        if (d<1. && clip.z/clip.w>d*2.-1.) {
            vec3 q = scenePoint(uv,d);
            if (length(p-q)<stride*2.4 && q.y>vP.y-.04) {
                vec2 f=smoothstep(vec2(.0),vec2(.072),min(uv,1.-uv));
                return vec4(textureLod(uScene,uv,0.).rgb,.94*f.x*f.y);
            }
        }
        stride*=1.27;
        p+=dir*stride;
    }
    return vec4(0.);
}
void main() {
    float dist=length(vP-uCam);
    vec3 V = normalize(uCam-vP);
    vec2 screen = gl_FragCoord.xy / uScreen;
    vec2 current = vData.xy;
    float speed = length(current);
    float edge = vData.z;
    float river = smoothstep(.03,.26,speed);
    vec2 u = vP.xz;
    vec2 wave = vec2(.28,.17)+current;
    vec2 heading = normalize(wave+.03);
    mat2 rotate = mat2(heading,vec2(-heading.y,heading.x));
    vec2 q = (u - wave*uTime)*rotate;
    q += (texture(uDetail,u*.00183).rg-.5)*3.6 + vec2(sin(u.y*.047),cos(u.x*.053))*.95;
    vec4 rip = texture(uDetail,q*vec2(.041,.117));
    vec4 flecks = texture(uDetail,(q+vec2(uTime*.09,0.))*vec2(.118,.25));
    vec4 grain = texture(uDetail,u*.043 + vec2(.02,-.014)*uTime);
    vec2 slope = (rip.rb-.5)*.26+(grain.rg-.5)*.12+(flecks.br-.5)*.080;
    slope += .021*sin(q*vec2(1.9,3.1)+.77*uTime);
    slope *= (1.-smoothstep(15.,240.,dist))*(.57+.42*river);
    if (uClimateOn!=0) {
        float rain=climateAt(vP.xz).g;
        slope*=1.+.39*rain;
        float ripples=rain*(1.-smoothstep(5.,44.,dist));
        if (ripples>.001) {
            vec2 rings=texture(uDetail,u*.51+vec2(-.04,.08)*uTime).rg-.5;
            slope+=rings*.09*ripples;
        }
    }
    vec3 N = normalize(vN+vec3(slope.x,0.,slope.y));
    vec3 R = reflect(-V,N);
    R.y=max(.014,R.y);
    vec3 reflected = reflectedWeather(vP,normalize(R),skyColor(normalize(R)),uPV,uDepth);
    if (dist<265.) {
        vec4 sr = mirror(R,dist*.025);
        reflected = mix(reflected,sr.rgb,sr.a*(1.-smoothstep(180.,265.,dist)));
    }
    float f = .035+.66*pow(1.-max(dot(N,V),0.),4.2);
    vec2 coord = clamp(screen+slope*.093,vec2(.001),vec2(.999));
    float d = texture(uDepth,coord).r;
    if (d<=gl_FragCoord.z) { coord=screen; d=texture(uDepth,coord).r; }
    vec3 bed = texture(uScene,coord).rgb;
    vec3 below = scenePoint(coord,d);
    float path = min(30.,length(vP-below));
    float depth = min(path,max(0.,vP.y-below.y));
    float foam = smoothstep(.69,.88,rip.g*.24+flecks.r*.47+grain.b*.29+.15*edge);
    float sun = max(0.,uSunDir.y);
    vec3 scatter = mix(vec3(.018,.194,.134),vec3(.007,.069,.076),smoothstep(.3,14.,path));
    scatter += vec3(.004,.033,.025)*(grain.r-.48);
    scatter *= (.36+.71*sun)*uDay+.017;
    vec3 trans = exp(-path*vec3(.9,.39,.34));
    float sunTrans=uVolumeOn!=0 ? skyTransmission(vP,uSunDir) : 1.;
    vec3 col = mix(mix(scatter,bed,trans)*mix(.82,1.,sunTrans),reflected,f);
    vec3 H = normalize(V+uSunDir);
    col += uSunCol*(.055*pow(max(dot(H,N),0.),68.)+.82*pow(max(dot(H,N),0.),1550.))*sunTrans;
    float lace = max(foam*river*min(1.,speed*.68),.38*foam*(1.-smoothstep(.01,.26,depth)));
    col = mix(col,uAmbient*.69+uSunCol*.46,lace*.91);
    float mist = 1.-exp(-.00018*dist);
    oColor=vec4(weatherOverWater(bankApply(mix(col,uAmbient,mist),vP,uCam),screen), .93+.07*smoothstep(.0,.48,depth));
}
