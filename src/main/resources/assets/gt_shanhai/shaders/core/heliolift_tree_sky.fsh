#version 150
// One colour pass in the terminal's existing sky target. The whole cycle is periodic.
uniform vec4 Scene; // phase, engineering view, fraction complete, selected main branch
in vec2 point;
out vec4 fragColor;

const mat2 spin = mat2(.8, -.6, .6, .8);

vec3 hash23(vec2 v) {
    vec3 q = fract(v.xyx * vec3(.1031, .1030, .0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xxy + q.yzz) * q.zyx);
}

float grain(vec2 p) {
    vec2 f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    vec2 v = floor(p);
    vec4 s = fract((v.x + vec4(0.,1.,0.,1.)) * .1031 + (v.y + vec4(0.,0.,1.,1.)) * .0899);
    s *= s + 19.19;
    s = fract(s * (s + 7.23));
    return mix(mix(s.x, s.y, f.x), mix(s.z, s.w, f.x), f.y);
}

// Stretched and rotated layers keep the silhouette of a dust lane as the gas drifts.
float cloud(vec2 p, vec2 drift) {
    float n = .51 * grain(p + drift);
    p = spin * p * 2.19 + 13.;
    n += .27 * grain(p - drift);
    p = spin * p * 2.11 - 5.;
    n += .14 * grain(p + drift.yx);
    return n + .08 * grain(spin * p * 2.29 - drift);
}

vec3 stars(vec2 p, float t, float density, float depth) {
    vec2 uv = p * density + 13.71;
    vec3 seed = hash23(floor(uv));
    vec2 q = fract(uv) - .2 - .6 * seed.xy;
    float r2 = dot(q, q);
    float power = seed.z * seed.z;
    power *= power * power;
    float energy = .93 + .07 * sin(t * 13. + 61. * seed.y);
    float core = exp2(-r2 * mix(2000., 620., power)) + .14 * exp2(-r2 * 86.);
    if (depth > .5 && seed.z > .974) {
        vec2 rays = abs(q);
        core += .32 * exp2(-min(rays.x, rays.y)*111. - max(rays.x, rays.y)*18.);
    }
    return mix(vec3(.51,.72,1.), vec3(1.,.89,.82), seed.x) * core * power * energy;
}

// Broad regions of the seven main branches in chart order, with positive Y down.
// The sky stays fixed when the graph is panned. Only the foreground locates individual nodes.
vec2 branchRegion(int group, bool engineering) {
    if (group == 0) return vec2(-.62, .0);
    if (group <= 2) return vec2(-.32, group == 1 ? -.25 : .25);
    if (group <= 4) return vec2(engineering ? .0 : .32, group == 3 ? -.25 : .25);
    if (group == 5) return vec2(engineering ? .32 : .62, .0);
    return vec2(engineering ? .62 : .0, .0);
}

void main() {
    float t = Scene.x;
    bool engineering = Scene.y > .5;
    float charge = clamp(Scene.z, 0., 1.);
    vec2 p = point;
    vec2 orbit = vec2(cos(t), sin(t));
    vec2 veil = vec2(cos(2.*t + .85), sin(2.*t + .85));
    float r2 = dot(p, p);
    vec2 offset = (p - branchRegion(int(Scene.w), engineering)) * vec2(1.85, 2.25);
    float focus = max(0., 1. - dot(offset, offset));
    focus *= focus;

    vec3 midnight = vec3(.019, .031, .075);
    float transmission = 1.;
    vec3 gas;
    if (!engineering) {
        vec2 q = mat2(.913, .408, -.408, .913) * p;
        float warp = cloud(q * vec2(1.94, 3.47) + 17., .35 * orbit);
        q.y += (warp - .5)*.53 + .093 * sin(q.x * 4.5 + veil.x);
        float billows = cloud(q * vec2(4.6, 8.1) + warp*2.4, .5 * veil);
        float folds = cloud(q * vec2(9.3, 15.4) + billows*2.65, .39 * orbit);
        float v = q.y + .14 * (billows - .5);
        float lane = exp2(-v*v*4.8 - .84*q.x*q.x);
        float density = smoothstep(.22, .7, .75*billows + .25*folds);

        // A foreground dust lane forks towards the upper right. Only the facing edges catch light.
        float split = smoothstep(-.48, .52, q.x + .24*(warp - .5)) * (.21 + .17*billows);
        float spine = v - .035 + .10*(folds - .5);
        float spur = v + split - .065*(folds - .5);
        float dust = min(abs(spine), abs(spur) + .018);
        transmission -= lane * (.54 + .33*density) * (1. - smoothstep(.0, .086 + .07*billows, dust));
        float crest = min(abs(spine + .104), abs(spur + .085) + .027);
        float filaments = exp2(-crest * 24.) * (.14 + .86*folds) * (.25 + .75*density);

        // Completed work extends the silver rim outwards without moving the cloud on selection.
        float reach = smoothstep(.0, .26, 1.28*charge - abs(q.x) - .36*abs(v));
        float hue = smoothstep(-.66, .77, q.x + .75*(warp - .5));
        vec3 pigment = mix(vec3(.066,.214,.472), vec3(.342,.137,.49), hue);
        vec3 rim = mix(vec3(.31,.45,.71), vec3(.64,.65,.83), reach);
        gas = pigment * lane * (.12 + .66*density);
        gas += vec3(.076,.082,.168) * exp2(-r2 * 5.) * (.54 + .17*orbit.y);
        gas *= transmission;
        gas += rim * lane * filaments * (.16 + .10*reach + .11*focus);
        gas += vec3(.089,.158,.218) * focus * (.09 + .48*folds) * transmission;
        gas *= .52 + .48 * smoothstep(.009, .115, r2);
    } else {
        // The engineering projection reads left to right. A soft front travels behind the fixed grid.
        float haze = cloud(p * vec2(2., 3.9), .32 * veil);
        float beam = p.y + .32*p.x - .55*orbit.y + .085*(haze - .5);
        float front = exp2(-beam*beam*15. - r2);
        float reach = smoothstep(.0, .28, 2.12*charge - max(.0, p.x + .92));
        gas = vec3(.05,.134,.265) * exp2(-r2*1.8) * (.20 + .38*haze + .06*reach);
        gas += vec3(.082,.175,.292) * front * (.075 + .26*haze + .10*reach);
        gas += vec3(.036,.061,.093) * focus * (.40 + .35*haze + .25*front);
    }
    vec3 light = stars(p + orbit*.004, t, 38., .0) * (.39 * transmission);
    light += stars(p - veil*.014, t, 14., 1.) * (.36 + .36 * transmission);
    light += stars(p + orbit*.021, t, 8., 1.) * .78;
    float vignette = 1. - .67 * smoothstep(.38, 2.45, r2);
    vec3 radiance = midnight + vignette * (gas + light * mix(1., .32, Scene.y));
    fragColor = vec4(radiance, 1.);
}
