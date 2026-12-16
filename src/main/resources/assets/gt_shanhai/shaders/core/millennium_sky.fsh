#version 150

// Stage: target dimensions and the model's projected centre (GUI, top-left).
uniform vec4 Stage;
uniform vec2 Tide;
uniform int Theme;
uniform float Epoch;
uniform float ReadScrim;
in vec2 screen;
out vec4 fragColor;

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
    // Tide is (sin, cos) over 120 s. Its fifth harmonic closes a 24 s current.
    // Higher octaves shear across the two banks, but stay still at the model centre.
    mat2 baseTurn = mat2(Tide.y, -Tide.x, Tide.x, Tide.y);
    mat2 twice = baseTurn * baseTurn;
    vec2 swell = twice * twice * Tide;
    mat2 turn = mat2(swell.y, -swell.x, swell.x, swell.y);
    vec2 eddy = turn * swell;
    vec2 spray = turn * eddy;
    const vec2 rest = vec2(0., 1.);
    vec2 a = safe * vec2(swell.x, .52 * (swell.y - eddy.y));
    vec2 b = safe * vec2(eddy.x, .67 * (eddy.y - swell.y));
    vec2 c = safe * vec2(spray.x, .66 * (spray.y - eddy.y));
    vec2 arc = vec2(cos(6. * u.x), sin(6. * u.x));
    float bankSide = smoothstep(-.14, .14, u.y) * 2. - 1.;
    vec2 q = u * vec2(5., 10.) + (rest + a) * .048;
    float coarse = cloud(q + 18. + vec2(.145 * a.x + .073 * bankSide * a.y, .059 * dot(arc, a)));
    float middle = cloud(q * 2.63 - 7.21 + vec2(.43 * bankSide * b.x - .22 * b.y, .16 * dot(arc.yx, b)));
    vec2 drift = vec2(.72 * (.6 + coarse) * c.x + .4 * bankSide * c.y, .125 * dot(arc, c));
    float grain = cloud(q * 8.17 + coarse * 1.15 + drift);
    float dust = .49 * coarse + .29 * middle + .22 * grain;
    float lane = u.y + .15 * (coarse - .5) + .044 * (middle - .5);
    lane += .018 * dot(arc, a) + .004 * dot(arc.yx, b);
    float ridge = (.4 + 1.6 * dust) * exp2(-33. * lane * lane);
    float dark = mix(.25, 1., smoothstep(.003, .047, abs(lane + .013)));
    float bank = ridge * dark * smoothstep(.18, .84, dust) * safe;
    vec3 sky = mix(vec3(.025, .031, .067), vec3(.063, .077, .145), quiet * (.20 + .8 * coarse));
    sky += quiet * bank * mix(vec3(.109, .076, .23), vec3(.109, .155, .25), middle);
    float pixel = clamp(shortSide / 760., .72, 1.42);
    // Individual bright stars breathe in place. The frozen pose is the original sky.
    vec2 pin = field * 15. + 7.;
    float twinkle = dot(scatter(floor(pin)).xy - .5, turn * spray - vec2(0., spray.y));
    vec3 fieldStars = stars(field * 54., shortSide / 54., .77 * pixel) * (.31 + bank * .16)
                    + stars(pin, shortSide / 15., 1.22 * pixel) * (.62 + .093 * twinkle);
    return sky + .82 * fieldStars * quiet * safe;
}

// Brushwork lives in pigment space: it cannot move, sample or distort the scene.
vec2 curl(vec2 p, vec2 centre, vec2 stretch, float strength) {
    vec2 d = (p - centre) * stretch;
    float a = strength * exp2(-dot(d,d));
    float c = cos(a), s = sin(a);
    return centre + mat2(c, s, -s, c) * d / stretch;
}

// The long swath, grouped dabs and nicks shade the same underlying wash.
vec3 blade(vec2 d, vec3 seed, float grain) {
    float heel = 1. - d.x * d.x;
    d.y += .31 * (seed.x - .58) * heel + .14 * d.x;
    float tooth = sin(12. * d.y + 2.7 * d.x + 29. * seed.y);
    float width = .78 + .27 * seed.x + (.23 - .47 * seed.y) * d.x;
    d.y /= clamp(width, .55, 1.14);
    float edge = max(abs(d.x) + .24 * d.y * d.y, abs(d.y) + .35 * d.x * d.x);
    float deposit = 1. - smoothstep(.696, .952, edge + .19 * grain + .074 * tooth);
    float high = smoothstep(.60, .98, seed.z + .2 * grain);
    float lip = 1. - smoothstep(.048, .207, abs(d.y + .54 + .046 * tooth));
    float cut = lip * smoothstep(.16, .74, seed.y + .49 * d.x + .59 * grain);
    return deposit * vec3((seed.z - .5) + .126 * tooth + .27 * cut + .201 * grain, high, cut);
}

vec3 swath(vec2 q, float period, float grain) {
    q.x += .463 * floor(q.y);
    vec2 tile = floor(q);
    if (period > 0.) tile.x = mod(tile.x, period);
    vec3 seed = scatter(tile);
    vec2 f = fract(q) - .5;
    vec2 d = (f + .074 * (seed.xy - .5)) * (vec2(2.25, 2.66) + vec2(.93, .79) * seed.xy);
    return blade(d, seed, grain) * (1. - smoothstep(.413, .497, max(abs(f.x), abs(f.y))));
}

vec3 drag(vec2 q, vec2 axis, float grain) {
    vec2 cell = floor(q);
    vec3 ink = vec3(0.);
    for (int i = 0; i < 4; ++i) {
        vec2 corner = vec2(i % 2, i / 2);
        vec3 seed = scatter(cell + corner);
        vec2 v = fract(q) - corner - .39 * (seed.xy - .5);
        vec2 d = vec2(dot(v, axis), dot(v, vec2(-axis.y, axis.x)));
        float slant = .48 * (seed.y - .52);
        d = mat2(1., slant, -slant, 1.) * d;
        d /= vec2(.47 + .35 * seed.y, .154 + .18 * seed.x);
        ink += blade(d, seed, grain) * (1. - smoothstep(.46, .624, dot(v, v)));
    }
    return ink;
}

// Hand off matching dabs between two traversals; the palette, curls and camera stay fixed.
vec3 carryDabs(vec2 q, vec2 axis, float lengthInCells, float age, float grain, bool ribbon) {
    vec2 stepUV = axis * lengthInCells;
    vec2 a = q + stepUV * (step(.81, age) - age);
    vec3 first = ribbon ? swath(a, 0., grain) : drag(a, axis, grain);
    if (age <= .19 || age >= .81) return first;
    vec2 b = q + stepUV * (1. - age);
    vec3 next = ribbon ? swath(b, 0., grain) : drag(b, axis, grain);
    return first + (next - first) * smoothstep(.19, .81, age);
}

// The moon and stars have localized fields of paint, not a screen-space bloom.
vec3 lightPool(vec3 sky, vec2 p, float strength, bool moon, vec2 pulse) {
    float r = length(p);
    if (r >= 1.) return sky;
    float a = r > .0001 ? atan(p.y, p.x) : 0.;
    float spin = strength * 49.;
    vec2 local = mat2(cos(spin), sin(spin), -sin(spin), cos(spin)) * p;
    float chip = cloud(local * 6. + strength * 8.) - .5;
    float drift = cloud(local * 3. + vec2(3., 7.)) - .5;
    float radial = smoothstep(.052, .245, r);
    float q = r + .068 * chip + .098 * drift + .029 * radial * sin(3. * a + spin + r * 4.);
    float body = 1. - smoothstep(.189, .645, q);
    float wash = (1. - smoothstep(.405, .993, q)) * (1. - smoothstep(.75, .995, r));
    float rayed = moon ? 0. : .5 + .5 * cos(spin);
    float warm = strength * body * (1. - .16 * rayed);
    vec3 pool = mix(sky, vec3(.332, .474, .686) + .171 * drift + vec3(.122, .056, .017) * rayed, wash * (.43 + .49 * strength));
    pool = mix(pool, vec3(.747, .647, .32) + .163 * chip, warm);
    float turn = a * .15915494 + .5 + strength * 17.9;
    float grain = cloud(local * (moon ? 29. : 19.) + 13.8) - .5;
    float ring = q + .017 * radial * sin(4. * a + spin + q * 7.) + .012 * grain;
    vec3 stroke = swath(vec2(6. * turn, ring * 7.), 6., grain);
    vec3 accent = swath(vec2(11. * turn, ring * 12.) + .43, 11., grain);
    float rays = .5 + .5 * sin(floor(21. * strength) * a + spin + 2. * sin(3. * a) + q * 4. + 1.6 * grain);
    float flare = smoothstep(.63, .94, rays) * (1. - smoothstep(.16, .65, q)) * smoothstep(.045, .20, r);
    float flick = .93 * stroke.x + .78 * accent.x + .32 * stroke.z;
    float scuff = sin(95. * ring + 1.5 * grain + 4. * a) * sin(11. * a + 17. * ring);
    flick = radial * (flick + .215 * scuff) * (1. - .44 * rayed) + .412 * grain;
    float sunlit = (moon ? 0. : .056 + .723 * rayed) * flare * (.79 + .47 * chip);
    vec3 cream = vec3(1., .86, .516) + vec3(0., .047, .21) * rayed;
    pool += wash * (.308 * vec3(.82, .87, 1.) * flick + .31 * cream * sunlit);
    pool = mix(pool, cream, wash * radial * (.674 * stroke.y + (.49 - .37 * rayed) * accent.y) * strength);
    pool = mix(pool, vec3(.461, .591, .739), wash * .72 * smoothstep(.084, .46, -flick));
    if (moon) {
        float outer = r + .016 * chip + .013 * grain;
        float shadow = length(p + vec2(.132, .061)) + .017 * drift + .011 * grain;
        float crescent = (1. - smoothstep(.226, .25, outer)) * smoothstep(.228, .248, shadow);
        float strokeSun = .5 + .5 * cos(162. * outer + 1.73 * sin(5. * a));
        vec3 butter = vec3(.911, .689, .205) + .129 * chip + .108 * grain + vec3(.085, .12, .143) * strokeSun;
        pool = mix(pool, butter, crescent);
        float lip = 1. - smoothstep(.004, .021, abs(outer - .214 + .023 * chip));
        pool = mix(pool, vec3(1., .937, .657), lip * crescent * (.54 + .47 * strokeSun));
    } else {
        float core = 1. - smoothstep(.054, .122, r + .067 * chip + .032 * grain + .019 * sin(3. * a));
        pool = mix(pool, vec3(1., .891, .59) + vec3(0., .036, .172) * rayed, core);
    }
    float rim = pulse.y * (.68 + pulse.x * (.29 * sin(spin) + .21 * sin(3. * a + spin + 11. * r)));
    float face = pulse.x * pulse.x * (.73 + .27 * sin(spin));
    return pool * (1. - wash * (.082 * rim + .034 * face * body));
}

vec3 paintedNight(vec2 aspect, float safe, float quiet) {
    vec2 p = screen * aspect;
    vec2 l = vec2(.25, .342) * aspect;
    vec2 r = vec2(.871, .633) * aspect;
    vec2 u = curl(p, l, vec2(4.925, 6.12), 5.54);
    u = curl(u, r, vec2(8.16, 9.15), -2.14 + .03);
    float x = u.x / aspect.x;
    u.y += .012 * sin(16. * x + 3. * u.y) + .005 * sin(31. * x);
    float band = u.y - .536 + .41 * smoothstep(.135, .560, x) - .334 * smoothstep(.595, .942, x);
    float tail = u.y - .832 + .148 * smoothstep(.595, .974, x) + .071 * sin(9.21 * x);
    float broad = cloud(u * vec2(3.91, 8.7)) - .5;
    float cool = cloud(8. * p + broad * 1.1) - .5;
    float lap = cloud(u * vec2(8., 17.) + 14.) - .5;
    float distanceToCore = length((screen - Stage.zw) * aspect);
    float side = smoothstep(.224, .451, distanceToCore);
    float margin = smoothstep(.304, .493, distanceToCore);
    float bow = length((p - l) * vec2(.89, 1.12)) - .184;
    float spread = 1. + .63 * exp2(-106. * bow * bow);
    float current = (band + .058 * broad + .018 * lap) / spread;
    float bank = 1. - smoothstep(.061, .155, abs(current) + .058 * cool);
    float carry = 1. - smoothstep(.024, .091, abs(current - .012 - .049 * cool) + .047 * lap);
    float wake = 1. - smoothstep(.014, .129, abs(tail - .059 * broad) + .056 * cool);
    float lead = 1. - .43 * smoothstep(.398, .795, x);
    float plate = smoothstep(-.50, .69, .65 * broad + .6 * cool + .27 * bank + .31 * wake);
    vec3 paint = mix(vec3(.063, .094, .235), vec3(.179, .288, .512), plate);
    paint += vec3(.03, .051, .137) * (.54 + .46 * sin(u.y * 27. + 2.4 * broad));
    paint = mix(paint, vec3(.264, .388, .648) + .149 * cool, bank * lead * (.86 + .228 * lap));
    paint = mix(paint, vec3(.508, .594, .714) + .112 * broad, carry * lead * (.775 + .39 * lap));
    paint = mix(paint, vec3(.302, .399, .634) + .126 * cool, wake * (.578 + .36 * broad));
    paint += vec3(.034, .048, .10) * lap;
    // A continuous underpainting remains if the scumbling pass is omitted.
    float tooth = cloud(p * 188. + 83.) - .5;
    vec2 canvas = p + .0057 * (vec2(cloud(p * 49.), cloud(p * 43. + 8.)) - .5);
    canvas += .018 * (vec2(cloud(p * 12. + 12.), cloud(p * 11.)) - .5);
    float down = smoothstep(.548, .76, screen.y);
    vec2 turn = vec2(-dFdy(band), -dFdx(band));
    vec2 sweep = vec2(-dFdy(tail), -dFdx(tail));
    vec2 guide = mix(turn, sweep, down);
    vec2 direction = normalize(guide + vec2(1e-7));
    float folded = smoothstep(1.25, 3.70, length(guide) * min(Stage.x, Stage.y));
    float rough = .025 * broad + .011 * lap + .0023 * tooth;
    // Eight complete passages over the 2400-tick tide. Rest (0,1) is the original frame.
    vec2 hand = Tide;
    for (int i = 0; i < 3; ++i) hand = vec2(2. * hand.x * hand.y, (hand.y - hand.x) * (hand.y + hand.x));
    float age = fract(1. + atan(hand.x, hand.y) * .15915494);
    vec2 pulse = vec2(hand.x, clamp(.5 - .5 * hand.y, 0., 1.));
    float wakeAge = age + .046 * pulse.x + .103 * pulse.y;
    float tipAge = fract(2. * age - .073 * pulse.x - .095 * pulse.y);
    float eddy = exp2(-32. * dot(p - l, p - l));
    float travel = (.22 * side + .78 * margin) * (.687 + .893 * eddy);
    vec2 along = vec2(1., 0.);
    vec3 upper = carryDabs(vec2(u.x, band + rough) * vec2(6.2, 24.) + .67, along, .55 * travel, age - .115 * pulse.y, tooth, true);
    vec3 lower = carryDabs(vec2(u.x, tail + rough) * vec2(7.2, 28.) - 3.1, along, .46 * travel, age, tooth, true);
    vec3 reach = mix(upper, lower, down) * (1. - .77 * folded);
    vec3 middle = carryDabs(canvas * 17.4 + vec2(2.4, 9.2), direction, 1.044 * travel, wakeAge, tooth, false);
    vec3 flecks = carryDabs(canvas * 37.4 - vec2(7., 11.), direction, 1.086 * travel, tipAge, tooth, false);
    float cluster = smoothstep(-.19, .47, lap + .46 * broad + .71 * cool);
    float spray = (.526 + .769 * cluster) * (.21 + .79 * margin);
    vec3 mixed = reach * (.71 - .32 * cluster) + (.993 + .48 * folded) * middle + (spray + .27 * folded) * flecks;
    float light = .59 * bank * lead + .20 * wake + .20 * carry;
    mixed.x = mixed.x / (1. + .63 * abs(mixed.x));
    float depth = (.493 + .551 * light) * (.637 + .363 * margin);
    paint += depth * (vec3(.235, .297, .323) * mixed.x
           + vec3(.068, .053, .114) * mixed.y + vec3(.161, .214, .262) * mixed.z);
    paint += (.32 + light) * vec3(.119, .061, .149) * (middle.y - .19) * (.54 + .85 * cool);
    paint += side * (.52 + .42 * light) * (.22 + .49 * cluster) * vec3(.148, .174, .202) * tooth;
    vec3 well = vec3(.045, .066, .155) + vec3(.013, .019, .04) * broad;
    paint = mix(well, paint, (.779 + .221 * quiet) * (.086 + .553 * side + .29 * safe));
    paint = lightPool(paint, (p - vec2(.878, .187) * aspect) / .168, .87, true, pulse);
    paint = lightPool(paint, (p - vec2(.324, .128) * aspect) / .10, .79, false, pulse);
    paint = lightPool(paint, (p - vec2(.075, .135) * aspect) / .053, .58, false, pulse);
    paint = lightPool(paint, (p - vec2(.475, .077) * aspect) / .043, .54, false, pulse);
    paint = lightPool(paint, (p - vec2(.935, .423) * aspect) / .067, .56, false, pulse);
    paint = lightPool(paint, (p - vec2(.183, .738) * aspect) / .074, .613, false, pulse);
    paint = lightPool(paint, (p - vec2(.395, .842) * aspect) / .05, .503, false, pulse);
    paint = lightPool(paint, (p - vec2(.847, .816) * aspect) / .045, .443, false, pulse);
    return paint;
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
    // One closed orbit; parallax never changes the seed of a travelling star.
    vec2 drift = vec2(Tide.x, .62 * (Tide.y - 1.));
    vec2 fine = (field + .011 * drift) * 97.;
    vec2 middle = (field + .032 * drift) * 50. + 8.;
    vec2 bright = (field + .073 * drift) * 22. + 29.;
    vec2 phase = vec2(.319, .753);
    vec3 group = vec3(dot(floor(fine), phase), dot(floor(middle), phase.yx), dot(floor(bright), phase));
    vec3 twinkle = 1. + vec3(.30, .37, .33) * sin(6.2831853 * (fract(group) + fract(Epoch * vec3(19., 13., 11.))));
    float band = screen.y - .47 - .24 * sin(5. * screen.x + .34);
    float density = .22 + .78 * exp2(-18. * band * band);
    float dust = (.68 * cloud(field * 6. + vec2(0., .05) + .12 * drift * safe)
                + .32 * cloud((field + .038 * drift * safe) * vec2(14., 29.))) * density;
    vec3 sky = vec3(.021, .024, .061) + vec3(.096, .046, .17) * dust * quiet;
    vec3 lights = stars(fine, shortSide / 97., .70 * px) * (.23 + .35 * dust) * twinkle.x
                + stars(middle, shortSide / 50., .99 * px) * (.32 + .29 * density) * twinkle.y
                + stars(bright, shortSide / 22., 1.38 * px) * (.60 * twinkle.z);
    vec3 pulse = .095 * sin(6.2831853 * fract(Epoch * vec3(7., 11., 5.)) + vec3(.7, 2.8, 4.3));
    lights += sun((screen - vec2(.318, .509)) * aspect + .021 * drift, .0076, vec3(.74, .69, 1.)) * (1. + pulse.x)
            + sun((screen - vec2(.932, .36)) * aspect + .031 * drift, .0062, vec3(1., .67, .40)) * (1. + pulse.y)
            + sun((screen - vec2(.822, .775)) * aspect + .016 * drift, .0043, vec3(.53, .65, 1.)) * (1. + pulse.z)
            + sun((screen - vec2(.418, .795)) * aspect + .026 * drift, .0039, vec3(.90, .52, .82)) * (1. - pulse.y)
            + sun((screen - vec2(.718, .123)) * aspect + .014 * drift, .0029, vec3(.82, .72, 1.)) * (1. - pulse.x);

    // Tangential passes and two isolated remnants; phase zero is a quiet still.
    vec3 events = meteor((screen - vec2(.861, .171)) * aspect, fract(Epoch * 5. + .96) * 10.,
                         vec2(.72, .693974), vec3(.52, .68, 1.))
                + meteor((screen - vec2(.340, .732)) * aspect, fract(Epoch * 4. + .67) * 11.,
                         vec2(-.916515, -.400000), vec3(1., .65, .5));
    events += .72 * remnant((screen - vec2(.883, .679)) * aspect, fract(Epoch + .97) * 17.).bgr
            + .82 * remnant((screen - vec2(.342, .230)) * aspect, fract(Epoch + .56) * 10.);
    lights += events * smoothstep(.86, 1., safe) * max(vec3(0.), 1. - lights);
    return sky + lights * quiet * safe * .79;
}

void main() {
    if (ReadScrim > 0.) {
        fragColor = vec4(.010, .017, .031, ReadScrim);
        return;
    }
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
    fragColor = vec4(sky + (dither - .5) / 255., 1.);
}
