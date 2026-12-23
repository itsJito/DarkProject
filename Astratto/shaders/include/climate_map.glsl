// Opt-in weather. The same normalized, edge-clamped field feeds opaque, translucent and aerial samples.
uniform int uClimateOn;
uniform int uVolumeOn;
uniform vec4 uClimateField;
uniform float uClimatePeak;
layout(binding=6) uniform sampler2D uClimateMap;   // cover, precipitation, fog, wetness
layout(binding=7) uniform sampler2D uClimateTerrain; // elevation, uplift, storms, wind speed / 20 m/s
vec2 climateUV(vec2 p) { return (p-uClimateField.xy)*uClimateField.zw; }
vec4 climateAt(vec2 p) { return textureLod(uClimateMap,climateUV(p),0.); }

// The cache is projected onto the sea-level plane in the light direction. Several height slices
// let a sample inside the cloud query only the extinction above it. Pad beyond the coast.
vec2 lightSlope(vec3 sun) { return sun.xz/max(.24,sun.y); }
vec2 shadowUV(vec3 p,vec3 sun) { return (climateUV(p.xz-p.y*lightSlope(sun))-.5)*.60+.5; }
layout(binding=14) uniform sampler2D uCloudShadow;
float skyTransmission(vec3 p,vec3 sun) {
    vec2 uv=shadowUV(p,sun);
    vec4 cache=textureLod(uCloudShadow,uv,0.);
    float h=p.y/uClimatePeak;
    float trans=mix(cache.r,cache.g,smoothstep(.50,.94,h));
    trans=mix(trans,cache.b,smoothstep(.94,1.34,h));
    trans=mix(trans,cache.a,smoothstep(1.34,1.78,h));
    trans=mix(trans,1.,smoothstep(1.78,2.32,h));
    vec2 edge=abs(uv-.5);
    return mix(trans,1.,smoothstep(.44,.50,max(edge.x,edge.y)));
}
