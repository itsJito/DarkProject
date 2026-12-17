#include "include/head.glsl"
#include "include/world_tex.glsl"
#include "include/sky.glsl"
// 2.16: the near scenery mirrored under the sea, at low resolution: the world's blocks, lit plainly by the sun and sky,
// hazed with distance. The sea reads it where the screen has nothing to reflect.
uniform vec3 uCam;
uniform float uSeaCut;
layout(location = 0) out vec4 oColor;
void main() {
    if (vWorld.y < uSeaCut) discard;
    vec3 bp;
    vec4 tex = atlasTexel(bp);
    if (tex.a < 0.5) discard;
    vec3 N = NORMALS[vNormal];
    vec3 albedo = pow(tex.rgb, vec3(2.2));
    float sky = vLight.x, blk = vLight.y;
    vec3 col = albedo * (uSunCol * max(dot(N, uSunDir), 0.0) * smoothstep(0.6, 1.0, sky) + (uSkyHorizon * 0.6 + uSkyZenith * 0.4) * (0.35 + 0.65 * sky) + vec3(1.0, 0.75, 0.45) * blk * blk * 1.5);
    float d = distance(vWorld, uCam);
    col = mix(col, uSkyHorizon, smoothstep(60.0, 260.0, d));
    oColor = vec4(col, 1.0);
}
