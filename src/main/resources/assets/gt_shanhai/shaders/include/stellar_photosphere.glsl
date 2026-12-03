float hash(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787));
    p += dot(p, p.yxz + 19.19);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(hash(i), hash(i + vec3(1,0,0)), f.x),
            mix(hash(i + vec3(0,1,0)), hash(i + vec3(1,1,0)), f.x), f.y),
        mix(mix(hash(i + vec3(0,0,1)), hash(i + vec3(1,0,1)), f.x),
            mix(hash(i + vec3(0,1,1)), hash(i + vec3(1,1,1)), f.x), f.y),
        f.z);
}

float stellarConvection(vec3 normal, float phase, vec3 drift, float confinement, float detail, float analyticFootprint) {
    float spin = phase + .28 * normal.y;
    vec3 field = normal;
    field.xz = mat2(cos(spin), -sin(spin), sin(spin), cos(spin)) * field.xz;
    float currents = noise(field * 7.0 + .65 * drift);
    float roll = sin(field.y * 6.0 + 2.0 * phase) + cos(field.z * 5.0 - 3.0 * phase);
    vec3 warped = field * 22.0 + currents * 2.6 + drift * .83 + vec3(roll * .42, roll * -.23, 0.0);
    float filamentFootprint = analyticFootprint > 0.0 ? analyticFootprint * 22.0
        : max(length(dFdx(warped)), length(dFdy(warped)));
    float filamentWeight = 1.0 - smoothstep(.5, 1.25, filamentFootprint);
    float filaments = filamentWeight > 0.0
        ? mix(.67, 1.0 - abs(2.0 * noise(warped) - 1.0), filamentWeight) : .67;
    vec3 grain = field * 63.0 + filaments * 1.6 - drift * 1.17;
    float footprint = analyticFootprint > 0.0 ? analyticFootprint * 63.0
        : max(length(dFdx(grain)), length(dFdy(grain)));
    float grainWeight = (1.0 - smoothstep(.5, 1.25, footprint)) * detail;
    float granules = grainWeight > 0.0 ? mix(.5, noise(grain), grainWeight) : .5;
    float spots = smoothstep(.58, .84, currents) * (.5 + .5 * sin(5.0 * phase + field.x * 9.0));
    float deepCurrent = .5 + .5 * sin(9.0 * field.y + 4.0 * currents - 2.0 * phase);
    return .48 * filaments + .25 * granules + .20 * currents + .095 * spots
        + .12 * deepCurrent * smoothstep(.11, .82, confinement);
}

float stellarConvection(vec3 normal, float phase, vec3 drift, float confinement, float detail) {
    return stellarConvection(normal, phase, drift, confinement, detail, 0.0);
}
