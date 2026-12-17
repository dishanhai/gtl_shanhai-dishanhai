// The two passes share one coating. The regular path owns two filtered scene levels,
// the viewport-aware path may only sample the original, completed observation colour.
uniform vec4 Millennium; // layer, density, diffusion, edge refraction

vec3 millenniumFrost(vec2 at, vec2 unit, float diffusion, float reading) {
    vec3 ray = texture(Scene, at).rgb;
    if (diffusion <= 0.0) return ray;
#ifdef MILLENNIUM_PYRAMID
    vec3 soft = texture(Soft, at).rgb;
    if (reading > 0.0) soft = mix(soft, texture(Dense, at).rgb, .23 * reading);
#else
    vec2 d = unit * (.54 + .51 * reading);
    vec2 crossTap = vec2(d.x, -d.y);
    vec3 soft = .25 * (texture(Scene, at + d).rgb + texture(Scene, at - d).rgb
                     + texture(Scene, at + crossTap).rgb + texture(Scene, at - crossTap).rgb);
#endif
    // Keep tiny, isolated stars legible through the film. Only the borrowed scene softens.
    float peak = dot(ray - soft, vec3(.213, .715, .072));
    float frost = clamp(diffusion * (.12 + .26 * reading), 0.0, .65);
    return mix(ray, soft, frost * (1.0 - .83 * smoothstep(.012, .18, peak)));
}

// Panel coordinates run downwards, framebuffer UVs run upwards. Pixel, normal and
// refraction are evaluated in logical units, including when the source is downsampled.
vec4 millenniumGlass(vec2 panelUV, vec2 size, float corner, vec2 screen, vec2 unit,
                     vec2 pointerDelta, float reflection, float pressure, float opacity) {
    float reading = float(Millennium.x == 1.0 || Millennium.x >= 3.0);
    float selection = float(Millennium.x == 2.0);
    float modal = float(Millennium.x == 3.0);
    float zoom = float(Millennium.x == 4.0);
    vec2 halfSize = size * .5 - .45 * pressure;
    float radius = min(corner, min(halfSize.x, halfSize.y));
    vec2 p = (panelUV - .5) * size;
    vec2 q = abs(p) - halfSize + radius;
    vec2 bend = max(q, 0.0);
    float arc = length(bend);
    float depth = radius - arc - min(max(q.x, q.y), 0.0);
    float pixel = max(fwidth(depth), .001);
    float coverage = smoothstep(0.0, .8 * pixel, depth);
    if (coverage <= 0.0) discard;

    vec2 axis = q.x > q.y ? vec2(1., 0.) : vec2(0., 1.);
    vec2 normal = sign(p) * (arc > .0001 ? bend / arc : axis);
    float bevel = 1.0 - smoothstep(.0, 2.8 - .8 * selection, depth);
    float reach = Millennium.w * bevel * (1.65 + .24 * pressure);
    vec2 at = screen + normal * vec2(-1., 1.) * unit * reach;
    vec3 scene = millenniumFrost(at, unit, Millennium.z, reading);

    // The observation target already contains the sky in display space. Preserve
    // its channel ratios. Roll off just the bright metal and the exposed core.
    float density = Millennium.y - 1.0;
    float transmission = (.98 - .17 * reading - .28 * modal - .15 * zoom - .15 * selection)
                       * (1.0 - .46 * density);
    float peak = max(scene.r, max(scene.g, scene.b));
    float knee = .155 - .04 * reading - .035 * modal;
    float excess = max(0.0, peak - knee);
    float limit = min(peak, knee) + excess / (1.0 + excess * (9.0 + 6.0 * reading));
    vec3 through = scene * (transmission * limit / max(peak, .0001));

    // A colourless reflection of the same light source across all panes. The
    // broad source follows the viewport, so adjacent panels share a horizon.
    float slope = dot(vec2(screen.x, 1.0 - screen.y), vec2(.76, .24));
    float key = 1.0 - smoothstep(.0, .68, slope);
    float tail = smoothstep(.48, 1.0, slope);
    float streak = 1.0 - smoothstep(.0, .095, abs(slope - .25));
    float sky = .056 + .023 * key + .011 * tail + .018 * streak;
    float reflectionLevel = sky + .032 * density + .018 * modal + .066 * selection;
    vec3 face = through + vec3(reflectionLevel);
    if (bevel > 0.0) {
        float upper = max(0., dot(normal, vec2(-.56,-.828)));
        float lower = max(0., dot(normal, vec2(.78,.626)));
        float nearPointer = max(0., 1.0 - dot(pointerDelta,pointerDelta) / 2116.);
        float glint = upper * (.14 + .37 * key + .18 * streak) + lower * (.025 + .23 * tail)
                    + reflection * .45 * nearPointer * nearPointer + .15 * pressure;
        float rim = 1.0 - smoothstep(.10, max(.52, 1.7 * pixel), depth);
        float shine = rim * (.18 + .10 * selection + glint) + bevel * (.012 + .095 * glint);
        face = mix(face, vec3(.944, .972, 1.), min(.86, shine));
    }
    // Composite the pre-UI scene once. A modal fully replaces all previously painted text.
    return vec4(face, coverage * opacity);
}
