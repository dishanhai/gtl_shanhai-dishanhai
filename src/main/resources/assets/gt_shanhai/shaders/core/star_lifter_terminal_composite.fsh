#version 150

#moj_import <gt_shanhai:stellar_radiance.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Bloom;
uniform vec4 ColorModulator;
uniform vec2 ActiveUV;
uniform vec3 HdrOptions; // manual/adapted exposure, glow gain, last bloom level

in vec2 texCoord0;
in vec4 vertexColor;

out vec4 fragColor;

void main() {
    // Additive effects may contribute RGB to pixels with zero coverage.
    vec2 sourceSize = vec2(textureSize(Sampler0, 0));
    vec2 halfTexel = .5 / sourceSize;
    vec2 uv = clamp(texCoord0, halfTexel, ActiveUV - halfTexel);
    vec4 scene = texture(Sampler0, uv);
    if (HdrOptions.x > 0.0) {
        vec3 radiance = scene.rgb * HdrOptions.x;
        if (HdrOptions.y > 0.0) {
            // Maintain the visible diffusion radius across GUI scaling and supersampling.
            float bias = log2(max(1.0, max(length(dFdx(texCoord0) * sourceSize),
                    length(dFdy(texCoord0) * sourceSize))));
            vec3 closeGlow = textureLod(Bloom, texCoord0, min(HdrOptions.z, .85 + bias)).rgb;
            vec3 softGlow = textureLod(Bloom, texCoord0, min(HdrOptions.z, 2.50 + bias)).rgb;
            vec3 wideGlow = textureLod(Bloom, texCoord0, min(HdrOptions.z, 4.10 + bias)).rgb;
            radiance += HdrOptions.y * (.23 * closeGlow + .49 * softGlow + .28 * wideGlow);
        }
        vec3 display = stellarEncode(stellarToneMap(radiance));
        float dither = stellarDither(gl_FragCoord.xy) * smoothstep(0.0, .015, dot(display, STELLAR_LUMA)) / 255.0;
        scene.rgb = clamp(display + dither, 0.0, 1.0);
    }
    fragColor = scene * vertexColor * ColorModulator;
}
