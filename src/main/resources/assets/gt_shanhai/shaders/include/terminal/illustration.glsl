// Two screen prints. Positions and all widths are fractions of the viewport height.
vec3 illHash(vec2 p) {
    vec3 a = fract(p.xyx * vec3(.1031, .1137, .0973));
    a += dot(a, a.yzx + 31.32);
    return fract((a.xxy + a.yzz) * a.zyx);
}

float illWash(vec2 p) {
    vec2 i = floor(p);
    vec2 u = fract(p);
    u = u*u*(3.0-2.0*u);
    return mix(mix(illHash(i).x, illHash(i+vec2(1,0)).x, u.x),
               mix(illHash(i+vec2(0,1)).x, illHash(i+1.0).x, u.x), u.y);
}

float illLine(float d, float w, float aa) {
    return min(1.0,w/aa) * (1.0-smoothstep(max(0.0,w-aa),w+aa,abs(d)));
}

float illSpark(vec2 p, float span, float aa) {
    vec2 a = abs(p)*vec2(1.26,1);
    float r = length(a);
    return illLine(r,.13*span,aa)
         + illLine(min(a.x,a.y),.077*span,aa)*(1.0-smoothstep(.0,span,r))
         + .23*(1.0-smoothstep(.0,span,r));
}

vec3 illStars(vec2 p, float cells, float blink, float aa) {
    vec2 uv = p*cells;
    vec3 h = illHash(floor(uv));
    vec2 q = (fract(uv)-.21-.58*h.xy)/cells;
    float w = .0004+.0011*h.z*h.z;
    float light = illLine(length(q),w,aa);
    if (cells<11.0 && h.z>.31) light += illSpark(q,.009+.011*h.x,aa);
    light *= smoothstep(.23,.64,h.z)*(.73+.25*sin(19.0*blink+38.0*h.x));
    return mix(vec3(.52,.74,1),vec3(1,.87,.58),h.y)*light;
}

// Lit shards on a second track above the planet. Only the narrow belt needs faceting.
vec3 illFragments(vec3 sky, vec2 orbit, float d, float t, float aa) {
    if (abs(d)>.079) return sky;
    float u = atan(orbit.y,orbit.x)*12.0+.53*sin(2.0*t);
    vec3 h = illHash(vec2(floor(u),29));
    float size = .003+.020*h.y*h.y;
    vec2 q = vec2((fract(u)-.35-.30*h.x)*.088,d-.093*(h.z-.5));
    q.x += q.y*(.8*h.y-.45);
    float edge = max(abs(q.x-.2*q.y)-.82*size,abs(q.y+.15*q.x)-.68*size);
    edge = max(edge,max(abs(q.x+q.y)-1.11*size,abs(q.x-q.y)-1.02*size));
    vec3 stone = mix(vec3(.16,.12,.34),vec3(.40,.31,.62),smoothstep(-aa,aa,q.y+.41*q.x));
    stone += vec3(.25,.34,.37)*smoothstep(-aa,aa,q.y-.42*q.x-.26*size);
    stone += vec3(.38,.53,.74)*illLine(edge,.0008,aa);
    return mix(stone,sky,smoothstep(-aa,aa,edge));
}

// A short trail lies behind the head (+x). Fade before the flight wraps, never reverse.
float illMeteor(vec2 trail, float flight, float aa) {
    if (abs(trail.y)>.023 || abs(trail.x-.08)>.106) return 0.0;
    float fade = smoothstep(.10,.29,flight)*(1.0-smoothstep(.68,.92,flight));
    float tail = smoothstep(-aa,.005,trail.x)*(1.0-smoothstep(.0,.174,trail.x));
    float brush = .78*illLine(trail.y,.00096,aa)+.17*illLine(trail.y,.004,aa);
    return fade*(.82*illSpark(trail,.015,aa)+tail*brush);
}

// Long dry-brush strokes. The luminous edge follows the same warped band as the wash.
vec3 illSky(vec2 p, float y, bool dusk, float t, float aa) {
    vec3 low = dusk ? vec3(.94,.57,.24) : vec3(.55,.41,.86);
    vec3 mid = dusk ? vec3(.52,.23,.28) : vec3(.19,.19,.51);
    vec3 high = dusk ? vec3(.061,.082,.21) : vec3(.038,.059,.19);
    vec3 c = mix(low,mid,smoothstep(-.15,.24,p.y));
    c = mix(c,high,smoothstep(.15,.9,y));
    vec2 flow = vec2(sin(t),cos(t));
    float drift = .12*sin(4.6*p.x+.2*flow.x);
    float v = dusk ? p.y-.23*p.x-.07-drift : p.y-.48+.37*p.x+.21*sin(3.2*p.x+.23*flow.x);
    vec2 q = vec2(p.x*2.6,v*7.0)+.14*flow;
    float stain = illWash(q);
    float ink = illWash(q*2.4+.57*stain+.28*flow);
    float fiber = illWash(vec2(5,63)*q+.8*ink);
    float path = v+.13*stain+.04*ink;
    float f = abs(path);
    float belt = 1.0-smoothstep(.01,.32,f);
    float pigment = belt*(.56*stain+.30*ink+.14*fiber);
    vec3 dye = dusk ? vec3(1,.58,.28) : mix(vec3(.62,.36,.98),vec3(.21,.87,1),stain);
    c += dye*(.38*pigment+.15*smoothstep(.43,.48,pigment)
           + .17*illLine(path-.025,.002,aa)*ink+.15*illLine(path+.07,.001,aa)*fiber);
    c += (stain-.5)*.051+(fiber-.5)*.036;
    vec2 stars = p+(dusk ? vec2(2.34) : vec2(8.29,4.17));
    c += illStars(stars,9.0,t,aa) + (.55+.72*belt)*illStars(stars+1.46,32.0,t,aa);

    // A sketched orbital arc and its slowly travelling glint.
    float radius = dusk ? 1.23 : .98;
    vec2 orbit = p-(dusk ? vec2(.84,-.65) : vec2(.64,-.39));
    float d = length(orbit)-radius;
    c += dye*(.36*illLine(d,.00075,aa)+.18*illLine(d-.014,.0006,aa));
    if (!dusk) c = illFragments(c,orbit,d-.073,t,aa);
    else {
        float phase = fract(8.0*t/6.2831853+.38);
        float streamer = p.y+.38*p.x-.71;
        float head = p.x-.38-.19+1.17*(phase-.38);
        float fade = smoothstep(.0,.20,phase)*(1.0-smoothstep(.78,1.0,phase));
        float tail = smoothstep(.0,.008,head)*(1.0-smoothstep(.0,.29,head));
        c += vec3(1,.75,.49)*fade*(illSpark(vec2(head,streamer),.019,aa)
            +tail*(.73*illLine(streamer,.0012,aa)+.15*illLine(streamer,.005,aa)));
    }
    float flight = fract(12.0*t/6.2831853);
    vec2 trail = vec2(p.x-.46+.8*flight,p.y-.205-.28*p.x);
    c += (dusk ? vec3(1,.84,.59) : vec3(.61,.90,1))*illMeteor(trail,flight,aa);
    float phi = 2.13+.49*sin(2.0*t);
    c += illSpark(orbit-radius*vec2(cos(phi),sin(phi)),.024,aa)*vec3(1,.94,.80);
    return c;
}

vec3 illSun(vec3 c, vec2 p, float t, float aa) {
    float r = length(p);
    c += vec3(1,.50,.13)*(.28/(1.0+38.0*r*r));
    if (r>.26) return c;
    vec3 gold = vec3(1,.78,.34);
    vec3 cream = vec3(1,.96,.76);
    float a = atan(p.y,p.x+.00001);
    float b = sin(9.0*a-3.0*t);
    float spokes = abs(fract(a*5.729578+t*.95493+.5)-.5);
    float extent = .143+.024*b+.013*sin(17.0*a+4.0*t);
    float spoke = illLine(spokes*r*.17453,.0009,aa)*(1.0-smoothstep(extent,extent+.008,r));
    c += gold*(.51*spoke + .43*illLine(r-.102,.0012,aa)
           + .28*illLine(r-.136,.00065,aa)+.45*illLine(r-.167,.0008,aa)*smoothstep(-.2,.33,b));
    float petal = .116+.005*sin(12.0*a+2.0*t)+.002*sin(24.0*a-2.0*t);
    c += cream*.48*illLine(r-petal,.00095,aa);
    vec2 flare = p-.136*vec2(cos(5.0*t),sin(5.0*t));
    c += cream*(.39-.39*cos(8.0*t))*illSpark(flare,.017,aa);
    float limb = r-.091-.00049*sin(37.0*a)-.00024*cos(71.0*a);
    vec3 disc = mix(vec3(1,.68,.27),vec3(1,.99,.82),smoothstep(-.088,.044,p.y));
    float cloud = illWash(p*vec2(20,158)+vec2(.76*sin(3.0*t),7.7));
    disc -= vec3(0,.088,.16)*smoothstep(.56,.63,cloud);
    c = mix(disc,c,smoothstep(-aa,aa,limb));
    c += cream*(.36*illLine(limb,.002,aa)+.12*(1.0-smoothstep(.0,.022,abs(limb))));
    c += cream*illSpark(p-vec2(.126,.108),.029,aa);
    c += cream*illSpark(p-vec2(-.138,.042),.019,aa);
    return c;
}

// Project each point onto the painted ellipse. Its halo shares the ring's depth mask.
vec3 illRingLight(vec3 c, vec2 q, float radius, float phase, float span, vec3 tint, float aa) {
    vec2 point = radius*vec2(-sin(phase),cos(phase)/4.65);
    vec2 delta = q-point;
    if (abs(delta.x)>span || abs(delta.y)>span) return c;
    float halo = 1.0-smoothstep(.0,span,length(delta));
    return c*(1.0-.34*halo)+tint*(.88*illSpark(delta,span,aa)+.12*halo*halo);
}

vec3 illPlanet(vec3 c, vec2 p, float t, float aa) {
    float r = length(p);
    vec3 lilac = vec3(.85,.73,1);
    vec3 ice = vec3(.58,.92,1);
    c += vec3(.35,.19,.73)*(.52/(1.0+44.0*r*r));
    if (r>.28) return c;
    vec2 q = mat2(.9063,-.4226,.4226,.9063)*p;
    float edge = r-.085;
    float band = length(q*vec2(1,4.65));
    float width = aa*mix(1.0,4.65,smoothstep(.0,.025,abs(q.y)));
    float opacity = smoothstep(.111,.114,band)*(1.0-smoothstep(.158,.161,band));
    float line = illLine(band-.105,.0015,width)+illLine(band-.126,.003,width)
               + illLine(band-.168,.0016,width)+illLine(band-.188,.0011,width);
    float silk = .76+.18*sin(360.0*band)+.06*cos(142.0*band);
    vec3 glaze = mix(lilac,ice,smoothstep(-.147,.13,q.x));
    if (edge<aa) {
        vec3 n = vec3(p/.085,sqrt(max(0.0,1.0-dot(p,p)/(.085*.085))));
        float lat = (q.y-.014*n.z)/.085;
        float wind = illWash(vec2(q.x*13.0+.42*sin(2.0*t),lat*10.0))+.12*sin(lat*48.0);
        float sun = dot(n,vec3(-.72,.62,-.31));
        vec3 body = mix(vec3(.10,.065,.26),vec3(.51,.29,.81),smoothstep(-.76,.08,sun));
        body = mix(body,vec3(.37,.76,.98),smoothstep(.0,.56,sun));
        body += .12*lilac*smoothstep(.49,.55,wind)*(.66+.38*sun);
        body += ice*illLine(sun-.27,.012,.02)*.35;
        body += ice*.46*(1.0-smoothstep(.0,.24,n.z));
        c = mix(body,c,smoothstep(-aa,aa,edge));
    }
    c += lilac*.74*illLine(edge,.001,aa);
    float front = max(1.0-smoothstep(-aa,aa,q.y),smoothstep(-aa,aa,edge));
    c = mix(c,glaze*silk,front*opacity*.93);
    c += (.47*line+.23*opacity)*front*glaze;
    if (front>.0 && abs(q.y)<.056 && abs(q.x)<.19) {
        vec3 lights = illRingLight(c,q,.168,8.0*t,.016,ice,aa);
        lights = illRingLight(lights,q,.126,12.0*t,.012,lilac,aa);
        c += (lights-c)*front;
    }
    vec2 moon = p-vec2(-.098+.01*sin(t),.111+.007*cos(t));
    float satellite = length(moon)-.010;
    c = mix(c,vec3(.27,.19,.53),1.0-smoothstep(-aa,aa,satellite));
    c += ice*(.81*illLine(satellite,.0012,aa)
        +.62*illLine(length(moon+vec2(.004,-.004)),.005,aa));
    c += ice*illSpark(p-vec2(.129,.104),.024,aa);
    c += lilac*illSpark(p+vec2(.144,.039),.016,aa);
    return c;
}

// Tapered ridgelines and facets cut with a second, oblique hatch.
float illRock(float x) {
    float k = floor(x);
    return mix(illHash(vec2(k,11)).x,illHash(vec2(k+1.0,11)).x,fract(x));
}

vec3 illRange(vec3 sky, vec2 p, float y, bool dusk, float t, float aa) {
    vec3 mist = dusk ? vec3(.81,.39,.27) : vec3(.40,.34,.72);
    vec3 rock = dusk ? vec3(.13,.093,.19) : vec3(.058,.066,.18);
    vec3 rim = dusk ? vec3(1,.75,.41) : vec3(.60,.72,1);
    float openValley = dusk ? smoothstep(.025,.31,abs(p.x)) : smoothstep(.11,.34,abs(p.x));
    float pan = .008*(sin(2.0*t)+.23*sin(5.0*t));
    float haze = .025*(1.0-cos(6.0*t));
    for(int i=0;i<3;i++){
        float j = float(i);
        float ridge = p.x + pan*(.14+.22*j*j);
        float x = (dusk ? ridge*6.0 : -ridge*7.3+72.183)+28.41*j;
        float peak = illRock(x)+.41*illRock(3.1*x)+.17*illRock(12.9*x)+.06*illRock(37.0*x);
        float h = .084-.041*j + (.047+.101*openValley)*peak;
        if(!dusk) {
            float shelf = smoothstep(.49,.57,illRock(x*.78));
            float ledge = .116*shelf-.036*peak;
            h += openValley*ledge-.024*(1.0-openValley);
        }
        float depth = h-y;
        vec3 slope = mix(mist,rock,.28+.29*j);
        float strata = illRock(x*11.6+depth*17.0);
        slope += rim*(.075*smoothstep(.46,.56,strata)+.06*smoothstep(.65,.75,strata))
            *(1.0-smoothstep(0.0,.092,depth));
        slope += rim*.27*illLine(depth,.0013,aa);
        slope = mix(slope,rock,.41*smoothstep(.0,.12,depth));
        if (depth>-.032 && depth<aa) {
            float wisp = .6+.4*sin(20.0*p.x-4.0*t+j);
            sky += rim*haze*wisp*smoothstep(-.032,-.005,depth);
        }
        sky = mix(sky,slope,smoothstep(-aa,aa,depth));
    }
    return sky;
}

vec3 illustration(vec2 uv, vec2 resolution, float seconds, vec2 focus, int scene) {
    float aa = 1.0/max(1.0,resolution.y);
    vec2 p = (uv-focus)*vec2(resolution.x*aa,1);
    bool dusk = scene==0;
    float t = mod(seconds,120.0)*.0523598776;
    vec3 printColor = illSky(p,uv.y,dusk,t,aa);
    printColor = dusk ? illSun(printColor,p,t,aa) : illPlanet(printColor,p,t,aa);
    if(uv.y<.41) printColor = illRange(printColor,p,uv.y,dusk,t,aa);
    float grain = illHash(floor(uv*resolution)).x-.5;
    return clamp(printColor*(1.0+.104*grain)+.032*grain,0.0,1.0);
}
