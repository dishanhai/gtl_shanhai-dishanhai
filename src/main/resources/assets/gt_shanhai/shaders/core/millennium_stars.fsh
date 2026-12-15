#version 150

uniform sampler2D Sampler0;
// xyz is the unit sun direction in eye space. A zero vector selects the original private passes.
uniform vec4 WorldSun;
bool inWorld() { return dot(WorldSun.xyz, WorldSun.xyz) > .5; }
// Six low-resolution block sprites. The photosphere and corona are entirely procedural.
uniform vec4 Tile0, Tile1, Tile2, Tile3, Tile4, Tile5;
uniform mat4 ModelViewMat, Outer, Middle, Inner, Veil;
uniform float Phase, StarRadius;
uniform float ShelterPulse;
// x: world / terminal / working terminal. y: real picked layer + 1, or zero.
uniform vec2 Observation;
uniform vec4 Contact; // rotor-locked unit direction and pulse age
uniform float Glint;
// Overview, job, resources, I/O; then structure, diagnostics, control, observation.
uniform vec4 PageLightA, PageLightB, PageTimeA, PageTimeB;
// Fog start, end, shape (0 sphere / 1 cylinder), fade to the shader pack's own sky.
uniform vec4 Fade;
uniform vec4 Mist;

in vec2 uv;
in vec3 local;
in vec3 view;
in float edge;
flat in int layer;
flat in int material;
flat in float seed;
out vec4 fragColor;

vec3 tile(vec4 rect, vec2 p) {
    vec2 span = rect.zw - rect.xy;
    return textureGrad(Sampler0, rect.xy + span * clamp(fract(p), 0.032, 0.968),
                       dFdx(p) * span, dFdy(p) * span).rgb;
}

float strip(float d, float w, float aa) {
    return 1.0 - smoothstep(w - aa, w + aa, abs(d));
}

// Filter both edges of a recessed groove together when its projected width falls below a pixel.
float groove(float d, float w, float aa) {
    return strip(d, w, aa) * min(1., w / aa);
}

// The same opening axes as the mesh. Shadow transitions grow wider near the extended source.
float apertureLight(vec3 ray, float r) {
    float through = 1.;
    if (r > 50.) through *= smoothstep(-.31, .31, dot(ray, Veil[1].xyz));
    if (r > 70.) through *= smoothstep(-.23, .23, dot(ray, Inner[1].xyz));
    if (r > 96.) through *= smoothstep(-.16, .16, dot(ray, Middle[1].xyz));
    return through;
}

// One cycle = 120 ticks. Times below are fractions of the same clock as the ring's Sweep.
// The circular envelope is smooth through the 2400-tick Phase wrap.
float transfer(float arrival, float halfWidth) {
    float d = abs(fract(Phase * (20./6.2831853) - arrival + .5) - .5);
    return 1. - smoothstep(.12*halfWidth, halfWidth, d);
}

float arrival() {
    // Each plate needs a rigid shutter. seed is constant across all its triangles.
    return .49 + .081*(3.-float(layer)) + .063*seed;
}

float wavefront() {
    return transfer(arrival() + .036*edge, .106);
}

// Opposed sliding covers in the recess between the two red windows. The plate stays solid.
vec3 shutter(vec3 metal, vec2 uvPlate, vec2 aaPlate, float openAmount, float sun) {
    vec2 p = abs(uvPlate);
    float footprint = max(aaPlate.x, aaPlate.y);
    if (p.x >= .455 || p.y >= .222 || footprint >= .12) return metal;
    float aa = min(.035, footprint);
    float detail = 1. - smoothstep(.009, .039, footprint);
    float bay = max(max(p.x-.377, p.y-.143), .707107*(p.x+p.y-.454));
    float inset = 1. - smoothstep(-aa, aa, bay);
    vec3 steel = vec3(.41,.52,.71) * (.58+.55*sun);

    // A moving chamfer, bevel and lock tab travel together beneath the fixed rails.
    float travel = .355*openAmount;
    float cut = p.x - travel - openAmount*.45*max(0.,p.y-.081);
    float gap = (1.-smoothstep(-aa,aa,cut)) * smoothstep(0.,.029+aa,travel);
    float bevel = groove(cut-.016,.006,aa);
    float tab = groove(cut-.055,.022,aa) * groove(p.y-.066,.026,aa);
    float tooth = groove(cut-.055,.010,aa) * groove(p.y-.066,.007,aa);
    vec3 cover = metal * (.74+.30*smoothstep(0.,.091,cut));
    cover *= 1.-.69*groove(cut,.009,aa)-.29*groove(bay+.012,.009,aa);
    float rib = groove(cut-.226+.36*p.y,.008,aa) * groove(p.y,.085,aa);
    cover += steel * (.48*bevel + .54*tab + .19*rib) + vec3(.67,.38,.16)*tooth;

    // Louver edges are fixed to the cavity. Fade the pitch to its average below two pixels.
    vec3 amber = vec3(1.,.46,.093);
    vec3 panel = cover;
    if (gap > 0. && inset > 0.) {
        float pitch = fract(uvPlate.x*16.+.5)-.5;
        float fin = groove(pitch,.181,16.*aaPlate.x);
        float bevelFin = groove(pitch-.111,.046,16.*aaPlate.x);
        float coil = groove(p.y-.048,.016,aaPlate.y);
        float core = groove(p.y-.048,.008,aaPlate.y);
        float spill = 1. - smoothstep(.042,.136,p.y);
        float shadow = smoothstep(0.,.052,min(-bay,-cut));
        vec3 grille = steel * (.08 + detail*(.39*fin+.59*bevelFin));
        vec3 winding = amber * (.13+.92*coil) + vec3(.36,.27,.18)*core;
        grille += amber * spill*.22 + winding * mix(.48,1.-fin,detail);
        grille *= .33+.67*shadow;
        panel = mix(cover,grille,gap);
    }
    panel += amber * (.33*bevel+.12*tab) * openAmount;

    float casing = groove(bay-.012,.018,aa);
    float rail = groove(bay-.020,.005,aa);
    float lock = groove(p.x-.291,.035,aa) * groove(p.y-.160,.012,aa);
    vec3 frame = metal * (1.-.57*casing) + steel * (.67*rail+.66*lock);
    float visibility = 1.-smoothstep(.044,.12,footprint);
    return mix(metal,mix(frame,panel,inset),visibility);
}

// The shadow cast by each moving half-shell ends at its own opening, not at the
// centre of the next shell. The real mesh has narrow gaps, modelled as ambient fill.
float shellSun(vec3 point, vec3 ray, float r, vec3 axis) {
    float b = dot(point,ray);
    float travel = sqrt(max(0.,b*b + r*r - dot(point,point))) - b;
    return mix(.16,1.,smoothstep(-.074,.074,dot(point+ray*travel,axis)/r));
}

float sunVisibility(vec3 point) {
    if (WorldSun.w <= .001) return 0.;
    vec3 ray = transpose(mat3(ModelViewMat))*WorldSun.xyz;
    float r = length(point);
    float miss = length(point - ray * min(0.,dot(point,ray)));
    float shade = smoothstep(StarRadius-.64,StarRadius+.64,miss);
    if (r < 110.) shade *= shellSun(point,ray,120.,Outer[1].xyz);
    if (r < 76.) shade *= shellSun(point,ray,84.,Middle[1].xyz);
    if (r < 54.) shade *= shellSun(point,ray,60.,Inner[1].xyz);
    if (r < 37.) shade *= shellSun(point,ray,42.,Veil[1].xyz);
    return shade;
}

vec3 starImage(vec3 p);

// The next shell masks a different part of the reflected sky on every facet.
// Project the specular ray onto that moving hemisphere. The soft silhouette
// represents the gaps between plates without a second scene render.
float reflectedBowl(vec3 radiusDir, vec3 reflected, float alignment, float radius) {
    if (layer == 3) return 0.;
    float ratio = (layer == 0 ? 84. : layer == 1 ? 60. : 42.) / radius;
    float chord2 = alignment*alignment + ratio*ratio - 1.;
    if (chord2 <= -.064) return 0.;
    vec3 axis = layer == 0 ? Middle[1].xyz : layer == 1 ? Inner[1].xyz : Veil[1].xyz;
    vec3 hit = radiusDir + reflected * (alignment - sqrt(max(0.,chord2)));
    return smoothstep(-.064,.064,chord2) * (1.-smoothstep(-.075,.075,dot(hit,axis)));
}

vec3 shell(vec3 n, vec3 dir) {
    float graze = 1.0 - abs(dot(dir, n));
    float light = dot(n, vec3(-0.36, 0.76, 0.54));
    float sun = max(0.0, light);
    float spec = pow(max(0.0, dot(reflect(-dir, n), vec3(-0.36, 0.76, 0.54))), 20.0);
    bool world = inWorld();
    float day = WorldSun.w;
    float sky = .5 + .5 * dot(n, ModelViewMat[1].xyz);
    if (world) {
        day *= .28+.72*sunVisibility(local);
        light = dot(n, WorldSun.xyz) * day;
        sun = max(0., light);
        spec = pow(max(0., dot(reflect(-dir,n),WorldSun.xyz)), 32.) * sun;
    }
    float angle = dot(local, vec3(.054, .037, -.047));
    bool terminal = Observation.x > .5;
    bool working = Observation.x > 1.5;
    float pulse = terminal ? 0. : 0.5 + 0.5 * cos(Phase * (world ? 15. : 30.) + seed * 5.1 + angle);
    float aa = max(.002, .58 * fwidth(edge));
    vec2 p = abs(uv);
    if (material == 1) {
        // Moving openings cast a broad penumbra across the reflectors behind them.
        float radius = length(local);
        vec3 ray = local / radius;
        float direct = apertureLight(ray, radius);
        if (world) {
            // Vary the broad reflected image across each facet. The inner bowls receive more starlight.
            float bounce = clamp(42. / radius, 0., 1.);
            vec3 reflection = reflect(-dir, n);
            vec3 wi = transpose(mat3(ModelViewMat))*reflection;
            float image = max(0., -dot(ray,wi));
            float bowl = reflectedBowl(ray,wi,image,radius);
            float glint = pow(image, 44.) * (.28 + .72 * direct) * (1.-bowl);
            float close = 1. - smoothstep(.02, .10, aa);
            vec3 mirror = tile(Tile1, uv * 3.);
            float collar = smoothstep(.79-aa,.98+aa,edge);
            float ridge = groove(edge-.891, .012, aa);
            float join = groove(edge-.778, .008, aa);
            // Sparse radial cuts stop before the central optical surface.
            vec2 hex = abs(uv);
            float rib = min(hex.y,abs(.8660254 * hex.x - .5 * hex.y));
            float spoke = groove(rib,.007,max(.002,fwidth(rib))) * smoothstep(.45,.69,edge);
            // Broad polished reflection of the sky, broken where the next bowl closes over it.
            float up = wi.y;
            float horizon = 1. - smoothstep(.01,.34,abs(up+.1));
            float base = .253 + day * (.19 + .18 * sky) + .12 * sun + .067 * seed;
            vec3 cool = mirror * vec3(.78,.91,1.10) * base;
            cool += vec3(.17,.205,.26) * day * (.19+.81*horizon) * (.39+.61*sky);
            // The inner coating absorbs diffuse light so that reflected discs
            // and the fine coronal loops stay distinct against the last bowl.
            float polish = (.71+.29*seed) * (1.-.39*graze);
            vec3 silver = mix(vec3(.72,.65,.96),vec3(.21,.117,.41),bounce*bounce);
            vec3 reflectedSky = mix(silver*(.88+.37*direct),vec3(.075,.224,.238),bowl);
            vec3 c = cool * (1.-.36*bowl-.21*bounce) + reflectedSky * polish;
            c *= 1. - .59 * collar - .16 * join - .19 * spoke * close;
            c += vec3(.44,.56,.80) * (ridge * (.36+.42*sky) + .28*spec);
            // Apparent angular size of the star seen in the polished plane. The next bowl
            // screens it unless a real aperture lies between this panel and the core.
            float size = StarRadius / radius;
            float disk = max(0.,1.-image*image)/(size*size);
            float blur = clamp(.75*fwidth(disk),.15,1.3);
            float limb = groove(disk-.96,.16,blur);
            float fieldStop = (1.-smoothstep(.65-blur,1.13+blur,disk))*(1.-collar);
            float shine = direct * (1.-bowl) * (.37+.63*bounce);
            vec3 specular = vec3(.49,.31,.65)*limb;
            if (fieldStop > 0. && image > 0. && shine > .001) {
                vec3 hit = local+wi*(image*radius-StarRadius*sqrt(max(0.,1.-disk)));
                vec3 mirrorStar = starImage(normalize(hit));
                // Let the image replace part of the sky reflection. Adding
                // both at full intensity erases the mottling on near mirrors.
                c *= 1.-.76*shine*fieldStop;
                specular += mix(mirrorStar,vec3(.47,.21,.76),.09+.47*blur)*fieldStop;
            }
            c += .08*vec3(.98,.71,1.)*glint + .93*shine*specular;
            c += vec3(.35,.45,.63) * graze * graze * (.25+.27*day);
            // The dielectric coating shifts from blue to lavender where a crest catches a facet.
            float crest = wavefront();
            float fringe = .5+.5*cos(14.*graze + 3.3*edge + Phase*10.);
            vec3 iridescence = mix(vec3(.21,.47,1.),vec3(.95,.37,.96),fringe);
            float returnRay = groove(edge-.82,.02,aa);
            float band = groove(edge-.84,.103,aa);
            float sheen = (.14+1.04*crest)*(.7+.40*direct);
            c *= .77+.061*crest;
            c *= 1.-.23*smoothstep(.71,.98,edge);
            c += iridescence * sheen * (.42*ridge + .43*returnRay + .115*band + .17*spoke);
            c += iridescence * (.031+.15*crest) * (.44+graze+glint) * (1.-collar);
            c += vec3(.42,.73,1.) * crest * (.44*returnRay+.30*spoke+.38*ridge);
            return c / (1. + .22 * c);
        }

        float core = clamp((StarRadius * 3.4) / radius, 0., 1.);
        float glint = pow(max(0., dot(reflect(mat3(ModelViewMat) * ray, n), dir)), 18.);
        vec3 mirror = tile(Tile1, uv * 3.0);
        float sweep = terminal ? 0. : pow(max(0.0, cos(angle + Phase * 8.0)), 10.0);
        float border = smoothstep(.90 - aa, .975 + aa, edge);
        float rim = strip(edge - .89, .012, aa);
        float exposure = .59 + .24 * core + .15 * direct + .075 * light - .20 * graze - .26 * border;
        vec3 silver = mirror * mix(vec3(.83,.91,1.11), vec3(1.04,.92,1.04), core) * exposure;
        vec3 violet = vec3(.31,.115,.44) * core * direct * (.10 + .66 * glint + .16 * sweep);
        return silver + violet + vec3(.23,.22,.26) * (spec + .48 * rim + .22 * sweep);
    }
    if (material == 7 || material == 2) {
        vec3 trim = tile(Tile2, vec2(uv.x * 3.0, uv.y * .96));
        float lip = strip(uv.y - .12, .047, max(.01, fwidth(uv.y)));
        float key = strip(uv.x - .5, .056, max(.01, fwidth(uv.x)));
        if (world) {
            float vAA = max(.002,.6*fwidth(uv.y));
            float uAA = max(.002,.6*fwidth(uv.x));
            float lock = groove(abs(uv.x-.5)-.355,.045,uAA);
            float ridge = groove(uv.y-.27,.062,vAA);
            vec3 alloy = trim * (.58 + .52*day + .73*sun);
            // Only the turned edge and the actual sidewall carry starlight.
            // The opening axes follow collision geometry even when effects are paused.
            float radius = length(local);
            float through = apertureLight(local/radius, radius);
            float gap = (.055+.87*through) * (.78+.22*sky);
            vec3 spill = vec3(.82,.74,1.) * gap;
            if (material == 7) {
                float fresnel = graze*graze;
                return alloy + spill * (.18+.68*uv.y+.38*ridge) * (1.-.63*lock)
                     + vec3(.35,.44,.61) * (.13*sky + .3*sun + .47*spec + .2*fresnel)
                     + vec3(.39,.48,.62) * ridge * (.35+.55*sun) - alloy * .4*lock;
            }
            float cut = groove(uv.y-.64,.09,vAA);
            vec3 rail = vec3(.34,.21,.56) * (.12+.42*cut) * (.42+.58*lock);
            return alloy * (.46+.28*lock+.33*lip) + rail + vec3(.48,.55,.72) * lock*ridge
                 + spill * (.53+.63*uv.y+.32*cut) * (1.-.66*lock);
        }
        if (terminal && material == 7) return trim * (.46 + .78 * sun)
                + vec3(.35,.49,.73) * (.57 * lip + .82 * spec + .19 * graze) * (.34 + sun);
        if (material == 7) return trim * (.57 + sun * .62) + vec3(.065,.068,.12) * (lip + spec + graze);
        return trim * (.41 + light * .16 + .09 * key) + vec3(.24,.012,.036) * key * lip;
    }
    if (material == 4) {
        if (terminal) {
            // Phase is one revolution per 120 s, held at zero for reduced motion.
            float flow = working ? strip(fract(uv.x - Phase * 3.81972 + seed) - .5, .09, .068) : 0.;
            float joint = strip(min(uv.x, 1.-uv.x), .058, .032);
            return tile(Tile4, vec2(uv.x * 8., uv.y)) * (.51 + .19 * light)
                 + vec3(.41,.32,.68) * joint + vec3(.87,.76,1.) * flow;
        }
        if (world) {
            float uAA = max(.002,.60*fwidth(uv.x));
            float vAA = max(.003,.60*fwidth(uv.y));
            float joint = min(uv.x, 1.-uv.x);
            float collar = groove(joint-.072,.021,uAA);
            float fibre = groove(uv.y-.5,.105,vAA);
            float run = groove(fract(uv.x - Phase * (24./6.2831853) + seed)-.5,.085,max(.075,uAA));
            float contact = groove(joint-.036,.019,uAA);
            float wave = transfer(.304 + .082*uv.x + .029*seed, .074);
            vec3 beam = tile(Tile4,vec2(uv.x*6.,uv.y)) * (.38+.23*sun+.14*sky);
            return beam + vec3(.59,.54,.78)*collar + vec3(.52,.25,.85)*fibre*(.57+.87*run)
                 + vec3(.19,.18,.32) * graze + vec3(.46,.82,1.)*wave*(.27+.87*contact + .87*fibre);
        }
        float run = strip(fract(uv.x - Phase * 3.81972 + seed) - .5, .075, .085);
        return tile(Tile4, vec2(uv.x * 8., uv.y)) * (.53 + .18 * light + .18 * pulse)
             + vec3(.44,.19,.81) * (run + strip(min(uv.x, 1.-uv.x), .048, .032));
    }
    if (material == 8 || material == 3) {
        float r = length(uv);
        float arc = strip(r - .37, .045, aa);
        float pin = strip(r, .14, aa);
        vec3 hub = tile(Tile3, uv * .49 + .5) * (material == 8 ? 1.8 : .81 + .42 * sun);
        vec3 lamp = vec3(1., .065,.158) * (arc * (.4 + pulse * .4) + pin * (.77 + pulse * .23));
        if (material == 3) {
            float ribs = strip(p.y, .027, aa) * strip(p.x - .52, .26, aa);
            ribs += strip(p.x, .027, aa) * strip(p.y - .46, .14, aa);
            lamp += ribs * vec3(.96,.15,.22);
        }
        if (terminal) return hub * vec3(.46,.57,.85) + (working ? vec3(.72,.64,.96) : vec3(.31,.16,.24)) * lamp.r;
        if (world) {
            float gate = groove(r-.564,.023,aa);
            // Counter-rotating arcs leave the existing red locator visible.
            vec2 spin = vec2(cos(Phase*17.+seed*6.),sin(Phase*17.+seed*6.));
            float sensor = groove(r-.66,.034,aa) * smoothstep(.32,.60,abs(dot(uv,spin)));
            float stroke = groove(r-.59,.017,aa)*smoothstep(.31,.57,abs(dot(uv,vec2(spin.x,-spin.y))));
            float hit = transfer(.49+.081*(3.-float(layer)),.093);
            return hub*(material == 8 ? .56 : .76) + lamp*.83
                 + vec3(1.,.61,.32)*hit*(.76*gate + .51*pin + .51*arc)
                 + vec3(1.,.27,.36)*sensor + vec3(.58,.61,1.)*stroke
                 + vec3(.38,.49,.68) * gate * (.44+.51*sky+spec);
        }
        return hub + lamp;
    }
    vec3 armor = tile(Tile0, uv * .48 + .5);
    float seam = strip(edge - .82, .014, aa) + strip(edge - .93, .008, aa);
    float face = .68 + sun * .53 + seed * .13 + spec * .52;
    vec3 metal = armor * face + vec3(.038,.045,.084) * (graze * graze + seam * .41);
    if (world) {
        float close = 1. - smoothstep(.018,.084,aa);
        float shellRim = smoothstep(.73-aa,.965+aa,edge);
        float glancing = graze*graze;
        float xAA = max(.002,.62*fwidth(uv.x));
        float yAA = max(.002,.62*fwidth(uv.y));
        // Stepped armour, twin latches and relieved vents. All detail follows the plate's own UVs.
        float slot = groove(edge-.706,.015,aa);
        float rim = groove(edge-.902,.014,aa);
        float seamLight = groove(edge-.742,.009,aa);
        float clipX = groove(p.x-.59,.065,xAA);
        float clipY = groove(p.y,.168,yAA);
        float latch = clipX * clipY;
        float ribs = groove(abs(p.y-.077)-.043,.012,yAA) * clipX;
        float recess = max(p.x-.236,abs(p.y-.344)-.084);
        float recessAA = max(xAA,yAA);
        float socket = 1.-smoothstep(-recessAA,recessAA,recess);
        float lip = groove(recess-.014,.009,recessAA);
        float exposure = .37 + day*(.23+.38*sky) + .61*sun + .12*seed;
        metal = armor * vec3(.89,.91,1.09)*exposure;
        metal += vec3(.064,.069,.13) * (.39*sky + 1.2*glancing + .30*shellRim);
        metal *= 1.-.45*slot - .26*latch - .24*socket;
        vec3 reflected = reflect(-dir,n);
        float elevation = dot(reflected,ModelViewMat[1].xyz);
        float fresnel = glancing*glancing*graze;
        float rough = mix(.29,.62,slot+.38*latch);
        float horizon = 1.-smoothstep(.03,.14+.39*rough,abs(elevation+.04));
        vec3 coat = mix(vec3(.052,.045,.11),vec3(.27,.46,.82),smoothstep(-.22,.45,elevation));
        coat += vec3(.38,.53,.79)*horizon;
        float gleam = pow(max(0.,dot(reflected,WorldSun.xyz)),mix(137.,19.,rough))*sun;
        metal += (coat*(.044+.52*fresnel)*(.18+.82*day)+vec3(.71,.80,.98)*gleam)
                 *(1.-.59*slot-.35*socket);
        metal += vec3(.36,.46,.63) * ((.22+.52*sun+.26*sky)*rim + .19*seamLight
               + (.27*ribs+.18*lip)*close + .55*spec);
        // Slots and an interrupted perimeter guide let a pulse pass across the plate and die out.
        float crest = wavefront();
        float guide = groove(edge-.783,.012,aa);
        float interrupt = smoothstep(.058,.105,p.y)*smoothstep(.08,.155,p.x);
        float trail = groove(edge-.783,.057,aa)*.18;
        float socketLine = groove(p.x-.202,.012,xAA) * groove(p.y-.347,.053,yAA);
        float width = groove(p.x-.482,.012,xAA)*groove(p.y,.229,yAA);
        float trace = groove(p.y-.223,.012,yAA) * groove(p.x-.386,.099,xAA);
        float endCap = groove(p.y-.222,.025,yAA)*groove(p.x-.287,.026,xAA);
        vec3 lights = mix(vec3(.30,.37,.83),vec3(.74,.67,1.),crest);
        metal += lights*(guide+trail)*interrupt*(.11+.80*crest);
        metal += vec3(1.,.16,.24)*(.32+.52*crest)*socketLine;
        metal += vec3(.49,.57,.97)*close*(.13+.7*crest)*(.55*width+.56*trace+.89*endCap);
        float openAmount = smoothstep(.03, .83, transfer(arrival()+.044,.155));
        metal = shutter(metal, uv, vec2(xAA,yAA), openAmount, sun);
    }
    // Two independently inset windows, in plate coordinates, with subpixel coverage at distance.
    vec2 q = vec2(p.x, abs(p.y - .344));
    float w = max(.002, .58 * fwidth(uv.y));
    float d = max(q.x - .17, q.y - .026);
    float frame = 1.0 - smoothstep(.043 - w, .052 + w, d);
    float aperture = (1.0 - smoothstep(-w, w, d)) * min(1., .055 / w);
    float led = .84 + .16 * cos(uv.x * 111.) * (world ? 1. - smoothstep(.009,.045,fwidth(uv.x)) : 1.);
    vec3 lamp = tile(Tile5, vec2(uv.x * 2.5 + .5, q.y * 10.0 + .42));
    float glow = exp(-max(d,0.) * 15.);
    return metal * (1.0 - .57 * frame) + vec3(.27,.006,.039) * glow * (.55 + .45 * pulse)
         + (vec3(.83,.046,.092) + lamp * vec3(.47,.36,.33)) * led * aperture * (.84 + .16 * pulse);
}

// Four corners of a lattice plane. Both planes use the same integer-space hash.
vec4 hashes(vec4 p) {
    p = fract(p * .1031);
    p *= p + 33.33;
    return fract((p + p) * p);
}

float field(vec3 p) {
    vec3 v = floor(p);
    vec3 f = fract(p);
    f = f * f * (3. - 2. * f);
    vec4 cell = dot(v, vec3(1., 59., 157.)) + vec4(0., 1., 59., 60.);
    vec4 h = mix(hashes(cell), hashes(cell + 157.), f.z);
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

// A lower-frequency reflection of the same moving convection field, without screen-space lookups.
vec3 starImage(vec3 p) {
    float theta = Phase*2.+p.y*p.y*.46;
    p.xz = mat2(cos(theta),sin(theta),-sin(theta),cos(theta))*p.xz;
    vec3 flow = vec3(cos(Phase*5.),sin(Phase*7.),cos(Phase*3.));
    vec3 q = p*5.6;
    float broad = field(q+flow);
    float roll = field(q.yzx*2.1-flow.zxy+(broad-.5)*2.5);
    float grain = field(q.zxy*4.4+flow.yzx+roll*1.9);
    float heat = .49*broad+.36*roll+.15*grain;
    vec3 c = mix(vec3(.10,.044,.31),vec3(.63,.16,1.06),smoothstep(.21,.57,heat));
    c = mix(c,vec3(1.21,.98,1.32),smoothstep(.51,.75,heat));
    return c + vec3(.39,.31,.48)*(1.-smoothstep(.01,.085,abs(roll-.52+(grain-.5)*.22)));
}

// Sample the actual sphere, so convection never stretches at the poles or wraps at a UV seam.
vec3 photosphere() {
    vec3 p = normalize(local);
    float mu = clamp(dot(mat3(ModelViewMat) * p, normalize(-view)), 0., 1.);
    float theta = Phase * 2. + p.y * p.y * .46;
    p.xz = mat2(cos(theta), sin(theta), -sin(theta), cos(theta)) * p.xz;
    vec3 flow = vec3(cos(Phase * 5.), sin(Phase * 7.), cos(Phase * 3.));
    vec3 q = p * 5.6;
    float broad = field(q + flow);
    float roll = field(q.yzx * 2.1 - flow.zxy + (broad - .5) * 2.5);
    float grain = field(q.zxy * 4.4 + flow.yzx + roll * 1.9);
    float heat = .49 * broad + .36 * roll + .15 * grain;
    // Fade fine convection before its cells get smaller than a screen pixel.
    float nearWeight = 1. - smoothstep(.28, 1.5, length(fwidth(q)) * 9.);
    float eddy = nearWeight == 0. ? .5 : field(q * 9. + flow.yzx * 2. + vec3(roll, grain, broad) * 3.);
    heat += nearWeight * (eddy - .5) * .112;
    float arc = abs(roll - .52 + (grain - .5) * .22);
    float line = 1. - smoothstep(.018, .068 + .32 * fwidth(arc), arc);
    float filament = 1. - smoothstep(.015,.068,abs(eddy + .27 * grain - .61));
    if (inWorld()) {
        // Look through the moving chromosphere into a slower layer. The secondary ray
        // sample shifts in the tangent plane at the limb rather than sliding with the camera.
        vec3 sight = transpose(mat3(ModelViewMat)) * normalize(-view);
        sight.xz = mat2(cos(theta),sin(theta),-sin(theta),cos(theta)) * sight.xz;
        vec3 under = p - .094*(sight - mu*p);
        float spin = -Phase + .42*p.y*p.y;
        under.xz = mat2(cos(spin),sin(spin),-sin(spin),cos(spin))*under.xz;
        float basin = field(under*3.85 + .63*flow.zxy);
        float cell = field(under.yzx*13.2 + vec3(roll,basin,broad)*2.35 - flow.zxy);
        float rift = smoothstep(.31,.66,basin*.73 + cell*.27);
        float spot = 1.-smoothstep(.19,.37,basin*.68 + broad*.23 + cell*.09);
        float ignition = transfer(.046 + .036*basin,.092);
        heat += .135*(basin-.5) + .09*(cell-.5) + .051*ignition*rift;
        float layerHeat = smoothstep(.24,.72, heat);
        vec3 plasma = mix(vec3(.058,.026,.21),vec3(.408,.193,.94),smoothstep(.16,.55,heat));
        plasma = mix(plasma,vec3(1.14,.84,1.25), smoothstep(.48,.78,heat));
        float thread = line * (.22+.63*grain) + .46*nearWeight*filament * (.23+layerHeat);
        plasma += vec3(.52,.46,.66) * thread;
        // Warm material wells up at the exposed hot boundaries of the underlying cells.
        float vents = rift * smoothstep(.44,.68,heat+thread*.13);
        vec3 furnace = vec3(1.39,.84,.94) + vec3(.54,.94,.81)*thread;
        plasma = mix(plasma, furnace, vents*(.53+.41*ignition));
        // Give the hot granules a cool white centre. The same footprint as the
        // fine convection fades them out when the star shrinks in the distance.
        float sparks = smoothstep(.62,.86,eddy*.75 + cell*.25);
        plasma += vec3(.34,.42,.49)*nearWeight*sparks;
        plasma *= 1.-.69*spot;

        float limb = pow(1.-mu,2.35);
        plasma = plasma * (1. - .29*limb) + vec3(1.17,1.02,1.47)*limb*(.86+.43*grain);
        return plasma/(1.+.215*plasma);
    }
    vec3 color = mix(vec3(.14,.016,.36), vec3(.68,.18,.97), smoothstep(.20,.54,heat));
    color = mix(color, vec3(1.,.88,1.), smoothstep(.48,.75,heat));
    color += vec3(.44,.37,.39) * line * (.42 + .58 * grain);
    color += nearWeight * vec3(.26,.16,.21) * filament * (.25 + line);
    if (Observation.x > .5) {
        color = color * vec3(.95,.87,1.12) / (1. + .34 * color);
        color += vec3(.58,.49,.86) * pow(1. - mu, 2.1);
        if (Observation.y == float(layer + 1)) color = mix(color, vec3(.92,.96,1.), 1. - smoothstep(.23,.59,mu));
        return color;
    }
    return color + vec3(.79,.68,.97) * pow(1. - mu, 2.1);
}

vec3 corona() {
    vec2 p = uv * 3.5;
    // Distance from the sight line to the star, in stellar radii. The visible limb
    // projects beyond a flat disc at close range.
    float r = length(cross(normalize(view), ModelViewMat[3].xyz)) / StarRadius;
    if (length(p) > 3.5) return vec3(0.);
    float h = max(0., r - 1.);
    if (inWorld()) {
        if (r < .99 || max(r,length(p)) >= 3.40) return vec3(0.);
        // Closest point on this viewing ray relative to the star. Plumes stay in the world on camera roll.
        vec3 v = normalize(view);
        vec3 radial = transpose(mat3(ModelViewMat)) * (v*dot(v,ModelViewMat[3].xyz)-ModelViewMat[3].xyz);
        vec3 direction = radial / max(.001, length(radial));
        vec3 shift = vec3(sin(Phase*3.),cos(Phase*2.),sin(Phase*5.));
        float wind = field(direction*6. + shift - h*1.85);
        float veil = exp(-h*2.55)*(.112+.154*wind);
        float tail = 1.-smoothstep(1.44,3.40,max(r,length(p)));
        // Only the broad veil is still visible at this height. The stream's
        // maximum contribution there is .97*exp(-1.7*3.45), below 1/255.
        vec3 haze = vec3(.31,.102,.81)*veil;
        if (h >= 1.7) return haze*tail;
        float plume = field(direction*19. + 2.3*wind + shift.yzx - h*3.);
        float root = exp(-h*23.)*(.48+.62*wind);
        float stream = exp(-h*(3.45+5.*(1.-wind))) * (.09+.88*plume*plume);
        float jet = 0.;
        // Beyond one radius of altitude the jet falls below one display step.
        if (h < 1.) {
            float filament = field(direction*43. + shift*2. + plume*2.4 - h*2.4);
            float burst = transfer(.06+.21*h,.105);
            jet = smoothstep(.41,.9,wind*.57 + filament*.43) * exp(-h*6.) * (.24+.74*burst);
        }
        return (vec3(.93,.81,1.18)*root + vec3(.61,.32,.95)*stream + haze + vec3(1.,.48,.22)*jet) * tail;
    }
    vec2 d = p / max(length(p), .001);
    float wind = field(vec3(d * 7. + h * 1.7, sin(Phase * 11.) - h * 2.5));
    float plume = field(vec3(d * 21. + wind * 3., cos(Phase * 9.) - h * 4.));
    float rays = exp(-h * (2.8 + 5. * (1. - wind))) * (.17 + .69 * plume);
    float haze = exp(-h * 1.95) * (.32 + .38 * wind);
    float flare = exp(-abs(p.y) * 25.) * .28 + exp(-abs(p.x) * 34.) * .12;
    return (vec3(.73,.40,.99) * rays + vec3(.47,.12,.89) * haze + vec3(.75,.53,1.) * flare)
         * (1. - smoothstep(1.35, 3.5, max(r, length(p))));
}

// Emissive-only geometry uses the opaque depth buffer and the same fog factor as the star.
vec3 flux() {
    float phase = 6.2831853*seed;
    float t = uv.x;
    float y = uv.y;
    float beat = Phase*20.;
    if (material == 12) {
        float a = mix(.05,1.95,t)*3.14159265;
        float p = 8.*a - 2.*beat;
        float tail = .5+.5*cos(p+.83);
        float head = pow(max(0.,.5+.5*cos(p)),15.);
        float crest = .78*head+.39*tail*tail*tail;
        float beam = groove(y,.095,max(.035,.65*fwidth(y)));
        float fringe = exp(-abs(y)*3.6);
        float taper = smoothstep(.001,.011,min(t,1.-t))*(1.-smoothstep(.64,1.,abs(y)));
        vec3 violet = vec3(.32,.21,1.)*(.18+crest)*fringe;
        vec3 silver = vec3(.78,.79,1.)*(.07+.84*crest)*beam;
        float release = transfer(.837+.121*abs(t*2.-1.),.076);
        return edge*taper*(violet+silver+vec3(.47,.36,.58)*head*fringe
                         + vec3(.44,.78,1.)*release*(.81*fringe+.39*beam));
    }
    if (material == 11) {
        float r = length(uv);
        float wave = .5+.5*cos(beat+phase);
        float lens = exp(-r*r*6.) * (.29+.18*wave);
        float spike = exp(-abs(y)*29.) * max(0.,1.-abs(t)) * (.42+.5*wave);
        float rim = groove(r-.53,.013,max(.004,fwidth(r)));
        vec3 tint = layer == 3 && local.x < 0. ? vec3(.69,.45,1.) : vec3(1.,.09,.22);
        float impact = transfer(.49+.081*(3.-float(layer))+.06*r,.067);
        return edge * (tint*(lens+.33*rim*wave) + vec3(1.,.57,.57)*spike
             + vec3(1.,.50,.21)*impact*(.41*rim+.56*spike+.38*lens)) * (1.-smoothstep(.80,1.,r));
    }
    float across = max(.002,.52*fwidth(y));
    float s = sin(t*3.14159265);
    float flick = sin(t*28. - 23.*Phase + phase);
    float curl = sin(t*11.+phase - 9.*Phase);
    float strand = y - s*(.23*curl+.071*flick);
    float knots = .5+.5*cos(beat - t*12.56637 + phase);
    float vein = groove(strand,.047,across+.032);
    float split = groove(y+s*(.43*curl+.143*flick),.029,across+.018);
    float diffuse = exp(-abs(strand)*4.3);
    float energy = .5+.5*cos(beat - 6.2831853*t + phase);
    float bundle = 1.-smoothstep(.55,1.,abs(y));
    if (material == 16) {
        float draw = transfer(.071+.119*t+.041*seed, .064);
        float after = transfer(.109+.119*t+.041*seed, .089);
        return edge*bundle*(vec3(1.,.74,.34)*draw*(.79*vein+.32*split+.51*diffuse)
                          + vec3(.69,.22,.08)*after*diffuse*.42);
    }
    if (material == 9) {
        float activity = smoothstep(.05,.94,.5+.5*cos(Phase*12.+phase));
        float rain = .5+.5*cos(41.*t-Phase*56.+phase);
        float body = (.17+.83*activity)*(.68+.32*knots);
        float strand2 = y-s*(.41*sin(t*8.+phase-Phase*13.)+.09*flick);
        float loop = groove(strand2,.021,across+.018);
        float braid = exp(-abs(strand2)*8.);
        vec3 hot = vec3(1.,.79,.46)*(.92*vein+.55*split + loop*(.33+.84*rain));
        vec3 flare = vec3(1.,.27,.09)*(diffuse+.54*braid) + vec3(.67,.055,.21)*exp(-4.*y*y);
        return edge*bundle*body*(hot*.83 + flare*.52);
    }
    float light = energy*energy*energy;
    float gate = .26+.74*smoothstep(.07,.95,.5+.5*cos(phase + Phase*9.));
    float flare = exp(-13.*min(t,1.-t));
    vec3 wire = vec3(.83,.76,1.)*(vein+.6*split);
    vec3 haze = vec3(.30,.17,.93)*(.48*diffuse+.16*bundle);
    vec3 head = vec3(.75,.54,1.)*(.9*light+.84*flare)*diffuse;
    float relay = transfer(.22+.27*t,.062);
    return edge*bundle*(.46*(gate*(wire*(.54+.4*knots)+haze)+head*.8)
            + vec3(.43,.86,1.)*relay*(vein+.48*split+.74*diffuse));
}

// Ray from the wing toward the reflected scene. All intersections and the texture
// on the virtual star are in the same local frame as the visible photosphere.
vec3 wingReflection(vec3 ray, float blur) {
    float forward = -dot(local,ray);
    vec3 closest = (local + forward*ray) / StarRadius;
    float disk = dot(closest,closest);
    float up = .5+.5*ray.y;
    float openSky = smoothstep(-.11,.11,dot(ray,Veil[1].xyz));
    float horizon = 1.-smoothstep(.012,.14,abs(ray.y+.09));
    vec3 scene = mix(vec3(.12,.093,.235),vec3(.29,.42,.73),up);
    scene *= (.42+.58*openSky)*(.25+.75*WorldSun.w);
    scene += vec3(.30,.39,.58)*horizon*(.12+.72*WorldSun.w)*openSky;
    if (forward <= 0. || disk >= 1.+blur) return scene;

    // Near intersection only. Clamp the last antialiasing samples to the limb.
    vec3 normalOnStar = normalize(closest - ray*sqrt(max(0.,1.-disk)));
    float coverage = 1.-smoothstep(1.-blur,1.+blur,disk);
    float limb = groove(disk-.948,.041,blur);
    vec3 image = vec3(.43,.18,.75);
    if (blur < .29) image = mix(starImage(normalOnStar),image,smoothstep(.065,.29,blur));
    return mix(scene,image,coverage) + vec3(.64,.41,.72)*limb;
}

// Keep the cell pattern visible even when the large reflected disc fills an entire wing.
vec3 wingFinish(vec3 c) {
    vec3 over = max(c-.69,vec3(0.));
    return min(c,vec3(.69)) + over/(1.+3.05*over);
}

vec3 collector(vec3 n, vec3 dir) {
    vec3 toStar = -mat3(ModelViewMat)*normalize(local);
    float halfCone = StarRadius/length(local);
    float incidence = dot(n,toStar);
    // Integrate a soft terminator across the apparent diameter of the star.
    float lit = clamp(.5+.5*incidence/halfCone,0.,1.);
    float starlight = halfCone*lit*lit + max(0.,incidence-halfCone);
    float direct = WorldSun.w*sunVisibility(local);
    float sunlight = max(0.,dot(n,WorldSun.xyz))*direct;
    float edgeLight = 1.-clamp(dot(n,dir),0.,1.);
    float fresnel = edgeLight*edgeLight*edgeLight*edgeLight*edgeLight;
    float charge = transfer(.19+.041*seed, .076);
    float sweep = .45*pow(.5+.5*cos(seed*12.566371+Phase*10.),6.)+.75*charge;
    vec2 aa = max(vec2(.002),fwidth(uv)*.6);
    vec3 reflected = reflect(-dir,n);
    vec3 ray = normalize(transpose(mat3(ModelViewMat))*reflected);
    float blur = clamp(3.4*length(fwidth(dir))+.15*length(fwidth(local)),.022,.35);
    vec3 mirror = wingReflection(ray,blur);
    float aligned = max(0.,dot(reflected,WorldSun.xyz));
    float spec = (.75*pow(aligned,108.)+.28*pow(aligned,20.))*direct
               * smoothstep(0.,.08,dot(n,WorldSun.xyz));
    vec3 alloy = vec3(.39,.48,.66)*(.55+.54*sunlight+.46*edgeLight)+vec3(.43,.21,.51)*starlight;
    alloy += mirror*(.46+.41*fresnel)+vec3(.84,.96,1.)*spec;
    vec3 brass = vec3(1.,.67,.27)*(.62+.21*starlight+.26*sweep+.22*sunlight);
    brass += vec3(1.,.78,.36)*mirror*(.52+.39*fresnel)+vec3(1.,.91,.63)*spec;
    if (material == 15) {
        float rail = groove(uv.y,.32,aa.y);
        float edgeBar = groove(abs(uv.y)-.76,.116,aa.y);
        float notch = groove(abs(uv.x-.5)-.33,.047,aa.x);
        return wingFinish(alloy*(.29+.36*rail+.64*edgeBar)+brass*.56*rail*notch);
    }
    if (material == 14) {
        float r = length(uv);
        float w = max(aa.x,aa.y);
        float ring = groove(r-.61,.060,w);
        float core = 1.-smoothstep(.21-w,.33+w,r);
        float rim = groove(r-.843,.058,w);
        vec2 sector = abs(uv);
        float axis = min(min(sector.x,sector.y),.707*abs(sector.x-sector.y));
        float key = groove(axis,.053,w);
        float knurl = groove(r-.74,.129,w)*key;
        float bezel = groove(r-.406,.028,w);
        float bevel = .5+.5*dot(uv,vec2(.6,.8));
        vec3 aperture = mix(vec3(1.,.46,.15),vec3(1.19,1.09,.84),core);
        vec3 frame = alloy*(.20+rim*(.59+bevel)+.73*knurl);
        return wingFinish(frame + brass*(ring*(1.-.7*key)+.51*bezel)) + aperture*(.72+.31*sweep)*core
             + vec3(.36,.67,.83)*charge*(knurl+.8*ring+.66*rim)
             + vec3(.57,.21,.066)*exp(-r*r*4.) + vec3(.33,.24,.12)*knurl;
    }
    float x = uv.x, y = abs(uv.y);
    float cellBorder = max(abs(x-.54)-.335,(y-.76)*.23);
    float w = max(aa.x,.23*aa.y);
    float mask = 1.-smoothstep(-w,w,cellBorder);
    float rails = groove(cellBorder-.016,.014,w);
    float cap = groove(x-.927,.022,aa.x)*groove(y,.57,aa.y);
    float joint = groove(x-.141,.032,aa.x);
    float cells = groove(fract((x-.205)*7.46)-.5,.037,aa.x*7.46);
    float spine = groove(y,.046,aa.y);
    float contact = groove(y-.58,.028,aa.y);
    float tilt = dot(dir,mat3(ModelViewMat)*normalize(local));
    float iridescence = .5+.5*cos(9.*tilt+4.1*x-1.7*uv.y+3.*edgeLight);
    float grain = groove(fract(y*8.)-.5,.115,aa.y*8.);
    float glint = groove(x-.31*uv.y-.54-.55*sin(6.*Phase+seed*12.566371),.075,max(w,.14));
    vec3 glass = mix(vec3(.036,.062,.147),vec3(.104,.149,.385),iridescence);
    glass += vec3(.13,.047,.21)*starlight + vec3(.62,.85,1.)*spec;
    glass += mirror*(.39+.46*fresnel)*vec3(.90,.92,1.);
    glass += vec3(.20,.29,.49)*(.56*cells+.67*spine+.67*glint+.105*grain);
    glass += vec3(.56,.63,.73)*(.31*contact+.6*spine*cells);
    float scan = transfer(.19+.041*seed + .09*x, .042);
    float edgeBar = groove(y-.91,.035,aa.y)*groove(x-.539,.31,aa.x);
    float lock = groove(y-.459,.08,aa.y)*joint;
    vec3 frame = alloy*(.19+.45*joint+.92*rails+.70*edgeBar+.32*cap);
    // Wing UVs invert MillenniumSwarm.part. The hub has radius .57 and eight flat faces.
    float arm = .32+1.68*x;
    float gap = max(arm,.707107*(arm+.4*y))-.52661;
    float occlusion = .43+.57*smoothstep(-.014,.235,gap);
    vec3 surface = mix(frame,glass,mask) + brass*(cap+.24*joint+.65*lock);
    return wingFinish(surface*occlusion) + vec3(.70,.81,1.)*sweep*cap
         + vec3(.31,.74,.95)*scan*mask*(.48+.45*cells+.3*contact);
}

// The guide flashes when a crest reaches the surface, then the disturbance
// travels along the sphere. Stagger the pair by half a cycle (three seconds).
float shelterTime() {
    return fract(Phase*(40./6.2831853) + .5*seed + .065);
}

vec4 shelterArc() {
    float t = uv.x, y = uv.y;
    float aa = max(.003,.56*fwidth(y));
    float line = groove(y,.094,aa);
    float haze = exp(-4.*y*y);
    if (material == 21) {
        float lane = t*48. + (1.-2.*seed)*Phase*(24./6.2831853);
        float width = max(.001,.55*fwidth(lane));
        float joint = groove(fract(lane)-.5,.065,width);
        float tick = groove(fract(lane*.25)-.5,.039,width*.25);
        float trace = groove(abs(y)-.55,.058,aa);
        float core = groove(y,.24,aa);
        vec3 gold = vec3(1.06,.62,.26);
        vec3 wire = mix(vec3(.27,.14,.67),gold,.43*joint + .82*tick);
        vec3 c = wire*(.76*core+.37*haze) + vec3(.63,.71,1.)*(.35*line+trace*(.34+.51*joint));
        return edge * vec4(c + gold*tick*(.64*haze+.61*core), .66*core+.4*trace);
    }
    float k = float(material-19);
    float d = fract(shelterTime()+.496-.002*k-t+.5)-.5;
    float signal = ShelterPulse * smoothstep(0.,.055,min(t,1.-t));
    float head = signal * exp(-d*d*9200.);
    float tail = exp(-abs(d)*21.) * smoothstep(-.011,.012,d);
    float free = smoothstep(.001,.003,abs(t-.5));
    float strength = (.72-.30*cos(6.2831853*t))*(1.-.22*k);
    vec3 tint = mix(vec3(.41,.72,1.),vec3(.97,.61,.85),k);
    float wake = exp(-max(0.,.5-t)*21.) * (1.-smoothstep(.5,.507,t));
    vec3 light = tint*(strength + 1.3*wake)*(line+.33*haze);
    light += mix(tint,vec3(1.,.64,.25),head)*(tail*signal+2.1*head)*(line+.48*haze);
    return edge*free*vec4(light,.49*line);
}

float shelterCells(vec2 p) {
    const vec2 size = vec2(1.,1.73205);
    vec2 a = mod(p,size)-size*.5, b = mod(p+size*.5,size)-size*.5;
    vec2 q = abs(dot(a,a)<dot(b,b) ? a : b);
    float d = .5 - max(q.x,dot(q,vec2(.5,.866025)));
    float blur = max(.008,.53*length(fwidth(p)));
    return groove(d,.019,blur) * (1.-smoothstep(.28,.70,blur));
}

vec4 shelterField() {
    mat3 basis = mat3(ModelViewMat);
    vec3 v = transpose(basis)*normalize(-view);
    float t = shelterTime();
    float flash = ShelterPulse * (exp(-110.*t*t) + .48*exp(-570.*(t-.23)*(t-.23)));
    vec3 hit = normalize(vec3(uv.x,2.*edge-1.,uv.y));
    vec3 blue = vec3(.24,.64,1.);
    vec3 violet = vec3(.65,.33,1.);
    vec3 gold = vec3(1.,.59,.21);
    if (material == 18) {
        // Perpendicular distance of the actual eye ray, also for oblique views.
        vec3 q = local - v*dot(v,local);
        float r = length(q);
        float band = r-1.;
        float limb = exp(-13.*abs(band));
        float fade = 1.-smoothstep(1.23,1.4,r);
        float wave = band-.37*t;
        float jitter = sin(43.*r+4.*sin(14.*q.y+Phase*20.)-Phase*40.);
        float ripple = exp(-630.*wave*wave)*ShelterPulse*(1.-t)*(.64+.36*jitter);
        vec3 rays = q-hit+v*dot(v,hit);
        float scatter = exp(-6.*length(rays));
        // Light scatters into short streaks around the contact point. The footprint
        // filter removes individual streaks once the whole shield is only a few pixels.
        vec3 east = normalize(cross(v,abs(v.y)>.94 ? vec3(0,0,1) : vec3(0,1,0)));
        vec2 p = vec2(dot(rays,east),dot(rays,cross(east,v)));
        float a = atan(p.y,p.x+.00001);
        float burst = sin(a*13.+1.7*sin(5.*a)+2.*t);
        float strands = pow(.5+.5*burst,8.) * (1.-smoothstep(.02,.13,length(fwidth(p))));
        scatter *= .59 + 1.8*strands;
        float fringe = exp(-3800.*(wave-.042)*(wave-.042))*(1.-t)*ShelterPulse;
        vec3 air = mix(blue,violet,.5+.5*jitter)*(.33*limb+.25*ripple+.19*fringe);
        return vec4(fade*(air+flash*scatter*(gold+.51*blue)),0.);
    }
    vec3 n = normalize(local);
    float incidence = clamp(dot(n,v),0.,1.);
    float fresnel = pow(1.-incidence,2.2);
    float d = length(n-hit);
    float front = d-2.35*t;
    float pulse = exp(-15.*front*front)*(1.-t)*ShelterPulse;
    float width = max(.003,.61*fwidth(d));
    float ring = groove(front,.026,width)+.41*groove(front+.13,.016,width);
    vec3 reflected = reflect(-v,n);
    vec3 warped = n + .041*pulse*sin(43.*front)*cross(hit,n);
    // Shear the hexagonal seams near the advancing wave.
    vec3 grid = warped*6.5;
    vec3 weight = n*n;
    weight *= weight;
    weight /= dot(vec3(1.),weight);
    float cell = dot(weight,vec3(shelterCells(grid.zy),shelterCells(grid.xz),shelterCells(grid.xy)));
    float shine = pow(max(0.,dot(reflected,normalize(vec3(-.54,.79,.29)))),38.);
    float sun = clamp(dot(basis*reflected,WorldSun.xyz),0.,1.);
    float rim = 1.-smoothstep(.09,.51,incidence);
    float hot = max(0.,-n.x+.28*n.y);
    vec3 tint = mix(blue,violet,smoothstep(-.72,.64,n.y));
    vec3 c = vec3(.012,.027,.065)+tint*(.07+.22*cell+.31*rim+.91*fresnel);
    c += gold*hot*(.05+.63*rim)+vec3(.84,.94,1.)*(shine*.68+pow(sun,82.)*WorldSun.w);
    c += (gold+.31*blue)*flash*exp(-6.*d)*1.45;
    c += pulse*(mix(blue,gold,t)*(.24+.51*cell+ring)+violet*.18*sin(39.*front));
    return vec4(c,.23+.12*WorldSun.w+.37*rim+.17*pulse);
}

// One finite sweep along actual material coordinates, followed by a stationary trim.
float inspectWave(float time, float coordinate, float width) {
    float rise = smoothstep(.0,.15,time);
    float fade = 1.-smoothstep(.72,1.,time);
    float d = coordinate - mix(-.16,1.16,time*time*(3.-2.*time));
    return rise * fade * (.82 * strip(d,width,.034) + .30 * strip(d+.133,.42*width,.03));
}

float routeWake(float phase) {
    return smoothstep(.0,.083,phase) * (1.-smoothstep(.16,.40,phase));
}

vec3 routeLight() {
    if (layer > 5) return vec3(0.);
    bool plates = layer < 4;
    bool cage = layer == 4;
    float nearCore = float(5-layer)/5.;
    vec3 axis = normalize(local);
    float latitude = .5 + .5*axis.y;
    float shade = .48 + .52*smoothstep(-.45,.86,axis.y);
    bool seam = material == 2 || material == 7;
    float etch = seam ? .72 : smoothstep(.69,.95,edge);
    vec3 light = vec3(0.);
    if (PageLightA.x > 0. && (seam || cage)) {
        float scan = inspectWave(PageTimeA.x, .24 + .56*nearCore + .14*latitude,.19);
        float wake = .51*routeWake(PageTimeA.x);
        light += vec3(.67,.76,1.) * PageLightA.x * (scan+wake) * (.55+.45*etch) * shade;
    }
    if (PageLightA.y > 0. && layer >= 3) {
        // The work view frames the inner reflector, suspension cage and stellar core.
        float scan = inspectWave(PageTimeA.y, .29*latitude + .67*nearCore,.18);
        float band = cage ? .68 + .32*strip(uv.y-.32,.20,.09)
                   : plates ? etch * .48 + .28 : .60 + .40*(1.-abs(axis.y));
        light += vec3(.69,.56,1.) * PageLightA.y * band * ((cage ? .24 : .16) + .78*scan);
    }
    if (PageLightA.z > 0. && plates && (material == 1 || material == 8 || seam)) {
        // The polished inner faces answer in a radial sequence, not as a power meter.
        float scan = inspectWave(PageTimeA.z, .75 - .63*nearCore + .22*latitude,.18);
        float channel = seam ? .78 : .31 + .69*strip(edge-.79,.12,.045);
        light += vec3(.57,.75,1.) * PageLightA.z * channel * (.16 + .91*scan);
    }
    if (PageLightB.x > 0. && plates) {
        // Outer, middle, inner, veil: etch the real plate joints in four readable steps.
        float scan = inspectWave(PageTimeB.x, .16 + .21*float(layer) + .12*latitude,.19);
        vec3 alloy = mix(vec3(.78,.88,1.),vec3(.73,.61,1.),float(layer)/3.);
        float line = seam ? .52+.48*strip(uv.y-.63,.24,.045) : etch * .83;
        light += alloy * PageLightB.x * line * (.16 + .77*scan);
    }
    if (PageLightB.y > 0. && (plates || cage)) {
        // Cool inspection light on the actual struts and transverse part seams. Not an alert.
        float f = 1.-latitude;
        float scan = inspectWave(PageTimeB.y, .12 + .76*f + .07*nearCore,.15);
        float traced = cage ? .62 + .38*strip(uv.y-.67,.14,.06) : (.29+.71*etch)*.60;
        light += vec3(.79,.79,1.) * PageLightB.y * traced * ((cage ? .33 : .06) + .89*scan);
    }
    if (PageLightB.w > 0.) {
        float scan = inspectWave(PageTimeB.w, .18 + .65*(1.-nearCore) + .13*latitude,.24);
        float wake = routeWake(PageTimeB.w);
        light += vec3(.73,.83,1.) * PageLightB.w *
            (scan*(plates ? .16+.57*etch : .70) + wake*(layer < 3 ? .23*etch : .44));
    }
    // Compress overlapping sweeps from fast reversals rather than bleaching the alloy.
    return light / (1. + .37*max(light.r,max(light.g,light.b)));
}

void main() {
    vec3 relative = transpose(mat3(ModelViewMat)) * view;
    float distanceToEye = Fade.z > .5 ? max(length(relative.xz), abs(relative.y)) : length(view);
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, distanceToEye) * Mist.a : 0.;
    if (layer == 9) {
        fragColor = (material >= 19 ? shelterArc() : shelterField()) * (1.-fog);
        return;
    }
    if ((material >= 9 && material <= 12) || material == 16) {
        fragColor = vec4(flux() * (1. - fog), 0.);
        return;
    }
    if (material == 6) {
        fragColor = vec4(corona() * (1. - fog), 0.);
        if (Observation.x > .5) fragColor.rgb *= .64;
        return;
    }
    vec3 n = normalize(cross(dFdx(view), dFdy(view)));
    vec3 color = layer == 8 ? collector(n, normalize(-view))
               : material == 5 ? photosphere() : shell(n, normalize(-view));
    if (Observation.x > .5) {
        if (material == 1) color *= vec3(.64,.77,.87);
        if (material == 0) {
            // Regrade the two existing red windows, retaining the alloy shading and sprite detail.
            float inlay = max(0., color.r - max(color.g, color.b));
            color *= vec3(1.08,1.22,1.36);
            color += inlay * (Observation.x > 1.5 ? vec3(-.39,.78,.94) : vec3(-.76,.02,.04));
        }
    }
    if (Observation.x > .5 && dot(PageLightA + PageLightB,vec4(1.)) > 0. && !inWorld()) color += routeLight();
    if (Observation.x > .5 && Glint > 0. && layer < 5) {
        // A grazing, camera-relative rim catches the plates while turning, not the sky or star.
        float grazing = 1. - abs(dot(n, normalize(-view)));
        float bevel = material == 2 || material == 4 ? .68 : .48 * smoothstep(.84,1.,edge);
        float sheen = .22 + .78 * smoothstep(-.2,.84,dot(n,vec3(-.45,.75,.48)));
        color += vec3(.31,.33,.52) * Glint * sheen * (bevel + .64*grazing*grazing);
    }
    if (Fade.w > .5) {
        if (fog >= 1.) discard;
        fragColor = vec4(color, 1. - fog);
    } else {
        fragColor = vec4(mix(color, Mist.rgb, fog), 1.);
    }
    if (Observation.y == float(layer + 1) && layer < 5) {
        // Highlight only visible faces of the actual selected mesh. No overlay or extra depth pass.
        float accent = material == 4 ? .42 + .52 * strip(min(uv.x, 1. - uv.x), .12, .06)
                     : material == 7 ? .25 + .62 * strip(uv.y - .24,.15,.12)
                     : material == 2 ? .13 : .46 * smoothstep(.938,1.,edge);
        fragColor.rgb = mix(fragColor.rgb, vec3(.86,.93,1.), accent);
    }
    if (Observation.y == float(layer + 1) && Contact.w < 1.) {
        // Chord distance on the actual hit component. Two silver/lilac waves follow its spin,
        // disappear at its cut-outs and stay hidden behind closer armour.
        float d = length(normalize(local) - Contact.xyz);
        float front = d - 2.22 * Contact.w;
        float aa = clamp(fwidth(d),.014,.093);
        float crest = strip(front, .066, aa);
        float echo = strip(front + .255, .022, aa);
        float wake = 1. - smoothstep(.04,.33,abs(front + .065));
        float energy = (1. - smoothstep(.50,1.,Contact.w)) * (.73 * crest + .32 * echo + .24 * wake);
        fragColor.rgb = mix(fragColor.rgb, mix(vec3(.66,.56,1.),vec3(.94,.97,1.),crest), energy);
    }
}
