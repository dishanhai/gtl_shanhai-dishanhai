// Four tetrahedral corners of the 3D simplex lattice. Analytic gradients drive the curl field.
vec3 stellarHash(vec3 p) {
    p = fract(p * vec3(.1031, .11369, .13787));
    p += dot(p, p.yxz + 19.19);
    return fract((p.xxy + p.yzz) * p.zyx);
}

vec4 stellarCorner(vec3 lattice, vec3 r) {
    vec3 g = stellarHash(lattice) * 2.0 - 1.0;
    float w = max(.6 - dot(r, r), 0.0);
    float w2 = w * w, w3 = w * w2, w4 = w2 * w2;
    float height = dot(g, r);
    return vec4(w4 * height, w4 * g - 8.0 * w3 * height * r);
}

vec4 stellarSimplex(vec3 p) {
    vec3 lattice = floor(p + dot(p, vec3(1.0 / 3.0)));
    vec3 r = p - lattice + dot(lattice, vec3(1.0 / 6.0));
    vec3 order = step(vec3(0), r - r.yzx);
    vec3 first = order * (1.0 - order.zxy);
    vec3 second = 1.0 - (1.0 - order) * order.zxy;
    return 39.0 * (stellarCorner(lattice, r)
            + stellarCorner(lattice + first, r - first + 1.0 / 6.0)
            + stellarCorner(lattice + second, r - second + 1.0 / 3.0)
            + stellarCorner(lattice + 1.0, r - .5));
}

float stellarNoise(vec3 p) {
    return stellarSimplex(p).x;
}

#ifndef STELLAR_VERTEX
float stellarFootprint(vec3 p) {
    return max(length(dFdx(p)), length(dFdy(p)));
}

float stellarBand(float footprint) {
    return 1.0 - smoothstep(.30, .88, footprint);
}

float stellarFbm(vec3 p, vec3 evolution, float pixel) {
    float field = stellarNoise(p) * stellarBand(pixel);
    float medium = stellarBand(pixel * 2.13);
    if (medium > .001) field += .45 * medium * stellarNoise(p * 2.13 + evolution);
    float fine = stellarBand(pixel * 4.61);
    if (fine > .001) field += .19 * fine * stellarNoise(p * 4.61 - evolution * 1.64);
    return field;
}

// Animated sites and their next closest neighbor. The rounded cells carry hot upflows.
vec2 stellarCells(vec3 p, vec3 clock) {
    vec3 cell = floor(p);
    vec3 offset = fract(p);
    float first = 4.0, second = 4.0;
    for (int z = -1; z <= 1; ++z) {
        for (int y = -1; y <= 1; ++y) {
            for (int x = -1; x <= 1; ++x) {
                vec3 nearCell = vec3(x, y, z);
                vec3 seed = stellarHash(cell + nearCell);
                vec3 site = .5 + (seed - .5) * (.56 + .24 * dot(seed - .5, clock)) + .17 * seed.yzx * clock;
                vec3 delta = nearCell + site - offset;
                float distance = dot(delta, delta);
                second = min(second, max(first, distance));
                first = min(first, distance);
            }
        }
    }
    return sqrt(vec2(first, second));
}
#endif

float stellarShape(vec3 n, float phase, float amplitude) {
    return amplitude * (.64 * stellarNoise(n * 4.0 + vec3(sin(phase), 0, cos(phase)))
            + .36 * sin(9.0 * n.y + 4.0 * n.z + 2.0 * phase));
}
