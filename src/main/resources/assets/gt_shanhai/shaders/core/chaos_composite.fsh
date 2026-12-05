#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

uniform sampler2D SceneColor;
uniform sampler2D EffectColor;
uniform sampler2D SceneDepth;
uniform sampler2D GlowColor;
uniform vec2 CopyUv;
uniform int Bloom;
in vec2 uv;
out vec4 fragColor;

float opaqueDepth(vec2 coordinate) {
    vec2 pad = .5 / vec2(textureSize(SceneDepth, 0));
    return texture(SceneDepth, clamp(coordinate * CopyUv, pad, CopyUv - pad)).r;
}

vec3 bright(vec2 coordinate, float here) {
    vec3 energy = texture(EffectColor, coordinate).rgb;
    float hi = dot(energy, vec3(.2126,.7152,.0722));
    float accepted = 1.0 - smoothstep(.0001, .00065, opaqueDepth(coordinate) - here);
    return energy * (accepted * smoothstep(.45, .87, hi) * max(0.0, hi - .45) / max(.45, hi));
}

vec3 kernel(float here, vec2 pixel, float radius, float phase) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 12; ++i) {
        // Integrate the whole disk. A narrow source should not project a bright ring.
        float r = radius * sqrt((float(i) + .5) / 12.0);
        float a = phase + float(i) * 2.39996323;
        sum += bright(uv + pixel * r * vec2(cos(a), sin(a)), here);
    }
    return sum / 12.0;
}

void main() {
    if (Bloom >= 2) {
        vec2 pixel = 1.0 / vec2(textureSize(EffectColor, 0));
        float here = opaqueDepth(uv);
        vec3 glow = vec3(0.0);
        if (Bloom == 2) glow = bright(uv, here);
        if (Bloom == 3 || Bloom == 6) glow += .17 * kernel(here, pixel, 2.4, .3);
        if (Bloom == 4 || Bloom == 6) glow += .095 * kernel(here, pixel, 6.5, 1.1);
        if (Bloom == 5 || Bloom == 6) glow += .045 * kernel(here, pixel, 14.0, 2.3);
        fragColor = vec4(glow, 0.0);
        return;
    }
    vec4 base = texture(SceneColor, uv);
    vec4 fx = texture(EffectColor, uv);
    vec3 energy = fx.rgb + (Bloom == 1 ? texelFetch(GlowColor, ivec2(gl_FragCoord.xy), 0).rgb : vec3(0.0));
    if (max(energy.r, max(energy.g, energy.b)) + fx.a < 0.00001) {
        fragColor = base;
        return;
    }
    vec3 world = chaosLinear(base.rgb) * (1.0 - clamp(fx.a, 0.0, 1.0));
    // Fixed exposure. The shoulder compresses the incremental radiance while leaving an
    // unaffected host pixel unchanged and letting intense features retain their colour ratios.
    vec3 headroom = max(vec3(0.0), 1.0 - world);
    vec3 combined = world + headroom * (1.0 - exp(-energy / max(vec3(0.19), headroom)));
    fragColor = vec4(chaosDisplay(clamp(combined, 0.0, 1.0)), base.a);
}
