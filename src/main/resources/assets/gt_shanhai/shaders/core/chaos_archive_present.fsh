#version 150
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
in vec2 uv;
out vec4 fragColor;

void main() {
    // RGB is already premultiplied by coverage after filtering the cleared archive target.
    fragColor = texture(Sampler0, uv) * ColorModulator;
}
