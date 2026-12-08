#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D DensityAtlas;
uniform sampler2D NebulaAtlas;
uniform sampler2D OccupiedBricks;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec2 Viewport;
uniform vec4 VolumeGrid; // Native pixel origin and low-to-native pixel scale.
uniform int HasSceneDepth;
uniform int LinearTarget;
uniform vec4 Field; // Time, field intensity, extraction activity, radius.
uniform int ExtractorMask;
uniform vec4 CosmicEvent;
uniform vec2 CosmicActivity;
uniform vec2 NebulaQuality; // Interior detail and local nebula chroma.
uniform vec4 March; // Step budget, radius, atlas layer size, atlas columns.
uniform int VolumeDiagnostic;
uniform vec4 NebulaFocus; // Local center and radius of the type shown in a diagnostic.
out vec4 fragColor;

const vec3 foldNormal = vec3(.795, -.493, .354);
const vec3 foldTangent = vec3(.527, .850, 0.0);
const vec3 foldBitangent = vec3(-.301, .187, .936);
const vec3 foldWave = 3.85 * foldNormal;
const vec3 bendWave = 1.28 * foldTangent + .78 * foldBitangent;
const vec3 threadWave = 5.25 * foldTangent + 1.08 * foldBitangent;

vec3 unproject(vec2 ndc, float depth) {
    vec4 p = ClipToLocal * vec4(ndc, 2.0 * depth - 1.0, 1.0);
    return p.xyz / p.w;
}

float projectDepth(vec3 position) {
    vec4 p = LocalToClip * vec4(position, 1.0);
    return clamp(0.5 + 0.5 * p.z / p.w, 0.0, 1.0);
}

vec2 sceneUv(vec2 pixel) {
    vec2 bounds = 0.5 / vec2(textureSize(SceneDepth, 0));
    return clamp((pixel - CopyRect.xy) * CopyUv / CopyRect.zw, bounds, CopyUv - bounds);
}

float phase(float rate) {
    const float tau = 6.2831853;
    return tau * fract(Field.x * floor(rate * (18000.0 / tau) + 0.5) / 18000.0);
}

vec2 atlasUv(vec2 cell, float layer) {
    float size = March.z, columns = March.w;
    vec2 tile = vec2(mod(layer, columns), floor(layer / columns));
    return (cell + tile * size + 0.5) / vec2(size * columns, size * size / columns);
}

float emptySpan(vec3 point, vec3 direction) {
    float bricks = March.z * 0.25;
    float extent = 2.0 * March.y / bricks;
    vec3 grid = (point + March.y) / extent;
    ivec3 cell = clamp(ivec3(floor(grid)), ivec3(0), ivec3(int(bricks) - 1));
    ivec2 at = cell.xy + ivec2(cell.z % 4, cell.z / 4) * int(bricks);
    if (texelFetch(OccupiedBricks, at, 0).r > 0.0) return 0.0;
    vec3 next = vec3(cell) + step(0.0, direction);
    vec3 safeDirection = max(vec3(0.00001), abs(direction));
    vec3 distance = abs(next - grid) * extent / safeDirection;
    return min(distance.x, min(distance.y, distance.z));
}

float nebulaFolds(vec3 point, vec2 weight) {
    float bend = sin(dot(point, bendWave));
    float sheet = .5 + .5 * cos(dot(point, foldWave) + 1.32 * bend);
    float threads = weight.y > 0.0 ? cos(dot(point, threadWave) + 1.24 * sheet) : 0.0;
    return weight.x * (1.12 * (sheet * sheet - .375) + weight.y * .28 * sheet * threads);
}

float extractionChannel(vec3 p, float distanceToCenter) {
    if (distanceToCenter < .76 * Field.w) return 0.0;
    vec3 direction = p / distanceToCenter;
    vec3 distances = abs(direction);
    int axis = distances.x >= max(distances.y, distances.z) ? 0 : distances.y >= distances.z ? 1 : 2;
    int port = 2 * axis + (direction[axis] > 0.0 ? 1 : 0);
    float cone = smoothstep(.972, .997, distances[axis]);
    return float((ExtractorMask >> port) & 1) * cone * smoothstep(.76 * Field.w, .96 * Field.w, distanceToCenter);
}

void main() {
    vec2 pixel = VolumeGrid.xy + gl_FragCoord.xy * VolumeGrid.zw;
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, 0.0);
    vec3 ray = normalize(unproject(ndc, 0.75) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, Field.w, chord);
    if (chord <= 0.0) discard;
    float begin = max(0.0, surfaces.x);
    float end = surfaces.y;
    bool nebulaOnly = VolumeDiagnostic == 4;
    bool focused = nebulaOnly && NebulaFocus.w > 0.0;
    if (focused) {
        vec2 focusSpan = pocketSurfaces(start - NebulaFocus.xyz, ray, NebulaFocus.w, chord);
        if (chord <= 0.0) discard;
        begin = max(begin, focusSpan.x);
        end = min(end, focusSpan.y);
    }
    if (HasSceneDepth != 0) {
        float opaque = texture(SceneDepth, sceneUv(pixel)).r;
        if (opaque < 1.0) end = min(end, dot(unproject(ndc, opaque) - start, ray));
    }
    float path = end - begin;
    if (path <= 0.001) discard;
    // A direct draw without a depth copy can only accept a ray when the entire volume is visible.
    gl_FragDepth = projectDepth(start + ray * (HasSceneDepth != 0 ? begin : end));
    float nearWeight = 1.0 - smoothstep(0.0, March.y * .65, begin);
    float desiredSteps = March.x * path / (2.0 * March.y) * (1.0 + .56 * nearWeight);
    if (focused) desiredSteps = max(desiredSteps, path / .32);
    desiredSteps *= mix(.55, 1.0, smoothstep(.35, 1.0, NebulaQuality.x));
    int steps = int(clamp(ceil(desiredSteps), 5.0, March.x));
    float stepSize = path / float(steps);
    // Soften the folds before a single ray step covers too much of a cycle.
    float foldRate = abs(dot(ray, foldWave)) + 1.32 * abs(dot(ray, bendWave));
    float threadRate = abs(dot(ray, threadWave)) + .62 * foldRate;
    vec2 phaseFootprint = stepSize * vec2(foldRate, threadRate);
    vec2 foldWeight = 1.0 - smoothstep(vec2(.88, .67), vec2(2.65, 2.25), phaseFootprint);
    foldWeight *= vec2(NebulaQuality.x, smoothstep(.45, .93, NebulaQuality.x));
    vec3 sum = vec3(0.0);
    float transmission = 1.0;
    float volumeIntegral = 0.0;
    int fineSamples = 0;
    float driftPhase = phase(0.065);
    float crossPhase = phase(0.0481);
    float illuminationPhase = phase(0.0195);
    float illuminationAmplitude = 0.18 * sin(illuminationPhase);
    bool sampleNebula = VolumeDiagnostic == 0 || nebulaOnly;
    bool hasEvent = CosmicEvent.w > 0.0 && CosmicActivity.y >= .5;
    if (hasEvent) {
        float eventChord;
        pocketSurfaces(start - CosmicEvent.xyz, ray, CosmicEvent.w, eventChord);
        hasEvent = eventChord > 0.0;
    }
    bool collects = VolumeDiagnostic == 0 && Field.z > .01 && ExtractorMask != 0;
    float extractionPhase = phase(.22);
    for (int i = 0; i < 64; i++) {
        if (i >= steps) break;
        vec3 mid = start + ray * (begin + (float(i) + 0.5) * stepSize);
        // Dither in field coordinates; the same stationary ray never needs a previous frame.
        vec3 p = mid + ray * (stepSize * 0.23 * sin(dot(mid, vec3(2.52, 1.55, 2.17))));
        float skip = emptySpan(p, ray);
        if (skip > 0.0) {
            i += max(0, int(floor(skip / stepSize - 0.51)));
            continue;
        }
        vec3 drift = 0.055 * vec3(sin(driftPhase + p.y * 0.44), sin(crossPhase + p.z * 0.31),
                                cos(driftPhase + p.x * 0.52));
        vec3 samplePoint = p + drift;
        vec3 grid = clamp(samplePoint * (0.5 / March.y) + 0.5, 0.0, 1.0) * (March.z - 1.0);
        float nearLayer = floor(grid.z);
        vec2 nearUv = atlasUv(grid.xy, nearLayer);
        vec2 farUv = atlasUv(grid.xy, min(nearLayer + 1.0, March.z - 1.0));
        float layerMix = fract(grid.z);
        vec4 f = mix(texture(DensityAtlas, nearUv), texture(DensityAtlas, farUv), layerMix);
        fineSamples++;
        if (max(max(f.r, f.g), max(f.b, f.a)) < 0.0019) continue;
        vec4 nebula = vec4(0.0);
        if (sampleNebula && max(f.g, f.b) > 0.005) {
            nebula = mix(texture(NebulaAtlas, nearUv), texture(NebulaAtlas, farUv), layerMix);
            if (NebulaQuality.y != 1.0 && nebula.a > 0.0) {
                vec3 gray = vec3(dot(nebula.rgb, vec3(.2126, .7152, .0722)));
                nebula.rgb = max(vec3(0.0), mix(gray, nebula.rgb, NebulaQuality.y));
            }
        }
        float typedGas = .46 * nebula.a;
        float extinction;
        vec3 emission;
        if (nebulaOnly) {
            if (nebula.a < 0.003) continue;
            extinction = min(f.g, typedGas) * .027 + f.b * .22 * smoothstep(.003, .025, nebula.a);
            emission = vec3(0.0);
        } else {
            float ridge = smoothstep(.075, .51, f.r);
            // The atlas defines the branching geometry. A soft shoulder keeps
            // faint branches visible around denser, less blue spines.
            float shoulder = smoothstep(.018, .17, f.r);
            vec3 filament = f.r * shoulder * mix(vec3(.075, .104, .151), vec3(.29, .32, .37), ridge);
            // G also carries typed coverage for occupancy and galaxy attenuation.
            float diffuseGas = max(0.0, f.g - typedGas);
            vec3 gas = diffuseGas * mix(vec3(.030, .049, .081), vec3(.12, .095, .074), ridge);
            float wall = f.a * smoothstep(.028, .34, f.a);
            vec3 sheet = wall * vec3(.016, .020, .029);
            float dustShadow = 1.0 - .40 * smoothstep(.042, .38, f.b);
            extinction = dot(f, vec4(.012, .027, .22, .042));
            emission = (filament * (.31 + .20 * ridge) + sheet) * dustShadow + gas * .12;
        }
        if (nebula.a > 0.0) {
            float illumination = 1.0 + illuminationAmplitude * cos(dot(p, vec3(.49, .31, .27)) + illuminationPhase);
            float folds = 0.0;
            if (nebula.a > .025 && foldWeight.x > 0.0) {
                folds = smoothstep(.025, .30, nebula.a) * nebulaFolds(samplePoint, foldWeight);
                float cloudExtinction = min(f.g, typedGas) * .027 + min(f.b, nebula.a) * .22;
                extinction += .30 * folds * cloudExtinction;
            }
            // A faint outer envelope still scatters. Concentrate most emission in the clumps
            // and illuminated walls so broad sightlines keep their depth and color separation.
            float localEmission = .13 + .14 * smoothstep(.035, .25, nebula.a);
            emission += nebula.rgb * (localEmission * nebula.a * illumination * (1.0 + folds));
        }
        if (hasEvent) {
            vec3 offset = (p - CosmicEvent.xyz) / CosmicEvent.w;
            float influence = CosmicActivity.x * (1.0 - smoothstep(.06, 1.0, dot(offset, offset)));
            float matter = CosmicActivity.y < 2.5 ? nebula.a : max(f.r, nebula.a);
            vec3 localLight = CosmicActivity.y < 2.5 ? vec3(.18, .25, .40) * nebula.rgb : vec3(.13, .17, .23);
            emission += influence * matter * (localLight + .70 * emission);
        }
        if (collects) {
            float distanceToCenter = length(p);
            float channel = extractionChannel(p, distanceToCenter);
            if (channel > 0.0) {
                float pulse = .72 + .28 * sin(.52 * distanceToCenter - extractionPhase);
                emission += vec3(.10, .19, .28) * f.g * Field.z * channel * pulse;
            }
        }
        float opacity = extinction * Field.y * stepSize;
        float remaining = exp(-opacity);
        float integral = opacity < 0.001 ? 1.0 : (1.0 - remaining) / opacity;
        sum += transmission * Field.y * stepSize * integral * emission;
        transmission *= remaining;
        volumeIntegral += dot(f, vec4(0.6, 0.23, 0.12, 0.36)) * stepSize;
        if (transmission < 0.018) break;
    }

    if (VolumeDiagnostic == 3) {
        fragColor = vec4(vec3(transmission), 1.0);
        return;
    }
    if (VolumeDiagnostic == 2) {
        fragColor = vec4(float(fineSamples) / 64.0, float(steps) / 64.0, 0.0, 1.0);
        return;
    }
    if (VolumeDiagnostic == 1) {
        fragColor = vec4(vec3(1.0 - exp(-volumeIntegral * 0.55)), 1.0);
        return;
    }
    fragColor = vec4(chaosEmission(sum, LinearTarget), 1.0 - transmission);
}
