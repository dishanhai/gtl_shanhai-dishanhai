vec3 chaosLinear(vec3 c) {
    return mix(c / 12.92, pow((c + .055) / 1.055, vec3(2.4)), step(vec3(.04045), c));
}

vec3 chaosDisplay(vec3 c) {
    c = max(c, vec3(0.0));
    return mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - .055, step(vec3(.0031308), c));
}

// Direct RGBA8 emissive blending uses the same fixed exposure in a black reference pixel.
vec3 chaosEmission(vec3 light, int linearTarget) {
    return linearTarget != 0 ? light : chaosDisplay(1.0 - exp(-max(light, vec3(0.0))));
}
