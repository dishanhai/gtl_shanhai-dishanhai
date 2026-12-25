#version 150

uniform sampler2D Sampler0;
uniform float Phase;
in vec2 uv;
out vec4 fragColor;

void main() {
    ivec2 cell = ivec2(uv * vec2(16.0, 256.0));
    vec4 ink = texelFetch(Sampler0, cell, 0);
    if (ink.a < 0.5) discard;

    // Quantize the light to glyph texels. Each tier delays the same diagonal sweep.
    float row = float(cell.y % 16);
    float tier = float(cell.y / 16);
    float cycle = fract(Phase * 2.0 - tier * 0.0625);
    float offset = float(cell.x) + row * 0.65 - mix(-4.0, 20.0, cycle);
    float glint = 1.0 - smoothstep(0.0, 2.25, abs(offset));
    float trail = 1.0 - smoothstep(0.0, 3.5, abs(offset + 2.5));
    vec3 enamel = ink.rgb * mix(1.0, 0.78, row / 4.0);
    vec3 rim = mix(ink.rgb, vec3(0.46, 0.86, 1.0), 0.48);
    vec3 color = mix(enamel, rim, trail * 0.82);
    fragColor = vec4(mix(color, vec3(1.0, 0.99, 0.94), glint * 0.94), 1.0);
}
