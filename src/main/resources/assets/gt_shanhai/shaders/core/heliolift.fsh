#version 150

in vec2 uv;
in vec3 point;
in vec3 eye;
flat in vec3 normal;
flat in int material;
uniform float DockTime;
uniform vec3 DockLight;
uniform ivec4 Services;
out vec4 fragColor;

const vec3 red = vec3(1.0, .153, .264);
const vec3 white = vec3(1.0, .84, .82);

float stroke(float d, float width, float aa) {
    return 1.0 - smoothstep(width - aa, width + aa, abs(d));
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 axis = b - a;
    return length(p - a - axis * clamp(dot(p - a, axis) / dot(axis, axis), 0.0, 1.0));
}

// Import and export differ in arrow direction as well as colour.
float symbol(vec2 p, int kind, float aa) {
    float d;
    if (kind == 5) {
        d = min(segment(p, vec2(.13,.44), vec2(-.19,-.03)),
                segment(p, vec2(.19,.03), vec2(-.13,-.44)));
        d = min(d, segment(p, vec2(-.19,-.03), vec2(.19,.03)));
    } else if (kind >= 6) {
        d = abs(abs(p.y) - .21 + .55 * abs(p.x));
        d = max(d, abs(p.x) - .25);
    } else if (kind == 0) {
        d = max(abs(p.y), abs(p.x) - .21);
    } else {
        vec2 q = p - vec2(0,.13);
        if (kind < 3) {
            d = abs(max(abs(q.x), abs(q.y)) - .20);
            d = min(d, max(abs(q.x), abs(q.y - .11) - .07));
        } else {
            d = abs(q.y < 0.0 ? length(q) - .20 : abs(q.x) + q.y * .64 - .20);
            d = max(d, q.y - .31);
        }
        float dir = (kind == 1 || kind == 3) ? -1.0 : 1.0;
        d = min(d, segment(vec2(abs(p.x), (p.y + .32) * dir), vec2(0,.095), vec2(.20,-.045)));
    }
    return stroke(d, kind == 5 ? .064 : .044, aa);
}

// UV runs from -1 to +1 across each aperture. The controller has a separate optical iris.
vec3 aperture(float aa) {
    float r = length(uv);
    float a = atan(uv.y, uv.x);
    float ticks = abs(fract(a * 3.8197186 + .5) - .5);
    float rim = stroke(r - .884, .054, aa);
    float index = stroke(r - .745, .043, aa) * stroke(ticks, .12, aa);
    vec3 c = vec3(.055,.039,.076) + vec3(.08,.045,.059) * stroke(r - .80, .095, aa);
    if (material == 8) {
        float angle = a + .242 * DockTime;
        float arc = smoothstep(-.80, -.57, cos(angle * 3.0));
        float blade = fract(a * 1.9098593 - r * 1.25);
        float focus = 1.0 - smoothstep(.095, .125 + aa, r);
        c += vec3(.29,.075,.134) * blade * stroke(r - .51, .214, aa);
        c += red * (rim + index + arc * stroke(r - .612, .032, aa));
        c += vec3(1.12,.074,.14) * (.60 * exp(-10.0 * r * r) + stroke(r - .268, .045, aa));
        c += white * (.87 * focus + .61 * stroke(r - .882, .013, aa));
        c += vec3(.70,.26,.36) * arc * stroke(r - .567, .008, aa);
    } else {
        int id = max(material - 16, 0);
        int kind = material == 9 ? 6 : (Services[id / 10] >> ((id % 10) * 3)) & 7;
        vec3 tint = kind == 0 ? vec3(.51,.106,.165) : kind == 5 ? vec3(1.0,.62,.19) :
                    kind == 3 || kind == 4 ? vec3(.29,.81,1.0) :
                    kind == 2 ? vec3(1.0,.49,.30) : vec3(1.0,.22,.35);
        c += tint * (rim + .75 * index + .28 * stroke(r - .6, .016, aa));
        c += (kind == 0 ? tint : mix(tint, white, .81)) * symbol(uv, kind, aa);
    }
    return c;
}

// Keep the same star-relative mottling scale as the nearby HLR1 truss.
float grain(vec3 cell) {
    vec3 p = fract(floor(cell) * .1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z) - .5;
}

vec3 steel(vec3 n, vec3 v, float aa) {
    vec3 toStar = -normalize(point);
    vec3 key = normalize(vec3(.42,.77,-.46));
    float nl = max(dot(n, key), 0.0);
    float glass = pow(max(dot(reflect(-v, n), key), 0.0), 17.0);
    float edge = pow(clamp(1.0 - dot(n, v), 0.0, 1.0), 3.0);
    vec3 metal = material == 1 ? vec3(.305,.238,.293) :
                 material == 2 ? vec3(.083,.063,.104) :
                 material == 3 ? vec3(.455,.081,.147) :
                 material == 4 ? vec3(.237,.134,.192) : vec3(.192,.153,.222);

    // Machined plates with scored seams, fasteners and heat sink fins. Fade subpixel details.
    vec2 panel = abs(fract(uv * vec2(.5, 1.0)) - .5) * vec2(2.0, 1.0);
    float seam = min(1.0 - panel.x, .5 - panel.y);
    float joint = stroke(seam, .018, aa);
    float lip = stroke(seam - .038, .012, aa);
    float stud = stroke(length(panel - vec2(.909,.409)) - .026, .013, aa);
    float groove = material == 4 ? stroke(fract(uv.x * 6.0) - .5, .20, 6.0 * aa) : 0.0;
    float detail = 1.0 - smoothstep(.024, .235, aa);
    metal *= 1.0 + detail * (-.55 * joint + .35 * lip + .87 * stud - .48 * groove);
    float flecks = .23 * grain(point * 6.2) * detail + .21 * grain(point * 1.24);
    float ambient = .63 + .37 * nl + .075 * n.y;
    float inward = max(dot(n, toStar), 0.0);
    vec3 c = metal * (ambient + flecks) + vec3(.28,.22,.32) * (glass + .43 * edge);
    c += DockLight * (.13 + inward) * (.93 + .51 * flecks);

    // Light caught by the housings stays on the metal, with the same world depth as the plate.
    float heat = 0.0;
    if (point.y > 7.5) {
        float side = abs(abs(point.z) - 26.0);
        float spine = abs(fract((point.x - 96.0) * .2 + .5) - .5);
        float bank = abs(point.y - 16.0);
        if (point.x > 115.8) {
            float row = min(bank, abs(bank - 3.75));
            heat = exp2(-4.2 * row) * (1.0 - smoothstep(6.3, 8.6, side));
        } else {
            heat = exp2(-14.0 * spine) * .51;
        }
    } else if (abs(point.z) < 3.7 && point.x > 0.0 && point.x < 92.0) {
        float radius = length(point.yz);
        heat = .65 * exp2(-7.0 * abs(radius - .55)) +
                .55 * exp2(-9.0 * abs(abs(point.z) - 2.22));
    } else {
        float lane = abs(length(point.xz) - 107.0);
        float rail = abs(lane - 3.0);
        float gap = min(abs(point.y - 1.94), abs(point.y + 5.0));
        heat = exp2(-2.5 * (gap + rail)) + .52 * exp2(-3.0 * (abs(point.y + 1.9) + abs(lane - 4.0)));
        if (material == 1 && abs(point.y - 3.42) < .01) {
            c += red * stroke(rail, .094, min(.09, aa)) * .85;
        }
    }
    return c + vec3(.46,.045,.084) * heat;
}

void main() {
    float aa = max(max(fwidth(uv.x), fwidth(uv.y)) * .67, .0005);
    vec3 v = normalize(eye);
    vec3 n = faceforward(normalize(normal), -v, normal);
    vec3 color;
    if (material >= 8) {
        color = aperture(min(aa, .114));
    } else if (material == 5 || material == 6) {
        float wave = .5 + .5 * cos(dot(point, vec3(.38,.7,-.21)) - 1.57 * DockTime);
        float dash = stroke(fract(uv.x * .36) - .5, .019, aa * .36);
        float bright = stroke(fract(uv.x * .36) - .44, .010, aa * .36);
        color = material == 6 ? mix(red, white, .66 + .23 * wave) :
                mix(red, white, .057 + .18 * wave + .51 * bright) * (1.0 - .55 * dash);
    } else {
        color = steel(n, v, aa);
    }
    fragColor = vec4(color, 1.0);
}
