#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_celestial.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D DensityAtlas;
uniform vec4 CosmicField; // Radius, layer size, atlas columns, intensity.
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform int HasSceneDepth;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform vec4 GalaxyMotion;
uniform vec4 GalaxyQuality; // Morphology, high-energy sampling, special effects, material chroma.
uniform int LinearTarget;
uniform int BoundaryClip;
uniform float PocketRadius;
uniform float LensStrength;
uniform vec4 CosmicEvent; // Local center and radius. Zero radius disables the event.
uniform vec2 CosmicActivity; // Strength and kind.
flat in vec4 centerRadius;
flat in vec4 shape;
flat in vec4 motion;
flat in vec4 emission;
flat in vec3 frameX;
flat in vec3 frameY;
flat in vec3 frameZ;
flat in vec4 coverage;
out vec4 fragColor;

// Shader IDs in OrbitalCosmicScene.Morphology, packed into shape.x.
const int TIGHT_SPIRAL = 8;
const int LOOSE_SPIRAL = 9;
const int DWARF = 10;
const int RING = 11;
const int MERGER = 12;
const int STARBURST = 13;
const int ACTIVE_NUCLEUS = 14;

vec3 unproject(vec2 ndc, float z) {
    vec4 p = ClipToLocal * vec4(ndc, z, 1.0);
    return p.xyz / p.w;
}

vec2 dustUv(vec2 cell, float layer) {
    float side = CosmicField.y, columns = CosmicField.z;
    vec2 tile = vec2(mod(layer, columns), floor(layer / columns));
    return (cell + side * tile + .5) / vec2(side * columns, side * side / columns);
}

vec2 foregroundVisibility(vec3 start, vec3 ray, float begin, float end) {
    float dt = max(0.0, end - begin) / 3.0;
    vec4 column = vec4(0.0);
    for (int i = 0; i < 3; ++i) {
        vec3 p = start + ray * (begin + (float(i) + .5) * dt);
        vec3 grid = clamp(.5 + p / (2.0 * CosmicField.x), 0.0, 1.0) * (CosmicField.y - 1.0);
        float layer = floor(grid.z);
        vec4 front = texture(DensityAtlas, dustUv(grid.xy, layer));
        vec4 back = texture(DensityAtlas, dustUv(grid.xy, min(layer + 1.0, CosmicField.y - 1.0)));
        column += mix(front, back, fract(grid.z));
    }
    column *= dt * CosmicField.w;
    float transmission = exp(-dot(column, vec4(.012, .027, .22, .042)));
    // G also carries nebula coverage. Its emission is already on the target,
    // so the farther disk must cover less of that foreground radiance.
    return transmission * vec2(1.0, exp(-2.0 * column.g));
}

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.17);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f *= f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// Form compact HII complexes only at intermittent peaks of an arm-bound
// molecular field. Independent rotated scales avoid a visible lattice.
float formation(vec2 p, float phase, float footprint) {
    vec3 u = vec3(p, phase);
    float cloud = noise(u);
    float subcloud = noise(vec3(mat2(.8, .6, -.6, .8) * p * 2.71, phase + 2.36));
    return smoothstep(.56, .84, cloud * .64 + subcloud * .36)
           * (1.0 - smoothstep(.35, 1.4, footprint));
}

// A material-space cluster: young blue stars in the cavity, a thin ionized shell,
// and an exterior molecular rim. Depth and orbital shear change all three together.
vec3 stellarAssociation(vec3 cell, float footprint) {
    vec3 id = floor(cell);
    vec3 center = .30 + .40 * vec3(hash(id + 17.3), hash(id.yzx + 38.1), hash(id.zxy - 11.4));
    vec3 delta = fract(cell) - center;
    float occupied = smoothstep(.38, .81, hash(id + 6.13));
    float r = length(delta);
    float radius = .15 + .06 * hash(id.zxy + 9.42);
    float w2 = .0036 + min(.030, footprint * footprint);
    float shell = exp(-(r-radius)*(r-radius)/w2) * .06 * inversesqrt(w2);
    float central = exp(-dot(delta,delta) / (.0040 + .48 * w2)) * .0040 / (.0040 + .48 * w2);
    float rim = exp(-pow((r - 1.44*radius)/(.066 + .36*footprint), 2.0));
    return occupied * vec3(central, shell, rim) * (1.0-smoothstep(.12,.45,footprint));
}

// Use the same differential rotation as the stellar points. Its time component is
// constant along the ray, while the shear still varies across the galaxy radius.
vec2 galaxySpin(float seconds) {
    float shear = sin(chaosPhase(seconds, motion.x * .37)) + .28 * sin(chaosPhase(seconds, motion.x * .63));
    return vec2(chaosPhase(seconds, motion.x), .43 * shear);
}

// Ordinary galaxies vary their tidal angle, young star formation and core flux.
vec3 galaxyEvolution(int type, float seconds) {
    float rate = abs(motion.x);
    if (type >= CELESTIAL_BLACK_HOLE) return celestialEvolution(type, seconds, rate, motion.w);
    bool tidal = type == 5 || type == MERGER;
    float phase = chaosPhase(seconds, .032 + .83 * rate) + 1.7 * motion.w;
    float tide = sin(phase) * (tidal ? .26 : type == RING ? .17 : .071);
    float forming = cos(phase + motion.w) * (type == STARBURST ? .19 : .07);
    float core = type == ACTIVE_NUCLEUS
            ? .14 * sin(chaosPhase(seconds, .21 + 1.4 * rate) + motion.w)
            : (tidal ? .075 : .026) * cos(phase - .91);
    return vec3(tide, forming, core);
}

// Restrict the response both to galaxies in the neighborhood and to rays through
// that neighborhood. The optical march then reuses the same bounded response.
vec3 eventResponse(int type, vec3 center, vec3 start, vec3 ray, vec2 span) {
    if (CosmicEvent.w <= 0.0 || CosmicActivity.x <= 0.0) return vec3(0.0);
    vec3 offset = center - CosmicEvent.xyz;
    float radiusSq = CosmicEvent.w * CosmicEvent.w;
    float centerSq = dot(offset, offset);
    if (centerSq >= radiusSq) return vec3(0.0);
    vec3 toEvent = CosmicEvent.xyz - start;
    vec3 separation = toEvent - ray * clamp(dot(toEvent, ray), span.x, span.y);
    float intersect = 1.0 - smoothstep(.16, 1.0, dot(separation, separation) / radiusSq);
    float strength = CosmicActivity.x * intersect * (1.0 - smoothstep(.10, 1.0, centerSq / radiusSq));
    int kind = int(CosmicActivity.y + .5);
    if (type >= CELESTIAL_BLACK_HOLE) {
        bool nuclear = kind == 2 && type <= CELESTIAL_PULSAR;
        bool shell = kind == 4 && type >= CELESTIAL_SUPERNOVA_REMNANT;
        return vec3(nuclear || shell ? strength : 0.0, 0.0, 0.0);
    }
    bool oldStars = type == 2 || type == 3;
    if (kind == 2) return strength * vec3(type == ACTIVE_NUCLEUS ? .67 : .24, .06, 0.0);
    if (kind == 3) {
        bool tidal = type == 5 || type == MERGER || type == RING;
        return strength * (tidal ? vec3(0.0, .18, .21) : vec3(0.0, .055, .055));
    }
    if (kind == 4) return strength * vec3(.06, .13, 0.0);
    if (oldStars) return strength * vec3(.035, 0.0, 0.0);
    return strength * (kind == 1 ? vec3(0.0, .23, .035) : vec3(.07, .34, 0.0));
}

// Returns emitted RGB and local absorption per unit ray length in galaxy radii.
vec4 medium(int type, vec3 p, vec3 tint, float resolved, float beam, vec4 emitterDeflection,
            vec2 spin, vec3 evolution, vec3 activity) {
    float r = length(p.xz);
    float roll = spin.x + spin.y / (.57 + r);
    if (type >= CELESTIAL_BLACK_HOLE) {
        float rotation = roll + motion.w;
        float u = cos(rotation), v = sin(rotation);
        vec2 local = mat2(u, v, -v, u) * p.xz;
        return celestialMedium(type, vec3(local.x, p.y, local.y), tint, motion.w, evolution, resolved, activity.x,
                               GalaxyQuality.z > .5);
    }
    float theta = r > .00001 ? atan(p.z, p.x) : 0.0;
    // The cached secondary stars use the same rotation convention as this inverse sample.
    float azimuth = theta + roll + motion.w;
    vec2 plane = vec2(cos(azimuth), sin(azimuth)) * r;
    vec3 rotated = vec3(plane.x, p.y, plane.y);
    float tide = GalaxyQuality.z > .5 ? evolution.x + activity.z : 0.0;
    float warp = motion.z * smoothstep(0.39, 1.05, r) * sin(azimuth + .9 + tide) * .28;
    float h = abs(p.y - warp);
    float taper = 1.0 - smoothstep(0.72, 1.37, r);
    // Lensing offsets the emitted light. The absorption lane uses the original ray sample.
    vec3 emitter = p + vec3(emitterDeflection.x, 0.0, emitterDeflection.y);
    float nucleus = length(emitter * vec3(1.0, 1.52, 1.09));
    float core = exp(-nucleus * (type == 2 ? 7.0 : 12.5));
    float disc = exp(-r * 2.67) * exp(-h / shape.y * 1.72) * taper;
    float halo = exp(-length(emitter * vec3(1.0, 1.65, 1.0)) * 4.7) * taper;
    float arm = 0.0, dust = 0.0, knots = 0.0;
    float nearField = resolved * smoothstep(46.0, 116.0, coverage.z);
    bool spiral = type == 0 || type == 1 || type == 5 || type == 6 || type == 7
            || type == TIGHT_SPIRAL || type == LOOSE_SPIRAL;
    vec3 young = vec3(0.0);
    vec3 coreTint = mix(tint, vec3(1.0, .72, .45), .65);
    vec3 armTint = mix(tint, vec3(.23, .48, .94), .49);
    vec3 offset = vec3(motion.w, motion.w * 1.67, motion.w * 2.31);
    float cloud = mix(.52, noise(rotated * vec3(6.0, 10.0, 6.0) + offset), resolved);
    float grain = .5;
    if (resolved > .08) {
        grain += (noise(rotated * vec3(15.0, 28.0, 15.0) + offset) - .5) * resolved * .76;
        float fine = smoothstep(55.0, 146.0, coverage.z) * smoothstep(.42, .90, GalaxyQuality.x);
        if (fine > 0.0) grain += (noise(rotated * vec3(43.0, 67.0, 43.0) - offset) - .5) * fine * .52;
    }
    bool tight = type == TIGHT_SPIRAL, loose = type == LOOSE_SPIRAL;
    if (spiral) {
        if (type == 5) {
            vec3 companion = rotated - vec3(.69, .12, -.32);
            core += .66 * exp(-length(companion * vec3(1.0, 1.8, 1.0)) * 11.0);
            disc += .56 * exp(-length(companion * vec3(1.0, 3.6, 1.1)) * 5.8);
            r = length(plane * vec2(1.0 + motion.z * sin(2.0 * azimuth + tide), .79));
            if (GalaxyQuality.z > .5) {
                float tail = max(0.0, cos(azimuth - 2.4 * r - .5 - tide));
                knots = pow(tail, 3.0) * smoothstep(.38, .8, r) * taper * exp(-h * 13.0) * .42;
            }
        }
        // Azimuth is periodic. Convert the wrapped angular separation into a
        // distance normal to the logarithmic arm, in units of the disk radius.
        float winding = shape.w * log(1.0 + 3.0 * r);
        float slope = shape.w * 3.0 * r / (1.0 + 3.0 * r);
        float arc = r / sqrt(1.0 + slope * slope);
        float phase = azimuth - winding;
        float bend = .13 * sin(3.0 * azimuth + 5.4 * r + motion.w + tide)
                   + .11 * sin(10.7 * r - azimuth) + resolved * (cloud - .5) * .28;
        float armAngle = (phase - bend) * shape.z;
        float dist = atan(sin(armAngle), cos(armAngle)) * arc / shape.z;
        float pixel = 1.0 / max(4.0, coverage.z);
        float intrinsic = (.026 + .034 * r) * (.67 + .74 * cloud) * (tight ? .86 : loose ? 1.18 : 1.0);
        float width = sqrt(intrinsic * intrinsic + beam * beam * .12 + pixel * pixel * .42);
        float ridge = (intrinsic / width) * exp(-.80 * pow(abs(dist) / width, 1.42));
        // Spurs leave the parent arm over a finite radial interval.
        float forkPhase = armAngle - shape.z * (.10 + 1.82 * (r - .40));
        float forkDist = atan(sin(forkPhase), cos(forkPhase)) * arc / shape.z;
        float spur = exp(-abs(forkDist) / (.58 * width)) * smoothstep(.31, .50, r)
                   * (1.0 - smoothstep(.79, 1.16, r));
        float window = (tight ? smoothstep(.14, .27, r) : smoothstep(.07, .22, r))
                * (1.0 - smoothstep(.80, 1.23, r));
        float vertical = exp(-h / (shape.y * (.38 + .19 * r)));
        float segment = resolved > .12 ? noise(vec3(plane * 9.5, 3.7 + motion.w)) : .5;
        float breaks = smoothstep(.28, .68, .48 * cloud + .34 * segment + .18 * grain);
        arm = window * vertical * (ridge + (tight ? .32 : loose ? .89 : .73) * spur) * (.045 + 1.78 * breaks);
        float laneWidth = .38 * intrinsic;
        float laneFootprint = sqrt(laneWidth * laneWidth + beam * beam * .12 + pixel * pixel * .42);
        float lane = laneWidth / laneFootprint * exp(-abs(dist + intrinsic * (1.08 + .88 * grain)) / laneFootprint);
        dust = window * exp(-h / (shape.y * .27)) * (lane * 3.3 + .17 * ridge)
                * (.44 + grain);
        // A compact stellar association follows the arm in material coordinates.
        // Integrate unresolved associations into the smooth arm emissivity.
        float footprint = sqrt(pixel * pixel + beam * beam * .18);
        float association = .10, complexes = .10;
        if (coverage.z > 18.0) {
            float blend = smoothstep(18.0, 40.0, coverage.z);
            vec2 emitterPlane = plane + emitterDeflection.zw;
            float associationDetail = blend * smoothstep(.40, .94, GalaxyQuality.x);
            if (associationDetail > 0.0) {
                association = mix(.10, formation(emitterPlane * 24.7 + offset.xy, motion.w + 1.53,
                                                footprint * 24.7), associationDetail);
            }
            complexes = mix(.10, formation(emitterPlane * 9.7 - offset.xy, motion.w - .91, footprint * 9.7), blend);
        }
        knots += arm * (.08 + 4.2 * association + 1.7 * complexes);
        arm *= .62 + .65 * grain + .30 * complexes;
        if (nearField > .001) {
            // Narrow dust strata are displaced in front of the mixed stellar population.
            float midplane = p.y - warp - .019*sin(3.0*azimuth + 5.0*r + motion.w);
            float laneHeight = .022 + .045*shape.y;
            float dustDisc = exp(-abs(midplane)/laneHeight) * exp(-1.9*r) * taper;
            float dustVein = exp(-abs(dist+.72*intrinsic)/(.30*intrinsic+pixel));
            dust += nearField * dustDisc * (.57 + .67*breaks + .46*complexes + 2.5*dustVein) * smoothstep(.03,.23,r);
            vec3 cell = vec3(plane.x, midplane, plane.y)*vec3(16.7,20.0,16.7)+offset;
            vec3 cluster = stellarAssociation(cell, 16.7*pixel + 1.8*beam);
            float hot = nearField * arm * (.55 + 2.35 * complexes);
            young = hot * (vec3(.38,.62,1.0)*cluster.x*7.3 + vec3(1.0,.13,.27)*cluster.y*1.78);
            dust += hot * .86*cluster.z;
        }
        if (type == 1) {
            float bar = (1.0 - smoothstep(.2, .64, abs(plane.x))) * exp(-abs(plane.y) / .13 - 12.0 * h);
            disc += .78 * bar;
            dust += .18 * bar * smoothstep(.014, .11, abs(plane.y));
        } else if (tight) {
            core = .85 * core + .27 * exp(-nucleus * 5.7);
            disc *= 1.36;
            armTint = mix(armTint, vec3(.76, .59, .41), .25);
            knots *= .66;
        } else if (loose) {
            core *= .48;
            disc *= .61;
            knots *= 1.28;
        }
        if (type == 5 && nearField > .001) {
            // A smaller inclined disk with its own spin plane; the tidal bridge bends out of the primary plane.
            vec3 companion = rotated - vec3(.69,.12,-.32);
            vec3 q = vec3(companion.x, .77*companion.y + .638*companion.z,
                          -.638*companion.y + .77*companion.z);
            float cr = length(q.xz);
            float phi = atan(q.z,q.x + .000001) + .18*tide;
            float phase = phi - 2.15*log(1.0+9.0*cr);
            float smallDisk = exp(-cr*4.9 - abs(q.y)/.057)*(1.0-smoothstep(.32,.54,cr));
            float smallArms = smallDisk * exp(-pow(sin(phase)*3.7,2.0));
            float bridgeT = clamp(dot(rotated.xz,vec2(.69,-.32))/.5785,0.0,1.0);
            vec3 bridge = vec3(.69*bridgeT,.12*bridgeT+.14*sin(3.14159*bridgeT),
                               -.32*bridgeT-.22*sin(3.14159*bridgeT+tide)*sin(3.14159*bridgeT));
            float stream = exp(-length(rotated-bridge)*21.0)*sin(3.14159*bridgeT);
            float companionR = length(q*vec3(1.0,1.36,1.0));
            float companionBulge = 2.6*exp(-companionR*9.0) + 13.0*exp(-companionR*23.0);
            float companionWeight = nearField*(1.0-smoothstep(.30,.68,cr));
            arm *= 1.0-.74*companionWeight;
            young += nearField*(vec3(.41,.57,1.0)*6.5*smallArms + vec3(.96,.58,.32)*2.07*stream
                               + vec3(1.0,.81,.53)*companionBulge);
            dust += nearField*smallDisk*.72*exp(-pow(sin(phase+.28)*4.3,2.0));
            core += nearField*2.55*exp(-length(q*vec3(1.0,1.5,1.0))*15.1);
        }
    } else if (type == 2) {
        disc = exp(-length(emitter * vec3(1.0, 1.0 / shape.y, 1.55)) * 4.1) * taper;
        halo *= 2.0;
    } else if (type == 3) {
        arm = .16 * exp(-pow((r - .57) * 7.0, 2.0) - h / shape.y * 1.38);
        dust = exp(-pow((r - .49) * 14.0, 2.0) - h / shape.y * 3.0) * (.58 + .42 * grain);
        core += .20 * exp(-nucleus * 5.7);
    } else if (type == DWARF) {
        float body = length(rotated * vec3(1.11, 1.87, .89));
        float envelope = exp(-3.75 * body) * (1.0 - smoothstep(.59, 1.0, body));
        disc = 1.57 * envelope * (.49 + 1.08 * cloud);
        core = .25 * exp(-nucleus * 8.1);
        arm = .63 * envelope * smoothstep(.36, .78, .72 * cloud + .28 * grain);
        knots = .61 * arm * grain;
        dust = .12 * envelope * cloud;
    } else if (type == RING) {
        // A sparse gap separates the central body from the outer star-forming annulus.
        float ridgeRadius = .72 + .034 * sin(2.0 * azimuth + .9 + tide) + .025 * sin(5.0 * azimuth);
        float width = length(vec3(.062, .6 / max(4.0, coverage.z), .32 * beam));
        float band = (r - ridgeRadius) / width;
        float annulus = (.062 / width) * exp(-band * band - h / (shape.y * .62));
        arm = annulus * (.56 + .79 * cloud);
        knots = annulus * smoothstep(.43, .74, .68 * cloud + .32 * grain) * .97;
        float lane = (r - ridgeRadius + .058) / .043;
        dust = .41 * exp(-lane * lane - h / (shape.y * .28));
        disc *= .075 + .96 * (1.0 - smoothstep(.18, .37, r));
        halo *= .55;
        core *= .62;
    } else if (type == MERGER) {
        // The centers match the two stellar populations in material coordinates.
        vec3 firstCenter = vec3(-.40, .10, .20), secondCenter = vec3(.46, -.09, -.24);
        vec3 first = rotated - firstCenter, second = rotated - secondCenter;
        vec3 shift = vec3(emitterDeflection.z, 0.0, emitterDeflection.w);
        float firstCore = .91 * exp(-length((first + shift) * vec3(1.0, 1.53, 1.03)) * 9.5);
        float secondCore = .74 * exp(-length((second + shift) * vec3(1.07, 1.65, 1.0)) * 10.4);
        core = firstCore + secondCore;
        coreTint = mix(vec3(.60, .76, 1.0), coreTint, firstCore / max(.0001, core));
        float firstDisc = exp(-length(vec3(first.x, 3.5 * (first.y + .44 * first.z), first.z)) * 4.9);
        float secondDisc = exp(-length(vec3(second.x, 3.4 * (second.y + .39 * second.x), second.z)) * 5.5);
        disc = 1.84 * firstDisc + 1.37 * secondDisc;
        vec3 baseline = secondCenter - firstCenter;
        float between = clamp(dot(first, baseline) / dot(baseline, baseline), 0.0, 1.0);
        float bridge = exp(-length(first - between * baseline) * 10.8) * sin(3.1415927 * between);
        float tail = GalaxyQuality.z > .5 ? exp(-abs(sin(azimuth - 2.12 * r + .65 + tide)) * 5.1 - h * 12.0)
                * smoothstep(.43, .72, r) * (1.0 - smoothstep(.85, 1.29, r)) : 0.0;
        arm = .33 * bridge + .60 * tail * (.55 + grain);
        knots = (.64 * bridge + .45 * tail) * smoothstep(.36, .76, cloud);
        dust = (.35 * bridge + .65 * firstDisc + .41 * secondDisc) * (.35 + grain);
        halo = .36 * (firstDisc + secondDisc);
    } else if (type == STARBURST) {
        float associations = smoothstep(.14, .25, r) * (1.0 - smoothstep(.45, .65, r));
        float window = associations * exp(-h / (shape.y * .70));
        float clouds = smoothstep(.35, .73, .73 * cloud + .27 * grain);
        arm = window * (.08 + .49 * clouds);
        knots = window * (.27 + 2.43 * clouds * clouds) * (.62 + .71 * grain);
        dust = window * (.21 + .44 * grain) + .54 * disc * cloud;
        core = .52 * core + .17 * exp(-nucleus * 5.7);
        armTint = mix(armTint, vec3(1.0, .48, .64), .32);
    } else if (type == ACTIVE_NUCLEUS) {
        // The inner wall emits. A cooler, thicker layer outside it absorbs.
        vec2 lit = plane + emitterDeflection.zw;
        float innerWall = length(vec2((length(lit) - .18) / .060, (p.y + .17 * lit.x) / .068));
        float outerDust = length(vec2((r - .235) / .082, (p.y + .17 * plane.x) / .094));
        arm = (.97 + evolution.z + activity.x * .48) * exp(-innerWall * innerWall);
        dust = 1.16 * exp(-outerDust * outerDust) * (.58 + .54 * grain);
        core = .44 * core + .16 * exp(-nucleus * 6.5);
        disc *= .73;
        armTint = mix(tint, vec3(1.0, .53, .25), .73);
    } else {
        float clumps = noise(rotated * vec3(4.1, 8.0, 4.1) + offset);
        disc *= .48 + .78 * clumps;
        arm = disc * smoothstep(0.35, 0.86, clumps) * 1.64;
        knots = arm * grain;
        dust = disc * clumps * grain * 0.68;
    }
    if (type >= TIGHT_SPIRAL) core = min(1.1, core);
    vec3 light = coreTint * core * (1.52 * (1.0 + evolution.z + activity.x));
    light += tint * (disc * (type == 2 ? 1.05 : .31) + halo * .106);
    light += armTint * arm * 3.30;
    light += mix(vec3(1.0, .27, .37), vec3(.42, .70, 1.0), smoothstep(.38, .68, cloud))
           * knots * (1.34 * (1.0 + evolution.y + activity.y));
    if (spiral && nearField > .001) {
        float oldDisk = taper*exp(-r*3.0-h/(.05+.51*shape.y));
        float bulge = exp(-length(emitter*vec3(1.0,1.55,1.03))*10.4);
        float nucleusLight = exp(-length(emitter*vec3(1.0,1.25,1.0))*42.0);
        light += young + nearField*(vec3(.76,.51,.33)*oldDisk*.41 + vec3(1.0,.76,.50)*bulge*1.15
                                  + vec3(1.0,.89,.69)*nucleusLight*3.65);
    }
    // The trailing, clumpy dust lane absorbs light travelling through its foreground.
    return vec4(light, dust * (4.6 + 12.5 * grain) * motion.y);
}

void main() {
    vec4 c = centerRadius;
    int type = int(shape.x);
    mat3 local = transpose(mat3(frameX, frameY, frameZ));
    vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, -1.0);
    vec3 ray = normalize(unproject(ndc, 0.25) - start);
    float scale = c.w * coverage.x;
    vec3 origin = local * (start - c.xyz) / scale;
    vec3 direction = local * ray;
    // A lenticular galaxy has a round bulge extending above its thin disk.
    float bulgeExtent = type == 3 ? mix(.23, .78, smoothstep(5.0, 32.0, coverage.z)) : .23;
    vec3 axes = vec3(1.41, max(bulgeExtent, shape.y * 1.81), 1.38);
    if (type == 0 || type == 1 || type == 5 || type == 6 || type == 7
            || type == TIGHT_SPIRAL || type == LOOSE_SPIRAL)
        axes.y += .36*smoothstep(46.0,116.0,coverage.z);
    if (type >= CELESTIAL_BLACK_HOLE) {
        // The first two bodies have disks. The rest can have polar jets or shells.
        float height = type == CELESTIAL_BLACK_HOLE ? .40 : type == CELESTIAL_SUPERMASSIVE_BLACK_HOLE ? .56 : 1.30;
        axes = vec3(1.30, height, 1.30);
    }
    vec3 o = origin / axes, d = direction / axes;
    float a = dot(d, d), b = dot(o, d);
    float span = b * b - a * (dot(o, o) - 1.0);
    if (span <= 0.0) discard;
    span = sqrt(span);
    float begin = max(0.0, (-b - span) / a);
    float end = (-b + span) / a;
    float fieldEntry = 0.0;
    vec4 emitterDeflection = vec4(0.0);
    if (BoundaryClip != 0 || PocketRadius > 0.0) {
        float chord;
        vec2 surfaces = pocketSurfaces(start, ray, PocketRadius > 0.0 ? PocketRadius : CosmicField.x, chord);
        if (chord <= 0.0) discard;
        fieldEntry = max(0.0, surfaces.x);
        begin = max(begin, fieldEntry / scale);
        end = min(end, surfaces.y / scale);
        if (GalaxyQuality.z > .5 && PocketRadius > 0.0 && HasSceneDepth != 0 && LensStrength > 0.0 && coverage.z > 18.0) {
            float band = smoothstep(.005, .065, chord) * (1.0 - smoothstep(.15, .50, chord));
            float through = smoothstep(0.0, 1.15, min(surfaces.x, surfaces.y - surfaces.x));
            float weight = band * through * smoothstep(18.0, 36.0, coverage.z) * clamp(LensStrength, 0.0, 1.0);
            if (weight > 0.0) {
                vec3 normal = (start + ray * surfaces.x) / PocketRadius;
                vec3 tangent = normal - ray * dot(normal, ray);
                vec2 shift = (local * tangent).xz * (weight * min(.06, 1.3 / coverage.z));
                float roll = chaosSpin(GalaxyMotion.x, motion.x, .55) + motion.w;
                float u = cos(roll), v = sin(roll);
                emitterDeflection = vec4(shift, mat2(u, v, -v, u) * shift);
            }
        }
    }
    if (HasSceneDepth != 0) {
        vec2 pad = .5 / vec2(textureSize(SceneDepth, 0));
        vec2 uv = clamp((gl_FragCoord.xy - CopyRect.xy) * CopyUv / CopyRect.zw, pad, CopyUv - pad);
        float opaque = texture(SceneDepth, uv).r;
        if (opaque < 1.0) end = min(end, dot(unproject(ndc, opaque * 2.0 - 1.0) - start, ray) / scale);
    }
    if (end - begin < 0.0001) discard;
    float detail = clamp(2.0 - GalaxyMotion.w * 0.58, 0.0, 2.0);
    float resolved = smoothstep(9.0, 32.0, coverage.z) * min(1.0, detail) * GalaxyQuality.x;
    float proxy = smoothstep(3.5, 11.0, coverage.z) * min(1.0, detail + 0.45);
    // Test around the emissive body. A mere near bounding surface would leak through armor.
    float depthAlong = mix(begin, end, .73);
    float silhouette = 0.0;
    if (type >= CELESTIAL_BLACK_HOLE && type <= CELESTIAL_QUASAR && proxy > 0.0) {
        float radius = celestialHorizon(type);
        if (radius > 0.0) {
            float centerAlong = -dot(origin, direction);
            vec3 closest = origin + centerAlong * direction;
            float separation = dot(closest, closest);
            float chord = radius * radius - separation;
            if (chord > 0.0) {
                float halfChord = sqrt(chord);
                float firstSurface = centerAlong - halfChord;
                if (centerAlong + halfChord > begin && firstSurface < end) {
                    silhouette = smoothstep(.65, 2.4, coverage.z * radius)
                            * smoothstep(0.0, .85, coverage.z * (radius - sqrt(separation)));
                    // Allow the resolved horizon to absorb the light behind it, after world clipping.
                    float horizonAlong = max(begin, firstSurface);
                    end = mix(end, horizonAlong, silhouette);
                    depthAlong = mix(depthAlong, horizonAlong, silhouette);
                }
            }
        }
    }
    vec4 clip = LocalToClip * vec4(start + ray * (scale * depthAlong), 1.0);
    gl_FragDepth = clamp(0.5 + 0.5 * clip.z / clip.w, 0.0, 1.0);
    vec3 light = vec3(0.0);
    float opacity = 0.0;
    if (proxy < 1.0) {
        float nearest = clamp(-b / a, begin, end);
        vec3 p = (origin + nearest * direction) / axes;
        float r2 = dot(p, p);
        // Integral of a compact ellipsoid proxy with the shared radius and mean flux.
        light = (emission.rgb * 0.43 * exp(-r2 * 4.4) + vec3(0.47, 0.29, 0.14) * exp(-r2 * 19.0))
                * (end - begin) / max(0.24, shape.y);
    }
    if (proxy > 0.0 && end > begin) {
        vec2 spin = galaxySpin(GalaxyMotion.x);
        vec3 evolution = galaxyEvolution(type, GalaxyMotion.x);
        vec3 activity = eventResponse(type, c.xyz, start, ray, scale * vec2(begin, end));
        // Shift samples towards the disk midplane on near-normal rays while still
        // covering the full halo. Edge-on and nearly parallel rays stay uniform.
        float pathLength = (end - begin) * length(direction.xz);
        float ordinary = mix(4.0, 7.0, smoothstep(9.0, 24.0, coverage.z));
        float closeBudget = max(ordinary, min(35.0, 9.0 + pathLength * 13.0));
        float steps = mix(ordinary, closeBudget,
                smoothstep(48.0, 94.0, coverage.z) * smoothstep(.9, 1.4, detail));
        if (type == 0 || type == 1 || type == 5 || type == 6 || type == 7
                || type == TIGHT_SPIRAL || type == LOOSE_SPIRAL) {
            float close = smoothstep(56.0,123.0,coverage.z)*smoothstep(.36,.82,detail);
            float allowance = mix(16.0+pathLength*4.0,21.0+pathLength*7.0,smoothstep(.95,1.75,detail));
            steps = max(steps,mix(ordinary,min(35.0,allowance),close));
        }
        float sampling = type >= STARBURST ? GalaxyQuality.y : GalaxyQuality.x;
        steps = max(3.0, steps * sampling);
        float increment = (end - begin) / steps;
        float disk = clamp(-origin.y / (abs(direction.y) < .001 ? .001 : direction.y), begin, end);
        float concentration = smoothstep(.20, .75, abs(direction.y)) * .48;
        if (type >= CELESTIAL_QUASAR) concentration *= .25;
        float transmission = 1.0;
        vec3 resolvedLight = vec3(0.0);
        for (int i = 0; i < 35; i++) {
            if (float(i) >= steps) break;
            float a0 = begin + float(i) * increment;
            // The last interval grows from zero as the budget crosses a whole step.
            float a1 = min(end, a0 + increment);
            // Continuous monotone remapping. Derive the optical length from the
            // adjusted interval so a constant density integrates to the same flux.
            float a = (a0 - disk) / max(.001, a0 < disk ? disk - begin : end - disk);
            float b = (a1 - disk) / max(.001, a1 < disk ? disk - begin : end - disk);
            a0 = mix(a0, disk + (a0 - disk) * abs(a), concentration);
            a1 = mix(a1, disk + (a1 - disk) * abs(b), concentration);
            float dt = a1 - a0;
            float t = .5 * (a0 + a1);
            vec3 samplePosition = origin + t * direction;
            vec4 field = medium(type, samplePosition, emission.rgb, resolved,
                    dt * length(direction.xz), emitterDeflection, spin, evolution, activity);
            if (type <= LOOSE_SPIRAL && type != 2 && type != 3 && type != 4) {
                vec3 ellipsoid = samplePosition/axes;
                field *= 1.0 - smoothstep(46.0,116.0,coverage.z)*smoothstep(.57,1.0,dot(ellipsoid,ellipsoid));
            }
            float extinction = field.a * dt;
            float absorb = exp(-extinction);
            float integral = extinction < 0.001 ? 1.0 : (1.0 - absorb) / extinction;
            resolvedLight += transmission * field.rgb * (dt * integral);
            transmission *= absorb;
        }
        light = mix(light, resolvedLight * (1.5 / max(0.22, 0.32 + shape.y * 0.7)), proxy);
        opacity = (1.0 - transmission) * proxy * min(1.0, coverage.y);
    }
    float scaleFlux = mix(.22, 1.0, smoothstep(.025, .48, c.w));
    light *= emission.a * coverage.y * GalaxyMotion.y * scaleFlux * .42;
    float foregroundWeight = HasSceneDepth != 0 ? smoothstep(13.0, 28.0, coverage.z)
            : PocketRadius > 0.0 ? smoothstep(28.0, 44.0, coverage.z) : 0.0;
    if (foregroundWeight > 0.0) {
        float bodyDepth = scale * mix(begin, end, .5);
        vec2 visibility = mix(vec2(1.0), foregroundVisibility(start, ray, fieldEntry, bodyDepth), foregroundWeight);
        light *= visibility.x;
        opacity *= visibility.y;
    }
    float shadow = silhouette * proxy * min(1.0, coverage.y);
    float absorption = mix(opacity * .78, 1.0, shadow);
    if (GalaxyQuality.w != 1.0) {
        vec3 gray = vec3(dot(light, vec3(.2126, .7152, .0722)));
        light = max(vec3(0.0), mix(gray, light, GalaxyQuality.w));
    }
    fragColor = vec4(chaosEmission(light * coverage.w, LinearTarget),
                     PocketRadius > 0.0 ? absorption * coverage.w : 0.0);
}
