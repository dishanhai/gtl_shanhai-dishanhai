#version 150

in vec4 InstanceGeometry;
in vec4 InstanceTint;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 spriteUV;
flat out vec4 spriteTint;
flat out int spriteTile;

void main() {
    vec2 corner = vec2(gl_VertexID & 1, 1 - (gl_VertexID >> 1));
    vec2 pixel = InstanceGeometry.xy + (corner * 2.0 - 1.0) * InstanceGeometry.z;
    gl_Position = ProjMat * ModelViewMat * vec4(pixel, 0.0, 1.0);
    spriteUV = corner;
    spriteTint = InstanceTint;
    spriteTile = int(InstanceGeometry.w);
}
