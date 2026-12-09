#version 150
in vec2 SkyNdc;
uniform vec4 SkyCamera;
uniform vec2 SkyOptics;
uniform float SkyDetail;
uniform float SkyPhase;
out vec4 fragColor;

float hash3(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787));
    p += dot(p, p.yxz + 19.19);
    return fract((p.x + p.y) * p.z);
}

float noise3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 lo = vec4(hash3(i), hash3(i + vec3(1,0,0)), hash3(i + vec3(0,1,0)), hash3(i + vec3(1,1,0)));
    vec4 hi = vec4(hash3(i + vec3(0,0,1)), hash3(i + vec3(1,0,1)), hash3(i + vec3(0,1,1)), hash3(i + vec3(1,1,1)));
    vec4 a = mix(lo, hi, f.z);
    return mix(mix(a.x, a.y, f.x), mix(a.z, a.w, f.x), f.y);
}

float lobe(vec3 p, vec3 center, vec3 radius) {
    vec3 q = (p - center) / radius;
    return exp(-dot(q, q));
}

// The stellar directions are measured; this bounded gas field is art near Orion, not a sky survey.
vec3 orionGas(vec3 ray) {
    const vec3 center = vec3(.10710, .98982, -.09396);
    const vec3 east = vec3(-.99420, .10757, 0.0);
    vec3 north = cross(center, east);
    vec3 axisX = -.95534 * east - .29552 * north;
    vec3 axisY = -.29552 * east + .95534 * north;
    vec3 rx = vec3(dot(ray, axisX), dot(ray, axisY), dot(ray, center));
    if (rx.z < .87) return vec3(0.0);
    const vec3 scale = vec3(1.57, 1.15, .97);
    vec3 start = vec3(0.0, 0.0, -4.4 / scale.z), rayLocal = rx / scale;
    float a = dot(rayLocal, rayLocal), b = dot(start, rayLocal), c = dot(start, start) - 1.0;
    float disc = b * b - a * c;
    if (disc <= 0.0) return vec3(0.0);
    float root = sqrt(disc);
    float t0 = (-b - root) / a, ds = (2.0 * root / a) / 9.0;
    vec3 tide = .028 * vec3(sin(SkyPhase), sin(2.0 * SkyPhase), .5 * cos(SkyPhase));
    vec3 glow = vec3(0.0);
    float transmit = 1.0;
    for (int i = 0; i < 9; ++i) {
        vec3 p = start + rayLocal * (t0 + (float(i) + .5) * ds);
        float boundary = 1.0 - smoothstep(.34, 1.0, dot(p, p));
        vec3 q = p + tide;
        float bend = noise3(q * 4.1 + vec3(5.1, 3.7, 2.0));
        q.y += .24 * (bend - .5);
        float grain = noise3(q * vec3(13.0, 18.0, 9.0) + vec3(4.0, 1.1, 8.0));
        float ridge = smoothstep(.21, .74, .43 * bend + .57 * grain);
        float wingA = lobe(q, vec3(-.36, .24, .22), vec3(.61, .35, .65));
        float wingB = lobe(q, vec3(.34, -.23, .09), vec3(.43, .26, .58));
        float cavity = lobe(p, vec3(-.03, -.035, -.11), vec3(.25, .14, .99));
        float knot = lobe(q, vec3(.34, -.10, -.04), vec3(.105, .095, .25));
        float arc = exp(-20.0 * abs(length((q.xy + vec2(.11, .04)) * vec2(.84, 1.52)) - .55
                                + .09 * sin(q.x * 8.0 + q.z * 4.0) - .10 * grain));
        float wall = lobe(p, vec3(.05, -.06, -.40), vec3(.87, .43, .29))
                     * exp(-8.3 * abs(q.y + .29 * q.x - .07 * sin(q.x * 6.0)));
        float dust = boundary * (1.05 * wall + 1.6 * cavity * (1.0 - smoothstep(-.54, .06, p.z)));
        float field = boundary * (.47 * wingA + .53 * wingB + .38 * arc * wingA + .53 * knot)
                      * (.17 + .88 * ridge) * (1.0 - .94 * smoothstep(.05, .74, cavity));
        vec3 cool = mix(vec3(.10, .22, .54), vec3(.04, .43, .53), smoothstep(.28, .74, bend));
        vec3 tone = mix(vec3(.54, .11, .245), cool, smoothstep(-.22, .27, q.y + .14 * q.x));
        tone = mix(tone, vec3(.75, .44, .235), .30 * knot);
        glow += transmit * tone * field * ds;
        transmit *= exp(-ds * (dust + .26 * field));
        if (transmit < .09) break;
    }
    return glow;
}

void main() {
    vec3 center = vec3(SkyCamera.xy * SkyCamera.z, SkyCamera.w);
    vec3 east = vec3(-SkyCamera.y, SkyCamera.x, 0.0);
    vec3 north = cross(center, east);
    vec2 scale = SkyOptics.x * vec2(SkyOptics.y, 1.0);
    vec3 ray = normalize(center - east * SkyNdc.x * scale.x + north * SkyNdc.y * scale.y);
    vec3 floorColor = mix(vec3(.018, .026, .047), vec3(.032, .042, .066),
                          smoothstep(-.64, .40, ray.z));
    vec3 gas = SkyDetail > .5 ? orionGas(ray) : vec3(0.0);
    fragColor = vec4(floorColor + .86 * (1.0 - exp(-gas * 2.15)), 1.0);
}
