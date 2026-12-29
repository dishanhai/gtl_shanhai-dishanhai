// Reuse the same full-screen triangle for the static solve and the changing light field.
in vec2 uv;
layout(location=0) out vec4 outRGB;

#ifdef RESOLVE
layout(location=1) out vec4 outSignal;
layout(location=2) out vec4 outGuide;
uniform highp sampler2D tAlbedo, tLamp, tNormal, tDepth, tTrack;
uniform float uPixels, uSupersample;

// The orthographic camera maps a depth unit to 600 world units. Ambient occlusion
// uses real depth differences so an unrelated distant layer cannot shade the hull.
float contact(vec2 at) {
    vec2 texel=1./vec2(textureSize(tDepth,0));
    float z=texture(tDepth,at).r;
    vec3 n=texture(tNormal,at).rgb*2.-1.;
    float radius=clamp(4.2*uPixels,3.5,62.);
    vec2 dir=vec2(.929,.37);
    float shade=0., weight=0.;
    for(int i=0;i<16;i++){
        float k=(float(i)+.7)/16.;
        vec2 stepUV=round(dir*(1.+radius*k*k));
        float delta=(z-texture(tDepth,clamp(at+texel*stepUV,.0,1.)).r)*600.;
        vec3 v=vec3(stepUV/uPixels,delta);
        float d=length(v);
        float w=1.-.47*k;
        shade+=max(0.,dot(n,v)/max(.001,d)-.115)*max(0.,1.-d/7.)*w;
        weight+=w;
        dir=mat2(-.737369,.67549,-.67549,-.737369)*dir;
    }
    return 1.-min(.74,shade*2.40/weight);
}

void main(){
    vec2 quarter=.25*uSupersample/vec2(textureSize(tAlbedo,0));
    vec4 pigment=vec4(0.);
    vec3 emission=vec3(0.);
    float weighted=0.,sum=0.;
    vec4 guide=vec4(0.);
    float guideWeight=0.;
    vec2 sampleUV=uv;
    for (int i=0;i<4;i++) {
        vec2 at=uv+quarter*(2.*vec2(i&1,i>>1)-1.);
        vec4 albedo=texture(tAlbedo,at);
        if (albedo.a<.5) continue;
        sampleUV=at;
        pigment+=albedo;
        vec4 lamp=texture(tLamp,at);
        emission+=lamp.rgb;
        float intensity=max(lamp.r,max(lamp.g,lamp.b));
        weighted+=lamp.a*intensity;
        sum+=intensity;
        vec4 route=texture(tTrack,at);
        float strength=max(route.r,route.g);
        guide+=vec4(route.rg,route.b*strength,route.a);
        guideWeight+=strength;
    }
    if (pigment.a==0.) {
        outRGB=vec4(0.);
        outSignal=vec4(0.);
        outGuide=vec4(0.);
        return;
    }
    vec3 c=pigment.rgb/pigment.a;
    vec3 hdr=c*c/max(1.-c*c,vec3(.0005));
    hdr*=contact(sampleUV);
    outRGB=vec4(sqrt(hdr/(1.+hdr)),pigment.a*.25);
    outSignal=vec4(emission*.25,weighted/max(sum,.001));
    outGuide=vec4(guide.rg*.25,guide.b/max(.001,guideWeight),guide.a*.25);
}
#endif

#if defined(GLOW) || defined(PRESENT)
uniform highp sampler2D tSignal, tGuide, tFlux;
uniform float uCycle, uIgnition;
uniform bool uFx;
// A warm wake follows each blue-white crest. The finer pulses run three times
// per circuit. All phases refer to arrival at the visible piece of hardware.
vec3 movingLight(vec3 route) {
    if(max(route.x,route.y)<.002) return vec3(0.);
    float d=fract(route.z-uCycle+.5)-.5;
    float fine=fract(d*3.+.5)-.5;
    float mainCrest=exp2(-540.*d*d);
    float train=exp2(-170.*fine*fine);
    float wake=exp2(-180.*(d+.064)*(d+.064));
    vec3 core=vec3(.062,.57,1.)*(.16+.55*train+1.65*mainCrest)+
              vec3(.66,.89,1.)*mainCrest+vec3(.022,.19,.54)*wake;
    vec3 spark=vec3(1.,.31,.032)*(.08+.44*train+1.3*wake);
    if (uIgnition<1.) {
        float d0=route.z-mix(-.14,1.08,uIgnition);
        float front=exp2(-260.*d0*d0);
        core+=vec3(.41,1.26,1.93)*front;
        spark+=vec3(1.49,.64,.13)*front;
    }
    return route.x*core+route.y*spark;
}
vec3 current(vec2 at){
    vec4 src=texture(tSignal,at);
    float d=fract(src.a-uCycle+.5)-.5;
    // A leading crest and a broader wake, both continuous over a full circuit.
    float surge=exp2(-d*d*1150.)+.37*exp2(-pow(abs(d+.066),2.)*285.);
    vec3 lamp=src.rgb*(.34+.61*surge)+vec3(.036,.16,.31)*src.r*surge;
    if (uFx) {
        vec3 route=texture(tGuide,at).rgb;
        lamp*=1.-min(1.,route.x*1.45)*.84;
        lamp+=movingLight(route);
    }
    return lamp;
}
#endif

#ifdef GLOW
void main(){
    vec2 d=.5/vec2(textureSize(tSignal,0));
    outRGB=vec4(.25*(current(uv+d)+current(uv-d)+current(uv+vec2(d.x,-d.y))+
                         current(uv+vec2(-d.x,d.y))),1.);
    if(uFx) outRGB.rgb=min(outRGB.rgb+texture(tFlux,uv).rgb*1.12,vec3(1.12));
}
#endif

#ifdef PRESENT
uniform highp sampler2D tSurface, tGlow, tSky;
uniform bool uSky, uLights, uRefract;
uniform vec3 uLens;
uniform float uExposure, uGlowScale;
vec3 film(vec3 x){
    return clamp((x*(2.51*x+.03))/(x*(2.43*x+.59)+.14),0.,1.);
}
vec3 encode(vec3 x){
    return mix(12.92*x,1.055*pow(x,vec3(1./2.4))-.055,greaterThan(x,vec3(.0031308)));
}

// Refract the *cached sky* through a moving disturbance close to the lens.
// Bright knots are sampled from adjacent rays, never drawn on the black surface.
// Modulate the projected radial displacement without rotating the star field.
vec3 lensedLight(vec3 bg) {
    vec2 b=(gl_FragCoord.xy-uLens.xy)/uLens.z;
    float r=length(b);
    if (r<=1. || r>=1.82) return bg;
    vec2 dir=b/r;
    float delta=r-1.;
    float near=exp2(-delta*6.8)*(1.-smoothstep(1.35,1.82,r));
    vec2 texel=1./vec2(textureSize(tSky,0));
    float beat=6.2831853*uCycle;
    float f=sin(beat+dot(dir,vec2(4.3,-1.2)))+
            .6*cos(beat*2.+dot(dir,vec2(-1.3,5.7)));
    float pulse=sin(delta*43.+beat*3.+f);
    vec2 ray=dir*texel*uLens.z;
    vec2 shift=ray*near*(.014*pulse+.012*f)*smoothstep(0.,.055,delta);
    vec3 refracted=texture(tSky,uv+shift).rgb;
    // Converging starlight spreads along the local tangent. Scale the footprint
    // in units of the projected shadow, including camera zoom and high-DPI views.
    vec2 span=vec2(-dir.y,dir.x)*texel*uLens.z*(.026+.04*near);
    vec3 a=texture(tSky,uv+shift+span).rgb;
    vec3 c=texture(tSky,uv+shift-span).rgb;
    vec3 gathered=.45*refracted+.275*(a+c);
    float focus=max(0.,gathered.b-.12);
    float amp=(1.6+1.35*pulse)*near*smoothstep(.008,.20,focus);
    return mix(bg,refracted,near)+gathered*amp*vec3(.70,1.06,1.31);
}

void main(){
    vec4 c=texture(tSurface,uv);
    vec3 bg=uSky ? texture(tSky,uv).rgb
                 : mix(vec3(.036,.062,.096),vec3(.109,.152,.195),.70*uv.y+.16);
    if(uFx && uRefract && c.a<1.) bg=lensedLight(bg);
    vec3 hdr=c.rgb*c.rgb/max(vec3(.0001),1.-c.rgb*c.rgb)*uExposure;
    vec3 bloom=vec3(0.);
    vec3 rays=vec3(0.);
    if(uLights) {
        hdr+=current(uv)*5.2/max(.25,c.a);
        float level=uGlowScale;
        bloom=textureLod(tGlow,uv,level).rgb*.23+
              textureLod(tGlow,uv,level+1.15).rgb*.35+
              textureLod(tGlow,uv,level+2.55).rgb*.47+
              textureLod(tGlow,uv,level+3.95).rgb*.44;
        if(uFx) {
            rays=texture(tFlux,uv).rgb;
            vec2 s=exp2(level+4.1)/vec2(textureSize(tGlow,0));
            vec2 t=vec2(-s.x,s.y);
            bloom+=.074*(textureLod(tGlow,uv+s,level+4.65).rgb+
                         textureLod(tGlow,uv-s,level+4.65).rgb+
                         textureLod(tGlow,uv+t,level+4.65).rgb+
                         textureLod(tGlow,uv-t,level+4.65).rgb);
        }
    }
    vec3 color=mix(pow(bg,vec3(2.2)),film(hdr*.84),c.a);
    // Only visible emissive surfaces reach the blur pyramid. The effect never
    // writes depth or replaces the material when the optical layer is disabled.
    float shadow=texture(tGuide,uv).a;
    // Filaments in front of the black sphere already passed the depth test.
    // Keep a dark aperture within the visible shadow. Foreground hardware always
    // retains its own shading, since the mask follows actual depth and coverage.
    float radius=length(gl_FragCoord.xy-uLens.xy)/uLens.z;
    float outside=smoothstep(.65,.91,radius);
    vec3 light=bloom*1.15*mix(1.,.28*outside,shadow)+rays*2.92;
    color=1.-(1.-min(color,vec3(1.)))*exp(-light);
    outRGB=vec4(encode(max(color,vec3(0.))),1.);
}
#endif

#ifdef SKY
uniform vec3 uRight, uUp, uEye;
uniform float uAspect;
uniform vec3 uLens;

// Art-directed thin ray deflection, evaluated on distant starlight alone.
// There is no disk, painted rim, swirl, texture on the black surface or local light source.
// The angular displacement increases logarithmically towards the capture boundary.
vec3 bend(vec3 incoming, vec2 impact, float radius) {
    // Preserve the unmodified direction exactly outside the lens. Renormalising
    // it again here would change faint star samples at the last precision bit.
    if (radius>=3.9) return incoming;
    vec3 outward=(uRight*impact.x+uUp*impact.y)/max(.001,radius);
    vec3 tangent=outward-incoming*dot(outward,incoming);
    tangent/=max(.001,length(tangent));
    float k=1./max(1.0012,radius);
    float angle=(-.54*(log(1.-k)+k)+.12*k*k)*(1.-smoothstep(1.65,3.9,radius));
    return normalize(incoming*cos(angle)-tangent*sin(angle));
}

void main() {
    vec2 p=uv*2.-1.;
    vec3 ray=normalize(-uEye+.45*(uRight*p.x*uAspect+uUp*p.y));
    if (uLens.z>0.) {
        vec2 b=(gl_FragCoord.xy-uLens.xy)/uLens.z;
        ray=bend(ray,b,length(b));
    }
    outRGB=vec4(needleSky(ray),1.);
}
#endif
