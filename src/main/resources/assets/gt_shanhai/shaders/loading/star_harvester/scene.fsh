#version 150
#include "shared.glsl"
in vec2 uv;
out vec4 color;
// @world-sky
uniform sampler2D uNebula;
uniform ivec4 uLayers; // Space, reserved, refraction, engineering.
uniform vec4 uReveals; // Space, star, engineering, UI dimming.
uniform vec4 uActivity; // Nodes, magnetic field, extraction, instability.
uniform float uNebulaDensity;

vec3 stars(vec3 direction, float scale, float chance, float footprint, float tint) {
    vec3 p = direction * scale;
    vec3 cell = floor(p);
    float seed = hash31(cell + tint);
    vec3 center = .26 + .48 * vec3(hash31(cell + 2.1), hash31(cell + 4.6), hash31(cell + 7.3));
    float width = .022 + .063 * seed * seed;
    float aa = min(.19, footprint * scale);
    float star = 1.0 - smoothstep(max(0.0, width - aa), width + aa, length(fract(p) - center));
    float attenuation = width / (aa + width);
    vec3 temperature = mix(vec3(.57,.75,1), vec3(1,.74,.48), hash31(cell - 1.8));
    return seed > chance ? pow(seed, 6.0) * star * attenuation * temperature : vec3(0);
}

void main() {
    vec3 ray = viewRay(uv);
    float projection = dot(ray, uCamera[2]);
    float closest = -dot(uEye, ray);
    vec3 impact = uEye + closest * ray;
    float radius = length(impact);
    vec3 background = vec3(.003, .007, .016);
    if (uLayers.x > 0) {
        vec3 distorted = ray;
        if (uLayers.z > 0 && closest > 0.0) {
            float gaussian = exp(-5.0 * abs(radius - uStarRadius));
            float lens = .00038 / max(.07, radius * radius);
            float heat = sin(radius * 39.0 - 11.0 * uPhase) * (.002 + .005 * uActivity.w) * gaussian;
            distorted = normalize(ray + impact * (lens + heat * float(uLayers.z) * .25));
        }
#ifdef WORLD_SKY
        // Keep the existing near-star refraction without mapping a flat painting onto a sphere.
        vec2 st = uv;
        if (uLayers.z > 0 && closest > 0.) {
            vec3 local = transpose(uCamera) * distorted;
            st = clamp(.5 + .5 * (local.xy / (uFrame.xy * max(.001, local.z)) + vec2(uFrame.z, 0.)), 0., 1.);
        }
        background = pow(max(worldSky(st), vec3(0.)), vec3(2.2));
#else
        float angularPixel = length(dFdx(ray)) + length(dFdy(ray));
        vec3 distant = normalize(distorted + vec3(uEye.x, uEye.y, 0) * .014);
        background += texture(uNebula, skyUv(distant)).rgb * uNebulaDensity * .74;
        background += stars(distant, 161.0, .84, angularPixel, 2.0) * .22;
        if (uLayers.x >= 2) background += stars(distorted, 89.0, .91, angularPixel, 3.0) * .61;
        if (uLayers.x >= 3) {
            vec3 foreground = normalize(distorted - vec3(uEye.x, uEye.y, 0) * .028);
            background += stars(foreground, 62.0, .93, angularPixel, 4.0) * .80;
        }
#endif
    }
    background *= mix(.14, 1.0, uReveals.x);

    if (uLayers.w > 0 && uReveals.x > .05) {
        vec2 p = (uv - .5) * vec2(uFrame.x / uFrame.y, 1);
        p.x -= .5 * uFrame.z * uFrame.x / uFrame.y;
        float r = length(p);
        float pixel = max(.0001, fwidth(r));
        float orbit = 1.0 - smoothstep(pixel, 2.8 * pixel, abs(fract(r * 10.0 + .23) - .5) / 10.0);
        float angle = atan(p.y, p.x + .0000001);
        float axes = 1.0 - smoothstep(pixel * .4, pixel * 1.6, min(abs(p.x), abs(p.y)));
        float ticks = smoothstep(.70, .96, cos(angle * (uLayers.w > 2 ? 48.0 : 24.0)));
        float sweep = exp(-17.0 * (1.0 - cos(angle - 21.0 * uPhase)));
        float telemetry = uReveals.z + .07 * uReveals.x * uActivity.x;
        float framing = (1.0 - smoothstep(.35, .54, r)) * smoothstep(.12, .19, r);
        background += vec3(.08, .35, .44) * telemetry * framing *
                      (orbit * (.09 + .31 * sweep) * ticks + .10 * axes);
    }

    gl_FragDepth = 1.0;
    color = vec4(background, 1);
}
