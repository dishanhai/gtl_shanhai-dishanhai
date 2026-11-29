#version 150

uniform vec4 Viewport; // width, height, construction, handoff
uniform vec4 Scene;   // seconds, opacity, fraction, style
uniform vec4 Accent;  // brand RGB, quality
in vec2 uv;
out vec4 fragColor;
const float TAU = 6.2831853;

float stroke(float d, float width) {
    float aa = max(fwidth(d) * .75, .00007);
    return 1.0 - smoothstep(max(0.0, width - aa), width + aa, abs(d));
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 v = b - a;
    return length(p - a - v * clamp(dot(p - a, v) / dot(v, v), 0.0, 1.0));
}

float orbit(vec2 p, float radius, float tilt, float flatten, float scan, float build) {
    float s = sin(tilt), c = cos(tilt);
    vec2 q = mat2(c, s, -s, c) * p;
    vec2 n = q / vec2(radius, radius * flatten);
    float r = length(n);
    float a = atan(n.y, n.x + .00001) / TAU;
    float leadingEdge = fract(a + .5);
    float reveal = smoothstep(leadingEdge - .024, leadingEdge, build) * smoothstep(0.0, .06, build);
    float metal = stroke((r - 1.0) * radius * flatten, .0013);
    float beacon = pow(max(0.0, cos(TAU * (a - scan))), 38.0);
    return metal * reveal * (.21 + .22 * step(0.0, n.y) + .56 * beacon);
}

float structure(vec2 p, float phase) {
    vec2 q = abs(p);
    vec2 a = vec2(.08, .24), b = vec2(.24, .24), c = vec2(.37, .10);
    float frame = min(segment(q, a, b), segment(q, b, c));
    float brace = segment(q, vec2(.26, .13), vec2(.21, .07));
    float ticks = max(q.y - .015, abs(fract(q.x * 60.0) - .5) / 60.0);
    return (.58 * stroke(frame, .0017) + .33 * stroke(brace, .0016)
            + .28 * stroke(ticks, .0009) * step(.29, q.x) * step(q.x, .45))
            * smoothstep(q.x - .09, q.x + .01, phase * .5);
}

void main() {
    bool calm = Accent.w > 2.5;
    bool rich = Accent.w < 1.5;
    float minSide = min(Viewport.x, Viewport.y);
    vec2 aspect = Viewport.xy / max(minSide, 1.0);
    vec2 p = (uv - vec2(.5)) * aspect;
    float t = calm ? 0.0 : Scene.x;
    float radius = length(p);
    float sweep = Scene.z >= 0.0 ? Scene.z : fract(t / 4.0);
    float glow = 0.0, lines = 0.0;
    if (Scene.w < .5 || abs(Scene.w - 3.0) < .5) {
        float construction = Scene.z >= 0.0 ? Scene.z : 1.0;
        float shift = calm ? 0.0 : .045 * sin(TAU * t / 12.0);
        lines += orbit(p, .34 * 1.14, -.34 + shift, .47, sweep, construction);
        lines += orbit(p, .29 * 1.14, .66 + shift, .54, -sweep, construction);
        if (rich) lines += .62 * orbit(p, .38 * 1.14, -.72, .69, 2.0 * sweep, construction);
        if (abs(Scene.w - 3.0) < .5) {
            float pulse = calm ? .6 : fract(t / 2.4);
            lines += stroke(radius - (.07 + pulse * .33), .0021) * (1.0 - pulse) * .72;
        }
        glow = .44 * exp2(-radius * radius * 105.0) + .85 * exp2(-radius * radius * 2800.0);
    } else if (Scene.w < 1.5) {
        lines = structure(p, Scene.z >= 0.0 ? Scene.z : .64 + .36 * sin(sweep * TAU));
        lines += .35 * structure(p.yx * .78, 1.0);
    } else if (Scene.w < 2.5) {
        float grid = abs(fract(p.x * 12.0) - .5) / 12.0;
        lines = .4 * stroke(grid, .0017) * step(abs(p.y), .28) * step(abs(p.x), .42);
        float head = -.41 + .82 * (1.0 - abs(2.0 * sweep - 1.0));
        lines += stroke(segment(p, vec2(head, -.32), vec2(head, .32)), .003);
    } else {
        vec2 q2 = abs(p);
        lines = .68 * stroke(segment(q2, vec2(.06, .0), vec2(.39, .0)), .003);
        float root = abs(p.x + .39 - sweep * .78) + abs(p.y);
        lines += 1.0 - smoothstep(.031, .049, root);
        lines += .64 * stroke(abs(q2.x - .39) + q2.y - .044, .004);
    }
    vec3 light = Accent.rgb * (lines * .82 + glow * .47);
    light += vec3(.86, .91, .95) * glow * .52;
    float alpha = clamp(lines + glow, 0.0, 1.0);
    vec3 color = light / max(alpha, .001);
    fragColor = vec4(color, alpha * Scene.y);
}
