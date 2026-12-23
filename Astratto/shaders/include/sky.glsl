#include "include/climate_map.glsl"
uniform vec3 uSkyZenith, uSkyHorizon, uSunDir, uSunCol, uMoonDir;
uniform float uRainbow;
uniform float uDay, uRain, uTime, uLightning;
// 2.15: the caller's cloud colours (linear), weighted in by uSkyLook
uniform vec3 uCloudLit, uCloudDark;
uniform float uSkyLook;
// 2.15: open sea past the land {x0, z0, x1, z1} at uSeaLevel, to the horizon; colours linear
uniform float uSeaOn, uSeaLevel;
uniform vec4 uLand;
uniform vec3 uSeaShallow, uSeaDeep;
float h21(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h21(i), h21(i + vec2(1, 0)), f.x), mix(h21(i + vec2(0, 1)), h21(i + vec2(1, 1)), f.x), f.y); }
vec3 skyBase(vec3 d) { return mix(uSkyHorizon, uSkyZenith, smoothstep(-0.025, 0.43, d.y)); }
/**
 * 1.0, atmospheric scattering: the light of the sun (or moon) scattered once on its way to the eye, laid over the
 * base gradient (which stands for everything scattered more than once). Rayleigh scattering by the air - blue, even
 * in every direction - and Mie scattering by haze - white, thrown forward, the glow round the sun. Both are
 * integrated analytically along the view ray through air whose thickness grows toward the horizon, and the sun's
 * own light is thinned by the air it crossed first, which is what reddens it when it is low.
 */
vec3 skyScatter(vec3 d) {
    const vec3 bR = vec3(0.0128, 0.0297, 0.0728);
    float bM = 0.006 + 0.030 * uRain;
    vec3 ext = bR + vec3(bM);
    float am = 1.0 / (max(d.y, 0.0) + 0.09), amS = 1.0 / (max(uSunDir.y, 0.0) + 0.09);
    float mu = dot(d, uSunDir);
    float pR = 0.0597 * (1.0 + mu * mu);
    const float g = 0.76;
    float pM = 0.0796 * (1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * mu, 1.5);
    vec3 inS = (bR * pR * 4.1 + vec3(bM) * pM * 2.2) * (1.0 - exp(-ext * am)) / ext;
    return uSunCol * exp(-ext * amS) * inS * (1.0 - uRain * 0.7);
}
vec3 skyColor(vec3 d) {
    vec3 col = skyBase(d) + skyScatter(d) * mix(1.0, 0.35, uSkyLook);
    float sd = max(dot(d, uSunDir), 0.0);
    col += uSunCol * (pow(sd, 1700.0) * 4.6 + pow(sd, 14.0) * 0.12) * (1.0 - uRain * 0.8) * step(-0.05, uSunDir.y);
    // Keep a defined disc and a warmer band near a low sun.
    float lowSun = (1.0 - smoothstep(0.0, 0.2, abs(uSunDir.y))) * step(0.0, uSunDir.y);
    col += uSunCol * lowSun * (1.0 - uRain) * (smoothstep(0.99972, 0.99991, sd) * 24.0 + pow(sd, 38.0) * 0.65);
    float md = max(dot(d, uMoonDir), 0.0);
    col += vec3(0.8, 0.85, 0.95) * pow(md, 1500.0) * 1.2 * (1.0 - uDay);
    if (uVolumeOn!=0) {
        // The volume pass integrates the actual clouds from the camera to the nearest surface.
        if (d.y>0. && uDay<.35) col+=vec3(step(.9975,h21(floor(d.xz/(d.y+.3)*300.))))*(.35-uDay)*.9;
        if (uRainbow>0. && d.y>0.) {
            float radius=dot(d,-uSunDir);
            vec3 bands=(vec3(.741,.750,.759)-radius)*124.;
            col+=exp(-bands*bands)*uRainbow*.15*smoothstep(.01,.13,d.y);
        }
        return col;
    }
    if (d.y > 0.0) {
        // (2.14, gamefixes: every weather polished) the cloud deck: a warped, many-layered field drifting on the wind,
        // thickening with the overcast; lit from the sun's side and shadowed on the far side of each billow (the field
        // sampled again a step toward the sun), dark-bellied under a heavy sky, a silver edge where thin cloud crosses
        // the sun - it was one flat pale smear at any weather
        vec2 cp = d.xz / (d.y + 0.12) * 1.7 + vec2(uTime * 0.012, uTime * 0.004);
        cp += (vec2(n2(cp * 0.6 + 3.1), n2(cp * 0.6 - 1.7)) - 0.5) * 1.3;
        float c = n2(cp) * 0.5 + n2(cp * 2.1) * 0.27 + n2(cp * 4.3) * 0.15 + n2(cp * 8.9) * 0.08;
        float cover = mix(0.64, 0.19, smoothstep(0.18, 0.97, uRain));
        float cl = smoothstep(cover, cover + 0.19, c + 0.065 * (n2(cp * 17.0) - 0.5)) * smoothstep(0.005, 0.14, d.y);
        float thick = smoothstep(cover, cover + 0.55, c);
        vec2 toSun = uSunDir.xz / max(length(uSunDir.xz), 1e-3) * 0.22;
        float c2 = n2(cp + toSun) * 0.5 + n2((cp + toSun) * 2.1) * 0.27 + n2((cp + toSun) * 4.3) * 0.15;
        float shade = clamp(0.57 + (c - c2) * 3.45 - 0.23 * thick, 0.0, 1.0);
        float sunUp = max(uSunDir.y, 0.0);
        vec3 lit = mix(uSkyHorizon * 0.72, uSkyHorizon * 1.12 + uSunCol * 0.16 * sunUp, shade);
        // the look's own clouds: shade to light across each billow, the dark bellies where it's thick
        vec3 lookLit = mix(uCloudDark, uCloudLit, shade) * mix(1.0, 0.82, thick);
        lit = mix(lit, lookLit, uSkyLook);
        // Low light catches the thin front edge while storm bases stay cool.
        lit += uSunCol * lowSun * (1.0 - thick) * (1.0 - uRain) * pow(sd, 4.0) * 0.55;
        lit *= mix(vec3(1.0), vec3(0.36, 0.45, 0.58), uRain * thick);
        col = mix(col, lit, cl * 0.9);
        col += uSunCol * pow(sd, 10.0) * 0.35 * cl * (1.0 - thick) * (1.0 - uRain) * step(-0.05, uSunDir.y);
        // 1.0: lightning lights the cloud from inside - unevenly, brightest where the cloud is thickest
        col += vec3(0.62, 0.68, 0.90) * uLightning * (0.9 + 3.2 * cl * c);
        if (uDay < 0.35) col += vec3(step(0.9975, h21(floor(d.xz / (d.y + 0.3) * 300.0)))) * (0.35 - uDay) * 0.9 * (1.0 - cl);
    }
    return col;
}

// ---- 2.15: the open sea
// A registered coast carries signed distance in metres. The default sky
// continues to use the rectangular boundary supplied by the caller.
layout(binding=15) uniform sampler2D uShoreMap;
uniform int uCoastalField;
uniform vec4 uField;
vec2 fieldUV(vec2 p) { return (p-uField.xy)*uField.zw; }
float seaShore(vec2 p) {
    if (uCoastalField == 0) return max(max(uLand.x - p.x, p.x - uLand.z), max(uLand.y - p.y, p.y - uLand.w));
    vec2 uv = fieldUV(p);
    vec2 rg = textureLod(uShoreMap, uv, 0.0).rg;
    return (dot(rg,vec2(65280.0,255.0))-32768.0)/64.0 + length((uv-clamp(uv,0.0,1.0))/uField.zw);
}
// how far along dir the eye meets open sea, or -1
float seaT(vec3 dir, vec3 cam) {
    if (uSeaOn < 0.5 || dir.y > -1e-4 || cam.y <= uSeaLevel) return -1.0;
    float t = (uSeaLevel - cam.y) / dir.y;
    return seaShore((cam + dir * t).xz) > 0.0 ? t : -1.0;
}
// the swell: long rollers off the open water plus chop, faded with distance so it never shimmers
float seaH(vec2 p) {
    float h = sin(dot(p, vec2(0.11, 0.07)) + uTime * 0.9) * 0.5 + sin(dot(p, vec2(-0.05, 0.13)) + uTime * 0.7) * 0.4;
    h += (n2(p * 0.35 + vec2(uTime * 0.25, uTime * 0.1)) - 0.5) * 0.9 + (n2(p * 1.1 - vec2(uTime * 0.4, -uTime * 0.3)) - 0.5) * 0.35;
    return h;
}
vec3 seaNormal(vec2 p, float t) {
    float e = 0.15 + t * 0.004, k = 0.22 / (1.0 + t * 0.012);
    float hx = seaH(p + vec2(e, 0.0)) - seaH(p - vec2(e, 0.0)), hz = seaH(p + vec2(0.0, e)) - seaH(p - vec2(0.0, e));
    return normalize(vec3(-hx / (2.0 * e) * k, 1.0, -hz / (2.0 * e) * k));
}
vec3 seaColor(vec3 dir, vec3 cam, float t) {
    vec3 P = cam + dir * t;
    float d = seaShore(P.xz);
    vec3 n = seaNormal(P.xz, t);
    vec3 r = reflect(dir, n); r.y = max(r.y, 0.015);
    float fres = 0.02 + 0.98 * pow(1.0 - max(dot(-dir, n), 0.0), 5.0);
    vec3 refl = skyColor(normalize(r));
    // the body: turquoise over the shelf by the shore, deep blue out; brighter where a wave's face turns to the sun
    vec3 body = mix(uSeaShallow, uSeaDeep, smoothstep(3.0, 70.0, d));
    body *= 0.85 + 0.3 * max(dot(n, normalize(uSunDir + vec3(0.0, 0.3, 0.0))), 0.0);
    vec3 col = mix(body, refl, fres);
    // the sun's road on the water: a hard glint and a broad glow (golden at sunset)
    float sr = max(dot(normalize(r), uSunDir), 0.0);
    col += uSunCol * (pow(sr, 700.0) * 5.0 + pow(sr, 40.0) * 0.22) * step(-0.05, uSunDir.y) * (1.0 - uRain * 0.85);
    // surf: broken white along the shore, rolling in
    float foam = (1.0 - smoothstep(0.0, 4.0, d)) * smoothstep(0.45, 0.75, n2(P.xz * 0.9 + vec2(uTime * 0.3)) + 0.35 * sin(d * 2.2 - uTime * 1.4));
    vec3 foamCol = mix(uCloudLit, vec3(dot(uSkyHorizon, vec3(0.33)) * 1.6), 1.0 - uSkyLook);
    col = mix(col, foamCol, clamp(foam, 0.0, 1.0) * 0.8);
    return col;
}
