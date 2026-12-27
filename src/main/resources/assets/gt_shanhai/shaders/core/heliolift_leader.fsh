#version 150

// Coordinates are relative to the projected target. Route holds the bend, end X and radius.
uniform vec4 Route;
uniform vec2 Marker; // back-facing, fault
flat in vec4 ink;
in vec2 point;
out vec4 fragColor;

// Distance from the stroke and progress along it. A collapsed segment is a point.
vec2 segment(vec2 p, vec2 axis) {
    float len2 = dot(axis, axis);
    float t = clamp(dot(p, axis) / max(len2, 0.00001), 0.0, 1.0);
    return vec2(length(p - t * axis), t * sqrt(len2));
}

float coverage(float d, float aa) {
    return 1.0 - smoothstep(-aa, aa, d);
}

void main() {
    vec2 pixel = fwidth(point);
    float px = max(0.001, max(pixel.x, pixel.y));
    float aa = 0.6 * px;
    float radius = Route.w;
    float stroke = max(px, radius * 0.095);
    vec2 bend = Route.xy;
    vec2 tail = vec2(Route.z - bend.x, 0.0);
    vec2 first = segment(point, bend);
    vec2 last = segment(point - bend, tail);
    float lineDist = min(first.x, last.x);
    float along = first.x <= last.x ? first.y : length(bend) + last.y;
    float rho = length(point);
    float ringDist = abs(rho - radius) - max(0.5 * px, radius * 0.06875);
    float lead = any(notEqual(Route.xyz, vec3(0.0))) ? 1.0 : 0.0;
    float line = lead * coverage(lineDist - 0.5 * stroke, aa);
    float ring = coverage(ringDist, aa);
    if (Marker.x > 0.5) {
        // Keep the dash phase through the elbow. Mirror a quadrant for a seamless broken ring.
        float unit = max(px, 0.25 * radius);
        float dash = abs(mod(along + 0.55 * unit, 3.1 * unit) - 1.55 * unit) - unit;
        line *= coverage(dash, aa);
        float angle = atan(abs(point.y) / max(abs(point.x), 0.00001));
        ring *= coverage(-cos(angle * 12.0) * radius / 12.0, aa);
    }
    float mark = Marker.y > 0.5
        ? segment(abs(point), vec2(0.35 * radius)).x - max(0.5 * px, 0.095 * radius)
        : rho - 0.375 * radius;
    float disc = coverage(rho - 1.025 * radius, aa);
    float accent = max(max(ring, coverage(mark, aa)), line * (1.0 - disc));
    float shadow = lead * coverage(lineDist - 1.7 * stroke, aa);
    float alpha = max(accent, max(shadow, disc));
    vec3 backing = vec3(21.0, 15.0, 10.0) / 255.0;
    float amount = clamp(accent / max(alpha, 0.00001), 0.0, 1.0);
    fragColor = vec4(mix(backing, ink.rgb, amount), alpha * ink.a);
}
