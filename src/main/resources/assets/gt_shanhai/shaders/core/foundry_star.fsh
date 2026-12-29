#version 150

#moj_import <fog.glsl>

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Phase;
uniform float Working;
uniform int Halo;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 local;
flat in vec3 camera;
out vec4 fragColor;

vec4 hash(vec4 cell) {
    vec4 p = fract(cell * .1031);
    p *= p + 33.33;
    return fract((p + p) * p);
}

float noise3(vec3 p) {
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float cell = dot(floor(p), vec3(1.0, 53.0, 173.0));
    vec4 keys = cell + vec4(0.0, 1.0, 53.0, 54.0);
    vec4 plane = mix(hash(keys), hash(keys + 173.0), f.z);
    vec2 rows = mix(plane.xz, plane.yw, f.x);
    return mix(rows.x, rows.y, f.y);
}

float plasma(vec3 p) {
    const mat3 spin = mat3(.0, .8, .6, -.8, .36, -.48, -.6, -.48, .64);
    float result = .0;
    float weight = .50;
    for (int i = 0; i < 5; i++) {
        result += noise3(p) * weight;
        p = spin * p * 2.09 + vec3(8.3, 1.1, 6.7);
        weight *= .52;
    }
    return result;
}

vec3 photosphere(vec3 n, float mu, vec3 drift) {
    float spin = Phase * 3.0;
    vec3 p = n;
    p.xz = mat2(cos(spin), -sin(spin), sin(spin), cos(spin)) * p.xz;
    vec3 cell = 10.4 * p + drift;
    vec3 flow = vec3(noise3(cell), noise3(cell.yzx + 17.2), noise3(cell.zxy - 4.6));
    // Keep cell centres round and break their edges with the finer convection field.
    float cloud = plasma(p * 13.5 + .66 * flow + drift);
    float hot = plasma(p * 33.0 + flow * 1.34 + cloud * 1.64 - drift);
    float fine = noise3(p * 134. + 3.1*flow + hot*4. - drift);
    float energy = .5 + .87 * (.52*cloud + .34*hot + .14*fine - .5) + .029*Working;
    vec3 color = mix(vec3(.26,.43,.75), vec3(.535,.725,.96), smoothstep(.25,.51,energy));
    color = mix(color, vec3(.84,.99,1.05), smoothstep(.47,.70,energy));
    float veins = 1. - smoothstep(.0,.08,abs(.587-hot-.08*(fine-.5)));
    color += vec3(.067,.089,.12)*veins*smoothstep(.41,.65,cloud);
    color += vec3(.22,.25,.28) * smoothstep(.59,.81,hot) * (.45+cloud);
    color += vec3(.225,.28,.29) * smoothstep(.60,.83,cloud);
    // A broad polar cap sits above the front bank. The silhouette stays hot at idle.
    float limb = 1. - smoothstep(.04,.66,mu + .25*(.54-hot));
    float polar = smoothstep(.53,.99,n.y + (hot-.5)*.32);
    color += vec3(.90,1.02,1.15)*(1.07*limb + .53*polar);
    color += vec3(.112,.13,.06) * (1.-smoothstep(-.22,.38,n.y));
    return color;
}

vec4 corona(vec3 n, float gap, vec3 drift) {
    vec3 coord = n * 22. + drift;
    float threads = plasma(coord);
    float fine = noise3(n * 153. + drift + 2.7*threads);
    float strength = .49 + threads*.85 + fine*.22 + Working*.13;
    float stream = exp(-gap*11.5/strength);
    float edge = exp(-gap*42.);
    float haze = exp(-gap*2.45) * (.94 + .19*smoothstep(.32,.82,abs(n.y)));
    vec3 color = vec3(.77,1.03,1.29)*haze;
    color += vec3(.14,.20,.32)*stream*strength;
    color += vec3(.24,.35,.42)*edge*(threads+.51);
    // Closed loops at the base of the corona bend back to the same magnetic latitudes.
    float field = noise3(n*9. + drift*.42);
    float altitude = .127*max(0.,1.-abs(field-.5)*3.73) * (.53+threads);
    float arch = exp(-abs(gap-altitude)*83.)*smoothstep(.527,.70,threads);
    color += vec3(.22,.38,.64)*arch*(.45 + .55*fine);
    color += vec3(.11,.22,.37)*smoothstep(.52,.84,fine)*exp(-gap*19.)*strength;
    // Premultiplied scatter keeps the daytime sky from bleaching the entire outer shell.
    float edgeDistance = gap + (field - .5)*.034 + (threads - .5)*.021;
    return vec4(color, min(.94, 1.08*haze)) * (1.-smoothstep(.118,.36,edgeDistance));
}

void main() {
    vec3 ray = normalize(local - camera);
    float distanceAlong = -dot(camera, ray);
    if (distanceAlong <= 0.0 || dot(camera, camera) < 1.0) discard;
    vec3 closest = camera + distanceAlong * ray;
    float radius2 = dot(closest, closest);
    if (Halo == 0 ? radius2 > 1.0 : radius2 <= 1.0 || radius2 >= 1.38 * 1.38) discard;
    float mu = sqrt(max(0.0, 1.0 - radius2));
    vec3 hit = closest - ray * mu;
    vec4 eye = ModelViewMat * vec4(hit, 1.0);
    vec4 clip = ProjMat * eye;
    if (clip.w <= 0.0) discard;
    gl_FragDepth = .5 + .5 * clip.z / clip.w;
    vec3 drift = vec3(cos(Phase * 11.0), sin(Phase * 11.0), sin(Phase * 13.0)) * .65;
    if (Halo != 0) {
        float fade = 1.0 - smoothstep(FogStart, max(FogStart + .01, FogEnd), length(eye.xyz));
        fragColor = corona(normalize(hit), sqrt(radius2) - 1.0, drift) * fade;
    } else {
        fragColor = linear_fog(vec4(photosphere(hit, mu, drift), 1.0), length(eye.xyz), FogStart, FogEnd, FogColor);
    }
}
