// render.py supplies the GLSL 150 preamble and the announcement's print helpers.
uniform int Subject;
uniform bool Dark;

// Print on uncoated stock. Interpolate the inks at antialiased edges too.
const vec3 stock = vec3(.973,.963,.937);
const vec3 charcoal = vec3(.145,.137,.118);
const vec3 clay = vec3(.64,.26,.155);
const vec3 sage = vec3(.66,.68,.59);

vec3 overprint(vec3 color) {
    vec3 warm = mix(clay,stock,smoothstep(.46,.94,color.g));
    vec3 cool = mix(charcoal,sage,smoothstep(.16,.72,color.g));
    return mix(cool,warm,smoothstep(.0,.22,color.r-color.b));
}

// A second set of inks for the README. Keep the pen lines dark against lit faces.
vec3 nightPrint(vec3 color) {
    vec3 ivory = vec3(244.,236.,223.)/255.;
    vec3 peach = vec3(255.,174.,127.)/255.;
    vec3 warm = mix(vec3(.83,.33,.20),peach,smoothstep(red.g,gold.g,color.g));
    warm = mix(warm,ivory,smoothstep(gold.g,paper.g,color.g));
    vec3 cool = mix(vec3(30.,33.,37.)/255.,vec3(.33,.56,.60),smoothstep(ink.g,jade.g,color.g));
    cool = mix(cool,vec3(.71,.81,.77),smoothstep(jade.g,mist.g,color.g));
    return mix(cool,warm,smoothstep(-.015,.165,color.r-color.b));
}

// Fixed pinpricks along a dry-brushed band, behind the moving subject.
vec3 nightSky(vec2 p, float grain) {
    vec2 q = turn(.36)*p;
    q.x += float(Subject);
    float band = 1.-smoothstep(.0,.42,abs(q.y+.065*ridge(11.*q.x)));
    vec3 c = mix(ink,jade,band*(.28+.27*grain));
    vec2 cell = floor(q*13.);
    float seed = hash(cell);
    vec2 offset = .2+.6*vec2(hash(cell+5.3),hash(cell-13.));
    float radius = (.005+.005*seed)*(.76+.24*band);
    float fleck = solid(length((fract(q*13.)-offset)/13.)-radius);
    return mix(c,mist,fleck*step(.56-.24*band,seed));
}

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 v = b-a;
    return length(p-a-v*clamp(dot(p-a,v)/dot(v,v),0.,1.));
}

void stamp(inout vec3 c, float d, vec3 pigment) {
    c = mix(c,ink,solid(d-.012));
    c = mix(c,pigment,solid(d));
}

// Two segmented rotors orbit a split amethyst. The crack is a broken pen stroke.
void rift(inout vec3 c, vec2 p, float t, float hatch) {
    float d = length(p);
    float a = atan(p.y,p.x+.0001)/tau;
    float ticks = fract(32.*a+t);
    c = mix(c,gold,solid(abs(d-.391)-.031)*step(.84,ticks));
    float sectors = fract(8.*a-t);
    stamp(c,abs(d-.33)-.031, mix(mist,jade,step(.5,sectors)));
    c = mix(c,ink,solid(abs(d-.33)-.04)*step(.92,sectors));
    c = mix(c,paper,solid(abs(d-.27)-.007));
    vec2 q = turn(-.25)*p;
    float crack = segment(q,vec2(.02,-.39),vec2(-.058,.036));
    crack = min(crack,segment(q,vec2(-.058,.036),vec2(.054,-.023)));
    crack = min(crack,segment(q,vec2(.054,-.023),vec2(-.024,.39)));
    float crystal = abs(q.x)+abs(q.y)*.64-.195;
    vec3 facet = q.x*.54+q.y<0. ? mist : jade;
    stamp(c,crystal,mix(facet,ink,.52*hatch*step(.0,q.x-.42*q.y)));
    c = mix(c,red,solid(crack-.038-.01*sin(t*tau)));
    c = mix(c,paper,solid(crack-.016));
    orbit(c,p,.45,.464,t,gold,crystal);
    c = mix(c,paper,glint(q,.097+.024*sin(t*tau)));
}

// A coronal stream winds from the sun into the collector at lower right.
void harvest(inout vec3 c, vec2 p, float t, float hatch) {
    vec2 q = turn(-.63)*p;
    vec2 sun = q+vec2(.181,0.);
    float a = atan(sun.y,sun.x+.0001);
    float d = length(sun);
    float rays = cos(24.*a+tau*t);
    c = mix(c,gold,solid(d-.271-.026*rays)*step(.34,rays));
    stamp(c,d-.237,paper);
    c = mix(c,red,solid(d-.22));
    c = mix(c,gold,solid(length(sun+vec2(.046,.017))-.155-.014*sin(9.*a+tau*t)));
    c = mix(c,ink,.48*hatch*solid(d-.22)*step(.148,d));
    c = mix(c,paper,solid(length(sun+vec2(.08,.01))-.094));
    for (int i=-1; i<=1; ++i) {
        float k = float(i);
        float u = (q.x+.125)/.445;
        float path = k*(.037+.108*sin(u*3.14))+.028*sin(10.*u-tau*t);
        float lane = max(abs(q.y-path)-.012, abs(q.x-.096)-.219);
        c = mix(c,i==0 ? paper : gold,solid(lane));
        float flash = glint(vec2(u-fract(t+k*.33), q.y-path),.057);
        c = mix(c,paper,flash*smoothstep(0.,.1,u)*(1.-smoothstep(.9,1.,u)));
    }
    stamp(c,box(q-vec2(.385,0.),vec2(.06,.097)),red);
    stamp(c,box(q-vec2(.333,0.),vec2(.063,.165)),mist);
    float scoop = length(q*vec2(1.36,1.))-.402;
    stamp(c,max(abs(scoop)-.038,.221-q.x),jade);
    c = mix(c,paper,solid(max(abs(scoop+.028)-.008,.224-q.x)));
    c = mix(c,ink,solid(box(q-vec2(.353,0.),vec2(.013,.16)))*step(.55,fract(q.y*20.)));
}

// An exploded workbench, with a core floating between the two assembly plates.
void engine(inout vec3 c, vec2 p, float t, float hatch) {
    float lift = sin(t*tau);
    for (int side=-1;side<=1;side+=2) {
        vec2 q = vec2(p.x,p.y*float(side)-.232-.019*lift);
        float slab = abs(q.x)+abs(q.y)*2.45;
        float depth = abs(q.x)+abs(q.y-.07)*2.45;
        stamp(c,min(depth,slab)-.351,q.x<0. ? jade : red);
        stamp(c,slab-.351,mist);
        stamp(c,slab-.26,mix(ink,jade,hatch*.65));
        float rail = abs(q.x)-.287;
        stamp(c,box(vec2(rail,q.y+.081),vec2(.032,.101)),gold);
        c = mix(c,ink,solid(box(vec2(rail,q.y+.075),vec2(.032,.055)))*step(.5,fract(q.y*23.)));
    }
    float pulse = p.y+.032*lift;
    vec2 q = vec2(p.x,pulse);
    float gem = max(abs(q.x),.54*abs(q.x)+.9*abs(q.y))-.15;
    vec3 face = q.y<-.48*abs(q.x) ? paper : q.x<0. ? gold : red;
    stamp(c,gem,face);
    c = mix(c,ink,solid(gem)*hatch*.42*step(.0,q.x)*step(.0,q.y+.48*q.x));
    c = mix(c,paper,glint(q+vec2(.02,.037),.093+.024*lift));
}

// ME pattern cards sliding in staggered registers under a cloud-shaped seal.
void library(inout vec3 c, vec2 p, float t, float hatch) {
    vec2 q = turn(.20)*p;
    for (int i=0;i<3;++i) {
        float k = float(i)-1.;
        vec2 card = q-vec2(.096*k+.041*sin(tau*t-k),-.125*k+.023);
        float edge = box(card,vec2(.221,.21))-.028;
        stamp(c,edge,i==0 ? gold : i==1 ? red : paper);
        if (i==2) {
            stamp(c,edge+.035,jade);
            vec2 cell = abs(fract(card/.119+.5)-.5)*.119;
            float grid = max(box(cell,vec2(.041)),box(card,vec2(.161)));
            c = mix(c,ink,solid(grid-.009));
            c = mix(c,card.x>0. ? mist : gold,solid(grid));
            c = mix(c,paper,solid(grid)*hatch*.58);
        }
    }
    q = p-vec2(-.126,.206+.018*sin(tau*t));
    float cloud = min(length(q+vec2(.129,0.))-.107,length(q-vec2(.134,.01))-.096);
    cloud = min(cloud,min(length(q+vec2(.013,.063))-.139,box(q-vec2(.0,.054),vec2(.127,.052))));
    stamp(c,cloud-.019,jade);
    stamp(c,cloud,mist);
    c = mix(c,paper,solid(cloud)*solid(q.y+.032+.18*q.x));
    c = mix(c,ink,solid(box(q,vec2(.016,.071))));
    c = mix(c,ink,solid(abs(q.y+.073-abs(q.x))-.022)*step(abs(q.x),.069));
}

// Opposing pages bow at the spine. A small constellation rises over the spread.
void atlas(inout vec3 c, vec2 p, float t, float hatch) {
    float u = abs(p.x);
    float arch = .078*sin(u*7.3);
    float y = p.y+arch+.033*u;
    float cover = max(u-.394,abs(y-.218)-.185);
    stamp(c,cover,red);
    stamp(c,max(u-.371,abs(y-.185)-.186),gold);
    vec2 page = vec2(u,y+.017*sin(t*tau)*p.x);
    float leaf = max(page.x-.356,abs(page.y-.153)-.184);
    stamp(c,leaf,p.x<0. ? paper : mix(paper,mist,.48*hatch));
    c = mix(c,ink,solid(u-.012)*solid(leaf));
    for (int i=0;i<4;i++) {
        float line = abs(page.y-.07-.051*float(i))-.007;
        c = mix(c,jade,solid(max(line,abs(u-.18)-.106+.026*float(i%2))));
    }
    c = mix(c,red,solid(box(vec2(p.x-.214,y-.308),vec2(.032,.116))));
    vec2 a=vec2(-.302,-.196), b=vec2(-.151,-.318);
    vec2 d=vec2(.135,-.365), e=vec2(.313,-.227);
    vec2 mid=vec2(0.,-.214+.024*sin(t*tau));
    float wire=min(min(segment(p,a,b),segment(p,b,mid)),min(segment(p,mid,d),segment(p,d,e)));
    c=mix(c,ink,solid(wire-.006));
    c=mix(c,gold,solid(min(min(length(p-a),length(p-b)),min(length(p-d),length(p-e)))-.026));
    c=mix(c,ink,glint(turn(.785)*(p-mid),.112));
    c=mix(c,red,glint(p-mid,.157+.02*cos(t*tau)));
    c=mix(c,paper,glint(p-mid,.085));
}

// Three brush trails follow the same star with staggered tips.
void meteor(inout vec3 c, vec2 p, float t) {
    vec2 q=turn(.77)*p;
    float beat=sin(tau*t);
    q.x-=.045*beat;
    for(int i=-1;i<=1;i++) {
        float k=float(i);
        float u=(q.x+.218)/.69;
        float curl=.123*sin(3.15*u)+.015*sin(8.*u-t*tau);
        float trail=abs(q.y-.11*k+curl)-.038*(1.-u*.76);
        float end=.425-.034*k+.038*sin(tau*t+k);
        c=mix(c,i<0 ? red : i==0 ? gold : mist,solid(max(trail,max(-q.x-.22,q.x-end))));
        c=mix(c,paper,solid(abs(trail)-.004)*step(-.14,q.x)*step(q.x,end));
    }
    q.x+=.201;
    float a=atan(q.y,q.x+.0001);
    float ray=cos(4.*a+.26*beat);
    float shape=length(q)-.079-.206*pow(.5+.5*ray,4.);
    stamp(c,shape-.009,red);
    c=mix(c,gold,solid(shape+.021));
    c=mix(c,paper,glint(q,.186+.024*beat));
    c=mix(c,gold,glint(p-vec2(-.253,-.281),.081+.02*beat));
    c=mix(c,ink,glint(p-vec2(.294,.214),.115-.02*beat));
}

void main() {
    vec2 p=uv-.5;
    float t=Phase;
    aa=fwidth(p.x)*.74;
    float grain=hash(floor(p*226.));
    p+=.006*vec2(ridge(p.y*83.),ridge(p.x*91.))+.003*(grain-.5);
    float hatch=solid((abs(fract((p.x-p.y*.57)*43.)-.5)-.19)*.023);
    vec3 c=Dark ? nightSky(p,grain) : paper;
    // Fixed, sparse marginal stars leave the paper clear around each silhouette.
    for (int i=0; i<7; ++i) {
        float seed=float(i)+float(Subject)*9.;
        float a=tau*(float(i)+.23*float(Subject))/7.;
        vec2 pt=p-.432*vec2(cos(a),sin(a));
        float size=.022+.029*hash(vec2(seed,2.));
        vec3 mark=Dark ? (i%3==1 ? gold : paper) : (i%3==1 ? red : ink);
        c=mix(c,mark,i%2==0 ? glint(pt,size) : solid(length(pt)-.011));
    }
    if (Subject==0) rift(c,p,t,hatch);
    if (Subject==1) harvest(c,p,t,hatch);
    if (Subject==2) engine(c,p,t,hatch);
    if (Subject==3) library(c,p,t,hatch);
    if (Subject==4) atlas(c,p,t,hatch);
    if (Subject==5) meteor(c,p,t);
    if (Subject==6) star(c,p*1.16,t,hatch);
    if (Subject==7) asteroid(c,p*1.12,t,hatch);
    fragColor=vec4((Dark ? nightPrint(c) : overprint(c))+.048*(grain-.5),1.);
}
