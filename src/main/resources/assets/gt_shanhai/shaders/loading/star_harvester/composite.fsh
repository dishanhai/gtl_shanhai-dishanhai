#version 150
in vec2 uv;
out vec4 color;
uniform sampler2D uScene;
uniform sampler2D uDepth;
uniform sampler2D uVolume;
uniform sampler2D uBloom;
uniform vec4 uPost; // Exposure, bloom gain, opacity, UI dimming.
uniform ivec4 uFeatures; // Volume, bloom pyramid max mip + 1, edge quality, sampled silhouettes.

vec3 volumeAt(float depth) {
    vec2 size = vec2(textureSize(uVolume, 0));
    vec2 p = uv * size - .5;
    ivec2 cell = ivec2(floor(p));
    vec2 f = fract(p);
    ivec2 limit = ivec2(size) - 1;
    vec4 a = texelFetch(uVolume, clamp(cell, ivec2(0), limit), 0);
    vec4 b = texelFetch(uVolume, clamp(cell + ivec2(1,0), ivec2(0), limit), 0);
    vec4 c = texelFetch(uVolume, clamp(cell + ivec2(0,1), ivec2(0), limit), 0);
    vec4 d = texelFetch(uVolume, clamp(cell + ivec2(1), ivec2(0), limit), 0);
    vec4 weights = vec4((1.0-f.x)*(1.0-f.y), f.x*(1.0-f.y), (1.0-f.x)*f.y, f.x*f.y);
    weights *= exp(-210.0 * abs(vec4(a.a,b.a,c.a,d.a) - depth));
    return (a.rgb*weights.x + b.rgb*weights.y + c.rgb*weights.z + d.rgb*weights.w) /
           max(.16, dot(weights, vec4(1)));
}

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
    float depth = texture(uDepth, uv).r;
    vec3 light = sceneAt(depth);
    if (uFeatures.x != 0) light += volumeAt(depth);
    light *= uPost.x;
    if (uFeatures.y > 0) {
        float m = float(uFeatures.y - 1);
        vec3 bloom = .72 * textureLod(uBloom, uv, min(2.2, m)).rgb +
                     .28 * textureLod(uBloom, uv, min(4.2, m)).rgb;
        light += min(vec3(.29), bloom) * uPost.y;
    }
    light *= 1.0 - .35 * uPost.w;
    // Luminance-preserving shoulder keeps convection and emissive metal colors visible in HDR.
    float luminance = dot(light, vec3(.2126,.7152,.0722));
    vec3 mapped = uFeatures.z > 0 ? light / (1.0 + 1.05 * luminance) : min(vec3(1), light);
    mapped /= max(1.0, max(mapped.r, max(mapped.g, mapped.b)));
    color = vec4(pow(max(vec3(0), mapped), vec3(1.0/2.2)), uPost.z);
}
