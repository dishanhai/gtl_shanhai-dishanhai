#version 150

uniform sampler2D Sampler0;
in vec2 point;
flat in vec2 extent;
flat in ivec4 data;
out vec4 fragColor;

// Signed steps from the foremost block on a ray. Never sample a different view across an atlas edge.
float stepAt(ivec2 tile, ivec2 p, int side, float z) {
    if (any(lessThan(p, ivec2(0))) || any(greaterThanEqual(p, ivec2(side)))) return -3.;
    vec4 neighbor = texelFetch(Sampler0, tile + p, 0);
    return neighbor.a == 0. ? -3. : neighbor.g - z;
}

vec3 surface(ivec2 tile, ivec2 p, int side, vec4 cell, bool high) {
    vec4 slope = vec4(stepAt(tile, p + ivec2(-1,0), side, cell.g),
                      stepAt(tile, p + ivec2( 1,0), side, cell.g),
                      stepAt(tile, p + ivec2(0,-1), side, cell.g),
                      stepAt(tile, p + ivec2(0, 1), side, cell.g));
    float ridge = max(max(-slope.x, -slope.y), max(-slope.z, -slope.w));
    float cavity = dot(clamp(slope * .32, 0., 1.), vec4(.18));
    vec4 local = clamp(slope, -2., 2.);
    vec3 n = normalize(vec3(local.x - local.y, local.z - local.w, 2.1));
    vec3 light = normalize(vec3(-.54, -.85, .64));
    float diffuse = max(dot(n, light), 0.);
    float glint = pow(max(dot(n, normalize(light + vec3(0.,0.,1.))), 0.), 13.);
    float depth = clamp(.5 + cell.g / float(data.y), 0., 1.);
    int material = int(cell.b);
    vec3 metal = vec3(.37,.37,.48);
    if (material == 1 || material == 2 || material == 11) metal = vec3(.46,.46,.53);
    if (material == 4 || material == 6 || material == 7) metal = vec3(.64,.20,.17);
    if (material == 9 || material == 10 || material == 12) metal = vec3(.29,.27,.48);
    if (material == 13) metal = vec3(.37,.44,.58);
    if (material == 14) metal = vec3(.57,.34,.24);
    float occlusion = (1. - cavity) * (.60 + .40 * depth);
    vec3 rgb = (metal * (.34 + .64 * diffuse) + vec3(.31,.28,.31) * glint) * occlusion;
    rgb += vec3(.23,.20,.23) * smoothstep(1., 3., ridge);
    rgb += vec3(.016,.011,.014) * min(cell.a, 4.);
    if (high) rgb = vec3(.25 + .21 * diffuse + .10 * smoothstep(1., 3., ridge));
    return min(rgb, vec3(.82));
}

// The atlas stores XY and XZ occupancy, never a screenshot of the observed machine.
void main() {
    int side = textureSize(Sampler0, 0).x / 2;
    int view = data.w & 1;
    bool high = (data.w & 2) != 0;
    int selected = 1 << data.z;
    ivec2 tile = ivec2(view, data.x) * side;
    float span = float(data.y) + 8.;
    vec2 cell = point * span / (extent * 2.) + float(side) * .5;
    vec2 footprint = fwidth(cell);
    // Gather the complete pixel footprint so single lenses survive a reduced GUI scale.
    ivec2 lo = max(ivec2(0), ivec2(floor(cell - footprint * .4999)));
    ivec2 hi = min(ivec2(side - 1), ivec2(floor(cell + footprint * .4999)));
    vec2 first = cell - footprint * .5;
    vec2 last = cell + footprint * .5;
    vec3 metal = vec3(0.);
    float filled = 0.;
    float highlighted = 0.;
    for (int y = lo.y; y <= hi.y; ++y) {
        for (int x = lo.x; x <= hi.x; ++x) {
            ivec2 index = ivec2(x, y);
            vec4 face = texelFetch(Sampler0, tile + index, 0);
            if (face.a == 0.) continue;
            vec2 origin = vec2(index);
            vec2 fraction = clamp((min(last, origin + 1.) - max(first, origin)) / footprint, 0., 1.);
            float weight = fraction.x * fraction.y;
            metal += surface(tile, index, side, face, high) * weight;
            filled += weight;
            if ((int(face.r) & selected) != 0) highlighted += weight;
        }
    }
    vec2 folded = abs(point);
    vec2 rim = extent - folded;
    float pixel = max(fwidth(point.x), .1);
    float brackets = 1. - smoothstep(.15, pixel + .42, min(rim.x, rim.y));
    brackets *= 1. - smoothstep(4., 5., max(rim.x, rim.y));
    float axis = 1. - smoothstep(0., pixel + .13, min(folded.x, folded.y));
    vec2 grid = abs(fract(point * 4. / extent + .5) - .5) * extent * .25;
    float lattice = 1. - smoothstep(0., pixel, min(grid.x, grid.y));
    vec3 base = high ? vec3(.012) : vec3(.055,.052,.090);
    vec3 rgb = base + (high ? .02 : .052) * lattice + .065 * axis + vec3(.58,.47,.42) * brackets;
    rgb = rgb * max(0., 1. - filled) + metal;
    float impact = min(1., highlighted * max(1., 4. * footprint.x * footprint.y));
    vec3 gold = high ? vec3(1.,.96,.56) : vec3(1.,.57,.19) + min(.32, metal.g) * vec3(0.,.53,.70);
    rgb = mix(rgb, gold, impact);
    fragColor = vec4(rgb, high ? 1. : mix(.65, 1., min(1., max(filled, impact))));
}
