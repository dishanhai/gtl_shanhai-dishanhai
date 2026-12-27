#version 150

// A plate behind the model. No survey results, beam ids or production state enter this pass.
uniform vec4 Scene;  // one turn in radians, resolved style, high contrast, M K G F A B O
uniform vec4 View;   // model centre to the four terminal edges (left, top, right, bottom) in view radii
uniform vec4 Weights; // clouds, arcs, grid, bands. The fifth weight is the remainder.
uniform vec4 Tones;   // the previous illustration keeps its own reference while receding
uniform float LimbTone;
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

// The nearest cell of a staggered lattice is a hexagon. Its three
// rhombi are the visible faces of an isometric block, in face-local coordinates.
vec3 drafting(vec2 p, float t, float s, float w) {
    const float h = .8660254;
    const vec2 pitch = vec2(2.*h, 3.);
    vec2 uv = p*5.8;
    float pixel = fwidth(uv.x)/h;
    vec2 a = mod(uv, pitch)-.5*pitch;
    vec2 b = mod(uv+.5*pitch, pitch)-.5*pitch;
    vec2 q = dot(a,a)<dot(b,b) ? a : b;
    vec2 cell = floor((uv-q)*2./pitch+.5);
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
    float t = Scene.x, s = clamp(Scene.w/6., 0., 1.);
    vec2 p = point;
    float d = length(p);
    vec2 extent = max(.5*(View.xy + View.zw), vec2(.0001));
    vec2 sheet = p / extent;
    vec2 paper = sheet * vec2(1.56,1.12);
    float outer = smoothstep(.68,1.16,d);
    vec4 w = clamp(Weights, 0., 1.);
    float limbWeight = clamp(1. - dot(w,vec4(1.)),0.,1.);
    vec3 ink = vec3(0.);
    // All branches are uniform over the viewport. Normally only a single layer
    // is evaluated. An interrupted selection can leave multiple strokes in flight.
    // An immediate reversal may leave the destination at full coverage with
    // its previous spectrum. Keep the starlight and ink in sync until settled.
    int index = int(clamp(Scene.y,0.,3.));
    float target = Scene.y < 3.5 ? w[index] : limbWeight;
    float tone = Scene.y < 3.5 ? Tones[index] : LimbTone;
    if (target < 1. || tone != Scene.w)
        s = clamp((dot(Tones,w)+LimbTone*limbWeight)/6.,0.,1.);
    if (w.x > 0.) ink += clouds(paper,t,Tones.x/6.,w.x);
    if (w.y > 0.) ink += caustics(p,t,Tones.y/6.,w.y);
    if (w.z > 0.) ink += drafting(p,t,Tones.z/6.,w.z);
    if (w.w > 0.) ink += dispersion(paper,t,Tones.w/6.,w.w);
    if (limbWeight > .000001) ink += limb(paper,t,LimbTone/6.,limbWeight);

    // Keep the gold filaments legible around the silhouette and the nebula faint behind it.
    vec3 sky = night(p, sheet, t, s);
    sky += ink*(.044+.071*outer)*mix(1.55,.75,w.x);
    fragColor = vec4(sky*(1.-.76*Scene.z),1.);
}
