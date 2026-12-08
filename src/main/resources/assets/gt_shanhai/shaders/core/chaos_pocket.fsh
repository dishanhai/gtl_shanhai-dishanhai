#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D SceneColor;
uniform sampler2D PocketColor;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform vec4 ClipRect;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform float PocketRadius;
uniform float Seed;
uniform int HasSceneDepth;
uniform int PocketMode;
uniform int PocketBloom;
uniform int ExtractorMask;
uniform vec4 FieldOptics; // Time, confinement, extraction, local refraction.
uniform vec4 PocketLens; // Pixel center, projected radius, strength of a compact gravity well.
uniform vec3 PocketQuality; // Finite background, surface scattering, lens sampling.
out vec4 fragColor;

float hashCell(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float spaceNoise(vec3 p) {
    vec3 cell = floor(p), t = fract(p);
    t = t * t * (3.0 - 2.0 * t);
    vec4 lower = vec4(hashCell(cell), hashCell(cell + vec3(1, 0, 0)),
                      hashCell(cell + vec3(0, 1, 0)), hashCell(cell + vec3(1, 1, 0)));
    vec4 upper = vec4(hashCell(cell + vec3(0, 0, 1)), hashCell(cell + vec3(1, 0, 1)),
                      hashCell(cell + vec3(0, 1, 1)), hashCell(cell + vec3(1, 1, 1)));
    vec4 n = mix(lower, upper, t.z);
    return mix(mix(n.x, n.y, t.x), mix(n.z, n.w, t.x), t.y);
}

vec3 deepSpace(vec3 back, vec3 ray) {
    vec3 seedOffset = Seed * vec3(19.3, 37.7, 51.1);
    float floorVariation = spaceNoise(ray * 2.1 + seedOffset);
    vec3 floorLight = vec3(.0007, .0011, .0023)
                    + smoothstep(.23, .76, floorVariation) * vec3(.0007, .0012, .0021);

    // Sample the far intersections with two shells concentric with the pocket.
    // Their different distances give different parallax from the same local ray.
    vec3 unitBack = back / PocketRadius;
    vec3 closest = unitBack - ray * dot(unitBack, ray);
    float impactSquared = dot(closest, closest);
    vec3 farPoint = closest + ray * sqrt(6.4 * 6.4 - impactSquared);
    vec3 nearPoint = closest + ray * sqrt(2.35 * 2.35 - impactSquared);
    float haze = smoothstep(.36, .81, spaceNoise(farPoint * .57 + seedOffset + vec3(19, -11, 7)));
    vec3 distant = floorLight + haze * vec3(.0039, .0045, .0079);

    vec3 nearField = nearPoint * 2.2;
    float density = spaceNoise(nearField + seedOffset + vec3(-5, 9, 13));
    float detail = .5;
    if (PocketQuality.x > .45) {
        detail = mix(.5, spaceNoise(nearField * 2.35 + seedOffset + vec3(8, 17, -9)),
                     smoothstep(.45, .93, PocketQuality.x));
    }
    float ridge = 1.0 - smoothstep(.04, .19, abs(mix(density, detail, .22) - .56));
    float filaments = ridge * smoothstep(.35, .72, detail);
    float veil = smoothstep(.59, .86, density);
    return distant * (1.0 - .25 * veil) + filaments * vec3(.0033, .0040, .0055) * PocketQuality.x;
}

vec3 localExposure(vec3 light) {
    light = max(light, vec3(0));
    float peak = max(light.r, max(light.g, light.b));
    // Preserve channel ratios in linear light. The softer highlight shoulder leaves
    // a visible difference between resolved cores, overlapping clouds and jets.
    const float knee = .42;
    float base = 1.0 - exp(-1.52 * min(peak, knee));
    float highlight = max(0.0, peak - knee);
    float compressed = base + .52 * highlight / (.65 + highlight);
    return light * (compressed / max(peak, .000001));
}

vec3 pocketAirlight(vec3 back, vec3 ray, float distanceInPocket) {
    vec3 normal = back / PocketRadius;
    float incidence = abs(dot(normal, ray));
    float grazing = 1.0 - smoothstep(.09, .75, incidence);
    float path = smoothstep(.025, 2.85, distanceInPocket);
    float structure = .72 + .28 * dot(normal, vec3(.32, .48, -.20));
    // Integrate a faint scattering layer at the tangent. Both sides of the portal
    // see the same geometry and the short path goes dark at the tangent itself.
    return path * structure * grazing * grazing * vec3(.014, .021, .034) * PocketQuality.y;
}

float domainCoverage(float chord, vec3 back, float distanceInPocket) {
    // The integrated density of (1 - |p/R|^2)^2 from the visible entry to the far intersection.
    float halfChord = sqrt(chord);
    float path = min(2.0 * halfChord, distanceInPocket / PocketRadius);
    float column = path * path * path * ((4.0 / 3.0) * chord - halfChord * path + .2 * path * path);
    vec3 n = back / PocketRadius;
    float phase = 6.2831853 * Seed;
    float shear = sin(dot(n, vec3(10.3, -4.7, 6.1)) + .75 * sin(dot(n, vec3(-4.0, 8.2, 5.3)) - phase));
    float density = 22.0 * (1.0 + .20 * shear);
    return 1.0 - exp(-density * column);
}

vec3 localGlow(ivec2 p) {
    ivec2 lo = ivec2((ClipRect.xy * .5 + .5) * Viewport + .5);
    ivec2 hi = ivec2((ClipRect.zw * .5 + .5) * Viewport + .5) - 1;
    vec3 light = texelFetch(PocketColor, clamp(p, lo, hi), 0).rgb;
    float peak = max(light.r, max(light.g, light.b));
    return light * smoothstep(.46, 1.28, peak);
}

vec2 hostDeflection(vec2 pixel, vec2 chordGradient, float chord, vec2 surfaces, vec3 nearHit) {
    float slope = length(chordGradient);
    float edgePixels = chord / max(.000001, slope);
    float band = smoothstep(0.0, .45, edgePixels) * (1.0 - smoothstep(1.15, 3.0, edgePixels));
    if (band <= 0.0 || surfaces.x <= 0.0) return vec2(0.0);

    vec2 inCopy = pixel - CopyRect.xy;
    vec2 room = min(inCopy, CopyRect.zw - inCopy);
    float capture = smoothstep(.5, 3.0, min(room.x, room.y));
    capture *= smoothstep(5.0, 12.0, min(CopyRect.z, CopyRect.w));
    float through = smoothstep(0.0, 1.15, min(surfaces.x, surfaces.y - surfaces.x));
    float phase = 6.2831853 * fract(FieldOptics.x * (3460.0 / 18000.0));
    vec3 normal = nearHit / PocketRadius;
    float wave = .5 + .5 * cos(dot(normal, vec3(8.1, 4.9, -6.7)) - phase);
    float signal = mix(.80, 1.0, clamp(FieldOptics.z, 0.0, 1.0) * wave);
    float strength = 2.0 * signal * clamp(FieldOptics.y * FieldOptics.w, 0.0, 1.0);
    return -chordGradient * (strength * band * capture * through / max(.000001, slope));
}

bool tapBehindDomain(vec2 pixel, float depth, float centerBackDepth) {
    if (depth < centerBackDepth) return false;
    if (depth >= 1.0) return true;
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec3 start = pocketUnproject(ClipToLocal, ndc, -1.0);
    vec3 ray = normalize(pocketUnproject(ClipToLocal, ndc, .5) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, PocketRadius, chord);
    if (chord <= 0.0 || surfaces.y <= 0.0) return true;
    return depth >= pocketDepth(LocalToClip, start + ray * surfaces.y);
}

vec3 depthCheckedHost(vec2 pixel, vec2 shift, float backDepth, vec3 host) {
    // The pocket snapshot is native resolution. A color tap and its depth refer to the same texel.
    vec2 shifted = pixel + shift - CopyRect.xy - .5;
    ivec2 base = ivec2(floor(shifted));
    vec2 fraction = fract(shifted);
    ivec2 size = ivec2(CopyRect.zw);
    if (PocketQuality.z < .67) {
        ivec2 tap = base + ivec2(step(vec2(.5), fraction));
        if (any(lessThan(tap, ivec2(0))) || any(greaterThanEqual(tap, size))) return host;
        float depth = texelFetch(SceneDepth, tap, 0).r;
        if (!tapBehindDomain(CopyRect.xy + vec2(tap) + .5, depth, backDepth)) return host;
        vec2 weights = 1.0 - abs(shifted - vec2(tap));
        return host + weights.x * weights.y * (texelFetch(SceneColor, tap, 0).rgb - host);
    }
    vec3 color = host;
    for (int i = 0; i < 4; ++i) {
        ivec2 corner = ivec2(i & 1, i >> 1);
        ivec2 tap = base + corner;
        vec2 weights = mix(1.0 - fraction, fraction, vec2(corner));
        float weight = weights.x * weights.y;
        if (weight <= 0.0 || any(lessThan(tap, ivec2(0))) || any(greaterThanEqual(tap, size))) continue;
        float depth = texelFetch(SceneDepth, tap, 0).r;
        if (tapBehindDomain(CopyRect.xy + vec2(tap) + .5, depth, backDepth)) {
            color += weight * (texelFetch(SceneColor, tap, 0).rgb - host);
        }
    }
    return color;
}

vec3 lensedLight(vec2 pixel, float backDepth, vec3 original) {
    vec2 offset = pixel - PocketLens.xy;
    float q = length(offset) / PocketLens.z;
    if (q >= 2.6 || q <= .27) return original;
    float collar = smoothstep(.27, .58, q) * (1.0 - smoothstep(1.28, 2.6, q));
    float deflection = min(2.75, .46 * PocketLens.z * PocketLens.w / max(q * q, .25));
    vec2 source = pixel - normalize(offset) * (deflection * collar);
    vec2 lo = (ClipRect.xy * .5 + .5) * Viewport;
    vec2 hi = (ClipRect.zw * .5 + .5) * Viewport;
    if (any(lessThan(source, lo + 1.0)) || any(greaterThanEqual(source, hi - 1.0))) return original;
    if (PocketQuality.z < .67) {
        ivec2 tap = ivec2(floor(source));
        vec2 center = vec2(tap) + .5;
        if (HasSceneDepth != 0) {
            vec2 uv = pocketCopyUv(center, CopyRect, CopyUv, textureSize(SceneDepth, 0));
            if (!tapBehindDomain(center, texture(SceneDepth, uv).r, backDepth)) return original;
        }
        return mix(original, texelFetch(PocketColor, tap, 0).rgb, collar * (.46 + .30 * PocketLens.w));
    }
    if (HasSceneDepth != 0) {
        vec2 sourceUv = pocketCopyUv(source, CopyRect, CopyUv, textureSize(SceneDepth, 0));
        if (!tapBehindDomain(source, texture(SceneDepth, sourceUv).r, backDepth)) return original;
    }
    vec2 samplePixel = source - .5;
    ivec2 cell = ivec2(floor(samplePixel));
    vec2 blend = fract(samplePixel);
    vec3 top = mix(texelFetch(PocketColor, cell, 0).rgb, texelFetch(PocketColor, cell + ivec2(1, 0), 0).rgb, blend.x);
    vec3 bottom = mix(texelFetch(PocketColor, cell + ivec2(0, 1), 0).rgb,
                      texelFetch(PocketColor, cell + ivec2(1, 1), 0).rgb, blend.x);
    return mix(original, mix(top, bottom, blend.y), collar * (.46 + .30 * PocketLens.w));
}

vec3 portCompression(vec2 pixel, vec3 surface, float backDepth, vec3 original) {
    vec3 n = surface / PocketRadius;
    vec3 a = abs(n);
    int axis = a.x > max(a.y, a.z) ? 0 : a.y > a.z ? 1 : 2;
    if (a[axis] < .995 || ((ExtractorMask >> (axis * 2 + int(n[axis] > 0.0))) & 1) == 0) return original;
    vec3 center = vec3(0.0);
    center[axis] = sign(n[axis]) * PocketRadius;
    vec4 p = LocalToClip * vec4(center, 1.0);
    if (p.w <= 0.0) return original;
    vec2 delta = (p.xy / p.w * .5 + .5) * Viewport - pixel;
    float radius = length(surface - center);
    float envelope = smoothstep(.035, .27, radius) * (1.0 - smoothstep(.64, 1.8, radius));
    float pulse = .78 + .22 * cos(6.2831853 * fract(FieldOptics.x * .20) - radius * 5.0);
    vec2 donor = pixel + delta / max(length(delta), .01) * (1.9 * FieldOptics.z * envelope * pulse);
    vec2 texel = floor(donor) + .5;
    vec2 lo = (ClipRect.xy * .5 + .5) * Viewport;
    vec2 hi = (ClipRect.zw * .5 + .5) * Viewport;
    if (any(lessThan(texel, lo)) || any(greaterThanEqual(texel, hi))) return original;
    if (HasSceneDepth != 0) {
        vec2 uv = pocketCopyUv(texel, CopyRect, CopyUv, textureSize(SceneDepth, 0));
        if (!tapBehindDomain(texel, texture(SceneDepth, uv).r, backDepth)) return original;
    }
    return mix(original, texelFetch(PocketColor, ivec2(texel), 0).rgb, .55 * envelope);
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec3 start = pocketUnproject(ClipToLocal, ndc, -1.0);
    vec3 ray = normalize(pocketUnproject(ClipToLocal, ndc, .5) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, PocketRadius, chord);
    float footprint = max(.00005, fwidth(chord));
    bool refracts = PocketMode == 1 && HasSceneDepth != 0 && FieldOptics.y > 0.0 && FieldOptics.w > 0.0;
    vec2 chordGradient = vec2(0.0);
    if (refracts) chordGradient = vec2(dFdx(chord), dFdy(chord));
    float entry = max(0.0, surfaces.x);
    if (chord <= 0.0 || surfaces.y <= entry) discard;

    vec3 back = start + ray * surfaces.y;
    vec3 front = start + ray * entry;
    float frontDepth = pocketDepth(LocalToClip, front);
    float backDepth = pocketDepth(LocalToClip, back);
    if (PocketMode != 0 && HasSceneDepth == 0 && pocketDepthHole(SceneDepth, pixel, CopyRect, backDepth)) discard;
    float worldDepth = 1.0;
    vec2 uv = vec2(0.0);
    if (HasSceneDepth != 0) {
        uv = pocketCopyUv(pixel, CopyRect, CopyUv, textureSize(SceneDepth, 0));
        worldDepth = texture(SceneDepth, uv).r;
        if (worldDepth <= frontDepth) discard;
    }
    bool occludedInside = worldDepth < backDepth;
    float lengthInSpace = surfaces.y - entry;
    float coverage = smoothstep(0.0, footprint, chord) * domainCoverage(chord, back, lengthInSpace);
    // The background and final resolve each apply one factor so the combined background opacity follows the column.
    float veil = sqrt(coverage);
    float opacity = occludedInside ? 0.0 : veil;
    if (PocketMode == 0) {
        if (opacity <= 0.0) discard;
        fragColor = vec4((deepSpace(back, ray) + pocketAirlight(back, ray, lengthInSpace)) * opacity, opacity);
        return;
    }

    vec4 field = PocketMode == 1 ? texelFetch(PocketColor, ivec2(pixel), 0)
                                : vec4((deepSpace(back, ray) + pocketAirlight(back, ray, lengthInSpace)) * opacity, opacity);
    if (PocketMode == 1 && PocketLens.w > 0.0 && !occludedInside && coverage > .98) {
        field.rgb = lensedLight(pixel, backDepth, field.rgb);
    }
    if (PocketMode == 1 && ExtractorMask != 0 && FieldOptics.z > .01 && !occludedInside && coverage > .98)
        field.rgb = portCompression(pixel, surfaces.x > 0.0 ? front : back, backDepth, field.rgb);
    if (PocketBloom != 0 && !occludedInside) {
        ivec2 p = ivec2(pixel);
        vec3 glow = localGlow(p + ivec2(3, 0)) + localGlow(p - ivec2(3, 0))
                  + localGlow(p + ivec2(0, 3)) + localGlow(p - ivec2(0, 3));
        field.rgb += glow * (.043 * coverage);
    }
    field.rgb *= veil;
    vec3 radiance = localExposure(field.rgb);
    float alpha = clamp(field.a * veil, 0.0, 1.0);
    // A completed ray establishes a back surface for later world translucency.
    // An opaque object within the sphere keeps its original world depth.
    gl_FragDepth = occludedInside || coverage < .7 ? worldDepth : backDepth;
    if (HasSceneDepth != 0) {
        vec3 host = texture(SceneColor, uv).rgb;
        if (refracts && !occludedInside && alpha < .999) {
            vec2 shift = hostDeflection(pixel, chordGradient, chord, surfaces, front);
            if (dot(shift, shift) > .000001) host = depthCheckedHost(pixel, shift, backDepth, host);
        }
        fragColor = vec4(chaosDisplay(radiance + chaosLinear(host) * (1.0 - alpha)), 1.0);
    } else {
        // The hardware tests the back intersection against the active scene.
        // On a partially obstructed ray the proxy yields to the opaque object.
        gl_FragDepth = backDepth;
        float displayAlpha = max(alpha, clamp(max(radiance.r, max(radiance.g, radiance.b)), 0.0, 1.0));
        fragColor = vec4(chaosDisplay(radiance / max(.001, displayAlpha)) * displayAlpha, displayAlpha);
    }
}
