#version 150
#include "fields.glsl"
out vec4 fragColor;
in vec3 vN;
in vec3 vP;

void main() {
    vec3 d = normalize(vP-cameraPosition);
    vec3 impact = cameraPosition-dot(d, cameraPosition)*d;
    float dist = length(impact)/uScale;
    vec3 n = normalize(impact);
    float h = max(0., dist-1.);
    float t = uTime;
    vec3 q = n*15.1+vec3(.03*t, .045*t, -.021*t);
    float streamer = fbm(q*2.2+nvec(q)*1.04-h*4.6);
    float wisp = fbm(q*.84+h*3.34);
    float spicules = ridged(q*3.51+streamer-.14*t-h*12.);
    float intensity = sq(streamer+.38*wisp+.17*spicules)*1.48;
    float longRay = exp(-h*(7.0-3.31*wisp))*.168;
    float hotEdge = .88*exp(-h*31.)+.81*exp(-h*129.);
    float obscured = 1.-.89*smoothstep(4., 5., uStage);
    vec3 col = uLight*(intensity*longRay+hotEdge*(.42+intensity)+spicules*.34*exp(-h*10.));
    col *= smoothstep(.92, 1., dist)*(1.-smoothstep(1.56, 1.86, dist));
    vec3 haze = mix(vec3(.021, .013, .028), vec3(.018, .015, .061), sat(uLight.b-.25));
    col = col*obscured*.53+haze*exp(-h*3.7)*smoothstep(.95, 1.09, dist)*(.6+intensity*.72);
    col *= 1.-smoothstep(1.64, 1.89, dist);
    float veil = smoothstep(.88, 1.15, dist);
    float az = atan(n.y, n.x);
    float wisps = fbm(q*.38+vec3(.016*t, .021*t, .006*t));
    float wave = sin(az*5.0+8.8*wisps+.12*t);
    float bow = exp(-sq((dist-1.24-.063*wave)*73.))*smoothstep(.45, .82, streamer);
    float fade = smoothstep(1.01, 1.18, dist)*(1.-smoothstep(1.21, 1.89, dist));
    vec3 mist = vec3(.075, .049, .229)*(.44+.81*wisps+.16*wave);
    mist += vec3(.065, .21, .65)*(.40+streamer)*bow;
    mist *= exp(-max(0., dist-1.08)*3.05)*fade;
    float extraction = smoothstep(3., 4., uStage);
    col += cold()*(mist*extraction+vec3(.034, .018, .188)*exp(-sq((dist-1.14)*5.))*(.56+intensity*.49));
    col += (1.-cold())*mist.r*extraction*vec3(.48, .25, .18);
    fragColor = vec4(col, 1.);
}
