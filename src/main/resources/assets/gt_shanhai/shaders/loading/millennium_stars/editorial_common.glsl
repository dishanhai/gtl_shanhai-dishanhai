#define WORLD_SKY
uniform vec2 uResolution;
uniform float uInkPhase, uDensity;
uniform int uDetail;

// Paper stays in screen space, pigment moves in
// the coordinates of the brush. All phase multipliers close on the 120 s clock.
vec3 inkHash(vec2 cell) {
    vec3 p = fract(cell.xyx * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.xxy + p.yzz) * p.zyx);
}

float inkNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3. - 2. * f);
    return mix(mix(inkHash(i).x, inkHash(i + vec2(1,0)).x, f.x),
               mix(inkHash(i + vec2(0,1)).x, inkHash(i + 1.).x, f.x), f.y);
}

float nib(float d, float width, float aa) {
    return 1. - smoothstep(max(0., width - aa), width + aa, abs(d));
}

// Keep the brightest strokes away from the two rows of sponsor credits.
float inkVignette(vec2 st) {
    float header = smoothstep(.41,.54,st.x) * smoothstep(.76,.92,st.y);
    float footer = smoothstep(.61,.77,st.x) * (1. - smoothstep(.09,.24,st.y));
    return 1. - .54 * (header + footer);
}

// Each print supplies its own silhouette in units of the star radius.
float inkFlare(vec2 p, float aa);

vec3 inkStars(vec2 p, float spacing, float aa, bool large, vec3 cold, vec3 warm) {
    vec2 cell = p / spacing;
    vec3 r = inkHash(floor(cell));
    if (r.z < (large ? .49 : .32)) return vec3(0);
    vec2 a = (fract(cell) - .17 - .66 * r.xy) * spacing;
    a.x += a.y * (.25 - .50 * r.x);
    float twinkle = .78 + .22 * sin(21. * uInkPhase + 47. * r.y);
    float radius = (.00048 + .0013 * r.z * r.z) * (large ? 2.1 : 1.);
    float spot = nib(length(a), radius, aa);
    if (large) {
        float size = radius * twinkle;
        spot = max(spot, inkFlare(a / size, aa / size));
    }
    vec3 dye = mix(cold, warm, smoothstep(.2,.56,r.x));
    return dye * spot * twinkle * (.3 + .7 * r.z);
}

vec3 inkField(vec2 p, float spacing, float aa, vec3 cold, vec3 warm, float large, float dust) {
    vec3 stars = inkStars(p, spacing, aa, true, cold, warm) * large;
    stars += inkStars(p + 2., .034, aa, false, cold, warm) * .72;
    if (uDetail > 1) stars += inkStars(p + 7., .016, aa, false, cold, warm) * dust;
    return stars;
}

vec3 paintSky(vec2 st, vec2 p, float aa, float tooth, float wash);

vec3 worldSky(vec2 st) {
    if (uDetail == 0) return vec3(.042,.068,.154);
    vec2 p = st * vec2(uResolution.x / uResolution.y, 1.);
    float tooth = inkHash(floor(gl_FragCoord.xy)).x - .5;
    float wash = inkNoise(p * 6. + .14 * vec2(cos(2.*uInkPhase), sin(2.*uInkPhase)));
    vec3 sky = paintSky(st, p, 1. / uResolution.y, tooth, wash);
    return max(vec3(0.), sky * (.95 + .17 * tooth) + .027 * tooth);
}
