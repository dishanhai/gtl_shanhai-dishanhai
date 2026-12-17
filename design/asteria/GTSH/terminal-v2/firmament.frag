#version 300 es
// The night plate. All distances are measured in a 1000-unit high drawing.
// No textures. Grain stays on the paper as printing plates drift.
precision highp float;
precision highp int;
uniform vec2 resolution;
uniform float seconds;
uniform float framing;
out vec4 outColor;

const vec3 INK = vec3(.041,.087,.147);
const vec3 BLUE = vec3(.122,.275,.380);
const vec3 SKY = vec3(.29,.487,.578);
const vec3 OCHRE = vec3(.895,.516,.292);
const vec3 GOLD = vec3(1.,.773,.451);
const vec3 PAPER = vec3(1.,.917,.749);
const float TAU = 6.2831853;

float px, w, t, grain;
float hash(vec2 p) {
    vec3 a=fract(p.xyx*vec3(.1031,.1030,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float wash(vec2 p) {
    vec2 a=floor(p), b=fract(p);
    b=b*b*(3.-2.*b);
    return mix(mix(hash(a),hash(a+vec2(1,0)),b.x),
               mix(hash(a+vec2(0,1)),hash(a+1.),b.x),b.y)-.5;
}
float rough(vec2 p) {
    return wash(p)+.48*wash(p*2.19+4.)+.23*wash(p*4.6-72.)+.11*wash(p*9.3);
}
float sat(float a) {return clamp(a,0.,1.);}
float fill(float d) {return 1.-smoothstep(-.62*px,.62*px,d);}
float nib(float d,float r) {return fill(abs(d)-r);}
mat2 rot(float a) {return mat2(cos(a),sin(a),-sin(a),cos(a));}
float hatch(float v,float pitch,float weight) {
    return nib((fract(v/pitch)-.5)*pitch,weight);
}

// The Milky Way is cut in long, broken strokes, following the same curved spine.
vec3 milkyWay(vec2 p) {
    float x=p.x-.51*w;
    float spine=p.y-490.+x*.54+64.*sin(x*.006+1.5+.055*t);
    vec2 uv=vec2(x-2.8*t,spine);
    float bend=rough(uv*vec2(.0048,.008));
    float d=spine+124.*bend+8.*wash(uv*.066);
    float fur=rough(vec2(uv.x*.006,d*.018));
    float f=d+fur*57.;
    float haze=1.-smoothstep(12.,310.,abs(f));
    float rim=smoothstep(215.,600.,abs(x));
    float edge=wash(p*.18)*2.4+grain*2.3;
    float h=abs(f+edge)-18.-24.*bend;
    vec3 base=mix(vec3(.055,.124,.216),vec3(.106,.226,.333),sat(.54+bend*.5-p.y*.00032));
    vec3 c=mix(base,BLUE,haze*(.57+.45*rim));
    float mask=(.29+.71*rim)*sat(.83+fur+grain*.26);
    c=mix(c,SKY,mask*(.42*haze+.17*fill(h-42.)+.21*fill(h-12.)));
    float streak=rough(vec2((x-4.*t)*.007,(d+fur*13.)*.143));
    float dust=fill(h+grain*23.+11.*streak)*sat(.52+streak);
    c=mix(c,vec3(.64,.725,.687),mask*dust*.97);
    c+=vec3(.092,.126,.117)*streak*haze;
    float s=spine+38.*bend+grain*1.4;
    float comb=hatch(s,5.8,.46)*smoothstep(.07,.54,fur+.4*bend)*haze;
    c=mix(c,vec3(.54,.73,.73),comb*.55);
    c=mix(c,PAPER,mask*sat(grain*2.-.66+streak*.52)*haze*rim*.74);
    return c;
}

vec3 sparks(vec2 p,float pitch,float amount,float salt) {
    vec2 v=(p+vec2(t*(.5+salt*.36),salt*90.))/pitch;
    vec2 id=floor(v),a=fract(v);
    float r=hash(id+salt);
    vec2 q=(a-.15-.7*vec2(hash(id+4.),hash(id-8.)))*pitch;
    float size=amount*(.42+1.52*r*r*r);
    float glimmer=.68+.32*sin(t*(.9+hash(id)*1.3)+r*51.);
    float dotInk=fill(length(q*vec2(1.+.27*grain,.91))-size*(.64+.5*glimmer));
    vec3 pigment=mix(vec3(.59,.747,.84),PAPER,step(.54,r));
    return pigment*dotInk*(.38+.62*glimmer)*(.55+.45*r);
}

// Four scimitar points and four offset pen flicks. A gold keyline on large stars.
float starShape(vec2 q,float r) {
    q=abs(q)/r;
    return (sqrt(q.x)+sqrt(q.y)-1.)*r;
}
vec3 star(vec3 c,vec2 p,float r,float seed) {
    if(max(abs(p.x),abs(p.y))>r*1.9+3.) return c;
    float light=.5+.5*sin(t*1.58+seed);
    vec2 a=rot(.15*sin(seed)+.07*sin(seed+t*.47))*p;
    a.x*=1.34;
    float d=starShape(a,r*(.76+.33*light));
    vec2 b=rot(.785)*a;
    float rays=nib(min(abs(b.x),abs(b.y)),.5)*fill(length(b)-r*.64);
    c=mix(c,GOLD,rays*.8);
    c=mix(c,mix(GOLD,PAPER,light),fill(d+.48*grain));
    if(r>15.) {
        c=mix(c,INK,fill(d+r*.17));
        c=mix(c,PAPER,fill(d+r*.32));
        c=mix(c,GOLD,fill(length(abs(a)-vec2(0,r*1.29))-1.32));
    }
    return c;
}

vec3 falling(vec3 c,vec2 p,float size,float seed) {
    float cycle=fract(seed+t*.052);
    vec2 v=rot(.54)*p;
    float x=v.x+size*(cycle-.5)*4.;
    float y=v.y-.00041*v.x*v.x;
    float tail=x/size;
    if(tail<-.13 || tail>1. || abs(y)>23.) return c;
    float a=smoothstep(0.,.2,cycle)*(1.-smoothstep(.73,1.,cycle));
    float fade=sat(1.-tail);
    vec3 v0=c;
    if(x>0.) {
        float brush=grain+.47*wash(vec2(x*.12,y*1.22));
        c=mix(c,GOLD,nib(y+1.5*sin(tail*4.),1.4*fade+.55*brush)*fade);
        c=mix(c,PAPER,nib(y-2.-tail*3.,.4+brush)*fade*.85);
        c=mix(c,OCHRE,nib(y+4.+tail*7.,.75+brush)*fade*.86);
    }
    return mix(v0,star(c,vec2(x,y),9.,seed),a);
}

vec3 orbitArc(vec3 c, vec2 p, float r, float strength) {
    float d=length(p)-r+.62*grain+.58*wash(p*.05);
    if(abs(d)>7.) return c;
    float tick=fract((p.x*.55+p.y)*.036);
    float broken=step(.24,tick)*nib(d-5.,.45);
    return mix(c,GOLD,(nib(d,.58)+broken*.48)*strength);
}

// Etched crescent. The unlit side has a separate pass of dry diagonal ink.
vec3 moon(vec3 c,vec2 p,float r) {
    float a=length(p);
    if(a>1.76*r) return c;
    float d=a-r;
    float grit=wash(p*.26)+grain*.8;
    c=mix(c,GOLD,nib(d-5.+grit,.42)*.76);
    if(a>r+8.) {
        float angle=atan(p.y,p.x)/TAU+.5;
        float len=pow(.5+.5*cos(angle*TAU*12.),16.);
        float sun=nib((fract(angle*48.)-.5)*a*TAU/48.,.51);
        return mix(c,GOLD,sun*fill(d-11.-len*13.)*.85);
    }
    vec2 q=rot(.41)*p;
    float craters=rough(q*.098);
    float shadow=length(q-vec2(15.,9.))-r*1.02+craters*r*.092;
    float line=hatch(q.y-q.x*.72+.017*q.x*q.x+grit,4.5,.66);
    vec3 lit=mix(GOLD,PAPER,.77+craters*.52);
    lit=mix(lit,OCHRE,line*.37*sat(.55+craters));
    vec3 dark=mix(INK,BLUE,.56+craters*.69);
    dark=mix(dark,SKY,line*.83*sat(.58+craters));
    dark=mix(dark,GOLD,nib(shadow+3.+grit,.48)*.72);
    vec3 rock=mix(dark,lit,fill(-shadow+grit));
    c=mix(c,INK,fill(d-2.));
    c=mix(c,rock,fill(d+grit));
    return mix(c,PAPER,nib(d+.86*grit,.76));
}

// A cutaway through a copper gas giant, with a front and back plane of dust.
vec3 saturn(vec3 c,vec2 v,float r) {
    if(length(v)>r*2.28) return c;
    vec2 p=rot(.39+.023*sin(t*.25))*v;
    float grit=grain+.37*wash(p*.28);
    float d=length(p)-r+grit*1.2;
    if(d<7.) {
        vec2 q=p/r;
        float a=sqrt(max(.0,1.-dot(q,q)));
        float y=p.y+r*.174*a;
        float jet=rough(vec2((p.x+t*3.3)*.037,y*.18));
        float band=y+4.5*jet+grit;
        float z=sin(band*.131)+.44*sin(band*.34)+.3*sin(band*.049);
        float lit=dot(vec3(q,a),vec3(.63,-.72,.28));
        vec3 rust=mix(vec3(.715,.265,.185),vec3(.975,.585,.331),.5+.37*z);
        rust=mix(rust,GOLD,fill(z*2.+2.2)*.6);
        float grooves=hatch(band+jet*.5,5.2,.67);
        rust=mix(rust,PAPER,grooves*sat(jet*.81+.29));
        rust=mix(rust,PAPER,smoothstep(.74,.94,lit)*.45);
        float hatch1=hatch((p.y+p.x*.77)+grit+2.*jet,4.3,.87);
        float hatch2=hatch(p.y-.38*p.x+jet,7.3,.46);
        vec3 shade=mix(INK,vec3(.47,.231,.225),.35+.19*z+.27*grooves);
        shade=mix(shade,OCHRE,hatch1*.52*sat(.73+lit));
        shade=mix(shade,INK,hatch2*.49);
        vec3 globe=mix(shade,rust,smoothstep(-.27,.22,lit+.09*jet+.23*grain));
        globe=mix(globe,INK,hatch1*sat(.55-lit)*.46);
        c=mix(c,INK,fill(d-2.)); c=mix(c,globe,fill(d));
        c=mix(c,GOLD,nib(d,1.08));
        c=mix(c,OCHRE,nib(d-4.,.5)*step(.2,lit));
    }
    float rho=length(vec2(p.x,p.y*4.4));
    if(p.y>=0. || d>0.) {
        float a=rho/r+grit*.012;
        float band=fill((abs(a-1.53)-.26)*r*.45);
        float stroke=hatch(rho+grit*1.36,7.,1.);
        vec3 rings=mix(vec3(.64,.313,.21),GOLD,.44+grit*.38+stroke*.32);
        rings=mix(rings,PAPER,step(1.7,a));
        c=mix(c,INK,fill((abs(a-1.53)-.307)*r*.41));
        c=mix(c,rings,band);
        c=mix(c,INK,nib((a-1.64)*r*.45,1.52));
        c=mix(c,PAPER,nib((a-1.84)*r*.5,.91));
        c=mix(c,GOLD,nib((a-2.02)*r*.48,.53));
        c=mix(c,OCHRE,nib((a-1.14)*r*.5,.74));
    }
    return c;
}

// The far body is stippled in two inks. Its light falls from the opposite side.
vec3 marble(vec3 c,vec2 p,float r){
    float d=length(p)-r;
    if(d>13.)return c;
    float line=rough(p*.14)+grain*.3;
    vec2 q=p/r;
    float lit=dot(q,vec2(-.91,-.46))+.19*line;
    vec3 jade=mix(vec3(.24,.51,.53),vec3(.76,.84,.7),sat(lit+.49*line));
    float scratch=hatch(p.y+.32*p.x+.012*p.x*p.x+line,3.7,.71);
    jade=mix(jade,INK,scratch*.54+sat(-lit)*.77);
    jade=mix(jade,PAPER,nib(d+3.+line,.57)*sat(lit));
    c=mix(c,jade,fill(d+line));
    c=mix(c,INK,nib(d,1.64));
    c=mix(c,PAPER,nib(d-1.+line,.62));
    return mix(c,GOLD,nib(d-7.+line,.47)*.66);
}

vec3 copper(vec2 p,float space) {
    vec3 base=milkyWay(p);
    vec3 c=base;
    vec2 drift=vec2(sin(t*.14)*6.,cos(t*.11)*4.);
    vec2 u=p-drift;
    c+=(sparks(p,18.,.65,2.)*.82+sparks(p,46.,1.09,7.)*.91)*(1.-.24*framing);
    // Sparse, larger cuts alternate with much finer dots.
    vec2 cell=u/125., id=floor(cell);
    float seed=hash(id+.31);
    vec2 loc=(fract(cell)-.2-.6*vec2(hash(id+24.),hash(id-26.)))*125.;
    if(seed>.37) c=star(c,loc,3.6+seed*6.9,seed*13.);
    c=star(c,u-vec2(w*.357,238.),20.,12.);
    c=star(c,u-vec2(w*.697,597.),16.,15.);
    c=star(c,u-vec2(w*.218,669.),14.,9.);
    c=star(c,u-vec2(w*.553,785.),19.,7.);
    c=star(c,u-vec2(w*.825,348.),26.,8.);
    c=falling(c,p-vec2(.701*w,407.),202.,.47);
    c=falling(c,p-vec2(.234*w,564.),142.,.14);
    c=falling(c,p-vec2(.79*w,182.),282.,.81);

    // The chart shifts toward portrait composition on narrow viewports.
    float portrait=1.-smoothstep(720.,1350.,w);
    vec2 a=vec2(.222*w,305.+portrait*62.)+drift;
    vec2 b=vec2(w*.097+portrait*50.,819.)-drift;
    float r=mix(83.,63.,portrait);
    c=orbitArc(c,p-vec2(a.x+531.,a.y+647.),841.,.44);
    c=orbitArc(c,p-vec2(b.x+.38*w,b.y-166.),.401*w,.38);
    c=mix(base,c,1.-.91*space);
    c=mix(c,vec3(.033,.054,.111),space*.64);
    c=moon(c,p-a,46.-portrait*16.);
    c=saturn(c,p-b,r*(1.-.048*framing));
    c=mix(c,marble(c,u-vec2(.878*w,745.),34.),1.-framing);
    c=star(c,u-vec2(.209*w,723.),12.,5.);
    // A cooler second impression for the ink behind the terminal glass.
    vec3 night=c*vec3(.94,.83,.99)+vec3(.014,.004,.017);
    return mix(c,mix(night,INK,.15),framing);
}

// {{scenes}}

void main() {
    w=1000.*resolution.x/resolution.y;
    px=1000./resolution.y;
    vec2 p=vec2(gl_FragCoord.x,resolution.y-gl_FragCoord.y)*px;
    t=seconds;
    grain=hash(gl_FragCoord.xy)-.5;
    // Reserve a dark opening for the cutters. Let the page margins fall into
    // shadow under the type, and restore the full plate in the chart view.
    vec2 uv=p/vec2(w,1000.);
    float well=1.-smoothstep(.118,.334,length((uv-vec2(.455,.46))*vec2(1.47,1.)));
    float top=1.-smoothstep(.08,.165,uv.y);
    float foot=smoothstep(.751,.835,uv.y);
    float left=(1.-smoothstep(.131,.208,uv.x))*(1.-smoothstep(.60,.71,uv.y));
    float right=smoothstep(.72,.777,uv.x);
    float margin=max(max(top,right),max(foot,left));
    float space=max(well,margin)*framing;
#if MODE == 1
    vec3 c=copper(p,space);
#else
    vec3 c=VIEW(p);
#if MODE >= 5
    // The optical plates have no paper grain or ink treatment.
    outColor=vec4(c*(1.-framing*(.27*well+.54*margin)),1.);
    return;
#else
    c=mix(c,INK,framing*(.055+.28*well+.51*margin));
#endif
#endif

    float fibers=wash(p*vec2(.42,1.2))*.034+wash(p*.084)*.017;
    c+=(grain*.074+fibers)*(.65+min(1.,c.g*1.25))*(1.-space*.45);
    outColor=vec4(c,1.);
}
