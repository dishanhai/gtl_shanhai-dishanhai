#version 150
uniform sampler2DMS samples;
out vec4 fragColor;

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    vec4 a = texelFetch(samples, pixel, 0) + texelFetch(samples, pixel, 1);
    vec4 b = texelFetch(samples, pixel, 2) + texelFetch(samples, pixel, 3);
    fragColor = (a + b) * .25;
}
