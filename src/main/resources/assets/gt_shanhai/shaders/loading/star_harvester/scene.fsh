#version 150
#include "shared.glsl"
in vec2 uv;
out vec4 color;
// @world-sky
uniform sampler2D uNebula;
uniform ivec4 uLayers; // Space, photosphere, refraction, engineering.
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

float granules(vec3 p) {
    vec3 cell = floor(p), f = fract(p);
    vec2 nearest = vec2(9.0);
    for (int z = -1; z <= 1; ++z) for (int y = -1; y <= 1; ++y) for (int x = -1; x <= 1; ++x) {
        vec3 offset = vec3(x,y,z);
        vec3 seed = cell + offset;
        vec3 center = vec3(hash31(seed + 2.3), hash31(seed - 1.7), hash31(seed + 7.3));
        vec3 delta = offset + .19 + .62 * center - f;
        float d = dot(delta, delta);
        nearest = vec2(min(nearest.x, d), min(nearest.y, max(nearest.x, d)));
    }
    // Rising granules are bright. Cooler material sinks in the narrow lanes between them.
    return smoothstep(.008, .22, nearest.y - nearest.x);
}

vec3 photosphere(vec3 n, float limb, float footprint) {
    float latitude = n.y;
    float rotation = 9.0 * uPhase;
    // Differential advection in latitude, with a periodic shear so the long-lived clock wraps cleanly.
    rotation += .16 * (1.0 - latitude * latitude) * sin(13.0 * uPhase);
    float s = sin(rotation), c = cos(rotation);
    vec3 p = vec3(c*n.x - s*n.z, latitude, s*n.x + c*n.z);
    vec3 eddy = vec3(noise3(p * 5.4 + 2.5), noise3(p.yzx * 5.5 + 3.9), noise3(p.zxy * 5.6 + 7.1));
    float convection = 0.0;
    float frequency = 9.1;
    float amplitude = .46;
    float weight = 0.0;
    for (int octave = 0; octave < 6; ++octave) {
        if (octave >= uLayers.y + 2) break;
        float filterWidth = frequency * footprint;
        float visible = 1.0 - smoothstep(.22, .64, filterWidth);
        if (visible < .002) break;
        vec3 drift = vec3(sin(float(octave + 7) * uPhase), cos(11.0 * uPhase), sin(8.0 * uPhase)) * (.15 + .1 * float(octave));
        vec3 local = p * frequency + drift + eddy * (1.1 + .35 * float(octave));
        float cells = 1.0 - abs(2.0 * noise3(local) - 1.0);
        cells = smoothstep(.22, .94, cells);
        convection += amplitude * visible * cells;
        weight += amplitude * visible;
        frequency *= 2.17;
        amplitude *= .53;
    }
    convection /= max(.01, weight);
    float activity = noise3(p * 4.3 + .41 * eddy + vec3(0, .12 * sin(8.0*uPhase), 0));
    float spot = smoothstep(.63, .86, noise3(p * 7.0 + eddy * .84 + .8));
    float bands = .5 + .5 * cos(latitude * 17.0 + 4.3 * activity);
    float heat = .25 + .81 * convection + .24 * activity + .16 * bands - .54 * spot;
    float granulation = 1.0 - smoothstep(.28, .65, footprint * 43.0);
    if (uLayers.y >= 2 && granulation > .001) {
        vec3 flow = vec3(.14 * sin(19.0*uPhase), .16 * cos(15.0*uPhase), .12 * sin(17.0*uPhase));
        float cell = granules(p * 43.0 + eddy * 3.25 + flow);
        heat *= 1.0 + (cell - .63) * .54 * granulation;
    }
    heat += .36 * uActivity.z * smoothstep(.67, .92, activity);
    vec3 cold = uStellarLight * vec3(.37, .57, .85);
    vec3 hot = uStellarLight * vec3(1.09, 1.03, .93);
    return mix(cold, hot, smoothstep(.44, 1.15, heat)) * max(.12, heat) *
           (.29 + .71 * sqrt(max(0.0, limb))) * uReveals.y;
}

void main() {
    vec3 ray = viewRay(uv);
    float projection = dot(ray, uCamera[2]);
    float angularPixel = length(dFdx(ray)) + length(dFdy(ray));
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
    float edge = max(1e-5, .55 * fwidth(radius));
    float cover = (1.0 - smoothstep(uStarRadius - edge, uStarRadius + edge, radius));
    if (uLayers.y > 0 && closest > 0.0 && cover > 0.0) {
        float chord = sqrt(max(0.0, uStarRadius * uStarRadius - radius * radius));
        float t = closest - chord;
        vec3 normal = normalize(uEye + t * ray);
        float limb = -dot(normal, ray);
        float lod = angularPixel * t / (uStarRadius * max(limb, .26));
        background = mix(background, photosphere(normal, limb, lod), cover);
        if (cover >= .5) gl_FragDepth = t * projection / DEPTH_RANGE;
    }
    color = vec4(background, 1);
}
