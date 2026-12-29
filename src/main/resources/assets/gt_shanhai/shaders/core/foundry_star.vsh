#version 150

in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec3 local;
flat out vec3 camera;

void main() {
    // Local distances are measured in stellar radii. The back of the cube bounds the ray.
    local = Position * 1.38;
    camera = inverse(ModelViewMat)[3].xyz;
    gl_Position = ProjMat * ModelViewMat * vec4(local, 1.0);
}
