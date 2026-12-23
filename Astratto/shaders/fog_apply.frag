#include "include/head.glsl"
#include "include/sky.glsl"
#include "include/bank.glsl"
in vec2 vUV;
layout(location=0) out vec4 oColor;
uniform sampler2D uColor, uFog, uDepth;
uniform vec2 uFogSize;
uniform int uUseFog;
uniform mat4 uInvPV;
uniform vec3 uCam, uAmbient, uFogCol;
uniform float uDensity, uHeightBase, uMaxDist, uNear, uFar;
// 0.6, the fog bank: past uWall.x the world dissolves and by uWall.y it is gone, well inside the distance the
// world is drawn to; the sky is the same bank seen from below (uWall.z of it at the horizon, uWall.w overhead).
// Nothing ever appears out of clear air. 1.0: see BANK for what the world dissolves into, and from where.
float lin(float d) { return 2.0 * uNear * uFar / (uFar + uNear - (d * 2.0 - 1.0) * (uFar - uNear)); }
void main() {
    vec3 col = texture(uColor, vUV).rgb;
    float zc = texture(uDepth, vUV).r;
    vec4 c = uInvPV * vec4(vUV * 2.0 - 1.0, zc * 2.0 - 1.0, 1.0);
    vec3 P = c.xyz / c.w;
    vec3 ray = P - uCam;
    float L = max(length(ray), 1e-3);
    vec3 dir = ray / L;
    // 0.4.7 (gamefixes: fog did not cover the sky) how much of the sky the bank takes in this direction - the clouds of the
    // march included, which are laid over everything below
    float skyK = zc >= 1.0 ? max(bankSkyK(dir), edgeSkyK(dir, uCam)) : 0.0;
    // 2.15: open sea is real distance, not sky: it hazes out well past the bank (nothing on it pops in)
    float ts = zc >= 1.0 ? seaT(dir, uCam) : -1.0;
    if (ts > 0.0) {
        // The distant fallback sea meets the same sky as the displaced mesh.
        // A uniform fog colour here cut a hard strip through the sun reflection.
        float haze = smoothstep(uWall.x, uWall.y * 6.0, length((uCam + dir * ts - uFogOrigin).xz));
        col = mix(col, skyColor(dir), haze);
        skyK *= haze;
    }
    if (zc >= 1.0) col = mix(col, uWallCol, skyK);
    else {
        // the air past the end of the march: thinner with height, lit by the open sky (aerial perspective)
        float rest = L - uMaxDist;
        if (rest > 0.0 && uUseFog != 0) {
            float h = P.y - uHeightBase;
            float tr = exp(-uDensity * (h < -3.0 ? 2.2 : exp(-max(h, 0.0) * 0.045)) * rest);
            col = col * tr + (1.0 - tr) * uAmbient * uFogCol;
        }
        col = bankApply(col, P, uCam);
    }
    if (uCoastalField != 0 && uVolumeOn == 0 && zc < 1.0) {
        // Exponential height haze with a cooler mountain fill. Keep the
        // overhead survey clear by integrating over horizontal distance.
        float horizontal = length(ray.xz);
        float trans = exp(-uDensity*horizontal*exp(-max(0.,P.y+uCam.y)*.0011));
        float forwardGlow = pow(max(dot(dir,uSunDir),0.),5.);
        vec3 air = mix(uSkyHorizon,vec3(.3,.5,.71)*uDay,.35) + uSunCol*.085*forwardGlow;
        col = mix(air,col,trans);
    }
    if (uUseFog == 0) { oColor = vec4(col, 1.0); return; }
    // the small haze, blown back up by depth so it doesn't bleed round silhouettes. nine taps, smoothly weighted: the march
    // is jittered per texel, and four taps left that jitter sat all over the night sky like a hairnet
    vec4 sum = vec4(0.0);
    float w = 0.0, lc = min(lin(zc), uMaxDist);
    vec2 base = floor(vUV * uFogSize) + 0.5;
    vec2 f = vUV * uFogSize - base;
    vec2 wa = 0.5 * (0.5 - f) * (0.5 - f), wb = 0.75 - f * f, wc = 0.5 * (0.5 + f) * (0.5 + f);
    for (int i = 0; i < 9; i++) {
        ivec2 o = ivec2(i % 3, i / 3);
        vec2 uv = (base + vec2(o) - 1.0) / uFogSize;
        float lz = min(lin(textureLod(uDepth, uv, 0.0).r), uMaxDist);
        float bw = (o.x == 0 ? wa.x : o.x == 1 ? wb.x : wc.x) * (o.y == 0 ? wa.y : o.y == 1 ? wb.y : wc.y);
        float k = bw / (0.02 + abs(lz - lc) / max(lc, 1.0) * 24.0) + 1e-5;
        sum += texture(uFog, uv) * k; w += k;
    }
    vec4 fog = sum / w;
    oColor = vec4(mix(col * fog.a + fog.rgb, uWallCol, skyK), 1.0);
}
