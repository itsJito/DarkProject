#include "include/head.glsl"
#include "include/world_tex.glsl"
#include "include/voxel.glsl"
uniform sampler2D uNoise;
// 2.8: the ground blend - per block id its rank (four to a word) and its top's layer and variants (two to a word)
uniform uint uGroundRank[64];
uniform uint uGroundLayer[128];
uniform int uGroundOn;
uint groundRank(uint id) { return (uGroundRank[id >> 2u] >> ((id & 3u) * 8u)) & 255u; }
/**
 * Where two kinds of ground meet on top (grass and a dirt path, dirt and cobbles), the higher-ranked one creeps over the
 * edge onto the other in a ragged border - two scales of noise for the line, a few speckles out ahead of it - rather
 * than the two meeting on the block's straight seam. Returns the colour to blend toward and how much (0: none).
 */
vec4 groundBlend(vec3 world) {
    ivec3 c = ivec3(floor(world - vec3(0.0, 0.02, 0.0)));
    if (!inWorld(c)) return vec4(0.0);
    uint me = voxel(c), rMe = groundRank(me);
    if (rMe == 0u) return vec4(0.0);
    vec2 f = fract(world.xz);
    // nothing to do in the middle of a cell
    if (min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)) > 0.48) return vec4(0.0);
    float jag = (texture(uNoise, world.xz * 0.37).r - 0.5) * 0.16 + (texture(uNoise, world.xz * 1.9).g - 0.5) * 0.1;
    float best = 0.0; uint bestId = 0u; ivec3 bestCell = c;
    for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
        if (dx == 0 && dz == 0) continue;
        ivec3 n = c + ivec3(dx, 0, dz);
        if (!inWorld(n)) continue;
        uint id = voxel(n);
        uint r = groundRank(id);
        if (r <= rMe || voxel(n + ivec3(0, 1, 0)) != 0u) continue;
        float ex = dx == 0 ? 0.0 : (dx > 0 ? 1.0 - f.x : f.x), ez = dz == 0 ? 0.0 : (dz > 0 ? 1.0 - f.y : f.y);
        float d = (dx != 0 && dz != 0) ? length(vec2(ex, ez)) : max(ex, ez);
        // a wider reach for a bigger step in rank (grass over cobbles reaches further than grass over dirt)
        float reach = 0.16 + 0.05 * float(min(r - rMe, 3u));
        float w = 1.0 - smoothstep(reach * 0.72, reach, d + jag);
        if (w > best) { best = w; bestId = id; bestCell = n; }
    }
    if (best <= 0.002) return vec4(0.0);
    uint gl2 = (uGroundLayer[bestId >> 1u] >> ((bestId & 1u) * 16u)) & 0xFFFFu;
    int layer = int(gl2 & 0x3FFFu), vars = int(gl2 >> 14u) + 1;
    layer += min(int(hash3(vec3(bestCell)) * float(vars)), vars - 1);
    vec3 other = texture(uAtlas, vec3(vST, float(layer))).rgb;
    // the creeping edge breaks into tufts: a fine noise thins it where it is thin
    float tuft = smoothstep(0.42, 0.52, texture(uNoise, world.xz * 4.7).b + best * 0.6);
    return vec4(other, clamp(best * tuft, 0.0, 1.0));
}
uniform sampler2D uLayerMat;
uniform float uRain;
uniform float uTime;
uniform vec4 uWeather;     // 1.0: how much snow lies; how hard it is raining now
// 0.5 for ordinary geometry. For the second, small draw of the see-through geometry it is GLASS_SOLID: only the
// texels of a pane that are not glass at all - the casement round it - are written here, with depth, as the solid
// things they are (and no liquid: water has no solid part).
uniform float uAlphaCut;
layout(location=0) out vec4 oAlbedo;
layout(location=1) out vec4 oNormal;
layout(location=2) out vec4 oMat;
void main() {
    vec3 bp;
    if ((vFlags & 8) != 0) {
        // 2.4: a leaf card: the leaves cut from it, coloured from the leaf texture (sampled across the card, so every
        // leaf carries the texture's own variation), each leaf a little lighter or darker, its midrib catching the light.
        // Its normal leans toward the sky (a crown is lit as a soft mass, not as a heap of flat cards) and it is marked
        // as foliage for the lighting pass, which lets light through it from behind.
        float cut = leafCardAlpha(vST);
        if (cut < 0.5) discard;
        vec2 uv = fract(vST);
        int layer = vLayer + min(int(leafHash(floor(vST.x * 0.5)) * float(vVar)), vVar - 1);
        vec3 c = texture(uAtlas, vec3(uv * 0.5 + 0.25, float(layer))).rgb;
        float tone = 0.86 + 0.28 * leafHash(floor(vST.x * 0.5) * 3.3 + floor(leafShade * 3.0));
        c *= tone * (0.9 + 0.2 * smoothstep(0.2, 0.9, leafShade));
        vec3 card = normalize(cross(dFdx(vWorld), dFdy(vWorld)));
        vec3 Nl = normalize(mix(card * sign(card.y + 1e-3), vec3(0.0, 1.0, 0.0), 0.55));
        vec4 lmL = texelFetch(uLayerMat, ivec2(vLayer, 0), 0);
        // 0.4.7 (gamefixes: leaves did not react to rain) leaves out under the sky go darker and glossier as they wet
        float leafWet = uRain * smoothstep(0.55, 0.9, vLight.x);
        c *= 1.0 - 0.22 * leafWet;
        oAlbedo = vec4(c, 0.0);
        oNormal = vec4(Nl * 0.5 + 0.5, 1.0);
        oMat = vec4(mix(max(lmL.r, 0.62), 0.32, leafWet), 0.0, vLight.z, packLight(vLight.x, vLight.y));
        return;
    }
    vec4 tex = atlasTexel(bp);
    if (uAlphaCut > 0.6) { if ((vFlags & 4) != 0 || paneAlpha() < uAlphaCut) discard; }
    else if (tex.a < uAlphaCut) discard;
    vec3 N = NORMALS[vNormal];
    vec3 col = tex.rgb;
    if (uGroundOn != 0 && vNormal == 2 && (vFlags & 1) == 0) {
        vec4 gb = groundBlend(vWorld);
        col = mix(col, gb.rgb, gb.a);
    }
    bool emissive = (vFlags & 1) != 0;
    vec4 lm = texelFetch(uLayerMat, ivec2(vLayer, 0), 0);
    float rough = lm.r, metal = lm.g;
    float sky = vLight.x, blk = vLight.y, ao = vLight.z;
    // material wear: per-block tone jitter, grime blotches, rain streaks, street-level dirt band
    // (gamefixes: the landscape was hard to read) turf - a green top open to the sky - is not jittered block by block (it
    // made a checkerboard of the meadows) but tinted in broad swathes: sunlit, yellower grass where the low-frequency
    // noise rises, deeper and cooler green in the hollows between, with a finer mottle inside them - the ground reads
    // as rolling meadow at any distance and its shape is easy to follow
    bool turf = N.y > 0.5 && !emissive && col.g > col.r * 1.12 && col.g > col.b * 1.35;
    if (turf) {
        float m = texture(uNoise, vWorld.xz / 31.0).g * 0.6 + texture(uNoise, vWorld.xz / 8.5).r * 0.3 + texture(uNoise, vWorld.xz / 2.3).b * 0.1;
        col *= mix(vec3(0.66, 0.80, 0.70), vec3(1.10, 1.05, 0.78), smoothstep(0.3, 0.7, m));
        col *= 0.97 + 0.06 * hash3(bp + vec3(13.1, 7.7, 3.3));
    } else {
        // (0.3.6 game, gamefixes: interiors were badly glitched) a wall's blocks are not toned one by one: every block of
        // a plastered room a different shade, with a hard edge between, read as a patchwork of seams across the walls
        // (worst lit by a lamp close by). On a wall the tone drifts gently across the surface, each block only a shade off
        // its neighbours; a top (a paving stone, a plank of floor) keeps its own
        float perBlock = hash3(bp + vec3(13.1, 7.7, 3.3));
        if (abs(N.y) < 0.5) {
            vec2 tp = abs(N.x) > 0.5 ? vWorld.zy : vWorld.xy;
            col *= 0.95 + 0.08 * texture(uNoise, tp / 6.5 + vec2(0.37, 0.71)).g + 0.03 * (perBlock - 0.5);
        } else col *= 0.92 + 0.16 * perBlock;
    }
    if (!emissive) {
        vec2 np = (abs(N.y) > 0.5) ? vWorld.xz : (abs(N.x) > 0.5 ? vWorld.zy : vWorld.xy);
        vec4 nz = texture(uNoise, np / 40.0);
        float grime = smoothstep(0.52, 0.78, nz.r) * 0.28;
        if (abs(N.y) < 0.5) {
            grime += smoothstep(0.55, 0.85, texture(uNoise, vec2(np.x / 12.0, np.y / 80.0)).g) * 0.20;
            float gy = vWorld.y - GROUND_Y;
            grime += (1.0 - smoothstep(0.0, 1.6, gy)) * step(-0.5, gy) * 0.22;
        } else if (N.y > 0.5) {
            grime += smoothstep(0.6, 0.9, texture(uNoise, np / 9.0).b) * 0.15;
        }
        col *= 1.0 - grime;
        col = mix(col, col * vec3(0.85, 0.95, 0.75), smoothstep(0.7, 0.95, nz.a) * 0.5);
        rough = min(1.0, rough + grime * 0.5);
        // rain: open-sky tops darken and turn glossy, puddles gather in the low-frequency noise
        // (0.8 let it in at the windows: the diner floor had puddles)
        float roofless = smoothstep(0.86, 0.97, sky);
        if (uRain > 0.0 && N.y > 0.5 && roofless > 0.0) {
            // 2.16: the puddles grow from the hollows as the ground soaks and shrink back as it dries
            float pn = texture(uNoise, vWorld.xz / 23.0).r + texture(uNoise, vWorld.xz / 5.5).g * 0.08;
            float puddle = smoothstep(0.66 - 0.26 * uRain, 0.74 - 0.18 * uRain, pn);
            puddle *= roofless;
            float wet = uRain * roofless * mix(0.45, 1.0, puddle);
            float wetFloor = lm.a < 0.99 ? lm.a : 0.06;
            rough = mix(rough, min(rough, wetFloor), wet);
            col *= 1.0 - 0.35 * wet;
            // 1.0: while it is raining the puddles are struck: rings open on them (two layers of cells, out of step)
            if (uWeather.y > 0.02 && puddle > 0.25 && lm.a < 0.65) {
                vec2 rn = vec2(0.0);
                for (int k = 0; k < 2; k++) {
                    vec2 rp = vWorld.xz * (k == 0 ? 1.7 : 2.6) + float(k) * 7.3;
                    vec2 cell = floor(rp), f = fract(rp) - 0.5;
                    float h = hash3(vec3(cell, float(k) * 3.0 + 1.0));
                    float t = fract(uTime * (0.9 + h * 0.6) + h * 7.0), d = length(f), ring = t * 0.46;
                    rn += f / max(d, 1e-3) * sin((d - ring) * 44.0) * exp(-abs(d - ring) * 22.0) * (1.0 - t);
                }
                N = normalize(vec3(rn.x * 0.55 * uWeather.y * puddle, 1.0, rn.y * 0.55 * uWeather.y * puddle));
            }
        }
        // 1.0: snow settles on whatever lies open to the sky, in drifts that close up as more falls
        if (uWeather.x > 0.0 && N.y > 0.5 && roofless > 0.0) {
            // three scales of noise: where drifts lie, how ragged their edges are, and the grain of the surface itself
            float sn = texture(uNoise, vWorld.xz / 23.0).g * 0.55 + texture(uNoise, vWorld.xz / 4.3).r * 0.30 + texture(uNoise, vWorld.xz / 0.9).b * 0.15;
            float cover = roofless * smoothstep(1.0 - uWeather.x * 1.05, 1.16 - uWeather.x * 0.72, sn + 0.10);
            float grain = texture(uNoise, vWorld.xz / 1.7).a;
            vec3 snowCol = mix(vec3(0.70, 0.74, 0.82), vec3(0.90, 0.91, 0.93), smoothstep(0.25, 0.8, grain + sn * 0.5));
            col = mix(col, snowCol, cover * (0.80 + 0.14 * grain));
            rough = mix(rough, 0.72, cover);
        }
        // 2.16: and it caps the faces' top edges, a ragged band under each open top that deepens with the snow: the cover
        // reads as lying on the blocks, rounding over their edges, not painted on their tops
        if (uWeather.x > 0.05 && abs(N.y) < 0.3 && sky > 0.75) {
            float fy = fract(vWorld.y - 0.001);
            vec2 along = abs(N.x) > 0.5 ? vWorld.zy : vWorld.xy;
            float rag = texture(uNoise, along * vec2(0.45, 0.2) + 0.3).r * 0.5 + texture(uNoise, along * 1.3).g * 0.5;
            float depth = uWeather.x * (0.10 + 0.14 * rag);
            float cap = smoothstep(1.0 - depth - 0.02, 1.0 - depth + 0.03, fy);
            vec3 capCol = mix(vec3(0.74, 0.78, 0.86), vec3(0.92, 0.93, 0.95), fy);
            col = mix(col, capCol, cap * 0.92);
            rough = mix(rough, 0.72, cap);
        }
    }
    oAlbedo = vec4(col, emissive ? lm.b : 0.0);
    oNormal = vec4(N * 0.5 + 0.5, 0.0);
    oMat = vec4(rough, metal, ao, packLight(sky, blk));
}
