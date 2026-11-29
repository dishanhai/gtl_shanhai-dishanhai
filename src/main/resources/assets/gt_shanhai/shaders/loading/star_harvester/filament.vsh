#version 150
#include "shared.glsl"
uniform mat3 uRings[4];
uniform vec4 uRingRadius;
uniform vec2 uCollectorPort;
uniform vec2 uScreenSize;
uniform ivec4 uPaths; // Segments, ports, threads per port, visible rings.
uniform int uLinks;
uniform float uStress;
out float edge;
out float along;
out float depth;
flat out float kind;
flat out float seed;
flat out int thread;

vec3 polar(float angle, float radial, float height) {
    return vec3(cos(angle) * radial, height, sin(angle) * radial);
}

vec3 trajectory(float t, int path) {
    int primary = uPaths.y * uPaths.z * 2;
    if (path >= primary + uLinks) {
        int flare = path - primary - uLinks;
        float longitude = float(flare) * (TAU / 7.0) - 7.0 * uPhase;
        float latitude = .64 * sin(float(flare) * 2.39996);
        float arch = sin(t * (TAU * .5));
        float amplitude = .045 + (.035 + .073 * uStress) * (.52 + .48 * sin(float(flare) + 18.0 * uPhase));
        float rad = uStarRadius * .999 + amplitude * arch;
        float span = .31 + .15 * sin(float(flare) * 2.8);
        float tilt = latitude + (t - .5) * span + .04 * arch;
        return polar(longitude + (t - .5) * .56, rad * cos(tilt), rad * sin(tilt));
    }
    if (path >= primary) {
        int link = path - primary;
        int ring = 1 + link % max(1, uPaths.w - 1);
        float a = uCollectorPort.y + TAU * float(link) / 6.0;
        vec3 start = uRings[0] * polar(a, uCollectorPort.x + .018, 0.0);
        vec3 end = uRings[ring] * polar(a + .52, uRingRadius[ring], .012);
        vec3 tangent = normalize(start + end + vec3(0, .01, 0));
        vec3 bend = mix(start, end, .42) + tangent * .21;
        return mix(mix(start, bend, t), mix(bend, end, t), t);
    }
    int hemisphere = path % 2;
    int port = (path / 2) % uPaths.y;
    int strand = path / (2 * uPaths.y);
    float a = uCollectorPort.y + TAU * float(port) / float(uPaths.y);
    float signY = hemisphere == 0 ? 1.0 : -1.0;
    float spread = float(strand) * .16;
    float arc = sin(t * (TAU * .5));
    float bend = (.50 + spread) * (1.0 - t) * (1.0 - t);
    a -= bend * signY;
    a += arc * (.014 + .045 * uStress) * sin(a * 5.0 - 2.0 * uFlowPhase + float(strand));
    float startY = uStarRadius * (.63 + .09 * float(strand));
    float startR = sqrt(max(.001, uStarRadius * uStarRadius - startY * startY));
    float radial = mix(startR, uCollectorPort.x + .003, t) + (.031 + spread * .03) * arc;
    float height = signY * (startY * (1.0 - t) + (.071 + .24 * spread) * arc);
    return uRings[0] * polar(a, radial, height);
}

vec3 project(vec3 world) {
    vec3 p = transpose(uCamera) * (world - uEye);
    return vec3(p.x / uFrame.x + p.z * uFrame.z, p.y / uFrame.y, p.z);
}

void main() {
    int quad = gl_VertexID / 6;
    int index = gl_VertexID % 6;
    int path = quad / uPaths.x;
    int section = quad % uPaths.x;
    bool endpoint = index == 2 || index == 3 || index == 5;
    bool outerSide = index == 1 || index == 2 || index == 5;
    float t = (float(section) + (endpoint ? 1.0 : 0.0)) / float(uPaths.x);
    float dt = .47 / float(uPaths.x);
    vec3 p = project(trajectory(t, path));
    vec3 a = project(trajectory(max(0.0, t - dt), path));
    vec3 b = project(trajectory(min(1.0, t + dt), path));
    vec2 tangent = (b.xy / b.z - a.xy / a.z) * uScreenSize;
    vec2 perpendicular = normalize(vec2(-tangent.y, tangent.x) + vec2(1e-6,0));
    int primary = uPaths.y * uPaths.z * 2;
    kind = path < primary ? 0.0 : path < primary + uLinks ? 1.0 : 2.0;
    thread = kind > .5 ? 0 : path / (2 * uPaths.y);
    float size = clamp(uScreenSize.y / 690.0, 1.0, 3.0);
    float radius = (thread == 0 ? 2.6 : 1.5) * size;
    edge = outerSide ? 1.0 : -1.0;
    vec2 shift = perpendicular * edge * radius * 2.0 / uScreenSize;
    gl_Position = vec4(p.xy + shift * p.z, 0, p.z);
    depth = p.z / DEPTH_RANGE;
    along = t;
    seed = float(path) * 2.3999632;
}
