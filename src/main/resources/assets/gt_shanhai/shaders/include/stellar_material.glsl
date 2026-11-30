const float TAU = 6.28318530718;

vec3 stellarEnergy(float tier) {
    tier = clamp(tier, 1.0, 4.0);
    if (tier < 2.0) return mix(vec3(.48, .73, .78), vec3(.87, .63, .35), tier - 1.0);
    if (tier < 3.0) return mix(vec3(.87, .63, .35), vec3(.59, .64, .86), tier - 2.0);
    return mix(vec3(.59, .64, .86), vec3(.89, .84, .70), tier - 3.0);
}

vec2 stellarAtlasCorner(sampler2D addresses, ivec2 address) {
    vec4 pixel = round(texelFetch(addresses, address, 0) * 255.0);
    return (pixel.xz + 256.0 * pixel.yw) / 65535.0;
}

vec4 stellarTile(sampler2D atlas, sampler2D addresses, ivec2 address, vec2 uv, vec2 dx, vec2 dy) {
    vec2 lo = stellarAtlasCorner(addresses, address);
    vec2 hi = stellarAtlasCorner(addresses, address + ivec2(1, 0));
    vec2 extent = hi - lo;
    if (min(extent.x, extent.y) <= 0.0) return vec4(0.0);
    // Keep mip and anisotropic taps within the sprite at a repeating panel boundary.
    vec2 guard = clamp((abs(dx) + abs(dy)) * .5 + 1.0 / 32.0, vec2(1.0 / 32.0), vec2(.5));
    return textureGrad(atlas, lo + clamp(uv, guard, 1.0 - guard) * extent, dx * extent, dy * extent);
}

vec3 stellarAlloy(float tier) {
    if (tier < 2.0) return mix(vec3(.32, .37, .39), vec3(.34, .43, .48), tier - 1.0);
    if (tier < 3.0) return mix(vec3(.34, .43, .48), vec3(.26, .23, .34), tier - 2.0);
    return mix(vec3(.26, .23, .34), vec3(.48, .54, .50), tier - 3.0);
}

vec3 stellarDistanceColor(float tier, int role) {
    if (tier < 1.5) return stellarAlloy(tier) * (role >= 3 && role <= 5 ? .78 : 1.0);
    if (role == 2) {
        if (tier < 2.5) return vec3(.52, .56, .61);
        if (tier < 3.5) return vec3(.43, .40, .53);
        return vec3(.54, .58, .64);
    }
    vec3 frame = tier < 2.5 ? vec3(.20, .21, .30) : tier < 3.5 ? vec3(.19, .17, .26) : vec3(.19, .23, .30);
    return frame * (role >= 3 && role <= 5 ? .82 : 1.0);
}

float stellarRingDelay(float turns, float origin, int ring) {
    return 26.0 + 48.0 * abs(fract(turns - origin + .5) - .5) + float(ring) * 3.0;
}

float stellarStroke(float distanceToLine, float width, float footprint) {
    float edge = max(footprint * .65, .001);
    return (1.0 - smoothstep(max(0.0, width - edge), width + edge, distanceToLine))
            * (1.0 - smoothstep(.21, .65, footprint));
}

float stellarBranches(vec2 face, int mask, float fp) {
    float line = 0.0;
    if ((mask & 1) != 0) line = max(line, stellarStroke(length(vec2(min(face.x, 0.0), face.y)), .019, fp));
    if ((mask & 2) != 0) line = max(line, stellarStroke(length(vec2(max(face.x, 0.0), face.y)), .019, fp));
    if ((mask & 4) != 0) line = max(line, stellarStroke(length(vec2(face.x, min(face.y, 0.0))), .019, fp));
    if ((mask & 8) != 0) line = max(line, stellarStroke(length(vec2(face.x, max(face.y, 0.0))), .019, fp));
    return line;
}
