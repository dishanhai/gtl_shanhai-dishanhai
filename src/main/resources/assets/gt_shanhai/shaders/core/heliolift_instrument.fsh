#version 150

in vec2 point;
flat in vec2 extent;
flat in ivec4 data;
out vec4 fragColor;

const float PI = 3.14159265;
const vec3 STEEL = vec3(.61, .60, .69);
const vec3 PALE = vec3(1., .92, .80);
const vec3 FILAMENT = vec3(1., .30, .20);
const vec3 BRASS = vec3(1., .73, .39);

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
    bool large = kind == 0 && min(extent.x, extent.y) >= 11.;
    vec2 e = extent - abs(point);
    vec2 p = point + extent;
    float cut = min(large ? 4.2 : kind == 3 ? 1.75 : 2.25, min(extent.x, extent.y) * .44);
    float diagonal = (extent.x + extent.y - abs(point.x + point.y) - cut) * .707107;
    float d = min(diagonal, min(e.x, e.y));
    float rim = line(d - .39, .6);
    float grazing = .5 + .5 * cos(.058 * p.x + .014 * p.y);
    float lit = clamp(.46 - .43 * point.y / extent.y + .18 * grazing, 0., 1.);
    vec3 metal = mix(vec3(.18, .18, .24), vec3(.67, .65, .72), lit);
    vec3 rgb;
    float alpha;
    if (panel) {
        // The scene glass has already refracted the sky. This layer only adds machined edges.
        float edge = line(d - 1.07, .42) * .25;
        rgb = mix(vec3(.05, .035, .065), metal, rim);
        alpha = max(edge, rim * (large ? .84 : .52));
        if (large) {
            float tab = box(vec2(p.x - cut - 5.3, p.y - .62), vec2(5.25, .53));
            float clips = box(vec2(extent.x * 2. - p.x - cut - 5.5, e.y - .53), vec2(5.35, .32));
            float grooves = clips * cover(period(p.x + p.y * .62, 2.45) - .66);
            rgb = mix(rgb, mix(FILAMENT, BRASS, .20 + .75 * grazing), tab);
            rgb = mix(rgb, STEEL, grooves);
            alpha = max(alpha, max(tab, grooves * .78));
        }
        return vec4(rgb, alpha * cover(-d));
    }
    float face = clamp(.12 + .78 * (1. - p.y / (extent.y * 2.)), 0., 1.);
    rgb = mix(vec3(.034,.032,.066), vec3(.114,.11,.166), face);
    if (hot) rgb += vec3(.085, .072, .09);
    if (selected) {
        float light = exp(-.068 * p.x) * .45 + .49 * face;
        rgb = mix(vec3(.157,.076,.097), vec3(.41,.188,.105), light);
        if (hot) rgb += vec3(.067,.055,.02);
    }
    if (high) rgb = selected ? vec3(.13,.075,.025) : vec3(.02);
    if (pressed) rgb = vec3(.10,.055,.06);
    float inner = line(d - 1.20, .39);
    rgb *= 1. - .48 * inner;
    vec3 band = high ? PALE : (hot ? vec3(.94,.90,.84) : metal);
    if (selected || pressed) band = mix(FILAMENT, BRASS, .42 + .50 * lit);
    float shine = (kind == 3 && !hot && !selected && !high) ? .52 : .90;
    rgb = mix(rgb, band, rim * shine);
    float light = box(vec2(p.x - 1.04, point.y), vec2(.80, extent.y * .56));
    if (selected || pressed) rgb = mix(rgb, pressed ? PALE : BRASS, light);
    return vec4(rgb, cover(-d) * (high ? 1. : .93));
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
    vec3 shade = mix(vec3(.07,.07,.12), vec3(.31,.22,.29), max(0., .45 - .55 * q.y - .35 * q.x));
    vec3 rgb = mix(shade, STEEL, max(meridians, parallels) * (high ? .92 : .52));
    rgb = mix(rgb, moving ? PALE : BRASS, horizon);
    float needle = line(period(longitude, 2. * PI) * radius * length(v.xz), .85);
    rgb = mix(rgb, FILAMENT, needle);
    float surround = max(line(r - radius, .61), ticks * .78);
    rgb = mix(rgb, high ? PALE : STEEL, surround);
    float datum = max(box(vec2(abs(point.x) - radius, point.y), vec2(3., .51)),
                      box(vec2(point.x, point.y + radius + 1.), vec2(.54, 1.75)));
    return vec4(mix(rgb, BRASS, datum), max(max(inside, surround), datum));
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
    vec3 ink = high ? PALE : vec3(.84,.79,.83);
    float emphasis = max(index, lock);
    float amount = max(mounts * .74, arc * (moving ? .82 : .47));
    return vec4(mix(ink, moving ? BRASS : vec3(1.,.51,.32), emphasis),
                max(amount * (high ? 1.3 : 1.), emphasis * .93));
}

void main() {
    aa = max(.04, .62 * max(fwidth(point.x), fwidth(point.y)));
    int kind = data.x & 15;
    bool high = (data.x & 16) != 0;
    bool selected = (data.x & 32) != 0;
    bool hot = (data.x & 64) != 0;
    bool pressed = (data.x & 128) != 0;
    if (kind < 4) {
        fragColor = plate(kind, high, selected, hot, pressed);
    } else if (kind == 6) {
        float x = point.x + extent.x;
        float accent = cover(x - 8.);
        float rail = max(accent, step(10., x) * (high ? .78 : .47));
        fragColor = vec4(mix(STEEL, BRASS, accent), rail * line(point.y, .45 + accent * .4));
    } else {
        vec2 angles = vec2(data.y + ((data.w & 15) << 8), data.z + ((data.w >> 4) << 8)) * (PI / 2048.);
        if (kind == 4) fragColor = finder(angles, high, selected, pressed);
        else fragColor = gimbal(angles, high, pressed);
    }
}
