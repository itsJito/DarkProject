#include "include/head.glsl"
layout(location = 0) in vec3 position;
layout(location = 1) in vec3 normal;
layout(location = 2) in vec4 data;
uniform mat4 uPV;
out vec3 vP, vN;
out vec4 vData;
void main() {
    vP = position;
    vN = normal;
    vData = data;
    gl_Position = uPV * vec4(position,1.);
}
