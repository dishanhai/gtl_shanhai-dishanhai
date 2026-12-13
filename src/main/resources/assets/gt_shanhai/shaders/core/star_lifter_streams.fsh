#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:stellar_radiance.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>

in vec4 vertexColor;
in float vertexDistance;
in vec3 ribbon;
flat in int ribbonFamily;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform float StellarLinear;

out vec4 fragColor;

void main() {
    float edge = abs(ribbon.x);
    float pixel = max(.001, fwidth(ribbon.x));
    float coverage = clamp((1.0 - edge) / pixel + .5, 0.0, 1.0) * min(1.0, 2.0 / pixel);
    float alpha = vertexColor.a * ColorModulator.a * coverage * linear_fog_fade(vertexDistance, FogStart, FogEnd);
    vec3 color = vertexColor.rgb * ColorModulator.rgb;
    if (ribbonFamily == 1) {
        float packet = sersPacket(ribbon.z);
        float coreWidth = .18 + .13 * packet;
        float shoulder = min(.43, .10 + .50 * pixel);
        float core = 1.0 - smoothstep(coreWidth - shoulder, coreWidth + shoulder, edge);
        vec3 sheath = mix(vec3(.065, .26, .43), vec3(.14, .63, .94), packet);
        vec3 filament = mix(color, vec3(1.0, .96, .81), packet);
        color = mix(sheath, filament, core);
        float glow = (1.0 - smoothstep(.18, 1.0, edge)) * (.37 + .32 * packet);
        alpha *= mix(glow, .86 + .14 * packet, core) * (.47 + .53 * smoothstep(.0, .09, ribbon.y));
    } else if (ribbonFamily == 2) {
        float t = ribbon.y;
        float head = 1.0 - smoothstep(.055, .21, t);
        float core = 1.0 - smoothstep(.05, .36 + .18 * head + min(.26, pixel), edge);
        float glow = (1.0 - edge) * (.29 + .22 * head);
        alpha *= smoothstep(.0, .045, t) * (1.0 - t) * mix(glow, 1.0, core);
        color = mix(color, vec3(1.0, 1.0, .89), (.25 + .75 * head) * core);
    } else if (ribbonFamily == 4) {
        alpha *= 1.0 - smoothstep(.18, 1.0, edge);
    } else if (ribbonFamily == 7) {
        vec2 offset = vec2(ribbon.x, 2.0 * ribbon.y - 1.0);
        alpha *= 1.0 - smoothstep(.03, 1.0, dot(offset, offset));
        color = mix(color, vec3(1.0), 1.0 - edge);
    } else if (ribbonFamily == 12) {
        float packet = sersPacket(ribbon.z);
        alpha *= (.21 + .79 * packet) * (1.0 - .53 * edge);
        color = mix(color, vec3(.80, 1.0, 1.0), .58 * packet);
    } else if (ribbonFamily == 13) {
        float tick = 1.0 - smoothstep(.025, .080, abs(fract(24.0 * ribbon.y + .5) - .5));
        float line = 1.0 - smoothstep(.10, .28 + min(.3, pixel), edge);
        alpha *= mix((1.0 - edge) * .33, 1.0, max(line, tick));
        color = mix(color, vec3(.57, .99, 1.0), tick);
    } else {
        alpha *= 1.0 - edge;
    }
    if (StellarLinear > .5) color = stellarDecode(color) * 1.45;
    fragColor = vec4(color * alpha, alpha);
}
