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
    vec3 cell = 7.8 * p + drift;
    vec3 flow = vec3(noise3(cell), noise3(cell.yzx + 17.2), noise3(cell.zxy - 4.6));
    float cloud = plasma(p * 10.5 + 2.7 * flow + drift);
    float hot = plasma(p * 33.0 + flow * 5.9 + cloud * 2.4 - drift);
    float fine = noise3(p * 136. + 4.8*flow + hot*6. - drift);
    float grain = noise3(p * 294. + flow * 7.6 + hot * 5.2 + drift);
    float cells = .68*fine + .32*grain;
    float energy = .56*cloud + .32*hot + .12*cells + .033*Working;
    vec3 color = mix(vec3(.022,.078,.28), vec3(.112,.419,.851), smoothstep(.276,.503,energy));
    color = mix(color, vec3(.673,.935,1.09), smoothstep(.48,.654,energy));
    float flares = smoothstep(.598,.775,hot + (grain - .43)*.19);
    color += vec3(.55,.67,.79) * flares * (.27+cloud);
    // Convection cells are nested in slower magnetic shear. Keep the limb hot even at idle.
    float veins = 1. - smoothstep(.0,.068,abs(.587-hot-.11*(fine-.5)));
    color += vec3(.15,.225,.263)*veins*smoothstep(.43,.62,cloud);
    color += vec3(.165,.217,.23)*(cells-.48);
    float limb = 1. - smoothstep(.07,.63,mu + .16*(.54-hot));
    float polar = smoothstep(.46,.988,n.y + (hot-.5)*.422);
    color += vec3(.86,1.19,1.46)*(1.41*limb + .49*polar);
    return color;
}

vec3 corona(vec3 n, float gap, vec3 drift) {
    vec3 coord = n * 22. + drift;
    float threads = plasma(coord);
    float fine = noise3(n * 153. + drift + 2.7*threads);
    float strength = .49 + threads*.85 + fine*.22 + Working*.13;
    float stream = exp(-gap*13.6/strength);
    float edge = exp(-gap*46.);
    vec3 color = vec3(.24,.56,.96)*stream*strength;
    color += vec3(.87,.96,1.)*edge*(threads+.43);
    color += vec3(.045,.224,.39)*exp(-gap*6.3)*threads;
    // Closed loops at the base of the corona bend back to the same magnetic latitudes.
    float field = noise3(n*9. + drift*.42);
    float altitude = .127*max(0.,1.-abs(field-.5)*3.73) * (.53+threads);
    float arch = exp(-abs(gap-altitude)*83.)*smoothstep(.527,.70,threads);
    color += vec3(.24,.49,.8)*arch*(.45 + .55*fine);
    color += vec3(.17,.43,.83)*smoothstep(.52,.84,fine)*exp(-gap*19.)*strength;
    return color*(1.-smoothstep(.23,.38,gap));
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
        fragColor = vec4(corona(normalize(hit), sqrt(radius2) - 1.0, drift) * fade, 1.0);
    } else {
        fragColor = linear_fog(vec4(photosphere(hit, mu, drift), 1.0), length(eye.xyz), FogStart, FogEnd, FogColor);
    }
}
