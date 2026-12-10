#version 150

#moj_import <gt_shanhai:stellar_material.glsl>
#moj_import <gt_shanhai:stellar_animation.glsl>
#moj_import <gt_shanhai:stellar_radiance.glsl>
#moj_import <gt_shanhai:stellar_irradiance.glsl>

uniform sampler2D Sampler0;
uniform sampler2D MaterialCells;
uniform sampler2D MaterialSprites;
uniform vec4 ColorModulator;
uniform float ObservationLight;
uniform float RingSweep;
uniform float MaterialSweep;
uniform float SelectionSweep;
uniform float Engineering;
uniform float StructureTransparency;
uniform int StructureDepthOnly;
uniform float StudyBackDepth;
uniform float MaterialTier;
uniform vec4 MaterialTimeline;
uniform vec4 MaterialMotion;
uniform vec4 MaterialOptions;
uniform vec4 MaterialSignal;
uniform int MaterialRing;
uniform float MaterialRingOrigin;
uniform float CollectorOffset;
uniform float MetricScale;
uniform vec3 RingSection;
uniform int MaterialHeading;
uniform int WorldSurface;
uniform int LegacySurface;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec2 texCoord;
in vec3 viewNormal;
in vec3 localPosition;
in vec3 localView;
in float faceTone;
in float cameraDistance;
in float studyViewZ;
flat in vec3 surfaceNormal;
flat in float surfaceRole;
flat in float arcRadius;
flat in ivec2 fixture;
flat in int reliefWall;

out vec4 fragColor;

vec3 materialAt(vec2 uv, vec2 dx, vec2 dy, float footprint, float role, int finish, float tier) {
    float filtered = smoothstep(.24, .74, footprint);
    vec3 coarse = stellarDistanceColor(tier, int(role));
    if (filtered >= .999) return coarse;
    return mix(stellarTile(Sampler0, MaterialSprites, ivec2(finish * 2, int(tier) - 1), uv, dx, dy).rgb,
            coarse, filtered);
}

// Constant arc pitch per band, metric radial/axial pitch across it. The tangent
// derivatives never cross the atan branch cut or a wrapping atlas tile.
vec2 ringTile(float angle, float radial, out vec2 dx, out vec2 dy) {
    vec2 outward = localPosition.xz / max(radial, .01);
    vec2 tangent = vec2(-outward.y, outward.x);
    float repeats = max(1.0, round(TAU * arcRadius * MetricScale));
    bool horizontal = abs(surfaceNormal.y) > .5;
    bool endCap = abs(dot(surfaceNormal.xz, tangent)) > .6;
    vec3 along = endCap ? vec3(outward.x, 0.0, outward.y) * MetricScale
            : vec3(tangent.x, 0.0, tangent.y) * (repeats / max(TAU * radial, .01));
    vec3 across = horizontal ? vec3(outward.x, 0.0, outward.y) * MetricScale : vec3(0.0, -MetricScale, 0.0);
    vec3 sx = dFdx(localPosition), sy = dFdy(localPosition);
    dx = vec2(dot(sx, along), dot(sx, across));
    dy = vec2(dot(sy, along), dot(sy, across));
    return fract(vec2(endCap ? radial * MetricScale : angle * repeats,
            .5 + (horizontal ? radial - RingSection.x : -localPosition.y) * MetricScale));
}

vec2 maskUv() {
    if (abs(surfaceNormal.y) < .5) return texCoord;
    // Chunk models keep horizontal face UVs in world axes when the structure turns.
    vec2 offset = texCoord - .5;
    if (MaterialHeading == 2) return .5 - offset;
    if (MaterialHeading == 1) return .5 + surfaceNormal.y * vec2(offset.y, -offset.x);
    if (MaterialHeading == 3) return .5 + surfaceNormal.y * vec2(-offset.y, offset.x);
    return texCoord;
}

void main() {
    if (WorldSurface == 0 && StudyBackDepth < 0.0 && studyViewZ > StudyBackDepth) discard;
    if (WorldSurface == 0 && StructureDepthOnly != 0) {
        fragColor = vec4(0.0);
        return;
    }
    vec3 n = normalize(viewNormal);
    float key = max(dot(n, normalize(vec3(-.42, .58, .70))), 0.0);
    float fill = max(dot(n, normalize(vec3(.72, -.29, .63))), 0.0);
    float rim = 1.0 - clamp(n.z, 0.0, 1.0);
    float light = mix(.76, 1.30, ObservationLight) + .54 * key + .24 * fill + .10 * rim;
    float azimuth = fract(atan(localPosition.z, localPosition.x) / TAU + .5);
    bool fixedSurface = MaterialRing < 0;
    float angular = fract(azimuth + .5);
    int sector = int(floor(angular * 64.0));
    int address = fixedSurface ? fixture.x : (MaterialRing * 8 + int(surfaceRole)) * 64 + sector;
    float role = fixedSurface ? float(fixture.y & 31) : surfaceRole;
    float tier = MaterialTier, oldTier = MaterialTier, elapsed = 127.0;
    if (tier < 0.0) {
        vec3 data = texelFetch(MaterialCells, ivec2(address % 128, address / 128), 0).rgb;
        tier = round(data.r * 255.0);
        oldTier = round(data.g * 255.0) / 32.0;
        elapsed = data.b * 255.0 + MaterialTimeline.w;
        if (tier < .5 && WorldSurface == 2) discard;
        tier = max(tier, 1.0);
        oldTier = max(oldTier, 1.0);
    }

    float radial = length(localPosition.xz);
    vec2 dx = dFdx(texCoord), dy = dFdy(texCoord);
    vec2 uv = texCoord;
    if (!fixedSurface) uv = ringTile(angular, radial, dx, dy);
    vec2 gradient = abs(dx) + abs(dy);
    float footprint = max(gradient.x, gradient.y);
    float delay = fixedSurface ? min(float((fixture.y >> 9) & 127) * .75, 47.0)
            : stellarRingDelay(angular, MaterialRingOrigin, MaterialRing);
    float ready = smoothstep(10.0, 51.0, elapsed - delay);
    float quality = MaterialOptions.z;
    vec2 aligned = WorldSurface == 2 ? maskUv() : uv;
    ivec2 pixel = stellarPixel(aligned);
    bool stellar = role == 7.0;
    float rebuilt = quality > 0.0 && !stellar ? stellarReveal(pixel, ready) : 1.0;
    float prior = mix(floor(oldTier), ceil(oldTier), stellarReveal(pixel, fract(oldTier)));
    float grade = mix(prior, tier, rebuilt);
    float rebuilding = stellar || reliefWall != 0 ? 0.0 : step(.01, abs(oldTier - tier))
            * (1.0 - smoothstep(3.0, 16.0, abs(elapsed - delay - 23.0)));
    float wave = (1.0 - smoothstep(3.0, 14.0, abs(MaterialTimeline.z - delay - 16.0)))
            * step(.02, abs(MaterialTimeline.y - MaterialTimeline.x));
    float phase = smoothstep(9.0, 46.0, MaterialTimeline.z - delay);
    float strength = 1.0 - .90 * smoothstep(0.0, 13.0, MaterialTimeline.z) * (1.0 - phase);
    float network = mix(MaterialTimeline.x, MaterialTimeline.y, phase);
    float faceLight = sqrt(light * mix(.76, 1.0, faceTone));
    vec3 display = vec3(0.0);
    int product = int(role);
    int plate = product;
    if (grade < 1.5) {
        if (product == 22) plate = 0;
        else if (product == 23) plate = 11;
        else if (product == 24) plate = surfaceNormal.y > 0.0 ? 14 : 17;
    }
    if (LegacySurface != 0) {
        if (product == 8 || (product >= 12 && product <= 15) || product == 17) plate = 3;
        else if (product == 9 || product == 16) plate = 6;
        else if (product == 11) plate = 1;
        else if (product == 18) plate = 4;
    } else if (!fixedSurface) {
        if (product == 0) plate = 19;
        else if (product == 1) plate = 20;
        else if (product == 4) plate = 21;
    }
    if (WorldSurface != 2) {
        display = materialAt(uv, dx, dy, footprint, role, plate, grade) * faceLight * ColorModulator.rgb;
    }

    vec4 mask = vec4(0.0);
    float alpha = 1.0;
    float glint = 0.0;
    float hideOld = step(.01, abs(oldTier - tier)) * (1.0 - rebuilt);
    float along = dot(floor(localPosition * (68.0 * 16.0)) / 16.0, vec3(1.0, .75, 1.0));
    vec2 ring = vec2(0.0);
    if (fixedSurface) {
        if (WorldSurface == 2 && quality < .5) discard;
        vec2 ax = dFdx(aligned), ay = dFdy(aligned);
        float maskFootprint = max(abs(ax.x) + abs(ay.x), abs(ax.y) + abs(ay.y));
        float fade = 1.0 - smoothstep(.16, .52, maskFootprint);
        if (WorldSurface == 2 && fade <= 0.0 && hideOld < .5) discard;
        if (reliefWall == 0 && ((product >= 3 && product <= 12 && (!stellar || grade < 1.5)) || product == 18)) {
            mask = stellarTile(Sampler0, MaterialSprites, ivec2(2 * product, int(grade) + 3), aligned, ax, ay);
            mask.a *= fade;
        }
        if (product == 4 && quality > 2.5 && MaterialMotion.z > .01) {
            int links = (fixture.y >> 5) & 15;
            int edge = pixel.x < 2 ? 2 : pixel.x > 13 ? 1 : 0;
            if (edge != 0 && (links & edge) == 0) mask.a *= .25;
        }
        if (product == 1 && grade < 1.5 && quality > 1.5) {
            glint = stellarPlateGlint(pixel, grade, MaterialMotion.y, along) * fade;
        }
    } else {
        bool horizontal = abs(surfaceNormal.y) > .5;
        bool rails = product == 4 || (product == 0 && abs(abs(localPosition.y) - .385 * RingSection.z) < .13 * RingSection.z);
        float section = horizontal ? abs(radial - RingSection.x) : abs(localPosition.y);
        float mid = horizontal ? (product == 4 ? .0 : .408 * RingSection.y)
                : (product == 4 ? .12 : .385) * RingSection.z;
        float across = (section - mid) * MetricScale;
        float trackFootprint = fwidth(across);
        if (rails && grade < 1.5) {
            float pixelTrack = abs((floor(across * 16.0) + .5) / 16.0);
            float track = mix(pixelTrack, abs(across), smoothstep(.015625, .0625, trackFootprint));
            float groove = stellarStroke(track, .081, trackFootprint);
            display = mix(display, display * .42, groove * .80);
            display += stellarAlloy(grade) * .12 * stellarStroke(abs(track - .070), .027, trackFootprint);
            mask = vec4(1.0, 1.0, 1.0, stellarStroke(track, .043, trackFootprint));
        } else if (product >= 3 && product <= 6 && footprint < .60 && quality > .5) {
            mask = stellarTile(Sampler0, MaterialSprites, ivec2(2 * plate, int(grade) + 3), uv, dx, dy);
            mask.a *= 1.0 - smoothstep(.14, .60, footprint);
        }
        if (product == 1 && grade < 1.5 && quality > 1.5) {
            glint = stellarPlateGlint(pixel, grade, MaterialMotion.y, angular * 87.0) * (1.0 - smoothstep(.09, .33, footprint));
        }
        ring = vec2(angular, TAU * RingSection.x * MetricScale * 2.0);
        if (rails && grade < 1.5) pixel = ivec2(across < 0.0 ? 3 : 11, pixel.y);
    }
    float cut = 1.0;
    if (MaterialRing == 0 && product >= 3 && product <= 6 && MaterialSignal.w > 0.0) {
        int bay = int(mod(floor((angular - CollectorOffset) * 12.0 + .5), 12.0));
        cut = (int(MaterialSignal.w) & (1 << bay)) != 0 ? 0.0 : 1.0;
    }
    float emission = 0.0;
    if (quality > .5 && mask.a > .001) {
        emission = grade < 1.5 ? stellarSampleSignal(product, grade, pixel, mask.a, along, ring,
                MaterialMotion, MaterialOptions, MaterialSignal)
                : stellarNetwork(product, grade, pixel, mask, along, ring,
                MaterialMotion, MaterialOptions, MaterialSignal);
        emission *= strength * cut * MaterialOptions.x;
    }
    vec3 power = mix(stellarEnergy(fixedSurface ? mix(grade, network, .35) : network), vec3(1.0, .28, .13), MaterialOptions.y);
    if (WorldSurface == 2) {
        float oldPresent = hideOld * (1.0 - smoothstep(.38, 1.0, footprint));
        float scanPixel = rebuilding * (1.0 - step(2.0, abs(float(pixel.y) - ready * 15.0)));
        float glowed = emission + max(scanPixel * .17, mask.a * max(wave, rebuilding) * .32);
        alpha = clamp(oldPresent + glowed + glint, 0.0, 1.0);
        if (alpha < .02) discard;
        display = mix(stellarAlloy(grade) * 1.22, power, clamp(glowed / max(.001, alpha), 0.0, 1.0));
        if (oldPresent > .001) {
            display = mix(display, materialAt(aligned, dFdx(aligned), dFdy(aligned), footprint, role, plate, grade)
                    * faceLight, oldPresent);
        }
    } else if (quality > .5) {
        display += stellarAlloy(grade) * glint;
        float scanPixel = rebuilding * (1.0 - step(2.0, abs(float(pixel.y) - ready * 15.0)));
        display = mix(display, power, min(.62, emission + max(scanPixel * .17, mask.a * wave * .31)));
    }
    if (WorldSurface != 0) {
        float fog = smoothstep(FogStart, max(FogEnd, FogStart + .01), cameraDistance) * FogColor.a;
        display = stellarReceiver(display, localPosition, normalize(surfaceNormal), localView, float(product == 6));
        fragColor = vec4(mix(display, FogColor.rgb, fog), alpha);
        return;
    }
    float edge = pow(rim, 3.0);
    if (MaterialSweep < 1.0) {
        vec3 grid = localPosition * 68.0;
        vec3 distanceToEdge = abs(fract(grid + .5) - .5);
        vec3 footprint = max(fwidth(grid), vec3(.001));
        vec3 lines = (1.0 - smoothstep(vec3(.03), clamp(footprint, vec3(.035), vec3(.48)), distanceToEdge))
                * (1.0 - smoothstep(vec3(.35), vec3(1.10), footprint));
        float gridLine = max(min(lines.x, lines.y), max(min(lines.x, lines.z), min(lines.y, lines.z)));
        float front = MaterialSweep * 1.23;
        float solid = smoothstep(.02, .22, front - azimuth);
        float pulse = (1.0 - smoothstep(.015, .08, abs(front - azimuth))) * smoothstep(0.0, .08, MaterialSweep);
        vec3 survey = vec3(.025, .082, .137) + (max(.68 * gridLine, edge) + .16 * key) * vec3(.19, .45, .57);
        display = mix(survey, display, solid);
        display = mix(display, vec3(.42, .78, .97), .60 * pulse);
    }
    float luminance = dot(display, vec3(.2126, .7152, .0722));
    display = mix(display, luminance * vec3(.62, .89, 1.12) + vec3(.09, .20, .27) * edge, Engineering * .72);
    if (SelectionSweep < 1.0) {
        float separation = abs(fract(azimuth - SelectionSweep + .5) - .5);
        float pulse = (1.0 - smoothstep(.016, .10, separation)) * sin(SelectionSweep * 3.14159265);
        display = mix(display, vec3(.60, .90, 1.0), pulse * (.23 + .19 * edge));
    }
    display = stellarReceiver(display, localPosition, normalize(surfaceNormal), localView, float(product == 6));
    if (RingSweep < 1.0) {
        float front = RingSweep * 1.30;
        float arrived = 1.0 - smoothstep(front - .055, front + .025, azimuth);
        float pulse = 1.0 - smoothstep(.015, .09, abs(front - azimuth));
        float alpha = arrived * smoothstep(0.0, .18, RingSweep);
        if (alpha < .005) discard;
        display = mix(display, vec3(.36, .83, .96), pulse * .62);
        fragColor = vec4(display * alpha, alpha);
    } else {
        float coverage = 1.0 - StructureTransparency * mix(.75, .28, edge);
        fragColor = vec4(display * coverage, coverage);
    }
}
