#version 150

uniform sampler2D Scene;     // colour already presented beneath the GUI
uniform vec4 Viewport;       // destination origin + extent, bottom-up framebuffer pixels
uniform vec4 Scale;          // inverse logical size, then half a source texel
uniform vec4 Panel;          // width, height, radius (GU); chrome, readings, selection, overlay, zoom
uniform vec4 Optics;         // quality, borrowed source, press, fade out
uniform vec2 Pointer;        // logical top-left coordinates, negative when inactive
in vec2 uv;
out vec4 fragColor;

vec3 sceneAt(vec2 p) {
    return texture(Scene, clamp(p, Scale.zw, vec2(1.0) - Scale.zw)).rgb;
}

// The presentation itself is a nearest blit. Interpolate only the turned lip so that
// subpixel motion across a one-texel star does not step through adjacent texels.
vec3 bevelAt(vec2 p) {
    vec2 unit = 2.0 * Scale.zw;
    vec2 f = fract(p / unit - 0.5);
    vec2 lo = p - f * unit;
    return mix(mix(sceneAt(lo), sceneAt(lo + vec2(unit.x, 0.0)), f.x),
               mix(sceneAt(lo + vec2(0.0, unit.y)), sceneAt(lo + unit), f.x), f.y);
}

void main() {
    bool overlay = Panel.w == 3.0;
    float zoom = float(Panel.w == 4.0);
    float dense = float(Panel.w == 1.0 || Panel.w >= 3.0);
    float lens = float(Panel.w == 2.0);
    float press = Optics.z;
    vec2 p = (uv - 0.5) * Panel.xy;
    vec2 halfSize = Panel.xy * 0.5 - vec2(0.64 * press);
    float radius = min(Panel.z, min(halfSize.x, halfSize.y));
    vec2 q = abs(p) - halfSize + radius;
    vec2 bend = max(q, 0.0);
    float arc = length(bend);
    float depth = radius - arc - min(max(q.x, q.y), 0.0);
    float pixel = max(fwidth(depth), 0.001);
    if (depth <= 0.0) discard;
    float coverage = smoothstep(0.0, 0.76 * pixel, depth) * Optics.y * (1.0 - Optics.w);

    // Refraction has no support in the text bed. Always use screen space, even during motion.
    vec2 face = q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
    vec2 normal = sign(p) * (arc > 0.0001 ? bend / arc : face);
    vec2 source = (gl_FragCoord.xy - Viewport.xy) / Viewport.zw;
    float edge = 1.0 - smoothstep(0.15, 3.9 - lens, depth);
    float reach = (1.24 - 0.36 * lens + 0.35 * press) * edge;
    vec2 at = source + normal * vec2(-1.0, 1.0) * reach * Scale.xy;
    bool fine = Optics.x > 1.5;
    vec3 ray = fine && edge > 0.0 ? bevelAt(at) : sceneAt(at);
    const vec3 luma = vec3(0.213, 0.715, 0.072);
    // Reading and tool regions soften their borrowed scene only inside each mask. The
    // medium tier uses two taps, the high tier four. Center and glyphs never get displaced.
    vec3 scatter = vec3(0.0);
    float frost = 0.0;
    if (edge == 0.0 && lens == 0.0) {
        vec2 d = clamp(Scale.xy * (0.68 + 0.19 * dense), 2.0 * Scale.zw, 8.0 * Scale.zw);
        vec3 a = sceneAt(at + d), b = sceneAt(at - d);
        vec3 neighbours = (a + b) * 0.5;
        vec3 surround = max(a, b);
        if (fine) {
            vec3 c = sceneAt(at + vec2(d.x, -d.y)), e = sceneAt(at + vec2(-d.x, d.y));
            neighbours = (a + b + c + e) * 0.25;
            surround = max(surround, max(c, e));
        }
        float peak = dot(ray - surround, luma);
        // A point of starlight keeps its shape; broad strokes and the passing rotor soften.
        frost = (fine ? (0.38 + 0.14 * dense + 0.12 * zoom) : (0.21 + 0.11 * dense + 0.08 * zoom))
                * (1.0 - 0.66 * smoothstep(0.04, 0.23, peak));
        scatter = (neighbours - ray) * frost;
    }

    // A magnified rotor gets a denser inner film, not a second black rectangle over the lip.
    float coat = 0.085 + 0.105 * dense + (0.13 + 0.12 * press) * lens + 0.29 * zoom * (1.0 - edge);
    vec3 tint = mix(vec3(0.119, 0.151, 0.245), vec3(0.048, 0.067, 0.126), dense);
    tint = mix(tint, vec3(0.399, 0.498, 0.824), lens);
    // Include saturated blue and gold in the shoulder, not just white. Preserve the low end.
    vec3 bed = ray + scatter;
    float brightness = max(dot(bed, luma), 0.69 * max(bed.r, max(bed.g, bed.b)));
    float excess = max(0.0, brightness - 0.176 + 0.027 * dense);
    float relief = excess * 9.0;
    float through = (1.0 - coat) * (1.0 - excess / max(0.001, brightness) * relief / (1.0 + relief));
    // The unturned part remains optically transparent. A floating sheet explicitly erases
    // previous labels with the pre-UI scene. Sum of centre and neighbour weights is one.
    float weight = overlay ? 1.0 : max(frost, smoothstep(0.0, 0.78, edge));
    float alpha = 1.0 - through * (1.0 - weight);
    vec3 light = coat * tint + through * (weight * ray + scatter);

    if (edge > 0.0) {
        // Broken silver glints at opposed grazing angles. Only the nearby lip tracks the pointer.
        float u = mix(uv.y, uv.x, abs(normal.y));
        float key = max(0.0, dot(normal, vec2(-0.56, -0.828))) * (1.0 - smoothstep(0.0, 0.46, abs(u - 0.14)));
        float tail = max(0.0, dot(normal, vec2(0.72, 0.694))) * smoothstep(0.40, 0.98, u);
        vec2 delta = (vec2(source.x, 1.0 - source.y) / Scale.xy - Pointer) / 39.0;
        float proximity = Pointer.x < 0.0 ? 0.0 : max(0.0, 1.0 - dot(delta, delta));
        float lit = 0.48 * key + 0.23 * tail + 0.42 * proximity * proximity + 0.22 * press;
        float rim = 1.0 - smoothstep(0.07, max(0.72, 1.42 * pixel), depth);
        float shine = rim * (0.070 + 0.075 * lens + lit) + edge * (0.009 + 0.12 * lit);
        shine = min(0.86, shine);
        light = mix(light, mix(vec3(0.86, 0.92, 1.0), vec3(0.75, 0.70, 1.0), tail), shine);
        alpha = mix(alpha, 1.0, shine);
    }
    fragColor = vec4(light / alpha, alpha * coverage);
}
