#include "include/head.glsl"
in vec4 vCol;
in vec3 vN;
uniform vec4 uTint;
layout(location=0) out vec4 color;
void main() {
    // a key from the upper left of the camera and a soft fill, so a small head reads clearly against the phone's dark
    // screen (2.1.1: the flat 0.66 floor left faces muddy at contact-list size)
    vec3 n = normalize(vN);
    float key = max(0.0, dot(n, normalize(vec3(-0.45, 0.7, -1.0))));
    float fill = max(0.0, dot(n, normalize(vec3(0.6, 0.2, -1.0))));
    float light = 0.72 + 0.36 * key + 0.1 * fill;
    color = vec4(vCol.rgb * uTint.rgb * light, vCol.a * uTint.a);
    if (color.a < 0.01) discard;
}
