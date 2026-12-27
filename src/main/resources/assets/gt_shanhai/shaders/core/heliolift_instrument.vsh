#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 point;
flat out vec2 extent;
flat out ivec4 data;

void main() {
    point = UV0;
    extent = abs(UV0);
    data = ivec4(floor(Color * 255.0 + 0.5));
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
