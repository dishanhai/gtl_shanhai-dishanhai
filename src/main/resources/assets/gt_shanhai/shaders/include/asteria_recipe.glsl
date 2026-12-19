// A schematic of the two independently driven collars and the mineral body.
// Orbit phase is illustrative, never a server progress sample.
// Plate tops and a projected lower wall share a single angular coordinate.
// The two collars have different tilts and opposite drives.
vec3 miningRail(vec3 background, vec2 p, vec2 axes, float t, vec3 tint, float px) {
    float d = ellipse(p, axes);
    if (abs(d) > .14) return background;
    vec2 unit = p / axes;
    float a = atan(unit.y, unit.x);
    float spin = a + t;
    float brace = smoothstep(.69, .83, cos(24. * spin));
    float panel = smoothstep(-.91, -.56, cos(72. * spin));
    float panelLight = .77 + .23 * cos(24. * spin);
    float led = pow(max(0., cos(6. * spin)), 20.);
    float light = clamp(.58 - .31 * sin(a + .72) - 2.1 * d, .13, .9);
    float extent = .035 + .015 * brace;
    float wall = ellipse(p - vec2(0., .047), axes);
    float rib = smoothstep(.60, .95, cos(144. * spin));
    vec3 steel = mix(vec3(.018, .027, .062), SILVER, light * (.44 + .38 * panel + .17 * brace) * panelLight);
    vec3 hull = vec3(.02, .035, .09) + SILVER * ((.13 + .18 * panel + .08 * rib) * light);
    hull += tint * (.22 * brace + .84 * panel * line(abs(wall) - .014, .005, px));
    vec3 c = mix(background, hull, line(wall, extent, px));
    c += SILVER * line(abs(wall) - extent, .0025, px) * (.3 + .25 * panel);
    steel *= 1. - .65 * line(d + .004, .012, px);
    steel += tint * (.78 * line(d + .005, .003, px) + .16 * brace);
    c = mix(c, steel, line(d, extent, px));
    c += SILVER * line(abs(d) - extent, .0025, px) * (.27 + .36 * panel);
    c += tint * (line(d + .058, .002, px) * .44 + led * exp(-abs(d + .021) * 41.));
    return c;
}

vec3 miningChart(vec2 world, float pixel, float t, float quality, float collection, float content) {
    bool panel = MaskA.z > MaskA.x && MaskB.z <= MaskB.x;
    float radius = panel ? clamp(MaskA.x * world.x * .436, pixel, .374) : min(.33, .39 * world.x);
    vec2 delta = (uv - Camera.zw) * world - Camera.xy * radius;
    vec2 p = delta / radius;
    float r = length(p);
    float px = pixel / radius;
    vec3 tint = mix(vec3(.68, .49, 1.), vec3(1., .67, .30), collection);
    vec3 sky = msChart(uv, world, delta, pixel, quality, tint);
    vec3 c = sky;
    if (r < 1.26 && Reveal.z > 0.) {
        vec2 mainRing = turn(p, -.032);
        vec2 cutter = turn(p, -.853);
        vec2 equator = vec2(.85, .336), tilted = vec2(.99, .276);
        float sweep = 2. * t + .62;
        vec3 rail = mix(vec3(.34, .65, 1.), tint, .40);
        if (mainRing.y < 0.) c = miningRail(c, mainRing, equator, t, rail, px);
        if (cutter.y < 0.) c = miningRail(c, cutter, tilted, -sweep, tint, px);
        vec2 heads = tilted * vec2(cos(sweep), sin(sweep));
        float reach = length(heads);
        vec2 along = heads / reach;
        float beam = abs(dot(cutter, vec2(-along.y, along.x)));
        float focus = (.86 + .14 * cos(17. * t)) * (1. - smoothstep(reach, reach + px, r));
        c += tint * focus * (line(beam, .002, px) + .33 * exp(-beam * 72.));
        if (r < .32) {
            vec2 samplePoint = turn(p, t) * vec2(.94, 1.13);
            float edge = length(samplePoint) + .093 * (noise(vec3(samplePoint * 15., 6.)) - .5) - .215;
            float z = sqrt(max(.0, .215 * .215 - dot(samplePoint, samplePoint)));
            vec3 surface = vec3(samplePoint, z);
            float ore = noise(surface * 23. + .7);
            float chip = hash(floor(surface * 56.));
            float seam = 1. - smoothstep(.014, .062, abs(ore - .49));
            float sun = clamp(dot(normalize(surface), vec3(-.38, -.47, .75)), .0, 1.);
            vec3 rock = mix(vec3(.043, .047, .091), SILVER, (.07 + .28 * chip + .32 * ore) * sun);
            rock += GOLD * (.34 + .82 * chip) * seam;
            rock += GOLD * quality * .22 * exp(-6. * abs(ore - .49));
            rock += tint * (.40 + .39 * quality) * exp(-abs(edge) * 70.);
            c = mix(c, rock, 1. - smoothstep(-px, px, edge));
            c += (tint + .35) * exp(-beam * 54. - abs(edge) * 36.) * focus;
        }
        if (mainRing.y >= 0.) c = miningRail(c, mainRing, equator, t, rail, px);
        if (cutter.y >= 0.) c = miningRail(c, cutter, tilted, -sweep, tint, px);
        c += (tint + .48) * exp(-length(cutter - heads * sign(dot(cutter, heads))) * 43.);
    }
    vec3 color = mix(vec3(.016, .022, .051), sky, Reveal.x) + (c - sky) * Reveal.z * smoothstep(6., 26., radius / pixel);
    if (panel) color *= 1. - .55 * smoothstep(MaskA.z, MaskA.z + .12, uv.x);
    // The recipe tray supplies its own text scrim. Keep chart detail visible through it.
    return mix(color, vec3(.014, .023, .053), .16 * content);
}
