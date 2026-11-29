#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int Bake;
out vec2 uv;

void main() {
    // The GUI quad is top-down. Keep it front-facing when bypassing the GUI projection.
    vec2 bakeUv = vec2(UV0.x, 1.0 - UV0.y);
    uv = Bake == 1 ? bakeUv : UV0;
    gl_Position = Bake == 1 ? vec4(bakeUv * 2.0 - 1.0, 0.0, 1.0)
        : ProjMat * ModelViewMat * vec4(Position, 1.0);
}
