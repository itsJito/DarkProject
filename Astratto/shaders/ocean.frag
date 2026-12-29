#include "include/head.glsl"
#include "include/sky.glsl"
#include "include/climate_water.glsl"
#include "include/bank.glsl"
#include "include/ocean_field.glsl"
// 2.16: the ocean's surface: slopes from the cascades (and the wakes), Fresnel between what lies under it - the seabed
// seen through water that eats red first, and scattered blue-green - and what it reflects: the scene on the screen
// (SSR), then the low reflection map of the near scenery, then the sky. Light through the crests, the sun's road, and foam
// where the surface folds, the surf breaks or a hull churns it.
in vec3 vWorld;
in vec2 vSample;
in float vShore, vDepth, vBreak, vDist;
uniform vec3 uCam, uAmbient;
uniform mat4 uPV, uInvPV;
uniform sampler2D uSceneColor, uSceneDepth, uReflection, uWaterNoise;
uniform sampler2D uFlowField;
uniform vec4 uFlowGrid;
uniform int uWaterDye;
uniform int uSSR, uHasReflection;
uniform vec2 uScreen;
uniform float uFoamTex;
layout(location = 0) out vec4 oColor;
vec4 sceneReflection(vec3 P, vec3 R) {
    float stepLen = 0.5;
    vec3 pos = P + R * stepLen;
    for (int i = 0; i < 32; i++) {
        vec4 c = uPV * vec4(pos, 1.0);
        if (c.w <= 0.05) break;
        vec2 uv = c.xy / c.w * 0.5 + 0.5;
        if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) break;
        float sd = textureLod(uSceneDepth, uv, 0.0).r;
        if (sd < 1.0) {
            vec4 s = uInvPV * vec4(uv * 2.0 - 1.0, sd * 2.0 - 1.0, 1.0);
            vec3 S = s.xyz / s.w;
            if (distance(S, uCam) < distance(pos, uCam) - 0.05 && distance(S, pos) < stepLen * 2.0 + 0.5) {
                vec2 edge = smoothstep(vec2(0.0), vec2(0.08), uv) * (1.0 - smoothstep(vec2(0.92), vec2(1.0), uv));
                return vec4(textureLod(uSceneColor, uv, 0.0).rgb, edge.x * edge.y * (1.0 - float(i) / 32.0));
            }
        }
        stepLen *= 1.2;
        pos += R * stepLen;
    }
    return vec4(0.0);
}
void main() {
    float coast = uCoastalField == 0 ? vShore : seaShore(vWorld.xz);
    if (coast < -uShelf.w) discard;
    float dist = length(vWorld - uCam);
    // slopes: dh/dx over the stretch of the choppy grid, per cascade, then the shore's lift and the wake on top
    vec2 slope = vec2(0.0);
    float foam = 0.0, amp = shoal(vDepth);
    for (int c = 0; c < 3; c++) {
        float w = cascadeW(c, vDist);
        if (w <= 0.0) continue;
        vec3 uv = vec3(vSample / uCascadeL[c], float(c));
        vec4 dv = texture(uOceanDeriv, uv);
        slope += dv.xy / max(vec2(0.08), 1.0 + dv.zw) * w;
        foam += texture(uOceanDisp, uv).w * w;
    }
    slope *= amp;
    vec4 wk = wakeAt(vWorld.xz);
    slope += wk.yz;
    vec2 impact=vec2(0.);
    if (uClimateOn!=0 && dist<15.) impact=impactSlope(vWorld.xz,dist,climateAt(vWorld.xz).g);
    slope+=impact;
    vec3 N = normalize(vec3(-slope.x, 1.0, -slope.y));
    // far off, the waves are finer than a pixel: the surface reads rougher and flatter
    N = normalize(mix(N, vec3(0.0, 1.0, 0.0), smoothstep(400.0, 2500.0, dist) * 0.6));
    // Include the displaced mesh normal where shallow-water crests bend and break.
    vec3 surface = cross(dFdx(vWorld), dFdy(vWorld));
    if (dot(surface, surface) > 1e-12) {
        surface = normalize(surface) * (surface.y < 0.0 ? -1.0 : 1.0);
        N = normalize(mix(N, surface, 0.42 * (1.0 - smoothstep(3.0, 10.0, vDepth))));
    }
    vec3 V = normalize(uCam - vWorld);
    if (dot(N, V) < 0.02) N = normalize(N + V * (0.02 - dot(N, V)));
    vec3 R = reflect(-V, N);
    R.y = max(R.y, 0.01);
    R = normalize(R);
    float fres = 0.02 + 0.98 * pow(1.0 - max(dot(N, V), 0.0), 5.0);
    // ---- what it reflects
    vec3 refl = reflectedWeather(vWorld,R,skyColor(R),uPV,uSceneDepth);
    vec2 screen = gl_FragCoord.xy / uScreen;
    if (uHasReflection != 0) {
        vec4 pr = texture(uReflection, clamp(screen + N.xz * vec2(0.04, 0.06), vec2(0.002), vec2(0.998)));
        refl = mix(refl, pr.rgb, pr.a);
    }
    if (uSSR != 0 && dist < 260.0) { vec4 sr = sceneReflection(vWorld + N * 0.05, R); refl = mix(refl, sr.rgb, sr.a); }
    // ---- what it lets through: the bed under clear water (the real one where the scene has it, else the shelf's sand)
    vec3 sigma = vec3(0.45, 0.075, 0.05);      // absorption per m: red goes first, so the shallows run turquoise
    float sunUp = clamp(uSunDir.y * 3.0, 0.0, 1.0);
    vec3 light = uSunCol * max(uSunDir.y, 0.0) + uAmbient * 1.2 + uSkyZenith * 0.3;
    vec3 deep = uSeaDeep * (0.35 + 0.65 * sunUp) + uSeaShallow * 0.04;
    float path = vDepth / max(dot(N, V), 0.25);
    vec3 bed = vec3(0.76, 0.70, 0.55) * light * 0.6;
    vec2 rs = clamp(screen + N.xz * 0.03, vec2(0.002), vec2(0.998));
    float sd = texture(uSceneDepth, rs).r;
    vec4 cs = uPV * vec4(vWorld, 1.0);
    if (sd < 1.0 && sd > cs.z / cs.w * 0.5 + 0.5) {
        vec4 s = uInvPV * vec4(rs * 2.0 - 1.0, sd * 2.0 - 1.0, 1.0);
        path = distance(s.xyz / s.w, vWorld);
        bed = texture(uSceneColor, rs).rgb;
    }
    vec3 tr = exp(-sigma * path);
    vec3 body = bed * tr + mix(uSeaShallow * (0.5 + 0.5 * sunUp), deep, 1.0 - exp(-path * 0.08)) * (1.0 - tr);
    if (uCoastalField != 0) {
        vec4 shoalInfo = textureLod(uShoreMap,fieldUV(vWorld.xz),0.0);
        float depth = max(0.,max(coast*.064,shoalInfo.b*26.84));
        float bar = shoalInfo.a-.5;
        float shape = .5*n2(vWorld.xz*.018) + .28*n2(vWorld.xz*.052)+.22*n2(vWorld.xz*.1);
        float water = clamp((depth + 6.1*bar + 3.*shape)/27.,0.,1.);
        vec3 reef = mix(uSeaShallow*(.62+.44*shape+bar*.38),deep,smoothstep(.06,1.,water));
        reef *= .56+.44*sunUp;
        body = mix(mix(bed,reef,1.-exp(-.34*max(.0,coast))),reef,smoothstep(.8,6.,depth));
    }
    // light through a crest, back-lit: the green-blue glow under a wave's lip
    float crest = clamp(texture(uOceanDisp, vec3(vSample / uCascadeL[0], 0.0)).y * 0.4 * amp + 0.3, 0.0, 1.0);
    float sss = pow(max(dot(V, -normalize(uSunDir + vec3(0.0, 0.25, 0.0))), 0.0), 4.0) * crest * sunUp;
    body += uSeaShallow * uSunCol * sss * 0.9;
    if (uWaterDye != 0) {
        vec2 cell = (vWorld.xz + N.xz * .23 - uFlowGrid.xy) / uFlowGrid.z;
        if (all(greaterThanEqual(cell, vec2(0))) && all(lessThan(cell, vec2(uFlowGrid.w)))) {
            float dye = texture(uFlowField, cell / vec2(textureSize(uFlowField,0))).a;
            body = mix(body, vec3(.31,.009,.012) * (light * .65 + .12), 1.0-exp(-3.2*dye));
        }
    }
    float sunTrans=uVolumeOn!=0 ? skyTransmission(vWorld,uSunDir) : 1.;
    vec3 col = mix(body*mix(.84,1.,sunTrans), refl, fres);
    // the sun's road: a sharp glint, softer farther off
    float rough = mix(0.04, 0.18, smoothstep(50.0, 1500.0, dist));
    vec3 H = normalize(V + uSunDir);
    float ndh = max(dot(N, H), 0.0), a2 = rough * rough * rough * rough;
    float D = a2 / (3.14159 * pow(ndh * ndh * (a2 - 1.0) + 1.0, 2.0));
    col += uSunCol * D * fres * 0.25 * step(-0.02, uSunDir.y) * (1.0 - uRain * 0.85)*sunTrans;
    col+=length(impact)*(.28+.48*abs(dot(V.xz,normalize(impact+vec2(.00001)))))*uDay*vec3(.68,.84,1.);
    // ---- foam: folds, breaking surf, wakes; broken up by a noise so it reads as lace, not paint
    float lace = texture(uWaterNoise, vWorld.xz * 0.11 + vec2(uTime * 0.01)).r * 0.6 + texture(uWaterNoise, vWorld.xz * 0.37 - vec2(uTime * 0.02)).g * 0.4;
    float shoreWash = (1.0 - smoothstep(0.0, 1.2, abs(vShore))) * (0.28 + 0.22 * sin(uTime * 1.5 + lace * 5.0));
    // Let broken water drain between crests. Use the existing noise samples for channels.
    float channels = smoothstep(0.24, 0.69, lace);
    float broken = max(foam * amp * 0.85, vBreak * 0.98) * mix(0.38, 1.0, channels);
    float f = clamp(max(broken, max(wk.w, shoreWash)), 0.0, 1.0);
    float bubbles = n2(vWorld.xz * 3.4 + uTime * 0.32);
    f = smoothstep(0.22, 0.96, f * (0.33 + 0.48 * lace + 0.5 * bubbles));
    if (uCoastalField != 0) {
        float lobe = n2(vWorld.xz*.065+uTime*.033);
        float crestLine = cos(coast*.46+uTime*1.35+lobe*3.1+.65*lace);
        float breaker = smoothstep(.47,.99,crestLine)*smoothstep(2.,6.,coast)*(1.-smoothstep(8.,34.,coast));
        float wash = 1.-smoothstep(.3,2.6,abs(coast-1.25*lace));
        float edge = (wash*.94+breaker*.73)*smoothstep(.27,.66,.42*bubbles+.43*lace+.23*lobe);
        f = max(f*(1.-smoothstep(30.,65.,coast))*(1.-smoothstep(100.,430.,dist)),edge*(1.-smoothstep(500.,2700.,dist)*.37));
    }
    vec3 foamCol = light * 0.81 + uAmbient * 0.28;
    col = mix(col, foamCol, f * 0.9);
    // ---- the air: sea haze to the horizon, well past the land's fog bank (nothing out here pops in)
    float haze = smoothstep(uWall.x, uWall.y * 6.0, length((vWorld - uFogOrigin).xz)) * 0.9;
    if (uCoastalField!=0) haze = .68*smoothstep(2600.,13000.,dist);
    vec3 ray = normalize(vWorld - uCam);
    col = mix(col, bankSky(ray), max(haze, 1.0-smoothstep(0.0,0.018,-ray.y)));
    // the water fades in over the last of the beach (no hard line on the sand)
    float a = smoothstep(0.0, 0.25, vDepth + 0.08) * mix(0.32 + 0.65 * f, 1.0, smoothstep(-1.5, 0.4, vShore));
    if (uCoastalField != 0) a = smoothstep(-1.45,.12,coast);
    oColor = vec4(weatherOverWater(col,screen), a);
}
