#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

flat out int row;
flat out vec4 ink;
out vec2 point;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // The second half of each 32-unit interval separates adjacent 16-unit views.
    row = int(UV0.x / 32.0);
    point = UV0 - vec2(float(row) * 32.0, 0.0);
    ink = Color;
}
