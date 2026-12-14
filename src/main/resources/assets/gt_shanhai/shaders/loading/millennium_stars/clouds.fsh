#version 150
in vec2 uv;
out vec4 color;
uniform int uKind, uDetail;
uniform float uSeed, uAspect;

float hash(vec2 p) {
    vec3 v = fract(p.xyx * vec3(.1031, .1030, .0973));
    v += dot(v, v.yzx + 33.33);
    return fract((v.x + v.y) * v.z);
}
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1., 0.)), f.x),
               mix(hash(i + vec2(0., 1.)), hash(i + vec2(1.)), f.x), f.y);
}
float dust(vec2 p) {
    float a = .52, s = 0.;
    for (int i = 0; i < 7; i++) {
        if (i >= 3 + uDetail) break;
        s += a * noise(p);
        p = mat2(1.63, 1.21, -1.21, 1.63) * p + vec2(13.7, 5.3);
        a *= .50;
    }
    return s;
}
float ribbon(float distance, float width) {
    return exp(-abs(distance) / width);
}
void main() {
    vec2 rnd = vec2(mod(uSeed, 256.), floor(uSeed / 256.)) / 255.;
    vec2 p = (uv - .5) * vec2(uAspect, 1.);
    vec2 s = p * 3.6 + rnd * 41.;
    float n = dust(s);
    float turbulent = dust(s * 2.7 + vec2(n, -n) * 2.3);
    float ash = dust(s * 12.3 - n * 4.);
    float density = smoothstep(.18, .84, .53 * n + .37 * turbulent + .1 * ash);
    float veil = smoothstep(.37, .75, turbulent * .75 + .25 * ash);
    vec3 light;
    if (uKind == 0) {
        // A blue-white galactic plane, split by a dark particulate ridge.
        float plane = p.y - (.36 + .45 * rnd.x) * p.x + .18 + .25 * (rnd.y - .5);
        float split = plane + .20 * (n - .5) + .10 * (turbulent - .5);
        float lane = ribbon(split, .036) * (.46 + .54 * veil);
        float mass = ribbon(plane, .19) * (.20 + 1.14 * density);
        light = mix(vec3(.076, .15, .34), vec3(.19, .38, .44), n) * mass;
        light += vec3(.42, .45, .47) * ribbon(abs(split) - .046, .046) * density;
        light *= 1. - .88 * lane;
    } else if (uKind == 1) {
        // Wind-blown edge of a warm emission cloud, above a cool cavity.
        vec2 a = p - vec2(.26 + rnd.x * .23, -.23 + .08 * rnd.y);
        float b = length(a * vec2(.78, 1.12)) - .61 + (n - .5) * .32;
        float front = b + .083 * (turbulent - .51) + .026 * (ash - .5);
        light = vec3(.43, .19, .083) * density * ribbon(b, .23);
        light += vec3(.66, .44, .23) * ribbon(front, .040) * (.11 + .89 * veil);
        light += vec3(.077, .079, .19) * ribbon(front + .13, .11) * (1. - density);
        light *= .26 + .74 * smoothstep(-.09, .0, front);
    } else if (uKind == 2) {
        // Swept magnetic curtains with separate violet and cyan filaments.
        float h = p.y + p.x * .6 - .27 + .3 * (rnd.y - .5) + .07 * sin(5. * p.x + rnd.x * 5.);
        h += .26 * (n - .5) + .083 * (turbulent - .5);
        float sheets = ribbon(h, .073) + .58 * ribbon(h + .205 + .04 * ash, .042);
        light = vec3(.28, .12, .38) * ribbon(h, .26) * density;
        light += mix(vec3(.075,.31,.39), vec3(.5,.21,.35), smoothstep(-.25,.03,h)) * sheets * (.28 + veil);
        light *= .52 + .57 * smoothstep(.28,.69,ash);
    } else {
        // An inclined spiral with a compact, off-axis nucleus and broken dust arms.
        vec2 q = p - vec2(mix(-.07,.01,rnd.x) * uAspect, .21 + .13 * rnd.y);
        q = mat2(.91,-.415,.415,.91) * q;
        q.y *= 2.6;
        float r = max(.0001, length(q));
        float a = atan(q.y, q.x) + 2.25 * log(.024 + r) + rnd.y * 3. + .84 * (n - .5);
        float arms = pow(max(0., .5 + .5 * cos(2. * a)), 3.5) * (.12 + 1.5 * veil);
        float disc = exp(-r * 4.2);
        light = vec3(.19,.33,.53) * (.26 + arms) * disc;
        light += vec3(.68,.53,.41) * exp(-r * 21.) + vec3(.39,.41,.55) * exp(-r * 63.);
        light += vec3(.055, .083, .16) * density * ribbon(p.y + .48 * p.x + .02, .25);
    }
    vec3 envelope = vec3(.012,.024,.066) * n + vec3(.033,.018,.055) * turbulent;
    color = vec4(envelope + light, 1.);
}
