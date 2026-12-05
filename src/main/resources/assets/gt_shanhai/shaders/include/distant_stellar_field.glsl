// Four distant photospheres, evaluated in height units to preserve their proportions on resize.
vec3 distantStellarField(vec2 uv, float aspect, vec2 parallax, float pixel, float detail) {
    bool left = uv.x < .5;
    bool upper = uv.y < .5;
    vec3 star = upper ? (left ? vec3(.18, .26, .039) : vec3(.87, .24, .022))
                      : (left ? vec3(.21, .74, .026) : vec3(.90, .76, .031));
    float radius = star.z * min(1.0, aspect * 1.35);
    vec2 surface = ((uv - star.xy) * vec2(aspect, 1.0) - parallax) / radius;
    float distanceSquared = dot(surface, surface);
    if (distanceSquared >= 4.0) return vec3(0.0);

    vec3 tint = upper ? (left ? vec3(.49, .72, 1.0) : vec3(1.0, .88, .72))
                      : (left ? vec3(1.0, .66, .34) : vec3(1.0, .43, .32));
    float distance = sqrt(distanceSquared);
    float aa = max(pixel / radius, .008);
    float disc = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, distance);
    float rim = exp2(-abs(distance - 1.0) * 23.0);
    float corona = exp2(-max(0.0, distance - 1.0) * 5.8) * (1.0 - smoothstep(1.55, 2.0, distance));
    vec3 light = tint * (.125 * corona + .095 * rim);
    if (disc > 0.0) {
        float limb = sqrt(max(0.0, 1.0 - distanceSquared));
        vec3 normal = vec3(surface, limb);
        float granules = detail > 0.0 ? noise(normal * 13.0 + star.xyz * 37.0) : .5;
        vec3 surfaceInk = mix(tint * .38, mix(tint, vec3(1.0), .25) * .79, .23 + .72 * granules);
        light = mix(light, surfaceInk * (.50 + .50 * limb), disc);
    }
    return light;
}
