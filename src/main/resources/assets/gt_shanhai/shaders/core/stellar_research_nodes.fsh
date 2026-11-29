#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 spriteUV;
flat in vec4 spriteTint;
flat in int spriteTile;
out vec4 fragColor;

void main() {
    vec4 base = vec4(1.0);
    if (spriteTile != 0) {
        // Match the SVG atlas inset used by the GUI texture path.
        vec2 tileUV = (1.0 + spriteUV * 254.0) / 256.0;
        base = texture(Sampler0, vec2((float(spriteTile) + tileUV.x) / 5.0, tileUV.y));
    }
    fragColor = base * spriteTint * ColorModulator;
    if (fragColor.a < 0.001) discard;
}
