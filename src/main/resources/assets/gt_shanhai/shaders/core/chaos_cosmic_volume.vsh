#version 150

in vec3 Position;
uniform vec4 ClipRect;

void main() {
    gl_Position = vec4(mix(ClipRect.xy, ClipRect.zw, Position.xy), 0.0, 1.0);
}
