// Analytic intensity proxy for a rotating, transmitting bounce with a luminous far disk.
// Bi & Cao, EPJC 86:1422 (2026), figs. 4, 5, 7, 14. Not an observed image or a GRRT solve.
// Jets, advected gas, temperature palettes and burst fronts are the machine's own emission.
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

vec4 guixuWhiteEmission(vec2 p, vec2 axis, float cosInclination, float pixel, float quality) {
    float r = length(p);
    if (r >= 4.0 || uWhiteHole.z <= 0.0) return vec4(0.0);
    vec2 q = vec2(dot(p, vec2(axis.y, -axis.x)), dot(p, axis));
    float ci = clamp(cosInclination, -1.0, 1.0);
    float si = sqrt(max(0.0, 1.0 - ci * ci));
    float a = uKerrParameters.x * si;
    float px = clamp(pixel, .0001, 1.0);
    float seed = uWhiteHole.w * (6.2831853 / 65536.0);
    float t = uWhiteTime.x * (.38 + 1.64 * uWhiteHole.y);
    float detail = quality * (1.0 - smoothstep(.025, .11, px));
    float density = uWhiteStyle.x;
    float thickness = uWhiteStyle.y;
    float height = sqrt(ci * ci + (.095 * thickness) * (.095 * thickness) * si * si);
    float observer = sqrt((1.0 + uWhiteObserverBeta) / (1.0 - uWhiteObserverBeta));
    float temp = clamp(uDiskPhysics.z / 9400.0, .2, 7.0);
    float spectrum = uWhiteStyle.z;
    vec3 tint = gxWhitePalette(spectrum, clamp(9400.0 * temp * observer, 1100.0, 120000.0));
    vec3 pearl = mix(vec3(1.0, .82, .62), tint, spectrum >= 3.5 ? 1.0 : .13);
    vec3 gold = mix(vec3(1.0, .36, .078), pearl, spectrum >= 3.5 ? 1.0 : .12);
    vec3 light = vec3(0.0);
    float cover = 0.0;

    if (r < 1.6 + px) {
        // Solve |q + c(1 - s) ex| = s once for an entire family of nested, displaced
        // images. The prograde separation contracts by (1-|c|); pole-on it is isotropic.
        float c = .59 * a;
        vec2 x = vec2(q.x * (1.0 + .061 * a * a) - .135 * a + c, q.y);
        float k = 1.0 - c * c;
        float l = sqrt(x.x * x.x + k * x.y * x.y);
        float s = (l - c * x.x) / k;
        float side = -x.x * inversesqrt(.012 + l * l);
        float approach = a * side;
        float footprint = px * (1.0 + c * side) / k;
        float beaming = 1.0 + approach * .86;
        float edge = 1.0 - smoothstep(1.0 - footprint, 1.0 + footprint, s);
        float front = 1.0 - exp2(-.09 * density * thickness / max(height, .16));
        float veil = front * mix(1.0, gxWhiteBand(q.y + .18 * ci, .23 * thickness, px), si);
        // Thin images get closer to the critical curve at higher order. Only
        // smooth emissivity moves so the critical curve stays put while the gas flows.
        float phase = 10.3 * s - 1.22 * t + seed;
        float streaks = sin(phase + 3.2 * a * side + 2.6 * si * x.y);
        float arc = sin(4.7 * x.y + approach * 5.9 + 2.4 * s - t * .39 + seed);
        float knot = .5;
        float shear = 1.0;
        float fluid = detail * si * smoothstep(.13, .35, s) * (1.0 - smoothstep(.011, .065, footprint));
        if (fluid > .0) {
            vec2 thread = vec2(phase, (x.y - .36 * approach) * 5.7 + streaks);
            knot = mix(.5, gxWhiteKnots(thread + 1.84 * arc), fluid);
            shear += 1.09 * (knot - .5) + .14 * fluid * sin(6.0 * phase + 3.1 * arc + 5.6 * knot);
        }
        float pedestal = .66 + .34 * smoothstep(.0, .37, s);
        float broad = gxWhiteBand(s - .53, .19, footprint);
        float bands = 1.03 * gxWhiteBand(s - .39, .045, footprint)
                    + .81 * gxWhiteBand(s - .719, .024, footprint)
                    + .74 * gxWhiteBand(s - .891, .012, footprint);
        if (detail > .0) bands += .61 * detail * gxWhiteBand(s - .961, .005, footprint);
        float contrast = (1.0 - smoothstep(1.0, 3.5, density * thickness) * .73)
                       * mix(.35, 1.0, smoothstep(.0, .4, abs(uKerrParameters.x)));
        float flow = (.81 + .19 * streaks) * shear;
        float core = mix(pedestal * .82, .104 * pedestal + .63 * broad * flow, contrast);
        float rim = gxWhiteBand(s - 1.0, .009, footprint) + .16 * gxWhiteBand(s - 1.0, .072, footprint);
        float body = (core * beaming * beaming + .44 * gxWhiteBand(s - .14, .17, footprint)) * edge;
        float hot = bands * contrast * flow * beaming * (1.0 + si * (.60 * arc + .35 * streaks));
        vec3 diskColor = mix(tint, pearl, clamp(.18 + .69 * approach + .24 * streaks + .58 * (knot - .5), .0, .91));
        vec3 arcColor = mix(pearl, gold, clamp(.22 - .76 * a * side, .0, 1.0));
        light = 2.25 * diskColor * body + 2.85 * arcColor * hot + tint * rim * beaming;
        light += .26 * pearl * edge * (1.0 - smoothstep(.28, .49, s)) * (.78 + .22 * streaks);
        light += .10 * tint * gxWhiteBand(s - 1.0, .16, footprint) * beaming;
        light *= (1.0 - veil) * uWhiteStyle.w * (1.0 - smoothstep(1.38 + px, 1.6 + px, r));
        cover = edge * clamp(1.65 * uWhiteStyle.w, 0.0, 1.0);
    }

    // Project the foreground equatorial gas independently of the nested images.
    vec2 equator = vec2(q.x, q.y / height);
    float d = length(equator);
    if (d < 3.82 && density > 0.0) {
        float nearSide = smoothstep(-.25, .25, -equator.y * ci * si);
        float fade = smoothstep(.60, 1.08, d) * (1.0 - smoothstep(1.55, 3.82, d));
        float stepSize = px * length(vec2(equator.x, equator.y / height)) / max(d, .05);
        float advect = d * 6.9 - 1.68 * t + seed;
        float winding = uKerrParameters.w * equator.x / max(d, .06);
        float warp = si * (2.85 * winding + 1.96 * equator.y);
        float wave = sin(advect + warp);
        float filaments = .67 + .25 * wave * (1.0 - smoothstep(.12, .38, stepSize));
        float clarity = detail * (1.0 - smoothstep(.018, .094, stepSize));
        float smoke = .5;
        if (clarity > .0) {
            float offset = warp * 1.81 - .23 * t;
            smoke = mix(.5, gxWhiteKnots(vec2(advect + 1.24 * wave, offset)), clarity);
            float strands = gxWhiteKnots(vec2(3.8 * advect + wave * 2.0 + 1.32 * smoke, 2.1 * offset + wave));
            filaments += .62 * (smoke - .5) + .63 * clarity * (strands - .5);
        }
        float profile = gxWhiteBand(d - 1.11, .155, stepSize) + .42 * gxWhiteBand(d - 1.68, .47, stepSize);
        if (clarity > .0) profile += clarity * .57 * gxWhiteBand(d - 1.30 - .061 * wave, .031, stepSize);
        float disk = .24 * density * fade * profile * max(filaments, .025) * (1.0 - .65 * si * winding);
        disk *= 1.0 - cover * (1.0 - nearSide * .59);
        vec3 gas = mix(tint, gold, .68 * smoothstep(.48, .97, smoke) * si);
        light += mix(gas, pearl, .31 * profile) * disk;
        cover += (1.0 - cover) * min(.66, .64 * disk);
    }

    // This is not part of the lens prediction. The default host preset (1.25)
    // draws no steady jets; stronger user settings opt in. A burst can briefly
    // illuminate weaker ejections, but the original zero setting always wins.
    float jetMode = smoothstep(1.25, 2.0, uWhiteTime.z);
    bool burst = uWhiteTime.y >= 0.0 && uWhiteTime.y < 3.4 && uWhiteTime.w > .0;
    float flash = burst ? min(uWhiteTime.w, 1.0) * smoothstep(.0, .18, uWhiteTime.y)
                        * (1.0 - smoothstep(.42, 1.6, uWhiteTime.y)) : .0;
    float ejection = uWhiteTime.z * (.45 * jetMode + .22 * flash);
    if (ejection > .0 && si > .0 && abs(q.x) < .48) {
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
