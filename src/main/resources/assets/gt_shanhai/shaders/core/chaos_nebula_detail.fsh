#version 150

#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>

uniform sampler2D SceneDepth;
uniform mat4 LocalToClip, ClipToLocal;
uniform vec2 Viewport, CopyUv;
uniform vec4 CopyRect, CloudCenter, CloudState;
uniform vec3 CloudX, CloudY, CloudZ;
uniform int HasSceneDepth, CloudKind, CloudSteps;
uniform float PocketRadius,GenesisActivity;
out vec4 fragColor;

const int PILLARS=0, HORSEHEAD=1, RING=2, BIPOLAR=3, SUPERNOVA=4, FILAMENT=5;
const int SHELL=6, EMISSION=7, MOLECULAR=8, WIND_CARVED=9, REFLECTION=10;

float ridge(float x, float w) { return exp(-x*x/(w*w)); }
float filteredRidge(float x,float width,float interval) {
    float variance=width*width+.167*interval*interval;
    return width*inversesqrt(variance)*exp(-x*x/variance);
}
float inside(float d, float width) { return 1.0-smoothstep(-width,width,d); }

float column(vec3 p, vec3 root, vec3 tip, float width) {
    vec3 axis=tip-root;
    float t=clamp(dot(p-root,axis)/dot(axis,axis),0.0,1.0);
    vec3 center=mix(root,tip,t)+vec3(.055*sin(4.2*t),0.0,.074*sin(3.14159*t));
    return length(p-center)-width*(1.14-.45*t+.23*smoothstep(.76,1.0,t));
}

// Components are ionized gas, cold absorbing matter and the interface between them.
vec3 densities(vec3 p,float warp,float detail,float threads,float interval) {
    p+=vec3(.069,-.085,.061)*warp;
    float r=length(p);
    float ion=0.0, dust=0.0, edge=0.0;
    if(CloudKind==PILLARS) {
        float cliff=p.y+.54+.08*sin(7.0*p.x-3.6*p.z);
        float base=max(cliff,abs(p.z+.16*p.x)-.33);
        float a=column(p,vec3(-.60,-.59,-.12),vec3(-.34,.29,.12),.130);
        float b=column(p,vec3(-.18,-.64,.10),vec3(.078,.68,-.07),.145);
        float c=column(p,vec3(.34,-.58,-.13),vec3(.50,.16,.17),.097);
        float g=column(p,vec3(-.29,-.30,.08),vec3(-.41,.01,.18),.065);
        float fingers=sin(27.0*p.x+11.0*p.z+2.6*sin(4.6*p.y+1.9*warp)+3.1*warp);
        float front=min(min(base,g),min(a,min(b,c)))+.054*detail+.034*warp+.021*fingers;
        float facing=.18+.82*smoothstep(-.37,.56,p.y+.65*p.x+.42*fingers+.36*detail);
        dust=1.55*inside(front,.035);
        float skin=ridge(front-.014,.028)*facing;
        float veil=ridge(front-.092-.027*fingers,.030)*(.15+.85*threads)*facing;
        edge=1.65*skin+.82*veil;
        ion=.58*ridge(p.z+.41+.16*sin(4.0*p.x+4.0*p.y)+.14*warp,.22)*(.58+.35*p.y)
                +.31*ridge(front-.16,.081)*(.22+.8*threads);
    } else if(CloudKind==HORSEHEAD) {
        float neck=column(p,vec3(-.06,-.69,.09),vec3(-.27,.20,.10),.24);
        float muzzle=column(p,vec3(-.23,.27,.08),vec3(.22,.10,.09),.135);
        float ear=column(p,vec3(-.28,.30,.07),vec3(-.32,.59,.13),.074);
        float cliff=max(p.y+.50+.105*sin(5.0*p.x),abs(p.z-.04)-.31);
        float front=min(min(neck,muzzle),min(ear,cliff))+.027*detail;
        dust=1.45*inside(front,.050);
        edge=.71*ridge(front-.021,.031)*smoothstep(-.49,.45,p.x+p.y+.35*detail);
        ion=.93*ridge(p.z+.40+.20*sin(3.5*p.y-2.7*p.x)+.08*warp,.17)*(.68+.31*warp);
    } else if(CloudKind==RING) {
        vec2 oval=p.xy*vec2(.91,1.14);
        float az=atan(oval.y,oval.x+.000001);
        float torus=length(vec2(length(oval)-.59,p.z*1.48));
        float rim=torus-.132-.025*sin(7.0*az+3.1*p.z)-.023*warp;
        ion=.69*ridge(rim,.060)+.23*ridge(torus-.056,.076);
        edge=.64*ridge(rim-.045,.032)*(.7+.3*threads);
        dust=.35*ridge(torus-.18,.062);
    } else if(CloudKind==BIPOLAR) {
        float z=abs(p.y);
        float radius=.095+.59*sin(2.7*z)*sqrt(max(.03,1.0-z));
        float walls=length(p.xz*vec2(1.0,1.17))-radius+.041*warp+.026*sin(10.0*z);
        float lobes=ridge(walls,.075)*smoothstep(.015,.18,z)*(1.0-smoothstep(.72,.91,z));
        float torus=length(vec2(length(p.xz)-.24,1.36*p.y));
        ion=.79*lobes+.23*ridge(torus,.10);
        edge=lobes*(.22+.65*threads)+.52*ridge(torus-.075,.029);
        dust=.89*ridge(torus,.095);
    } else if(CloudKind==SUPERNOVA) {
        vec3 n=p/max(.015,r);
        float shock=r-.76-.10*warp-.047*sin(7.0*p.x-5.0*p.y+4.0*p.z);
        float reverse=length(p-vec3(.08,-.04,.06))-.48+.08*warp;
        float tear=.09+.91*smoothstep(-.24,.46,.69*p.x-.42*p.y+.86*warp);
        float fold=sin(7.4*n.x+3.4*n.y+2.85*sin(3.2*n.z)+1.11*warp)+.65*sin(6.5*n.y-2.3*n.z);
        float angularInterval=interval*7.6/max(.27,r);
        float braid=filteredRidge(fold,.14,angularInterval)
                +.54*filteredRidge(fold-.36-.11*sin(8.0*n.x),.092,angularInterval);
        float reverseFold=sin(8.7*n.y-3.3*n.x+1.5*sin(3.6*n.z)+1.6*warp);
        ion=.37*ridge(shock,.043)*tear*(.29+1.8*braid)+.19*ridge(reverse,.049)*(1.0-.72*tear);
        edge=filteredRidge(shock+.039,.033,interval)*(.18+4.9*braid)*tear
              +1.48*filteredRidge(reverse-.043,.030,interval)*filteredRidge(reverseFold,.19,angularInterval)*(.35+.78*threads);
        dust=.34*ridge(shock-.039,.055);
    } else if(CloudKind==FILAMENT) {
        vec2 trunk=vec2(.16*sin(4.6*p.x+.6)+.18*p.x,-.16*sin(3.3*p.x+.2));
        for(int i=0;i<4;i++) {
            float a=float(i)*2.17;
            float fork=smoothstep(-.59+.12*float(i),.48+.06*float(i),p.x);
            vec2 bend=trunk+fork*vec2(.44*sin(3.7*p.x+a)+.13*p.x,.35*cos(2.9*p.x+.71*a));
            vec2 delta=p.yz-bend;
            float t=length(delta)-.032*(1.0+.32*sin(9.1*p.x+a))-.022*warp;
            float branch=i==0 ? 1.0 : .77*fork;
            ion+=branch*.42*ridge(t,.067);
            edge+=branch*1.05*ridge(t+.009,.021)*(.26+1.24*threads);
            dust+=branch*.37*ridge(t-.045,.059);
        }
    } else if(CloudKind==SHELL) {
        float rad=length((p-vec3(-.14,-.06,.03))*vec3(1.0,.91,1.14));
        float sector=smoothstep(-.43,.39,.81*p.y-.45*p.x+.16*warp);
        float layers=rad+.033*sin(7.3*p.y+4.4*p.z)+.039*warp;
        edge=sector*(ridge(layers-.60,.033)+.69*ridge(layers-.77,.039));
        ion=sector*(.46*ridge(layers-.66,.085)+.34*ridge(layers-.81,.068));
        dust=.63*sector*ridge(layers-.70,.075);
    } else if(CloudKind==EMISSION || CloudKind==WIND_CARVED) {
        vec3 v=p-vec3(-.21,.08,-.04);
        float bubble=length(v*vec3(.99,1.12,.94))-.46-.071*warp;
        if(CloudKind==EMISSION) {
            float second=length((p-vec3(.37,-.13,.06))*vec3(1.19,.83,1.01))-.32+.053*warp;
            float front=min(bubble,second);
            ion=.65*ridge(front,.17)+.18*inside(front,.10);
            edge=.81*ridge(front-.035,.047)*(.23+threads);
            dust=.64*ridge(front-.14,.12);
        } else {
            float bow=v.x+.17-1.38*dot(v.yz,v.yz)+.046*warp;
            float opening=smoothstep(-.74,.04,v.x)*(1.0-smoothstep(.59,.91,length(v.yz)));
            edge=opening*(ridge(bow,.046)+.52*ridge(bow-.18,.038));
            ion=opening*.59*ridge(bow+.043,.12)+.22*ridge(bubble,.09);
            dust=opening*.78*ridge(bow-.074,.13);
        }
    } else if(CloudKind==MOLECULAR) {
        float a=length((p-vec3(-.31,.10,.17))*vec3(.84,1.16,1.0))-.33;
        float b=length((p-vec3(.35,-.19,-.14))*vec3(1.08,.85,1.2))-.32;
        float stream=length(p.yz-vec2(.20*sin(4.5*p.x),-.16*sin(3.3*p.x)))-.16;
        float clump=min(stream,min(a,b))+.13*warp+.044*detail;
        dust=1.27*inside(clump,.14);
        edge=.55*ridge(clump-.042,.056)*(.28+.75*threads);
        ion=.27*ridge(p.z+.36-.23*p.x,.25)*(.41+.49*warp);
    } else {
        float folds=p.y-.29*sin(3.5*p.x+2.8*p.z)-.085*warp;
        float sheet=ridge(folds,.13)+.48*ridge(folds+.29,.088);
        dust=.76*sheet;
        edge=.64*ridge(folds+.078,.044)*(.31+.72*threads);
        ion=.29*sheet/(1.0+4.5*dot(p-vec3(-.36,.18,.12),p-vec3(-.36,.18,.12)));
    }
    float border=1.0-smoothstep(.77,1.0,r);
    return max(vec3(0),vec3(ion,dust,edge)*border);
}

void main() {
    vec2 ndc=2.0*gl_FragCoord.xy/Viewport-1.0;
    vec3 start=pocketUnproject(ClipToLocal,ndc,-1.0);
    vec3 ray=normalize(pocketUnproject(ClipToLocal,ndc,.5)-start);
    mat3 body=transpose(mat3(CloudX,CloudY,CloudZ));
    vec3 o=body*(start-CloudCenter.xyz),d=body*ray;
    float aa=dot(d,d),bb=dot(o,d),disc=bb*bb-aa*(dot(o,o)-1.0);
    if(disc<=0.0) discard;
    float chord;
    vec2 pocket=pocketSurfaces(start,ray,PocketRadius,chord);
    if(chord<=0.0) discard;
    float halfSpan=sqrt(disc);
    float lo=max(max(0.0,pocket.x),(-bb-halfSpan)/aa);
    float hi=min(pocket.y,(-bb+halfSpan)/aa);
    if(HasSceneDepth!=0) {
        vec2 uv=pocketCopyUv(gl_FragCoord.xy,CopyRect,CopyUv,textureSize(SceneDepth,0));
        float z=texture(SceneDepth,uv).r;
        if(z<1.0) hi=min(hi,dot(pocketUnproject(ClipToLocal,ndc,2.0*z-1.0)-start,ray));
    }
    if(hi<=lo) discard;
    float t=chaosPhase(CloudState.x,.055)+CloudState.y;
    vec3 advect=vec3(sin(t),cos(t),sin(2.0*t))*.15;
    vec3 seedOffset=vec3(1.17,.63,1.73)*CloudState.y;
    vec3 lamp=CloudKind==WIND_CARVED ? vec3(-.21,.08,-.04) : vec3(.39,.37,-.115);
    vec3 gasColor=vec3(.63,.18,.32), edgeColor=vec3(.22,.68,.91), scatter=vec3(.84,.45,.25);
    if(CloudKind==PILLARS) { gasColor=vec3(.068,.45,.69); edgeColor=vec3(1.0,.55,.18); }
    if(CloudKind==HORSEHEAD) { gasColor=vec3(.91,.16,.22); edgeColor=vec3(.87,.46,.34); }
    if(CloudKind==RING || CloudKind==SHELL) { gasColor=vec3(.12,.63,.63); edgeColor=vec3(.85,.34,.20); }
    if(CloudKind==BIPOLAR || CloudKind==FILAMENT) { gasColor=vec3(.19,.36,.77); edgeColor=vec3(.88,.45,.57); }
    if(CloudKind==SUPERNOVA) { gasColor=vec3(.97,.12,.17); edgeColor=vec3(.14,.71,.95); }
    if(CloudKind==WIND_CARVED || CloudKind==REFLECTION) { gasColor=vec3(.17,.38,.72); edgeColor=vec3(.40,.72,1.0); }
    if(CloudKind==MOLECULAR) { gasColor=vec3(.34,.30,.47); edgeColor=vec3(.81,.52,.30); }
    float dt=(hi-lo)/float(CloudSteps),ds=dt*sqrt(aa),trans=1.0;
    vec3 light=vec3(0.0);
    for(int i=0;i<96;i++) {
        if(i>=CloudSteps || trans<.009) break;
        vec3 p=o+d*(lo+(float(i)+.5)*dt);
        float broad=2.0*noise(3.15*p+seedOffset+advect)-1.0;
        float mids=2.0*noise(9.4*p.yzx+seedOffset.zxy+advect.yzx+1.10*broad)-1.0;
        float fine=2.0*noise(25.0*p.zxy+seedOffset.yzx+.83*mids)-1.0;
        float sheets=ridge(mids+.47*fine,.24);
        vec3 field=densities(p,broad+.38*mids,mids+.39*fine,sheets,ds);
        float gas=field.x*(.75+.46*mids),dust=field.y*(.92+.59*mids+.22*fine);
        vec3 toLamp=lamp-p;
        float lampR2=dot(toLamp,toLamp);
        float irradiance=.12+(.96+.78*GenesisActivity)/(1.0+6.3*lampR2);
        float facing=dot(normalize(toLamp+vec3(.0001)),normalize(-d));
        float phase=.54+.40*facing*facing;
        vec3 source=gasColor*gas*(1.05+.82*irradiance)
                 +edgeColor*field.z*(.48+1.32*irradiance)*(.69+.31*sheets)
                 +scatter*dust*irradiance*phase*.12+vec3(.72,.84,1.0)*exp(-lampR2*690.0)*.75;
        float sigma=(.59*gas+4.1*dust+.52*field.z)*CloudState.w;
        float optical=sigma*ds,absorbed=exp(-optical);
        light+=trans*source*CloudState.w*ds*(optical>.001 ? (1.0-absorbed)/optical : 1.0);
        trans*=absorbed;
    }
    gl_FragDepth=pocketDepth(LocalToClip,start+lo*ray);
    fragColor=vec4(light*CloudState.z,1.0-trans);
}
