#version 150

uniform vec4 Scene;  // aspect, seconds, observation mode, detail
uniform vec4 Camera; // damped pointer x/y, archive light, ceremony light
uniform float Terminal; // viewport reserved for foreground terminal content
uniform vec4 AstralTint; // sRGB scene light, astral background enabled
uniform vec4 AstralField; // seed, galactic axis, latitude at the center, curvature
in vec2 uv;
out vec4 fragColor;

const vec3 deep = vec3(.022, .046, .083);
const vec3 titanium = vec3(.22, .30, .37);
const vec3 gold = vec3(.84, .72, .52);

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * .1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1,0)), f.x),
               mix(hash(i + vec2(0,1)), hash(i + 1.0), f.x), f.y);
}

float stroke(float d, float w) {
    float aa = max(fwidth(d), .0007);
    return 1.0 - smoothstep(w, w + aa, abs(d));
}

vec3 stars(vec2 p, float count, float threshold, float time) {
    vec2 grid = p * count;
    vec2 cell = floor(grid);
    float id = hash(cell + count);
    vec2 at = vec2(hash(cell + 31.1), hash(cell + 78.3)) * .62 + .19;
    float d = length(fract(grid) - at);
    float bright = hash(cell + 45.0);
    float radius = mix(.015, .105, pow(bright, 4.0));
    float point = 1.0 - smoothstep(radius, radius + max(fwidth(grid.x), fwidth(grid.y)) * .58, d);
    float glimmer = bright > .94 ? .94 + .06 * cos(time * .36 + id * 92.0) : 1.0;
    vec3 color = mix(vec3(.50, .69, .94), vec3(1.0, .83, .65), hash(cell + 11.0));
    return color * point * (.20 + .43 * bright) * step(threshold, id) * glimmer;
}

vec3 celestial(vec3 sky, vec2 p, vec2 center, float radius, float time, bool moon) {
    vec2 q = (p - center) / radius;
    float d = length(q);
    vec3 light = normalize(vec3(-.62, -.77, .26));
    float limbLight = smoothstep(-.46, .80, dot(q, light.xy));
    if (d > 1.10) return sky;
    vec3 normal = vec3(q, sqrt(max(0.0, 1.0 - dot(q,q))));
    float day = smoothstep(-.22, .91, dot(normal, light));
    float haze = exp(-max(d - 1.0, 0.0) * 57.0) * limbLight;
    vec3 atmosphere = moon ? vec3(.23, .29, .39) * .18 : vec3(.29, .59, .76) * .45;
    sky += haze * atmosphere;
    float latitude = q.y + q.x * .38;
    float band = sin(latitude * 23.0 + noise(q * 3.0 + vec2(time / 240.0, 0)) * 2.0);
    float dust = noise(q * (moon ? 13.0 : 7.0) + vec2(time / 205.0, 0));
    float fine = Scene.w > 1.5 ? noise(q * 31.0 + vec2(time / 140.0, 0)) : .5;
    vec3 surface = moon ? vec3(.38, .41, .48) * (.61 + .50 * dust)
            : mix(vec3(.13, .25, .38), vec3(.39, .56, .67), .32 + .19 * band + .18 * dust + .14 * fine);
    vec3 body = deep * .36 + surface * day;
    body += atmosphere * pow(clamp(d, 0.0, 1.0), 14.0) * limbLight * .60;
    return mix(body, sky, smoothstep(.995, 1.005, d));
}

vec3 architecture(vec3 sky, vec2 u, float time) {
    float side = abs(u.x - .5) * 2.0;
    float rim = .036 + .134 * side * side;
    float deck = .92 - .119 * side * side;
    float rail = .81 - .115 * side * side;
    float depth = clamp((u.y - deck) / max(1.0 - deck, .08), 0.0, 1.0);
    vec3 reflection = mix(vec3(.077,.12,.19), vec3(.18,.14,.12), Camera.w * .65);
    float edge = .140 - .138 * clamp((u.y - rim) / max(deck - rim, .01), 0.0, 1.0);
    float column = .5 - abs(u.x - .5);
    vec3 alloy = mix(titanium * .36, titanium * .77, clamp((rim-u.y)*9.0, 0.0, 1.0));
    alloy += gold * .025 * Camera.w;
    sky = mix(sky, alloy, 1.0 - smoothstep(rim, rim + .002, u.y));
    sky = mix(sky, alloy * (.58 + .82 * smoothstep(0.0, edge, column)),
            (1.0 - smoothstep(edge - .004, edge, column)) * smoothstep(rim, rim+.002, u.y));
    sky += gold * (.16 * stroke(u.y - rim + .008, .0012) +
            .17 * stroke(u.y - rim + .023, .0011));
    sky += titanium * .31 * stroke(column - edge + .012, .0015) * smoothstep(rim, rim+.02, u.y);
    float window = smoothstep(edge - .002, edge + .004, column);
    float railing = smoothstep(rail,rail+.003,u.y) * (1.0-smoothstep(deck,deck+.003,u.y)) * window;
    sky = mix(sky, sky * .55 + titanium * .31, railing * .38);
    float post = abs(fract(u.x * 7.0 + .5) - .5);
    sky += railing * titanium * (.15 + .25 * (1.0 - smoothstep(.010, .026, post)));
    sky += window * titanium * (.63 * stroke(u.y - rail, .0014) + .34 * stroke(u.y - rail - .016, .0012));
    float lit = .83 + .17 * cos(time * .035);
    vec3 floorColor = mix(titanium * .57, deep * .48, depth);
    floorColor += reflection * exp(-12.0 * abs(u.x - .5)) * (1.0 - depth) * lit;
    float joint = abs(fract((u.x - .5) / (.145 + depth * .10)) - .5);
    floorColor += titanium * .30 * (1.0 - smoothstep(.005, .011, joint));
    sky = mix(sky, floorColor, smoothstep(deck-.001,deck+.002,u.y));
    sky += gold * (.43 * stroke(u.y - deck, .0019) + .24 * stroke(u.y - deck - .027, .0013));
    sky += gold * .17 * stroke(u.y - deck - .062, .0011);
    return sky;
}

vec3 instrument(vec3 sky, vec2 p, float time) {
    vec2 q = p - vec2(0,.948);
    float base = length(q / vec2(.136,.019));
    sky = mix(sky, vec3(.026,.062,.091), 1.0 - smoothstep(.96, 1.0, base));
    sky += titanium * .6 * stroke(base - .94, .035);
    q.y += .111;
    vec3 cyan = vec3(.27,.65,.74);
    sky += cyan * .12 * exp(-dot(q,q) * 450.0);
    float a = time * .055;
    float c = cos(a), s = sin(a);
    vec2 plane = mat2(c, -s, s, c) * q;
    float orbit = length(mat2(.92,-.39,.39,.92) * q / vec2(1,.28));
    sky += cyan * (.40 * stroke(orbit - .072, .001) + .16 * stroke(length(q) - .034, .001));
    sky += cyan * .29 * stroke(length(plane / vec2(.49,1)) - .048, .001);
    sky += cyan * .46 * (1.0 - smoothstep(.002,.004,length(plane - vec2(.021,.031))));
    return sky;
}

vec3 astralSky(vec2 p, float time) {
    float seed = AstralField.x;
    vec2 distant = p + Camera.xy * .26;
    vec2 broad = vec2(clamp(distant.x, -1.25, 1.25), distant.y);
    vec2 galaxy = distant;
    galaxy.y -= AstralField.z + AstralField.y * broad.x + AstralField.w * broad.x * broad.x * .24;

    // Low frequency structure places clusters along a band with a darker dust lane.
    float drift = sin(time * .043) * .091;
    float cloud = noise(galaxy * vec2(3.4, 8.0) + vec2(seed, drift));
    float band = exp(-abs(galaxy.y + (cloud - .5) * .17) * 5.9);
    float density = Camera.w;
    vec3 nearField = vec3(.0235, .0392, .0706);
    vec3 sky = nearField + AstralTint.rgb * Scene.z * (.024 + .038 * cloud) * band;
    if (Scene.w > .5) {
        float veil = noise(galaxy * vec2(8.0, 16.5) + vec2(drift, seed));
        float lane = smoothstep(.012, .10, abs(galaxy.y - (veil - .45) * .10));
        sky += AstralTint.rgb * Scene.z * band * lane * (.024 + .25 * cloud * veil);
    }
    float clusters = band * (.33 + .67 * cloud);
    vec2 starSeed = vec2(seed * .103, seed * .071);
    sky += stars(distant + starSeed, 106.0, .976 - density * (.09 + clusters * .19), time) * .35;
    if (Scene.w > .5) {
        vec2 nearStars = p + Camera.xy * .68 - starSeed;
        sky += stars(nearStars, 62.0, .982 - density * (.09 + clusters * .11), time) * .29;
    }
    if (Scene.w > 1.5) {
        sky += stars(distant - starSeed, 183.0, .992 - density * (.047 + clusters * .18), time) * .26;
    }
    vec2 remote = vec2((distant.x - .22) * 2.4, (galaxy.y + .11) * 6.2);
    sky += AstralTint.rgb * Scene.z * .21 * exp(-length(remote) * 4.0);
    float vignette = 1.0 - .55 * dot(uv - .5, uv - .5);
    return mix(nearField, sky * vignette, 1.0 - Camera.z * .86);
}

void main() {
    float time = Scene.y;
    vec2 p = vec2((uv.x - .5) * Scene.x, uv.y);
    if (AstralTint.a > .5) {
        fragColor = vec4(astralSky(p, time), 1.0);
        return;
    }
    vec2 distant = p + Camera.xy * .32;
    vec2 galaxy = vec2(distant.x, distant.y - .35 - .22 * distant.x);
    float drift = sin(time * .023) * .036;
    float cloud = noise(galaxy * vec2(3.3,11.0) + vec2(drift, 0));
    if (Scene.w > .5) cloud = cloud * .76 + noise(galaxy * vec2(10,28) - drift * 2.0) * .24;
    float dust = exp(-abs(galaxy.y + (cloud - .5) * .16) * 7.5);
    vec3 nebula = mix(vec3(.12,.18,.32), vec3(.24,.17,.36), Camera.z * .62 + cloud * .30);
    vec3 sky = deep + (nebula + AstralTint.rgb * .038) * dust * (.18 + .56 * cloud);
    float starGain = mix(1.0, .67, Terminal);
    sky += starGain * stars(distant + vec2(time * -.000018,0), 158.0, .83 - dust * .17, time);
    sky += starGain * stars(distant + vec2(.73,time * .000044), 85.0, .94 - dust * .10, time);
    if (Scene.w > 1.5) sky += starGain * stars(distant + vec2(-.42,time * -.000026), 243.0,.88 - dust * .11,time) * .44;
    vec2 remote = distant - vec2(-.16,.255);
    sky += vec3(.25,.26,.43) * exp(-length(mat2(.96,-.28,.28,.96)*remote*vec2(1,4)) * 69.0) * .56;
    vec2 sun = distant - vec2(-Scene.x*.247,.407);
    float sunRadius = length(sun);
    sky += gold * (.13 * exp(-sunRadius * 52.0) + .76 * exp(-sunRadius * 810.0));
    vec2 middle = p + Camera.xy * .63;
    float right = mix(.276, .386, Terminal) - Scene.z * .015;
    float down = mix(.765, .705, Terminal) - Scene.z * .024;
    sky = celestial(sky, middle, vec2(Scene.x * right, down), mix(.394, .364, Terminal), time, false);
    if (Scene.w > .5 || Terminal < .5) {
        sky = celestial(sky, middle, vec2(Scene.x * .166, .305), .026, time, true);
    }
    vec3 cabin = architecture(sky, uv + Camera.xy * .26, time);
    float workMask = smoothstep(.13,.35,uv.y) * (1.0-smoothstep(.84,.98,uv.y));
    sky = mix(cabin, sky, Terminal * workMask * .76);
    if (Scene.w > .5 || Terminal < .5) sky = instrument(sky, p + Camera.xy * .48, time);
    float vignette = .17 * dot(uv - .5, uv - .5);
    float exposure = .85 + Scene.z * .08 - Terminal * workMask * .12;
    fragColor = vec4(clamp(sky * (exposure - vignette), 0.0, 1.0), 1.0);
}
