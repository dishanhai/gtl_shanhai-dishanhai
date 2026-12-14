#define WORLD_SKY
uniform sampler2D uClouds;
uniform vec2 uResolution;
uniform vec3 uMotion;
uniform float uDensity, uSeed;
uniform int uDetail;

vec3 random3(vec2 p) {
    vec3 v = fract(p.xyx * vec3(.1031,.1030,.0973));
    v += dot(v, v.yxz + 33.33);
    return fract((v.xxy + v.yzz) * v.zyx);
}
vec3 stars(vec2 p, float size, float retain, float intensity) {
    vec2 tile = floor(p / size);
    vec3 r = random3(tile + vec2(mod(uSeed, 256.), floor(uSeed / 256.)));
    if (r.z < 1. - retain) return vec3(0.);
    vec2 a = (fract(p / size) - .16 - r.xy * .68) * size;
    float d = dot(a,a);
    float v = (r.z - (1. - retain)) / retain;
    float radius = .36 + intensity * v * v * .78;
    float core = exp(-d / (radius * radius));
    float halo = exp(-.16 * d) * .13 * v;
    vec3 tint = mix(vec3(.64,.80,1.), vec3(1.,.85,.66), r.y * r.y);
    return tint * intensity * (.18 + .70 * v) * (core + halo);
}
vec3 worldSky(vec2 uv) {
    vec2 ray = uv - .5;
    vec3 sky = mix(vec3(.022,.036,.074), vec3(.048,.077,.123), clamp(1. - dot(ray,ray)*1.8, 0., 1.));
    if (uDetail > 0) {
        vec2 shift = uMotion.xy * vec2(1.,-1.) + .12 * vec2(sin(uMotion.z), cos(uMotion.z));
        vec3 nebula = texture(uClouds, .5 + ray * .978 + shift * .009).rgb * uDensity;
        vec2 point = uv * uResolution + shift * 4.;
        sky += nebula;
        sky += stars(point, 16., .32, .76);
        sky += stars(point + shift*6., 46., .25, 1.29);
        if (uDetail >= 2) sky += stars(point * 1.37, 12., .29, .44);
    }
    sky *= .78 + .22 * smoothstep(.0,.60,uv.x);
    return sky;
}
