#version 150

#moj_import <gt_shanhai:stellar_photosphere.glsl>
#moj_import <gt_shanhai:distant_stellar_field.glsl>

uniform sampler2D Sky;
uniform sampler2D Shell;
uniform int Bake;
uniform ivec4 SceneIds;
uniform vec4 Themes;
uniform vec4 Scene;     // aspect, wrapped phase, recipe load, effect quality
uniform vec4 Reveal;    // sky, coordinate grid, structure, inspected recipe pulse
uniform float PrimordialBoot;
uniform vec4 Camera;    // mouse offset and subject center in normalized page coordinates
uniform vec4 MaskA;
uniform vec4 MaskB;
in vec2 uv;
out vec4 fragColor;

const float TAU = 6.28318530718;
const vec3 GOLD = vec3(1.0, .64, .29);
const vec3 CYAN = vec3(.20, .73, .94);
const vec3 SILVER = vec3(.74, .87, .98);

float line(float distance, float width, float pixel) {
    return 1.0 - smoothstep(max(0.0, width - pixel), width + pixel, abs(distance));
}

vec2 turn(vec2 p, float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, -s, s, c) * p;
}

vec3 field(vec2 p, float tiles, float intensity) {
    vec2 cell = floor(p * tiles);
    float rng = hash(vec3(cell, tiles));
    vec2 offset = vec2(hash(vec3(cell, 9.1)), hash(vec3(cell, 4.3))) * .64 + .18;
    vec2 delta = fract(p * tiles) - offset;
    float radius = mix(.017, .085, rng * rng);
    float star = exp(-dot(delta, delta) / (radius * radius)) * smoothstep(.72, .99, rng);
    return mix(vec3(.42, .65, 1.0), vec3(.94, .76, .52), rng * rng) * star * intensity;
}

vec3 bakeSky(vec2 p) {
    float seam = p.y - .70 + .38 * p.x + .10 * sin(p.x * 6.0);
    float band = exp(-9.0 * seam * seam);
    float clouds = noise(vec3(p * vec2(3.8, 6.4), 4.0));
    clouds *= .48 + .52 * noise(vec3(p * 12.5 + clouds * .7, 8.0));
    vec3 ink = vec3(.011, .024, .048) + vec3(.026, .075, .124) * band * clouds;
    ink += vec3(.057, .030, .040) * band * smoothstep(.52, .77, clouds);
    ink += field(p, 62.0, .50) + field(p, 117.0, .27) + field(p, 193.0, .16);
    return ink;
}

float ellipse(vec2 p, vec2 size) {
    // Gradient-normalized implicit ellipse, in the same units as the physical pixel footprint.
    vec2 q = p / size;
    return (dot(q, q) - 1.0) / max(.001, 2.0 * length(q / size));
}

float grid(vec2 p, float spacing, float pixel) {
    vec2 d = abs((fract(p / spacing + .5) - .5) * spacing);
    return line(min(d.x, d.y), pixel * .45, pixel * .8);
}

vec3 harvest(vec2 p, float r, float phi, float t, float pixel, float quality) {
    const float edge = .171;
    float disc = 1.0 - smoothstep(edge - pixel, edge + pixel, r);
    vec3 color = GOLD * (.30 * exp(-abs(r - edge) * 35.0) + .38 * exp(-abs(r - edge) * 138.0));
    if (disc > 0.0) {
        vec3 sphere = vec3(p / edge, sqrt(max(0.0, 1.0 - r * r / (edge * edge))));
        float surface = .5 + .24 * sin(sphere.x * 18.0 + sphere.y * 11.0 + sin(sphere.y * 13.0 + t));
        if (quality > .1) surface = mix(surface, stellarConvection(sphere, t, vec3(sin(t), 0.0, cos(t)), .9, quality), quality);
        color += disc * mix(vec3(.72, .17, .036), vec3(1.30, .92, .46), surface + .16 * sphere.z);
    }
    for (int i = 0; i < 4; ++i) {
        float index = float(i);
        vec2 q = turn(p, -.48 + index * .72 + .28 * sin(t + index * 1.36));
        float dist = ellipse(q, vec2(.245 + index * .041, .068 + index * .025));
        float angle = atan(q.y * 2.7, q.x);
        float n = angle - t * (index * 2.0 + 2.0);
        float braces = smoothstep(-.10, .48, cos(n * 24.0));
        float occlusion = mix(1.0, .12, disc * smoothstep(-pixel, pixel, q.y));
        color += mix(SILVER, GOLD, .57) * occlusion * (
            (.24 + .44 * braces) * line(dist, pixel * .8, pixel) + .22 * line(dist - .005, pixel * .5, pixel));
        float node = pow(max(0.0, cos(n * (3.0 + index))), mix(18.0, 40.0, quality));
        color += GOLD * occlusion * quality * node * exp(-abs(dist) * 170.0) * .85;
    }
    float strut = line(sin(phi * 8.0) * r / 8.0, pixel * .55, pixel);
    color += SILVER * strut * smoothstep(.18, .25, r) * (1.0 - smoothstep(.33, .395, r)) * .23;
    return color;
}

vec3 section(vec2 p, float r, float phi, float t, float pixel, float quality) {
    float slice = dot(p, normalize(vec2(-.61, .79))) + .016 * sin(t);
    float cut = smoothstep(-pixel, pixel, slice);
    float sphere = 1.0 - smoothstep(.217 - pixel, .217 + pixel, r);
    float layer = smoothstep(.046, .053, r) + smoothstep(.102, .110, r) + smoothstep(.162, .169, r);
    vec3 color = sphere * mix(GOLD * (.63 - layer * .13), CYAN * (.22 + layer * .045), cut);
    color += sphere * cut * vec3(.13, .055, .015) * (.5 + .5 * cos(94.0 * r - 9.0 * phi + sin(t) * .9));
    float faces = line(r - .048, pixel * .6, pixel) + line(r - .106, pixel * .7, pixel)
        + line(r - .166, pixel * .6, pixel) + line(r - .217, pixel, pixel);
    color += mix(GOLD, CYAN, cut * .55) * faces * (.22 + .45 * cut);
    color += SILVER * line(slice, pixel * .6, pixel) * (1.0 - smoothstep(.267, .346, r)) * .49;
    vec2 q = turn(p, .64);
    for (int i = 0; i < 4; ++i) {
        float f = float(i);
        float flux = ellipse(q - vec2(.031 + .018 * f, 0), vec2(.255 + .035 * f, .079 + .028 * f));
        float marker = pow(max(0.0, cos(7.0 * phi + t * (2.0 + f))), 12.0);
        color += CYAN * (line(flux, pixel * .62, pixel) * .39 + exp(-abs(flux) * 155.0) * marker * quality * .52)
            * smoothstep(.193, .227, r);
    }
    float callouts = line(q.y - .068, pixel * .5, pixel) + line(q.y + .118, pixel * .5, pixel);
    color += SILVER * callouts * smoothstep(.085, .12, q.x) * (1.0 - smoothstep(.305, .343, q.x)) * .39;
    return color;
}

vec3 kerr(vec2 p, float r, float phi, float t, float pixel, float quality) {
    float shadow = length((p - vec2(.017, 0)) * vec2(.93, 1.08));
    float horizon = smoothstep(.117 - pixel, .117 + pixel, shadow);
    vec2 disc = turn(p, -.28);
    float disk = length(vec2(disc.x, disc.y * 4.6));
    float w = smoothstep(.145, .185, disk) * (1.0 - smoothstep(.238, .419, disk));
    float grain = .66 + .34 * cos(disk * 195.0 + 3.0 * atan(disc.y * 4.6, disc.x) + 7.0 * t);
    float asymmetry = .34 + .66 * smoothstep(-.31, .22, -disc.x);
    vec3 color = mix(vec3(.78, .28, .13), GOLD, grain) * w * asymmetry * (.63 + .32 * grain);
    float photon = ellipse(p - vec2(.022, -.003), vec2(.143, .133));
    float farArc = ellipse(p - vec2(.018, -.018), vec2(.220, .182)) + .012 * cos(phi * 2.0);
    color += GOLD * (.56 * line(photon, pixel * .90, pixel) + .23 * exp(-abs(photon) * 123.0)) * asymmetry;
    color += GOLD * (.49 + quality * .14 * cos(8.0 * phi + 3.0 * t)) * line(farArc, pixel * .65, pixel)
        * smoothstep(.025, .15, -p.y);
    vec2 warped = p + .027 * p / max(dot(p, p), .014);
    color += CYAN * .14 * grid(warped, .062, pixel) * exp(-r * 3.8);
    return color * horizon;
}

vec3 whiteOutlet(vec2 p, float r, float phi, float t, float pixel, float quality) {
    float exit = .083;
    float engine = (1.0 - smoothstep(exit - pixel, exit + pixel, r));
    float twist = 11.0 * r - 4.0 * t;
    float streams = pow(max(0.0, cos(7.0 * phi - twist)), 6.0);
    float wave = .5 + .5 * cos(35.0 * r - t * 7.0);
    float envelope = smoothstep(.066, .122, r) * exp(-r * 4.7) * (1.0 - smoothstep(.35, .54, r));
    vec2 axis = turn(p, -.68);
    float jets = exp(-abs(axis.x) * (25.0 + 13.0 * (1.0 - quality)))
        * smoothstep(.059, .145, abs(axis.y)) * (1.0 - smoothstep(.24, .51, abs(axis.y)));
    float interference = ellipse(p, vec2(.24, .20)) + .009 * cos(6.0 * phi - 3.0 * t);
    return SILVER * (engine * (1.0 + .3 * (1.0 - r / exit)) + .53 * exp(-r * 17.0))
        + CYAN * (streams * (.65 + .54 * wave) * envelope + jets * (.27 + .40 * wave)
        + .30 * line(interference, pixel * .7, pixel))
        + SILVER * line(r - .122 - .004 * cos(phi * 7.0 - t * 3.0), pixel * .8, pixel) * .69;
}

float mask(vec4 bounds) {
    if (bounds.z <= bounds.x || bounds.w <= bounds.y) return 0.0;
    vec2 edge = max(bounds.xy - uv, uv - bounds.zw);
    return 1.0 - smoothstep(-.006, .032, max(edge.x, edge.y));
}

vec3 engineering(int scene, vec2 p, float r, float phi, float t, float pixel, float quality) {
    if (scene == 0) return harvest(p, r, phi, t, pixel, quality);
    if (scene == 1) return section(p, r, phi, t, pixel, quality);
    if (scene == 2) return kerr(p, r, phi, t, pixel, quality);
    if (scene == 3) return whiteOutlet(p, r, phi, t, pixel, quality);
    if (scene == 5) {
        vec2 block = abs(turn(p, .78));
        float layer = max(block.x, block.y);
        float shell = line(layer - .08, pixel, pixel) + line(layer - .142, pixel, pixel) + line(layer - .208, pixel, pixel);
        float expansion = line(layer - (.08 + .13 * (.5 - .5 * cos(t * 5.0))), pixel, pixel);
        return SILVER * shell * .44 + vec3(.58, .46, .83) * expansion * .65;
    }
    if (scene == 6) {
        vec2 axis = turn(p, -.42);
        float jet = line(axis.y - .028 * sin(axis.x * 18.0), .006, pixel)
            * smoothstep(.02, .09, axis.x) * (1.0 - smoothstep(.19, .34, axis.x));
        return kerr(p, r, phi, t, pixel, quality) * .66 + vec3(.92, .76, .46) * jet * .66;
    }
    if (scene == 7) {
        vec2 a = abs(p);
        float path = smoothstep(-.21, -.18, p.x) * (1.0 - smoothstep(.19, .23, p.x));
        float branches = line(a.y - clamp(-p.x * .6, 0.0, .08), pixel * 1.1, pixel);
        float core = line(max(a.x, a.y) - .023, pixel, pixel);
        return vec3(.38, .43, .81) * branches * path * .78 + CYAN * core * .5;
    }
    return vec3(0);
}

#moj_import <gt_shanhai:primordial_mechanism.glsl>
#moj_import <gt_shanhai:millennium_recipe.glsl>
#moj_import <gt_shanhai:asteria_recipe.glsl>

void main() {
    if (Bake == 1) {
        fragColor = vec4(bakeSky(uv), 1);
        return;
    }
    vec2 world = vec2(Scene.x, 1.0);
    float narrow = 1.0 - smoothstep(.59, 1.0, Scene.x);
    float subjectScale = mix(1.0, max(.25, Scene.x * .93), narrow);
    vec2 center = mix(Camera.zw, vec2(.52, Camera.w), narrow);
    vec2 p = ((uv - center) * world - Camera.xy) / subjectScale;
    float r = length(p);
    float pagePixel = fwidth(uv.y);
    float pixel = pagePixel / subjectScale;
    float t = Scene.y * TAU;
    float q = Scene.w;
    float content = max(mask(MaskA), mask(MaskB));
    float generation = dot(Themes, vec4(equal(SceneIds, ivec4(8))));
    float synthesis = dot(Themes, vec4(equal(SceneIds, ivec4(9))));
    float millennium = generation + synthesis;
    float disassembly = dot(Themes, vec4(equal(SceneIds, ivec4(10))));
    float collection = dot(Themes, vec4(equal(SceneIds, ivec4(11))));
    float mining = disassembly + collection;
    float chart = millennium + mining;
    vec4 others = Themes;
    vec3 horizon = vec3(0.0);
    if (chart > .001) {
        if (millennium > 0.) horizon += millennium * millenniumRecipe(uv, world, pagePixel, t, q, synthesis / millennium, content);
        if (mining > 0.) horizon += mining * miningChart(world, pagePixel, t, q, collection / mining, content);
        horizon /= chart;
        if (chart > .999) {
            fragColor = vec4(horizon, 1.0);
            return;
        }
        // Composite the remaining scenes at full strength before fading into the stellar chart.
        others = Themes * vec4(lessThan(SceneIds, ivec4(8))) / (1.0 - chart);
    }
    float primordialWeight = dot(others, vec4(equal(SceneIds, ivec4(4))));
    if (primordialWeight > .999) {
        fragColor = vec4(mix(primordialMechanism(p, uv, world, pixel, t, q), horizon, chart), 1.0);
        return;
    }
    float kerrWeight = dot(others, vec4(equal(SceneIds, ivec4(2)))) + dot(others, vec4(equal(SceneIds, ivec4(6))));
    float whiteWeight = dot(others, vec4(equal(SceneIds, ivec4(3))));
    float harvestWeight = dot(others, vec4(equal(SceneIds, ivec4(0))));
    float bend = kerrWeight * .009 - whiteWeight * .006 + harvestWeight * .003;
    vec2 offset = p * bend * subjectScale / max(dot(p, p), .012);
    vec2 skyUv = .5 + ((uv - .5) * world + offset - Camera.xy * .25) * (.91 / max(1.0, Scene.x));
    vec3 base = texture(Sky, skyUv).rgb;
    float fade = mix(1.0, .24, content);
    float stellarWeight = harvestWeight + dot(others, vec4(equal(SceneIds, ivec4(1))));
    if (stellarWeight > .001 && r > .24) {
        float separation = smoothstep(.24, .41, r);
        base += distantStellarField(uv, Scene.x, Camera.xy * .18, pagePixel, q) * (stellarWeight * separation * fade);
    }
    float origin = .45 + .55 * exp(-dot(p, p) * 3.2);
    vec2 plane = (uv - .5) * world;
    float network = .22 * grid(plane, .109, pagePixel) + .26 * grid(plane, .436, pagePixel);
    float rim = line(p.x + .42, pixel * .5, pixel) + line(p.y - .34, pixel * .5, pixel);
    vec3 structure = vec3(0);
    float survey = 0.0;
    if (r < .64 && Reveal.z > 0.0) {
        float phi = atan(p.y, abs(p.x) < .000001 ? .000001 : p.x);
        for (int i = 0; i < 4; ++i) {
            if (others[i] > .001) structure += others[i] * engineering(SceneIds[i], p, r, phi, t, pixel, q);
        }
        if (kerrWeight > .001) {
            float shadow = length((p - vec2(.017, 0)) * vec2(.93, 1.08));
            base *= 1.0 - .97 * kerrWeight * Reveal.z * (1.0 - smoothstep(.113, .122, shadow));
        }
        structure *= (1.0 - smoothstep(.53, .63, r));
        float axis = min(abs(p.x), abs(p.y));
        float ticks = line(sin(24.0 * phi) * r / 24.0, pixel * .55, pixel);
        survey = ticks * smoothstep(.402, .407, r) * (1.0 - smoothstep(.416, .421, r));
        survey += line(axis, pixel * .55, pixel) * smoothstep(.424, .434, r) * (1.0 - smoothstep(.462, .47, r));
    }
    vec3 color = mix(vec3(.017, .025, .045), base * (.79 + .36 * origin), Reveal.x);
    color += CYAN * (network * .10 + rim * .055) * Reveal.y * fade;
    color += SILVER * survey * .28 * Reveal.y * fade;
    color += structure * (.64 + .22 * Scene.z + .08 * Reveal.w) * Reveal.z * fade;
    color = mix(color, vec3(.013, .027, .052), content * .23);
    if (primordialWeight > .001) {
        color = mix(color, primordialMechanism(p, uv, world, pixel, t, q), primordialWeight);
    }
    fragColor = vec4(mix(color, horizon, chart), 1.0);
}
