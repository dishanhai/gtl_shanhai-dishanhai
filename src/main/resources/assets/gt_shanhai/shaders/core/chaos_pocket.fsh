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
out vec4 fragColor;

float hashCell(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787) + Seed);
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

vec3 deepSpace(vec3 ray) {
    // Extremely distant radiation is direction-locked. The V5 finite shells and
    // filament network are drawn in front of this floor and supply parallax.
    vec3 direction = ray + vec3(.21, .57, .13);
    float structure = .62 * spaceNoise(direction * 3.4) + .26 * spaceNoise(direction * 8.0)
                    + .12 * spaceNoise(direction * 18.0);
    float filaments = smoothstep(.45, .73, structure);
    float voids = smoothstep(.10, .55, structure);
    float band = exp(-4.0 * abs(dot(ray, vec3(.26, .87, -.42))));
    return vec3(.0014, .0020, .0050) + voids * vec3(.0015, .0025, .0060)
         + band * filaments * vec3(.005, .008, .016)
         + filaments * spaceNoise(direction * 5.7) * vec3(.004, .001, .004);
}

vec3 localExposure(vec3 light) {
    light = max(light, vec3(0));
    float peak = max(light.r, max(light.g, light.b));
    // A common shoulder preserves the warm cores and blue arms even when several
    // sources overlap. Emit display color only at the world composition boundary.
    return light * ((1.0 - exp(-1.55 * peak)) / max(peak, .000001));
}

vec3 localGlow(ivec2 p) {
    ivec2 lo = ivec2((ClipRect.xy * .5 + .5) * Viewport + .5);
    ivec2 hi = ivec2((ClipRect.zw * .5 + .5) * Viewport + .5) - 1;
    vec3 light = texelFetch(PocketColor, clamp(p, lo, hi), 0).rgb;
    float peak = max(light.r, max(light.g, light.b));
    return light * smoothstep(.38, 1.1, peak);
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec3 start = pocketUnproject(ClipToLocal, ndc, -1.0);
    vec3 ray = normalize(pocketUnproject(ClipToLocal, ndc, .5) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, PocketRadius, chord);
    float footprint = max(.00005, fwidth(chord));
    float entry = max(0.0, surfaces.x);
    if (chord <= 0.0 || surfaces.y <= entry) discard;

    vec3 back = start + ray * surfaces.y;
    vec3 front = start + ray * entry;
    float frontDepth = pocketDepth(LocalToClip, front);
    float backDepth = pocketDepth(LocalToClip, back);
    float worldDepth = 1.0;
    vec2 uv = vec2(0.0);
    if (HasSceneDepth != 0) {
        uv = pocketCopyUv(pixel, CopyRect, CopyUv, textureSize(SceneDepth, 0));
        worldDepth = texture(SceneDepth, uv).r;
        if (worldDepth <= frontDepth) discard;
    }
    bool occludedInside = worldDepth < backDepth;
    float lengthInSpace = surfaces.y - entry;
    float coverage = smoothstep(0.0, footprint, chord) * smoothstep(0.0, 1.65, lengthInSpace);
    float rim = exp(-chord / max(.0006, footprint));
    float opacity = occludedInside ? 0.0 : coverage * (1.0 - .065 * rim);
    if (PocketMode == 0) {
        if (opacity <= 0.0) discard;
        fragColor = vec4(deepSpace(ray) * opacity, opacity);
        return;
    }

    vec4 field = PocketMode == 1 ? texelFetch(PocketColor, ivec2(pixel), 0)
                                : vec4(deepSpace(ray) * opacity, opacity);
    if (PocketBloom != 0 && !occludedInside) {
        ivec2 p = ivec2(pixel);
        vec3 glow = localGlow(p + ivec2(3, 0)) + localGlow(p - ivec2(3, 0))
                  + localGlow(p + ivec2(0, 3)) + localGlow(p - ivec2(0, 3));
        field.rgb += glow * (.055 * coverage);
    }
    field.rgb *= smoothstep(0.0, footprint, chord);
    vec3 radiance = localExposure(field.rgb);
    float alpha = clamp(field.a, 0.0, 1.0);
    // A completed ray establishes a back surface for later world translucency.
    // An opaque object within the sphere keeps its original world depth.
    gl_FragDepth = occludedInside || coverage < .7 ? worldDepth : backDepth;
    if (HasSceneDepth != 0) {
        vec3 host = texture(SceneColor, uv).rgb;
        if (!occludedInside && rim > .02 && alpha < .999) {
            vec3 normal = normalize(surfaces.x > 0.0 ? front : back);
            vec2 offset = normal.xz * (2.2 * rim);
            vec2 bent = pocketCopyUv(pixel + offset, CopyRect, CopyUv, textureSize(SceneDepth, 0));
            if (texture(SceneDepth, bent).r >= backDepth) host = texture(SceneColor, bent).rgb;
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
