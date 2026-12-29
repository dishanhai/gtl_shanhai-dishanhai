#version 150
// Isolated effect study, no targeting or dispatch. Top-left is UV (0,0).
// Impact = local game ticks from onset, planet flag, reduced-motion flag.
// Negative ticks and ticks >= 100 show the undisturbed target.
in vec2 point;
uniform vec2 Viewport;
uniform vec3 Impact;
out vec4 fragColor;

const float TAU = 6.28318530718;
const vec3 BLUE = vec3(.038, .255, .96);
const vec3 ICE = vec3(.32, .67, 1.);
const vec3 HOT = vec3(.88, 1., 1.14);
const vec2 PORT = vec2(-1.02, -.135);
const vec2 BODY = vec2(.63, .073);

float sat(float x) { return clamp(x, 0., 1.); }
float sq(float x) { return x*x; }
float bell(float x, float w) { return exp(-sq(x/w)); }
float angleOf(vec2 p) { return atan(p.y, abs(p.x) < 1.e-7 ? 1.e-7 : p.x); }
mat2 rot(float a) { return mat2(cos(a),sin(a),-sin(a),cos(a)); }
float hash(vec3 p) {
    p = fract(p*vec3(.1031,.11369,.13787));
    p += dot(p,p.yzx+19.19);
    return fract((p.x+p.y)*p.z);
}

// All terrain and circulation fields use the surface normal in body space.
float field(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f*f*(3.-2.*f);
    const vec3 X=vec3(1,0,0), Y=vec3(0,1,0), Z=vec3(0,0,1);
    vec4 a=vec4(hash(i),hash(i+Y),hash(i+Z),hash(i+Y+Z));
    vec4 b=vec4(hash(i+X),hash(i+X+Y),hash(i+X+Z),hash(i+X+Y+Z));
    vec4 v=mix(a,b,f.x);
    return mix(mix(v.x,v.y,f.y),mix(v.z,v.w,f.y),f.z);
}

float dust(vec3 p) {
    const mat3 basis=mat3(.00,.80,.60, -.80,.36,-.48, -.60,-.48,.64);
    float v=0., w=.515;
    for(int i=0;i<5;i++) {
        v+=w*field(p);
        p=basis*p*2.06 + vec3(1,5,7);
        w*=.50;
    }
    return v;
}

vec3 stars(vec2 p, float freq, float px) {
    vec2 q=p*freq, id=floor(q);
    float s=hash(vec3(id,5));
    vec2 at=vec2(hash(vec3(id,9)),hash(vec3(id,8)))*.74+.13;
    float r=length(fract(q)-at)/freq;
    float w=.00078+.0014*pow(s,64.);
    float d=max(w,px*.61);
    return mix(vec3(.57,.72,1.),vec3(1.,.80,.60),hash(vec3(id,4)))*
           smoothstep(.87,1.,s)*(bell(r,d)*.82*sq(w/d)+.044*bell(r,w*3.6));
}

vec3 sky(vec2 p,float px) {
    float v=dust(vec3(1.97*p,8.2));
    float band=bell(p.y-.42*p.x-.70+v*.38,.39);
    float haze=smoothstep(.35,.77,v+.32*(dust(vec3(7.2*p,5.2)+v)-.5));
    vec3 space=vec3(.00065,.0014,.0049)+vec3(.008,.033,.070)*sq(haze)*(.12+band);
    return space+stars(p,24.,px)+.56*stars(p,47.,px);
}

vec3 planetSurface(vec3 n,float time) {
    vec3 p=n;
    p.xz=rot(.71)*p.xz;
    p.xy=rot(.24)*p.xy;
    float topo=dust(p*33.8);
    float land=dust(p*3.37+9.25)+.198*(topo-.5);
    float shore=smoothstep(.480,.493,land);
    vec3 sea=mix(vec3(.002,.020,.072),vec3(.028,.226,.315),smoothstep(.389,.50,land));
    vec3 crust=mix(vec3(.083,.132,.078),vec3(.386,.279,.156),smoothstep(.50,.68,land));
    vec3 soil=mix(sea,crust*(.4+1.2*topo),shore);
    soil+=vec3(.16,.24,.23)*bell(land-.485,.005);
    float ice=smoothstep(.85,1.,abs(p.y)+.33*(land-.48))+.48*smoothstep(.66,.76,land);
    soil=mix(soil,vec3(.62,.81,.86),sat(ice));
    vec3 sun=normalize(vec3(.31,.73,.41));
    float day=dot(n,sun);
    float spec=pow(sat(dot(n,normalize(sun+vec3(0,0,1)))),91.)*(1.-shore);
    float towns=pow(field(p*180.),10.)*bell(land-.501,.036)*smoothstep(.28,.72,-day);
    p.xz=rot(.021*time+.063*sin(6.*p.y))*p.xz;
    vec3 eddy=vec3(field(p*5.1),field(p*4.1+12.),field(p*6.43-3.));
    vec3 swirl=p*vec3(6.6,10.9,7.7)+2.3*eddy;
    float vapor=dust(swirl)+.32*(dust(swirl*3.)-.5);
    float cloud=smoothstep(.46,.714,vapor);
    vec3 lit=soil*(.09+.92*max(0.,day))*(1.-.58*cloud)+vec3(.68,.87,1.)*spec*.62;
    lit+=vec3(1.,.58,.2)*towns*.94;
    lit=mix(lit,vec3(.72,.86,.98)*(.13+.9*max(0.,day)),cloud);
    return lit+BLUE*pow(1.-sat(n.z),3.3)*.61;
}

vec3 starSurface(vec3 n,float time) {
    vec3 p=n;
    p.xz=rot(-.1*time)*p.xz;
    vec3 curl=vec3(field(5.*p+time*.35),field(7.*p-time*.29),field(6.*p+6.12));
    float v=dust(p*10.+1.75*curl);
    float ridge=bell(v-.52,.043);
    float granules=dust(p*46.+2.8*v+curl);
    vec3 flame=mix(vec3(.054,.15,.38),vec3(.7,1.3,2.4),smoothstep(.16,.78,v));
    flame*=.32+1.35*granules;
    return flame+HOT*(.53*ridge+2.2*pow(1.-sat(n.z),3.8));
}

// Angular distance on the sphere keeps both pressure fronts on the curved limb.
vec3 shock(vec3 n,vec3 pole,float age,float time,float px) {
    float arc=acos(clamp(dot(n,pole),-1.,1.));
    vec3 q=n+vec3(0,0,.083*time);
    float turbulence=dust(12.*q)-.5;
    float wave=1.25*age+.055+ .055*turbulence;
    float front=arc-wave;
    float flare=bell(front,.025+px)+.43*bell(front+.26,.018+px);
    float glow=bell(front,.115)+.35*bell(front+.26,.060);
    vec3 h=normalize(cross(pole,vec3(0,1,0)));
    float a=angleOf(vec2(dot(n,h),dot(n,cross(h,pole))));
    float branches=abs(sin(7.*a+4.8*arc+5.*turbulence+1.7*sin(3.*a+5.*arc)));
    float veins=bell(branches,.084+px*14.)*(1.-smoothstep(-.20,.015,front));
    float energy=(.23+1.55*veins)*exp(-1.56*arc);
    return ICE*(flare*.84+energy)+BLUE*(.69*glow+.93*energy);
}

vec3 target(vec2 p,vec3 pole,float radius,float age,float time,float power,bool planet,float px) {
    vec2 uv=(p-BODY)/radius;
    float r=length(uv), d=(r-1.)*radius;
    float limb=bell(d,.0039+px);
    vec3 halo;
    if(planet) halo=ICE*limb*.72+BLUE*(.54*bell(d,.017)+.080*bell(d,.064));
    else {
        vec2 dir=uv/max(r,1.e-5);
        float gust=dust(vec3(dir*13.,time*.42));
        float strands=pow(sat(field(vec3(dir*211.,time*.68))),3.);
        float envelope=.085+.09*gust;
        halo=HOT*limb*1.25+ICE*bell(d,.021)*.74+BLUE*bell(d,.265)*.13;
        halo+=ICE*exp(-abs(d)*9.)*(.21+gust*gust+.53*strands)*(1.-smoothstep(envelope,.42,d));
    }
    if(d>=px) return sky(p,px)+halo;
    vec3 n=normalize(vec3(uv,sqrt(max(0.,1.-dot(uv,uv)))));
    vec3 body=planet ? planetSurface(n,time) : starSurface(n,time);
    if(power>0.) body+=power*shock(n,pole,age,time,px);
    if(d> -px) body=mix(body,sky(p,px),smoothstep(-px,px,d));
    return body+halo;
}

vec3 aperture(vec2 p,vec2 axis,float tilt,float time,float energy,float px) {
    if(energy<=0.) return vec3(0);
    // Project the disk onto the tilted plane normal to the beam.
    vec2 d=p-PORT;
    vec2 q=vec2(dot(d,axis)/tilt,dot(d,vec2(-axis.y,axis.x)));
    float radius=.401*sqrt(energy);
    float r=length(q)/radius;
    if(r>1.62) return vec3(0);
    float a=angleOf(q), width=px/radius;
    vec3 sample1=vec3(rot(2.*r-1.6*time)*q*16.,.5*time);
    vec3 sample2=vec3(rot(1.9*time-4.*r)*q*21.,11.-.62*time);
    float n=dust(sample1), m=dust(sample2);
    float braid=sin(5.*a+18.*r-4.*time+3.*n);
    float skin=bell(r-.87-.18*(n-.5),.105);
    float vein=bell(r-.91-.33*(m-.5),.008+width);
    float lightning=bell(r-.75-.36*(n-.5)-.019*sin(27.*a+time*3.),.006+width);
    float flow=bell(r-.56,.37)*(.45+.55*braid);
    float flecks=smoothstep(.70,.86,field(vec3(rot(-.37*time)*q*87.,time*1.08)))*bell(r-1.04,.14);
    vec3 light=BLUE*(.28*bell(r-.77,.305)+.93*sq(n)*flow+.62*skin);
    light+=ICE*(skin*sq(m)*2.3+.24*flow*n+flecks*.73);
    light+=HOT*((vein+lightning*.76)*smoothstep(.30,.69,n+m*.16)+.58*flecks);
    return light*energy;
}

vec3 beam(vec2 p,vec2 axis,float extent,float time,float px) {
    vec2 q=p-PORT;
    float x=dot(q,axis), y=dot(q,vec2(-axis.y,axis.x));
    float off=max(max(-x,x-extent),0.);
    float r=length(vec2(y,off));
    float k=.031*sin(x*26.-time*10.)+.006*sin(x*49.-time*8.);
    float twist=bell(abs(y)-abs(k),.002+px);
    float inner=bell(r,.0075+px);
    return ICE*(.6*bell(r,.019)+.54*twist*bell(off,.014))+
           BLUE*(.235*bell(r,.051)+.091*bell(r,.113))+HOT*(2.72*inner+1.28*bell(length(q),.038));
}

vec3 burst(vec2 q,float time,float flash,float px) {
    float r=length(q);
    vec2 v=q/max(r,1.e-5);
    float spokes=field(vec3(52.*v,.3*time));
    float streak=field(vec3(114.*v,7.+.46*time));
    float rays=pow(spokes,13.)+pow(streak,17.);
    float len=.12+.31*sq(field(vec3(v*21.,time*.34)))+.16*flash;
    float detail=1.-smoothstep(.9,4.1,px*96./max(r,.003));
    vec3 light=ICE*(bell(r,len)*rays*detail*9.4+.61*bell(r,.081));
    light+=BLUE*(.61*bell(r,.16)+.28*bell(r,.33)*flash);
    light+=HOT*(1.82*bell(r,.034)+2.94*flash*bell(r,.174)+.34*flash*bell(q.y,.004)*bell(q.x,.62));
    return light;
}

void main() {
    vec2 view=max(Viewport,vec2(1));
    float px=max(2./view.y,3.18/view.x);
    vec2 p=(point-.5)*vec2(view.x,-view.y)*px;
    bool planet=Impact.y>.5, reduced=Impact.z>.5;
    float tick=Impact.x;
    float onset=planet ? 20. : 0.;
    float contact=planet ? 20. : 10.;
    float life=tick<0. ? 0. : 1.-smoothstep(80.,100.,tick);
    float gate=life*(planet ? smoothstep(0.,20.,tick) : smoothstep(-1.,4.,tick));
    float pulse=life*smoothstep(onset-1.,onset+1.,tick);
    float hit=life*smoothstep(contact-1.,contact,tick);
    float peak=1.-smoothstep(contact,contact+12.,tick);
    float progress=planet ? smoothstep(19.,20.,tick) : sat((tick+1.)/11.);
    float age=max(0.,(tick-contact)/20.);
    float t=clamp(tick,0.,100.)/20.;
    float phase=1.65*(1.-cos(TAU*t*.2));
    if(reduced) {
        gate=.50*life*smoothstep(0.,20.,tick);
        pulse=.35*life*smoothstep(onset,onset+12.,tick);
        hit=.32*life*smoothstep(contact,contact+12.,tick);
        phase=0.; peak=0.; progress=1.; age=.91; t=0.;
    }
    if(life==0.) phase=0.;
    vec2 axis=normalize(BODY-PORT);
    const float tilt=.526;
    vec3 pole=vec3(-axis*sqrt(1.-tilt*tilt),tilt);
    float radius=planet ? .652 : .564;
    vec2 contactPoint=BODY+radius*pole.xy;
    vec2 q=p-contactPoint;
    vec3 color=target(p,pole,radius,age,phase,hit,planet,px);
    if(gate>0.) color+=aperture(p,axis,tilt,t,gate,px);
    if(hit>0.) color+=hit*burst(q,t,peak,px);
    float core=planet ? .096*smoothstep(19.,28.,tick)*life : 0.;
    if(planet && reduced) core=.084*hit;
    if(core>.0001) {
        float d=length(q)-core;
        float mask=1.-smoothstep(-px,px,d);
        color=mix(color,vec3(.001,.011,.028),mask);
        color+=hit*(ICE*bell(d,.004+px)*1.46+BLUE*bell(d,.023)*.42);
    }
    if(pulse>0.) color+=pulse*beam(p,axis,(length(contactPoint-PORT)-core*.48)*progress,t,px);
    vec3 mapped=1.-exp(-max(color,vec3(0))*1.30);
    fragColor=vec4(pow(mapped,vec3(.48)),1.);
}
