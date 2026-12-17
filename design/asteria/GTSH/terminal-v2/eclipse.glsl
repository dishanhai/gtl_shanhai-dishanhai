// Second plate: the dark limb, a diamond ring and a sunlit debris belt.
const vec3 SUN_INK=vec3(.061,.052,.113);
const vec3 SUN_RED=vec3(.702,.236,.169);
const vec3 SUN_FIRE=vec3(1.,.707,.32);

vec3 corona(vec3 c,vec2 v,float r){
    float rad=length(v),d=rad-r;
    if(d>r*2.7)return c;
    vec2 axis=v/max(.01,rad);
    float angle=atan(v.y,v.x)/TAU+.5;
    float n=wash(axis*16.+t*.12);
    float wisp=rough(axis*6.+vec2(.14*t-d*.002,.04*t));
    float glow=exp(-abs(d)/r*2.47);
    float margin=wash(v*.12)*1.44+grain;
    float shaft=angle*192.+.21*n+.058*sin(t*.73+angle*TAU*36.);
    float seed=hash(vec2(floor(shaft),.694));
    float cut=(fract(shaft)-.5)*max(.01,rad)*TAU/192.;
    float tip=r*(.16+1.67*seed*seed*seed)*(.83+.52*wisp);
    float taper=1.-smoothstep(0.,tip+3.,d);
    float traces=nib(cut,(.34+seed*.86)*taper)*taper;
    float flame=d-r*(.114+.093*n+.102*wisp);
    c=mix(c,SUN_RED,sat(glow*(1.35+wisp)));
    c=mix(c,SUN_FIRE,fill(flame+margin*2.)*.88);
    c=mix(c,PAPER,fill(flame+margin*3.+r*.066)*.93);
    c=mix(c,GOLD,traces*(.82+grain*.22));
    c=mix(c,PAPER,nib(flame+margin+1.,.74)*.84);
    float ring=abs(d-.234*r+.8*margin);
    c=mix(c,SUN_FIRE,fill(ring-.63)*.76);
    float longRay=nib((fract(angle*32.+.071)-.5)*rad*TAU/32.,.58);
    c=mix(c,GOLD,longRay*(1.-smoothstep(.13*r,.63*r,d))*.85);
    c=mix(c,PAPER,nib(d+margin,3.45)*.99);
    // In the occulting disc, faint engraved lines turn with the unlit surface.
    if(d<3.) {
        vec3 rock=mix(SUN_INK,vec3(.212,.094,.159),.45+.37*wisp+.16*n);
        float contour=length(v-vec2(.56*r,-.83*r))+.46*margin;
        float grooves=hatch(contour,4.36,.62)*smoothstep(.51*r,.96*r,rad);
        rock=mix(rock,vec3(.566,.236,.216),grooves*.44);
        rock=mix(rock,SUN_RED,nib(d+5.7+margin,.6)*sat(-axis.x+.36));
        c=mix(c,rock,fill(d+.69*margin));
    }
    // One bead of escaping light, drawn as a diamond crossing the corona.
    vec2 q=v-r*vec2(cos(-.825+.14*sin(t*.22)),sin(-.825+.14*sin(t*.22)));
    float flare=length(q)/r;
    c=mix(c,GOLD,exp(-flare*9.)*.9);
    c=mix(c,PAPER,fill(starShape(rot(-.25)*q*vec2(1.08,.84),r*.41)));
    return mix(c,PAPER,fill(length(q)-r*.062+grain));
}

vec3 debris(vec3 c,vec2 p,float size,float offset,float speed) {
    // This arc follows the horizon, then curls over the distant right limb.
    float y=p.y-816.+.42*p.x-.000058*p.x*p.x+offset+42.*sin(p.x*.005+offset*.01);
    float base=(p.x+speed*t)/size;
    float id=floor(base);
    float seed=hash(vec2(id,offset));
    float k=hash(vec2(id,18.+offset));
    float r=size*(.035+.164*seed*seed);
    vec2 v=vec2((fract(base)-.32-.35*k)*size,y+(k-.5)*size*1.65);
    if(length(v)>r*1.65+2.)return c;
    vec2 q=rot(t*.075+seed*TAU)*v;
    q.y+=.22*v.x;
    float face=max(abs(q.x-.17*q.y)*.89,abs(q.y)*1.15);
    float side=max(abs(q.x*.57+q.y*.88),abs(q.x*.76-q.y*.74));
    float d=max(face,side)-r+grain*.83;
    vec3 brown=mix(vec3(.196,.118,.15),vec3(.464,.246,.224),sat(-v.y/r+.31));
    float crossline=hatch(q.x+.92*q.y+grain,4.,.64);
    vec3 rock=mix(brown,SUN_INK,sat(.6*crossline+step(q.x,.265*q.y)*.47));
    float facet=step(abs(q.x+.48*q.y),r*.22)*step(q.y,.11*r);
    rock=mix(rock,OCHRE,facet*.62);
    rock=mix(rock,GOLD,fill(d*-1.-1.66)*sat((-v.y-.55*v.x)/r));
    c=mix(c,SUN_INK,fill(d-1.13));
    return mix(c,rock,fill(d));
}

vec3 eclipse(vec2 p) {
    float thin=1.-smoothstep(690.,1400.,w);
    float r=mix(168.,84.,framing)*(1.-.43*thin);
    vec2 center=vec2(mix(.356,.221,framing)*w+thin*.06*w,363.-33.*framing);
    center+=vec2(5.*sin(.133*t),3.*cos(.16*t));
    vec2 v=p-center;
    float crosswind=p.y+.286*p.x-657.+38.*sin(p.x*.007);
    vec2 uv=vec2(.0037*(p.x-t*2.4),.009*crosswind);
    float ink=rough(uv);
    float dust=rough(vec2(.005*p.x-t*.019,.019*(crosswind+ink*62.)));
    float plume=abs(crosswind-ink*161.-dust*43.);
    float radial=1.-smoothstep(.74,3.84,length(v)/r);
    float mist=sat(1.-plume*.0036+ink*.35);
    vec3 c=mix(SUN_INK,vec3(.255,.114,.193),.5+ink*.53+mist*.39);
    c=mix(c,vec3(.706,.233,.175),sat(.61*radial+.48*mist+.34*dust)*(.52+.35*radial));
    c=mix(c,OCHRE,sat(.54+grain*.44+dust)*fill(plume+grain*17.-28.)*.46);
    float hairline=hatch(crosswind+ink*62.+grain,5.4,.6)*sat(mist*.48+dust*.4);
    c=mix(c,SUN_RED,hairline*.88);
    c+=sparks(p,23.,.76,9.)*.68+sparks(p,61.,1.13,1.)*.88;
    c=star(c,p-vec2(w*.691,241.),21.,7.);
    c=star(c,p-vec2(w*.695,608.),16.,5.);
    c=star(c,p-vec2(w*.124,439.),12.,17.);
    c=falling(c,p-vec2(.75*w,274.),187.,.5);
    c=corona(c,v,r);

    // A ragged skyline breaks the copper foil at the foot of the page.
    float x=p.x/w;
    float height=853.+31.*framing-114.*sin(3.09*x-.37)+81.*sin(x*4.13+1.97);
    float h=p.y-height+6.*wash(vec2(p.x*.041,81.))+grain;
    c=mix(c,SUN_RED,exp(-abs(h)*.009)*.52);
    c=mix(c,SUN_FIRE,fill(1.8*grain-h+5.*dust)*.85);
    c=mix(c,PAPER,nib(h+6.,1.)*.77);
    if(h>0.) {
        float band=h+51.*rough(p*vec2(.0032,.008))+11.*ink;
        float etch=hatch(band*.88+grain,6.5,.74);
        vec3 land=mix(vec3(.151,.079,.131),SUN_INK,smoothstep(.0,228.,h));
        land=mix(land,SUN_RED,etch*sat(.49+dust)*.75);
        land=mix(land,OCHRE,nib(band-28.+11.*ink,1.26)*.35);
        c=mix(c,land,fill(-h+2.));
    }
    // Keep the belt out of the cutting cavity. The only moving ore there is
    // the real voxel subject, even when the foreground is viewed close up.
    float well=1.-smoothstep(.136,.245,length((vec2(x,p.y*.001)-vec2(.455,.46))*vec2(1.,.74)));
    c=mix(c,SUN_INK,framing*well*.55);
    vec3 belt=debris(c,p,56.,-12.,2.8);
    belt=debris(belt,p,101.,36.,5.3);
    belt=debris(belt,p,167.,-62.,9.7);
    return mix(belt,c,well*framing);
}
