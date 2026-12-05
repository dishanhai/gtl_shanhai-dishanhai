#version 150
#moj_import <gt_shanhai:stellar_photosphere.glsl>

uniform vec4 Scene;      // aspect, scene clock, quality, pass
uniform vec2 Camera;     // parallax in viewport heights
uniform vec3 Body;       // main body center and radius
uniform vec4 Moon;       // ring-plane screen coordinates, view depth, and apparent radius in planet radii
uniform vec4 BodyMix;
uniform vec4 BodyMixExtra;
uniform vec4 BodyMixDeep;
uniform vec3 StellarMix;
uniform vec3 MainSequence;
uniform vec3 RedSupergiant;
uniform vec3 BlueSupergiant;
uniform vec3 Environment;
uniform vec4 WindowLight; // source center in view coordinates, apparent illuminance, adapted exposure
uniform vec2 BackgroundCamera; // full camera offset used when sampling cached far layers
uniform vec2 Presentation; // aperture fade and projector transmission
uniform vec4 Optics;     // field angle, nebula density, satellite visibility, reflected light
uniform vec3 Attitude;   // projector yaw, pitch, focus
uniform vec2 Visibility; // science and immersion blend
uniform vec3 Repose;     // cabin variant, lamp intensity, quiet blend
uniform vec3 ReposeEye;
uniform vec3 ReposeKey;
uniform vec4 ReposeLight; // ambient intensity, localized lamps, warmth, served drink
uniform float ReposeHover;
uniform sampler2D Plaques;
flat in int reposeObject;
in vec3 reposeNormal;
uniform vec2 Instrument; // projection power, interaction emphasis
uniform sampler2D DeepSpace;
uniform sampler2D Stars;
uniform sampler2D Nebula;
uniform sampler2D Bodies;
uniform sampler2D Glass;
uniform sampler2D Cabin;
uniform sampler2D Projector;
in vec2 uv;
in vec3 structurePosition;
in vec3 structureLocal;
flat in int structurePart;
out vec4 fragColor;

const float PI = 3.14159265;
const vec3 warm = vec3(1.0, .66, .35);
const vec3 ice = vec3(.30, .67, 1.0);
const vec3 gold = vec3(.74, .56, .34);
const vec3 cyan = vec3(.16, .57, 1.0);
const float ringTilt = .39;
const float orbitAngle = .34;
vec2 sampleWidth;
float pixel;
float filteredTerrain(vec3 q, float span, int octaves);

float hash(vec2 p) {
    vec3 q = fract(p.xyx * .1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float terrain(vec3 q, int octaves) {
    float v = 0.0;
    float weight = .55;
    for (int i = 0; i < octaves; i++) {
        v += noise(q) * weight;
        q = q * 2.09 + vec3(9.7, 2.4, 7.3);
        weight *= .48;
    }
    return v / (1.0577 * (1.0 - pow(.48, float(octaves))));
}

float inside(float d) {
    float a = pixel * .75;
    return 1.0 - smoothstep(-a, a, d);
}

float line(float d, float width) {
    float aa = .72 * pixel;
    return smoothstep(-aa,aa,d + width) - smoothstep(-aa,aa,d - width);
}

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

mat2 rotation(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, s, -s, c);
}

vec3 mapRadiance(vec3 radiance) {
    float peak = max(radiance.r, max(radiance.g, radiance.b));
    vec3 mapped = radiance / (radiance + .84);
    // Preserve hue in bright plasmas while retaining headroom for the optical core.
    return mix(mapped, radiance / (peak + .84), .29 * smoothstep(.20, 2.1, peak));
}

vec3 encodeDisplay(vec3 linear) {
    return mix(linear * 12.92, 1.055 * pow(linear, vec3(1.0 / 2.4)) - .055,
        step(vec3(.0031308), linear));
}

vec3 display(vec3 radiance) {
    return encodeDisplay(mapRadiance(max(radiance, 0.0) * WindowLight.w));
}

vec3 starField(vec2 p, float density, float seed, float threshold, float time) {
    vec2 q = p * density;
    vec2 cell = floor(q);
    float id = hash(cell + seed);
    if (id < threshold) return vec3(0);
    float magnitude = hash(cell - seed * 4.2);
    vec2 center = .17 + .66 * vec2(hash(cell + seed + 61.0), hash(cell - seed + 19.0));
    float d = length(fract(q) - center) / density;
    float size = mix(.00042, .00205, pow(magnitude, 9.0));
    float core = exp(-d * d / (size * size + pixel * pixel * .29));
    float luminous = .017 + .74 * pow(magnitude, 5.2);
    float flicker = 1.0;
    float tint = hash(cell + seed * 2.0);
    vec3 temperature = tint < .70 ? mix(vec3(.56,.72,1.0),vec3(1.0,.89,.75), tint / .70)
        : mix(vec3(1.0,.89,.75),vec3(1.0,.44,.23),(tint-.70)/.30);
    return temperature * core * luminous * flicker * size * size / (size * size + pixel * pixel * .29);
}

vec3 distantGalaxies(vec2 p) {
    vec2 a = rotation(-.42) * (p - vec2(-min(Scene.x * .32, .86), .43));
    vec2 b = rotation(.72) * (p - vec2(min(Scene.x * .16, .49), .19));
    float disc = length(a * vec2(15.5, 49.0));
    float nucleus = exp(-dot(a * vec2(32.0, 71.0), a * vec2(32.0, 71.0)));
    float lane = exp(-abs(a.y + .009 * sin(a.x * 32.0)) * 130.0);
    return vec3(.024, .019, .017) * exp(-disc) * (1.0 - .62 * lane)
        + vec3(.040, .031, .021) * nucleus
        + vec3(.018, .023, .041) * exp(-length(b * vec2(34.0, 76.0)));
}

float skyFalloff() {
    return 1.0 - .20 * smoothstep(.20, .78, length(uv - .5));
}

vec3 distantSurvey(vec2 p) {
    if (Visibility.x <= .001) return vec3(0);
    float engineering = BodyMixDeep.y;
    float magnetic = BodyMixExtra.w;
    vec2 plane = rotation(.19 - Optics.x * .47)
        * (p - vec2(-min(Scene.x * .23,.58),.55) - Camera);
    float fade = exp(-dot(plane * vec2(2.0,4.7),plane * vec2(2.0,4.7)));
    vec2 cell = plane * vec2(8.5,11.0);
    float a = line((fract(cell.x + .5) - .5) / 8.5,.00032);
    float b = line((fract(cell.y + cell.x * .48 + .5) - .5) / 11.0,.00034);
    float trace = line((fract(cell.y * .74 - cell.x * .38 + .5) - .5) / 8.0,.00027);
    float nodes = max(a * b, b * trace);
    return fade * Visibility.x * ((.022 + engineering * .06 + magnetic * .026) * Environment * (a + b + trace)
        + gold * nodes * engineering * .14);
}

vec3 nebula(vec2 p) {
    vec2 q = rotation(-Optics.x) * (p - vec2(-.15, .40) - Camera);
    vec3 gas = vec3(q * vec2(4.0, 8.0), .42 + .0015 * sin(Scene.y * .006));
    float warp = filteredTerrain(gas + 2.1, pixel * 8.0, 3);
    float flow = q.y + (warp - .5) * .30;
    float lane = exp(-pow(abs(flow) * (6.3 - 1.9 * Optics.y),2.0));
    vec2 grain = rotation((warp - .5) * .59) * vec2(q.x, flow);
    vec3 strand = vec3(grain * vec2(12.0,37.0), gas.z);
    float medium = filteredTerrain(strand, pixel * 44.0, 3);
    float fine = filteredTerrain(strand * 2.28 + medium * 1.9, pixel * 100.0, Scene.z > 0.0 ? 3 : 2);
    float lanes = 1.0 - abs(2.0 * medium - 1.0);
    float density = smoothstep(.48,.82,lanes * .62 + warp * .25 + fine * .13);
    float dust = filteredTerrain(gas * 2.8 + vec3(fine * .7,.2,0), pixel * 25.0, 3);
    float extinction = mix(.23,1.0,smoothstep(.34,.68,dust));
    vec3 litGas = mix(Environment * vec3(.61,.49,.72),
        mix(vec3(.15,.19,.30), Environment * .69,.54), smoothstep(.31,.69, fine));
    vec3 sky = lane * density * extinction * litGas * (.022 + .085 * Optics.y);
    if (BodyMixDeep.x > .005) {
        float ridge = smoothstep(.47,.76,medium + .26 * fine - .20 * dust);
        sky += BodyMixDeep.x * lane * ridge * ridge * extinction
            * mix(vec3(.12,.035,.089),vec3(.027,.079,.17), warp);
    }
    return sky * skyFalloff();
}

vec3 stars(vec2 p) {
    vec2 q = rotation(-.42) * (p - vec2(-.15, .40));
    float lane = exp(-q.y * q.y * 31.0);
    float cluster = terrain(vec3(q * vec2(3.0, 9.0), .42), 2);
    vec3 sky = starField(p, 63.0, 245.3, .89 - .13 * lane * cluster, Scene.y);
    sky += starField(p, 24.0, 327.7, .95, Scene.y);
    if (Scene.z >= 2.0) sky += starField(p, 131.0, 41.1, .94 - .14 * lane, Scene.y) * .25;
    vec2 beacon = p - vec2(-min(Scene.x * .27, .78), .38);
    float distanceToStar = length(beacon);
    vec3 beaconColor = vec3(.84,.75,.63);
    sky += beaconColor * (.014 * exp(-distanceToStar * 23.0) + .09 * exp(-distanceToStar * 109.0)
        + 1.7 * exp(-distanceToStar * 800.0));
    sky += warm * .11 * exp(-abs(beacon.x) * 58.0 - abs(beacon.y) * 1300.0);
    return sky * skyFalloff();
}

vec3 spin(vec3 n, float t) {
    n.xz = rotation(t) * n.xz;
    return n;
}

float filteredTerrain(vec3 q, float span, int octaves) {
    float value = 0.5;
    float weight = .54;
    for (int i = 0; i < octaves && span < 1.0; i++) {
        value += (noise(q) - .5) * weight * (1.0 - smoothstep(.34, 1.0, span));
        q = q * 2.09 + vec3(9.7, 2.4, 7.3);
        span *= 2.09;
        weight *= .47;
    }
    return value;
}

float filteredWave(float phase, float span) {
    return sin(phase) * (1.0 - smoothstep(1.2, 5.6, span));
}

vec3 bodySurface(vec3 normal, vec3 light, int kind, float time, float ndl, float footprint) {
    bool gas = kind == 1 || kind == 2 || kind == 5;
    vec3 axis = normal;
    axis.xy = rotation(gas ? -.26 : -.12) * axis.xy;
    float jetSpeed = .052 + .030 * cos(axis.y * 11.0) + .028 * (1.0 - axis.y * axis.y);
    vec3 n = spin(axis, time * (gas ? jetSpeed : .027 + .009 * float(kind)));
    int detail = int(Scene.z);
    float sphereSpan = footprint / max(sqrt(footprint), normal.z);
    float broad = filteredTerrain(n * 4.1 + vec3(11.0, 0, 0), sphereSpan * 4.1, 4);
    float sharp = filteredTerrain(n * 24.0, sphereSpan * 24.0, 2 + detail / 2);
    vec3 material;
    if (kind == 0) {
        float land = smoothstep(.45, .49, broad);
        float coast = smoothstep(.38, .47, broad) * (1.0 - land);
        material = mix(vec3(.015,.061,.110), vec3(.035,.129,.148), coast);
        vec3 soil = mix(vec3(.12,.22,.13), vec3(.43,.32,.16), smoothstep(.54,.78,broad));
        material = mix(material, soil * (.7 + .65 * sharp), land);
        material = mix(material, vec3(.61,.75,.84), smoothstep(.83,.98,abs(n.y) + .10 * sharp));
        vec3 cloudNormal = spin(normal, time * .041);
        vec3 wind = cloudNormal * vec3(7.0, 9.0, 7.0);
        float curl = filteredTerrain(wind * .57 + vec3(6.2,1.0,3.8), sphereSpan * 5.2, 3);
        float clouds = filteredTerrain(wind + vec3(curl * 2.5, curl * 3.5, curl * 1.9),
            sphereSpan * 9.0, 3 + detail / 2);
        material *= 1.0 - .22 * smoothstep(.53, .68, clouds + .035);
        material = mix(material, vec3(.60,.71,.79), smoothstep(.50,.72,clouds) * .88);
        vec3 reflected = reflect(-light, normal);
        material += vec3(.46,.36,.26) * pow(max(0.0,reflected.z), 53.0) * (1.0 - land);
    } else if (kind == 1 || kind == 2 || kind == 5) {
        float turbulence = filteredTerrain(n * vec3(5.2, 17.0, 5.2), sphereSpan * 17.0, 3);
        float jet = n.y + .16 * (broad - .5) + .079 * (turbulence - .5);
        float ribbon = .48 + .24 * filteredWave(jet * 29.0 + broad * 7.0, sphereSpan * 29.0)
            + .17 * filteredWave(jet * 61.0 + turbulence * 8.0, sphereSpan * 61.0);
        ribbon += .18 * (turbulence - .5) + .044 * filteredWave(jet * 123.0 + sharp * 6.0, sphereSpan * 123.0);
        vec3 dark = kind == 2 ? vec3(.045,.16,.27) : kind == 5 ? vec3(.23,.17,.12) : vec3(.26,.12,.072);
        vec3 pale = kind == 2 ? vec3(.34,.60,.67) : kind == 5 ? vec3(.68,.53,.33) : vec3(.69,.45,.25);
        material = mix(dark,pale,clamp(ribbon,0.0,1.0)) * (.70 + .55 * broad);
        vec3 vortex = spin(axis, time * .077);
        vec2 local = (vortex.xy - vec2(.28, kind == 2 ? -.25 : .21)) * vec2(4.8, 12.0);
        float distance = length(local);
        float spiral = atan(local.y, local.x + .00001) + distance * 4.8;
        float storm = (1.0 - smoothstep(.32, 1.0, distance)) * smoothstep(-.14,.21,vortex.z);
        float wall = .53 + .28 * filteredWave(spiral * 2.0, sphereSpan * 29.0) + .18 * turbulence;
        vec3 eye = pale * (kind == 2 ? vec3(.52,.76,1.1) : vec3(1.05,.56,.39));
        material = mix(material, mix(eye * .44, eye, wall), storm * .86);
    } else {
        vec3 cells = n * 8.0;
        vec3 cell = floor(cells);
        float craterSeed = hash(cell.xy + cell.z * 71.0);
        vec3 delta = fract(cells) - vec3(.5, .5, .5);
        float crater = exp(-dot(delta, delta) * 18.0) * step(.46,craterSeed);
        float roughness = .59 + .60 * broad + .34 * sharp - .41 * crater;
        material = (kind == 3 ? vec3(.34,.29,.24) : vec3(.22,.40,.49)) * roughness;
        if (kind == 4) {
            float crack = abs(sin(13.0 * n.x + 8.0 * n.z + 5.3 * broad));
            material = mix(material, vec3(.085,.16,.22), (1.0 - smoothstep(.025,.143,crack)) * .52);
            material += vec3(.43,.50,.53) * smoothstep(.57,.77,sharp);
        }
    }
    return material * (vec3(.018,.030,.052) + vec3(1.0,.88,.73) * pow(max(ndl, 0.0), .83));
}

vec4 over(vec4 front, vec4 back) {
    return front + back * (1.0 - front.a);
}

vec4 layer(vec3 color, float opacity) {
    return vec4(color * opacity, opacity);
}

vec3 planetaryLight() {
    return normalize(vec3(-.87 + .68 * Optics.x, -.52, .43));
}

float ringDepthAt(float y) {
    return y * sqrt(1.0 / (ringTilt * ringTilt) - 1.0);
}

float ringDensity(float radius, float span) {
    float edge = smoothstep(1.19 - span, 1.25 + span, radius)
        * (1.0 - smoothstep(2.12 - span, 2.17 + span, radius));
    float cassini = smoothstep(.012 - span, .040 + span, abs(radius - 1.81));
    float outerGap = mix(.44, 1.0, smoothstep(.006 - span,.017 + span, abs(radius - 2.035)));
    float bands = .42 + .24 * filteredWave(radius * 51.0 + 1.5 * sin(radius * 15.0), span * 51.0)
        + .11 * filteredWave(radius * 140.0, span * 140.0) + .08 * sin(radius * 23.0);
    return edge * cassini * outerGap * (.31 + .75 * bands);
}

vec4 planet(vec2 q, int kind, float time, float footprint) {
    float d = length(q);
    if (d > 1.09 + footprint) return vec4(0);
    // Edge coverage is analytic; sample the surface inside the covered part of the pixel.
    float surfaceRadius = min(d, 1.0 - footprint * .38);
    vec2 surface = q * (surfaceRadius / max(d, .000001));
    vec3 n = vec3(surface, sqrt(max(0.0, 1.0 - dot(surface,surface))));
    vec3 sun = planetaryLight();
    float ndl = dot(n, sun);
    float dayLimb = smoothstep(-.54, .68, dot(q,sun.xy));
    vec3 atmosphere = kind == 0 ? vec3(.07,.36,.83) : kind == 2 ? vec3(.13,.57,.83)
        : kind == 3 ? vec3(0) : kind == 4 ? vec3(.03,.13,.18) : vec3(.51,.27,.12);
    float altitude = max(0.0, d - 1.0);
    float scatter = dayLimb * (.25 * exp(-altitude * 82.0) + .085 * exp(-altitude * 138.0));
    vec4 back = kind == 3 ? vec4(0) :
        layer(atmosphere, scatter * .43 * (1.0 - smoothstep(1.085 - footprint, 1.085 + footprint, d)));
    float disk = 1.0 - smoothstep(1.0 - footprint * .75, 1.0 + footprint * .75, d);
    if (disk > 0.0) {
        vec3 color = bodySurface(n, sun, kind, time, ndl, footprint);
        color += atmosphere * scatter * pow(1.0 - n.z, 1.8) * .76;
        if (kind == 5) {
            vec3 local = vec3(rotation(-orbitAngle) * n.xy, n.z);
            vec3 ray = vec3(rotation(-orbitAngle) * sun.xy, sun.z);
            vec3 planeNormal = normalize(vec3(0.0, -ringDepthAt(1.0), 1.0));
            float denominator = dot(ray, planeNormal);
            float t = -dot(local, planeNormal) / (denominator < 0.0 ? min(-.008, denominator) : max(.008, denominator));
            vec3 crossing = local + max(0.0, t) * ray;
            float shadow = ringDensity(length(crossing), footprint * 3.0 + .012);
            color *= 1.0 - .66 * shadow * smoothstep(.001,.07,t) * smoothstep(-.03,.14,ndl);
        }
        back = over(layer(color, disk), back);
    }
    return back;
}

vec4 ringSurface(vec2 ring, float weight) {
    if (weight <= 0.0) return vec4(0);
    vec2 plane = ring / vec2(1,ringTilt);
    float r = length(plane);
    float span = pixel / Body.z * length(plane / vec2(1,ringTilt)) / max(r, .01);
    if (r < 1.18 - span || r > 2.18 + span) return vec4(0);
    float density = ringDensity(r, span);
    vec3 position = vec3(rotation(orbitAngle) * ring, ringDepthAt(ring.y));
    vec3 light = planetaryLight();
    float clearance = length(position + max(0.0, -dot(position, light)) * light);
    float shadow = mix(.14, 1.0, smoothstep(.94, 1.06, clearance));
    float forward = .37 + .63 * pow(1.0 - light.z, 1.6);
    float opacity = 1.0 - exp(-density * 1.48);
    vec3 dust = mix(vec3(.26,.22,.18), vec3(.69,.56,.39), smoothstep(1.26,1.95,r));
    return layer(dust * (shadow * (.38 + forward) * (.70 + density * .45)), weight * opacity);
}

float softBand(float distanceToCenter, float width, float antialias) {
    return 1.0 - smoothstep(width - antialias, width + antialias, abs(distanceToCenter));
}

vec4 stellarObject(vec2 q, float aa, int kind) {
    const float radii[5] = float[5](.38, .47, .61, .81, .74);
    const float strengths[5] = float[5](1.54, 1.44, 1.67, 1.15, 2.90);
    const float reaches[5] = float[5](.78, .64, .48, .57, .90);
    float core = radii[kind];
    float clock = Scene.y;
    float r = length(q);
    vec2 direction = q / max(r,.00001);
    bool giant = kind == 3;
    bool wind = kind == 4;
    float outerCell = giant ? filteredTerrain(vec3(direction * 3.4, clock * .008), aa * 4.0, 2) : .5;
    core *= 1.0 + (outerCell - .5) * .132;
    float altitude = max(0.0, r - core);
    float angle = atan(q.y, q.x + .00001);
    vec3 spectrum = kind == 0 ? vec3(1,.59,.29) : kind == 1 ? vec3(.37,.62,1.0)
        : kind == 2 ? mix(MainSequence,vec3(1.0,.98,.93),.82)
        : giant ? mix(RedSupergiant,vec3(1.0,.18,.046),.56)
        : mix(BlueSupergiant,vec3(.28,.55,1.0),.46);
    float limb = softBand(r - core - .004, giant ? .016 : .008, aa);
    float cells = giant ? 3.6 : wind ? 9.0 : 6.4;
    float active = smoothstep(.36,.78,filteredTerrain(vec3(direction * cells, kind + clock * .018), aa * cells, 2));
    float fieldAngle = angle + altitude * (wind ? 1.6 : .55) * sin(2.0 * angle + .8);
    vec2 flow = vec2(cos(fieldAngle),sin(fieldAngle));
    float filament = filteredTerrain(vec3(flow * (wind ? 13.0 : 7.5), .41 + clock * .023), aa * 13.0, 2);
    float corona = exp(-altitude * (8.0 - 3.5 * active) / reaches[kind])
        * (.035 + .24 * active * smoothstep(.29,.72,filament));
    float activity = .0;
    if (wind) {
        float jet = pow(max(0.0, .5 + .5 * filteredWave(fieldAngle * 11.0, aa * 18.0)), 4.0);
        activity = (.055 + .19 * jet * active) * exp(-altitude * 5.2)
            * mix(.42,1.0,smoothstep(.23,.78,filament));
    } else if (giant) {
        float plume = smoothstep(.48,.72,outerCell + .18 * filament);
        activity = .24 * plume * exp(-altitude * (8.4 - 4.5 * plume));
    } else {
        float siteAngle = kind == 2 ? -.90 : -.57;
        vec2 site = vec2(cos(siteAngle),sin(siteAngle));
        vec2 local = vec2(dot(q,vec2(-site.y,site.x)), dot(q,site) - core);
        float loop = length((local - vec2(.016,.014)) / vec2(.083,.064)) - 1.0;
        activity = softBand(loop,.075,aa * 15.0) * smoothstep(-.010,.028,local.y) * .32;
        float burst = pow(max(0.0, sin(clock * .32 + 1.1 + float(kind))), 16.0) * exp(-abs(local.x) * 40.0);
        activity += burst * exp(-altitude * 7.0) * smoothstep(-.02,.06,local.y) * .48;
    }
    if (kind == 1) {
        vec2 field = rotation(-.40) * q;
        float dipole = abs(field.y + .21 * field.x * field.x * sign(field.y));
        activity += exp(-dipole * 9.0 - altitude * 5.5) * (.08 + .41 * active);
        if (Visibility.x > .001) {
            for (int j = 0; j < 3; ++j) {
                float width = .14 + .07 * float(j);
                float oval = length(field / vec2(core + .17 + .18 * float(j),width)) - 1.0;
                activity += softBand(oval,.008,aa / width) * Visibility.x * .09;
            }
        }
    }
    float envelope = 1.0 - smoothstep(core + reaches[kind] * .70, core + reaches[kind] * 1.20, r);
    float chromosphere = limb * (.046 + .12 * active);
    vec3 outer = wind ? vec3(.20,.47,1.0) : giant ? spectrum * vec3(.90,.55,.41) : spectrum;
    vec4 halo = layer(outer, envelope * clamp(chromosphere + corona + activity + .055 * exp(-altitude * 6.5),0.0,.82));
    float disk = 1.0 - smoothstep(core - aa, core + aa, r);
    if (disk <= 0.0) return halo;
    vec2 surface = direction * min(r / core, 1.0 - aa / core * .35);
    vec3 n = vec3(surface, sqrt(max(0.0,1.0 - dot(surface,surface))));
    float footprint = aa / (core * max(n.z, sqrt(aa / core)));
    vec3 advected = spin(n, clock * (giant ? .011 : .032) + n.y * (wind ? .42 : .14));
    float convection = filteredTerrain(advected * (giant ? 3.4 : wind ? 7.8 : 12.6), footprint * cells, 3);
    float turbulence = filteredTerrain(advected * (giant ? 13.0 : 24.0) + convection * 2.8, footprint * 24.0, 2);
    float detail = filteredTerrain(advected * (wind ? 74.0 : 53.0) + turbulence, footprint * 62.0, 1);
    float granulation = (Scene.z > 0.0 ? .24 : .13) * (detail - .5);
    float cellsContrast = giant ? (convection - .5) * 1.36 + (turbulence - .5) * .22
        : wind ? (convection - .5) * .37 + (turbulence - .5) * .24
        : (convection - .5) * .67 + (turbulence - .5) * .58;
    float mask = smoothstep(.52,.74,convection + (turbulence -.5) * .26);
    float spots = kind == 2 ? .43 * mask : giant ? .16 * mask : .05 * mask;
    float center = .40 + .60 * pow(n.z, giant ? .64 : wind ? .72 : .53);
    float flux = strengths[kind] * center * max(.22, .76 + cellsContrast + granulation - spots);
    vec3 hot = mix(spectrum, giant ? vec3(1.0,.47,.13) : wind ? vec3(.94,.98,1.0) : vec3(1.0,.99,.96),
        giant ? smoothstep(.47,.83,convection) * .57 : wind ? .31 + n.z * .42 + turbulence * .13 : .39);
    if (Repose.x > .5) {
        float edgeGlow = pow(1.0 - n.z, 4.0) * (.075 + .17 * active);
        flux = flux * (.68 + .20 * turbulence) + edgeGlow;
        hot = mix(hot,spectrum,.27 + .32*edgeGlow);
    }
    return over(layer(hot * flux, disk), halo);
}

vec4 megastructure(vec2 q, float aa, float clock) {
    vec4 structure = vec4(0);
    float core = length(q);
    vec3 brass = vec3(.58, .28, .077);
    for (int j = 0; j < 3; ++j) {
        float n = float(j);
        vec2 deck = rotation(-.33 + (n - 1.0) * .76) * q;
        float tilt = .30 + n * .10;
        vec2 local = deck / vec2(1.0, tilt);
        float radius = .78 + .29 * n;
        float d = length(local) - radius;
        float angle = atan(local.y, local.x + .00001);
        float segments = abs(fract(angle * 4.77465 + .5) - .5);
        float panel = softBand(d, .041, aa / tilt) * smoothstep(.026, .10, segments);
        float inner = softBand(d + .055, .009, aa / tilt);
        float rim = softBand(d - .043, .010, aa / tilt);
        float beam = softBand(d - .005, .008, aa / tilt);
        float bit = .62 + .38 * cos(angle * 9.0 - clock * .63 + n);
        float braces = softBand(d + .12, .16, aa / tilt) * (1.0 - smoothstep(.026,.075,segments));
        float silver = max(0.0, .4 + .55 * cos(angle + .87));
        float behind = 1.0 - step(deck.y, 0.0) * (1.0 - smoothstep(.29 - aa,.29 + aa,core));
        vec4 plate = layer(vec3(.018,.027,.045) + silver * vec3(.11,.15,.19),
            behind * max(panel, .88 * braces));
        vec4 light = layer(brass * (.63 + silver) + gold * bit * .95,
            behind * clamp(rim * .64 + inner * .32 + beam * panel * .55, 0.0, 1.0));
        structure = over(over(light, plate), structure);
    }
    float hull = softBand(core - .22, .066, aa);
    float source = exp(-core * 9.0);
    float grid = softBand(q.x, .012, aa) + softBand(q.y, .012, aa);
    return over(structure, layer(vec3(.18,.54,.94) * (source * 2.6 + .08),
        clamp(hull * .69 + source + grid * exp(-core * 3.0) * .28, 0.0, 1.0)));
}

vec4 horizonObject(vec2 q, float aa, bool whiteHole) {
    vec2 ray = rotation(-.34) * q;
    float horizon = .444;
    float r = length(q);
    float diskRadius = length(ray / vec2(1.0,.23));
    float bandWidth = aa * 3.8;
    float lanes = smoothstep(.47, .64, diskRadius) * (1.0 - smoothstep(1.26, 1.73, diskRadius));
    float spokes = .61 + .25 * filteredWave(diskRadius * 70.0 - Scene.y * .51, bandWidth * 70.0);
    float arc = softBand(length(vec2(ray.x, ray.y * 1.19)) - .57, .052, aa);
    float bright = .56 + .44 * smoothstep(-.7,.8,-ray.x);
    vec3 energy = whiteHole ? vec3(.47,1.03,1.85) : vec3(1.48,.42,.078);
    float disk = 1.0 - smoothstep(horizon - aa, horizon + aa, r);
    float radiance = exp(-max(0.0, r - horizon) * 7.8) * .26;
    float jet = whiteHole ? exp(-abs(ray.x) * 13.0 - abs(ray.y) * 4.2) * .61 : 0.0;
    vec4 halo = layer(energy, clamp(arc * bright * .72 + radiance + jet, 0.0, .91));
    vec4 center = layer(whiteHole ? energy * (1.42 + 1.7 * (1.0 - r / horizon)) : vec3(.0005), disk);
    vec4 flow = layer(energy * (.57 + .76 * bright), lanes * (spokes + .07) * (ray.y > 0.0 ? 1.0 : 1.0 - disk));
    return over(flow, over(center, halo));
}

vec4 celestial(vec2 p) {
    vec2 q = (p - Body.xy) / Body.z;
    if (dot(q,q) > 7.0) return vec4(0);
    vec4 body = vec4(0);
    float footprint = pixel / Body.z;
    if (dot(q, q) < (1.09 + footprint) * (1.09 + footprint)) {
        for (int kind = 0; kind < 6; kind++) {
            float weight = kind < 4 ? BodyMix[kind] : BodyMixExtra[kind - 4];
            if (weight > .001) body += weight * planet(q, kind, Scene.y, footprint);
        }
    }
    vec2 ring = rotation(-orbitAngle) * q;
    vec4 dust = ringSurface(ring, BodyMixExtra.y);
    float ringDepth = ringDepthAt(ring.y);
    float bodyDepth = sqrt(max(0.0, 1.0 - dot(q, q)));
    vec2 satelliteUV = (q - rotation(orbitAngle) * Moon.xy) / Moon.w;
    vec4 satellite = Optics.z > .001
        ? Optics.z * planet(satelliteUV, 3, Scene.y * .46, footprint / Moon.w) : vec4(0);
    float moonDepth = Moon.z + Moon.w * sqrt(max(0.0, 1.0 - dot(satelliteUV, satelliteUV)));
    // The moon's inclined orbit stays outside the rings in 3D. Compare depth only where
    // objects overlap in projection; swapping non-overlapping layers cannot change a pixel.
    vec4 planets = ringDepth >= bodyDepth ? over(dust, body) : over(body, dust);
    if (moonDepth >= max(ringDepth, bodyDepth)) planets = over(satellite, planets);
    else if (moonDepth <= min(ringDepth, bodyDepth)) planets = over(planets, satellite);
    else planets = ringDepth >= bodyDepth ? over(dust, over(satellite, body)) : over(body, over(satellite, dust));
    if (dot(q,q) > 3.8) return planets;
    if (BodyMixExtra.z > .001) planets += BodyMixExtra.z * stellarObject(q, footprint, 0);
    if (BodyMixExtra.w > .001) planets += BodyMixExtra.w * stellarObject(q, footprint, 1);
    for (int i = 0; i < 3; ++i) {
        if (StellarMix[i] > .001) planets += StellarMix[i] * stellarObject(q, footprint, i + 2);
    }
    if (BodyMixDeep.y > .001) planets += BodyMixDeep.y * megastructure(q, footprint, Scene.y);
    if (BodyMixDeep.z > .001) planets += BodyMixDeep.z * horizonObject(q, footprint, false);
    if (BodyMixDeep.w > .001) planets += BodyMixDeep.w * horizonObject(q, footprint, true);
    if (Visibility.x > .001 && BodyMixDeep.x < .9) {
        float frame = softBand(length(q) - 1.23,.006, footprint);
        float bearing = max(1.0-smoothstep(.048,.10,abs(q.x)),1.0-smoothstep(.048,.10,abs(q.y)));
        float mask = Visibility.x * .22 * frame * bearing;
        planets = over(layer(vec3(.26,.68,.79),mask),planets);
    }
    return vec4(planets.rgb, min(1.0, planets.a));
}

// Linear reflectance, metalness, roughness, brush stretch, bounced light and emission.
struct CabinMaterial {
    vec3 base;
    float metalness;
    float roughness;
    float brush;
    float bounce;
    float emission;
};
const CabinMaterial obsidian = CabinMaterial(vec3(.038,.053,.075), .86,.43,.65,.58,0.0);
const CabinMaterial phaseAlloy = CabinMaterial(vec3(.21,.25,.30), .92,.31,.82,.75,0.0);
const CabinMaterial conduitAlloy = CabinMaterial(vec3(.34,.24,.15), .88,.36,.62,.43,0.0);
const CabinMaterial fieldAlloy = CabinMaterial(vec3(.019,.035,.061), .03,.15,.12,.82,0.0);
const CabinMaterial deckAlloy = CabinMaterial(vec3(.052,.058,.066), .08,.62,.25,.27,0.0);
const CabinMaterial crystal = CabinMaterial(vec3(.022,.095,.14), .08,.25,.36,.71,.034);

vec3 atmosphericLight() {
    vec3 stellar = mix(MainSequence,vec3(1.0,.98,.93),.68) * StellarMix.x
        + mix(RedSupergiant,vec3(1.0,.19,.07),.42) * StellarMix.y
        + mix(BlueSupergiant,vec3(.31,.55,1.0),.38) * StellarMix.z;
    float weight = dot(StellarMix,vec3(1));
    return mix(mix(vec3(.66,.73,.87),Environment,.58),stellar / max(weight,.001),weight);
}

vec3 windowDirection() {
    vec2 position = vec2((uv.x - .5) * Scene.x, uv.y);
    return normalize(vec3((WindowLight.xy - position) * vec2(.80,.97), .43));
}

vec3 shadeAlloy(CabinMaterial material, vec2 grainUV, vec3 n, vec3 tangent) {
    vec3 key = windowDirection();
    vec3 axis = normalize(vec3(tangent.xy, .12));
    vec2 brushUV = vec2(dot(grainUV,axis.xy), dot(grainUV,vec2(-axis.y,axis.x)));
    float grainFilter = material.brush * (1.0 - smoothstep(.0012,.0043,pixel));
    float grain = grainFilter > .004 ? (noise(vec3(brushUV * vec2(18.0,156.0),.3)) - .5) * grainFilter : 0.0;
    float roughness = clamp(material.roughness + grain * .12, .14, .76);
    vec3 reflected = reflect(vec3(0,0,-1),n);
    float specular = pow(max(0.0,dot(reflected,key)), mix(35.0,5.0,roughness))
        * exp(-abs(dot(reflected - key, axis)) * (7.0 - material.brush * 5.2));
    float reflectedWindow = exp(-abs(reflected.y - key.y * .60) * (6.0 - 4.0 * roughness))
        * smoothstep(-.74,.72,dot(key,reflected));
    float highlight = specular * (.86 + .17 * grain) + reflectedWindow * material.bounce * .16;
    vec3 tint = atmosphericLight();
    vec3 fresnel = mix(vec3(.036),material.base,material.metalness);
    float occlusion = .47 + .53 * smoothstep(-.68,.45,n.y);
    vec3 diffuse = material.base * (.16 + .26 * (1.0 - material.metalness)) * occlusion;
    diffuse += material.base * mix(tint,vec3(.70),.43) * max(0.0,dot(n,key))
        * (.085 + .36 * (1.0 - material.metalness)) * WindowLight.z;
    return diffuse + fresnel * tint * highlight * WindowLight.z + material.base * material.emission;
}

vec3 bevel(float inset, float width, vec2 direction) {
    float slope = 1.0 - smoothstep(0.0,width,max(0.0,inset));
    return normalize(vec3(direction * slope * 1.8, 1.0));
}

vec3 conduit(vec3 face, vec2 p, float d, float along, float power) {
    float gasket = line(d, .0047);
    float rim = line(abs(d) - .0039, .00082);
    float emitter = line(d, .00115);
    float transfer = .56 + .44 * smoothstep(.1,.79,sin(along * 27.0 - Scene.y * 1.42));
    face = mix(face, vec3(.0025,.0033,.0051), gasket * .96);
    face += shadeAlloy(conduitAlloy, p, vec3(.22,-.48,.85),vec3(1,0,0)) * rim * .69;
    return face + gold * (.030 + .048 * transfer) * power * emitter
        + gold * .004 * power * exp(-abs(d) * 212.0);
}

vec4 solidStructure() {
    vec3 normal = normalize(cross(dFdy(structurePosition), dFdx(structurePosition)));
    vec2 grain = structurePosition.xy;
    int part = structurePart;
    bool spacer = part == 3;
    float section = part == 0 ? structureLocal.y : part == 1 ? structureLocal.x : structureLocal.z;
    float bevelMix = smoothstep(.31,.50,abs(section)) * .57;
    normal = normalize(mix(normal, vec3(0,-.44,.90), bevelMix));
    vec3 tangent = part == 1 ? vec3(.13,1.0,0.0) : vec3(1.0,0.0,0.0);
    CabinMaterial metalType = part == 4 ? phaseAlloy : obsidian;
    vec3 metal = shadeAlloy(metalType, grain, normal, tangent);
    float rolledEdge = smoothstep(.31,.50,abs(section));
    metal += shadeAlloy(phaseAlloy, grain, normal, tangent) * rolledEdge * .26;
    if (part == 1) {
        float bracket = line(structurePosition.y - .78,.0026)
            + line(structurePosition.y - .34,.0026);
        metal *= 1.0 - .49 * bracket;
    }
    if (spacer) {
        float radialWall = 1.0 - smoothstep(.02,.18,.5 - abs(structureLocal.y));
        metal = conduit(metal, grain, structureLocal.z * .018, grain.x * 4.5, Instrument.x * radialWall);
    }
    return vec4(metal,1.0);
}

#moj_import <gt_shanhai:repose_cabin.glsl>

vec4 glazing(vec2 p) {
    vec2 q = p - .79 * Camera;
    float x = q.x / (Scene.x * .5);
    float side = abs(x);
    float sill = .879 - .146 * side * side;
    float height = q.y - sill;
    vec3 source = atmosphericLight();
    float fresnel = pow(clamp(side,0.0,1.0),3.4);
    float windowEdge = exp(-abs(height + .022) * 73.0);
    float direction = abs(.75 * WindowLight.x - q.x - (q.y - .55) * .22);
    float specular = exp(-direction * 11.0) * pow(clamp(side + .12,0.0,1.0),2.0);
    float reflected = (.005 + .067 * fresnel) * windowEdge + .031 * specular * WindowLight.z;
    vec4 pane = layer(source * .19, min(.10,reflected) * inside(height));
    float gasket = line(height + .030,.0032);
    vec3 lip = shadeAlloy(fieldAlloy,q,bevel(height + .032,.005,vec2(x,-.9)),vec3(1,0,0));
    return over(layer(lip + source * specular * .031, gasket),pane);
}

vec3 armoredFloor(vec2 q, float x, float sill) {
    float depth = clamp((q.y - sill) / max(.031, 1.0 - sill), 0.0, 1.23);
    float u = x / (.52 + 1.08 * depth);
    float inset = abs(u) - .40;
    float seam = min(abs(inset) * .61, abs(depth - .56) * .10 * smoothstep(.19,.48,abs(u)));
    // The center passage stays continuous. The deck seams converge at its window sill.
    vec3 n = normalize(vec3(.07 * x,-.76,.58));
    vec3 base = shadeAlloy(deckAlloy, vec2(u,depth * .17),n,vec3(0,1,0));
    base *= .61 + .39 * smoothstep(.001,.0042,seam);
    float passage = (1.0 - smoothstep(-.017,.021,inset)) * .15;
    base *= .87 + passage;
    float recess = exp(-dot((q - vec2(0,.899)) * vec2(6.0,61.0), (q - vec2(0,.899)) * vec2(6.0,61.0)));
    float mask = .25 + .75 * smoothstep(.0,.29,depth);
    vec3 source = atmosphericLight();
    float bounce = exp(-abs(q.x - WindowLight.x * .34) * 5.0 - abs(depth - .16) * 2.60);
    base = base * (1.0 - .73 * recess) + source * .020 * bounce * WindowLight.z * mask;
    return base + source * .012 * exp(-abs(q.x) * 9.2 - abs(q.y-.926)*35.0) * Instrument.x;
}

vec4 cabin(vec2 p) {
    vec2 q = p - Camera;
    float x = q.x / (Scene.x * .5);
    float side = abs(x);
    float bend = min(side,1.06);
    float arch = .105 + .125 * bend * bend + .16 * bend * bend * bend * bend;
    float curve = (q.y - .28) * 3.2;
    float edge = .968 - .092 * exp(-curve * curve) - .08 * smoothstep(.54,.89,q.y);
    float beam = q.y - arch;
    float post = (edge - side) * min(.88,Scene.x * .5);
    float frame = min(beam,post);
    float sill = .879 - .146 * side * side;
    vec4 paint = vec4(0);
    vec3 source = atmosphericLight();
    if (q.y > sill - .027) {
        float rise = q.y - sill;
        float lip = inside(-rise - .020) * inside(rise - .006);
        vec3 threshold = shadeAlloy(phaseAlloy,q,bevel(.012-abs(rise+.006),.009,vec2(x,-1)),vec3(1,0,0));
        paint = layer(armoredFloor(q,x,sill),inside(-rise));
        paint = over(layer(threshold * (.30 + .70 * smoothstep(-.017,-.006,rise)),lip),paint);
    }
    if (frame < .025) {
        float face = smoothstep(-.067,-.008,frame);
        float corner = smoothstep(-.035,.035,beam - post);
        vec2 n = normalize(mix(vec2(x*.52,-.94),vec2(sign(x),.29),corner));
        vec2 tangent = vec2(-n.y,n.x);
        vec3 skin = shadeAlloy(obsidian, q, bevel(-frame,.075,-n),vec3(tangent,0));
        vec3 shoulder = shadeAlloy(phaseAlloy, q, bevel(abs(frame+.010),.015,n),vec3(tangent,0));
        // Contact shadows follow the window reveal, while the structural metal faces the incoming light.
        skin = mix(skin * (.57 + .43 * face), shoulder * .64, line(frame + .010,.010));
        skin += source * WindowLight.z * .019 * exp(-abs(frame+.003)*155.0);
        float vault = q.y - .036 - .072 * side * side - .094 * pow(side,4.0);
        float seam = mix(vault,post + .054,corner);
        skin *= 1.0 - .74 * line(seam - .011,.0038);
        float liner = line(seam + .008,.015) * (1.0 - .48 * corner);
        skin = mix(skin,shadeAlloy(deckAlloy,q,bevel(.014-abs(seam+.008),.011,n),vec3(tangent,0)),liner);
        float access = inside(roundedBox(vec2(post+.030,q.y-.57),vec2(.024,.109),.015)) * corner;
        skin *= 1.0 - .67 * access;
        float hatch = inside(roundedBox(vec2(post+.028,q.y-.57),vec2(.019,.098),.013)) * access;
        skin = mix(skin,shadeAlloy(deckAlloy,q,vec3(n*.44,.898),vec3(tangent,0)),hatch * .82);
        float marker = line(frame+.035,.00155) * smoothstep(.20,.37,side) * (1.0-smoothstep(.57,.69,side)) * (1.0-corner);
        skin += vec3(.10,.18,.25) * marker * (.16 + .56 * Instrument.x);
        paint = over(layer(skin,inside(frame)),paint);
        float occlusion = smoothstep(-.003,.002,frame) * exp(-max(0.0,frame) * 102.0) * .39;
        paint = over(paint,layer(vec3(.002,.004,.008),occlusion));
    }
    float scale = max(.64,min(1.0,Scene.x * 1.10));
    vec2 badgeUV = (q - vec2(0,.057)) / vec2(scale,1.0);
    float badge = roundedBox(badgeUV,vec2(.085,.025),.008);
    float backing = inside(roundedBox(badgeUV - vec2(0,.005),vec2(.088,.028),.009));
    paint = over(layer(vec3(.004,.006,.010),backing * .89),paint);
    if (badge < pixel) {
        vec2 normal = normalize(badgeUV * vec2(.55,1.0) + vec2(.00001));
        vec3 plaque = shadeAlloy(conduitAlloy,badgeUV,bevel(-badge,.007,normal),vec3(1,0,0));
        plaque = mix(plaque,plaque * .55,inside(badge+.008));
        plaque += source * (.004 + .015 * Instrument.y);
        paint = over(layer(plaque,inside(badge)),paint);
    }
    return paint;
}

float ellipseDistance(vec2 point, vec2 size) {
    return (length(point / size) - 1.0) * size.y;
}

vec4 projector(vec2 p) {
    vec2 q = p - Camera;
    float scale = min(1.0, Scene.x * 1.15);
    q.x /= scale;
    if (q.y < .555 || q.y > .947 || abs(q.x) > .185) return vec4(0);
    float power = Instrument.x * Presentation.y;
    float focus = max(0.0, Attitude.z);
    vec3 holo = mix(vec3(.25,.54,.72),atmosphericLight() * .78,.15);
    vec2 foot = q - vec2(0,.899);
    float lower = roundedBox(foot,vec2(.152,.027),.013);
    float seal = roundedBox(foot,vec2(.144,.020),.011);
    vec3 support = shadeAlloy(obsidian,q,bevel(-lower,.011,vec2(foot.x*6.0,1.0)),vec3(1,0,0));
    support *= .70 + .30 * smoothstep(-.016,.0,lower);
    support = conduit(support,q,seal + .0017,foot.x * 2.5,power * .33);
    vec4 image = layer(support, inside(lower));
    float coupling = inside(roundedBox(foot+vec2(0,.026),vec2(.073,.016),.009));
    float air = exp(-abs(foot.y+.020)*167.0) * exp(-pow(abs(foot.x)/.121,4.0));
    image = over(layer(holo*.24, air*.37*power),image);
    image = over(layer(shadeAlloy(obsidian,q,vec3(.16,.39,.90),vec3(1,0,0)),coupling),image);

    vec2 crown = q - vec2(0,.871);
    float upper = ellipseDistance(crown,vec2(.137,.024));
    float lowerRim = ellipseDistance(crown - vec2(0,.012),vec2(.134,.020));
    float lensWell = ellipseDistance(crown + vec2(0,.004),vec2(.090,.015));
    float lensCore = ellipseDistance(crown + vec2(0,.006),vec2(.068,.012));
    vec3 lip = shadeAlloy(phaseAlloy,q,bevel(-lowerRim,.008,vec2(crown.x*5.4,1)),vec3(1,0,0));
    lip = conduit(lip,q,lowerRim+.003,crown.x*2.3,power);
    image = over(layer(lip,inside(lowerRim)),image);
    vec3 upperMetal = shadeAlloy(obsidian,q,bevel(-upper,.013,vec2(crown.x*5.4,-1)),vec3(1,0,0));
    upperMetal = mix(upperMetal,vec3(.0021,.004,.008),inside(lensWell));
    upperMetal += shadeAlloy(phaseAlloy,q,vec3(.24,-.50,.84),vec3(1,0,0)) * line(lensWell,.0019);
    float innerLens = inside(lensCore);
    vec3 glassKey = shadeAlloy(crystal,q,bevel(-lensCore,.008,vec2(q.x * 6,-1)),vec3(1,0,0));
    upperMetal += (glassKey + holo * (.058 + .168 * inside(lensCore+.0038))) * innerLens * (.39 + .6 * power);
    float emitterAngle = atan(crown.y * 5.3, crown.x + .00001);
    float apertures = smoothstep(.47,.78,sin(emitterAngle * 12.0)) * line(lensCore - .003,.0018);
    upperMetal += holo * apertures * (.044 + .16 * power);
    image = over(layer(upperMetal,inside(upper)),image);

    float height = .862 - q.y;
    if (height <= 0.0 || power <= .001) return image;
    float spread = .040 + height * (.35 + focus * .12);
    float cone = exp(-pow(abs(q.x) / spread, 4.0)) * (1.0 - smoothstep(.06,.29,height));
    float wall = exp(-abs(abs(q.x) - spread) * 152.0) * (1.0 - smoothstep(.063,.22,height));
    float spectrum = cone * .017 + wall * (.009 + Instrument.y * .022);

    float radius = .055 + .026 * Attitude.z;
    vec2 globe = q - vec2(0,.719);
    vec2 sphere = globe / radius;
    float r = length(sphere);
    float aa = pixel / radius;
    float starsWeight = BodyMixExtra.z + BodyMixExtra.w + dot(StellarMix,vec3(1));
    float planetWeight = max(0.0,1.0 - starsWeight - dot(BodyMixDeep,vec4(1)));
    float holesWeight = BodyMixDeep.z + BodyMixDeep.w;
    float ringWeight = BodyMixExtra.y;
    float shell = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);
    if (r < 1.07) {
        vec2 samplePoint = sphere * min(1.0, (1.0 - aa * .28) / max(r,.001));
        vec3 n = vec3(samplePoint, sqrt(max(0.0,1.0-dot(samplePoint,samplePoint))));
        n = spin(n, Scene.y * .14 + Attitude.x);
        n.yz = rotation(Attitude.y) * n.yz;
        float land = filteredTerrain(n * 4.6, aa * 4.6, 4);
        float field = filteredTerrain(n * 11.0, aa * 11.0, 3);
        float bands = .5 + .37 * filteredWave(n.y * 27.0 + 8.0 * land, aa * 28.0);
        land = mix(land,bands,clamp(BodyMix.y + BodyMix.z + ringWeight,0.0,1.0));
        float grid = softBand(sin(12.0*n.y),.042,aa*7.0)
            + softBand(sin(8.0*atan(n.x,n.z+.00001)),.05,aa*7.0);
        float limb = pow(clamp(r,0.0,1.0),6.0);
        spectrum += shell * planetWeight * (.048 + .32 * smoothstep(.43,.70,land) + .14 * min(grid,1.0) + .19 * limb);
        spectrum += shell * starsWeight * (.092 + .31 * field + .14 * limb);
        spectrum += shell * BodyMixDeep.x * smoothstep(.33,.69,field) * .36;
        spectrum += shell * BodyMixDeep.w * (.37 + .29 * field);
        vec3 farSurface = vec3(samplePoint,-sqrt(max(0.0,1.0-dot(samplePoint,samplePoint))));
        farSurface = spin(farSurface, Scene.y * .14 + Attitude.x);
        farSurface.yz = rotation(Attitude.y) * farSurface.yz;
        float back = softBand(sin(farSurface.x * 10.0 + farSurface.y * 5.0),.025,aa * 9.0);
        float strata = softBand(r - .64 -.09 * sin(n.y * 10.0 + n.z * 3.0), .018, aa);
        spectrum += shell * (planetWeight + starsWeight + BodyMixDeep.x) * (.052 * back + .076 * strata);
    }
    float orientation = .34 + Attitude.x;
    vec2 orbitUV = rotation(-orientation) * sphere;
    float inclination = clamp(.43 + .26 * sin(Attitude.y + .3),.19,.74);
    float ring = length(orbitUV / vec2(1.0,inclination));
    float front = 1.0 - shell * step(orbitUV.y,0.0) * .86;
    float band = softBand(ring - 1.38,.16,aa/inclination)
        * (1.0 - softBand(ring - 1.41,.031,aa));
    spectrum += front * band * (ringWeight * .57 + holesWeight * .70);
    spectrum += holesWeight * softBand(r-.77,.047,aa) * (.68+.26*smoothstep(-.75,.7,-orbitUV.x));
    spectrum *= 1.0 - BodyMixDeep.z * (1.0 - smoothstep(.63 - aa,.63 + aa,r)) * .84;

    for (int j = 0; j < 3; ++j) {
        float k = float(j);
        vec2 lane = rotation(-orientation + (k - 1.0) * .54) * globe;
        float tilt = clamp(.37 + .19 * sin(k * 1.2 + Attitude.y),.15,.67);
        float orbit = radius * (1.44 + .26 * k);
        float track = line(length(lane / vec2(1.0,tilt)) * tilt - orbit * tilt, .00085);
        float t = Scene.y * (.41 + k * .17) + k * 2.4 + Attitude.x;
        vec2 node = orbit * vec2(cos(t), tilt * sin(t));
        float occulted = 1.0 - shell * step(lane.y,0.0) * .79;
        float satellite = planetWeight * (1.0 - .75 * ringWeight);
        float field = BodyMixExtra.w * (k == 1.0 ? .87 : .65);
        float corona = BodyMixExtra.z * (k == 1.0 ? .39 : .22);
        spectrum += occulted * (track * (.10 * satellite + .62 * field + .55 * corona + .20 * Visibility.x * satellite)
            + inside(length(lane - node) - .0024) * satellite * .86);
    }

    vec2 engineeringView = rotation(-Attitude.x) * sphere;
    engineeringView.y /= max(.43,cos(Attitude.y));
    if (BodyMixDeep.y > .001) {
        vec4 diagram = megastructure(engineeringView,aa,Scene.y);
        spectrum += BodyMixDeep.y * (diagram.a * .57 + diagram.r * .37);
    }
    float time = Scene.y;
    float scan = exp(-abs(globe.y - .079 * sin(time * .81)) * 164.0);
    float echo = exp(-abs(globe.y - .075 * sin(time * .81 - .31)) * 140.0);
    spectrum += (scan + echo * .29) * cone * (.016 + .072 * focus + .13 * Instrument.y)
        * (1.0 - smoothstep(.014,.101,abs(globe.y)));
    for (int i = 0; i < 6 + int(Scene.z) * 3; ++i) {
        float id = float(i);
        float a = id * 2.39996 + time * (.23 + .064 * id);
        vec2 axis = vec2(cos(a),sin(a)*.63);
        float offset = hash(vec2(id,7.1));
        vec2 node = axis * radius * (.81 + .93 * offset);
        float front = mix(.39,1.0,smoothstep(-.33,.37,axis.y + .12 * sin(id)));
        spectrum += inside(length(globe - node) - (.00085 + offset * .00045)) * .26 * front;
    }
    return over(layer(holo * (.67 + .35 * Instrument.y),clamp(spectrum * power,0.0,.91)),image);
}

void main() {
    vec2 p = vec2((uv.x - .5) * Scene.x, uv.y);
    // The projected coordinates are affine. Evaluate the footprint once, before
    // any per-fragment branches, and convert it to local units where needed.
    sampleWidth = vec2(abs(dFdx(p.x)), abs(dFdy(p.y)));
    pixel = max(.00025, max(sampleWidth.x, sampleWidth.y));
    int pass = int(Scene.w);
    bool repose = Repose.x > .5;
    if (pass >= 8) fragColor = repose ? reposeFurniture() : solidStructure();
    else if (pass == 0) fragColor = vec4((vec3(.0010,.0019,.0045) + distantGalaxies(p)) * skyFalloff(), 1.0);
    else if (pass == 1) fragColor = vec4(stars(p), 0.0);
    else if (pass == 2) fragColor = vec4(nebula(p), 0.0);
    else if (pass == 3) fragColor = celestial(p);
    else if (pass == 4) fragColor = glazing(p);
    else if (pass == 5) fragColor = repose ? vec4(0.0) : cabin(p);
    else if (pass == 6) fragColor = projector(p);
    else {
        vec2 sampleUV = vec2(uv.x, 1.0 - uv.y);
        vec2 offset = BackgroundCamera * vec2(-1.0/Scene.x,1.0);
        vec4 sky = texture(DeepSpace,sampleUV + .023 * offset);
        sky.rgb += texture(Stars,sampleUV + .060 * offset).rgb + texture(Nebula,sampleUV + .157 * offset).rgb;
        sky.rgb += distantSurvey(p);
        vec4 paint = over(texture(Bodies, sampleUV), sky);
        if (repose) {
            vec4 room = texture(Cabin, sampleUV);
            vec3 skyDisplay = mapRadiance(max(paint.rgb,0.0) * WindowLight.w);
            vec3 roomDisplay = mapRadiance(max(room.rgb,0.0) / max(room.a,.001));
            vec3 opticalGlow = vec3(0.0);
            if (Scene.z >= 1.0) {
                vec2 horizontal = dFdx(sampleUV), vertical = dFdy(sampleUV);
                vec3 emit = max(texture(Cabin,sampleUV + 2.2*horizontal).rgb - vec3(1.05),0.0)
                    + max(texture(Cabin,sampleUV - 2.2*horizontal).rgb - vec3(1.05),0.0)
                    + max(texture(Cabin,sampleUV + 2.2*vertical).rgb - vec3(1.05),0.0)
                    + max(texture(Cabin,sampleUV - 2.2*vertical).rgb - vec3(1.05),0.0);
                opticalGlow = min(emit*.029,vec3(.040));
            }
            fragColor = vec4(encodeDisplay(min(vec3(1.0),mix(skyDisplay,roomDisplay,room.a)+opticalGlow)) * Presentation.x, 1.0);
            return;
        }
        paint = over(texture(Glass, sampleUV), paint);
        paint = over(texture(Cabin, sampleUV), paint);
        paint = over(texture(Projector, sampleUV), paint);
        fragColor = vec4(display(paint.rgb) * Presentation.x, 1.0);
    }
}
