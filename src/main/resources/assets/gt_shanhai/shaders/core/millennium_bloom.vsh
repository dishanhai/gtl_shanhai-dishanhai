#version 150
in vec3 Position;
out vec2 uv;

void main() {
    gl_Position = vec4(Position, 1.);
    uv = Position.xy * .5 + .5;
}
