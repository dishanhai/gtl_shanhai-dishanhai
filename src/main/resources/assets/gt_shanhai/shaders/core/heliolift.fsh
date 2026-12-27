#version 150

uniform vec3 Tint;
uniform float HelioPhase;
uniform float Gain;
uniform float Daylight;
flat in int role;
flat in float seed;
in float energy;
flat in float span;
in vec2 local;
flat in vec2 accent;
in vec3 field;
out vec4 fragColor;

float sq(float x) { return x * x; }

// A straight incandescent column. The stellar foot is broader and hotter than the receiving throat.
// Use the pixel footprint at grazing angles so that the far channels still have a continuous core.
vec3 stream() {
    float x = clamp(local.x / max(span, 0.001), 0.0, 1.0);
    float d = 2.25 * local.y;
    float footprint = max(0.012, 0.42 * fwidth(d));
    float flow = 12.566371 * x - 6.0 * HelioPhase + seed;
    float packet = pow(0.5 + 0.5 * cos(flow + 0.52 * sin(flow)), 3.0);
    float launch = exp(-5.0 * x);
    float sink = exp(-9.0 * (1.0 - x));
    float radius = 0.118 + 0.30 * launch + 0.035 * sink + 0.021 * packet;
    float spread = sqrt(sq(radius) + sq(footprint));
    float core = exp(-sq(d / spread)) * (radius / spread);
    float sheath = exp(-sq(d / (0.36 + 0.84 * launch + 0.12 * sink)));
    float haze = exp(-sq(d / (1.52 + 0.67 * launch)));
    float streamers = 0.0;
    float waist = 4.0 * x * (1.0 - x);
    for (int i = 0; i < 3; ++i) {
        float phase = seed + float(i) * 2.094395;
        float slide = 18.84956 * x - 8.0 * HelioPhase + phase;
        float drift = sin(4.1 * x - 2.0 * HelioPhase + phase);
        float distanceToStrand = d - (0.22 + 0.24 * waist + 0.67 * launch) * drift;
        float arc = exp(-sq(distanceToStrand / (0.046 + footprint)));
        streamers += arc * (0.082 + 0.52 * pow(0.5 + 0.5 * cos(slide), 6.0)) * waist;
    }
    vec3 heat = mix(vec3(1.0, 0.115, 0.20), vec3(1.0, 0.53, 0.54), launch);
    vec3 beam = heat * (0.53 * sheath + 0.17 * haze + streamers);
    beam += vec3(1.0, 0.67, 0.63) * core * (0.69 + 0.45 * packet + 1.17 * launch);
    return beam * (1.0 - smoothstep(1.22, 1.65, abs(local.y)));
}

vec3 glow() {
    float r2 = dot(local, local);
    if (role == 8) {
        // Transverse distance in blocks. The core heats the lens white, the collar catches red spill.
        return vec3(1.0, 0.68, 0.55) * (1.08 * exp(-1.76 * r2))
             + vec3(1.0, 0.105, 0.18) * (0.60 * exp(-0.39 * r2));
    }
    if (r2 >= 1.0) discard;
    float skirt = exp(-5.5 * r2);
    if (role == 1) {
        float axis = exp(-2000.0 * sq(local.y) - 4.8 * sq(local.x));
        float needle = exp(-2940.0 * sq(local.x) - 23.0 * sq(local.y));
        float hot = 1.34 * exp(-118.0 * r2) + 0.31 * exp(-26.0 * r2);
        vec3 veil = mix(vec3(1.0, 0.095, 0.23), Tint, 0.22);
        return vec3(1.0, 0.85, 0.80) * (hot + (0.21 + 0.18 * accent.y) * axis + 0.12 * needle)
             + veil * (0.41 * skirt + 0.54 * exp(-36.0 * r2));
    }
    if (role == 2 || role == 3) {
        // Small emitters fuse into a continuous honeycomb. Only its junctions cast a broad glow.
        bool joint = role == 3;
        float d2 = r2 * sq(accent.y);
        float line = 0.52 * exp(-3.38 * d2) + 0.17 * exp(-1.08 * d2);
        float soft = joint ? 0.163 * skirt : 0.066 * skirt;
        float flash = joint ? 0.58 * sq(accent.x) * exp(-5.0 * d2) : 0.0;
        return mix(Tint, vec3(1.0), 0.12 + 0.32 * accent.x) * line
             + Tint * soft + vec3(1.0, 0.95, 1.0) * flash;
    }
    if (role == 6) {
        float core = 0.85 * exp(-118.0 * r2) + 0.23 * exp(-28.0 * r2);
        float line = exp(-1200.0 * sq(local.y) - 7.0 * sq(local.x));
        return vec3(0.84, 0.90, 1.0) * (core + 0.18 * accent.y * line)
             + mix(Tint, vec3(0.58, 0.70, 1.0), 0.63) * (0.16 + 0.09 * accent.x) * skirt;
    }
    return vec3(1.0, 0.058, 0.15) * (0.29 * skirt + 0.65 * exp(-31.0 * r2));
}

// The same plasma field crosses the visible cap and the open space beyond the limb.
// Moving the camera changes the optical path, not the phase of a point on the sphere.
vec3 corona() {
    float facing = local.x;
    float d = local.y;
    float tide = sin(dot(field, vec3(3.65, 2.60, -2.25)) - 2.0 * HelioPhase);
    float swirl = cos(dot(field, vec3(-2.05, 3.45, 3.85)) - 3.0 * HelioPhase + 0.47 * tide);
    float arc = sin(dot(field, vec3(-8.9, -5.2, 6.7)) + HelioPhase + 1.8 * swirl);
    float trail = sin(dot(field, vec3(18.7, -11.1, -9.5)) - 2.0 * HelioPhase + 2.5 * arc);
    float plasma = 0.51 + 0.18 * tide + 0.17 * swirl + 0.095 * arc + 0.045 * trail;
    float belt = exp(-22.0 * sq(facing - 0.74 - 0.095 * tide));
    float haze = exp(-4.0 * d - 4.8 * sq(facing));
    float rim = exp(-13.0 * d - 14.8 * sq(facing));
    float veil = 0.026 + 0.057 * plasma + belt * (0.056 + 0.112 * plasma);
    veil += haze * (0.20 + 0.56 * plasma);
    vec3 light = Tint * veil + mix(Tint, vec3(1.0), 0.38) * rim * (0.098 + 0.15 * plasma);
    return light * (1.0 - smoothstep(0.32, 0.69, d));
}

void main() {
    vec3 light = role == 0 ? stream() : (role == 7 ? corona() : glow());
    light *= energy * Gain;
    // In daylight pure addition clips the plasma to white against the sky. Attenuate only
    // the background behind the gas. At night and on solid emitters this stays additive.
    float opacity = 0.0;
    if (role == 0 || role == 1) {
        opacity = min(0.96, light.r);
    } else if (role == 7) {
        float peak = max(max(light.r, light.g), light.b);
        opacity = min(0.76, 1.22 * peak) * (1.0 - smoothstep(0.13, 0.68, local.x));
        light *= 1.0 - 0.14 * Daylight * opacity;
    }
    fragColor = vec4(light, Daylight * opacity);
}
