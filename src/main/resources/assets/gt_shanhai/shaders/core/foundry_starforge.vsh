#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in ivec2 UV2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 local;
out vec3 eyePosition;
out vec2 uv;
out vec4 tint;
out vec2 panel;

void main() {
    local = Position;
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    eyePosition = eye.xyz;
    uv = UV0;
    tint = Color;
    panel = vec2(UV2) / 2048.0;
    gl_Position = ProjMat * eye;
}
