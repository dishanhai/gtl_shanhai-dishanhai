#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D DensityAtlas;
uniform sampler2D OccupiedBricks;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec2 Viewport;
uniform vec4 VolumeGrid; // Native pixel origin and low-to-native pixel scale.
uniform int LinearTarget;
uniform vec4 Field; // Time and source activity.
uniform vec4 March; // Step budget, radius, atlas layer size, atlas columns.
uniform int VolumeDiagnostic;
out vec4 fragColor;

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

vec4 density(vec3 p) {
    vec3 grid = clamp(p * (0.5 / March.y) + 0.5, 0.0, 1.0) * (March.z - 1.0);
    float nearLayer = floor(grid.z);
    vec4 d0 = texture(DensityAtlas, atlasUv(grid.xy, nearLayer));
    vec4 d1 = texture(DensityAtlas, atlasUv(grid.xy, min(nearLayer + 1.0, March.z - 1.0)));
    return mix(d0, d1, fract(grid.z));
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

void main() {
    vec2 pixel = VolumeGrid.xy + gl_FragCoord.xy * VolumeGrid.zw;
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, 0.0);
    vec3 ray = normalize(unproject(ndc, 0.75) - start);
    float b = dot(start, ray);
    float discriminant = b * b - dot(start, start) + March.y * March.y;
    if (discriminant <= 0.0) discard;
    float span = sqrt(discriminant);
    float entry = -b - span, exit = -b + span;
    float begin = max(0.0, entry);
    float end = exit;
    vec2 uv = sceneUv(pixel);
    float opaque = texture(SceneDepth, uv).r;
    if (opaque < 1.0) end = min(end, dot(unproject(ndc, opaque) - start, ray));
    float path = end - begin;
    if (path <= 0.001) discard;
    // At native and reduced capture resolution the live depth test still rejects foreground armor.
    gl_FragDepth = projectDepth(start + ray * begin);
    float nearWeight = 1.0 - smoothstep(0.0, March.y * .65, begin);
    int steps = int(clamp(ceil(March.x * path / (2.0 * March.y) * (1.0 + .56 * nearWeight)), 5.0, March.x));
    float stepSize = path / float(steps);
    vec3 sum = vec3(0.0);
    float transmission = 1.0;
    float volumeIntegral = 0.0;
    int fineSamples = 0;
    float driftPhase = phase(0.065);
    float crossPhase = phase(0.0481);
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
        vec4 f = density(p + drift);
        if (VolumeDiagnostic == 4) f = vec4(0.0, f.g, 0.0, 0.0);
        fineSamples++;
        if (max(max(f.r, f.g), max(f.b, f.a)) < 0.0019) continue;
        float ridge = smoothstep(.075, .51, f.r);
        vec3 filament = f.r * mix(vec3(.057, .095, .155), vec3(.27, .29, .32), ridge);
        vec3 gas = f.g * mix(vec3(.022, .049, .079), vec3(.12, .095, .074), ridge);
        vec3 sheet = f.a * vec3(.066, .091, .138);
        float opacity = dot(f, vec4(0.012, 0.027, 0.22, 0.042)) * Field.y * stepSize;
        float remaining = exp(-opacity);
        float integral = opacity < 0.001 ? 1.0 : (1.0 - remaining) / opacity;
        sum += transmission * Field.y * stepSize * integral
                * (filament * (.17 + .14 * ridge) + gas * .10 + sheet * .065);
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
