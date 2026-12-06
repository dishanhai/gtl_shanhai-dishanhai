// All distances are measured from the near-plane sample along a unit ray.
vec3 pocketUnproject(mat4 inverseClip, vec2 ndc, float clipDepth) {
    vec4 p = inverseClip * vec4(ndc, clipDepth, 1.0);
    return p.xyz / p.w;
}

vec2 pocketSurfaces(vec3 start, vec3 ray, float radius, out float chord) {
    float along = dot(start, ray);
    vec3 perpendicular = cross(start, ray);
    chord = 1.0 - dot(perpendicular, perpendicular) / (radius * radius);
    float halfSpan = radius * sqrt(max(chord, 0.0));
    return vec2(-along - halfSpan, -along + halfSpan);
}

float pocketDepth(mat4 clip, vec3 point) {
    vec4 p = clip * vec4(point, 1.0);
    return clamp(.5 + .5 * p.z / p.w, 0.0, 1.0);
}

vec2 pocketCopyUv(vec2 pixel, vec4 rect, vec2 used, ivec2 size) {
    vec2 inset = .5 / vec2(size);
    return clamp((pixel - rect.xy) * used / rect.zw, inset, used - inset);
}
