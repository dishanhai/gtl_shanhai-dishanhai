#version 150
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>
uniform sampler2D SceneDepth,PocketColor;
uniform mat4 LocalToClip,ClipToLocal;
uniform vec2 Viewport,CopyUv;
uniform vec4 Body,CopyRect,EventState,InternalWindow;
uniform vec3 SpinAxis;
uniform float PocketRadius;
uniform int Kind,Samples,HasSceneDepth;
uniform float DetailOpacity, LensStrength;
out vec4 fragColor;
float band(float x,float w){return exp(-x*x/(w*w));}
float worldLimit(vec2 pixel,vec3 o,vec3 d) {
    if(HasSceneDepth==0) return 1e6;
    float z=texture(SceneDepth,pocketCopyUv(pixel,CopyRect,CopyUv,textureSize(SceneDepth,0))).r;
    return z>=1.0?1e6:dot(pocketUnproject(ClipToLocal,pixel*2.0/Viewport-1.0,z*2.0-1.0)-o,d);
}
void main() {
    vec2 uv=gl_FragCoord.xy/Viewport,ndc=2.0*uv-1.0;
    vec3 origin=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-origin);
    float chord; vec2 domain=pocketSurfaces(origin,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float limit=min(domain.y,worldLimit(gl_FragCoord.xy,origin,ray));
    vec3 away=origin-Body.xyz;
    float along=-dot(away,ray),impact=length(cross(away,ray))/Body.w;
    if(Kind==2) {
        if(along<max(0.0,domain.x)||along>limit||impact>=1.0) discard;
        vec4 c=LocalToClip*vec4(Body.xyz,1);
        if(c.w<=.02) discard;
        vec2 radial=uv-(.5+.5*c.xy/c.w);
        float taper=1.0-smoothstep(.64,1.0,impact);
        float bending=.145*taper/(impact*impact+.031);
        vec2 donor=uv+LensStrength*(-radial*bending+vec2(radial.y,radial.x)*.13*taper);
        vec2 pixel=donor*Viewport;
        if(any(lessThan(pixel,InternalWindow.xy))||any(greaterThan(pixel,InternalWindow.zw))) discard;
        vec3 o=pocketUnproject(ClipToLocal,donor*2.0-1.0,-1.0);
        vec3 d=normalize(pocketUnproject(ClipToLocal,donor*2.0-1.0,.5)-o);
        vec2 other=pocketSurfaces(o,d,PocketRadius,chord);
        if(chord<=0.0 || worldLimit(pixel,o,d)<other.y) discard;
        gl_FragDepth=pocketDepth(LocalToClip,origin+along*ray);
        fragColor=mix(texelFetch(PocketColor,ivec2(gl_FragCoord.xy),0),texture(PocketColor,donor),DetailOpacity);return;
    }
    if(impact>=1.05) discard;
    float span=sqrt(max(0.0,1.1025-impact*impact))*Body.w;
    float lo=max(max(0.0,domain.x),along-span),hi=min(limit,along+span);
    if(hi<=lo) discard;
    vec3 axis=normalize(SpinAxis),x=normalize(cross(abs(axis.z)<.88?vec3(0,0,1):vec3(0,1,0),axis));
    mat3 local=transpose(mat3(x,axis,cross(x,axis)));
    vec3 o=local*away/Body.w,d=local*ray;
    float age=EventState.y;
    float tip=2.7-5.1*age;
    vec3 radial=vec3(cos(tip),0,sin(tip)), tangent=vec3(-radial.z,0,radial.x);
    vec3 remnantCenter=radial*(.73-.19*age)+vec3(0,.10*sin(tip+.5),0);
    vec3 remnantAxes=vec3(.094-.031*age,.10-.05*age,.12+.090*age);
    vec3 headNormal=vec3(0); bool headHit=false;
    if(Kind==0) {
        mat3 basis=mat3(radial,vec3(0,1,0),tangent);
        vec3 a=transpose(basis)*(o-remnantCenter)/remnantAxes,b=transpose(basis)*d/remnantAxes;
        float aa=dot(b,b),ab=dot(a,b),qq=ab*ab-aa*(dot(a,a)-1.0);
        if(qq>0.0) {
            float h=(-ab-sqrt(qq))/aa;
            if(h>=lo/Body.w && h<hi/Body.w) {
                headNormal=normalize(basis*((a+h*b)/remnantAxes));
                hi=h*Body.w;headHit=true;
            }
        }
    }
    float dt=(hi-lo)/(Body.w*float(Samples));
    float t=lo/Body.w+.5*dt,trans=1.0;
    vec3 light=vec3(0);
    float motion=chaosPhase(EventState.x,.32)+6.2831*EventState.z;
    for(int i=0;i<80;i++) {
        if(i>=Samples||trans<.012) break;
        vec3 p=o+t*d;t+=dt;
        float r=length(p);
        if(r>1.0) continue;
        float gas=0.0,absorb=0.0; vec3 emission;
        if(Kind==0) {
            float a=atan(p.z,p.x),rad=length(p.xz);
            float angle=mod(tip-a+6.2831853,6.2831853);
            float trail=rad-(.73-.079*angle-.19*age);
            float vertical=p.y-.10*sin(a+.5)-.07*sin(angle*1.73+motion);
            float head=band(length(vec3(trail,vertical,.36*min(angle,6.2831853-angle))),.145-.070*age);
            float tail=band(trail,.044+.055*age)*band(vertical,.034+.021*age)
                     *(1.0-smoothstep(.36+3.1*age,.66+4.3*age,angle));
            float binding=band(rad-.24-.032*sin(2.0*a+motion),.079)*band(p.y,.043)*smoothstep(.16,.65,age);
            float strands=.27+.73*band(sin(12.0*trail+4.1*angle+.51*sin(motion)),.47);
            float outerTail=band(trail-.048*sin(angle*4.1+motion),.028)*band(vertical-.039*cos(angle*3.1),.027)
                    *(1.0-smoothstep(.73+3.4*age,1.02+4.5*age,angle));
            gas=4.0*head+3.3*tail+2.3*binding;
            emission=vec3(1.0,.57,.22)*head*6.4+mix(vec3(1.0,.24,.045),vec3(.31,.61,1.0),angle/6.283)
                    *tail*(1.6+4.8*strands)+vec3(.45,.72,1.0)*(binding*2.7+outerTail*4.6);
            absorb=gas*.72;
        } else {
            vec3 n=p/max(.015,r);
            float corr=noise(n*4.8+EventState.z*12.0)-.5;
            float outer=.15+.76*age+.075*corr;
            float shock=band(r-outer,.033+.030*age);
            float folds=band(sin(8.1*n.x+3.7*n.z+3.3*sin(2.7*n.y)+2.1*corr),.32);
            float shell=shock*(.25+1.8*folds);
            float filament=band(r-outer*.74,.045)*band(sin(5.2*n.y-3.4*n.x+3*corr),.24);
            float flash=exp(-r*r/(.014+.021*age))*exp(-7.1*age);
            gas=.72*shell+.37*filament+1.88*flash;
            emission=vec3(.14,.62,1.0)*shell*(1.12+.26*cos(motion))+
                    vec3(1.0,.21,.096)*(filament*1.91+shock*.44)+vec3(1.0,.88,.62)*flash*6.1;
            absorb=gas*.62;
        }
        float life=smoothstep(0.0,.065,age)*(1.0-smoothstep(.75,1.0,age));
        float delta=absorb*life*dt;
        light+=trans*emission*life*dt*(delta>.001?(1.0-exp(-delta))/delta:1.0);
        trans*=exp(-delta);
    }
    if(headHit) {
        float grain=noise(16.0*headNormal+noise(5.0*headNormal)*1.75+motion*.10);
        float limb=.23+.77*sqrt(max(0.0,dot(headNormal,-d)));
        light+=trans*mix(vec3(1.0,.36,.085),vec3(1.0,.90,.63),grain)*limb*(1.0+1.7*grain);
        trans=0.0;
    }
    if(trans>.9995) discard;
    gl_FragDepth=pocketDepth(LocalToClip,origin+lo*ray);
    fragColor=DetailOpacity*vec4(light*EventState.w,1.0-trans);
}
