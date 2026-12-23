#include "include/head.glsl"
#include "include/sky.glsl"
#include "include/ocean_field.glsl"
// 2.16: the ocean's mesh: rings round the eye, finest underfoot, displaced by the FFT field, the surf and the wakes
layout(location = 0) in vec2 aOffset;
uniform mat4 uPV;
uniform vec3 uCam;
uniform float uOceanTime;
out vec3 vWorld;
out vec2 vSample;
out float vShore, vDepth, vBreak, vDist;
void main() {
    vec2 p = uCam.xz + aOffset;
    float dist = length(aOffset);
    if (uCoastalField != 0) {
        // Keep the close rings at full density and extend the outer ones
        // beyond the full survey. The fragment stage still resolves the rim.
        p += aOffset * (smoothstep(305.0,1360.0,dist)*9.0);
        dist = length(p-uCam.xz);
    }
    float d, h;
    vec2 q = shoreWarp(p, d, h);
    float amp = shoal(h);
    vec3 disp = vec3(0.0);
    for (int c = 0; c < 3; c++) {
        float w = cascadeW(c, dist);
        if (w > 0.0) disp += textureLod(uOceanDisp, vec3(q / uCascadeL[c], float(c)), 0.0).xyz * w;
    }
    disp *= amp;
    float br;
    disp += surf(p, d, h, uOceanTime, br);
    disp.y += wakeAt(p).x;
    // Depth-limited breakers. A wave higher than 0.78 times the depth sheds energy.
    float limit = max(0.01, 0.39 * h);
    float crest = disp.y;
    disp.y = limit * tanh(crest / limit);
    disp.xz *= smoothstep(0.0, 2.5, h);
    br = max(br, smoothstep(0.8, 1.5, crest / limit) * smoothstep(0.0, 0.35, h));
    // Match Fluids.swell on the simulation clock. The FFT adds local chop.
    float longWave = 0.157*d + 0.18*sin(dot(p,vec2(0.11,0.08))) + 1.24*uTime;
    float crossWave = dot(p,vec2(0.28,-0.19)) + 1.82*uTime;
    disp.y += smoothstep(0.0,6.0,d)*(0.13+0.23*min(1.0,sqrt(uSurf.x/3.15)))*
              (sin(longWave)+0.36*sin(crossWave)) *
              (0.91+0.09*cos(0.0785*d+0.31*uTime+0.19*sin(0.07*p.y)));
    // A thin sheet runs up the last metres of sand. Vary arrival across the shore.
    float phase = 6.2831853 * uOceanTime / uSurf.w + 0.75 * sin(dot(p, vec2(0.31, 0.24))) + 0.35*sin(dot(p,vec2(0.87,0.63)));
    // Fast uprush, slower drainage. The distorted phase stays monotonic.
    float shorePhase = phase + d * 0.68;
    float wash = 0.5 + 0.5 * sin(shorePhase + 0.46*sin(shorePhase));
    float reach = min(uShelf.w, 0.18 + wash * (1.9 + 0.65 * min(uSurf.x, 2.0)));
    float sheet = smoothstep(-reach - 0.45, -reach, d) * (1.0 - smoothstep(0.0, 1.8, d));
    disp.y = mix(disp.y, 0.405 + 0.075 * wash + 0.018 * sin(p.x + p.y + phase), sheet);
    if (uCoastalField != 0) {
        disp.y = mix(disp.y, 0.025 + 0.135*wash, sheet) * (1.0-smoothstep(290.0,790.0,dist));
    }
    br = max(br, sheet * (1.0 - smoothstep(0.1, 1.1, d + reach)) * (0.72 + 0.28*wash));
    vec3 P = vec3(p.x, uSeaLevel, p.y) + disp;
    vWorld = P; vSample = q; vShore = d; vDepth = h; vBreak = br; vDist = dist;
    gl_Position = uPV * vec4(P, 1.0);
}
