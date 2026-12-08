// Matches OrbitalCosmicScene.Morphology and shares the galaxy instance texture.
const int CELESTIAL_BLACK_HOLE = 15;
const int CELESTIAL_SUPERMASSIVE_BLACK_HOLE = 16;
const int CELESTIAL_QUASAR = 17;
const int CELESTIAL_PULSAR = 18;
const int CELESTIAL_SUPERNOVA_REMNANT = 19;
const int CELESTIAL_PLANETARY_NEBULA = 20;

float celestialHorizon(int type) {
    if (type == CELESTIAL_BLACK_HOLE) return .23;
    if (type == CELESTIAL_SUPERMASSIVE_BLACK_HOLE) return .27;
    if (type == CELESTIAL_QUASAR) return .19;
    return 0.0;
}

float celestialGaussian(float x) {
    return exp(-x * x);
}

// These phases are constant across the optical integration of a pixel.
vec3 celestialEvolution(int type, float seconds, float rate, float phase) {
    if (type <= CELESTIAL_QUASAR) {
        return vec3(chaosPhase(seconds, .78 + 3.2 * rate),
                    chaosPhase(seconds, 1.59 + 6.3 * rate),
                    sin(chaosPhase(seconds, .09 + rate) + 1.4 * phase));
    }
    if (type == CELESTIAL_PULSAR) {
        return vec3(chaosPhase(seconds, .96 + 6.6 * rate),
                    chaosPhase(seconds, 2.85 + 9.7 * rate), 0.0);
    }
    float cycle = fract((chaosPhase(seconds, .064 + .38 * rate) + phase) / 6.2831853);
    if (type == CELESTIAL_SUPERNOVA_REMNANT) {
        // Hand the outgoing shock to the next cycle while it is fully faded out.
        float envelope = smoothstep(.04, .19, cycle) * (1.0 - smoothstep(.72, .96, cycle));
        return vec3(cycle, envelope, 0.0);
    }
    return vec3(cos(cycle * 6.2831853), 0.0, 0.0);
}

vec4 celestialAccretion(int type, vec3 p, vec3 tint, float phase, vec3 evolution, float detail, float activity,
                        bool specialEffects) {
    bool quasar = type == CELESTIAL_QUASAR;
    bool massive = type == CELESTIAL_SUPERMASSIVE_BLACK_HOLE;
    float horizon = celestialHorizon(type);
    float radial = length(p.xz);
    float height = abs(p.y);
    float azimuth = radial > .0001 ? atan(p.z, p.x) : 0.0;
    float inner = 1.41 * horizon;
    float ratio = inner / max(radial, inner);
    // Zero torque at the inner edge and a decreasing thermal flux farther out.
    float flux = 17.5 * ratio * ratio * ratio * (1.0 - sqrt(ratio));
    float diskWidth = (massive ? .10 : .076) + .058 * radial;
    float diskOffset = (massive ? .040 : .022) * sin(azimuth * 2.0 + phase) * radial;
    float disk = flux * celestialGaussian((p.y - diskOffset) / diskWidth)
            * (1.0 - smoothstep(.76, 1.04, radial));
    float flow = sin(18.0 * radial - 4.0 * azimuth + phase + evolution.x);
    float knot = max(0.0, flow);
    disk *= .87 + detail * (.13 * flow + (.10 * evolution.z + .32 * activity) * knot * knot);
    float hot = 1.0 - smoothstep(inner + .08, inner + .46, radial);
    vec3 diskColor = quasar ? mix(vec3(.25, .46, .95), vec3(.88, .94, 1.00), hot)
            : mix(vec3(.95, .23, .047), vec3(1.00, .78, .42), hot);
    diskColor = mix(diskColor, tint, .13);

    // A compact secondary image wraps the luminous disk around the apparent shadow.
    // The broader polar arcs merge with the annulus as the line of sight approaches its axis.
    float secondaryImage = 0.0;
    if (specialEffects) {
        float curvedRadius = length(vec3(p.x, p.y * .91, p.z));
        secondaryImage = celestialGaussian((curvedRadius - horizon - .055) / .056)
                * smoothstep(.065, .24, height) * smoothstep(.025, .15, radial);
    }
    vec3 light = diskColor * ((quasar ? 8.3 : massive ? 8.0 : 7.0) * disk + 1.65 * secondaryImage);
    float extinction = disk * (massive ? 1.95 : 1.18);
    if (massive) {
        float dust = celestialGaussian((radial - .70) / .23) * celestialGaussian((p.y - diskOffset) / .154);
        light += vec3(.39, .106, .031) * dust;
        extinction += 1.18 * dust * (.76 + .24 * flow * detail);
    }
    if (quasar && specialEffects) {
        vec2 beamOffset = sign(p.y) * height * height * vec2(.085 * sin(phase), .092 * cos(phase));
        float jetRadius = length(p.xz - beamOffset);
        float jetSpan = smoothstep(.22, .39, height) * (1.0 - smoothstep(.89, 1.24, height));
        float wave = sin(height * 19.0 - evolution.y + phase);
        float knots = .74 + .26 * wave + .33 * activity * max(0.0, wave);
        float spine = celestialGaussian(jetRadius / (.062 + .072 * height)) * knots;
        float sheath = celestialGaussian(jetRadius / (.114 + .17 * height));
        light += jetSpan * (vec3(.51, .79, 1.0) * 4.55 * spine + vec3(.24, .13, .68) * 1.09 * sheath);
        extinction += .13 * jetSpan * sheath;
    }
    return vec4(light, extinction);
}

vec4 celestialPulsar(vec3 p, vec3 tint, float phase, vec3 evolution, float activity, bool specialEffects) {
    float star = exp(-dot(p, p) / .0196);
    float ring = celestialGaussian((length(p.xz) - .27) / .097) * celestialGaussian(p.y / .095);
    if (!specialEffects) {
        vec3 light = vec3(.76, .89, 1.0) * 13.0 * star + tint * (1.02 * ring);
        return vec4(light, 1.4 * star + .13 * ring);
    }
    float sweep = phase + evolution.x;
    vec3 magneticAxis = vec3(.5735764 * cos(sweep), .8191520, .5735764 * sin(sweep));
    float along = dot(p, magneticAxis);
    float height = abs(along);
    float radius = length(p - along * magneticAxis);
    float span = smoothstep(.13, .31, height) * (1.0 - smoothstep(.87, 1.14, height));
    float wave = .5 + .5 * cos(evolution.y - height * 8.7 + phase);
    float pulse = .63 + (.37 + .38 * activity) * wave * wave;
    float beam = span * pulse * celestialGaussian(radius / (.068 + .095 * height));
    float halo = span * celestialGaussian(radius / (.109 + .157 * height));
    vec3 light = vec3(.76, .89, 1.0) * (13.0 * star + 3.95 * beam)
            + mix(vec3(.31, .32, .86), tint, .30) * (.94 * halo + 1.02 * ring);
    return vec4(light, 1.4 * star + .13 * ring);
}

vec4 celestialRemnant(vec3 p, vec3 tint, float phase, vec3 evolution, float detail, float activity,
                      bool specialEffects) {
    vec3 expanded = p * vec3(.96, 1.10, 1.06);
    float rad = length(expanded);
    float azimuth = length(p.xz) > .0001 ? atan(p.z, p.x) : 0.0;
    float broken = .084 * sin(3.0 * azimuth + p.y * 5.1 + phase) + .061 * cos(6.0 * p.x - 4.0 * p.y + phase);
    float knots = .53 + .29 * cos(7.0 * p.x + 8.0 * p.y - p.z * 6.0)
            + .17 * sin(3.0 * azimuth - p.y * 9.7 + phase);
    float front = celestialGaussian((rad - .80 - broken - .062 * activity) / .102);
    float shock = celestialGaussian((rad - .73 - .083 * sin(2.0 * azimuth + p.y * 4.8 - phase)) / .072)
            * smoothstep(.24, .85, knots);
    float knotsFine = .81 + .19 * detail * cos(p.x * 31.0 + p.z * 19.0 - p.y * 23.0 + sin(p.z * 23.0));
    float stream = celestialGaussian((rad - .54 - broken) / .145) * smoothstep(.56, .96, knots);
    float spread = 0.0;
    if (specialEffects) {
        float movingFront = .63 + .32 * evolution.x + .046 * activity;
        spread = evolution.y * celestialGaussian((rad - movingFront - .55 * broken) / .063)
               * (.30 + .70 * knots);
    }
    vec3 oxygen = vec3(.18, .67, .90);
    vec3 hydrogen = mix(vec3(.93, .29, .13), tint, .31);
    vec3 light = 2.55 * hydrogen * front * (.38 + .62 * knots) * knotsFine
            + oxygen * (2.15 * shock + .59 * stream + (.65 + .48 * activity) * spread);
    return vec4(light, .70 * front + .22 * stream + .09 * spread);
}

vec4 celestialPlanetary(vec3 p, vec3 tint, float phase, float drift, float activity) {
    float height = abs(p.y);
    float side = sign(p.y);
    vec2 offAxis = p.xz - side * height * height * vec2(.11 * cos(phase), .07 * sin(phase));
    float radial = length(offAxis);
    float azimuth = radial > .0001 ? atan(offAxis.y, offAxis.x) : 0.0;
    float h = (height - .59) / (.59 + .07 * side);
    float petal = .034 * cos(4.0 * azimuth + phase + height * 3.7 + .28 * drift);
    float width = sqrt(max(0.0, 1.0 - h * h)) * (.37 + petal + .022 * activity) * (1.0 + .12 * side);
    float span = smoothstep(.11, .30, height) * (1.0 - smoothstep(1.05, 1.22, height));
    float shell = span * celestialGaussian((radial - width) / .092);
    float rim = span * celestialGaussian((radial - width - .052) / .075) * smoothstep(.35, .82, height);
    float torus = celestialGaussian((length(p.xz) - .30) / .118) * celestialGaussian(p.y / .112);
    float core = exp(-dot(p, p) / .0100);
    vec3 oxygen = vec3(.12, .80, .60);
    vec3 nitrogen = mix(vec3(.84, .21, .41), tint, .33);
    vec3 light = oxygen * (2.85 * shell + .55 * torus) + nitrogen * (2.30 * rim + 1.10 * torus)
            + vec3(.80, .91, 1.0) * ((7.6 + .25 * drift) * core);
    return vec4(light, .74 * shell + .96 * torus + .13 * rim);
}

// Emissivity and extinction per object radius, in local coordinates where +Y is the polar axis.
vec4 celestialMedium(int type, vec3 materialPosition, vec3 tint, float phase,
                     vec3 evolution, float detail, float activity, bool specialEffects) {
    float distanceSquared = dot(materialPosition, materialPosition);
    if (distanceSquared >= 1.27 * 1.27) return vec4(0.0);
    float outer = 1.0 - smoothstep(1.00, 1.27, sqrt(distanceSquared));
    if (type >= CELESTIAL_BLACK_HOLE && type <= CELESTIAL_QUASAR)
        return outer * celestialAccretion(type, materialPosition, tint, phase, evolution, detail, activity, specialEffects);
    if (type == CELESTIAL_PULSAR)
        return outer * celestialPulsar(materialPosition, tint, phase, evolution, activity, specialEffects);
    if (type == CELESTIAL_SUPERNOVA_REMNANT)
        return outer * celestialRemnant(materialPosition, tint, phase, evolution, detail, activity, specialEffects);
    if (type == CELESTIAL_PLANETARY_NEBULA)
        return outer * celestialPlanetary(materialPosition, tint, phase, evolution.x, activity);
    return vec4(0.0);
}
