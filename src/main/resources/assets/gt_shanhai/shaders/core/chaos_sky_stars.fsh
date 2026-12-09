#version 150
in vec3 Color;
in float Flux;
in float Halo;
out vec4 fragColor;

void main() {
    vec2 p = 2.0 * gl_PointCoord - 1.0;
    float r = dot(p, p);
    float sharp = exp2(-mix(7.0, 17.0, Halo) * r);
    float corona = Halo * 0.18 * exp2(-5.8 * r);
    float edge = 1.0 - smoothstep(0.61, 0.98, r);
    fragColor = vec4(Color * Flux * edge * (sharp + corona), 0.0);
}
