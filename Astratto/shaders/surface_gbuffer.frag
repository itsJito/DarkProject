#include "include/head.glsl"
#include "include/sky.glsl"
uniform sampler2D uTintField, uMaterial, uDetail;
uniform int uKind, uMode;
uniform float uWet;
uniform vec3 uCam;
in vec3 vP, vN;
in vec4 vData;
layout(location=0) out vec4 oAlbedo;
layout(location=1) out vec4 oNormal;
layout(location=2) out vec4 oMat;

const mat2 spin = mat2(.773,-.6344,.6344,.773);

// Three planes on steep strata. World-space frequencies are intentionally
// unrelated. Each octave is warped by a coarser one in a different basis.
vec2 shift(vec2 id) {
    vec3 v=fract(id.xyx*vec3(.1031,.1030,.0973));
    v += dot(v,v.yzx+33.33);
    return fract((v.xx+v.yz)*v.zy);
}
// Triangular lattice of independently translated material samples. The UV
// gradients come from the continuous coordinates, not the discontinuous IDs.
vec4 stochastic(vec2 p) {
    vec2 a=dFdx(p), b=dFdy(p);
    vec2 q=mat2(1.,-.57735,0.,1.1547)*p*2.43;
    vec2 cell=floor(q), f=fract(q);
    bool low=f.x+f.y<1.;
    if (!low) f=1.-f;
    vec3 w=vec3(1.-f.x-f.y,f);
    w *= w;
    w /= dot(w,vec3(1.));
    vec2 c=low?cell:cell+1.;
    float k=low?1.:-1.;
    vec4 v=w.x*textureGrad(uDetail,p+shift(c),a,b)
          +w.y*textureGrad(uDetail,p+shift(c+vec2(k,0)),a,b)
          +w.z*textureGrad(uDetail,p+shift(c+vec2(0,k)),a,b);
    return (v-.5)*inversesqrt(dot(w,w))+.5;
}
vec4 relief(vec3 p, vec3 weights) {
    vec4 y=stochastic(p.xz);
    vec4 x=stochastic(p.zy+vec2(.327,.103));
    vec4 z=stochastic(p.xy+vec2(.079,.279));
    return weights.x*x + weights.y*y + weights.z*z;
}

void main() {
    vec3 n = normalize(vN);
    if (uKind==1) {
        vec3 facet = normalize(cross(dFdx(vP),dFdy(vP)));
        n = normalize(mix(n,facet,.53));
    }
    vec2 uv = fieldUV(vP.xz);
    vec4 field = texture(uTintField,uv);
    vec4 controls = texture(uMaterial,uv);
    float stone = controls.r, sand = controls.g, arid = controls.b, stream = controls.a;
    vec3 albedo = field.rgb;
    float ao = field.a;
    float dist = length(vP-uCam);
    float coast = seaShore(vP.xz);
    if (uKind == 1) {
        albedo = mix(vData.rgb,field.rgb,.27);
        ao = vData.a;
        stone = 1.;
        sand = 0.;
    }
    vec3 weight = pow(abs(n),vec3(5.));
    weight /= max(dot(weight,vec3(1.)),.0001);
    vec3 p = vP;
    vec4 fieldNoise = stochastic(spin*p.xz*.00291);
    p.xz += (fieldNoise.rg-.5)*1.36;
    p.y += .19*(fieldNoise.b-.5);
    vec4 stratum = relief(p*.0192,weight);
    float lamina = vP.y+.053*vP.x-.083*vP.z+stratum.r*1.62+.64*fieldNoise.g;
    p.xz = spin*p.xz + (stratum.br-.5)*.13;
    vec4 mid = relief(p*.1049,weight);
    p.xz = spin*p.xz;
    vec4 fine = relief(p*.6892,weight);
    float vein = smoothstep(.59,.91,mid.g+.14*stratum.b);
    float hueCast = fieldNoise.r-.5;
    float seams = .5+.5*cos(lamina*1.32+4.8*mid.r+stratum.g*3.)*(1.-smoothstep(.26,1.65,fwidth(lamina)));
    float fissures = (1.-smoothstep(.15,.4,mid.g))*(.66+.34*stratum.g);
    float grains = fine.a-.5;
    float blotch = mid.r-.5;
    float grit = fine.b-.5;
    float soil = stratum.r-.5;
    float grass = (1.-stone)*(1.-sand);
    float grassTufts = smoothstep(.29,.69,mid.b*.54+fine.r*.24+stratum.b*.22);
    float rock = smoothstep(.27,.68,stone+.35*soil+.21*blotch);
    float beach = smoothstep(.17,.75,sand+.31*soil+.16*blotch);
    float fleck = smoothstep(.64,.88,fine.g+.16*mid.r);
    float swash = sin(2.76*coast+mid.r*.5+stratum.r*9.9);
    vec3 olive = mix(vec3(-.05,.026,.014),vec3(.11,.035,-.018),arid);
    albedo += grass*((grassTufts-.5)*vec3(.116,.105,.036)+olive*soil);
    albedo += rock*((.019*seams+.12*soil-.012)*vec3(1.,.91,.82)+vec3(.026,.009,-.014)*vein);
    albedo += .03*beach*vec3(1.,.7,.31)*swash*(1.-smoothstep(2.,19.,-coast));
    float variation = .11*hueCast+.23*soil+.21*blotch+.19*grit+.19*grains;
    variation += rock*(.10*vein-.28*fissures+.17*(stratum.g-.5));
    variation += grass*(.28*(mid.b-.5)+.22*(fine.r-.5));
    variation += beach*(.12*fleck+.10*grains);
    albedo *= clamp(1.+variation,.42,1.5);
    float damp = (1.-smoothstep(-.5,6.,-coast+1.6*soil+.7*blotch));
    vec4 weather=uClimateOn!=0 ? climateAt(vP.xz) : vec4(0.,0.,0.,uWet);
    float moisture=weather.a;
    float wet = clamp(max(damp,stream*.72)+moisture*.55,0.,1.);
    albedo *= mix(vec3(1.),vec3(.72,.795,.855),wet);
    // Tangent perturbation fades as a feature approaches the pixel footprint.
    vec3 flecks = (mid.rbg-.5)*.33+(stratum.bgr-.5)*.22;
    flecks += (fine.rab-.5)*.25*(1.-smoothstep(3.,24.,dist));
    vec3 tilt = flecks*mix(1.,1.6,rock)*mix(1.,.31,beach);
    tilt += vec3(.04,-.095,.08)*(fissures+seams*.42)*rock;
    vec3 N = normalize(n+(tilt-n*dot(n,tilt))*(1.-smoothstep(70.,450.,dist)));
    float slump = smoothstep(.55,.92,1.-n.y);
    albedo *= 1.-slump*(.16+.24*stratum.b);
    albedo += vec3(.024,.019,.017)*rock*(seams-.5);
    // Regional atmospheres cast a light-space shadow in the deferred sunlight pass.
    if (uClimateOn==0) {
        vec2 shadeUV = (vP.xz-uSunDir.xz*(720.-vP.y)/max(.32,uSunDir.y))*.00043;
        float veil = stochastic(shadeUV+vec2(.003,-.001)*uTime).r;
        albedo *= mix(.78,1.05,smoothstep(.18,.59,veil));
    }
    float rough = clamp(.88-.16*rock+.14*grit-.49*wet,.18,.98);
    // A downpour leaves a patchwork of sky reflections on level ground. Let
    // the high spots dry first and keep the vertical faces of the cliffs rough.
    if (uClimateOn!=0 && moisture>.22 && dist<160.) {
        float basin=.48*mid.g+.34*stratum.r+.18*fine.a;
        float pool=smoothstep(.22,.87,moisture)*smoothstep(.986,.999,n.y)*
                   smoothstep(.77-.27*moisture,.88-.27*moisture,basin)*
                   (1.-smoothstep(65.,160.,dist))*(1.-.55*grass);
        vec3 ripple=vec3(grit,0.,grains)*weather.g*.083;
        N=normalize(mix(N,vec3(0.,1.,0.)+ripple,pool*.91));
        float grazing=pow(1.-max(dot(N,normalize(uCam-vP)),0.),3.);
        albedo=mix(albedo,uSkyHorizon*(.38+.32*grazing),pool*(.18+.48*grazing));
        rough=mix(rough,.12+.05*weather.g,pool);
    }
    if (uKind == 3) {
        albedo = texture(uDetail,vData.xy).rgb;
        ao = vData.w;
        rough = vData.z;
        N = n;
    }
    if (uMode == 2) albedo = mix(vec3(.19,.57,.32),vec3(.9,.18,.06),smoothstep(.72,.8,1.-n.y+.55));
    oAlbedo = vec4(clamp(albedo,.012,.98),0.);
    oNormal = vec4(N*.5+.5,0.);
    oMat = vec4(rough,0.,ao,packLight(.7+.3*ao,0.));
}
