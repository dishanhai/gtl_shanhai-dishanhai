#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float HologramActivity;
uniform float HologramTime;
uniform float SealedHall;
uniform float ChartFacing;
out vec4 ink;
out vec2 mapUV;
out float activeInk;
void main() {
    int role = int(floor(UV0.x * 0.5));
    vec3 position = Position;
    // One immutable VBO; in low detail or reduced motion this becomes the exact rest pose.
    if (role == 2 || role == 3) position.y += 0.043 * HologramActivity * sin(HologramTime * 1.9);
    gl_Position = ProjMat * ModelViewMat * vec4(position,1.0);
    ink = Color;
    if (role < 3) ink.a *= ChartFacing;
    if (role == 1) ink.a *= SealedHall;
    activeInk = role >= 2 ? 1.0 : 0.0;
    mapUV = vec2(UV0.x - 2.0 * float(role), UV0.y);
}
