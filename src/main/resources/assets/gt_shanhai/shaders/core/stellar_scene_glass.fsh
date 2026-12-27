#version 150

uniform sampler2D Scene;
uniform sampler2D Soft;
uniform sampler2D Dense;
uniform int Mode;
uniform float SceneOpacity;
uniform vec2 Texel;
uniform vec2 OutputSize;
uniform vec2 PanelSize;
uniform float Corner;
uniform vec4 Optics;
uniform vec4 Pointer;
uniform vec3 Tint;
uniform vec3 Spectrum;
uniform vec3 Surface;
in vec2 uv;
out vec4 fragColor;

#define MILLENNIUM_PYRAMID
#moj_import <gt_shanhai:millennium_glass.glsl>

vec3 linearColor(vec3 display) { return pow(max(display, vec3(0)), vec3(2.2)); }
vec3 displayColor(vec3 linear) { return pow(max(linear, vec3(0)), vec3(1.0 / 2.2)); }

void main() {
    if (Mode == 1) {
        // The diagonal taps also downsample. Both retained levels operate on the tone-mapped scene.
        vec2 stepUv = 1.35 * Texel;
        vec3 color = linearColor(texture(Scene, uv).rgb) * 4.0;
        color += linearColor(texture(Scene, uv + stepUv).rgb);
        color += linearColor(texture(Scene, uv - stepUv).rgb);
        color += linearColor(texture(Scene, uv + vec2(stepUv.x, -stepUv.y)).rgb);
        color += linearColor(texture(Scene, uv + vec2(-stepUv.x, stepUv.y)).rgb);
        fragColor = vec4(displayColor(color * .125), 1.0);
        return;
    }

    vec2 screenUv = gl_FragCoord.xy / OutputSize;
    if (Mode == 0) {
        fragColor = vec4(texture(Scene, screenUv).rgb, SceneOpacity);
        return;
    }

    if (Mode == 5) {
        vec2 scale = vec2(length(dFdx(uv) * PanelSize), length(dFdy(uv) * PanelSize));
        vec2 span = max(scale * OutputSize, vec2(1.0));
        fragColor = millenniumGlass(vec2(uv.x, 1.0 - uv.y), PanelSize, Corner, screenUv, 1.0 / span,
                                    (screenUv - Pointer.xy) * span, Pointer.z, Pointer.w, SceneOpacity);
        return;
    }

    vec2 local = uv * 2.0 - 1.0;
    vec2 q = abs(local) * PanelSize * .5 - PanelSize * .5 + Corner;
    float distance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - Corner;
    float aa = max(fwidth(distance) * .65, .12);
    float coverage = SceneOpacity * (1.0 - smoothstep(-aa, aa, distance));
    float rim = 1.0 - smoothstep(.1, 1.25, abs(distance + .6));
    float bevel = 1.0 - smoothstep(0.0, 3.0, abs(distance));
    vec2 fragmentScale = vec2(length(dFdx(uv) * PanelSize), length(dFdy(uv) * PanelSize));
    vec2 pointerDelta = (screenUv - Pointer.xy) * OutputSize * fragmentScale;
    screenUv -= local * bevel * Optics.w / max(fragmentScale * OutputSize, vec2(1.0));
    if (Mode == 6) {
        if (coverage <= 0.0) discard;
        // Sample the sharp cached scene only at visible glass pixels.
        vec2 stepUv = Optics.y / max(fragmentScale * OutputSize, vec2(1.0));
        stepUv.y *= 1.75 / 2.14;
        vec2 opposite = vec2(stepUv.x, -stepUv.y);
        vec3 background = texture(Scene, screenUv).rgb * .36;
        background += .16 * (texture(Scene, screenUv + stepUv).rgb
                           + texture(Scene, screenUv - stepUv).rgb
                           + texture(Scene, screenUv + opposite).rgb
                           + texture(Scene, screenUv - opposite).rgb);
        float brightness = dot(background, vec3(.213, .715, .072));
        // Indigo Heliolift glass. The narrow rim is resolved at the current GUI scale.
        float edge = 1.0 - smoothstep(.06, max(.70, aa * 1.15), abs(distance + .51));
        float glare = smoothstep(.16, .78, brightness);
        float transmission = (1.0 - Optics.x) * (1.0 - .48 * glare) * (1.0 - Pointer.w);
        vec3 face = mix(Tint, mix(background, vec3(brightness), .19), transmission);
        float reflection = Pointer.z * exp(-dot(pointerDelta, pointerDelta) / 340.0);
        face += vec3(.73, .766, 1.) * (.022 * uv.y + edge * Optics.z * (.048 + .067 * uv.y + .049 * reflection));
        face *= 1.0 - Surface.y * (1.0 - uv.y) * bevel;
        fragColor = vec4(face, coverage);
        return;
    }
    if (Mode == 3 || Mode == 4) {
        if (coverage <= 0.0) discard;
        // Sample the sharp cached scene only at visible glass pixels.
        vec2 stepUv = Optics.y / max(fragmentScale * OutputSize, vec2(1.0));
        vec2 opposite = vec2(stepUv.x, -stepUv.y);
        vec3 background = texture(Scene, screenUv).rgb * .36;
        background += .16 * (texture(Scene, screenUv + stepUv).rgb
                           + texture(Scene, screenUv - stepUv).rgb
                           + texture(Scene, screenUv + opposite).rgb
                           + texture(Scene, screenUv - opposite).rgb);
        float brightness = dot(background, vec3(.213, .715, .072));
        if (Mode == 4) {
            // Compress bright structures without removing their shape. Scene color is already LDR.
            float transmission = clamp(1.0 - Optics.x - .14 * Surface.x, 0.0, 1.0);
            vec3 relief = mix(background, vec3(brightness), .20) / (1.0 + 2.35 * brightness);
            vec3 face = Tint * (1.0 - .48 * transmission) + relief * transmission;
            float reflection = Pointer.z * exp(-dot(pointerDelta, pointerDelta) / 1050.0);
            float silver = .014 * uv.y + rim * Optics.z * (.045 + .12 * uv.y + .04 * reflection);
            face *= 1.0 - Surface.y * (1.0 - uv.y) * bevel;
            fragColor = vec4(face + silver, coverage);
            return;
        }
        float glare = smoothstep(.17, .78, brightness);
        float transmission = (1.0 - Optics.x - .14 * Surface.x) * (1.0 - .36 * glare);
        transmission *= 1.0 - .45 * Pointer.w;
        vec3 face = mix(Tint, mix(background, vec3(brightness), .28), transmission);
        float reflection = Pointer.z * exp(-dot(pointerDelta, pointerDelta) / 1050.0);
        float silver = .017 * uv.y + rim * Optics.z * (.05 + .15 * uv.y + .04 * reflection);
        face *= 1.0 - Surface.y * (1.0 - uv.y) * bevel;
        fragColor = vec4(face + silver, coverage);
        return;
    }

    vec3 sharp = linearColor(texture(Scene, screenUv).rgb);
    vec3 luma = vec3(.213, .715, .072);
    vec3 backdrop = sharp;
    float luminance = dot(sharp, luma);
    if (Optics.y > 0.0) {
        vec3 soft = linearColor(texture(Soft, screenUv).rgb);
        luminance = max(dot(soft, luma), .52 * luminance);
        float diffusion = smoothstep(.07, .58, luminance);
        backdrop = mix(sharp, soft, clamp(Optics.y / 6.0 + diffusion * .24, 0.0, 1.0));
        if (Optics.y > 6.0) {
            vec3 dense = linearColor(texture(Dense, screenUv).rgb);
            backdrop = mix(backdrop, dense, clamp((Optics.y - 6.0) * (.10 + .04 * diffusion), 0.0, 1.0));
        }
    }
    float glare = smoothstep(.045, .55, luminance);
    float opacity = clamp(mix(Optics.x - Surface.x * .08, .94, glare), 0.0, .98);
    opacity = mix(opacity, max(.90, opacity), Pointer.w);
    vec3 color = displayColor(mix(backdrop, linearColor(Tint), opacity));
    color *= 1.0 - Surface.y * (1.0 - uv.y) * bevel;
    color += Spectrum * (.014 * uv.y + rim * Optics.z * (.11 + .13 * uv.y));
    float reflected = Pointer.z * exp(-dot(pointerDelta, pointerDelta) / 1050.0);
    color += vec3(.033, .051, .061) * reflected * bevel * (1.0 - glare * .55);
    color += vec3(.12, .20, .24) * max(Surface.x, 0.0);
    fragColor = vec4(color, coverage * mix(Surface.z, 1.0, max(glare, Pointer.w)));
}
