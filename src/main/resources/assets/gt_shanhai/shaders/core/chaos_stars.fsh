#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

in vec4 starColor;
flat in vec2 screenCenter;
flat in float projectedSize;
uniform int LinearTarget;
out vec4 fragColor;

void main() {
    vec2 d = abs(gl_FragCoord.xy - screenCenter);
    float radius = min(7.0, .5 * projectedSize);
    vec2 tent = max(vec2(0.0), 1.0 - d);
    float unresolved = tent.x * tent.y * min(1.0, radius * radius);
    float r2 = dot(d, d) / max(1.0, radius * radius);
    float disc = exp(-3.7 * r2) * (1.0 - smoothstep(.32, 1.2, r2));
    float flux = starColor.a * mix(unresolved, disc, smoothstep(.8, 1.8, radius));
    fragColor = vec4(chaosEmission(starColor.rgb * flux, LinearTarget), 1.0);
}
