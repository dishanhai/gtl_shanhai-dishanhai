#version 150

in uint Position;
uniform mat4 ModelViewMat, ProjMat;

out vec3 cube;
out vec3 local;
out vec3 view;
flat out int material;

const int corners[14] = int[14](0,1,4,5,7,1,3,0,2,4,6,7,2,3);

void main() {
    // Sign extend the three relative block coordinates without moving the stationary lattice.
    ivec3 bytes = ivec3(Position, Position >> 8u, Position >> 16u) & 255;
    vec3 centre = vec3((bytes ^ 128) - 128);
    material = int(Position >> 24u) - 66; // B..I in the source palette
    int corner = corners[gl_VertexID];
    cube = vec3(corner & 1, (corner >> 1) & 1, corner >> 2) - .5;
    local = centre + cube;
    view = (ModelViewMat * vec4(local, 1.)).xyz;
    gl_Position = ProjMat * vec4(view, 1.);
}
