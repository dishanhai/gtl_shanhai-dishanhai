#version 150

#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_plasma_field.glsl>

uniform sampler2D SceneDepth;
uniform mat4 LocalToClip, ClipToLocal;
uniform vec4 CopyRect, StarCenter, StarState;
uniform vec2 CopyUv, Viewport;
uniform int HasSceneDepth, StarKind, CoronaSteps;
uniform float GenesisActivity;
uniform float PocketRadius;
uniform float DetailOpacity;
out vec4 fragColor;

const int RED_DWARF=0, SUN=1, BLUE=2, GIANT=3, SUPERGIANT=4, WHITE_DWARF=5, BLUE_WHITE=6;
const vec3 red=vec3(.91,.13,.025), amber=vec3(1.0,.49,.13);
const vec3 gold=vec3(1.0,.78,.42), ice=vec3(.43,.65,1.0);

float pulse(float x) { return exp(-x*x); }

vec3 localDirection(vec3 p, float a) {
    float c=cos(a),s=sin(a); p.xz=mat2(c,-s,s,c)*p.xz; return p;
}

float signedSurface(vec3 p, float phase) {
    float r=length(p);
    return r-1.0-stellarShape(p/max(r,.0001),phase,.095);
}

float supergiantSurface(vec3 o, vec3 d, vec2 envelope, float phase, float nearPlane) {
    float start=max(nearPlane,envelope.x), mid=clamp(-dot(o,d),start,envelope.y);
    if(envelope.y<=start) return -1.0;
    bool inside=signedSurface(o+d*start,phase)<0.0;
    float lo=inside ? mid : start, hi=inside ? envelope.y : mid;
    if(!inside && signedSurface(o+d*hi,phase)>0.0) return -1.0;
    for(int i=0;i<8;++i) {
        float t=.5*(lo+hi);
        if ((signedSurface(o+d*t,phase)>0.0) == !inside) lo=t; else hi=t;
    }
    return .5*(lo+hi);
}

vec3 spectrum(float heat) {
    if(StarKind==RED_DWARF) return mix(vec3(.50,.018,.007),vec3(1.0,.33,.085),heat);
    if(StarKind==SUN) return mix(vec3(.85,.33,.085),vec3(1.0,.89,.63),heat);
    if(StarKind==BLUE) return mix(vec3(.10,.29,.96),vec3(.70,.87,1.0),heat);
    if(StarKind==BLUE_WHITE) return mix(vec3(.33,.56,.96),vec3(.96,.97,1.0),heat);
    if(StarKind==GIANT) return mix(vec3(.46,.044,.012),vec3(1.0,.48,.15),heat);
    if(StarKind==SUPERGIANT) return mix(vec3(.31,.015,.006),vec3(1.0,.57,.23),heat);
    return mix(vec3(.38,.61,1.0),vec3(.91,.95,1.0),heat);
}

vec3 photosphere(vec3 n, vec3 d, float slow, float fast, float footprint) {
    // Latitude shear must return to the same longitude when the orbital clock wraps.
    float spin=slow-.19*n.y*n.y*(StarState.y+sin(slow-StarState.y));
    vec3 p=localDirection(n,spin);
    vec3 clock=vec3(sin(slow),cos(fast),sin(fast-slow));
    float mu=abs(dot(n,d)), limb=1.0-mu;
    if(StarKind==WHITE_DWARF) {
        float lat=dot(p,normalize(vec3(.36,.55,.75)));
        float pole=pow(abs(lat),11.0);
        float fields=stellarNoise(p*4.6+clock*.16);
        float bands=.5+.5*sin(lat*27.0+1.5*fields);
        float cap=pulse((abs(lat)-.91+.025*fields)/.045);
        vec3 continuum=mix(vec3(.32,.53,.94),vec3(.92,.96,1.0),.28+.66*mu);
        return continuum*(.66+.53*mu+.32*pole+.11*cap+.04*bands+.035*fields)
             * (1.0-.65*limb*limb);
    }
    float scale=StarKind==RED_DWARF ? 25.0 : StarKind==BLUE_WHITE ? 18.0 : StarKind==SUN ? 15.0 : StarKind==BLUE ? 10.0 :
                StarKind==GIANT ? 5.8 : 3.2;
    vec4 field=stellarSimplex(p*2.75+clock*.24);
    vec3 advected=p+.044*cross(field.yzw,normalize(vec3(.31,.84,.25)));
    vec3 q=advected*scale+clock*.28;
    float band=stellarBand(footprint*scale), lane=.57;
    if(band>.012) {
        vec2 cell=stellarCells(q,clock);
        lane=mix(.57,smoothstep(.018,.27,cell.y-cell.x),band);
    }
    float detail=stellarFbm(q*.6,clock*.42,footprint*scale*.6);
    float grain=stellarNoise(q*2.4-clock*.27)*stellarBand(footprint*scale*2.4);
    float convection=clamp(.36+.56*lane+.24*detail+.24*field.x+.12*grain,0.0,1.0);
    float latitude=abs(p.y);
    float spotField=stellarNoise(p*(StarKind==SUPERGIANT ? 2.3 : 5.6)+.8*clock);
    float spots=smoothstep(.27,.55,spotField)*(1.0-smoothstep(.36,.78,latitude));
    float activity=.12+.79*convection;
    if(StarKind==RED_DWARF) activity*=1.0-.71*spots;
    else if(StarKind==SUN) activity*=1.0-.84*spots;
    else if(StarKind==BLUE) {
        float polar=pow(latitude,2.1);
        activity=.35+.37*convection+.31*polar+.10*sin(15.0*p.y+2.4*detail+fast);
    } else if(StarKind==BLUE_WHITE) {
        float shear=.5+.5*sin(8.2*p.y+2.7*detail+fast);
        activity=(.27+.60*convection+.12*shear)*(1.0-.36*spots);
    } else {
        float hotCell=smoothstep(-.48,.58,field.x+.47*detail+.19*grain);
        float broken=smoothstep(.16,.55,-field.x+spotField*.30);
        activity=(.22+.52*hotCell+.34*convection)*(1.0-(StarKind==SUPERGIANT ? .72 : .53)*broken);
    }
    float facula=.23*pulse((spotField-.27)/.085)*limb;
    float flux=(StarKind==BLUE ? 1.35 : StarKind==BLUE_WHITE ? 1.16 : .98)*(.25+1.44*activity*activity+facula);
    float edge=StarKind==BLUE ? .52 : StarKind==GIANT || StarKind==SUPERGIANT ? .77 : .66;
    return spectrum(clamp(activity+.08*facula,0.0,1.0))*flux*(1.0-edge*limb+.11*limb*(1.0-limb));
}

float prominence(vec3 p, vec3 foot, vec3 tangent, float span, float lift, float time) {
    tangent=normalize(tangent-dot(tangent,foot)*foot);
    float along=dot(p,tangent), u=along/span;
    if(abs(u)>1.12) return 0.0;
    float across=dot(p,cross(foot,tangent));
    float h=dot(p,foot)-sqrt(max(.001,1.0-along*along));
    float shape=lift*(1.0-u*u);
    float strand=.016+.008*(.5+.5*sin(3.3*u+time));
    float fold=.019*sin(6.8*u-time);
    float arc=pulse(length(vec2(h-shape,across-fold))/strand);
    arc+=.48*pulse(length(vec2(h-shape-.023,across+fold+.012))/(strand*.66));
    return arc*(.52+.48*pulse(1.5*sin(4.6*u-time)));
}

vec3 atmosphere(vec3 point, float slow, float fast, float flareCycle, out float alpha) {
    float radius=length(point), h=max(0.0,radius-1.0);
    vec3 n=point/max(radius,.0001);
    float scale=StarKind==WHITE_DWARF ? .018 : StarKind==RED_DWARF ? .083 :
                StarKind==SUN ? .13 : StarKind==BLUE ? .31 : StarKind==BLUE_WHITE ? .115 : StarKind==GIANT ? .19 : .28;
    vec3 p=localDirection(point,slow);
    float folded=sin(8.0*atan(p.z,p.x)+3.0*p.y+1.3*sin(5.0*p.y+slow));
    float lane=.25+.75*pulse(2.8*folded);
    float hot=exp(-h/scale);
    float chromosphere=pulse((radius-1.019)/.020);
    float plumes=hot*(.11+.66*lane)*(.55+.45*sin(6.0*p.y+fast-h*4.5));
    vec3 color=StarKind==BLUE || StarKind==WHITE_DWARF ? ice :
               StarKind==BLUE_WHITE ? vec3(.64,.77,1.0) : (StarKind==SUN ? gold : red);
    vec3 emission=color*(.75*chromosphere+plumes);
    if(StarKind==BLUE) {
        float wind=pow(abs(dot(n,normalize(vec3(.19,.92,.33)))),4.0);
        emission+=vec3(.10,.34,1.0)*wind*exp(-h/.42)*(.32+lane);
    } else if(StarKind==BLUE_WHITE) {
        float loops=prominence(p,normalize(vec3(.56,.67,.48)),vec3(-.62,.15,.76),.31,.16,fast);
        emission+=vec3(.73,.85,1.0)*loops*(1.18+.44*GenesisActivity);
    } else if(StarKind!=WHITE_DWARF) {
        float lift=StarKind==RED_DWARF ? .40 : StarKind==SUPERGIANT ? .34 : .25;
        float loops=prominence(p,normalize(vec3(.89,.44,.13)),vec3(-.20,.61,.75),.39,lift,fast);
        loops+=prominence(p,normalize(vec3(-.34,-.22,.91)),vec3(.91,-.2,.17),.29,lift*.8,fast+2.4);
        float flare=(StarKind==RED_DWARF ? 4.0 : 2.5)*(.44+.56*pulse(1.7*sin(flareCycle)));
        emission+=mix(amber,vec3(1.0,.83,.65),loops*.5)*loops*flare*(1.0+.68*GenesisActivity);
    }
    float reach=StarKind==WHITE_DWARF ? 1.13 : StarKind==BLUE ? 2.0 : 1.75;
    float taper=1.0-smoothstep(mix(1.0,reach,.62),reach,radius);
    alpha=(.35*chromosphere+.19*plumes)*taper;
    return max(emission,vec3(0.0))*taper;
}

void main() {
    vec2 pixel=gl_FragCoord.xy, ndc=pixel*(2.0/Viewport)-1.0;
    vec3 origin=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-origin);
    vec3 o=(origin-StarCenter.xyz)/StarCenter.w;
    float chord;
    vec2 domain=pocketSurfaces(origin,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float maxT=domain.y/StarCenter.w;
    if(HasSceneDepth!=0) {
        vec2 uv=pocketCopyUv(pixel,CopyRect,CopyUv,textureSize(SceneDepth,0));
        float z=texture(SceneDepth,uv).r;
        if(z<1.0) maxT=min(maxT,dot(pocketUnproject(ClipToLocal,ndc,2.0*z-1.0)-origin,ray)/StarCenter.w);
    }
    float reach=StarKind==WHITE_DWARF ? 1.13 : StarKind==BLUE ? 2.0 : 1.75;
    vec2 shell=pocketSurfaces(o,ray,reach,chord);
    if(chord<=0.0) discard;
    float begin=max(max(0.0,domain.x/StarCenter.w),shell.x), end=min(shell.y,maxT);
    if(end<=begin) discard;
    float speed=StarKind==RED_DWARF ? .12 : StarKind==BLUE_WHITE ? .094 : StarKind==BLUE ? .078 : StarKind==SUPERGIANT ? .020 : .047;
    float slow=chaosPhase(StarState.x,speed)+StarState.y, fast=chaosPhase(StarState.x,speed*4.7)+StarState.y;
    float flareCycle=chaosPhase(StarState.x,speed*4.7*.56)+StarState.y*.56;
    vec2 body=pocketSurfaces(o,ray,StarKind==SUPERGIANT ? 1.12 : 1.0,chord);
    float hit=body.x>=begin ? body.x : body.y;
    if(StarKind==SUPERGIANT && chord>0.0) hit=supergiantSurface(o,ray,body,slow,begin);
    bool surface=chord>0.0 && hit>=begin && hit<end;
    if(surface) end=hit;
    gl_FragDepth=pocketDepth(LocalToClip,origin+ray*(begin*StarCenter.w));
    float stepLength=(end-begin)/float(CoronaSteps), trans=1.0;
    vec3 light=vec3(0.0);
    for(int i=0;i<40;++i) {
        if(i>=CoronaSteps) break;
        vec3 point=o+ray*(begin+(float(i)+.5)*stepLength);
        float density;
        vec3 emit=atmosphere(point,slow,fast,flareCycle,density);
        float pass=exp(-density*stepLength);
        light+=trans*emit*stepLength; trans*=pass;
    }
    if(surface) {
        vec3 n=normalize(o+ray*hit);
        light+=trans*photosphere(n,ray,slow,fast,1.0/max(1.0,StarState.w)); trans=0.0;
    }
    float coverage=smoothstep(1.25,3.5,StarState.w)*clamp(StarState.z,0.0,1.0);
    fragColor=DetailOpacity*vec4(light*coverage,(1.0-trans)*coverage);
}
