#version 150
out vec2 SkyNdc;

void main() {
    SkyNdc = gl_VertexID == 0 ? vec2(-1, -1) : gl_VertexID == 1 ? vec2(3, -1) : vec2(-1, 3);
    gl_Position = vec4(SkyNdc, 0.0, 1.0);
}
