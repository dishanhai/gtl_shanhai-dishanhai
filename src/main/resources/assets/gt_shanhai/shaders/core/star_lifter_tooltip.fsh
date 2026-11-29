#version 150

uniform vec4 Viewport;
uniform vec4 Scene;
uniform vec4 Accent;
in vec2 uv;
out vec4 fragColor;

float dust(vec2 p, float spacing, float t) {
    vec2 cell = floor(p / spacing);
    vec2 anchor = vec2(0.5) + vec2(sin(dot(cell, vec2(1.9, 4.7))), cos(dot(cell, vec2(3.1, 2.3)))) * 0.31;
    float radius = length((fract(p / spacing) - anchor) * spacing);
    return (1.0 - smoothstep(0.28, 1.25, radius)) * (0.6 + 0.4 * cos(t * 0.3 + cell.x + cell.y));
}

void main() {
    vec2 p = uv * Viewport.xy;
    float edge = min(min(p.x, p.y), min(Viewport.x - p.x, Viewport.y - p.y));
    float clipped = min(edge, (min(p.x, Viewport.x - p.x) + min(p.y, Viewport.y - p.y) - 6.0) * 0.7071);
    if (clipped <= 0.0) discard;
    float t = Scene.x;
    vec2 displaced = p + Viewport.zw;
    vec2 light = (displaced - vec2(Viewport.x - 43.0, 29.0)) / vec2(71.0, 32.0);
    float header = 1.0 - smoothstep(39.0, 67.0, p.y);
    float nebula = 0.50 + 0.28 * sin(displaced.x * 0.035 + sin(displaced.y * 0.045 + t * 0.11) * 1.7 - t * 0.08);
    vec3 blue = vec3(0.020, 0.028, 0.061);
    vec3 purple = vec3(0.056, 0.032, 0.094);
    vec3 color = mix(blue, purple, nebula * (0.23 + header * 0.77));
    color += Accent.rgb * exp(-dot(light, light)) * 0.082 * header * Scene.w * Accent.a;
    if (Scene.z >= 2.0) {
        float stars = dust(displaced + vec2(t * 0.61, -t * 0.14), 26.0, t);
        if (Scene.z >= 3.0) stars += 0.55 * dust(displaced * 0.68 - vec2(t * 0.19, 11.0), 23.0, t);
        color += vec3(0.28, 0.31, 0.48) * stars * mix(0.042, 0.26, header) * Accent.a;
    }
    fragColor = vec4(color, Scene.y * 0.99 * smoothstep(0.0, 1.0, clipped));
}
