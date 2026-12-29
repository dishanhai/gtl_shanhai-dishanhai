#version 300 es
precision highp float;
precision highp int;

// The rails live in GLB coordinates. Extrude the moving 3D centre line in
// projected pixels, then test each fragment against the opaque scene.
uniform vec3 uRight, uUp, uEye, uOrigin;
uniform vec2 uCenter, uResolution;
uniform float uCycle, uPixels, uIgnition;
uniform int uKind;
uniform highp sampler2D tDepth;
out vec2 local;
out vec3 tint;
out float footprint;
flat out int style;

const float TAU=6.28318530718;
const vec3 ice=vec3(.045,.50,1.);
const vec3 white=vec3(.66,.96,1.);
const vec3 amber=vec3(1.,.42,.075);

float hash(float x){
    vec3 p=fract(vec3(x)*vec3(.1031,.1030,.0973));
    p+=dot(p,p.yzx+33.33);
    return fract((p.x+p.y)*p.z);
}
vec2 plane(vec3 p) { return vec2(dot(p,uRight),dot(p,uUp)); }
vec3 projectPoint(vec3 p) {
    p+=uOrigin;
    return vec3((plane(p)-uCenter)*uPixels*2./uResolution,-dot(p,uEye)/300.);
}
float peak(float phase, float width) {
    float d=fract(phase-uCycle+.5)-.5;
    return exp2(-width*d*d);
}
float train(float phase, float width) {
    float d=fract((phase-uCycle)*3.+.5)-.5;
    return exp2(-width*d*d);
}
float ignition(float path) {
    float d=path-mix(-.14,1.08,uIgnition);
    return uIgnition>=1. ? 0. : exp2(-260.*d*d);
}

// One swept path per quarter. Pick alternate jaws so the aft view remains open.
// The start and end points are vertices on Clamp.* and Wing.*.Spar.
vec2 quadrant(int id){
    return vec2(id<2?1.:-1.,(id==0 || id==3)?1.:-1.);
}
vec3 jaw(int id) {
    return vec3(-44.18,quadrant(id)*(id%2!=0 ? vec2(22.65,.319) : vec2(.319,22.65)));
}
vec3 wing(int id) { return vec3(-33.,quadrant(id)*vec2(49.07251,43.95333)); }
vec3 bridge(float t,int id,float branch) {
    vec3 a=jaw(id), b=wing(id);
    vec3 curve=mix(a,b,t);
    float phase=TAU*uCycle;
    float seed=branch*7.24+float(id)*3.44;
    float arch=4.*t*(1.-t);
    vec3 lateral=normalize(vec3(0.,a.z-b.z,b.y-a.y));
    float dist=branch==0. ? .46 : 1.06+branch*.26;
    float ripple=sin(12.*t-3.*phase+seed)+.45*sin(23.*t-5.*phase+.6*seed)
                    +.17*sin(61.*t-7.*phase+seed);
    curve.x+=arch*(-10.4-.87*branch+dist*cos(8.*t-2.*phase+seed));
    return curve+lateral*arch*(dist*ripple+.94*sin(seed));
}

// Pulses are guided by the four ridges of the lance. Travelling strands meet at
// the real cap rather than shooting into the background or orbiting the shadow.
vec3 lance(float t,int id,float branch) {
    float x=mix(80.,206.12,t);
    float a=1.570796327*float(id);
    float phase=TAU*uCycle;
    float wave=sin(t*10.-phase*2.+float(id)*1.34+branch);
    float arc=sin(t*3.141592654);
    a+=arc*(.32*wave+.081*branch);
    // The first section touches the centre of the X=80 collar on the fairing.
    float r=mix(15.25095,.052,t)+arc*(4.45+branch*1.68+1.1*wave);
    return vec3(x,r*cos(a),r*sin(a));
}

vec3 strand(float t,int id,float branch,bool bow){
    return bow ? lance(t,id,branch) : bridge(t,id,branch);
}
void ribbon(){
    int inst=gl_InstanceID;
    int id=inst%4;
    bool bow=inst>=20;
    float branch=float((inst%20)/4);
    float t=float(gl_VertexID>>1)/96.;
    float side=float(gl_VertexID&1)*2.-1.;
    vec3 p=strand(t,id,branch,bow);
    vec2 tangent=plane(strand(min(1.,t+.005),id,branch,bow)
                      -strand(max(0.,t-.005),id,branch,bow));
    vec2 n=vec2(-tangent.y,tangent.x)/max(length(tangent),.0001);
    float phase=bow ? mix(.46,.89,t) : mix(.035,.124,t);
    float crest=max(peak(phase,280.),ignition(phase));
    float pulse=train(phase-.009*branch,96.);
    float flurry=.5+.5*cos(t*26.-5.*TAU*uCycle+branch*1.24+float(id)*.73);
    float v=branch==0.?.84:.36/(1.+.23*branch);
    float radius=(branch==0.?.215:.102)+.14*crest+.08*pulse;
    float gate=smoothstep(0.,.048,t)*smoothstep(0.,.065,1.-t);
    float gain=(.26+.22*flurry+.89*pulse+1.23*crest)*gate*v;
    if (bow) {
        gain*=smoothstep(.0,.145,t)*(.19+.74*pulse+.8*crest);
        gain*=.41+.59*smoothstep(0.,.21,1.-t);
        radius*=.84;
    }
    float core=radius*uPixels;
    float r=max(.54,core);
    vec3 clip=projectPoint(p);
    gl_Position=vec4(clip.xy+n*side*r*9./uResolution,clip.z,1.);
    local=vec2(side*4.5,t);
    tint=mix(ice,white,.17*flurry+.41*crest+.23*pulse);
    if(branch==4.) tint=amber;
    tint*=gain*min(1.,core/r);
    footprint=r;
    style=0;
}

void sprite() {
    int index=gl_InstanceID;
    int id=index%4;
    vec2 corner=2.*vec2(gl_VertexID&1,gl_VertexID>>1)-1.;
    vec3 p;
    vec2 offset;
    if(index<9) {
        // The centre must be visible before the diffraction pattern can contribute.
        bool tip=index==8;
        p=tip ? vec3(206.12,0.,0.) : index<4 ? jaw(id) : wing(id);
        float phase=tip?.89:index<4?.035:.124;
        float crest=max(peak(phase,160.),ignition(phase));
        float beat=train(phase,46.);
        float flicker=.5+.5*sin(3.*TAU*uCycle+float(id));
        float gain=.38+.26*flicker+.57*beat+1.28*crest;
        float size=(tip?13.:5.9)*(.84+.41*gain);
        float r=clamp(size*uPixels,5.,max(6.,uResolution.y*.24));
        vec3 clip=projectPoint(p);
        vec2 at=clip.xy*.5+.5;
        float surface=textureLod(tDepth,at,0.).r;
        if (clip.z*.5+.5>surface+.002 || any(lessThan(at,vec2(0.))) ||
            any(greaterThan(at,vec2(1.)))) gain=0.;
        offset=corner*r;
        local=corner;
        tint=(tip?vec3(.34,.79,1.):vec3(.14,.63,1.))*gain;
        footprint=r;
        style=tip?3:2;
    } else {
        // Each point has a stable 3D route and speed. Its head and tail are projected
        // separately. The envelope approaches zero before the route restarts.
        float seed=float(index);
        float a=hash(seed), b=hash(seed+35.), c=hash(seed+57.);
        float t=fract(hash(seed+223.)+uCycle*(2.+floor(a*4.)));
        float gate=smoothstep(0.,.14,t)*smoothstep(0.,.18,1.-t);
        vec3 scatter=vec3(hash(seed+13.),hash(seed+68.),hash(seed+97.))*2.-1.;
        bool bow=index>=289;
        vec3 prev;
        if(bow) {
            p=lance(t,id,b*3.);
            prev=lance(t-.025,id,b*3.);
            p+=scatter*(1.-t)*15.;
            prev+=scatter*(1.025-t)*15.;
        } else {
            float branch=b*4.;
            p=bridge(t,id,branch);
            prev=bridge(t-.026,id,branch);
            p+=scatter*(.9+8.*c)*gate;
            prev+=scatter*(.9+8.*c)*gate;
            p.yz*=max(1.,19.6/length(p.yz));
        }
        vec2 dp=plane(p-prev);
        float speed=length(dp);
        vec2 dir=speed>.001 ? dp/speed : vec2(1.,0.);
        float sigma=(.035+.117*c*c)*uPixels;
        float width=max(.52,sigma);
        float len=width*1.5+min(speed,3.6)*uPixels*(.13+.55*a*a);
        offset=dir*corner.x*len+vec2(-dir.y,dir.x)*corner.y*(2.5*width);
        local=corner;
        float arrival=bow ? mix(.46,.89,t) : mix(.035,.124,t);
        float strength=(.31+1.06*c*c)*(1.+peak(arrival,64.)+1.2*ignition(arrival));
        tint=(c>.72?amber:mix(ice,white,b))*strength*gate*min(1.,sigma/width);
        footprint=width;
        style=1;
    }
    vec3 clip=projectPoint(p);
    gl_Position=vec4(clip.xy+offset*2./uResolution,clip.z,1.);
}

void main() {
    if(uKind==0) ribbon(); else sprite();
}
