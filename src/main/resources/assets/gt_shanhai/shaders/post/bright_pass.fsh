#version 150

uniform sampler2D uLight;
uniform sampler2D uMeterLight;
uniform float uExposure;
uniform int uMeter;
uniform ivec2 uOutputSize;
out vec4 outBright;

vec4 brightSample(ivec2 at) {
    vec3 raw = max(vec3(0.0), texelFetch(uLight, at, 0).rgb);
    vec3 exposed = raw * uExposure;
    float brightness = max(exposed.r, max(exposed.g, exposed.b));
    const float threshold = 1.0;
    const float knee = .55;
    float soft = clamp(brightness - threshold + knee, 0.0, 2.0 * knee);
    soft = soft * soft / (4.0 * knee);
    float logLuminance = 1.0;
    if (uMeter != 0) {
        vec3 meter = max(vec3(0.0), texelFetch(uMeterLight, at, 0).rgb);
        logLuminance = log2(max(.055, dot(meter, vec3(.2126, .7152, .0722))));
    }
    return vec4(exposed * (max(brightness - threshold, soft) / max(brightness, .00001)), logLuminance);
}

void main() {
    ivec2 pixel = ivec2(gl_FragCoord.xy);
    ivec2 inputSize = textureSize(uLight, 0);
    ivec2 limit = inputSize - ivec2(1);
    if (any(notEqual(uOutputSize, (inputSize + 1) / 2))) {
        // Integrate the true pixel area, with thresholding before averaging.
        // Both axes have at most four contributing texels in the stable grid.
        vec2 footprint = vec2(inputSize) / vec2(uOutputSize);
        vec2 lo = vec2(pixel) * footprint;
        vec2 hi = vec2(pixel + 1) * footprint;
        ivec2 begin = ivec2(floor(lo));
        ivec2 end = min(ivec2(ceil(hi)), inputSize);
        vec4 area = vec4(0.0);
        for (int y = begin.y; y < end.y; ++y) {
            float wy = min(hi.y, float(y + 1)) - max(lo.y, float(y));
            for (int x = begin.x; x < end.x; ++x) {
                float wx = min(hi.x, float(x + 1)) - max(lo.x, float(x));
                area += (wx * wy) * brightSample(ivec2(x, y));
            }
        }
        outBright = area / (footprint.x * footprint.y);
        return;
    }
    ivec2 base = 2 * pixel;
    // Threshold the input pixels before averaging. A bright subpixel then
    // contributes to the pyramid without turning neighboring dim pixels into bloom.
    vec4 sum = brightSample(min(base, limit))
             + brightSample(min(base + ivec2(1, 0), limit))
             + brightSample(min(base + ivec2(0, 1), limit))
             + brightSample(min(base + ivec2(1, 1), limit));
    outBright = .25 * sum;
}
