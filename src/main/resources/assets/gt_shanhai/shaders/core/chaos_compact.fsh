#version 150

#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>

uniform mat4 LocalToClip, ClipToLocal;
uniform vec2 Viewport, CopyUv;
uniform vec4 CopyRect, CompactOrigin, CompactState, SpinTilt, KerrParams, DiskParams;
uniform float PocketRadius, DiskFlux[128];
uniform int HasSceneDepth, CompactKind, CompactSteps, Jet;
uniform sampler2D SceneDepth, PocketColor;
uniform float DetailOpacity;
uniform vec4 InternalWindow;
out vec4 fragColor;

float bell(float x) { return exp(-x*x); }
float sceneLimit(vec2 pixel,vec3 start,vec3 ray) {
    if(HasSceneDepth==0) return 1e6;
    float z=texture(SceneDepth,pocketCopyUv(pixel,CopyRect,CopyUv,textureSize(SceneDepth,0))).r;
    return z<1.0 ? dot(pocketUnproject(ClipToLocal,pixel*(2.0/Viewport)-1.0,2.0*z-1.0)-start,ray) : 1e6;
}

// Page–Thorne zero-torque profile is sampled on the same sqrt-radius grid as the installation renderer.
float thermal(float r) {
    float u=sqrt(clamp((r-KerrParams.z)/(KerrParams.w-KerrParams.z),0.0,1.0))*127.0;
    int i=min(126,int(u));
    return sqrt(max(0.0,mix(DiskFlux[i],DiskFlux[i+1],u-float(i))/max(.000001,DiskParams.z)));
}

void diskSegment(vec3 a,vec3 b,vec3 dir,float time,inout vec3 light,inout float transmission) {
    float ds=length(b-a);
    bool crossPlane=a.y*b.y<=0.0;
    float t=crossPlane ? clamp(a.y/(a.y-b.y+.000001),0.0,1.0) : .5;
    vec3 p=mix(a,b,t);
    float r=length(p.xz);
    if(r<KerrParams.z || r>KerrParams.w) return;
    float h=.085*r+.16, v=p.y/h;
    if(abs(v)>3.4) return;
    float phi=atan(p.z,p.x);
    float omega=1.0/(r*sqrt(r)+KerrParams.x);
    float material=phi-chaosPhase(CompactState.x,18.0*omega)-CompactState.y;
    float flow=noise(vec3(r*.54,cos(material)*3.3,sin(material)*3.3));
    float shear=sin(3.0*material-.61*r+4.6*flow);
    float strat=sin(1.43*r+3.5*flow+1.8*shear+.56*sin(7.0*material-.92*r));
    float knots=noise(vec3(log(r)*8.3,2.3*cos(material),2.3*sin(material)));
    float filaments=bell(2.1*strat)*(.37+.63*knots);
    float edge=(1.0-smoothstep(.70*KerrParams.w,KerrParams.w,r))*smoothstep(KerrParams.z,KerrParams.z+.55,r);
    float path=crossPlane ? min(ds,1.77*h/max(.03,abs(dir.y))) : ds*bell(v);
    float optical=path*edge*(.39+.86*knots+.65*filaments)*3.5/r;
    float opacity=1.0-exp(-optical);
    float approach=(p.x*dir.z-p.z*dir.x)/r;
    float doppler=clamp(1.0+.68*approach/sqrt(max(1.0,r*.19)),.44,1.67);
    float temp=thermal(r), heat=clamp(temp*doppler*.94,0.0,1.3);
    vec3 spectrum=mix(vec3(.63,.073,.018),vec3(1.0,.50,.17),smoothstep(.15,.76,heat));
    spectrum=mix(spectrum,vec3(1.0,.94,.76),smoothstep(.72,1.26,heat));
    light+=transmission*opacity*spectrum*(.14+2.3*temp*temp)*doppler*(.73+.73*filaments);
    transmission*=1.0-opacity;
}

vec4 kerr(vec3 o,vec3 d,vec2 range,vec3 start,vec3 ray,float limit,vec2 uv) {
    // Spatial units are GM/c². The critical contour uses the two equatorial spherical photon orbits.
    float nearest=-dot(o,d);
    vec3 offset=o+nearest*d;
    vec3 horizontal=cross(vec3(0,1,0),d);
    float si=length(horizontal);
    horizontal=si>.0001 ? horizontal/si : vec3(1,0,0);
    vec3 vertical=normalize(cross(d,horizontal));
    float x=dot(offset,horizontal), y=dot(offset,vertical);
    float halfWidth=.5*(DiskParams.x-DiskParams.y);
    float shift=.5*(DiskParams.x+DiskParams.y)*si;
    float scale=mix(5.19615,halfWidth,si*si);
    float shadow=length(vec2((x-shift)/scale,y/5.19615));
    bool captured=shadow<1.0 && nearest>=range.x && nearest<range.y;
    float time=chaosPhase(CompactState.x,.89)+CompactState.y;
    vec3 p=o+d*range.x, dir=d, light=vec3(0);
    float transmission=1.0, distance=range.x;
    for(int i=0;i<96;i++) {
        if(i>=CompactSteps || transmission<.004 || distance>=range.y) break;
        float r=length(p);
        if(r<KerrParams.y*1.04 || (captured && distance>=nearest)) { transmission=0.0; break; }
        float ds=min(range.y-distance,clamp(r*.22,.34,3.3)*52.0/float(CompactSteps));
        if(captured) ds=min(ds,max(.02,nearest-distance));
        vec3 radial=p/max(r,.001);
        vec3 transverse=radial-dir*dot(radial,dir);
        vec3 dragging=cross(vec3(0,1,0),dir);
        vec3 bend=-1.74*transverse/(r*r)+dragging*(1.34*KerrParams.x/(r*r*r));
        vec3 next=normalize(dir+ds*bend);
        vec3 after=p+normalize(dir+next)*ds;
        diskSegment(p,after,dir,time,light,transmission);
        if(Jet!=0 && abs(p.y)>2.6) {
            float h=abs(p.y), width=.42+.045*h;
            float column=bell(length(p.xz)/width)*(1.0-smoothstep(18.0,36.0,h));
            float knot=.38+.62*bell(1.9*sin(.83*h-time));
            light+=transmission*ds*column*knot*vec3(.17,.43,.86);
        }
        p=after; dir=next; distance+=ds;
        if(length(p)>length(o+d*range.x)+1.0 && dot(p,dir)>0.0) break;
    }
    if(captured) transmission=0.0;
    if(!captured && shadow>1.0 && shadow<2.15) {
        // Strong-deflection branch of the far disk. Grazing views expose a separate upper and lower image.
        float angle=atan(y,x-shift), height=abs(sin(angle));
        float delta=shadow-1.0;
        float deflection=-log(max(.006,delta))+.40;
        float target=mix(1.8,1.12,si*height)+.32*sign(y)*si;
        float discCoord=(deflection-target)/(.42+.30*si);
        float image=bell(discCoord*1.9)*smoothstep(.07,.53,si)*(.18+.82*height);
        float farR=mix(KerrParams.z+.7,KerrParams.w*.8,clamp(.49+.48*discCoord,0.0,1.0));
        float heat=thermal(farR);
        float streak=.56+.44*noise(vec3(6.0*angle,farR*.42,time*.21));
        float approach=.62+.38*cos(angle);
        vec3 col=mix(vec3(.91,.29,.08),vec3(1.0,.86,.62),heat*approach);
        light+=transmission*image*col*(.66+1.65*heat)*streak*(.54+.90*approach);
        transmission*=1.0-.78*image;
    }
    float footprint=max(.012,.85*fwidth(shadow));
    float arc=bell((shadow-1.028)/max(.022,footprint));
    float hotSide=.52+.48*dot(normalize(offset+vec3(.001)),horizontal);
    light+=transmission*arc*(.21+.84*hotSide)*vec3(1.0,.74,.44);
    if (DiskParams.w <= 0.0) return vec4(light*CompactState.w, 1.0-transmission);
    vec4 field=texelFetch(PocketColor,ivec2(gl_FragCoord.xy),0);
    vec4 projected=LocalToClip*vec4(CompactOrigin.xyz,1);
    if(DiskParams.w>0.0 && projected.w>0.0 && !captured && nearest>0.0 && shadow<4.0) {
        vec2 delta=uv-(.5+.5*projected.xy/projected.w);
        float bend=(1.0-smoothstep(1.04,4.0,shadow))*.79/max(1.0,shadow*shadow);
        vec2 donor=uv-DiskParams.w*bend*delta;
        vec2 donorPixel = donor * Viewport;
        if(all(greaterThanEqual(donorPixel, InternalWindow.xy)) && all(lessThanEqual(donorPixel, InternalWindow.zw))) {
            vec3 a=pocketUnproject(ClipToLocal,2.0*donor-1.0,-1.0);
            vec3 v=normalize(pocketUnproject(ClipToLocal,2.0*donor-1.0,.5)-a);
            float chord; vec2 inside=pocketSurfaces(a,v,PocketRadius,chord);
            if(chord>0.0 && inside.y>max(0.0,inside.x) && sceneLimit(donor*Viewport,a,v)>=inside.y)
                field=texture(PocketColor,donor);
        }
    }
    return vec4(light*CompactState.w+transmission*field.rgb,1.0-transmission+transmission*field.a);
}

float dipoleTube(vec3 o,vec3 d,vec2 span,vec3 axis,vec3 meridian,float L,float phase) {
    float foot=asin(inversesqrt(L)), edge=3.14159265-foot;
    vec3 a=axis*cos(foot)+meridian*sin(foot);
    float strongest=0.0;
    for(int i=1;i<=14;i++) {
        float angle=mix(foot,edge,float(i)/14.0);
        float s=sin(angle);
        vec3 b=(axis*cos(angle)+meridian*s)*(L*s*s);
        vec3 off=a-o, seg=b-a;
        vec3 ortho=off-d*dot(off,d), tangent=seg-d*dot(seg,d);
        float u=clamp(-dot(ortho,tangent)/max(.00001,dot(tangent,tangent)),0.0,1.0);
        float t=dot(off+u*seg,d);
        if(t>=span.x && t<span.y) {
            float dist=length(ortho+u*tangent), width=.025+.007*L;
            float pulse=.66+.34*bell(1.7*sin(3.6*angle-phase));
            strongest=max(strongest,(bell(dist/width)+.20*bell(dist/(width*2.9)))*pulse);
        }
        a=b;
    }
    return strongest;
}

vec4 magnetic(vec3 o,vec3 d,vec2 range) {
    float spin=chaosPhase(CompactState.x,CompactState.z)+CompactState.y;
    vec3 axis=vec3(sin(SpinTilt.w)*cos(spin),cos(SpinTilt.w),sin(SpinTilt.w)*sin(spin));
    vec3 east=normalize(cross(axis,vec3(0,0,1))), north=cross(axis,east);
    float chord; vec2 solid=pocketSurfaces(o,d,1.0,chord);
    float hit=solid.x>=range.x ? solid.x : solid.y;
    bool surface=chord>0.0 && hit>=range.x && hit<range.y;
    if(surface) range.y=hit;
    vec3 light=vec3(0);
    float ds=(range.y-range.x)/float(CompactSteps);
    bool magnetar=CompactKind==2, pulsar=CompactKind==3;
    vec3 polarColor=magnetar ? vec3(.80,.30,.96) : vec3(.30,.73,1.0);
    vec3 arcColor=magnetar ? vec3(.73,.31,1.0) : vec3(.19,.45,.89);
    float event=pow(max(0.0,sin(chaosPhase(CompactState.x,.39)+CompactState.y)),12.0);
    for(int i=0;i<96;i++) {
        if(i>=CompactSteps) break;
        vec3 p=o+d*(range.x+(float(i)+.5)*ds);
        float r=length(p), h=dot(p,axis), rho=length(p-axis*h);
        if(r<.97) continue;
        float width=(pulsar?.048:.078)+abs(h)*(pulsar?.051:.072);
        float beam=(1.40*bell(rho/(width*.48))+.28*bell(rho/(width*1.48)))
                *smoothstep(.88,1.15,abs(h))*(1.0-smoothstep(4.2,6.25,abs(h)));
        float alignment=abs(dot(axis,d));
        float sweep=pulsar ? .34+1.72*pow(alignment,18.0) : .65+.35*pow(alignment,5.0);
        float waves=.50+.50*bell(1.6*sin(abs(h)*4.6-spin*1.8));
        float glow=exp(-max(0.0,r-1.0)*5.1);
        light+=ds*(polarColor*beam*sweep*waves*(pulsar?2.6:1.43)
               +polarColor*glow*.095);
    }
    // Finite-thickness dipole flux tubes are intersected as 3D curve segments, including occultation by the star.
    for(int i=0;i<6;i++) {
        float az=float(i)*2.399963+CompactState.y+.18*sin(spin+float(i));
        vec3 meridian=east*cos(az)+north*sin(az);
        float L=1.45+.32*float(i)+.12*sin(1.7*float(i)+CompactState.y);
        float tube=dipoleTube(o,d,range,axis,meridian,L,spin+float(i));
        light+=mix(arcColor,vec3(.76,.88,1.0),.14*float(i))*tube*(magnetar?.74:.27)*(1.0+event*.83);
    }
    if(surface) {
        vec3 n=normalize(o+d*hit);
        float latitude=dot(n,axis), cap=pow(abs(latitude),19.0);
        float fault=noise(n*11.0+vec3(sin(spin),0,cos(spin))*.16);
        float plate=bell((fault-.52)/.030);
        float mu=abs(dot(n,d));
        vec3 crust=mix(vec3(.14,.36,.62),vec3(.83,.92,1.0),.57+.26*fault);
        if(magnetar) crust=mix(vec3(.17,.047,.24),vec3(.91,.44,.37),smoothstep(.24,.74,fault));
        light+=crust*(.31+.77*mu)*(1.0+.71*plate)+polarColor*cap*(1.65+2.2*event);
    }
    return vec4(light*CompactState.w,surface ? clamp(CompactState.w,0.0,1.0) : 0.0);
}

void main() {
    vec2 uv=gl_FragCoord.xy/Viewport, ndc=2.0*uv-1.0;
    vec3 start=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-start);
    float chord; vec2 pocket=pocketSurfaces(start,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float limit=min(pocket.y,sceneLimit(gl_FragCoord.xy,start,ray));
    vec3 y=normalize(SpinTilt.xyz);
    vec3 x=abs(y.z)<.95 ? normalize(cross(vec3(0,0,1),y)) : normalize(cross(vec3(0,1,0),y));
    mat3 rotation=transpose(mat3(x,y,cross(x,y)));
    float unit=CompactKind==0 ? CompactOrigin.w/KerrParams.w : CompactOrigin.w;
    float radius=CompactKind==0 ? (Jet==1 ? 39.0 : 23.0) : 6.25;
    vec3 o=rotation*(start-CompactOrigin.xyz)/unit, d=rotation*ray;
    vec2 range=pocketSurfaces(o,d,radius,chord);
    range=vec2(max(max(0.0,pocket.x/unit),range.x),min(limit/unit,range.y));
    if(chord<=0.0 || range.y<=range.x) discard;
    gl_FragDepth=pocketDepth(LocalToClip,start+ray*(unit*range.x));
    if (CompactKind == 0) {
        vec4 optical = kerr(o,d,range,start,ray,limit,uv);
        if (DiskParams.w > 0.0) fragColor = mix(texelFetch(PocketColor, ivec2(gl_FragCoord.xy), 0), optical, DetailOpacity);
        else fragColor = DetailOpacity * optical;
    } else fragColor = DetailOpacity * magnetic(o,d,range);
}
