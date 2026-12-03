// Stellar Corona System. These morphologies are project rendering categories.
uniform vec4 CoronaWeight0, CoronaWeight1, CoronaWeight2, CoronaWeight3;
// Inner/outer/density/falloff, optical/electrons/kelvin/emission, scattering/magnetic/complexity/open.
uniform vec4 CoronaProfile0, CoronaProfile1, CoronaProfile2, CoronaProfile3, CoronaProfile4;
uniform vec4 CoronaProfile5, CoronaProfile6, CoronaProfile7, CoronaProfile8;
uniform vec4 CoronaProfile9, CoronaProfile10;
uniform vec4 CoronaSpectrum0, CoronaSpectrum1, CoronaSpectrum2;
uniform vec4 CoronaBounds, CoronaQuality, CoronaClock, CoronaMotion;
uniform vec4 CoronaRing0, CoronaRing1, CoronaRing2, CoronaRing3;
uniform vec4 CoronaAnchor0, CoronaAnchor1, CoronaAnchor2, CoronaAnchor3;
uniform vec4 CoronaEvent0, CoronaEvent1, CoronaEvent2, CoronaEvent3, CoronaEvent4;
uniform vec4 CoronaEvent5, CoronaEvent6, CoronaEvent7, CoronaEvent8;
uniform vec4 CoronaEventPhase0, CoronaEventPhase1, CoronaEventPhase2;
uniform mat4 CoronaInverseClip;
uniform sampler2D CoronaSceneDepth;
uniform vec3 CoronaDepthInfo;
uniform float CoronaProminenceLimit;

const float CORONA_TAU = 6.28318530718;
const float CORONA_NONE = 0.001;
struct CoronaPoint {
    vec3 n;
    vec3 outward;
    vec3 magnetic;
    float h;
    float u;
    float latitude;
    float longitude;
    float broad;
    float fine;
    float footprint;
    float time;
};

float coronaBand(float offset, float width) {
    float d = offset / width;
    return exp2(-2.0 * d * d);
}

float coronaReach(float u, float reach) {
    return 1.0 - smoothstep(reach * .61, reach, u);
}

float coronaHarmonic(float angle, float count, float offset) {
    float n = floor(count);
    return mix(cos(n * angle + offset), cos((n + 1.0) * angle + offset), fract(count));
}

float coronaWave(float coordinate, vec2 clock) {
    return dot(vec2(cos(coordinate), sin(coordinate)), clock);
}

float coronaAngular(CoronaPoint p, float frequency) {
    float circumference = length(p.n.xz);
    return smoothstep(.06, .34, circumference)
            * (1.0 - smoothstep(.19, 1.15, p.footprint * frequency / max(.09, circumference)));
}

vec3 coronaAxis() {
    return normalize(vec3(CoronaProfile8.z, 1, -.27));
}

vec3 coronaMagnetic(vec3 n, float r, float openness) {
    vec3 axis = coronaAxis();
    vec3 quadrupoleAxis = normalize(vec3(.77, -.29, .57));
    float dipoleLat = dot(axis, n), quadLat = dot(quadrupoleAxis, n);
    vec3 dipole = 3.0 * dipoleLat * n - axis;
    vec3 quadrupole = (5.0 * quadLat * quadLat - 1.0) * n - 2.0 * quadLat * quadrupoleAxis;
    float multipole = coronaHarmonic(atan(n.z, n.x + .000001), 4.0, 2.1 * n.y);
    vec3 complexField = quadrupole * .45 * CoronaProfile10.w / r + multipole * cross(axis, n) * .27 / (r * r);
    vec3 closed = (dipole * CoronaProfile10.z + CoronaProfile2.z * complexField) / (r * r * r);
    vec3 open = n * (dipoleLat >= 0.0 ? 1.0 : -1.0) / (r * r);
    return mix(closed, open, openness);
}

float coronaHole(CoronaPoint p) {
    float openCap = abs(p.latitude) + .19 * p.broad + .13 * sin(3.0 * p.longitude);
    return smoothstep(.61, .94, openCap + .12 * sin(p.time));
}

float coronaDiffuse(CoronaPoint p) {
    return (.57 + .34 * p.broad) * exp(-4.3 * p.u) * coronaReach(p.u, CoronaProfile7.x);
}

float coronaCompact(CoronaPoint p) {
    float sites = smoothstep(-.12, .67, p.broad + .24 * p.fine + .49 * sin(3.0 * p.longitude + p.latitude));
    return (.055 + 2.85 * sites) * exp(-4.2 * p.u) * coronaReach(p.u, CoronaProfile7.x);
}

float coronaFilamentary(CoronaPoint p) {
    float filament = sin(9.0 * p.longitude + 13.0 * p.latitude + p.broad * 3.0 + p.u * 2.4);
    float patch = smoothstep(-.50, .29, p.broad + .28 * sin(3.0 * p.longitude));
    return 1.4 * mix(.15, coronaBand(filament, .19 + p.footprint * 8.0), coronaAngular(p, 9.0)) * patch
            * exp(-1.8 * p.u) * coronaReach(p.u, CoronaProfile7.x);
}

float coronaClumped(CoronaPoint p) {
    vec3 advect = vec3(CoronaMotion.xy, .4 * CoronaMotion.y) * .24;
    float coarse = stellarNoise(p.outward * 2.45 + p.u * vec3(.47, .78, -.60) + advect);
    float island = smoothstep(-.35, .56, coarse + .24 * p.broad);
    float cells = smoothstep(-.37, .75, coarse * .79 + p.fine * .27 + .42 * p.broad
            + .12 * coronaWave(p.u * 4.2, CoronaMotion.xy));
    return (.023 + CoronaProfile4.w * cells * island) * coronaReach(p.u, .51 + .49 * island);
}

// A lifted arc in the tangent frame. x = +/-1 are distinct surface footpoints.
float coronaArc(CoronaPoint p, vec3 axis, vec3 tangent, float spread, float height, float twist) {
    float facing = dot(p.n, axis);
    if (facing < .74) return 0.0;
    vec3 across = cross(axis, tangent);
    float x = dot(p.n, tangent) / spread;
    float y = dot(p.n, across) - twist * .11 * p.h * sin(x * 3.1);
    float arcHeight = height * max(0.0, 1.0 - x * x);
    float plane = coronaBand(y, .026 + p.footprint * .65);
    float tube = coronaBand(p.h - arcHeight, .012 + p.footprint * .53);
    return plane * tube * (1.0 - smoothstep(.92, 1.15, abs(x))) * smoothstep(.78, .92, facing);
}

float coronaClosedLoops(CoronaPoint p) {
    float belt = dot(p.n, coronaAxis());
    if (abs(belt) > .88) return 0.0;
    float cells = 7.0;
    float sector = floor((p.longitude / CORONA_TAU + .5) * cells);
    float loops = 0.0;
    // Overlap adjacent sectors. The angular lattice selects candidates and never clips a loop as it turns.
    for (int j = -1; j <= 1; j++) {
        float site = mod(sector + float(j), cells);
        float seed = fract(sin(site * 37.14 + CoronaClock.w * 49.17) * 413.786);
        float placement = smoothstep(seed - .23, seed + .14, CoronaProfile3.x);
        float longitude = (site + .24 + .56 * seed) * (CORONA_TAU / cells) - .5 * CORONA_TAU;
        float latitude = .48 * sin(2.0 * longitude + 11.0 * seed);
        vec3 anchor = normalize(vec3(cos(longitude), latitude, sin(longitude)));
        vec3 tangent = normalize(cross(coronaAxis(), anchor) + vec3(0, seed - .47, 0));
        float height = min(CoronaProfile3.y, (CoronaBounds.y - 1.0) * .80) * (.42 + .56 * seed);
        loops += placement * coronaArc(p, anchor, tangent, .13 + .27 * seed, height, CoronaProfile8.w);
    }
    return 3.25 * loops * coronaReach(p.u, CoronaProfile7.z) * (1.0 - .57 * CoronaProfile2.w)
            * (.86 + .14 * CoronaMotion.x);
}

float coronaHelmet(CoronaPoint p) {
    float warp = .33 * sin(2.0 * p.longitude + .40 * CoronaMotion.y) + .12 * p.broad;
    warp *= coronaAngular(p, 3.0);
    float sector = .10 + 1.15 * pow(max(0.0, coronaHarmonic(p.longitude, CoronaProfile3.z, .57)), 1.6);
    float cusp = coronaBand(p.latitude - warp, mix(.38, .105, smoothstep(.06, .76, p.u)) + p.footprint);
    return 1.95 * sector * cusp * exp(-1.15 * p.u) * coronaReach(p.u, CoronaProfile7.y)
            * (.65 + .35 * abs(dot(p.magnetic, p.outward)));
}

float coronaPolar(CoronaPoint p) {
    float cone = pow(abs(p.latitude), 4.0);
    float spines = mix(.24, pow(.5 + .5 * coronaHarmonic(p.longitude, CoronaProfile3.z + 2.0, p.u * .7), 3.0),
            coronaAngular(p, CoronaProfile3.z + 2.0));
    return CoronaProfile3.w * cone * (.24 + 1.05 * spines) * exp(-1.8 * p.u)
            * coronaReach(p.u, CoronaProfile7.y) * (.3 + .7 * CoronaProfile2.w);
}

float coronaRadialWind(CoronaPoint p) {
    float sector = .16 + .84 * smoothstep(-.27, .55, p.broad);
    float alignment = dot(p.outward, normalize(vec3(-.74, .61, .37)));
    float fan = .34 + 2.30 * pow(max(0.0, alignment), 3.0) + .75 * pow(max(0.0, -alignment), 6.0);
    float spokes = .21 + 1.01 * coronaBand(sin(15.0 * p.longitude + 7.0 * p.latitude + p.fine * .68),
            .22 + p.footprint * 12.0);
    float propagation = .84 + .16 * coronaWave(12.0 * p.u + 2.5 * p.broad, CoronaMotion.zw);
    float reach = CoronaProfile8.x * (.65 + .35 * clamp(fan, 0.0, 1.0));
    return sector * fan * mix(.45, spokes, CoronaQuality.y * coronaAngular(p, 15.0)) * propagation * exp(-1.2 * p.u)
            * coronaReach(p.u, reach) * (.64 + .36 * CoronaProfile2.w);
}

float coronaSpiralWind(CoronaPoint p) {
    float shear = (1.0 + CoronaProfile4.x * .23) * p.u + .29 * p.latitude;
    float arm = coronaBand(sin(2.0 * (p.longitude - shear) + .26 * sin(p.time)), .26 + p.footprint * 7.0);
    return mix(.22, arm, coronaAngular(p, 4.0)) * (.32 + .68 * (1.0 - p.latitude * p.latitude))
            * exp(-1.35 * p.u) * coronaReach(p.u, CoronaProfile8.x);
}

float coronaShock(CoronaPoint p) {
    float fronts = coronaWave(p.u * (15.0 + CoronaProfile4.x * 1.3) + p.broad * 2.8 + 1.6 * p.latitude, CoronaMotion.zw);
    float sharp = mix(3.0, 9.0, CoronaQuality.y);
    float coverage = smoothstep(-.27, .56, p.broad + p.fine * .47);
    return CoronaProfile5.x * pow(max(0.0, fronts), sharp) * coverage
            * smoothstep(.09, .31, p.u) * exp(-1.6 * p.u) * coronaReach(p.u, CoronaProfile8.x);
}

float coronaEruptive(CoronaPoint p, float activity) {
    return activity * coronaReach(p.u, CoronaProfile8.y);
}

float coronaPulsating(CoronaPoint p) {
    float wave = coronaWave(4.8 * p.u - 1.2 * p.broad, CoronaMotion.xy);
    float crest = .17 + .83 * smoothstep(-.47, .80, wave);
    return 2.5 * CoronaProfile5.y * crest * (.24 + .76 * smoothstep(-.5, .6, p.broad))
            * coronaReach(p.u, CoronaProfile7.x);
}

float coronaConfinement(CoronaPoint p) {
    float twist = CoronaProfile8.w * (p.u + p.h) + .19 * sin(p.time);
    float pairs = mix(.20, coronaBand(sin(3.0 * p.longitude + twist + 2.0 * p.latitude), .26 + p.footprint * 7.0),
            coronaAngular(p, 6.0));
    return pairs * exp(-3.5 * p.u) * (.16 + .46 * CoronaProfile2.y + .20 * CoronaProfile6.x);
}

float coronaChannel(CoronaPoint p, vec4 ring, vec4 anchor) {
    if (ring.w <= 0.0) return 0.0;
    float radius = 1.0 + p.h;
    float travel = clamp(p.h / max(.03, ring.w - 1.0), 0.0, 1.0);
    vec3 tangent = cross(anchor.xyz, ring.xyz);
    float longitude = atan(dot(p.n, tangent), dot(p.n, anchor.xyz) + .000001);
    float convergence = sin(6.0 * (longitude + (.35 + .19 * CoronaProfile8.w) * (1.0 - travel)));
    float plane = dot(p.n, ring.xyz) - .52 * (1.0 - travel) * cos(2.0 * longitude);
    float narrow = 1.0 + .61 * CoronaClock.z;
    float guided = coronaBand(plane, .17 / narrow + p.footprint) * coronaBand(convergence, .29 / narrow + p.footprint * 7.0);
    float packet = .80 + .20 * cos(17.0 * travel - 3.0 * p.time + 2.0 * longitude);
    return anchor.w * guided * (packet + .54 * CoronaClock.z * guided) * smoothstep(.035, .19, p.u)
            * (1.0 - smoothstep(ring.w * .88, ring.w * 1.035, radius));
}

float coronaEngineered(CoronaPoint p, float coupling) {
    float quadrants = mix(.29, coronaBand(sin(2.0 * p.longitude + .48 * p.latitude), .30 + p.footprint * 4.0),
            coronaAngular(p, 4.0));
    float conduit = coronaBand(abs(p.latitude) - .24 - .36 * p.u, .16 + p.footprint)
            * (.81 + .19 * coronaWave(13.0 * p.u, CoronaMotion.xy));
    return (quadrants * conduit * exp(-1.45 * p.u) * 1.22 + coupling) * (.3 + .63 * CoronaProfile6.x);
}

vec3 coronaOriginPhase(CoronaPoint p, float coupling) {
    float boundary = CoronaProfile9.x * exp(-27.0 * p.u);
    float sourceRadiation = CoronaProfile9.y * coronaBand(p.u - .19, .24) * (.69 + .31 * p.broad);
    float magneticLayer = CoronaProfile9.z * coronaConfinement(p) * coronaBand(p.u - .35, .36);
    float transport = CoronaProfile9.w * mix(.16,
            coronaBand(sin(2.0 * p.longitude + 3.1 * p.latitude + 1.2 * p.u), .23 + p.footprint * 5.0), coronaAngular(p, 4.0))
            * (.72 + .28 * coronaWave(14.0 * p.u, CoronaMotion.xy)) * coronaBand(p.u - .59, .36);
    float collectorLayer = CoronaProfile10.x * coupling * coronaBand(p.u - .72, .39);
    float outerRadiation = CoronaProfile10.y * coronaBand(p.u - .79, .36) * (.65 + .35 * p.broad);
    return vec3(boundary + sourceRadiation + outerRadiation, magneticLayer + transport, collectorLayer);
}

float coronaEvent(CoronaPoint p, vec4 site, float phase, int kind) {
    if (site.w <= 0.0) return 0.0;
    float f = dot(p.n, site.xyz);
    float local = smoothstep(.79, .985, f);
    if (kind == 0) return site.w * local * exp(-9.0 * p.u) * 2.8;
    if (kind == 1) return site.w * coronaBand(p.u - .19 - phase * .16, .15)
            * smoothstep(.92, .995, f) * (1.0 + .5 * p.fine);
    if (kind == 2 || kind == 3) {
        vec3 tangent = normalize(cross(site.xyz, coronaAxis()) + vec3(.005, 0, 0));
        float height = min(CoronaProminenceLimit, CoronaProfile7.w * (CoronaBounds.y - 1.0));
        float movement = kind == 2 ? smoothstep(0.0, .70, phase) : 1.0 - smoothstep(.08, .90, phase);
        return site.w * coronaArc(p, site.xyz, tangent, .25, height * movement, 1.35)
                * coronaReach(p.u, CoronaProfile7.w);
    }
    if (kind == 4) return site.w * coronaBand(p.u - mix(.05, .89, phase) + p.broad * .12, .18)
            * smoothstep(.76 - .22 * phase, .98 - .12 * phase, f) * (1.0 + .4 * p.fine);
    if (kind == 5) return site.w * coronaBand(p.u - mix(.18, .96, phase) + p.broad * .15, .12)
            * smoothstep(.71, .98, f) * (1.0 + .5 * p.fine);
    if (kind == 6) return site.w * local * coronaBand(p.u - .15 - phase * .42, .28) * (.67 + .33 * p.broad);
    if (kind == 7) return site.w * smoothstep(.32, .86, f) * coronaBand(p.u - .25 - phase * .48, .31);
    return site.w * local * coronaBand(p.u - .40 - phase * .35, .27);
}

vec3 coronaUnproject(vec2 ndc, float z) {
    vec4 local = CoronaInverseClip * vec4(ndc, z, 1.0);
    return (local.xyz / local.w) / CoronaBounds.x;
}

vec2 coronaSphere(vec3 origin, vec3 ray, float radius) {
    float b = dot(origin, ray);
    // Closest-point form avoids cancellation on distant small stellar disks.
    vec3 closest = origin - b * ray;
    float squared = radius * radius - dot(closest, closest);
    if (squared <= 0.0) return vec2(1, -1);
    float span = sqrt(squared);
    return vec2(-b - span, -b + span);
}

vec4 coronaVolume(vec2 ndc, out float surfaceContact) {
    vec3 origin = coronaUnproject(ndc, -1.0);
    vec3 ray = normalize(coronaUnproject(ndc, .25) - origin);
    vec2 extent = coronaSphere(origin, ray, CoronaBounds.y);
    float start = max(0.0, extent.x), finish = extent.y;
    // Both perspective and orthographic rays start at the active near plane.
    vec3 middle = origin + ray * max(0.0, (start + finish) * .5);
    float footprint = clamp(max(length(dFdx(middle)), length(dFdy(middle))), .0008, .19);
    if (finish <= start) discard;
    surfaceContact = 0.0;
    if (CoronaDepthInfo.z > .5) {
        ivec2 pixel = ivec2(gl_FragCoord.xy - CoronaDepthInfo.xy);
        float depth = texelFetch(CoronaSceneDepth, pixel, 0).r;
        if (depth < .99999994) {
            vec3 opaque = coronaUnproject(ndc, depth * 2.0 - 1.0);
            float opaqueDistance = dot(opaque - origin, ray);
            if (opaqueDistance < finish && CoronaQuality.w < .5) {
                surfaceContact = 1.0 - smoothstep(.018, .063, abs(length(opaque) - 1.0));
            }
            finish = min(finish, opaqueDistance);
        }
    }
    if (CoronaDepthInfo.z < .5 || CoronaQuality.w > .5) {
        vec2 core = coronaSphere(origin, ray, 1.0);
        if (core.x > 0.0 && core.x < core.y) finish = min(finish, core.x);
    }
    if (finish <= start) discard;
    float span = CoronaBounds.y - 1.0;
    int maximum = int(CoronaQuality.x);
    // A short depth-clipped segment can use fewer steps at the same physical sample spacing.
    int steps = clamp(int(ceil(float(maximum) * min(1.0, (finish - start) / sqrt(2.0 * span + span * span)))), 2, maximum);
    float stepSize = (finish - start) / float(steps);
    float time = CoronaClock.x;
    float fieldQuality = CoronaQuality.y;
    vec3 scatteringColor = CoronaSpectrum0.rgb;
    float ionization = clamp((log2(CoronaProfile1.z) - 17.0) / 7.0 + CoronaProfile6.w, 0.0, 1.0);
    vec3 emissionColor = mix(CoronaSpectrum1.rgb * CoronaSpectrum1.a,
            CoronaSpectrum2.rgb, ionization * CoronaSpectrum2.a);
    vec3 total = vec3(0.0);
    float transmission = 1.0;
    vec3 axis = coronaAxis();
    int debug = int(CoronaQuality.z);
    for (int i = 0; i < 48; i++) {
        if (i >= steps || transmission < .015) break;
        vec3 position = origin + ray * (start + (float(i) + .5) * stepSize);
        float radius = length(position);
        if (radius < CoronaBounds.z - .003) continue;
        vec3 n = position / radius;
        float h = max(0.0, radius - 1.0);
        float u = h / span;
        float latitude = dot(n, axis);
        float longitude = atan(n.z, n.x + .000001);
        vec3 drift = vec3(.29 * CoronaMotion.y, .31 * CoronaMotion.x, .26 * CoronaMotion.x * CoronaMotion.y);
        vec3 outward = normalize(n + cross(axis, n) * u * .15 * CoronaProfile4.y);
        float advect = .26 * CoronaProfile4.x * (u + .24 * CoronaMotion.w);
        vec3 noisePoint = outward * 5.1 + position * (3.1 - advect) + drift + vec3(CoronaClock.w * 12.0);
        float broad = stellarNoise(noisePoint * mix(.69, 1.0, CoronaProfile4.z));
        float detail = fieldQuality * (1.0 - smoothstep(.024, .13, footprint));
        float fine = detail > .025 ? stellarNoise(noisePoint * 2.54 + drift * 2.3) * detail : 0.0;
        float effectiveOpen = clamp(CoronaProfile2.w + CoronaWeight1.w * smoothstep(.47, .98, abs(latitude)), 0.0, .995);
        vec3 magnetic = coronaMagnetic(n, radius, effectiveOpen);
        CoronaPoint p = CoronaPoint(n, outward, normalize(magnetic + n * .0001), h, u, latitude, longitude,
                broad, fine, footprint, time);
        float hole = (CoronaWeight1.w > CORONA_NONE || debug == 5) ? coronaHole(p) : 0.0;
        float structure = .029 + (CoronaWeight0.x + .62 * CoronaWeight1.w) * coronaDiffuse(p);
        float magneticDensity = 0.0;
        float flow = 0.0;
        float shock = 0.0;
        if (CoronaWeight0.y > CORONA_NONE) structure += CoronaWeight0.y * coronaCompact(p);
        if (CoronaWeight0.z > CORONA_NONE) structure += CoronaWeight0.z * coronaFilamentary(p);
        if (CoronaWeight0.w > CORONA_NONE) structure += CoronaWeight0.w * coronaClumped(p);
        if (CoronaWeight1.x > CORONA_NONE || debug == 1) magneticDensity += (CoronaWeight1.x + .07) * coronaClosedLoops(p);
        if (CoronaWeight1.y > CORONA_NONE) magneticDensity += CoronaWeight1.y * coronaHelmet(p) * 1.45;
        if (CoronaWeight1.z > CORONA_NONE) flow += CoronaWeight1.z * coronaPolar(p);
        if (CoronaWeight2.x > CORONA_NONE) flow += CoronaWeight2.x * coronaRadialWind(p) * 1.42;
        if (CoronaWeight2.y > CORONA_NONE) flow += CoronaWeight2.y * coronaSpiralWind(p) * 1.45;
        if (CoronaWeight2.z > CORONA_NONE || debug == 6) shock += (CoronaWeight2.z + .06) * coronaShock(p);
        if (CoronaWeight3.x > CORONA_NONE) structure += CoronaWeight3.x * coronaPulsating(p);
        if (CoronaWeight3.y > CORONA_NONE) magneticDensity += CoronaWeight3.y * coronaConfinement(p);
        float coupling = 0.0;
        if (CoronaClock.y > CORONA_NONE) {
            coupling = CoronaClock.y * (coronaChannel(p, CoronaRing0, CoronaAnchor0)
                    + .72 * coronaChannel(p, CoronaRing1, CoronaAnchor1)
                    + .63 * coronaChannel(p, CoronaRing2, CoronaAnchor2) + .54 * coronaChannel(p, CoronaRing3, CoronaAnchor3));
        }
        if (CoronaWeight3.z > CORONA_NONE) magneticDensity += CoronaWeight3.z * coronaEngineered(p, coupling);
        vec3 originLayers = vec3(0.0);
        if (CoronaWeight3.w > CORONA_NONE) {
            originLayers = coronaOriginPhase(p, coupling) * CoronaWeight3.w;
            structure += originLayers.x;
            magneticDensity += originLayers.y;
            coupling += originLayers.z;
        }
        float flares = coronaEvent(p, CoronaEvent0, CoronaEventPhase0.x, 0)
                + coronaEvent(p, CoronaEvent1, CoronaEventPhase0.y, 1);
        float prominence = coronaEvent(p, CoronaEvent2, CoronaEventPhase0.z, 2)
                + coronaEvent(p, CoronaEvent3, CoronaEventPhase0.w, 3);
        float ejection = coronaEvent(p, CoronaEvent4, CoronaEventPhase1.x, 4);
        shock += coronaEvent(p, CoronaEvent5, CoronaEventPhase1.y, 5) * .46;
        structure += .78 * coronaEvent(p, CoronaEvent6, CoronaEventPhase1.z, 6)
                + .54 * coronaEvent(p, CoronaEvent7, CoronaEventPhase1.w, 7);
        coupling *= 1.0 + .8 * coronaEvent(p, CoronaEvent8, CoronaEventPhase2.x, 8);
        float events = flares + prominence * 1.65 + coronaEruptive(p, ejection * (.53 + 3.5 * CoronaWeight2.w));
        float holeDepth = clamp(4.3 * CoronaWeight1.w, 0.0, .95) * hole;
        structure *= 1.0 - holeDepth;
        magneticDensity *= (1.0 - holeDepth * .89) * (.52 + .48 * CoronaProfile2.y);
        flow = flow * (1.0 - .41 * clamp(coupling, 0.0, 1.0)) * (.55 + .45 * min(1.0, CoronaProfile4.x));
        float radial = exp(-CoronaProfile0.w * u * .58) * coronaReach(u, 1.0);
        float chromosphere = .055 * exp(-h / max(.001, CoronaBounds.w))
                * (.74 + .23 * broad) * (1.0 - .6 * holeDepth);
        float asymmetric = 1.0 + CoronaProfile4.z * (.52 * broad + .37 * dot(n, vec3(.47, .23, -.79)));
        float envelope = radial * CoronaProfile0.z * asymmetric;
        float density = (structure + magneticDensity + flow + shock + .28 * events + coupling * .27) * envelope;
        density += chromosphere * CoronaProfile0.z;
        float electrons = density * CoronaProfile1.y;
        float temperature = ionization * (.78 + .22 * broad) + .24 * shock + .28 * events;
        float mu = dot(-ray, n);
        float anisotropy = CoronaSpectrum0.a;
        float scatteringPhase = (.75 + .75 * mu * mu) * mix(1.0, .72 + .61 * max(0.0, -mu), anisotropy);
        vec3 light = scatteringColor * electrons * CoronaProfile2.x * scatteringPhase / (radius * radius)
                + emissionColor * CoronaProfile1.w * (density * (.82 + .18 * ionization) + envelope * (events * .74 + shock * .26));
        light += coupling * envelope * (.25 + .40 * CoronaProfile6.x) * mix(CoronaSpectrum1.rgb, CoronaSpectrum2.rgb, .31);
        light += envelope * (originLayers.x * CoronaSpectrum0.rgb * .66 + originLayers.y * CoronaSpectrum1.rgb * .38
                + originLayers.z * mix(CoronaSpectrum1.rgb, CoronaSpectrum2.rgb, .36) * .38);
        if (debug == 1) {
            float line = coronaBand(sin(9.0 * longitude + p.magnetic.y * 6.0 + 2.0 * latitude), .15 + footprint * 9.0);
            light = vec3(.16, .72, 1.0) * envelope * (magneticDensity * 1.5 + line * (.21 + .44 * hole));
        } else if (debug == 2) light = vec3(.64, .82, 1.0) * density;
        else if (debug == 3) light = (.24 + .76 * abs(mix(p.magnetic, outward, effectiveOpen))) * envelope
                    * (flow + .10) * (.38 + .55 * CoronaProfile4.x);
        else if (debug == 4) light = mix(vec3(.18, .34, 1.0), vec3(1.0, .37, .10), clamp(temperature, 0.0, 1.0)) * density;
        else if (debug == 5) light = mix(vec3(.18, .62, 1.0), vec3(.86, .13, .45), hole) * envelope * .68;
        else if (debug == 6) light = vec3(.31, .65, 1.0) * shock * envelope;
        else if (debug == 7) light = vec3(.65, .74, 1.0) * coupling * envelope * 1.24;
        float extinction = electrons * CoronaProfile1.x;
        float opticalDepth = extinction * stepSize;
        float intervalTransmission = exp(-opticalDepth);
        // Analytic integral of a constant source/extinction within each adaptive segment.
        float integral = opticalDepth < .001 ? stepSize * (1.0 - .5 * opticalDepth)
                : (1.0 - intervalTransmission) / extinction;
        total += transmission * light * integral * (debug == 0 ? .20 : .60);
        transmission *= intervalTransmission;
    }
    return vec4(total, debug == 0 ? 1.0 - transmission : 0.0);
}
