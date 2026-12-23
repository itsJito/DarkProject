// 2.16: the ocean's surface field: three FFT cascades, the boat wakes, and the shore - depth from a shelf, waves
// slowed and squeezed over it (sampled at a stretched distance), lifted by shoaling and broken where too tall for the depth
uniform sampler2DArray uOceanDisp, uOceanDeriv;
uniform sampler2D uWake;
uniform vec4 uCascadeL;           // m
uniform vec4 uCascadeFar;         // distance each cascade fades out by (it would only shimmer)
uniform vec4 uWakeGrid;           // corner x, z, cell, cells
uniform vec4 uShelf;              // depth at the land's edge, slope out to sea, slope up the beach, how far the sea reaches into the land
uniform vec4 uSurf;               // significant wave height (m), the swell's wavenumber, surf strength, period (s)
float shelfDepth(float d) { return d >= 0.0 ? min(uShelf.x + d * uShelf.y, 400.0) : uShelf.x + d * uShelf.z; }
vec2 shoreNormal(vec2 p) {
    if (uCoastalField != 0) {
        vec2 delta = vec2(2,0);
        vec2 slope = vec2(seaShore(p+delta)-seaShore(p-delta),seaShore(p+delta.yx)-seaShore(p-delta.yx));
        return dot(slope,slope) > 1e-6 ? normalize(slope) : vec2(1,0);
    }
    vec4 e = vec4(uLand.x - p.x, p.x - uLand.z, uLand.y - p.y, p.y - uLand.w);
    float m = max(max(e.x, e.y), max(e.z, e.w));
    return m == e.x ? vec2(-1, 0) : m == e.y ? vec2(1, 0) : m == e.z ? vec2(0, -1) : vec2(0, 1);
}
// how much shorter a wave is over this depth than in deep water (c / c0)
float squeeze(float h) { return sqrt(tanh(max(h, 0.02) * uSurf.y)); }
// where in the deep-water field this point reads: distance to shore stretched by the slowing (trapezoid along the way)
vec2 shoreWarp(vec2 p, out float d, out float h) {
    d = seaShore(p);
    h = shelfDepth(d);
    if (d > 160.0) return p;
    float dd = clamp(d, -uShelf.w, 160.0), acc = 0.0;
    for (int i = 0; i < 4; i++) acc += 1.0 / squeeze(shelfDepth(dd * (float(i) + 0.5) / 4.0));
    return p + shoreNormal(p) * (dd * acc / 4.0 - dd) * (1.0 - smoothstep(60.0, 160.0, d));
}
float shoal(float h) { return clamp(pow(10.0 / max(h, 0.3), 0.25), 1.0, 1.7) * smoothstep(0.0, 0.9, h); }
// the swell rolling in to break: a Gerstner train toward the shore at the shallow-water pace, curling as it steepens
vec3 surf(vec2 p, float d, float h, float t, out float breaking) {
    breaking = 0.0;
    if (uSurf.z <= 0.0 || d > 120.0 || h <= 0.0) return vec3(0.0);
    vec2 n = shoreNormal(p);
    float w = 6.28318 / uSurf.w;
    // phase advanced by the travel time over the shelf: c = sqrt(g h)
    float acc = 0.0, dd = clamp(d, -uShelf.w, 120.0);
    for (int i = 0; i < 4; i++) acc += 1.0 / sqrt(9.81 * max(shelfDepth(dd * (float(i) + 0.5) / 4.0), 0.05));
    float phase = w * (dd * acc / 4.0 + t);
    // Swell sets arrive in groups and break at different points along the beach.
    float along = dot(p,vec2(-n.y,n.x));
    phase += 0.48*sin(along*0.16 + t*0.23) + 0.22*sin(along*0.43 - t*0.14);
    float group = 0.84 + 0.16*sin(phase*0.31 + along*0.055);
    float amp = group * (0.16 + uSurf.x * 0.35) * uSurf.z * shoal(h) * (1.0 - smoothstep(60.0, 120.0, d));
    float steep = clamp(amp / max(h * 0.39, 0.05), 0.0, 1.3);
    breaking = smoothstep(0.55, 1.0, steep) * pow(max(0.0, sin(phase)), 3.0);
    amp *= mix(1.0, 0.35, smoothstep(0.9, 1.3, steep));     // broken: the wave spends itself as foam
    float q = clamp(steep * 0.9, 0.0, 0.9);
    // Shallow water steepens the face and broadens the trough.
    float crest = sin(phase) - 0.16*q*cos(2.0*phase);
    return vec3(-n * q * amp * cos(phase), amp * crest).xzy;
}
float cascadeW(int c, float dist) { return 1.0 - smoothstep(uCascadeFar[c] * 0.5, uCascadeFar[c], dist); }
vec4 wakeAt(vec2 p) {
    if (uWakeGrid.w <= 0.0 || uWakeGrid.z <= 0.0) return vec4(0.0);
    vec2 uv = (p - uWakeGrid.xy) / (uWakeGrid.z * uWakeGrid.w);
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) return vec4(0.0);
    float e = 1.0 / uWakeGrid.w;
    float h = texture(uWake, uv).r;
    float hx = (texture(uWake, uv + vec2(e, 0)).r - texture(uWake, uv - vec2(e, 0)).r) / (2.0 * uWakeGrid.z);
    float hz = (texture(uWake, uv + vec2(0, e)).r - texture(uWake, uv - vec2(0, e)).r) / (2.0 * uWakeGrid.z);
    return vec4(h, hx, hz, texture(uWake, uv).b);
}
