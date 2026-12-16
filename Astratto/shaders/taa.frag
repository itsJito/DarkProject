#include "include/head.glsl"
in vec2 vUV;
layout(location=0) out vec4 oColor;
uniform sampler2D uColor, uHistory, uDepth, uNormal;
uniform mat4 uInvPV, uPrevPV;
uniform vec2 uScreen;      // the render resolution (the colour, depth and normal targets)
uniform vec2 uOut;         // 2.5: the output resolution (the history): larger when rendering below it (upscaling)
uniform vec2 uJitter;      // 2.5: this frame's sub-pixel jitter, in render texels
uniform float uBlend;
uniform float uStatic;     // 0.5.0: 1 when the camera has not moved since the last frame (its matrices the same)
vec3 tm(vec3 c) { return c / (1.0 + max(c.r, max(c.g, c.b))); }
vec3 itm(vec3 c) { return c / max(1e-4, 1.0 - max(c.r, max(c.g, c.b))); }
vec3 ycocg(vec3 c) { return vec3(0.25 * c.r + 0.5 * c.g + 0.25 * c.b, 0.5 * c.r - 0.5 * c.b, -0.25 * c.r + 0.5 * c.g - 0.25 * c.b); }
vec3 rgb(vec3 c) { return vec3(c.x + c.y - c.z, c.x + c.z, c.x - c.y - c.z); }
void main() {
    // 2.5, temporal upscaling: this output pixel's nearest render sample, and how close its jittered position falls to
    // the pixel's centre. A sample right on the centre is trusted, one at the edge of its texel barely; over the eight
    // jitter positions every output pixel is hit squarely, so the history converges to the full-resolution image.
    bool up = uOut.x > uScreen.x + 0.5;
    vec2 rp = vUV * uScreen - 0.5 - uJitter;
    ivec2 ri = up ? ivec2(clamp(floor(rp + 0.5), vec2(0.0), uScreen - 1.0)) : ivec2(gl_FragCoord.xy);
    vec2 off = (rp - vec2(ri)) * (uOut / uScreen);        // in output pixels
    float near = exp(-1.6 * dot(off, off));
    vec3 cur = tm(texelFetch(uColor, ri, 0).rgb);
    float d = texelFetch(uDepth, ri, 0).r;
    // the viewmodel moves with the camera: it is never reprojected
    // (its depth band first: the normal buffer is read only where it could be the hands)
    bool hands = d < 0.05 && int(texelFetch(uNormal, ri, 0).a * 3.0 + 0.5) == 1;
    vec2 puv = vUV;
    // 0.5.0 (gamefixes: standing still, the world moved jaggedly): a camera that has not moved needs no reprojection -
    // through the depth of a far wall it came back a fraction of a pixel off (the precision of a point that far out),
    // every still pixel was taken for a moving one and its history thrown away, so the jitter showed through
    if (!hands && uStatic < 0.5) {
        vec4 w = uInvPV * vec4(vUV * 2.0 - 1.0, d * 2.0 - 1.0, 1.0);
        vec4 pc = uPrevPV * vec4(w.xyz / w.w, 1.0);
        puv = pc.xy / pc.w * 0.5 + 0.5;
        if (pc.w <= 0.0) puv = vec2(-1.0);
    }
    // 1.2 (the interiors shimmered on a still view): the history is held to the neighbourhood's spread - its mean and
    // deviation in YCoCg - not to its raw extremes, which a sub-pixel jitter over sharp texels moves every frame; a still
    // pixel trusts its history further than a moving one (no ghost to fear), and the blend is weighted by brightness so
    // a lone bright texel does not pump
    vec3 c0 = ycocg(cur), m1 = c0, m2 = c0 * c0, mn = c0, mx = c0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        if (x == 0 && y == 0) continue;
        vec3 s = ycocg(tm(texelFetch(uColor, clamp(ri + ivec2(x, y), ivec2(0), ivec2(uScreen) - 1), 0).rgb));
        m1 += s; m2 += s * s; mn = min(mn, s); mx = max(mx, s);
    }
    if (puv.x < 0.0 || puv.y < 0.0 || puv.x > 1.0 || puv.y > 1.0) {
        // nothing to remember: the nearest sample, smoothed between neighbours when upscaling
        oColor = vec4(itm(up ? tm(texture(uColor, vUV).rgb) : cur), 1.0);   // one frame gathered
        return;
    }
    float speed = length((puv - vUV) * uOut);
    float still = 1.0 - clamp(speed * 2.0, 0.0, 1.0);
    vec3 mean = m1 / 9.0, sigma = sqrt(max(m2 / 9.0 - mean * mean, vec3(0.0)));
    float gamma = mix(1.0, 2.25, still);
    vec3 lo = max(mn, mean - gamma * sigma), hi = min(mx, mean + gamma * sigma);
    // (a still pixel may keep a little beyond its box: what it is clipped to is then the box's own extremes)
    // 1.3 (gamefixes: visual flickering - fine dark detail, a nail head or a plank seam, shimmered on a still view): a
    // still pixel is held only to the full extremes of its neighbourhood, which the jitter cannot move off the history
    lo = mix(lo, mn, still * 0.9); hi = mix(hi, mx, still * 0.9);
    vec4 hs = texture(uHistory, puv);
    vec3 hy = ycocg(tm(hs.rgb));
    vec3 hc = clamp(hy, lo, hi);
    vec3 hist = rgb(hc);
    // 0.5.0 (gamefixes: a still view shimmered at every texel's edge and the shadows flickered): the frames a pixel has
    // gathered (the history's alpha). Still, it takes each new frame by an equal share (1/n, to 1/48): over the eight
    // jitter positions that is the true average, which does not move, where a fixed share left each sample's pull
    // showing. A history the neighbourhood had to clip far (something changed there) counts for fewer; moving, few.
    float gathered = max(hs.a, 1.0);
    float clipped = length(hy - hc);
    gathered = mix(gathered, 1.0, clamp(clipped * 12.0, 0.0, 1.0));
    float n = min(gathered + 1.0, mix(3.0, 48.0, still * still));
    float k = mix(uBlend * mix(1.0, 0.45, still), 0.35, clamp(speed * 0.05, 0.0, 1.0));
    k = mix(k, 1.0 / n, still);
    // upscaling: each frame contributes by how squarely its sample hit this pixel
    if (up) k = clamp(k * (0.25 + 1.75 * near), 0.012, 0.6);
    float wc = k / (1.0 + c0.x), wh = (1.0 - k) / (1.0 + ycocg(hist).x);
    oColor = vec4(itm((hist * wh + cur * wc) / (wh + wc)), n);
}
