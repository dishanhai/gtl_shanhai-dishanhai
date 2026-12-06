#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

in vec4 starColor;
flat in vec2 screenCenter;
flat in float projectedSize;
uniform int LinearTarget;
uniform mat4 ClipToLocal;
uniform vec2 Viewport;
uniform float PocketRadius;
out vec4 fragColor;

void main() {
    if (PocketRadius > 0.0) {
        vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
        vec3 p = pocketUnproject(ClipToLocal, ndc, gl_FragCoord.z * 2.0 - 1.0);
        if (dot(p, p) > PocketRadius * PocketRadius) discard;
    }
    vec2 d = abs(gl_FragCoord.xy - screenCenter);
    float radius = min(7.0, .5 * projectedSize);
    vec2 tent = max(vec2(0.0), 1.0 - d);
    float unresolved = tent.x * tent.y * min(1.0, radius * radius);
    float r2 = dot(d, d) / max(1.0, radius * radius);
    float disc = exp(-3.7 * r2) * (1.0 - smoothstep(.32, 1.2, r2));
    float flux = starColor.a * mix(unresolved, disc, smoothstep(.8, 1.8, radius));
    fragColor = vec4(chaosEmission(starColor.rgb * flux, LinearTarget), 1.0);
}
