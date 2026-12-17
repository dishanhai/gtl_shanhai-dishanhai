#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat, ProjMat;
out vec4 tint;
out vec2 local;

void main() {
    tint = Color;
    local = UV0;
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.);
}
