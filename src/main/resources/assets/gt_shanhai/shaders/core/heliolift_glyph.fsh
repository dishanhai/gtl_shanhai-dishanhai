#version 150

uniform sampler2D Sampler0;
flat in int row;
flat in vec4 ink;
in vec2 point;
out vec4 fragColor;

void main() {
    vec2 stroke = texelFetch(Sampler0, ivec2(0, row), 0).xy;
    int count = min(int(stroke.x), textureSize(Sampler0, 0).x - 1);
    float dist2 = 512.0;
    for (int i = 1; i <= count; ++i) {
        vec4 line = texelFetch(Sampler0, ivec2(i, row), 0);
        vec2 axis = line.zw - line.xy;
        vec2 q = point - line.xy;
        vec2 r = q - axis * clamp(dot(q, axis) / max(dot(axis, axis), 0.00001), 0.0, 1.0);
        dist2 = min(dist2, dot(r, r));
    }
    // Union of round strokes, with a single coverage calculation even at joins.
    float d = sqrt(dist2) - stroke.y;
    float aa = max(0.061, fwidth(point.x) * 0.619);
    fragColor = vec4(ink.rgb, ink.a * (1.0 - smoothstep(-aa, aa, d)));
}
