#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 local;
out vec3 eyePosition;
out vec2 uv;
out vec4 alloy;

void main() {
    local = Position;
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    eyePosition = eye.xyz;
    uv = UV0;
    alloy = Color;
    gl_Position = ProjMat * eye;
}
