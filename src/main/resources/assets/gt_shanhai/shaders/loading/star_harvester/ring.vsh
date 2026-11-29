#version 150
#include "shared.glsl"
in vec3 aPosition;
in vec3 aNormal;
in vec2 aUv;
in vec2 aPart;
uniform mat3 uRings[4];
out vec3 position;
out vec3 normal;
out vec3 localPosition;
out vec2 tile;
flat out int material;
flat out int ring;

void main() {
    ring = int(aPart.y);
    material = int(aPart.x);
    mat3 rotation = uRings[ring];
    position = rotation * aPosition;
    normal = rotation * aNormal;
    localPosition = aPosition;
    tile = aUv;
    vec3 camera = transpose(uCamera) * (position - uEye);
    gl_Position = vec4(camera.x / uFrame.x + camera.z * uFrame.z, camera.y / uFrame.y, 0, camera.z);
}
