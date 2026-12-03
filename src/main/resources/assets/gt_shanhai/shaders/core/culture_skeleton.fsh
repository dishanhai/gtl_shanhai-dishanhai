#version 150

uniform float Time;
in vec4 ink;
in vec2 field;
out vec4 fragColor;

void main() {
    vec3 spectrum = vec3(0.63) + 0.34 * cos(vec3(0.0, 2.0944, 4.1888) + Time * 3.4 - field.y * 9.0);
    fragColor = vec4(mix(ink.rgb, spectrum * ink.b, field.x), 1.0);
}
