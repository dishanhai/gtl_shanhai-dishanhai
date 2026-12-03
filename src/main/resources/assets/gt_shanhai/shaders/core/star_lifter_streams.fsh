#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:stellar_radiance.glsl>

in vec4 vertexColor;
in float vertexDistance;
in float ribbonEdge;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform float StellarLinear;

out vec4 fragColor;

void main() {
    float pixel = max(.001, fwidth(ribbonEdge));
    float coverage = clamp((1.0 - abs(ribbonEdge)) / pixel + .5, 0.0, 1.0) * min(1.0, 2.0 / pixel);
    float alpha = vertexColor.a * ColorModulator.a * coverage * linear_fog_fade(vertexDistance, FogStart, FogEnd);
    vec3 color = vertexColor.rgb * ColorModulator.rgb;
    if (StellarLinear > .5) color = stellarDecode(color) * 1.45;
    fragColor = vec4(color * alpha, alpha);
}
