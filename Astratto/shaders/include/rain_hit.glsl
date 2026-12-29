// Deterministic contact in a half-metre cell. The same event drives the
// last metre of flight, rebound and the water optical normal. The island
// clock repeats after 4096 seconds, exactly 8192 impact cycles.
vec4 rainHit(vec2 cell,float seconds) {
    vec3 h=fract(cell.xyx*vec3(.1031,.1030,.0973));
    h+=dot(h,h.yzx+33.33);
    float t=seconds*2.+fract((h.x+h.y)*h.z);
    h=fract(h+mod(floor(t),8192.)*vec3(.618034,.414214,.754878));
    h+=dot(h,h.yzx+31.32);
    vec3 dice=fract((h.xxy+h.yzz)*h.zyx);
    return vec4((cell+.5)*.5+(dice.xy-.5)*.19,(fract(t)-.22)*.5,dice.z);
}
