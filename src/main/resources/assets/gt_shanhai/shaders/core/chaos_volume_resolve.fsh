#version 150

#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D VolumeColor;
uniform int HasSceneDepth;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec2 Viewport;
uniform vec4 VolumeGrid;
uniform vec2 GridSize;
uniform float Radius;
out vec4 fragColor;

vec3 unproject(vec2 pixel, float depth) {
    vec2 ndc = pixel * (2.0 / Viewport) - 1.0;
    vec4 p = ClipToLocal * vec4(ndc, 2.0 * depth - 1.0, 1.0);
    return p.xyz / p.w;
}

float sceneDepth(vec2 pixel) {
    vec2 inset = .5 / vec2(textureSize(SceneDepth, 0));
    return texture(SceneDepth, clamp((pixel - CopyRect.xy) * CopyUv / CopyRect.zw,
            inset, CopyUv - inset)).r;
}

void main() {
    vec2 pixel = gl_FragCoord.xy;
    vec3 start = unproject(pixel, 0.0);
    vec3 ray = normalize(unproject(pixel, .75) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, Radius, chord);
    if (chord <= 0.0) discard;
    float entry = max(0.0, surfaces.x), exit = surfaces.y;
    float opaque = HasSceneDepth != 0 ? sceneDepth(pixel) : 1.0;
    float cutoff = opaque < 1.0 ? min(exit, dot(unproject(pixel, opaque) - start, ray)) : exit;
    if (cutoff <= entry) discard;
    vec4 clip = LocalToClip * vec4(start + ray * (HasSceneDepth != 0 ? entry : exit), 1.0);
    gl_FragDepth = clamp(.5 + .5 * clip.z / clip.w, 0.0, 1.0);

    vec2 grid = (pixel - VolumeGrid.xy) / VolumeGrid.zw - .5;
    vec2 base = floor(grid);
    vec2 f = fract(grid);
    vec4 total = vec4(0.0);
    float weight = 0.0;
    for (int i = 0; i < 4; ++i) {
        vec2 corner = vec2(float(i & 1), float(i >> 1));
        vec2 at = clamp(base + corner, vec2(0), GridSize - 1.0);
        vec2 bilinear = mix(1.0 - f, f, corner);
        float w = bilinear.x * bilinear.y;
        if (HasSceneDepth != 0) {
            vec2 p = VolumeGrid.xy + (at + .5) * VolumeGrid.zw;
            float z = sceneDepth(p);
            float neighbor = z < 1.0 ? min(exit, dot(unproject(p, z) - start, ray)) : exit;
            w *= 1.0 - smoothstep(.15, .95, abs(neighbor - cutoff));
        }
        total += w * texelFetch(VolumeColor, ivec2(at), 0);
        weight += w;
    }
    fragColor = total / max(.18, weight);
}
