#version 150

flat in ivec4 reading;
in vec2 uv;
out vec4 fragColor;

void main() {
    int count = reading.x;
    int completed = reading.y - 1;
    bool unloaded = reading.z != 0;
    bool contrast = reading.w != 0;

    // Resolve gaps and stripes in framebuffer pixels, including fractional GUI scales.
    vec2 size = 1.0 / max(fwidth(uv), vec2(1e-6));
    vec2 p = uv * size;
    float unit = size.y / 5.5;
    float endWidth = max(1.0, 1.9 * unit);
    int sequence;
    if (p.x < endWidth) sequence = 0;
    else if (p.x >= size.x - endWidth) sequence = 1;
    else {
        float start = endWidth + max(1.0, 1.25 * unit);
        float gap = max(1.0, 0.65 * unit);
        float pitch = (size.x - 2.0 * start + gap) / float(count);
        if (pitch <= 0.0) discard;
        float cell = (p.x - start) / pitch;
        if (cell < 0.0 || cell >= float(count) || fract(cell) * pitch >= pitch - gap) discard;
        // Both lenses were tested before any air cell, even the one by the sink.
        sequence = 2 + int(cell);
        if (sequence != completed && abs(p.y - size.y * 0.5) > 1.1 * unit) discard;
    }

    vec3 color;
    if (sequence < completed) {
        color = contrast ? vec3(255, 219, 148) : vec3(255, 204, 132);
    } else if (sequence == completed) {
        if (unloaded) color = contrast ? vec3(245, 221, 255) : vec3(207, 185, 255);
        else color = contrast ? vec3(255, 182, 165) : vec3(255, 163, 124);
    } else {
        float stripe = fract(dot(p, vec2(0.743, 0.669)) / max(3.0, 1.1 * unit));
        vec3 dark = contrast ? vec3(33, 31, 29) : vec3(49, 46, 42);
        vec3 light = contrast ? vec3(163, 152, 140) : vec3(113, 105, 97);
        color = stripe < 0.427 ? light : dark;
    }
    fragColor = vec4(color / 255.0, 1.0);
}
