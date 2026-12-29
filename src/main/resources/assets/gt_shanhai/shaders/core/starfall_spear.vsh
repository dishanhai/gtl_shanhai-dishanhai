#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Pulse;
uniform vec4 FocusPose;
uniform vec4 Banks;
uniform float OrbitAdvance;

flat out int material;
flat out int motor;
flat out float bank;
out vec3 localPos;
out vec3 panelPos;
out vec3 eyePos;
out vec2 uv;

// Resolve each rod in its own tapering rectangular frame, before projection. The seven
// axes are the primary rod, two 30-degree arms and four 16.1 by 26.5-degree arms.
vec3 rodFrame(vec3 p) {
    vec3 a = abs(p);
    vec2 horizontal = vec2(1.0, 0.0);
    vec2 elevation = vec2(1.0, 0.0);
    float scale = 1.0;
    float side = dot(a.xz, vec2(.866025404, .5));
    float slope = dot(a, vec3(.859834279, .446197813, .248178412));
    if (slope > max(side, a.x)) {
        horizontal = vec2(.960779154, -.277314653 * sign(p.z));
        elevation = vec2(.894934362, -.446197813 * sign(p.y));
        scale = 1.833333333;
    } else if (side > a.x) {
        horizontal = vec2(.866025404, -.5 * sign(p.z));
        scale = 1.833333333;
    }
    float along = dot(p.xz, horizontal);
    vec3 q = vec3(-dot(vec2(along, p.y), elevation),
                  dot(vec2(along, p.y), vec2(-elevation.y, elevation.x)),
                  dot(p.xz, vec2(-horizontal.y, horizontal.x)));
    return (q - vec3(9, 0, 0)) * scale + vec3(9, 0, material == 2 ? .1193 : .1016);
}

void main() {
    material = int(round(Color.r * 255.0));
    motor = int(round(Color.g * 255.0));
    bank = Banks[int(round(Color.b * 255.0))];
    localPos = Position;
    panelPos = material == 2 || material == 3 ? rodFrame(Position) : Position;
    // Stay in the unrotated ring frame. The machining and clamps turn with the mesh.
    if (motor > 0 && motor <= 2) panelPos = Position.yzx;
    else if (motor > 2 && motor <= 4) panelPos = Position.zxy;
    if (motor > 0) {
        float a;
        if (motor <= 6) {
            a = 6.28318530718 * Pulse.x / (motor % 2 == 1 ? 40.0 : 60.0) + OrbitAdvance;
        } else {
            a = motor == 7 ? FocusPose.x : FocusPose.y;
            localPos.x += motor == 7 ? FocusPose.z : FocusPose.w;
        }
        mat2 spin = mat2(cos(a), sin(a), -sin(a), cos(a));
        if (motor <= 2) localPos.zx = spin * Position.zx;
        else if (motor <= 4) localPos.xy = spin * Position.xy;
        else localPos.yz = spin * Position.yz;
    }
    uv = UV0;
    eyePos = (ModelViewMat * vec4(localPos, 1.0)).xyz;
    gl_Position = ProjMat * vec4(eyePos, 1.0);
}
