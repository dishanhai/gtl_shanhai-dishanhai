#version 150

// The game and the printed release strip share this plate. UV origin at upper left.
in vec2 uv;
out vec4 fragColor;
uniform float Phase;
uniform float PrintAspect;
uniform float Horizon;
uniform float ReadingMode;
uniform float Compact;
uniform float SpecialEdition;

const vec3 ink = vec3(.064,.15,.20);
const vec3 jade = vec3(.10,.39,.41);
const vec3 mist = vec3(.57,.74,.68);
const vec3 paper = vec3(1.,.93,.77);
const vec3 red = vec3(.91,.255,.12);
const vec3 gold = vec3(1.,.65,.20);
const float tau = 6.2831853;
float aa;

float hash(vec2 p) {
    vec3 a = fract(p.xyx * vec3(.1031,.1030,.0973));
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

float ridge(float x) {
    float i = floor(x);
    return mix(hash(vec2(i,1)),hash(vec2(i+1.,1)),fract(x)) - .5;
}

float solid(float distanceToEdge) {
    return 1. - smoothstep(-aa, aa, distanceToEdge);
}

float box(vec2 p, vec2 halfSize) {
    vec2 d = abs(p)-halfSize;
    return max(d.x,d.y);
}

mat2 turn(float a) { return mat2(cos(a),sin(a),-sin(a),cos(a)); }

float glint(vec2 p, float r) {
    vec2 d = abs(p);
    return solid(max(max(d.x,d.y)-r, (d.x*d.y/r - .038*r)*2.));
}

// Two ink passes for the dark outline and the inlaid dashes on the truss.
void orbit(inout vec3 c, vec2 p, float tilt, float r, float t, vec3 enamel, float body) {
    vec2 q = turn(tilt)*p;
    float a = atan(q.y*3.9, q.x + .00001);
    float d = abs(length(q*vec2(1,3.9))-r) / length(vec2(cos(a),sin(a)*3.9));
    if (q.y < 0. && body < 0.) return;
    c = mix(c,paper,solid(d-.029));
    c = mix(c,ink,solid(d-.024));
    c = mix(c,enamel,solid(d-.011));
    c = mix(c,ink,.9*solid(d-.014)*step(.82,fract(a*24./tau+t)));
    vec2 pin = q - r*vec2(cos(t*tau),sin(t*tau)/3.9);
    c = mix(c,ink,solid(length(pin)-.035));
    c = mix(c,paper,solid(length(pin)-.020));
}

void star(inout vec3 c, vec2 p, float t, float hatch) {
    float d = length(p), a = atan(p.y,p.x+.0001);
    float spokes = abs(fract(a*40./tau+.5)-.5);
    c = mix(c,red,solid(spokes*.05-.005)*solid(d-.41-.03*sin(a*10.)));
    c = mix(c,ink,solid(d-.307));
    c = mix(c,paper,solid(d-.294));
    c = mix(c,red,solid(d-.275));
    float corona = cos(12.*a+sin(d*40.)+tau*t);
    c = mix(c,gold,solid(length(p+vec2(.06,.075))-.183-.008*corona)*solid(d-.275));
    c = mix(c,paper,.95*solid(length(p+vec2(.082,.075))-.117));
    c = mix(c,ink,.48*hatch*solid(.195-d)*solid(d-.27));
    // The partly assembled shell leaves an opening towards the sun.
    vec2 shell = vec2(a/tau*22., d*14.);
    shell.x += .5*floor(shell.y);
    vec2 cell = abs(fract(shell)-.5);
    if (d>.14 && d<.303 && p.x-.50*p.y>.108) {
        c = mix(ink,mix(jade,mist,hash(floor(shell))),solid((max(cell.x,cell.y)-.41)*.063));
    }
    orbit(c,p,.29,.487,t,paper,d-.307);
    orbit(c,p,-.64,.427,-t,gold,d-.307);
}

void asteroid(inout vec3 c, vec2 p, float t, float hatch) {
    vec2 q = turn(.12*sin(tau*t))*p;
    float d = max(max(abs(q.x+.26*q.y)-.184,abs(q.y-.24*q.x)-.185),
                  max(abs(.65*q.x+q.y)-.205,abs(q.x-.73*q.y)-.226));
    c = mix(c,mist,solid(d-.008));
    c = mix(c,ink,solid(d));
    vec3 rock = q.x+q.y*.67<-.037 ? gold : q.y>.25*q.x ? jade : red;
    rock = mix(rock,ink,.57*hatch*step(.0,q.y+.45*q.x));
    c = mix(c,rock,solid(d+.018));
    c = mix(c,ink,solid(length(q+vec2(.066,.078))-.039));
    c = mix(c,red,solid(length(q+vec2(.073,.085))-.025));
    c = mix(c,ink,solid(length(q-vec2(.066,.018))-.025));
    for (int i=0;i<9;i++) {
        float k = float(i);
        float a = tau*(k/9.+.032*sin(tau*t+k));
        vec2 chip = turn(k)*p - (.28+.05*sin(k*13.))*vec2(cos(a),sin(a));
        c = mix(c,i%3==1 ? red : paper,solid(box(chip,vec2(.023,.016))));
    }
    orbit(c,p,-.17,.466,-t,mist,d);
    orbit(c,p,.92,.472,t,gold,d);
}

// Print the star field in fixed cells. Only the light in the larger stars changes.
vec3 sky(vec2 p, float t, float grain) {
    vec3 c = vec3(.026,.071,.156);
    vec2 q = turn(.36)*p;
    q.y *= 2.45;
    float d = length(q);
    float a = atan(q.y,q.x+.0001);
    float cloud = ridge(9.*q.x+3.*q.y)+.45*ridge(24.*q.y-7.*q.x)+.22*ridge(73.*q.x+47.*q.y);
    float winding = 2.*a+8.*log(1.+d*1.9)+.07*sin(tau*t);
    float arm = .5+.5*cos(winding + cloud*.76);
    float light = clamp(1.12-d*.77+.36*cloud,0.,1.);
    float dots = solid((length(fract(turn(.42)*p*79.)-.5)-.26)*.013);
    c += vec3(.043,.155,.22)*smoothstep(.0,1.,light+.1*cloud);
    c = mix(c, jade, light*arm*.84);
    c = mix(c, mist, dots*light*(.35+.59*arm));
    float dust = light*arm + .13*cloud + .32*(grain-.5);
    c = mix(c, mist, .88*step(.54,dust));
    c = mix(c, paper, .92*step(.72,dust));
    c = mix(c, gold, .76*solid(d-.27+.10*cloud)*arm);
    c = mix(c, paper, solid(d-.124-.023*cloud));
    // Parallel pen strokes trace the spiral in the spaces between the dots.
    float hair = abs(fract((winding+.06*cloud)*3./tau)-.5);
    c = mix(c, paper, .48*light*arm*solid(hair*.032-.0019));
    for(int i=0;i<3;i++) {
        float k = float(i);
        float scale = i==0 ? 6. : i==1 ? 14. : 29.;
        vec2 cell = floor(p*scale);
        float v = hash(cell+6.7*k);
        vec2 offset = .15+.7*vec2(hash(cell+27.3),hash(cell-17.2));
        vec2 delta = (fract(p*scale)-offset)/scale;
        float r = (.004+.008*v*v)/(1.+k);
        float sparkle = i>0 ? .90 : .78+.22*cos(tau*(t+v*13.));
        vec3 color = v<.45 ? mist : v<.86 ? paper : gold;
        float mark = solid(length(delta)-r);
        if (i==0 && v>.77) mark = max(mark,glint(delta,.048*sparkle));
        c=mix(c,color,mark*step(.31,v)*sparkle);
    }
    c=mix(c,paper,glint(p,.112+.016*sin(t*tau)));
    // The streak is a tapered pair of dry-brush strokes, with a bright leading point.
    for(int i=0;i<2;i++) {
        float u=fract(t+.54*float(i));
        vec2 tail=turn(.39)*(p-vec2(i==0 ? -.60 : .76,i==0 ? -.17 : .27));
        tail.x += u*1.24-.45;
        float pen = max(solid(abs(tail.y)-.005*(1.-tail.x*2.)),
                        solid(abs(tail.y-.013)-.002));
        float streak=pen*step(0.,tail.x)*(1.-smoothstep(.04,.45,tail.x));
        c=mix(c,paper,max(streak,glint(tail,.039))*smoothstep(.0,.22,u)*(1.-smoothstep(.52,.82,u)));
    }
    return c;
}

// A moonlit atlas for the archive and every edition without its own plate.
vec3 almanac(vec2 unit, float t) {
    vec2 p = (uv-vec2(.79,Horizon*.39))*unit;
    float size = min(Horizon,PrintAspect*.19);
    float grain = hash(floor(p*914.));
    vec2 q = p/size;
    q += .005*vec2(ridge(q.y*73.),ridge(q.x*80.))+.003*(grain-.5);
    aa = max(.002,fwidth(q.x)*.67);
    float edge = .57-.06*q.x+.075*ridge(q.x*5.)+.025*ridge(q.x*31.);
    float light = exp(-length(q)*1.36);
    vec3 c = mix(vec3(.027,.065,.131),vec3(.14,.38,.41),.8*light);
    float dots = length(fract(turn(.51)*q*48.)-.5);
    c = mix(c,mist,.31*step(dots,.23)*light);
    // Vary the density of the ink, keeping each pin fixed between frames.
    for (int i=0;i<3;i++) {
        float k = float(i);
        vec2 cell = p*(11.+k*k*14.);
        vec2 id = floor(cell)+13.2*k;
        float v = hash(id);
        vec2 delta = fract(cell)-.18-.64*vec2(hash(id+17.),hash(id+26.));
        float mark = 1.-smoothstep(.013,.055,length(delta));
        if (i==0 && v>.8) mark = glint(delta,.128+.024*sin(t*tau+v*21.));
        c=mix(c,v>.74 ? gold : paper,mark*step(.35,v)*(.91-.21*k));
    }
    // Off-register gold rim, parallel hatching and a crescent cut from cream ink.
    float d = length(q);
    float moon = max(d-.265,.242-length(q-vec2(.092,-.059)));
    float hatch = step(.65,fract(77.*(q.x+.62*q.y)));
    c=mix(c,gold,.65*solid(abs(d-.311)-.002));
    c=mix(c,gold,solid(moon-.008));
    c=mix(c,paper,solid(moon+.007)*(1.-.44*hatch*step(.11,q.y)));
    c=mix(c,gold,glint(q-vec2(.103,-.042),.112+.014*sin(t*tau)));
    const vec2 pins[7] = vec2[7](vec2(-1.58,-.15),vec2(-1.28,.12),vec2(-1.,-.01),
        vec2(-.76,.21),vec2(-.56,.065),vec2(-.63,-.17),vec2(-.95,-.25));
    for(int i=0;i<7;++i) {
        vec2 a=pins[i], b=pins[i==6 ? 2 : i+1];
        vec2 v=b-a;
        vec2 delta=q-a-v*clamp(dot(q-a,v)/dot(v,v),0.,1.);
        c=mix(c,mist,.74*solid(length(delta)-.003));
        c=mix(c,i%2==0 ? gold : paper,glint(q-a,i%2==0 ? .068 : .043));
    }
    // Three overlapping ridges continue from the exposed shoulder to both page margins.
    for(int i=0;i<3;++i) {
        float k=float(i);
        float h=edge-.16+k*.127+.095*ridge(q.x*3.8+9.*k)-.32*abs(sin(.83*q.x+k*.7));
        float slope = q.y-h;
        vec3 wash = mix(vec3(.16,.40,.42),vec3(.035,.108,.157),k*.47);
        wash += .054*step(.59,fract((q.x*.63+q.y)*61.))*(1.-smoothstep(.0,.28,slope));
        c=mix(c,wash,solid(-slope));
        c=mix(c,i==0 ? gold : mist,.76*solid(abs(slope)-.003));
    }
    // Reflected moonlight breaks up into short strokes across the lake.
    float lake = uv.y-.61;
    if (lake>0.) {
        float row=floor(lake*313.);
        float x=p.x+.037*ridge(row*7.);
        float chop=hash(vec2(floor(x*37.),row));
        float wave=1.-smoothstep(.0,.2,abs(fract(lake*313.)-.5));
        vec3 water=mix(vec3(.064,.19,.22),vec3(.023,.062,.107),lake*2.3);
        water+=vec3(.052,.108,.107)*chop*wave;
        float shine=(1.-smoothstep(.02,.055+lake*.73,abs(x)))*wave*step(.46,chop);
        c=mix(water,gold,shine*.74);
    }
    float shore=uv.y-.94+.28*abs(uv.x-.56)+.13*ridge(p.x*7.)+.024*ridge(p.x*81.);
    c=mix(c,vec3(.02,.045,.074),smoothstep(-.003,.001,shore));
    float shade = smoothstep(.38,.58,uv.x);
    return mix(vec3(.032,.063,.107),c,.19+.81*shade)+.065*(grain-.5);
}

// The lettering sits on the sky itself. Reduce the strength of bright ink in
// the reading measure without sampling the backdrop or drawing a page over it.
vec3 readingSky(vec3 c) {
    if (ReadingMode < .5) return c;
    float depth = smoothstep(Horizon-.055,Horizon+.035,uv.y);
    float edge = min(uv.x,1.-uv.x);
    float measure = smoothstep(.0,.105,edge);
    float strength = ReadingMode > 1.5 ? .27 : .145;
    vec3 night = vec3(.037,.061,.096);
    vec3 printInk = night + (c - night)*strength;
    if (ReadingMode > 2.5) printInk = vec3(.097,.097,.093);
    // At compact widths the controls may extend under the galaxy.
    float header = 1.-smoothstep(.36,.53,uv.x);
    float tools = smoothstep(Horizon-.13,Horizon-.077,uv.y) * Compact;
    vec3 skyInk = mix(c,night+(c-night)*.24,max(header*.56,tools*.90));
    return mix(skyInk,printInk,depth*(.43+.57*measure));
}

void main() {
    float t = floor(Phase*48.)/48.;
#ifdef PRINT_STRIP
    vec2 p = (uv-.5)*vec2(4.8,1.);
    aa = max(.0017,fwidth(p.x)*.66);
    float grain = hash(floor(p*315.));
    p += .0035*vec2(ridge(p.y*108.),ridge(p.x*122.)) + .002*(grain-.5);
    float hatch = solid((abs(fract((p.x-p.y*.6)*61.)-.5)-.18)*.016);
    vec3 c = sky(p,t,grain);
    if (p.x<-.84) star(c,(p+vec2(1.39,0.))*1.04,t,hatch);
    if (p.x>.84) asteroid(c,(p-vec2(1.39,0.))*1.04,t,hatch);
    fragColor=vec4(c+.076*(grain-.5),1.);
#else
    // The diagonal spiral bleeds into the margins. Keep the left side quiet for the title.
    vec2 unit = vec2(PrintAspect,1.);
    if (SpecialEdition < .5) {
        fragColor=vec4(readingSky(almanac(unit,t)),1.);
        return;
    }
    float size = min(Horizon,PrintAspect*.165);
    vec2 p = (uv-vec2(.744,Horizon*.48))*unit;
    vec2 field = p*2.15;
    aa = max(.001,fwidth(field.x)*.66);
    float grain = hash(floor(field*463.));
    vec2 wobble = .0035*vec2(ridge(field.y*177.),ridge(field.x*153.))+.002*(grain-.5);
    vec3 c = sky(field+wobble,t,grain);
    // Engraved, broken orbital tracks continue down the sides of the page.
    vec2 orbitPoint = turn(-.24)*((uv-vec2(.54,.54))*unit);
    orbitPoint.y *= 1.54;
    float r = length(orbitPoint)/max(.82,PrintAspect*.51);
    float angle = atan(orbitPoint.y,orbitPoint.x+.001);
    float line = solid(abs(r-.936)-.0012);
    float dash = solid(abs(r-.955)-.001)*step(.55,fract(angle*40.));
    c=mix(c,gold,(line*.48+dash*.4)*smoothstep(.12,.46,uv.y));
    float shade = smoothstep(.38,.61,uv.x);
    c = mix(vec3(.031,.066,.112),c,.22+.78*shade);
    vec2 a = (uv-vec2(.587,Horizon*.49))*unit/size + wobble;
    vec2 b = (uv-vec2(.902,Horizon*.47))*unit/size + wobble;
    aa = max(.0017,fwidth(a.x)*.66);
    float hatch = solid((abs(fract((a.x-a.y*.6)*61.)-.5)-.18)*.016);
    if (length(a)<.54) star(c,a,t,hatch);
    if (length(b)<.54) asteroid(c,b,t,hatch);
    fragColor=vec4(readingSky(c+.06*(grain-.5)),1.);
#endif
}
