#version 150
#moj_import <gt_shanhai:stellar_photosphere.glsl>
#moj_import <gt_shanhai:distant_stellar_field.glsl>

in vec2 uv;
out vec4 fragColor;
uniform vec4 Scene;       // aspect, motion seconds, reveal, opacity
uniform vec4 Theme;       // stellar anchor xy, photosphere, diagram
uniform vec4 Optics;      // pointer xy, distraction, overload
uniform vec4 Stellar;     // spectral rgb, reserve
uniform vec4 Operations;  // charge, flux, field, acquisition stage
uniform vec4 Telemetry;   // energy, batch progress, tier, transport phase
uniform vec4 NodeOpening; // packed previous apertures, interpolation
uniform int Interlock;
uniform vec4 Collector;   // face radius, first angle, spacing, count
uniform mat4 RingU;       // real local X axes, mean radii
uniform mat4 RingV;       // real local Z axes, structural widths
uniform ivec4 Display;    // detail, effect mask, offscreen, high contrast
uniform vec4 Readability; // foreground rectangle in UV coordinates
uniform vec4 Failure;     // diagnosed model position, visibility

const float TAU = 6.283185307;
const vec3 SPACE = vec3(5.0, 9.0, 20.0) / 255.0;
const vec3 BLUE = vec3(9.0, 21.0, 38.0) / 255.0;
const vec3 VIOLET = vec3(55.0, 51.0, 119.0) / 255.0;
const vec3 CYAN = vec3(108.0, 201.0, 233.0) / 255.0;
const vec3 GOLD = vec3(251.0, 209.0, 138.0) / 255.0;
const vec3 WHITE = vec3(220.0, 238.0, 255.0) / 255.0;
const vec3 AMBER = vec3(.96, .51, .21);

bool effect(int flag) { return (Display.y & flag) != 0; }

float line(float distance, float width, float aa) {
    return 1.0 - smoothstep(width, width + aa, abs(distance));
}

// A fixed cell hash supplies location, size and color. Time only changes the sampling position.
vec3 stars(vec2 p, float density, float seed, float aa, float chance, float size) {
    vec2 cellSpace = p * density;
    vec2 cell = floor(cellSpace);
    float key = hash(vec3(cell, seed));
    if (key < chance) return vec3(0.0);
    vec2 center = .24 + .52 * vec2(hash(vec3(cell, seed + 1.0)), hash(vec3(cell, seed + 2.0)));
    float magnitude = hash(vec3(cell, seed + 3.0));
    float extent = mix(.021, .088, magnitude * magnitude) * size;
    float distance = length(fract(cellSpace) - center);
    float pixel = min(.12, aa * density);
    float coverage = 1.0 - smoothstep(extent - pixel * .32, extent + pixel * .70, distance);
    float shy = magnitude > .978 ? .92 + .08 * sin(Scene.y * .57 + key * 371.0) : 1.0;
    return mix(WHITE, GOLD, clamp((magnitude - .81) * 2.1, 0.0, .35)) *
           coverage * mix(.34, 1.0, magnitude * magnitude) * shy * min(1.0, extent / max(.023, pixel));
}

vec3 deepSpace(vec2 p) {
    float edge = smoothstep(.12, .57, length(uv - vec2(.52, .50)));
    vec3 base = mix(SPACE, BLUE, .2 + .47 * (1.0 - uv.y));
    base += BLUE * .29 * noise(vec3(p * 2.4, 2.3));
    base += GOLD * .025 * Operations.x * smoothstep(.31, .93, uv.x);
    if (Display.x < 2 || !effect(2)) return base;

    vec3 location = vec3(p * vec2(2.2, 3.4), 3.1) + vec3(.0, Scene.y * .005, Scene.y * .008);
    float q = noise(location);
    vec3 fold = location + vec3(q * .83, -q * .65, q * .33);
    float cloud = .57 * q + .29 * noise(fold * 2.11) + .14 * noise(fold * 4.31);
    if (Display.x == 4) cloud += .072 * (noise(fold * 8.92) - .5);
    float haze = smoothstep(.30, .77, cloud) * (.08 + .92 * edge);
    vec3 dust = mix(BLUE * 1.8, VIOLET, smoothstep(.31, .83, q));
    dust = mix(dust, CYAN, min(.20, haze * .21));
    dust = mix(dust, GOLD, edge * smoothstep(.53, .82, q) * .10);
    return base + dust * haze * mix(.50, .27, Optics.z);
}

vec3 photosphere(vec2 p, float r, float aa) {
    float d = length(p);
    if (d > r * 1.80) return vec3(0);
    vec2 sphere = p / r;
    float limb = sqrt(max(0.0, 1.0 - dot(sphere, sphere)));
    vec3 normal = vec3(sphere, limb);
    float phase = Scene.y * .026;
    vec3 flow = vec3(sin(phase), cos(phase * .71), sin(phase * .83));
    float granules = stellarConvection(normal, phase, flow, Operations.z, Display.x >= 3 ? 1.0 : .0);
    float heat = mix(.54, 1.0, Stellar.a);
    vec3 pigment = mix(Stellar.rgb, GOLD, .18);
    vec3 hot = mix(pigment * .41, mix(pigment, WHITE, .42), smoothstep(.28, .79, granules));
    float disk = 1.0 - smoothstep(r - aa, r + aa, d);
    float rim = exp(-abs(d - r) / (r * .025 + aa)) * .33;
    float corona = 0.0;
    if (Display.x >= 2 && d > r * .92) {
        vec2 outward = p / max(.001, d);
        float spokes = noise(vec3(outward * 6.0, phase)) * .65 + noise(vec3(outward * 16.0, phase * .8)) * .35;
        float ray = exp(-max(0.0, d / r - 1.0) / (.08 + .13 * spokes));
        corona = (1.0 - disk) * ray * (spokes * .44 + Optics.w * .15);
        if (Display.x >= 3) {
            float angle = atan(p.y, p.x);
            float foot = max(0.0, cos(angle * 3.0 + phase * .35));
            float arcade = 1.0 + pow(foot, 6.0) * (.11 + .16 * Optics.w);
            float flare = line(d / r - arcade, .009, aa / r);
            corona += flare * pow(foot, 7.0) * (.07 + .18 * Operations.x + .19 * Optics.w);
        }
    }
    return hot * disk * (.45 + .55 * sqrt(limb)) * heat + pigment * (rim + corona);
}

float aperture(int bay) {
    int encoded = int(NodeOpening[bay / 4]);
    float anchor = float((encoded >> ((bay % 4) * 5)) & 31) / 31.0;
    float open = (Interlock & (1 << bay)) == 0 ? 1.0 : 0.0;
    return mix(anchor, open, NodeOpening.w);
}

vec3 projectedRings(vec2 p, float starRadius, float aa) {
    if (length(p) > 1.87) return vec3(0);
    float nearDepth = -3.0;
    vec3 result = vec3(0.0);
    for (int i = 0; i < 4; ++i) {
        vec4 u = RingU[i], v = RingV[i];
        vec3 n = cross(u.xyz, v.xyz);
        float screenDot = dot(n.xy, p);
        float denominator = n.z - screenDot * .25;
        // At a grazing angle the projected band is narrower than its line spacing.
        if (abs(denominator) < .014) continue;
        float z = -screenDot / denominator;
        if (abs(z) > 1.40 || z < nearDepth || (z < 0.0 && length(p) < starRadius && Theme.z > .35)) continue;
        vec3 point = vec3(p * (1.0 - z * .25), z);
        vec2 local = vec2(dot(point, u.xyz), dot(point, v.xyz));
        float radius = length(local);
        float thickness = v.w * .47;
        float pixel = aa / max(.16, abs(denominator));
        float angle = atan(local.y, local.x);
        float encoders = i == 3 ? 15.0 : Collector.w;
        float sector = abs(fract((angle - Collector.y) * encoders / TAU + .5) - .5);
        float flux = Operations.y * smoothstep(.25, .97, Operations.w);
        float activation = smoothstep(float(i) * .16, .30 + float(i) * .16, min(Operations.w, Scene.z));
        float tier = clamp((Telemetry.z - 1.0) / 3.0, 0.0, 1.0);
        vec3 alloy = mix(vec3(.32, .45, .58), mix(CYAN, GOLD, tier), .16 + float(i) * .12);
        float rail = line(abs(radius - u.w) - thickness * .87, .008, pixel);
        float hull = line(radius - u.w, thickness, pixel) * (.23 + .19 * smoothstep(.04, .16, sector));
        float seam = (1.0 - smoothstep(.025, .065, sector)) * hull;
        float light = .27 + .73 * activation;
        vec3 ink = alloy * (rail * .51 + hull + seam * .27) * light;
        if (Display.x >= 2) {
            float conduit = line(radius - u.w, .007, pixel) * (.11 + .64 * flux + .25 * Optics.w);
            float sweep = smoothstep(.66, .99, fract((angle / TAU - Telemetry.w) * 6.0));
            ink += mix(CYAN, GOLD, Optics.w * .76) * conduit * (.27 + sweep * flux);
        }
        if (i == 0) {
            int bay = int(mod(floor((angle - Collector.y) / Collector.z + .5), Collector.w));
            float open = aperture(bay);
            float face = line(radius - Collector.x, .024, pixel) * (1.0 - smoothstep(.052, .14, sector));
            float nodePower = activation * Operations.x * (.23 + .70 * Telemetry.x);
            ink += face * (mix(AMBER * .68, CYAN * (.19 + nodePower), open));
            if (Display.x >= 2 && radius >= starRadius && radius <= Collector.x && open > .001 && flux > .001) {
                float distance = (radius - starRadius) / max(.012, Collector.x - starRadius);
                float packet = smoothstep(.55, .93, 1.0 - abs(fract(distance - Telemetry.w) * 2.0 - 1.0));
                float path = (1.0 - smoothstep(.055, .135, sector)) * sin(distance * 3.14159);
                ink += mix(Stellar.rgb, CYAN, distance) * path * flux * open * (.16 + .84 * packet) * .70;
            }
        }
        if (rail + hull > .03) nearDepth = z;
        result = max(result, ink * mix(.47, .96, smoothstep(-.7, .65, z)));
    }
    return result;
}

vec3 observation(vec2 p, float aa) {
    float radius = length(p);
    float angle = atan(p.y, p.x);
    float lock = Scene.z * Operations.w;
    float orbital = line(radius - 1.62, .002, aa) * (.2 + .8 * smoothstep(-.7, .8, cos(angle * 2.0 + .5)));
    float tick = (1.0 - smoothstep(.047, .13, abs(fract(angle * 96.0 / TAU) - .5))) *
            line(radius - 1.68, .012, aa);
    float scan = line(radius - 1.54, .005, aa) * pow(max(0.0, cos(angle - Scene.y * .095)), 30.0);
    float reserve = line(radius - 1.72, .006, aa) * (1.0 - smoothstep(Stellar.a, Stellar.a + .006, fract(angle / TAU + .25)));
    float progress = line(radius - 1.76, .004, aa) * (1.0 - smoothstep(Telemetry.y, Telemetry.y + .008, fract(angle / TAU + .25)));
    float field = line(length(p * vec2(1.0, 1.12)) - 1.31, .004, aa) * Operations.z;
    vec2 square = abs(fract(p * 1.67 + .5) - .5);
    float grid = (1.0 - smoothstep(.001, aa * 1.8 + .002, min(square.x, square.y))) *
            (1.0 - smoothstep(1.12, 2.25, radius));
    float instrument = mix(.37, 1.0, max(Operations.x, Operations.z));
    return (CYAN * (grid * .055 + orbital * .25 + tick * .21 + scan * .34 * Operations.x +
                   field * .27 + progress * .37) + GOLD * reserve * .25) * lock * instrument;
}

void main() {
    float aspect = max(.05, Scene.x);
    vec2 p = (uv - .5) * vec2(aspect, 1);
    vec2 at = vec2(Theme.x, Theme.y) + Optics.xy * .009;
    // Preserve the whole ring projection in narrow windows while keeping its proportions.
    float scale = min(.184, min(aspect * .18, (1.0 - at.x) * aspect * .51));
    vec2 local = (vec2((uv.x - at.x) * aspect, at.y - uv.y)) / scale;
    float radius = length(local);
    float aa = max(fwidth(uv.y), fwidth(uv.x) * aspect);
    float localAA = aa / scale;
    vec3 base = deepSpace(p);

    if (effect(1)) {
        vec2 drift = vec2(Scene.y * .00025, Scene.y * -.00009);
        vec2 lens = vec2(0);
        if (Display.x >= 3 && effect(4) && Theme.z > .12) {
            lens = local * exp(-radius * 1.32) * (.009 + .017 * Optics.w + .010 * Operations.z);
        }
        vec2 sight = p + lens;
        vec3 light = stars(sight + drift - Optics.xy * .010, 91.0, 13.0, aa, .86, .84) * .28;
        if (Display.x >= 1) light += stars(sight + 1.5 * drift - Optics.xy * .023, 66.0, 29.0, aa, .93, .87) * .42;
        if (Display.x >= 3) light += stars(sight + 2.1 * drift - Optics.xy * .043, 41.0, 71.0, aa, .975, 1.08) * .56;
        base += light * mix(1.0, .28, Optics.z);
    }

    if (effect(32)) {
        float separation = smoothstep(.22, .38, radius * scale);
        base += distantStellarField(uv, aspect, Optics.xy * .009, aa, Display.x >= 2 ? 1.0 : 0.0) *
                (separation * smoothstep(.08, .58, Scene.z) * mix(.86, .38, Optics.z));
    }

    if (Display.x > 0 && radius < 2.30) {
        float starRadius = .435 * mix(.80, 1.0, Stellar.a);
        vec3 projection = vec3(0);
        if (effect(8) && Theme.z > .012) {
            projection += photosphere(local, starRadius, localAA) * Theme.z;
        }
        if (effect(16)) {
            projection += projectedRings(local, starRadius, localAA) * Theme.w * .76;
            if (Display.x >= 2) projection += observation(local, localAA) * Theme.w;
        }
        if (Failure.w > .001 && abs(Failure.z) < 1.7 && length(Failure.xyz) < 1.73) {
            vec2 point = abs(local - Failure.xy / (1.0 - Failure.z * .25));
            float marker = line(point.x + point.y - .052, .008, localAA);
            projection += AMBER * marker * Failure.w * .81;
        }
        base += projection * mix(1.0, .31, Optics.z) * smoothstep(.02, .88, Scene.z);
    }

    vec2 delta = max(Readability.xy - uv, uv - Readability.zw);
    float cover = (1.0 - smoothstep(0.0, .095, max(delta.x * aspect, delta.y)));
    cover = max(cover * .86, float(Display.w) * .78);
    float luma = dot(base, vec3(.2126, .7152, .0722));
    base = mix(base, mix(vec3(luma), BLUE, .46), cover * .53);
    base *= min(1.0, mix(.74, .105, cover) / max(.01, luma));
    base = mix(base, SPACE, cover * .44 + Optics.z * .12);
    fragColor = vec4(base, Scene.w);
}
