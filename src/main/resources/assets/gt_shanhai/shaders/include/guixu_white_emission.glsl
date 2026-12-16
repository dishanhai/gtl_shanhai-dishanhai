// Shadow and foreground gas are separate: Bi & Cao, EPJC 86:1422 (2026),
// figs. 4, 7, 8 and 14, assume a luminous far disk and a transmitting bounce.
// The intensity proxy does not solve geodesics or polarization. Colors, gas advection,
// ejection and time-dependent shells are the existing game's emission layer.
float gxWhiteBand(float d, float width, float px) {
    // Convolve small features with one pixel rather than casting additional rays.
    float sigma = sqrt(width * width + .22 * px * px);
    float x = d / sigma;
    return width / sigma * exp2(-x * x);
}

float gxWhiteFront(float r, float px, vec2 burst) {
    if (burst.x <= 0.0 || burst.y <= 0.0) return 0.0;
    float radius = uKerrParameters.y + 1.7 + 10.0 * burst.x;
    float strength = smoothstep(0.0, .20, burst.x) * (1.0 - smoothstep(26.0, 36.0, radius));
    // Keep the outer, dissipating part of the same five simulated fronts inside the draw tile.
    float over = max(0.0, radius * .19245 - 1.8);
    float at = min(1.8, radius * .19245) + over / (1.0 + .30 * over);
    return strength * min(burst.y, 4.0) * gxWhiteBand(r - at, .025 + .009 * at, px);
}

// Smooth, advected knots in the ejected gas. Four corners share one hash evaluation.
float gxWhiteKnots(vec2 p) {
    vec2 f = fract(p);
    f *= f * (3.0 - 2.0 * f);
    uvec2 cell = uvec2(ivec2(floor(p)));
    // Hash integer lattice corners, not a growing clock. Adjacent cells must share exact values.
    uvec4 h4 = cell.x * 0x9e3779b9u + cell.y * 0x85ebca77u
             + uvec4(0u, 0x9e3779b9u, 0x85ebca77u, 0x24234430u);
    h4 = (h4 ^ (h4 >> 16u)) * 0x7feb352du;
    h4 ^= h4 >> 15u;
    vec4 h = vec4(h4 >> 8u) * (1.0 / 16777216.0);
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

vec3 gxWhitePalette(float index, float temperature) {
    if (index < .5) return vec3(.16, .26, .90);
    if (index < 1.5) return vec3(.042, .19, 1.0);
    if (index < 2.5) return vec3(1.0, .41, .11);
    if (index < 3.5) return vec3(.53, .23, 1.0);
    if (index < 4.5) return vec3(1.0);
    // Three visible thermal bands, as in the original white-hole spectrum preset.
    vec3 v = vec3(1.0, 1.58, 2.35) / (exp(vec3(22100.0, 26650.0, 31950.0) / temperature) - 1.0);
    return v / max(v.r, max(v.g, v.b));
}

// Length of the observer-side segment of an interval centered at z.
float gxWhiteNear(float z, float halfLength) {
    return clamp(z + halfLength, 0.0, 2.0 * halfLength);
}

vec4 guixuWhiteEmission(vec2 p, vec2 axis, float cosInclination, float pixel, float quality) {
    float r = length(p);
    if (r >= 4.0 || uWhiteHole.z <= 0.0) return vec4(0.0);
    vec2 q = vec2(dot(p, vec2(axis.y, -axis.x)), dot(p, axis));
    float ci = clamp(cosInclination, -1.0, 1.0);
    float ci2 = ci * ci;
    float si2 = 1.0 - ci2;
    float si = sqrt(max(0.0, si2));
    float a = uKerrParameters.x * si;
    float px = clamp(pixel, .0001, 1.0);
    float seed = uWhiteHole.w * (6.2831853 / 65536.0);
    float t = uWhiteTime.x * (.38 + 1.64 * uWhiteHole.y);
    float detail = quality * (1.0 - smoothstep(.025, .11, px));
    float density = uWhiteStyle.x;
    float thickness = uWhiteStyle.y;
    float coreGain = uWhiteStyle.w;
    float jetMode = smoothstep(1.25, 2.0, uWhiteTime.z);
    bool burst = uWhiteTime.y >= 0.0 && uWhiteTime.y < 3.4 && uWhiteTime.w > .0;
    bool aperture = r < 1.41 + px && coreGain > 0.0;

    // Two homothetic oblate boundaries form one finite-thickness foreground
    // annulus. Integrate an analytic optical column along the sight line;
    // no iterative intersection, extra rays or texture lookups are needed.
    float h = .024 + .062 * thickness;
    float h2 = h * h;
    float proj2 = ci2 + h2 * si2;
    float invH = inversesqrt(proj2);
    vec2 equator = vec2(q.x, q.y * invH);
    float d2 = dot(equator, equator);
    const float inner = 1.09;
    const float outer = 2.78;
    bool foreground = d2 < outer * outer && density > 0.0;
    bool jets = uWhiteTime.z > 0.0 && (jetMode > 0.0 || burst) && si > .0 && abs(q.x) < .48;
    if (!(aperture || foreground || jets || burst)) return vec4(0.0);

    float observer = sqrt((1.0 + uWhiteObserverBeta) / (1.0 - uWhiteObserverBeta));
    float temp = clamp(uDiskPhysics.z / 9400.0, .2, 7.0);
    float spectrum = uWhiteStyle.z;
    vec3 tint = gxWhitePalette(spectrum, clamp(9400.0 * temp * observer, 1100.0, 120000.0));
    vec3 pearl = mix(vec3(1.0, .82, .62), tint, spectrum >= 3.5 ? 1.0 : .17);
    vec3 gold = mix(vec3(1.0, .40, .12), pearl, spectrum >= 3.5 ? 1.0 : .17);
    vec3 light = vec3(0.0);
    float cover = 0.0;

    if (aperture) {
        // |q + c(1-s) ex| = s. One analytic inverse yields all image orders.
        // Spin/tilt changes their spacing, not just their overall brightness.
        float c = .71 * a;
        float squash = 1.0 + .073 * a * a;
        vec2 x = vec2(q.x * squash - .118 * a + c, q.y);
        float k = 1.0 - c * c;
        float l2 = x.x * x.x + k * x.y * x.y;
        float l = sqrt(l2);
        float s = (l - c * x.x) / k;
        float safeInvL = inversesqrt(max(l2, .0016));
        float ex = x.x * safeInvL;
        float ey = x.y * safeInvL;
        // The derivative of the transfer coordinate broadens unresolved rings
        // most on the crowded side, avoiding shimmering there when moving away.
        vec2 grad = vec2((ex - c) * squash / k, ey);
        float footprint = px * clamp(length(grad), .50, 3.60);
        float edge = 1.0 - smoothstep(1.0 - footprint, 1.0 + footprint, s);
        if (edge > .0) {
            float approach = -a * ex;
            float flow = .91 + .09 * sin(11.8 * s - .72 * t + 2.3 * a * ey + seed);
            float moving = sin(8.6 * ey + 3.7 * ex + 2.1 * s - .57 * t + seed);
            float sector = 1.0 + abs(a) * (.17 * moving + .17 * (2.0 * ey * ey - .62));
            float relief = .0;
            float fine = detail * abs(a) * (1.0 - smoothstep(.019, .062, footprint));
            if (fine > .0) {
                relief = fine * (gxWhiteKnots(vec2(s * 15.0 - .91 * t, 7.8 * ey + 3.3 * ex + seed)) - .5);
            }
            float leader = smoothstep(.04, .70, approach);
            float trailer = smoothstep(.04, .70, -approach);
            float brighten = (1.0 + 1.06 * leader) * (1.0 - .53 * trailer);
            float order1 = gxWhiteBand(s - .363, .052 * sector, footprint);
            float order2 = gxWhiteBand(s - .697, .025 * (1.1 - .28 * leader), footprint);
            float order3 = gxWhiteBand(s - .882, .0125, footprint);
            float order4 = gxWhiteBand(s - .960, .0065, footprint);
            float separation = mix(.37, 1.0, smoothstep(.0, .36, abs(uKerrParameters.x)));
            // Diffuse far-side radiation is underneath the resolved orders.
            // A dark trough is not a black-hole shadow; the interior stays emissive.
            float pedestal = .16 + (.26 + .29 * leader) * gxWhiteBand(s - .49, .27, footprint);
            pedestal += .18 * gxWhiteBand(s - .17, .18, footprint);
            float light1 = separation * order1 * (1.08 + .47 * approach + .16 * abs(a) * moving);
            float light2 = separation * order2 * (.88 + .31 * approach);
            float light3 = separation * (order3 * (.65 + .31 * leader)
                                         + order4 * (.24 + .24 * leader + .20 * detail));
            vec3 diffuse = mix(tint, pearl, clamp(.13 + .25 * approach + .39 * relief, .06, .44));
            vec3 innerArc = mix(tint, pearl, clamp(.58 + .30 * approach + .97 * relief, .16, .96));
            innerArc = mix(innerArc, gold, leader * (.10 + .08 * moving));
            vec3 midArc = mix(tint, mix(pearl, gold, .26 + .41 * leader), .62 + .29 * leader);
            vec3 thinArc = mix(tint, pearl, .38 + .32 * leader);
            light = coreGain * edge * brighten * (
                  diffuse * pedestal * flow
                + 2.23 * sector * flow * (innerArc * light1 + midArc * light2 + thinArc * light3));
            cover = edge * clamp(1.65 * coreGain, 0.0, 1.0);
        }
    }

    if (foreground) {
        // Axis projection is valid on either side of the equator and exactly
        // edge-on. The x/y section at the eye is the *same* geometry on both paths.
        float d = sqrt(d2);
        float blur = min(.32, px * invH);
        vec2 span = vec2(outer * outer, inner * inner) - d2;
        vec2 halfChord = h * invH * sqrt(max(vec2(.0), span)) *
                         smoothstep(vec2(.0), (.025 + 2.0 * blur) * vec2(outer, inner), span);
        float z = -ci * si * (1.0 - h2) * q.y / proj2;
        float nearLen = max(0.0, gxWhiteNear(z, halfChord.x) - gxWhiteNear(z, halfChord.y));
        float farLen = max(0.0, 2.0 * (halfChord.x - halfChord.y) - nearLen);
        float lane = gxWhiteBand(d - 1.21, .44, blur);
        float radial = .25 + .86 * lane;
        float tau = .67 * density * radial;
        float transNear = exp2(-tau * nearLen);
        float transFar = exp2(-tau * farLen);

        // One representative point per column gives the two halves different
        // advection and apparent depth. Low detail keeps the same optical columns.
        vec2 zSample = vec2(max(0.0, z + halfChord.x), min(0.0, z - halfChord.x))
                     + .55 * vec2(-nearLen, farLen);
        vec2 diskY = ci * q.y - si * zSample;
        vec2 rho = sqrt(q.x * q.x + diskY * diskY);
        vec2 radialInv = 1.0 / max(vec2(.12), rho);
        vec2 winding = uKerrParameters.w * si * q.x * radialInv;
        vec2 sweep = 2.65 * winding + 3.14 * si * diskY * radialInv;
        vec2 phase = rho * 12.7 - 1.12 * t + sweep + seed;
        vec2 wave = sin(phase);
        vec2 smoke = vec2(.0);
        float fine = detail * (1.0 - smoothstep(.024, .090, blur));
        if (fine > .0) {
            vec2 wisps = sin(2.8 * phase + sweep * (1.5 + 1.6 * wave));
            smoke.x = gxWhiteKnots(vec2(rho.x * 12.4 - 1.81 * t + wisps.x, 5.1 * sweep.x + wave.x + seed)) - .5;
            smoke.y = gxWhiteKnots(vec2(rho.y * 12.4 - 1.81 * t + wisps.y, 5.1 * sweep.y + wave.y + seed)) - .5;
            smoke = fine * (smoke + .24 * wisps);
        }
        vec2 glow = (.24 + .22 * lane) * (1.0 - .44 * winding) *
                    (.74 + .24 * wave * (1.0 - smoothstep(.050, .19, blur)) + .55 * smoke);
        vec3 nearGas = mix(tint, pearl, .13 + .27 * lane + .09 * wave.x);
        vec3 farGas = mix(tint, pearl, .07 + .18 * lane + .09 * wave.y);
        nearGas = mix(nearGas, gold, .18 * max(0.0, -winding.x) * (.66 + .34 * wave.x));
        light = (light + (1.0 - cover) * (1.0 - transFar) * .73 * glow.y * farGas) * transNear
                + (1.0 - transNear) * glow.x * nearGas;
        cover = 1.0 - (1.0 - cover) * transFar * transNear;
    }

    // This is not part of the lens prediction. The default host preset (1.25)
    // draws no steady jets; stronger user settings opt in. A burst can briefly
    // illuminate weaker ejections, but the original zero setting always wins.
    float flash = burst ? min(uWhiteTime.w, 1.0) * smoothstep(.0, .18, uWhiteTime.y)
                        * (1.0 - smoothstep(.42, 1.6, uWhiteTime.y)) : .0;
    float ejection = uWhiteTime.z * (.45 * jetMode + .22 * flash);
    if (jets && ejection > .0) {
        float h = abs(q.y) / max(si, .08);
        float launch = smoothstep(.82, 1.1, h) * (1.0 - smoothstep(1.24, 2.38 + .64 * jetMode, h));
        float wave = sin(h * 11.0 - 4.65 * t + seed);
        float w = .016 + .041 * h + .012 * wave;
        float twist = .0;
        if (detail > .0) twist = detail * (.012 * sin(h * 6.75 - 1.87 * t + seed) + .008 * wave);
        float j = q.x - twist * si * sign(q.y);
        float spine = gxWhiteBand(j, .17 * w, px);
        float funnel = gxWhiteBand(abs(j) - w, .27 * w, px);
        float jet = .57 * spine + .09 * funnel + .072 * gxWhiteBand(q.x, 1.30 * w, px);
        jet *= launch * si * si * ejection * (.72 + .28 * wave);
        light += mix(tint, pearl, .73 * spine) * jet * (.76 + ci * sign(q.y) * .42) * (1.0 - cover);
    }
    if (burst) {
        // One projected expansion metric for all active shells. The hot limb
        // has finite, anisotropic brightness; a burst is not an opaque HUD circle.
        float mu = q.y / max(r, .08) * si;
        float curl = si * sin(4.3 * q.x + 2.7 * q.y + seed);
        float shellR = r * (1.0 + .084 * mu * mu + .013 * curl) - .059 * a * q.x;
        float fronts = gxWhiteFront(shellR, px, uWhiteTime.yw)
                     + gxWhiteFront(shellR, px, uWhiteExtraBursts0.xy) + gxWhiteFront(shellR, px, uWhiteExtraBursts0.zw)
                     + gxWhiteFront(shellR, px, uWhiteExtraBursts1.xy) + gxWhiteFront(shellR, px, uWhiteExtraBursts1.zw);
        float limb = .58 + .32 * curl + .10 * sin(12.1 * r - 3.2 * t + seed);
        light += mix(tint, pearl, .38) * fronts * (.47 + .53 * mu * mu) * limb * limb * .065;
    }
    float gain = uWhiteHole.z * sqrt(temp) * observer * observer * observer;
    return vec4(min(light * gain, vec3(64.0)), cover) * (1.0 - smoothstep(3.5, 4.0, r));
}
