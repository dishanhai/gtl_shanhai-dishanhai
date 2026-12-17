// Orthographic survey of the first construction stage. Shell contains real panel
// normals and edge distances from MillenniumGeometry, plus its projected core cage.
vec3 msChart(vec2 page, vec2 world, vec2 p, float px, float quality, vec3 tint) {
    vec2 plane = (page - .5) * world - Camera.xy * .27;
    vec3 sky = texture(Sky, .5 + plane * (.94 / max(1., world.x))).rgb;
    float r = length(p);
    vec2 chart = turn(p, -.47);
    float lat = ellipse(chart, vec2(.76, .195));
    float meridian = ellipse(turn(p, .77), vec2(.54, .234));
    float lines = line(lat, px * .45, px) + line(meridian, px * .43, px);
    lines += line(r - .338, px * .55, px) + .53 * line(r - .344, px * .38, px);
    if (abs(r - .338) < .017) {
        float a = atan(p.y, p.x);
        lines += .8 * line(sin(a * 90.) * .00375, px * .43, px) * line(r - .34, .0038, px);
        lines += line(sin(a * 12.) * .028, px * .74, px) * line(r - .34, .010, px);
    }
    vec2 arc = turn(p, -.61);
    vec2 pin = vec2(.338, 0.) - arc;
    vec3 nebula = mix(vec3(.065, .128, .246), tint * .25, .36);
    float detail = smoothstep(.2, .95, quality);
    float cloud = detail > .0 ? mix(.5, noise(vec3(plane * vec2(3., 4.), 1.7)), detail) : .5;
    float dust = exp(-abs(plane.y + .34 * sin(plane.x * 2.7) - cloud * .17) * 8.);
    sky += nebula * (.14 + .95 * dust * cloud + .92 * exp(-r * 4.));
    sky += field(plane, 31., .57);
    if (detail > .0) sky += field(plane, 96., .20 * detail);
    sky += (lines * .21 * mix(SILVER, tint, .43) + tint * exp(-length(pin) * 175.)) * Reveal.y;
    return sky;
}

// Two intersections per ray preserve the open rim, the backplates and the gaps between tiles.
vec3 msPlate(vec3 bg, vec2 q, float z, float spin, float px, vec3 tint) {
    vec3 n = vec3(q.x, -.832 * q.y + .555 * z, .555 * q.y + .832 * z);
    if (n.y > .045) return bg;
    vec2 proj = turn(n.xz, spin);
    vec4 plate = texture(Shell, .5 + .47 * proj / (1. - n.y));
    if (plate.a < .015) return bg;
    bool hub = plate.a > .68;
    float alpha = min(1., plate.a * 1.992);
    vec2 site = (plate.rg / max(.01, alpha) - .5) * 2.;
    vec2 edgeDir = proj - site;
    float aa = clamp(px * 6. / max(.27, abs(z)), .015, .22);
    float d = plate.b;
    float seam = line(d - .128, .028, aa);
    float trace = line(d - .23, .008, aa) + line(d - .78, .009, aa);
    float patina = hash(vec3(floor(site * 124. + .5), 1.));
    vec2 local = turn(site, -spin);
    float sy = -sqrt(max(.0, 1. - dot(local, local)));
    vec3 normal = vec3(local.x, -.832 * sy + .555 * local.y, .555 * sy + .832 * local.y);
    float gleam = max(0., dot(normal, normalize(vec3(-.65, .63, .42))));
    float relief = smoothstep(-.08, .12, turn(edgeDir, -spin).x - edgeDir.y);
    vec3 metal = mix(vec3(.034, .067, .113), vec3(.34, .425, .57), .24 + .62 * gleam);
    if (z < 0.) {
        // Grazing view catches light on the far lip. The deep interior stays dark
        // enough for the lattice and the photosphere to separate from the wall.
        float catchLight = .53 * (1. - abs(z)) + .24 * max(0., -normal.x) + .14 * patina;
        metal = mix(vec3(.04, .056, .11), vec3(.65, .77, .95), catchLight);
        metal += tint * (.145 * exp(-abs(n.y) * 8.) + .06 * patina);
    } else {
        metal += vec3(.63, .76, .89) * pow(gleam, 9.);
        metal += tint * (.39 * exp(-abs(n.y) * 9.) + .14 * pow(1. - z, 4.));
    }
    metal *= .66 + .44 * patina;
    if (hub) metal = mix(metal * .38, vec3(.32, .061, .086), .62);
    vec3 rim = mix(vec3(.034, .062, .1), SILVER, relief * .51);
    metal = mix(rim, metal, smoothstep(.037, .087, d));
    metal *= 1. - .57 * seam - .28 * trace;
    metal += mix(SILVER, tint, .35) * line(d - .079, .019, aa) * (.27 + .54 * relief);
    metal += tint * (.11 + .30 * patina) * line(d - .188, .012, aa);
    if (d > .235) {
        vec2 plateUv = turn(edgeDir, -spin) * 52.;
        float cells = grid(plateUv, 1., aa * 3.);
        metal *= 1. - .26 * cells;
        metal += tint * .057 * line(plateUv.x, .017, aa);
    }
    if (hub || patina > .88) {
        metal *= .9 - .48 * smoothstep(.39, .45, d);
        metal += (hub ? vec3(1., .47, .26) : tint) * (line(d - .46, .039, aa) + smoothstep(.7, .97, d));
    }
    return mix(bg, metal, alpha);
}

// The collector sits in the same inclined plane as the open hemisphere.
vec3 msCollector(vec3 bg, vec2 q, float px, float t) {
    vec2 u = q / vec2(1.18, .66);
    float d = (length(u) - 1.) * .89;
    if (abs(d) > .21) return bg;
    float a = atan(u.y, u.x);
    float w = px * (1. + .35 * abs(u.y));
    float joints = line(sin(48. * (a + t)) * .018, .0023, w);
    float tap = pow(.5 + .5 * cos(12. * (a + t)), 42.);
    vec3 light = vec3(1., .54, .16);
    vec3 rail = mix(vec3(.08, .09, .14), vec3(.8, .65, .46), .46 + .42 * sin(a - .8));
    rail *= 1. - .69 * joints;
    rail += light * (.88 * line(d + .02, .005, w) + .48 * line(d - .022, .003, w));
    bg = mix(bg, rail, line(d, .029, w));
    bg += light * (line(d - .064, .0017, w) * .65 + line(d + .057, .0024, w));
    bg += light * exp(-abs(d + .029) * 25.) * (.25 + tap);
    return bg + (light + .4) * tap * line(d, .012, w);
}

vec3 msPlasma(vec2 q, float px, float time, float quality) {
    // Two oppositely fed arcs narrow to a bright throat at the cage.
    float x = abs(q.x);
    float signX = q.x < 0. ? -1. : 1.;
    float y = q.y * signX;
    float spine = .41 * sin(x * 2.65) * smoothstep(.04, 1.15, x);
    float w = .03 + .10 * smoothstep(.08, 1.5, x);
    float delta = y - spine;
    vec3 color = mix(vec3(.26, .69, 1.), vec3(.68, .39, 1.), .5 + .5 * signX);
    float fade = 1. - smoothstep(1.1, 2.32, x);
    if (abs(delta) > w * 5. || fade < .001) return vec3(0.);
    float wave = x * 14. + time * 16.;
    float current = .7 + .3 * sin(wave + sin(x * 4.1));
    vec3 light = color * (.46 * exp(-abs(delta) / (w * 1.4)) + .41 * exp(-abs(delta) / w * 5.));
    for (int i = 0; i < 5; i++) {
        float f = float(i);
        float strength = clamp(2. + 3. * quality - f, 0., 1.);
        if (strength <= 0.) break;
        float u = delta - w * (.41 + .17 * f) * sin(4.3 * x + f * 1.23 + time * 3.);
        float beam = line(u, .0017 + .001 * (4. - f), px);
        light += (color + vec3(.20)) * (.21 * exp(-abs(u) / w * 9.) + .77 * beam) *
                 (.5 + .5 * cos(wave * .5 + f * 2.)) * current * strength;
    }
    return light * fade;
}

vec3 millenniumRecipe(vec2 page, vec2 world, float pixel, float t, float quality, float synthesis, float content) {
    vec3 tint = mix(vec3(1., .68, .29), vec3(.38, .82, 1.), synthesis);
    bool regular = MaskA.z > MaskA.x && MaskB.z <= MaskB.x;
    float margin = MaskA.x * world.x;
    float radius = regular ? clamp(.39 * margin, pixel, .29) : .286;
    vec2 p = (page - Camera.zw) * world - Camera.xy * min(.42, radius * 1.5);
    vec3 sky = msChart(page, world, p, pixel, quality, tint);
    vec2 local = p / radius;
    float r = length(local);
    float px = pixel / radius;
    vec2 q = turn(local, -.51 + .08 * synthesis);
    float angle = atan(local.y, abs(local.x) < .00001 ? .00001 : local.x);
    vec3 lit = sky + tint * .1 * exp(-abs(r - 1.) * 7.);
    if (r < 2.4 && Reveal.z > 0.) {
        float spin = t + .38;
        float z = sqrt(max(.0, 1. - r * r));
        float disk = 1. - smoothstep(1. - px, 1. + px, r);
        if (q.y < 0. && synthesis < 1.) lit = mix(msCollector(lit, q, px, t), lit, synthesis);
        if (disk > 0.) lit = mix(lit, msPlate(lit, q, -z, spin, px, tint), disk);
        vec3 hot = mix(vec3(1., .37, .065), vec3(.385, .58, 1.), synthesis);
        float edge = max(r - .127, 0.);
        float flame = .55 + .25 * sin(angle * 16. + t * 7. + sin(angle * 11.)) + .15 * sin(angle * 51. - t * 4.);
        float flare = exp(-edge * (7.5 - flame * 5.7)) * (.28 + .38 * flame);
        lit += hot * (flare + .58 * exp(-edge * 22.));
        vec3 plasma = vec3(0.);
        if (synthesis > 0.) plasma = synthesis * msPlasma(turn(local, 1.03), px, t, quality);
        lit += plasma;
        if (r < .30) {
            vec2 cage = texture(Shell, (vec2(72.) + turn(local, -t) * (68. / .224)) / 1024.).rg;
            if (r < .235) lit += tint * .30 * cage.g;
            if (r < .127 + px) {
                vec2 uv = local / .127;
                vec3 axis = vec3(uv, sqrt(max(.0, 1. - dot(uv, uv))));
                float granule = stellarConvection(axis, t * 3., vec3(.3, .4, .2), 1., quality, px / .127);
                vec3 core = mix(hot, vec3(1., .99, .89), .46 * axis.z + .78 * granule);
                lit = mix(core, lit, smoothstep(.127 - px, .127 + px, r));
            }
            if (r < .235) lit = mix(lit, mix(vec3(.06, .09, .16), SILVER, .32 + .32 * sin(angle)), cage.r * .96);
        }
        if (disk > 0.) lit = mix(lit, msPlate(lit - plasma, q, z, spin, px, tint) + plasma, disk * smoothstep(.0,.24,q.y));
        if (q.y >= 0. && synthesis < 1.) lit = mix(msCollector(lit, q, px, t), lit, synthesis);
        // A thin glancing highlight separates the cage from the outer rim.
        lit += tint * (.31 * line(r - 1.019, .0016, px) * smoothstep(-.07, .24, q.y)
                + .23 * line(local.y + .002, px * .45, px) * exp(-abs(local.x) * 1.9));
    }
    vec3 color = mix(vec3(.014, .022, .052), sky, Reveal.x)
            + (lit - sky) * Reveal.z * smoothstep(5., 28., radius / pixel);
    if (regular) color *= 1. - .58 * smoothstep(MaskA.z, MaskA.z + .11, page.x);
    return mix(color, vec3(.017, .029, .066), .36 * content);
}
