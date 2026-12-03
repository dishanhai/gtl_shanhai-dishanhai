#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform ivec4 Display;
out vec2 uv;

void main() {
    uv = UV0;
    gl_Position = Display.z != 0 ? vec4(UV0.x * 2.0 - 1.0, 1.0 - UV0.y * 2.0, 0.0, 1.0)
                                : ProjMat * ModelViewMat * vec4(Position, 1.0);
}
