const vec3 STELLAR_LUMA = vec3(.2126, .7152, .0722);

vec3 stellarDecode(vec3 display) {
    vec3 c = max(display, vec3(0));
    return mix(c / 12.92, pow((c + .055) / 1.055, vec3(2.4)), step(vec3(.04045), c));
}

vec3 stellarEncode(vec3 linear) {
    vec3 c = max(linear, vec3(0));
    return mix(12.92 * c, 1.055 * pow(c, vec3(1.0 / 2.4)) - .055, step(vec3(.0031308), c));
}

vec3 stellarToneMap(vec3 radiance) {
    vec3 c = max(radiance, vec3(0));
    float y = dot(c, STELLAR_LUMA);
    float peak = max(c.r, max(c.g, c.b));
    // One multiplier for all channels. The peak shoulder leaves room for blue and deep red.
    float scale = min((1.0 - exp(-1.19 * y)) / max(.00001, y), 1.0 / (.52 + peak));
    return c * scale;
}

float stellarDither(vec2 pixel) {
    return fract(52.9829189 * fract(dot(pixel, vec2(.06711056, .00583715)))) - .5;
}

vec3 stellarBlackbody(sampler2D lut, float kelvin, out float logY) {
    float sampleIndex = clamp(log2(kelvin / 1500.0) / log2(80.0), 0.0, 1.0);
    vec4 cie = texture(lut, vec2((.5 + 255.0 * sampleIndex) / 256.0, .5));
    logY = cie.a;
    return max(vec3(0), mat3(3.2404542, -.9692660, .0556434,
            -1.5371385, 1.8760108, -.2040259, -.4985314, .0415560, 1.0572252) * cie.rgb);
}
