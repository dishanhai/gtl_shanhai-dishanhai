#version 150
#include "shared.glsl"
in vec2 uv;
uniform int uSpaceQuality;
out vec4 color;

void main() {
    vec2 angles = (uv - .5) * vec2(TAU, TAU * .5);
    vec3 d = vec3(cos(angles.x) * cos(angles.y), sin(angles.y), sin(angles.x) * cos(angles.y));
    float plane = dot(d, normalize(vec3(.33, .83, -.55)));
    float band = exp(-7.5 * abs(plane));
    vec3 warp = vec3(noise3(d * 3.2), noise3(d.yzx * 3.4), noise3(d.zxy * 3.8));
    vec3 p = d * 6.0 + warp * 2.3;
    float mass = 0.0;
    float amplitude = .52;
    for (int i = 0; i < 5; ++i) {
        if (i >= uSpaceQuality + 1) break;
        mass += amplitude * noise3(p);
        p = p.yzx * 2.17 + vec3(2.5, -.8, 3.4);
        amplitude *= .49;
    }
    float cloud = smoothstep(.35, .73, mass) * band;
    float dust = smoothstep(.42, .66, noise3(d * 33.0 + warp * 3.0)) * band;
    vec3 tint = mix(vec3(.075, .19, .37), vec3(.25, .10, .30), noise3(d * 3.0));
    color = vec4(tint * cloud * (.20 + .80 * (1.0 - dust)) + vec3(.002, .005, .011) * band, 1);
}
