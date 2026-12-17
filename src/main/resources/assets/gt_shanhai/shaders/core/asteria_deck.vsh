#version 150
uniform mat4 ModelViewMat, ProjMat;
out vec3 local;
const vec2 corners[4] = vec2[4](vec2(-4.5,-4.),vec2(4.5,-4.),vec2(4.5,4.),vec2(-4.5,4.));
const int order[6] = int[6](0,1,2,0,2,3);
void main() {
    int face = gl_VertexID / 6;
    int k = order[gl_VertexID % 6];
    int corner = face == 0 ? k : (face-1 + int(k == 1 || k == 2)) % 4;
    local.xz = corners[corner];
    local.y = face == 0 || k < 2 ? 0. : -.163;
    gl_Position = ProjMat * ModelViewMat * vec4(local + vec3(0.,-13.5,146.5),1.);
}
