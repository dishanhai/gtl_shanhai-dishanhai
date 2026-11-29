#version 150

uniform vec2 Size;
uniform vec2 PointerOffset;
in vec3 Position;
in vec3 Edge;
in vec4 Color;
noperspective out vec3 stroke;
noperspective out vec4 tint;

void main() {
    vec2 p = (Position.xy + PointerOffset * (1.0 + Position.z * .50)) / Size * 2.0 - 1.0;
    gl_Position = vec4(p.x, -p.y, -Position.z * .58, 1.0);
    stroke = Edge;
    tint = Color;
}
