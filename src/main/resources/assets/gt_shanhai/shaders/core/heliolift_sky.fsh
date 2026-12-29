#version 150

// A plate behind the model. No survey results, beam ids or production state enter this pass.
uniform vec4 Scene;  // one turn in radians, resolved style, high contrast, M K G F A B O
uniform vec4 View;   // model centre to the four terminal edges (left, top, right, bottom) in view radii
uniform vec4 Weights; // clouds, arcs, grid, bands. Limb uses the remaining weight across both banks.
uniform vec4 Tones;   // the previous illustration keeps its own reference while receding
uniform float LimbTone;
uniform vec4 LiftWeights; // field lines, honeycomb, focal array, stellar wind
uniform vec4 LiftTones;
in vec2 point;
out vec4 fragColor;

const vec3 IVORY = vec3(1., .90, .77);
const vec3 OCHRE = vec3(.76, .44, .235);
const vec3 ROSE  = vec3(.72, .425, .51);

// Fixed grain. Only the sampling paths move, never the lattice.
float speck(vec2 cell) {
    vec3 p = fract(cell.xyx * vec3(.1031, .11369, .13787));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float wash(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3. - 2.*f);
    return mix(mix(speck(i), speck(i+vec2(1,0)), f.x),
               mix(speck(i+vec2(0,1)), speck(i+1.), f.x), f.y);
}

float cloud(vec2 p) {
    mat2 m = mat2(1.63, 1.24, -1.24, 1.63);
    float f = .54*wash(p);
    p = m*p + 13.2;
    f += .26*wash(p);
    p = m*p - 27.6;
    f += .13*wash(p);
    return f + .07*wash(m*p);
}

float bell(float x) { return exp2(-x*x); }
float stroke(float x, float width, float aa) {
    aa = max(aa, .00001);
    return (1. - smoothstep(width, width+aa, abs(x))) * min(1., .52 + width/aa);
}
float stroke(float x, float width) { return stroke(x, width, fwidth(x)); }

// Reject subpixel hatching instead of letting closely spaced lines beat against the pixel grid.
float hatching(float angle) {
    return .5 + .5*cos(angle)*(1.-smoothstep(1.8, 3.14, fwidth(angle)));
}

float pinholes(vec2 p, float seed, float phase, float threshold) {
    vec2 cell = floor(p);
    float q = speck(cell + seed);
    vec2 offset = fract(p) - .18 - .64*fract(q*vec2(73.1, 217.3));
    float size = max(.021 + .012*fract(53.*q), .51*fwidth(p.x));
    float d = length(offset);
    float core = bell(d/size) + .17*bell(d/(size*3.));
    float rays = bell(offset.x*60.) * bell(offset.y*7.) +
                 bell(offset.y*60.) * bell(offset.x*7.);
    return smoothstep(threshold, 1., q) * (.72 + .25*cos(phase*2. + 512.*q))
           * (core + .43*rays*smoothstep(.97, 1., q));
}

// A local stroke has a beginning and an end inside the changeover. Reversing the
// same weight retraces it, including a second selection made before it finishes.
float reveal(float weight, float order, float feather) {
    float start = clamp(order, 0., 1.) * (1. - feather);
    return smoothstep(start, start + feather, weight);
}

// Two ink washes meet along a dark, torn dust lane. The granular edge moves last.
vec3 clouds(vec2 p, float t, float s, float w) {
    vec2 drift = vec2(cos(t), sin(t));
    vec2 axis = mat2(.88, .475, -.475, .88)*p;
    vec2 q = axis * vec2(1.35, 2.1) + vec2(4.3*s, 7.1);
    float shape = cloud(q + .23*drift);
    float fold = cloud(q*2.35 + vec2(shape, -shape)*2.4 - .19*drift.yx);
    float lace = cloud(q*7. + 3.2*fold + vec2(.12*sin(t*2.), .24*cos(t)));
    float lane = axis.y + .11*sin(axis.x*2.6 + .35*drift.x)
                 + (shape-.5)*.83 + (fold-.5)*.43 + (lace-.5)*.15;
    float broad = bell(lane*1.95);
    float gas = broad * (.22 + .95*fold + .36*lace) * (.4 + .6*shape);
    float rim = bell((lane+.09)*9.) + .53*bell((lane-.17)*14.);
    float fracture = smoothstep(-.18, .16, lane) * (1. - smoothstep(.02, .17, lane));
    vec3 pigment = mix(OCHRE, ROSE, smoothstep(.12, .88, fold+.12*p.x));
    float dust = wash(86.*q + 2.8*lace);
    float filigree = bell((lane+.105)*18.)*(.18+.82*dust);
    vec3 ink = pigment*(.095*broad + .38*gas) + IVORY*(rim*.34*lace + .11*gas*gas + .12*filigree);
    vec3 gasLight = ink*(1. - .94*fracture) * (.56 + .52*lace + .22*dust);
    if (w >= 1.) return gasLight;
    // A front follows the actual diagonal dust lane. Fine grain lags behind the gas.
    float rank = .43 + .235*axis.x + .21*abs(lane) + .22*(fold-.5) + .13*(lace-.5);
    float front = reveal(w, rank, .43);
    float grains = reveal(w, rank+.14*dust, .27);
    return gasLight * (.17*w + .60*front + .23*grains);
}

// Travelling wavefronts run tangentially around the model.
// These open curves never identify an emitter or indicate a channel status.
vec3 caustics(vec2 p, float t, float s, float w) {
    vec2 u = mat2(.921, -.389, .389, .921)*p;
    float a = atan(u.y + .00001, u.x);
    float phase = a*3. + t*2.;
    float r = length(u*vec2(.84, 1.23));
    float offset = .074*sin(phase) + .027*cos(2.*a-t);
    vec3 c = vec3(0.);
    for (int i=0; i<3; ++i) {
        float n = float(i);
        float crest = r - (1.025 + .175*n) + offset*(1.-n)
                      + .083*sin(4.*a - t + n*1.75 + s);
        float span = .038 + .046*(.5 + .5*cos(a*3. + 1.5*n + t));
        float wave = .5 + .5*cos(phase - n*1.9 + 1.3*sin(a*2.-t));
        float lobe = wave*wave;
        float strand = crest / span;
        float body = bell(strand);
        float filaments = hatching(19.*strand);
        float light = body*(.19 + .13*filaments) + .34*stroke(crest,.0016)
                      + .14*stroke(crest - span*.6, .0007);
        vec3 hue = mix(OCHRE, ROSE, n*.38);
        float arc = 1.;
        if (w < 1.) {
            // Grow both ends of each elliptical strand from its own moving crest.
            float angle = a - .76 - n*1.93 + .15*sin(t);
            float rank = .5 - .46*cos(angle) + .07*(n-1.) + .04*clamp(strand,-1.,1.);
            arc = .13*w + .87*reveal(w, rank, .32);
        }
        c += hue*(light*(.24 + .95*lobe) + .058*bell(crest*5.))*arc;
        c += IVORY*(.27*bell(crest*68.)*lobe*lobe)*arc;
    }
    return c;
}

// Nearest cell on a staggered lattice, shared by the blueprint and the curved shell.
const float HEX_HALF = .8660254;
const vec2 HEX_PITCH = vec2(2.*HEX_HALF, 3.);
vec2 hexCell(vec2 uv, out vec2 cell) {
    vec2 a = mod(uv, HEX_PITCH)-.5*HEX_PITCH;
    vec2 b = mod(uv+.5*HEX_PITCH, HEX_PITCH)-.5*HEX_PITCH;
    vec2 q = dot(a,a)<dot(b,b) ? a : b;
    cell = floor((uv-q)*2./HEX_PITCH+.5);
    return q;
}

// The three rhombi of a hexagon are the visible faces of an isometric block.
vec3 drafting(vec2 p, float t, float s, float w) {
    const float h = HEX_HALF;
    vec2 uv = p*5.8;
    float pixel = fwidth(uv.x)/h;
    vec2 cell;
    vec2 q = hexCell(uv,cell);
    float plate = speck(cell+vec2(31.,floor(s*6.+.5)));
    float crest = max(q.x*.5, -q.x*.5)+h*q.y;
    bool top = crest<0.;
    vec2 f = (top ? vec2(-crest, abs(q.x)-crest) : vec2(abs(q.x), crest))/h;
    float edge = min(min(f.x,f.y),min(1.-f.x,1.-f.y));
    // A slower transverse drift offsets the return sweep, keeping a full 18-second period.
    float rake = p.x*3.4+p.y*1.7-t*2.+.42*plate+.55*sin(p.y*2.-t);
    float strength = .5+.5*cos(rake);
    float lit = strength*strength;
    float graphite = 1.-smoothstep(0.,pixel,edge);
    float node = bell(length(q)*31.);
    vec3 c = OCHRE*(.038 + (.062+.12*lit)*graphite) + IVORY*node*.38;
    float facet = top ? .17 : (q.x<0. ? .09 : .035);
    float cuts = 1.-smoothstep(.002,.002+pixel,abs(edge-.10));
    float hatch = .5+.5*cos((f.x-f.y)*43.);
    float etched = .5+.5*sin(6.*(f.x+f.y)+t+plate*14.);
    float section = top ? .04*etched : .105*hatch*etched;
    float face = (facet+section)*smoothstep(.09,.14,edge);
    vec3 alloy = mix(OCHRE, IVORY, .45*lit);
    c += alloy*(face+.15*cuts+.09*graphite)*(.48+1.15*lit)*smoothstep(.48,.76,plate);
    if (w < 1.) {
        // Set out the vertices, trace the edges, then hatch each rhombus in turn.
        float row = .42 + .039*cell.x - .041*cell.y + .18*(plate-.5);
        float faceDelay = top ? .0 : (q.x<0. ? .095 : .19);
        float trace = reveal(w, row + .08*length(q) - .15, .30);
        float tile = reveal(w, row + faceDelay + .085*f.y, .32);
        c *= .13*w + .87*mix(tile,trace,clamp(graphite+node,0.,1.));
    }
    return c;
}

// Fan of seven engraved bands. The selected reference changes the bright fold.
vec3 dispersion(vec2 p, float t, float s, float w) {
    vec2 u = mat2(.99, .141, -.141, .99)*p;
    float fluting = .042*sin(2.8*u.x+t) + .018*cos(5.1*u.x - 2.*t);
    float z = (u.y + .07*cos(2.*u.x) + fluting) / (.066 + .116*length(vec2(u.x,.25)));
    float stripe = z + 3.;
    float band = clamp(floor(stripe+.5), 0., 6.);
    float bend = stripe - band;
    float selected = 1.-step(.45,abs(band-s*6.));
    float glint = .5 + .5*cos(3.*u.x + .62*band - t*2.);
    float split = bell((stripe - 6.*s)*.65);
    float span = bell(z*.27);
    float fine = .2 + .8*hatching(37.*z + 1.5*sin(6.*u.x+t));
    float fibers = .28 + .72*wash(vec2(u.x*3. + .7*cos(t), z*40.));
    // Measure the continuous coordinate before folding it into individual bands.
    float pixel = fwidth(stripe);
    vec3 ink = mix(vec3(.72,.43,.60), vec3(.98,.63,.25), clamp(stripe/6.,0.,1.));
    vec3 c = ink*(span*.08 + .19*bell(bend*3.2)*(.54+glint) + .12*span*fine*fibers);
    c += mix(IVORY, ink, .36)*(.19*stroke(bend, .009, pixel) + .25*split*fibers*glint);
    c += IVORY*selected*(.32*bell(bend*7.) + .27*stroke(bend, .014, pixel))*(.48+.52*glint);
    if (w < 1.) {
        // The bright fold splits first. The other six follow along their flutes.
        float distanceFromFold = abs(band-6.*s) / max(6.*s,6.-6.*s);
        float spread = .55*distanceFromFold + .23*abs(u.x) + .09*abs(bend);
        c *= .14*w + .86*reveal(w, spread, .38);
    }
    return c;
}

// An oblique stellar limb with grain flowing under arching prominences.
vec3 limb(vec2 p, float t, float s, float w) {
    vec2 q = mat2(.993, -.118, .118, .993)*p;
    float x = q.x;
    float h = .35 + .085*x*x - q.y;
    vec2 flow = vec2(.18*cos(t), .18*sin(t));
    float grains = cloud(vec2(x*5., h*8.) + flow);
    float pen = cloud(vec2(13.*x, 38.*h) + 1.9*grains + flow.yx);
    float edge = h - .042*(pen-.5) - .026*(grains-.5);
    vec3 ash = mix(OCHRE, ROSE, s*.52);
    vec3 c = ash*(.21*exp2(-abs(edge)*5.)) + IVORY*(.31*exp2(-abs(edge)*53.));
    float knots = wash(vec2(112.*x,64.*h) + 3.2*pen + 2.*flow);
    float ridges = hatching(edge*194.+8.*grains+3.*pen);
    float face = .025 + .16*pen + .10*grains + .08*knots + .065*ridges;
    c += ash*face*(1. - smoothstep(-.04,.01,edge))*exp2(-abs(edge)*2.);
    c += IVORY*stroke(edge,.002)*.28;
    if (w < 1.) c *= .15*w + .85*reveal(w, .38*abs(edge) + .12*grains, .50);
    float arch = 0.;
    for (int i=0; i<3; ++i) {
        float n = float(i);
        float center = i==0 ? -1.095 : (i==1 ? -1.28 : 1.18);
        float height = (i==0 ? 1.08 : (i==1 ? .46 : .84))*(1.+.083*cos(t+n*2.));
        float span = i==0 ? .367 : (i==1 ? .241 : .32);
        float lean = (i==2 ? -.12 : .13) + .076*sin(t+2.*n);
        // The two footpoints remain anchored to the limb as the loop rises.
        float rise = w >= 1. ? 1. : reveal(w, .11+.13*n, .62);
        height *= .56+.44*rise;
        vec2 k = vec2((x-center + h*lean)/span, h/height);
        float tilt = atan(k.y, k.x+.00001);
        float curve = length(k) - .87 + .061*sin(3.*tilt+t) + .092*(grains-.5);
        float wave = .5+.5*cos(tilt*4. + t*2. - 1.8*n);
        float hairs = hatching(100.*curve + 3.*pen + 2.*sin(6.*tilt+t));
        float strokeWeight = .31*bell(5.*curve)*(.29+.71*hairs) + .30*bell(62.*curve);
        float curl = 1.;
        if (w < 1.) {
            float rank = .10 + .105*n + .51*max(0.,sin(tilt)) + .07*pen;
            curl = .11*w + .89*reveal(w, rank, .41);
        }
        arch += (strokeWeight+.10*bell(2.1*curve))*(.31+.85*wave)*curl;
    }
    c += mix(ash,IVORY,.48)*arch*smoothstep(-.02,.12,h);
    return c;
}

// The shell tracery changes from amber through ice to violet with the reference star.
vec3 shellTint(float s) {
    vec3 ice = mix(vec3(1.,.58,.25), vec3(.32,.78,1.), smoothstep(.50,.67,s));
    return mix(ice, vec3(.63,.48,1.), smoothstep(.84,1.,s));
}

// Project a family of dipole loops on a tilted meridian. A knot follows its own
// strand from pole to pole, with a fainter partner on the return path.
vec3 fieldLines(vec2 p, float t, float s, float w) {
    vec2 q = mat2(.966,.259,-.259,.966)*p;
    q.y *= .82;
    float r = max(length(q), .001);
    float latitude = atan(q.y, abs(q.x)+.0001);
    float spread = .19 + .81*(q.x*q.x)/(r*r);
    float l = r/spread + .035*sin(latitude*5.-t) + .018*cos(3.*r+t);
    float field = (l-.84)*6.3;
    float pixel = fwidth(field);
    float strand = floor(field+.5);
    float offset = field-strand;
    float speed = sign(q.x)*(1.+mod(strand,2.));
    float travel = 3.9*latitude + .51*strand - speed*t;
    float crest = .5+.5*cos(travel);
    float knot = pow(crest, 10.);
    float strength = (.21+.66*crest+.42*knot)*(1.-smoothstep(.24,.65,pixel));
    float thread = stroke(offset,.012,pixel) + .27*stroke(offset-.11,.005,pixel);
    vec3 hue = mix(vec3(.20,.66,.98), shellTint(s), .5+.5*sin(2.7*l-t));
    vec3 light = hue*(.24*bell(offset*4.) + .82*thread)*strength;
    light += IVORY*knot*stroke(offset,.036,pixel)*.55;
    light += hue*.19*bell((l-1.56)*2.)*(.7+.3*cos(5.*latitude-t));
    float mask = smoothstep(.60,.98,length(p))*(1.-smoothstep(1.90,2.74,l));
    return light*mask*reveal(w,.08+.36*abs(latitude)+.23*(l-.84),.38);
}

// An enlarged section of the enclosure. Stereographic spacing compresses the
// tiles towards the limb. A grazing reflection travels across fixed joints.
vec3 honeycomb(vec2 p, float t, float s, float w) {
    vec2 q = (p-vec2(-.57,.64))/2.08;
    float radius = length(q);
    float z = sqrt(max(.0001,1.-dot(q,q)));
    vec2 uv = mat2(.96,.28,-.28,.96)*q*(22./(1.+z));
    const float h = HEX_HALF;
    vec2 cell;
    vec2 tile = hexCell(uv,cell);
    float seed = speck(cell);
    vec2 f = abs(tile);
    float edge = h-max(f.x,.5*f.x+h*f.y);
    float joint = min(length(f-vec2(0.,1.)),length(f-vec2(h,.5)));
    float pixel = max(length(fwidth(uv)),.0001);
    float rim = 1.-radius;
    float gleam = .5+.5*cos(dot(q,vec2(5.,-3.))+3.*z-t);
    float wave = gleam*gleam*gleam;
    float glint = .5+.5*cos(dot(uv-tile,vec2(.39,-.22))-t+seed*1.3);
    float seam = stroke(edge,.008,pixel) + .33*stroke(edge-.078,.005,pixel);
    float studs = stroke(joint,.041,pixel)+.32*bell(joint*7.);
    vec3 hue = shellTint(s);
    vec3 c = hue*(.14*glint*seed + (.30+.48*wave)*seam + .14*bell(edge*6.));
    c += mix(hue, IVORY, .64)*(.24+.78*wave)*studs;
    c *= (1.-smoothstep(.1,.32,pixel))*smoothstep(.002,.04,rim);
    c += hue*(.32*exp2(-abs(rim)*17.)+.45*stroke(rim,.001));
    float rank = .16+.43*rim+.20*seed+.17*min(1.,edge*2.);
    return c*smoothstep(.54,1.20,length(p))*reveal(w,rank,.36);
}

// A cutaway of opposed focusing apertures. Broad light leaves the stellar end
// and narrows at the receiver. These are optical studies, not live channels.
vec3 focalArray(vec2 p, float t, float s, float w) {
    vec2 q = mat2(.857,.515,-.515,.857)*p;
    float x = abs(q.x);
    float y = q.y;
    float end = x-1.36;
    float spread = .026+.48*max(-end,0.);
    float fiber = y/spread;
    float pulse = .5+.5*cos(17.*x-4.*t+.6*sin(6.*fiber+t));
    float grain = hatching(31.*fiber+1.2*sin(7.*x-2.*t));
    float flow = (.22+.48*pulse+.45*grain)*bell(1.18*fiber);
    float beam = flow+.49*bell(fiber*6.)+.36*bell((abs(fiber)-.86)*15.);
    vec3 tint = mix(vec3(1.,.47,.19),vec3(1.,.60,.35),s);
    vec3 core = mix(tint,IVORY,.55);
    float stop = 1.-smoothstep(-.009,.018,end);
    vec3 c = (tint*beam+core*.37*pulse*bell(fiber*4.))*stop;
    c += core*(1.10*bell(25.*end)*bell(13.*y)+.35*bell(140.*y)*bell(3.8*end));
    c += tint*.32*bell(5.*y)*bell(2.8*end);
    vec2 lens = vec2(end*3.6,y);
    float radius = length(lens);
    float angle = atan(y,lens.x+.00001);
    float ring = stroke(radius-.212,.004)+.53*stroke(radius-.249,.002);
    float fins = smoothstep(.12,.16,radius)*(1.-smoothstep(.189,.21,radius));
    float iris = .5+.5*cos(16.*angle+radius*7.-t);
    vec3 metal = mix(shellTint(s),IVORY,.33);
    c += metal*(ring*(.84+.38*cos(4.*angle-2.*t))+.66*fins*iris);
    float collector = length(vec2((end+.125)*3.1,y))-.34;
    c += metal*(.38*stroke(collector,.002)+.10*bell(collector*19.));
    return c*smoothstep(.54,.94,x)*reveal(w,.16+.84*(x-.66)+.12*abs(y),.39);
}

// Plasma leaves the corona in uneven spiral sheets. Both the noise advection
// and the particle tracks close after a full turn, including the angular seam.
vec3 stellarWind(vec2 p, float t, float s, float w) {
    float r = length(p);
    float phase = 4.6*r-2.*t;
    float a = atan(p.y,p.x+.00001)-.82*r+.075*sin(phase);
    vec2 direction = vec2(cos(a),sin(a));
    vec2 drift = vec2(cos(phase),sin(phase));
    float fold = wash(direction*5.+.28*drift);
    float plume = .5+.5*cos(3.*a+2.8*fold+.31*sin(phase));
    float lace = wash(direction*23.+1.7*fold+.44*drift);
    float fibers = wash(direction*89.+2.1*lace+.72*drift);
    float sweep = .5+.5*cos(phase+4.2*fold+1.25*lace);
    float density = plume*plume*(.2+.8*sweep)*(.15+.85*lace)*(.36+.88*fibers);
    vec3 hue = mix(vec3(.13,.54,.79),shellTint(s),fold);
    vec3 flow = hue*(1.16*density+.15*plume*lace);
    flow += mix(hue,IVORY,.56)*(.54*density*density+.23*density*hatching(156.*a+6.*lace));
    float lane = a*(96./6.28318530718);
    float seed = speck(vec2(mod(floor(lane),96.),19.));
    float head = fract(.69*r - t*(1.+step(.6,seed))/6.28318530718 + seed*13.)-.5;
    float width = max(.038, .47*fwidth(p.x)*15.28/max(r,.1));
    float dust = bell((fract(lane)-.5)/width)*bell(head*24.);
    flow += mix(hue,IVORY,.61)*dust*(.23+.64*plume);
    float mask = smoothstep(.59,.98,r)*(1.-smoothstep(1.56,3.45,r));
    return flow*mask*reveal(w,.06+.43*(r-.66)+.29*fold,.42);
}

// The two depths share one closed orbit. Both land on the still composition at phase zero.
vec3 night(vec2 p, vec2 sheet, float t, float spectrum) {
    vec2 drift = vec2(sin(t), .45*(1.-cos(t)));
    float nearStars = pinholes((p+.024*drift)*6.6, 13., t, .45);
    float farStars = pinholes((p+.006*drift)*14.2, 51., t, .73);
    vec3 starlight = mix(vec3(.74,.777,.996), vec3(1.,.862,.71), mix(.56,.27,spectrum));
    vec2 a = sheet+vec2(.81,.75), b = sheet-vec2(.99,.034);
    vec3 sky = vec3(.029,.038,.086) + vec3(.082,.076,.135)*exp(-dot(a,a)*1.97)
             + vec3(.051,.046,.103)*exp(-dot(b,b)*2.41);
    sky += starlight*(nearStars+.61*farStars)*.396;
    return sky + vec3(.04,.034,.057)*exp(-1.98*dot(p,p));
}

void main() {
    float t = Scene.x;
    vec2 p = point;
    float d = length(p);
    vec2 extent = max(.5*(View.xy + View.zw), vec2(.0001));
    vec2 sheet = p / extent;
    vec2 paper = sheet * vec2(1.56,1.12);
    float outer = smoothstep(.68,1.16,d);
    vec4 w = clamp(Weights, 0., 1.);
    vec4 lift = clamp(LiftWeights, 0., 1.);
    float limbWeight = clamp(1. - dot(w,vec4(1.)) - dot(lift,vec4(1.)),0.,1.);
    vec3 ink = vec3(0.);
    // All branches are uniform over the viewport. Normally only a single layer
    // is evaluated. An interrupted selection can leave multiple strokes in flight.
    // An immediate reversal may leave the destination at full coverage with
    // its previous spectrum. Keep the starlight and ink in sync until settled.
    float s = clamp((dot(Tones,w)+LimbTone*limbWeight+dot(LiftTones,lift))/6.,0.,1.);
    if (w.x > 0.) ink += clouds(paper,t,Tones.x/6.,w.x);
    if (w.y > 0.) ink += caustics(p,t,Tones.y/6.,w.y);
    if (w.z > 0.) ink += drafting(p,t,Tones.z/6.,w.z);
    if (w.w > 0.) ink += dispersion(paper,t,Tones.w/6.,w.w);
    if (limbWeight > .000001) ink += limb(paper,t,LimbTone/6.,limbWeight);
    if (lift.x > 0.) ink += fieldLines(p,t,LiftTones.x/6.,lift.x);
    if (lift.y > 0.) ink += honeycomb(p,t,LiftTones.y/6.,lift.y);
    if (lift.z > 0.) ink += focalArray(p,t,LiftTones.z/6.,lift.z);
    if (lift.w > 0.) ink += stellarWind(p,t,LiftTones.w/6.,lift.w);

    // Keep the gold filaments legible around the silhouette and the nebula faint behind it.
    vec3 sky = night(p, sheet, t, s);
    sky += ink*(.044+.071*outer)*mix(1.55,.75,w.x);
    fragColor = vec4(sky*(1.-.76*Scene.z),1.);
}
