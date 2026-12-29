#version 150
#include "fields.glsl"
out vec4 fragColor;
in vec3 vN;
in vec3 vP;

void main() {
    vec3 v = normalize(cameraPosition-vP);
    float mu = sat(dot(v, normalize(vP))*(gl_FrontFacing ? 1. : -1.));
    float t = uTime;
    vec3 p = normalize(vN);
    p.xz = spin(t*(.032-.009*p.y*p.y))*p.xz;
    vec3 wind = (nvec(p*4.7+vec3(.035*t, .015*t, -.048*t))-.5);
    vec3 q = p*4.32+.58*wind;
    float knots = fbm(q*1.9+vec3(.2, .04*t, 0.));
    float flux = fbm(q*.92-.5+vec3(.025*t, -.021*t, .01*t));
    vec3 fil = q*7.4+wind*1.84+vec3(.055*t, .086*t, .023*t);
    vec3 twist = nvec(fil*.58+vec3(-.056*t, .061*t, .09*t))-.5;
    vec3 transport = fil+twist*1.82;
    float cells = ridged(transport);
    float granules = fbm(transport*3.42-t*.097);
    float pores = n3(transport*8.95+vec3(0., .14*t, -t*.17));
    float spot = .66*knots+.28*flux+.06*granules;
    float shade = 1.-.82*smoothstep(.629, .735, spot);
    float flare = pow(sat((flux*.6+knots*.24+cells*.16-.41)*3.39), 4.);
    float h = .5*knots+.26*flux+.34*cells+.41*granules+.094*pores;
    float plasma = clamp((h-.55)*1.68, 0., 1.);
    float filaments = smoothstep(.56, .86, cells*.79+.21*granules);
    float facula = shade*(.065+1.36*plasma*plasma+.34*filaments+.44*flare);
    float edge = pow(1.-mu, 3.);
    vec3 base = mix(uLight*uLight*vec3(1., .87, .97), uLight, .15+plasma*.74);
    vec3 light = (base*facula*1.79+vec3(.97, .96, .94)*pow(plasma, 6.)*.37)*(.58+.42*mu);
    light += uLight*(.072+edge*.95+.86*flare*shade);
    light += mix(uLight, vec3(1.), .28)*(.86*filaments+.55*flare)*plasma*shade;
    // A camera inside the star sees the reverse side of the photosphere directly.
    // No collector or oblique optical path lies between the eye and this plasma.
    if (!gl_FrontFacing) {
        fragColor = vec4(surfaceColor(light*.38), 1.);
        return;
    }
    float rho = sqrt(max(0., 1.-mu*mu));
    // Trace the sightline out to the actual armor radius. This makes the
    // uncut side retain its cobalt filtering throughout section animation.
    float cover = smoothstep(4., 5., uStage);
    if (cover>0. && uCut>0.) {
        vec3 point = vP/uScale;
        float along = dot(point, v);
        float exitDist = sqrt(max(0., along*along+1.243225-dot(point, point)))-along;
        float reveal = sectionPlane(normalize(point+v*exitDist));
        cover *= 1.-smoothstep(-.003, .003, reveal);
    }
    // The collector stack filters direct light at the center of the disk.
    // The slanted optical paths retain brighter, less saturated arcs.
    float arcMask = smoothstep(.194, .47, rho)*(1.-smoothstep(.77, 1.18, rho));
    float lane = smoothstep(.23, .73, flux*.56+knots*.44);
    float highlight = smoothstep(.30, .73, flux*.71+knots*.29);
    float white = pow(arcMask, .74)*(.047+.47*highlight*highlight);
    vec3 through = mix(pow(uLight, vec3(1.31)), vec3(1., .78, .70), white);
    float value = (.40+1.62*plasma+.76*filaments+.80*flare)*(.39+lane*.97);
    through *= value*(1.-smoothstep(.43, 1.05, rho)*.63);
    float shellRadius = rho*length(vP)/(1.115*uScale);
    float edgeBand = exp(-sq((shellRadius-.876)*12.2));
    float whiteGleam = smoothstep(.40, .80, knots*.56+flux*.44);
    float pathLength = .63+smoothstep(.48, .94, rho)*.32;
    vec3 icy = mix(vec3(.164, .197, 1.17), vec3(.70, .86, 1.91), edgeBand);
    icy *= pathLength*value*(.83+whiteGleam*whiteGleam*2.08);
    icy += edgeBand*vec3(1.62, 1.01, 2.12)*(.35+3.1*whiteGleam);
    icy += vec3(.95, 2.57, 3.4)*pow(smoothstep(.59, .78, knots), 2.)*edgeBand;
    through = mix(through, icy, cold());
    vec3 uncovered = light*(1.02+.28*uPower);
    fragColor = vec4(surfaceColor(mix(uncovered, through, cover)), 1.);
}
