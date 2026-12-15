#version 150

uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec4 Lens;       // projected centre, apparent shield radius, front depth
uniform vec3 Motion;     // projected orbital tangent and local pulse clock
out vec4 fragColor;

// Check all four bilinear taps. Neither the lens nor its spectral echoes may
// pull a foreground block across a depth discontinuity.
vec3 sampleBehind(vec2 px, vec3 fallback) {
    vec2 pos = clamp(px, vec2(1.), CopyRect.zw-1.);
    ivec2 q = ivec2(floor(pos-.5));
    float d0 = min(texelFetch(SceneDepth,q,0).r, texelFetch(SceneDepth,q+ivec2(1,0),0).r);
    float d1 = min(texelFetch(SceneDepth,q+ivec2(0,1),0).r, texelFetch(SceneDepth,q+ivec2(1),0).r);
    if (min(d0,d1) <= Lens.w) return fallback;
    return textureLod(SceneColor,pos*CopyUv/CopyRect.zw,0.).rgb;
}

void main() {
    vec2 px = gl_FragCoord.xy-CopyRect.xy;
    vec2 p = (gl_FragCoord.xy-Lens.xy)/Lens.z;
    float r = length(p);
    if (r >= 2.75 || texelFetch(SceneDepth,ivec2(px),0).r <= Lens.w) discard;
    float t = fract(Motion.z);
    float cycle = 6.2831853*t;
    float pulse = exp(-90.*t*t) + .55*exp(-340.*(t-.23)*(t-.23));
    float fade = (1.-smoothstep(1.65,2.75,r))*smoothstep(2.,6.,Lens.z)*(1.-smoothstep(125.,180.,Lens.z));
    vec2 radial = p/max(.001,r);
    vec2 tangent = vec2(-radial.y,radial.x);
    float along = dot(p,Motion.xy);
    float across = dot(p,vec2(-Motion.y,Motion.x));
    // A curved wavefront sweeps outwards. The opposite signs inside and outside
    // the rim keep the silhouette legible while bowing the passing hull plates.
    float wave = r-.76-2.1*t;
    float band = exp(-19.*wave*wave)*(1.-t);
    float limb = exp(-11.*(r-1.)*(r-1.));
    float lens = .34*r/(.54+r*r) + .16*band;
    vec2 offset = -radial*lens*(1.-.86*limb);
    float wake = (1.-smoothstep(-.42,.86,along))*exp(-1.9*across*across);
    offset += tangent*(.14*sin(4.*r-cycle) + .15*wake)*smoothstep(.15,.92,r);
    // A few narrow horizontal phase slips and a split spectrum during the burst.
    float line = floor(p.y*13.);
    float slip = sin(line*53.+cycle*5.)*sin(line*11.-cycle*3.);
    float noise = slip*slip*slip;
    float surge = .10+.90*pulse+.56*band;
    offset.x += noise*.25*surge;
    float scale = min(Lens.z,98.);
    vec2 bent = px + offset*scale;
    vec3 base = texelFetch(SceneColor,ivec2(px),0).rgb;
    vec3 color = sampleBehind(bent,base);
    // Two displaced copies of the same scene trace the path behind the orb.
    vec2 trail = Motion.xy*scale*(.15+.13*band+.08*sin(cycle));
    vec3 echo = sampleBehind(bent+trail,color);
    vec3 echo2 = sampleBehind(bent+1.9*trail,color);
    color = mix(color,echo*vec3(.62,1.08,1.35)+echo2*vec3(.43,.08,.16),.49*wake);
    vec2 split = (radial+vec2(.65,0.))*surge*scale*.064;
    color.r = mix(color.r,sampleBehind(bent+split,color).r,.79);
    color.b = mix(color.b,sampleBehind(bent-split,color).b,.86);
    float rail = exp(-290.*wave*wave)*(1.-t);
    float scan = .5+.5*cos(6.2831853*(p.y*13.-7.*t));
    vec3 ice = vec3(.23,.77,1.);
    vec3 violet = vec3(.83,.36,1.);
    color += mix(ice,violet,scan)*(.14*band+.37*rail+.22*abs(noise)*surge+.10*wake);
    fragColor = vec4(mix(base,color,fade),1.);
}
