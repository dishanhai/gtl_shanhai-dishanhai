#version 150
uniform mat4 ModelViewMat, ProjMat;
out vec3 local;
flat out int skirt;
const int order[6] = int[6](0,1,2,0,2,3);
void main() {
    skirt = gl_VertexID / 6;
    int k = order[gl_VertexID % 6];
    local.x = k == 1 || k == 2 ? 4.5 : -4.5;
    local.z = skirt == 0 && k < 2 ? -4. : 4.;
    local.y = skirt == 0 || k < 2 ? 0. : -.163;
    gl_Position = ProjMat * ModelViewMat * vec4(local + vec3(0.,-13.5,146.5),1.);
}
