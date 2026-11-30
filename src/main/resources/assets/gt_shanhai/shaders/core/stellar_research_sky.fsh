#version 150

#moj_import <gt_shanhai:stellar_photosphere.glsl>

in vec2 skyUv;
out vec4 fragColor;

uniform float SkyTime;
uniform float SkyAspect;
uniform vec2 SkyParallax;
uniform float ResearchBand;
uniform float ResearchQuality;
uniform int ResearchEffects;
uniform float ResearchFold;
uniform float StartupWave;
uniform vec3 StellarState;

const float TAU = 6.28318530718;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 base = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(base), hash(base + vec2(1,0)), f.x),
               mix(hash(base + vec2(0,1)), hash(base + vec2(1,1)), f.x), f.y);
}

float bandLine(float value, float width) {
    float d = abs(fract(value + 0.5) - 0.5);
    return 1.0 - smoothstep(width, width + max(fwidth(value) * 0.7, 0.002), d);
}

float stars(vec2 p, float density, float time) {
    vec2 cell = floor(p);
    vec2 center = vec2(hash(cell + 17.0), hash(cell - 7.0)) * 0.70 + 0.15;
    float star = hash(cell);
    float size = max(length(fwidth(p)), 0.018);
    float shape = 1.0 - smoothstep(size * 0.25, size * 1.3 + 0.024, length(fract(p) - center));
    return shape * smoothstep(density, 1.0, star) * (0.85 + 0.15 * sin(time * 11.0 + star * 29.0));
}

vec2 rotatePlane(vec2 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, -s, s, c) * p;
}

float stroke(float signedDistance, float halfWidth) {
    float pixel = max(fwidth(signedDistance), 0.00025);
    return 1.0 - smoothstep(halfWidth - pixel * .65, halfWidth + pixel * .65, abs(signedDistance));
}

vec3 ringAssembly(vec2 position, float radius, float slope, float tilt, float phase, vec3 signal, float disc) {
    vec2 p = rotatePlane(position, tilt);
    vec2 orbital = vec2(p.x, p.y / slope);
    float r = length(orbital);
    // The local ellipse gradient turns the radial distance into a screen-space signed distance.
    float distance = (r - radius) / max(length(vec2(orbital.x, orbital.y / slope)) / max(r, .001), 1.0);
    vec2 direction = r > .0001 ? orbital / r : vec2(1.0, 0.0);
    float angle = atan(direction.y, direction.x + .00001);
    float angularPixel = length(fwidth(direction));
    float tooth = 1.0 - smoothstep(.10, .10 + min(.65, angularPixel * 48.0), 1.0 - cos(angle * 48.0));
    float gate = 1.0 - smoothstep(.15, .15 + min(.70, angularPixel * 12.0), 1.0 - cos(angle * 12.0));
    float scan = pow(max(0.0, cos(angle - phase)), 18.0);
    float steel = stroke(distance, .006) * (.32 + .68 * gate);
    float rails = stroke(abs(distance) - .010, .0012);
    float bevel = stroke(distance + .007, .0014);
    float bolts = stroke(distance + .015, .0021) * tooth;
    float channel = stroke(distance - .002, .0015) * gate;
    float lighting = .46 + .46 * smoothstep(-.6, .65, dot(direction, vec2(-.40, .86)));
    float occlusion = 1.0 - disc * smoothstep(-.003, .003, p.y);
    vec3 frame = vec3(.15, .20, .26) * (steel + rails * .62) + vec3(.30, .37, .43) * (bevel * .66 + bolts);
    return (frame + signal * channel * (.28 + .42 * scan) * (.55 + .45 * StellarState.z)) * lighting * occlusion;
}

const vec3 SPECTRA[8] = vec3[8](
    vec3(1.0, .44, .24), vec3(1.0, .75, .37), vec3(.85, .91, 1.0), vec3(.45, .69, 1.0),
    vec3(1.0, .32, .18), vec3(.36, .57, 1.0), vec3(.74, .51, 1.0), vec3(.52, .85, 1.0)
);

void main() {
    float level = min(3.0, ResearchBand);
    vec3 teal = vec3(0.17, 0.57, 0.61);
    vec3 blue = vec3(0.22, 0.42, 0.78);
    vec3 purple = vec3(0.49, 0.31, 0.75);
    vec3 gold = vec3(0.70, 0.53, 0.29);
    vec3 tone = mix(mix(teal, blue, clamp(level, 0.0, 1.0)), purple, clamp(level - 1.0, 0.0, 1.0));
    tone = mix(tone, gold, clamp(level - 2.0, 0.0, 1.0));

    vec2 p = (skyUv - 0.5) * vec2(SkyAspect, 1.0);
    vec2 field = p + SkyParallax * 0.10;
    float radius = length(field * vec2(0.83, 1.0));
    vec2 curved = field;
    if ((ResearchEffects & 4) != 0 && level >= 1.5 && ResearchQuality >= 0.5) {
        float lens = exp(-radius * radius * 12.0) * (0.14 + 0.02 * sin(SkyTime * 4.0));
        curved += field * lens * (level - 1.0);
    }
    if ((ResearchEffects & 4) != 0 && ResearchFold > 0.0) {
        float strain = exp(-radius * radius * 6.0) * ResearchFold;
        curved += (field * 0.87 + vec2(-field.y, field.x) * 0.39) * strain;
    }

    vec3 outColor = vec3(0.022, 0.038, 0.069);
    vec2 grid = curved * 15.0;
    float atlas = max(bandLine(grid.x, .004), bandLine(grid.y, .004));
    float gravity = length(curved * vec2(0.77,1.0));
    float tracery = bandLine(gravity * (5.0 + level * .35) + .08 * sin(gravity * 14.0 - SkyTime * 3.0), .008);
    outColor += tone * (atlas * 0.028 + tracery * 0.055) * (0.7 + 0.3 * exp(-radius));
    if (StartupWave > 0.0 && StartupWave < 1.0) {
        float sweep = 1.0 - smoothstep(.008, .075, abs(radius - StartupWave * .76));
        float signal = sweep * sin(StartupWave * 3.14159265);
        outColor += vec3(.20, .69, .84) * signal * (.010 + atlas * .105 + tracery * .026);
    }
    if ((ResearchEffects & 2) != 0 && ResearchQuality >= 0.5) {
        vec2 drift = vec2(cos(SkyTime), sin(SkyTime)) * .24;
        float mist = noise(curved * 4.4 + drift);
        if (ResearchQuality >= 0.75) mist = mist * .72 + noise(curved * 9.8 - drift * .54) * .28;
        outColor += tone * smoothstep(.44, .87, mist) * (.058 + level * .014);
    }
    if ((ResearchEffects & 1) != 0) {
        float farStars = stars((p + SkyParallax * .04) * 84.0, 0.923, SkyTime);
        float nearStars = ResearchQuality >= .5 ? stars((curved + SkyParallax * .13) * 39.0, .947, SkyTime + 3.0) : 0.0;
        outColor += vec3(.60, .78, .93) * (farStars * .27 + nearStars * .48);
    }
    vec2 stellar = p - vec2(SkyAspect * .13, -.01) + SkyParallax * .045;
    float stellarRadius = .122 + .013 * clamp(StellarState.y, 0.0, 1.0);
    float distance = length(stellar) - stellarRadius;
    float antialias = max(fwidth(distance), .0003);
    vec3 thermal = SPECTRA[int(clamp(StellarState.x, 0.0, 7.0))];
    vec3 steelSignal = mix(thermal, tone, .60);
    float disc = 0.0;
    if ((ResearchEffects & 8) != 0) {
        disc = 1.0 - smoothstep(-antialias, antialias, distance);
        float altitude = max(distance, 0.0) / stellarRadius;
        vec2 direction = stellar / max(length(stellar), .001);
        float angle = atan(direction.y, direction.x + .000001);
        float filament = pow(.5 + .5 * cos(12.0 * angle + altitude * 6.0 - SkyTime * 3.0), 4.0);
        float halo = exp(-altitude * 12.0) * (.12 + .13 * filament * (1.0 + StellarState.z));
        outColor += thermal * (halo + stroke(distance, .0016) * .09);
        if (distance < .008) {
            vec2 p = rotatePlane(stellar / stellarRadius, .21);
            float mu = sqrt(max(0.0, 1.0 - dot(p, p)));
            vec3 normal = normalize(vec3(p, mu));
            vec3 drift = vec3(cos(SkyTime * 3.0), sin(SkyTime * 3.0), sin(SkyTime * 2.0)) * .48;
            float heat = stellarConvection(normal, SkyTime * 2.0, drift, .34 + .52 * StellarState.z,
                smoothstep(.2, .8, ResearchQuality));
            float contact = exp(-abs(normal.y) * 14.0) * pow(.5 + .5 * cos(angle * 3.0 - SkyTime * 7.0), 7.0);
            heat += .23 * contact * StellarState.z;
            vec3 light = mix(thermal * .38, mix(thermal, vec3(1.0, .97, .93), .62), smoothstep(.17, .83, heat));
            light *= (.57 + .43 * sqrt(mu)) * (.55 + .45 * StellarState.y);
            outColor = mix(outColor, light * .83 + thermal * pow(1.0 - mu, 4.0) * .19, disc);
        }
    }
    if ((ResearchEffects & 16) != 0) {
        float resonance = smoothstep(.06, .48, ResearchFold);
        vec3 orbitSignal = mix(steelSignal, vec3(.90, .75, .51), resonance * .4);
        outColor += ringAssembly(stellar, .238, .53, mix(-.43, -.32, resonance), SkyTime * 7.0, orbitSignal, disc);
        outColor += ringAssembly(stellar, .285, .43, mix(.51, .38, resonance), -SkyTime * 5.0, orbitSignal, disc) * .85;
        if (ResearchQuality >= .5) outColor += ringAssembly(stellar, .339, .60, mix(-.21, -.32, resonance), SkyTime * 3.0, orbitSignal, disc) * .62;
        if (ResearchQuality >= .75) outColor += ringAssembly(stellar, .177, .64, mix(.21, .38, resonance), -SkyTime * 9.0, orbitSignal, disc) * .60;
    }
    outColor *= (1.0 - 0.27 * smoothstep(.33, .94, length(skyUv - 0.5))) * (1.0 - 0.58 * ResearchFold);
    fragColor = vec4(outColor, 1.0);
}
