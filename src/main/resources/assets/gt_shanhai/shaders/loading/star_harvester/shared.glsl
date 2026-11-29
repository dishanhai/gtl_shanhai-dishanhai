const float TAU = 6.2831853072;
const float DEPTH_RANGE = 10.0;
uniform mat3 uCamera;
uniform vec3 uEye;
uniform vec3 uFrame; // Horizontal and vertical tangents, horizontal framing offset.
uniform vec3 uStellarLight;
uniform float uStarRadius;
uniform float uPhase;
uniform float uFlowPhase;

vec3 viewRay(vec2 uv) {
    vec2 ndc = uv * 2.0 - 1.0;
    return normalize(uCamera * vec3((ndc.x - uFrame.z) * uFrame.x, ndc.y * uFrame.y, 1.0));
}

vec2 sphere(vec3 eye, vec3 ray, float radius) {
    float closest = -dot(eye, ray);
    vec3 crossing = eye + closest * ray;
    float chord2 = radius * radius - dot(crossing, crossing);
    if (chord2 < 0.0) return vec2(-1.0);
    float chord = sqrt(chord2);
    return vec2(closest - chord, closest + chord);
}

float hash31(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash31(i), hash31(i + vec3(1,0,0)), f.x),
                   mix(hash31(i + vec3(0,1,0)), hash31(i + vec3(1,1,0)), f.x), f.y),
               mix(mix(hash31(i + vec3(0,0,1)), hash31(i + vec3(1,0,1)), f.x),
                   mix(hash31(i + vec3(0,1,1)), hash31(i + vec3(1,1,1)), f.x), f.y), f.z);
}

vec2 skyUv(vec3 d) {
    return vec2(atan(d.z, d.x) / TAU + .5, asin(clamp(d.y, -1.0, 1.0)) / (TAU * .5) + .5);
}
