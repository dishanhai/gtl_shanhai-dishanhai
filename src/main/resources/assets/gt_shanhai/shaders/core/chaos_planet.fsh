#version 150
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>
uniform sampler2D SceneDepth;
uniform mat4 LocalToClip,ClipToLocal;
uniform vec2 Viewport,CopyUv;
uniform vec4 CopyRect,Body,PlanetState;
uniform vec3 SpinAxis,Sun;
uniform float PocketRadius;
uniform int HasSceneDepth,Kind,RingSteps;
uniform float DetailOpacity;
out vec4 fragColor;
const int GAS=0,RINGED=1,LAVA=2,ICE=3,LAND=4;

vec2 span(vec3 o,vec3 d,float radius) {
    float bb=dot(o,d),q=radius*radius-dot(cross(o,d),cross(o,d));
    if(q<0.0) return vec2(1e5,-1e5);
    return vec2(-bb-sqrt(q),-bb+sqrt(q));
}

float fractal(vec3 p) {
    float a=noise(p);
    p=p.yzx*2.19+vec3(4.3,1.9,-3.7);
    return .58*a+.28*noise(p)+.14*noise(p.zxy*2.43+1.6);
}

float ringDensity(float r) {
    float main=smoothstep(1.24,1.36,r)*(1.0-smoothstep(2.05,2.17,r));
    float gap=smoothstep(.011,.038,abs(r-1.79))*smoothstep(.006,.019,abs(r-1.97));
    float bands=.50+.21*cos(42.0*r+PlanetState.y)+.16*cos(106.2*r)+.09*sin(189.0*r);
    return main*gap*bands;
}

vec3 surface(vec3 n,vec3 ray,vec3 sun,float spin,out vec3 hot) {
    vec3 q=n; q.xz=mat2(cos(spin),-sin(spin),sin(spin),cos(spin))*q.xz;
    vec3 offset=PlanetState.y*vec3(.77,1.31,.92);
    float coarse=fractal(q*3.35+offset),rough=fractal(q*12.7+offset+.82*coarse);
    float mu=clamp(dot(n,sun),0.0,1.0);
    float ocean=0.0; vec3 base=vec3(0.0); hot=vec3(0.0);
    if(Kind==GAS || Kind==RINGED) {
        float lat=asin(clamp(q.y,-.9999,.9999));
        float lon=atan(q.z,q.x);
        vec2 oval=vec2(atan(sin(lon-.37),cos(lon-.37))*.77,(lat+.23)*2.25);
        float eye=dot(oval,oval);
        float swirl=exp(-eye*8.7);
        float phase=lat*(Kind==GAS?24.0:34.0)+2.8*(rough-.5)+.88*sin(2.0*lon+4.0*lat);
        phase+=2.5*swirl*sin(atan(oval.y,oval.x+.0001)+8.3*sqrt(eye));
        float broad=.5+.5*sin(phase+.49*sin(.49*phase));
        float stripe=.79*broad+.21*(.5+.5*sin(3.4*phase+4.0*rough));
        float plume=smoothstep(.53,.77,rough+.17*sin(2.7*phase+1.5*coarse));
        if(Kind==GAS) base=mix(vec3(.19,.074,.039),vec3(.87,.70,.49),stripe);
        else base=mix(vec3(.22,.24,.23),vec3(.79,.73,.52),stripe*.69+.18);
        base=mix(base,vec3(.85,.83,.74),.61*plume);
        float vortex=exp(-eye*15.0)*(.47+.53*pow(.5+.5*cos(24.0*sqrt(eye)-atan(oval.y,oval.x+.0001)),3.0));
        base=mix(base,Kind==GAS?vec3(.62,.13,.044):vec3(.36,.41,.40),.95*vortex);
    } else if(Kind==LAVA) {
        vec3 warp=q*4.1+offset+vec3(rough,coarse,rough)*.84;
        float plate=fractal(warp); float channel=abs(plate-.507+.071*sin(7.0*q.x-5.0*q.z));
        float cracks=exp(-pow(channel/(.014+.007*rough),2.0));
        float lava=smoothstep(.50,.72,coarse)*smoothstep(.44,.69,rough);
        base=mix(vec3(.036,.032,.039),vec3(.21,.14,.10),rough);
        hot=vec3(1.0,.20,.016)*(.92*cracks+.91*lava)+vec3(1.0,.75,.22)*cracks*cracks*.57;
    } else if(Kind==ICE) {
        float split=abs(fractal(q.yzx*6.1+offset+1.8*coarse)-.50);
        float fissure=exp(-pow(split/.018,2.0));
        base=mix(vec3(.17,.34,.48),vec3(.78,.90,.96),smoothstep(.29,.74,.62*coarse+.38*rough));
        base=mix(base,vec3(.040,.16,.23),.67*fissure);
        base+=.12*smoothstep(.58,.79,rough);
    } else {
        float height=.79*coarse+.21*rough+.10*sin(3.7*q.x+2.2*q.z);
        ocean=1.0-smoothstep(.478,.493,height);
        vec3 terrain=mix(vec3(.16,.23,.090),vec3(.49,.35,.19),smoothstep(.45,.69,rough));
        base=mix(terrain,mix(vec3(.022,.098,.22),vec3(.033,.25,.30),smoothstep(.37,.49,height)),ocean);
        float cap=smoothstep(.79,.94,abs(q.y)+.23*(rough-.48)+.074*sin(5.0*atan(q.z,q.x+.0001)));
        base=mix(base,mix(vec3(.49,.63,.69),vec3(.83,.89,.90),rough),cap);
        float cloud=fractal(q.zxy*5.4+offset+vec3(.18*sin(spin*.49),.09*cos(spin),.17*coarse));
        base=mix(base,vec3(.88,.90,.92),smoothstep(.57,.735,cloud)*.86);
        hot+=vec3(.87,.79,.62)*.54*ocean*pow(max(0.0,dot(reflect(-sun,n),-ray)),49.0);
    }
    float shade=.045+.94*mu;
    if(Kind==RINGED && abs(sun.y)>.0001) {
        float t=-n.y/sun.y;
        if(t>0.0) shade*=1.0-.77*ringDensity(length((n+t*sun).xz));
    }
    return base*shade+hot;
}

void main() {
    vec2 ndc=2.0*gl_FragCoord.xy/Viewport-1.0;
    vec3 start=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-start);
    float chord; vec2 domain=pocketSurfaces(start,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float worldEnd=domain.y;
    if(HasSceneDepth!=0) {
        float depth=texture(SceneDepth,pocketCopyUv(gl_FragCoord.xy,CopyRect,CopyUv,textureSize(SceneDepth,0))).r;
        if(depth<1.0) worldEnd=min(worldEnd,dot(pocketUnproject(ClipToLocal,ndc,2.0*depth-1.0)-start,ray));
    }
    vec3 up=normalize(SpinAxis);
    vec3 east=normalize(cross(abs(up.z)>.91?vec3(0,1,0):vec3(0,0,1),up));
    mat3 toBody=transpose(mat3(east,up,cross(east,up)));
    vec3 o=toBody*(start-Body.xyz)/Body.w,d=toBody*ray,sun=normalize(toBody*Sun);
    vec2 shell=span(o,d,Kind==RINGED?2.18:1.11), solid=span(o,d,1.0);
    float lo=max(max(0.0,domain.x/Body.w),shell.x),hi=min(shell.y,worldEnd/Body.w);
    if(hi<=lo) discard;
    float hit=solid.x>=lo?solid.x:solid.y;
    bool hasBody=hit>=lo && hit<=hi && solid.x<=solid.y;
    float stop=hasBody?hit:hi,first=hasBody?hit:hi;
    float spin=chaosPhase(PlanetState.x,Kind==GAS || Kind==RINGED?.21:.09)+PlanetState.y;
    vec3 light=vec3(0); float trans=1.0;
    if(Kind==RINGED) {
        float baseY=abs(d.y)>.00001?d.y:(d.y>=0.0?.00001:-.00001);
        float a=(-.023-o.y)/baseY,b=(.023-o.y)/baseY;
        float t0=max(lo,min(a,b)),t1=min(stop,max(a,b));
        if(t1>t0) {
            float step=(t1-t0)/float(RingSteps);
            for(int i=0;i<40;i++) {
                if(i>=RingSteps || trans<.016) break;
                float t=t0+(float(i)+.5)*step;
                vec3 p=o+t*d; float r=length(p.xz),density=ringDensity(r)*exp(-pow(p.y/.011,2.0));
                if(density<.003) continue;
                first=min(first,t);
                float a=1.0-exp(-density*step*103.0);
                vec3 tint=mix(vec3(.49,.38,.26),vec3(.89,.83,.65),.50+.37*cos(36.0*r)+.12*sin(87.0*r));
                float shadow=span(p,sun,1.0).x;
                if(shadow>0.0 && shadow<10.0) tint*=.18;
                light+=trans*a*tint*(.26+.74*sqrt(abs(sun.y)));trans*=1.0-a;
            }
        }
    }
    vec2 air=span(o,d,Kind==LAND||Kind==ICE?1.039:1.068);
    float airPath=max(0.0,min(stop,air.y)-max(lo,air.x));
    if(airPath>0.0) {
        vec3 n=normalize(o+d*(.5*(max(lo,air.x)+min(stop,air.y))));
        float inscatter=(1.0-exp(-airPath*(Kind==LAVA?.28:.63)))*(.17+.83*smoothstep(-.32,.69,dot(n,sun)));
        vec3 atmosphere=Kind==LAVA?vec3(.72,.24,.051):Kind==GAS||Kind==RINGED?vec3(.72,.65,.49):vec3(.22,.49,.85);
        light+=trans*atmosphere*inscatter;trans*=1.0-.55*inscatter;
        first=min(first,max(lo,air.x));
    }
    if(hasBody) {
        vec3 hot;
        light+=trans*surface(normalize(o+hit*d),d,sun,spin,hot);
        trans=0.0;
    }
    if(trans>.9999) discard;
    gl_FragDepth=pocketDepth(LocalToClip,start+ray*(first*Body.w));
    fragColor=DetailOpacity*vec4(light*PlanetState.z,1.0-trans);
}
