#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat, ProjMat;
uniform mat4 Outer, Middle, Inner, Veil, Cage;
uniform float StarRadius;

out vec2 uv;
out vec3 local;
out vec3 view;
out float edge;
flat out int layer;
flat out int material;
flat out float seed;

void main() {
    layer = int(Color.r * 255.0 + 0.5);
    material = int(Color.g * 255.0 + 0.5);
    seed = Color.b;
    edge = Color.a;
    uv = UV0;
    vec4 p = vec4(Position, 1.0);
    if (layer == 0) p = Outer * p;
    else if (layer == 1) p = Middle * p;
    else if (layer == 2) p = Inner * p;
    else if (layer == 3) p = Veil * p;
    else if (layer == 4) p = Cage * p;
    local = p.xyz;
    vec4 eye = ModelViewMat * p;
    if (layer == 6) {
        eye = ModelViewMat[3];
        eye.xy += UV0 * (StarRadius * 3.5);
    }
    view = eye.xyz;
    gl_Position = ProjMat * eye;
}
