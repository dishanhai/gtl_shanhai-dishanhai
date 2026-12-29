#version 150

in vec2 point;
flat in vec2 extent;
flat in ivec4 data;
uniform float MeterSegments;
out vec4 fragColor;

const float PI = 3.14159265;
const vec3 STEEL = vec3(.55, .65, .81);
const vec3 PALE = vec3(.93, .96, 1.);
const vec3 VIOLET = vec3(.81, .73, 1.);
const vec3 ICE = vec3(.69, .81, 1.);

float aa;

float cover(float d) {
    return 1. - smoothstep(-aa, aa, d);
}

float line(float d, float width) {
    return cover(abs(d) - max(width * .5, aa * .52));
}

float box(vec2 p, vec2 halfSize) {
    vec2 d = abs(p) - halfSize;
    return cover(max(d.x, d.y));
}

float period(float value, float spacing) {
    return abs(mod(value + .5 * spacing, spacing) - .5 * spacing);
}

vec4 plate(int kind, bool high, bool selected, bool hot, bool pressed) {
    bool panel = kind < 2;
    float radius = min(panel ? float(data.y) : (kind == 3 ? 2. : 3.), min(extent.x, extent.y));
    vec2 q = abs(point) - extent + radius;
    float d = radius - (length(max(q, 0.)) + min(max(q.x, q.y), 0.));
    float rim = line(d - .41, .62);
    vec2 uv = .5 + .5 * point / extent;
    float light = clamp(1. - .7 * uv.y - .3 * uv.x, 0., 1.);
    if (panel) {
        // Leave the five-tap scene refraction visible under a single, continuous rim.
        float frost = (kind == 0 ? .16 : .075) * light;
        vec3 tint = mix(vec3(.10, .16, .29), vec3(.17, .23, .38), light);
        float edge = rim * (.21 + .43 * light);
        return vec4(mix(tint, ICE, rim), max(frost, edge) * cover(-d));
    }
    vec3 rgb = mix(vec3(.055, .078, .14), vec3(.11, .15, .24), light);
    if (selected) rgb = mix(vec3(.10, .16, .28), vec3(.18, .265, .415), light);
    if (hot) rgb += selected ? vec3(.026, .036, .052) : vec3(.045, .066, .094);
    if (high) {
        rgb = selected ? vec3(.06, .12, .22) : vec3(.02);
        if (hot) rgb += vec3(.10, .12, .16);
    }
    if (pressed) rgb = vec3(.035, .05, .10);
    vec3 band = high || pressed ? PALE : (selected || hot ? ICE : STEEL);
    float shine = high || hot || pressed ? .96 : (selected ? .74 : .32) * (.6 + .4 * light);
    return vec4(mix(rgb, band, rim * shine), cover(-d) * (high ? 1. : .96));
}

// Clockwise from twelve. The measuring unit is one of 24 complete sectors.
vec4 meter() {
    float r = min(extent.x, extent.y) - 1.8;
    float dist = length(point);
    if (abs(dist - r) > 2. + aa) discard;
    float angle = mod(atan(point.x, -point.y) + 2. * PI, 2. * PI);
    float arc = 2. * PI / MeterSegments;
    float sector = angle / arc;
    float gap = period(angle, arc) * r;
    float bevel = cover(.41 - gap);
    bool lit = int(sector) < (data.x >> 3);
    vec3 ink = lit ? vec3(data.yzw) / 255. : vec3(.25, .32, .45);
    return vec4(ink, bevel * line(dist - r, lit ? 2.05 : 1.38));
}

// A genuine small attitude sphere. Lines live on the front hemisphere of a rotated graticule.
vec4 gimbal(vec2 angles, bool high, bool moving) {
    float radius = min(extent.x, extent.y) - 3.5;
    vec2 q = point / radius;
    float r = length(point);
    vec2 s = sin(angles), c = cos(angles);
    vec3 v = vec3(q, sqrt(max(0., 1. - dot(q,q))));
    v.yz = mat2(c.y, -s.y, s.y, c.y) * v.yz;
    v.xz = mat2(c.x, s.x, -s.x, c.x) * v.xz;
    float longitude = atan(v.x, v.z + .00001);
    float meridians = line(sin(6. * longitude) * radius * length(v.xz) / 6., .35);
    float parallels = line(period(v.y, .5) * radius, .34);
    float horizon = line(v.y * radius, .67);
    float inside = cover(r - radius);
    float angle = atan(point.y, point.x + .0001);
    float ticks = line(period(angle, PI / 12.) * r, .5) * line(r - radius - 1.83, 1.9);
    vec3 shade = mix(vec3(.04,.06,.11), vec3(.19,.25,.43), clamp(.45 - .55 * q.y - .35 * q.x, 0., 1.));
    vec3 rgb = mix(shade, STEEL, max(meridians, parallels) * (high ? .92 : .52));
    rgb = mix(rgb, moving ? PALE : ICE, horizon);
    float needle = line(period(longitude, 2. * PI) * radius * length(v.xz), .85);
    rgb = mix(rgb, VIOLET, needle);
    float surround = max(line(r - radius, .61), ticks * .78);
    rgb = mix(rgb, high ? PALE : STEEL, surround);
    float datum = max(box(vec2(abs(point.x) - radius, point.y), vec2(3., .51)),
                      box(vec2(point.x, point.y + radius + 1.), vec2(.54, 1.75)));
    return vec4(mix(rgb, ICE, datum), max(max(inside, surround), datum));
}

// Use the unused corners only. Preserve every sample in the lens and suppress arcs on close-ups.
vec4 finder(vec2 angles, bool high, bool closeUp, bool moving) {
    vec2 e = extent - abs(point);
    float dim = min(extent.x, extent.y);
    float r = length(point);
    if (r <= dim + .6) discard;
    float arm = clamp(dim * .103, 7., 18.);
    float mounts = max(line(e.x - 1., .72) * cover(e.y - arm),
                       line(e.y - 1., .72) * cover(e.x - arm));
    float lock = box(e - vec2(2., 1.), vec2(2., .58));
    float index = 0.;
    float arc = 0.;
    if (!closeUp && dim >= 82. && abs(r - dim - 7.) < 8.) {
        float a = atan(point.y, point.x + .0001);
        float sector = smoothstep(.36, .48, abs(cos(a))) * (1. - smoothstep(.75, .88, abs(cos(a))));
        float ref = r - dim - 8.;
        float track = line(ref, .36);
        float ticks = line(period(a + angles.x, PI / 90.) * r, .36) * line(ref + 1.55, 2.);
        float marks = line(period(a + angles.x, PI / 18.) * r, .56) * line(ref + 2.72, 4.42);
        arc = sector * max(track, max(.65 * ticks, marks));
        index = line(period(a + PI / 4., PI / 2.) * r, 1.04) * line(ref - .38, 4.8);
    }
    vec3 ink = high ? PALE : STEEL;
    float emphasis = max(index, lock);
    float amount = max(mounts * .74, arc * (moving ? .82 : .47));
    return vec4(mix(ink, moving || high ? PALE : ICE, emphasis),
                max(amount * (high ? 1.3 : 1.), emphasis * .93));
}

void main() {
    aa = max(.04, .62 * max(fwidth(point.x), fwidth(point.y)));
    int kind = data.x & 7;
    if (kind == 7) {
        fragColor = meter();
        return;
    }
    bool high = (data.x & 16) != 0;
    bool selected = (data.x & 32) != 0;
    bool hot = (data.x & 64) != 0;
    bool pressed = (data.x & 128) != 0;
    if (kind < 4) {
        fragColor = plate(kind, high, selected, hot, pressed);
    } else if (kind == 6) {
        fragColor = vec4(STEEL, (high ? .96 : .38) * line(point.y, .52));
    } else {
        vec2 angles = vec2(data.y + ((data.w & 15) << 8), data.z + ((data.w >> 4) << 8)) * (PI / 2048.);
        if (kind == 4) fragColor = finder(angles, high, selected, pressed);
        else fragColor = gimbal(angles, high, pressed);
    }
}
