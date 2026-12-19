#version 150
uniform mat4 ModelViewMat, ProjMat;
in vec3 Position;
in vec4 Color;
out vec3 local;
flat out int skirt;
void main() {
    // The fallback mesh uses higher opacity on the cut glass edge than on its top.
    skirt = Color.a > .6 ? 1 : 0;
    local = Position;
    gl_Position = ProjMat * ModelViewMat * vec4(Position,1.);
}
