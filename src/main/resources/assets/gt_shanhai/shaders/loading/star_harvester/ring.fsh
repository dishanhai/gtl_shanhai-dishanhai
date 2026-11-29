#version 150
#include "shared.glsl"
in vec3 position;
in vec3 normal;
in vec3 localPosition;
in vec2 tile;
flat in int material;
flat in int ring;
out vec4 color;
uniform sampler2DArray uMaterials;
uniform mat3 uRings[4];
uniform vec4 uRingRadius;
uniform vec4 uRingWidth;
uniform int uRingCount;
uniform int uDetail;
uniform vec4 uReveals;
uniform vec4 uActivity;
uniform float uRingReveal;

void main() {
    vec3 n = normalize(normal);
    vec3 toStar = normalize(-position);
    vec3 toEye = normalize(uEye - position);
    float radius = length(position);
    float direct = max(0.0, dot(n, toStar));
    float grazing = pow(1.0 - abs(dot(n, toEye)), 2.0);
    float angle = atan(localPosition.z, localPosition.x);
    float yaw = angle - float(ring) * .39;
    float shadow = 1.0;
    if (uDetail >= 2) {
        for (int i = 0; i < 4; ++i) {
            if (i >= ring || i >= uRingCount) break;
            vec3 other = transpose(uRings[i]) * position;
            // A finite stellar disk partially illuminates the box beams of the inner ring.
            float onPlane = 1.0 - smoothstep(.01, .045, abs(other.y) * uRingRadius[i] / radius);
            shadow *= 1.0 - onPlane * min(.40, uRingWidth[i] * 2.8);
        }
    }
    vec3 base = texture(uMaterials, vec3(tile, float(material)), float(4 - uDetail) * .52).rgb;
    float side = .26 + .74 * max(0.0, dot(n, normalize(vec3(-.40,.75,-.31))));
    vec3 key = uStellarLight * uReveals.y * (direct + .11) * shadow / (.42 + 1.85 * radius * radius);
    vec3 fill = vec3(.075, .14, .22) * side;
    vec3 edgeLight = mix(vec3(.014,.026,.046), vec3(.07,.13,.20), grazing);
    vec3 shade = base * (key + fill) + edgeLight * (.27 + .73 * side);
    if (uDetail >= 3) {
        vec2 seam = min(tile, 1.0 - tile);
        vec2 pixel = fwidth(tile);
        float inset = smoothstep(.012, .019 + pixel.x, seam.x) * smoothstep(.020, .027 + pixel.y, seam.y);
        float resolve = 1.0 - smoothstep(.07, .45, max(pixel.x, pixel.y));
        float specular = pow(max(0.0, dot(n, normalize(toStar + toEye + vec3(.00001)))), material == 1 ? 20.0 : 34.0);
        shade *= mix(1.0, .73 + .27 * inset, resolve);
        shade += specular * key * (material == 2 ? .13 : .39);
        if (material == 1 || material == 2) {
            vec2 rivet = (seam - vec2(.108, .143)) * vec2(1.0, .7);
            float radius = length(rivet);
            float mark = 1.0 - smoothstep(.026, .032 + max(pixel.x,pixel.y), radius);
            shade += mark * resolve * (.025 + .14 * key);
        }
    }
    float localNode = hash31(vec3(floor((yaw / TAU + .5) * (ring == 3 ? 15.0 : 12.0)), ring, 7));
    float pulse = pow(.5 + .5 * cos(3.0 * yaw - uFlowPhase), 12.0);
    float calibration = smoothstep(-.22, .88, cos(yaw - 14.0 * uPhase));
    if (material == 4) {
        shade += vec3(.045,.54,.83) * uActivity.x * (.08 + .68 * pulse);
    }
    if (material == 5 || material == 6) {
        float phase = uFlowPhase + localNode * TAU;
        float ready = mix(.15 + .17 * calibration, .45 + .55 * (.5 + .5*cos(phase)), smoothstep(.15, .8, uActivity.x));
        vec3 node = material == 6 ? vec3(1.35,.73,.22) : vec3(.12,.81,1.24);
        shade += node * uActivity.x * ready * (.45 + .55 * pulse);
    }
    shade += vec3(.04,.23,.29) * uReveals.z * pow(calibration, 15.0);
    float reveal = smoothstep(float(ring) * .11, .61 + float(ring) * .11, uRingReveal);
    if (reveal < .006) discard;
    gl_FragDepth = dot(position - uEye, uCamera[2]) / DEPTH_RANGE;
    color = vec4(shade, reveal);
}
