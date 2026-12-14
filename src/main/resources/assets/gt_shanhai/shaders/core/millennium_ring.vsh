#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat, ProjMat;

out vec2 uv;
out vec3 eye;
out float edge;
flat out int part;
flat out int face;

void main() {
    part = int(Color.r * 255. + .5);
    face = int(Color.g * 255. + .5);
    uv = UV0;
    edge = Color.a;
    vec4 p = ModelViewMat * vec4(Position, 1.);
    eye = p.xyz;
    gl_Position = ProjMat * p;
}
