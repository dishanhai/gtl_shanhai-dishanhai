#version 150

uniform sampler2D BlackLayer;
uniform sampler2D WhiteLayer;
uniform vec2 LayerMask;
uniform float Opacity;
in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 black = LayerMask.x > .5 ? texture(BlackLayer, texCoord) : vec4(0.0);
    vec4 white = LayerMask.y > .5 ? texture(WhiteLayer, texCoord) : vec4(0.0);
    fragColor = (white + black * (1.0 - white.a)) * Opacity;
}
