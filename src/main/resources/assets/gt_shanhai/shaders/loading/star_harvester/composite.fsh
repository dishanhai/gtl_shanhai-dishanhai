#version 150
#moj_import <gt_shanhai:stellar_radiance.glsl>

in vec2 uv;
out vec4 color;
uniform sampler2D uScene;
uniform sampler2D uDepth;
uniform sampler2D uBloom;
uniform vec4 uPost; // Exposure, bloom gain, opacity, UI dimming.
uniform ivec4 uFeatures; // Reserved, bloom pyramid max mip + 1, edge quality, sampled silhouettes.

vec3 sceneAt(float depth) {
    vec3 center = texture(uScene, uv).rgb;
    if (uFeatures.z == 0 || uFeatures.w != 0) return center;
    vec2 gradient = vec2(dFdx(depth), dFdy(depth));
    float edge = max(abs(gradient.x), abs(gradient.y));
    if (edge < .0018) return center;
    vec2 pixel = 1.0 / vec2(textureSize(uScene, 0));
    // A narrow edge-only filter. Texture and mechanical detail away from a depth discontinuity stay sharp.
    vec2 direction = gradient / edge * pixel;
    vec3 a = texture(uScene, uv - direction).rgb;
    vec3 b = texture(uScene, uv + direction).rgb;
    float coverage = smoothstep(.0018, .0035, edge);
    return mix(center, .5 * (a + b), coverage * (uFeatures.z > 2 ? .47 : .37));
}

void main() {
    vec3 light = sceneAt(texture(uDepth, uv).r) * uPost.x;
    if (uFeatures.y > 0) {
        float top = float(uFeatures.y - 1);
        vec3 closeGlow = textureLod(uBloom, uv, min(.85, top)).rgb;
        vec3 softGlow = textureLod(uBloom, uv, min(2.50, top)).rgb;
        vec3 wideGlow = textureLod(uBloom, uv, min(4.10, top)).rgb;
        light += (.23 * closeGlow + .49 * softGlow + .28 * wideGlow) * (.42 * uPost.y);
    }
    // The world shaders write linear radiance even with optional post effects off.
    vec3 display = stellarEncode(stellarToneMap(light * (1. - .35 * uPost.w)));
    color = vec4(display, uPost.z);
}
