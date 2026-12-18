#version 150

// The game and the printed release strip share this plate. UV origin at upper left.
in vec2 uv;
out vec4 fragColor;
uniform float Phase;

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

void main() {
    float t = floor(Phase*48.)/48.;
    vec2 p = (uv-.5)*vec2(4.8,1.);
    aa = max(.0017,fwidth(p.x)*.66);
    float grain = hash(floor(p*315.));
    p += .0035*vec2(ridge(p.y*108.),ridge(p.x*122.)) + .002*(grain-.5);
    float hatch = solid((abs(fract((p.x-p.y*.6)*61.)-.5)-.18)*.016);
    vec3 c = sky(p,t,grain);
    if (p.x<-.84) star(c,(p+vec2(1.39,0.))*1.04,t,hatch);
    if (p.x>.84) asteroid(c,(p-vec2(1.39,0.))*1.04,t,hatch);
    fragColor=vec4(c+.076*(grain-.5),1.);
}
