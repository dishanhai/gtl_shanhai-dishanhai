#define WORLD_SKY
// Loading adapter for the 5a40085a sky. The world shaders supply uv in GL orientation.
// Stage: target dimensions and the model's projected centre (GUI, top-left).
uniform vec4 Stage;
uniform vec2 Tide;
uniform int Theme;
uniform float Epoch;
uniform int uDetail;
uniform float uDensity;
vec2 screen;

vec3 scatter(vec2 cell) {
    vec3 p = fract(cell.xyx * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.xxy + p.yzz) * p.zyx);
}

float cloud(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3. - 2. * f);
    vec4 k = dot(i, vec2(37., 139.)) + vec4(0., 37., 139., 176.);
    vec4 h = fract(k * .1031);
    h *= h + 33.33;
    h = fract(h * (h + h));
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

// Keep the sparse points fixed to the sky, not to the camera or machine rotation.
vec3 stars(vec2 p, float scale, float radius) {
    vec3 seed = scatter(floor(p));
    vec2 d = (fract(p) - (.14 + .72 * seed.xy)) * scale;
    float power = smoothstep(.44, 1., seed.z);
    float r2 = dot(d, d) / (radius * radius);
    float ray = exp2(-r2 * 1.9) + .09 * exp2(-r2 * .13) * power;
    return mix(vec3(.58, .69, .98), vec3(.98, .87, 1.), seed.x) * power * power * ray;
}

vec3 tide(vec2 p, float shortSide, float safe, float quiet) {
    vec2 field = screen * Stage.xy / shortSide;
    // Two broken, wind-sheared banks of dust around a dark lane.
    vec2 u = vec2(dot(p, vec2(.83, -.56)), dot(p, vec2(.56, .83)));
    u.y += .12 * u.x * u.x - .055;
    vec2 q = u * vec2(5., 10.) + Tide * .048;
    float coarse = cloud(q + 18.);
    float middle = cloud(q * 2.63 - 7.21);
    float grain = cloud(q * 8.17 + coarse * 1.15);
    float dust = .49 * coarse + .29 * middle + .22 * grain;
    float lane = u.y + .15 * (coarse - .5) + .044 * (middle - .5);
    float ridge = (.4 + 1.6 * dust) * exp2(-33. * lane * lane);
    float dark = mix(.25, 1., smoothstep(.003, .047, abs(lane + .013)));
    float bank = ridge * dark * smoothstep(.18, .84, dust) * safe;
    vec3 sky = mix(vec3(.025, .031, .067), vec3(.063, .077, .145), quiet * (.20 + .8 * coarse));
    sky += quiet * bank * mix(vec3(.109, .076, .23), vec3(.109, .155, .25), middle);
    float pixel = clamp(shortSide / 760., .72, 1.42);
    vec3 fieldStars = stars(field * 54., shortSide / 54., .77 * pixel) * (.31 + bank * .16)
                    + stars(field * 15. + 7., shortSide / 15., 1.22 * pixel) * .62;
    return sky + .82 * fieldStars * quiet * safe;
}

// Brushwork lives in pigment space: it cannot move, sample or distort the scene.
vec2 curl(vec2 p, vec2 centre, vec2 stretch, float strength) {
    vec2 d = (p - centre) * stretch;
    float a = strength * exp2(-dot(d,d));
    float c = cos(a), s = sin(a);
    return centre + mat2(c, s, -s, c) * d / stretch;
}

// Round-ended dabs, broken bristles and a dark notch along the ferrule side.
float daub(vec2 p) {
    p.x += fract(floor(p.y) * .618) * 9.;
    vec3 seed = scatter(floor(p));
    vec2 d = fract(p) - .5;
    d.y += .10 * sin(d.x * 5. + seed.x * 6.) * (1. - 4. * d.y * d.y);
    d *= vec2(.90 + seed.x * .43, 1. + .76 * seed.y);
    float body = 1. - smoothstep(.067, .256, dot(d,d));
    float hairs = .82 + .18 * sin(d.y * 24. + seed.y * 17.);
    return body * hairs * (.18 + .82 * seed.z);
}

// Broken concentric scumbles. Their dark undercoat stops blue streaks bleeding through the gold.
vec4 aureole(vec2 p, bool crescent) {
    float r = length(p);
    if (r > 1.) return vec4(0.);
    float u = r > .0001 ? atan(p.y, p.x) / 6.2831853 : 0.;
    float grain = cloud(p * 8.) - .5;
    float t = length(p * vec2(.98, 1.05) + vec2(.032, -.036)) + .062 * grain;
    float rim = daub(vec2((u + .5) * 15., t * 7.)) + .56 * daub(vec2((u + .5) * 23., t * 12.7));
    float orbit = .5 + .5 * sin(29. * t + sin(18.84956 * u));
    float fall = 1. - smoothstep(.16, .98, r);
    float halo = fall * (.069 + .062 * orbit + .20 * rim + .185 * smoothstep(.47, .83, rim));
    float hot = 1. - smoothstep(.064, .146, r + .05 * grain);
    if (crescent) hot = (1. - smoothstep(.261, .285, r + .024 * grain))
        * smoothstep(.24, .258, length(p + vec2(.135, .068)));
    vec3 colour = vec3(.89, .56, .123) * halo + vec3(.42, .357, .134) * hot * (1. - .66 * halo);
    return vec4(colour, fall * .47);
}

vec3 paintedNight(vec2 aspect, float safe, float quiet) {
    vec2 p = screen * aspect;
    vec2 l = vec2(.36, .333) * aspect;
    vec2 r = vec2(.90, .629) * aspect;
    vec2 u = curl(p, l, vec2(4.99, 6.35), 5.13 + .035 * Tide.x);
    u = curl(u, r, vec2(8.8, 8.9), -4.3 + .05 * Tide.y);
    u.y += .037 * sin(u.x * 9. + .045 * Tide.x) + .021 * sin(u.x * 16. + u.y * 5.);
    float under = cloud(u * vec2(3., 19.));
    u.y += .012 * (under - .5);
    float streak = cloud(u * vec2(9., 90.));
    float strand = .5 + .5 * cos(42. * (u.y - l.y) + 1.7 * under);
    float crest = exp2(-235. * (u.y - l.y) * (u.y - l.y));
    vec2 left = (p - l) * vec2(.8, 1.);
    vec2 right = (p - r) * vec2(.8, 1.);
    vec2 offset = dot(left, left) < dot(right, right) ? left : right;
    float radius = length(offset);
    float turn = radius > .0001 ? atan(offset.y, offset.x) / 6.2831853 : 0.;
    float row = radius * 86. + .6 * sin(turn * 12.56637);
    vec2 orbit = vec2(turn * max(5., floor(floor(row) * 1.87)), row);
    float ringDabs = daub(orbit) + .61 * daub(orbit * vec2(2., 2.3));
    vec2 flow = mix(u, p, .35 * (1. - smoothstep(.23, .40, radius)));
    float wash = daub(flow * vec2(24., 72.)) + .6 * daub(flow * vec2(39., 136.) + .38);
    float wax = .692 * mix(ringDabs, wash, smoothstep(.19, .255, radius));
    float stream = smoothstep(.02, .98, .41 * under + .48 * strand + .23 * streak);
    vec3 paint = mix(vec3(.025, .034, .099), vec3(.051, .092, .373), stream);
    paint += vec3(.023, .033, .141) * crest;
    paint += vec3(.072, .080, .332) * (wax - .13) * (1. + .43 * crest);
    float line = u.y - l.y + .009;
    float jet = exp2(-8400. * line * line) + .70 * exp2(-10600. * (line - .024) * (line - .024));
    float gesso = (.12 + .88 * smoothstep(.32, .72, wax)) * jet;
    paint += vec3(.227, .261, .309) * gesso;
    paint += vec3(.335, .277, .193) * smoothstep(.757, .934, wax + .075 * strand);
    vec4 night = aureole((p - vec2(.879, .187) * aspect) / .111, true)
               + aureole((p - vec2(.327, .168) * aspect) / .079, false)
               + aureole((p - vec2(.521, .152) * aspect) / .051, false)
               + aureole((p - vec2(.932, .386) * aspect) / .055, false)
               + aureole((p - vec2(.297, .565) * aspect) / .058, false)
               + aureole((p - vec2(.403, .738) * aspect) / .068, false)
               + aureole((p - vec2(.843, .801) * aspect) / .049, false);
    paint = paint * (1. - night.a) + night.rgb;
    return mix(vec3(.025, .031, .077), paint, quiet * mix(.041, .96, safe));
}

// Limb, corona and two diffraction axes. Radii are measured in short-side units.
vec3 sun(vec2 d, float size, vec3 tint) {
    vec2 q = abs(d) / size;
    float r = length(q);
    float ray = exp2(-.19 * r - 4. * min(q.x, q.y));
    float aureole = .145 * exp2(-.20 * r) + .29 * exp2(-1.05 * r);
    vec3 surface = tint * (.54 + .32 * sqrt(max(0., 1. - r * r))) + vec3(.075);
    return mix(tint * (aureole + .31 * ray), surface, 1. - smoothstep(.78, 1.18, r));
}

// A tapered trail, travelling for just a fraction of the orbit and fading at both ends.
vec3 meteor(vec2 d, float age, vec2 dir, vec3 tint) {
    if (age >= 1.) return vec3(0.);
    vec2 delta = d - (age - .5) * .33 * dir;
    float rear = -dot(delta, dir);
    float side = dot(delta, vec2(-dir.y, dir.x));
    float envelope = smoothstep(0., .22, age) * (1. - smoothstep(.64, 1., age));
    float wake = exp2(-21. * abs(rear) - 840. * abs(side)) * smoothstep(-.002, .002, rear);
    float head = exp2(-330. * length(delta));
    return envelope * (tint * (.63 * wake + .34 * head) + vec3(.41) * head);
}

// Distant ejecta reveal a shell over several seconds; no full-screen pulse or scene sampling.
vec3 remnant(vec2 d, float age) {
    float r = length(d);
    if (r > .153 || age > .89) return vec3(0.);
    float phase = smoothstep(0., .89, age);
    float radius = .012 + .118 * phase;
    float fade = smoothstep(0., .20, age) * (1. - smoothstep(.46, .89, age));
    vec2 n = d / max(.001, r);
    float jet = cloud(n * 22. + 3.);
    float front = radius * (.88 + .25 * cloud(n * 4.));
    float shell = exp2(-360. * abs(r - front)) + .41 * exp2(-225. * abs(r - front * .76));
    float plume = exp2(-56. * abs(r - front * .80)) * smoothstep(.42, .91, jet);
    vec3 dust = vec3(.90, .43, .67) * (.19 * shell) + vec3(.52, .52, 1.) * (.30 * plume);
    return fade * (dust + vec3(.75, .56, .99) * (.41 * exp2(-r * 56.) + .45 * exp2(-r * 320.)));
}

vec3 eternity(vec2 aspect, float shortSide, float safe, float quiet) {
    vec2 field = screen * aspect;
    float px = clamp(shortSide / 760., .72, 1.42);
    float band = screen.y - .47 - .24 * sin(5. * screen.x + .34);
    float density = .22 + .78 * exp2(-18. * band * band);
    float dust = (.68 * cloud(field * 6. + .05 * Tide) + .32 * cloud(field * vec2(14., 29.))) * density;
    vec3 sky = vec3(.021, .024, .061) + vec3(.096, .046, .17) * dust * quiet;
    vec3 lights = stars(field * 97., shortSide / 97., .70 * px) * (.23 + .35 * dust)
                + stars(field * 50. + 8., shortSide / 50., .99 * px) * (.32 + .29 * density)
                + stars(field * 22. + 29., shortSide / 22., 1.38 * px) * .60;
    lights += sun((screen - vec2(.318, .509)) * aspect, .0076, vec3(.74, .69, 1.))
            + sun((screen - vec2(.932, .36)) * aspect, .0062, vec3(1., .67, .40))
            + sun((screen - vec2(.822, .775)) * aspect, .0043, vec3(.53, .65, 1.))
            + sun((screen - vec2(.418, .795)) * aspect, .0039, vec3(.90, .52, .82))
            + sun((screen - vec2(.718, .123)) * aspect, .0029, vec3(.82, .72, 1.));
    lights += meteor((screen - vec2(.867, .19)) * aspect, fract(Epoch * 12. + .105) * 4.,
                     vec2(-.8, .6), vec3(.52, .68, 1.))
            + meteor((screen - vec2(.341, .76)) * aspect, fract(Epoch * 8. + .646) * 5.,
                     vec2(-.96, .28), vec3(1., .65, .5));
    lights += remnant((screen - vec2(.352, .302)) * aspect, fract(Epoch * 5. + .39))
            + remnant((screen - vec2(.92, .652)) * aspect, fract(Epoch * 4. + .86)).bgr;
    return sky + lights * quiet * safe * .79;
}

vec3 worldSky(vec2 uv) {
    screen = vec2(uv.x, 1. - uv.y);
    const vec3 dark = vec3(.022, .036, .074);
    if (uDetail == 0) return dark;
    float shortSide = min(Stage.x, Stage.y);
    vec2 aspect = Stage.xy / shortSide;
    vec2 p = (screen - Stage.zw) * aspect;
    float safe = smoothstep(.11, .36, length(p));
    float edge = smoothstep(.06, .43, screen.x)
               * smoothstep(.015, .22, min(screen.y, 1. - screen.y));
    float quiet = mix(.23, 1., edge);
    vec3 sky;
    if (Theme == 1) sky = paintedNight(aspect, safe, quiet);
    else if (Theme == 3) sky = eternity(aspect, shortSide, safe, quiet);
    else sky = tide(p, shortSide, safe, quiet);
    // Roll off middle-value pigment only. Keep the dark well and bright stellar points.
    if (Theme != 3) {
        const vec3 luma = vec3(.2126, .7152, .0722);
        float y = dot(sky, luma);
        vec3 glaze = sky * vec3(.94, 1., .20);
        float roll = smoothstep(.07, .185, y) * (1. - smoothstep(.30, .49, y)) * smoothstep(.105, .25, safe);
        sky -= glaze * ((Theme == 1 ? .059 : .033) * roll / max(.04, dot(glaze, luma)));
    }
    float dither = fract(52.982 * fract(dot(gl_FragCoord.xy, vec2(.06711, .00584))));
    // The loading slider defaults to 70%; leave the original pigment unchanged there.
    sky += (dither - .5) / 255.;
    return mix(dark, sky, min(uDensity / .70, 1.)) + sky * (.40 * max(0., uDensity - .70));
}
