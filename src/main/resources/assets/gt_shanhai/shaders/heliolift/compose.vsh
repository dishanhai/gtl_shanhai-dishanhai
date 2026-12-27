#version 150
out vec2 uv0;

void main() {
    uv0 = vec2((gl_VertexID<<1)&2, gl_VertexID&2);
    gl_Position = vec4(uv0*2.-1., 0., 1.);
}
