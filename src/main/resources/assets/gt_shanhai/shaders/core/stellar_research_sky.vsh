#version 150

in vec2 UV0;
out vec2 skyUv;

void main() {
    skyUv = UV0;
    gl_Position = vec4(UV0.x * 2.0 - 1.0, 1.0 - UV0.y * 2.0, 0.0, 1.0);
}
