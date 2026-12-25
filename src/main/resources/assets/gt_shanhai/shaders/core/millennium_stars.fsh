#version 150

uniform sampler2D Sampler0;
#moj_import <gt_shanhai:millennium_light.glsl>
// Six low-resolution block sprites. The photosphere and corona are entirely procedural.
uniform vec4 Tile0, Tile1, Tile2, Tile3, Tile4, Tile5;
uniform mat4 ModelViewMat, Outer, Middle, Inner, Veil, Cage;
uniform float Phase, StarRadius;
uniform float ShelterPulse;
uniform float BarrierRadius;
uniform vec4 RainInner;
uniform vec4 Construction;
// Confirmed generation, calculation, synthesis and dispatched CWU, independent of the research profile.
uniform vec4 WorldLoad;
uniform vec2 PulsePalette; // spectrum on the metalwork; alternate photosphere
uniform vec4 PulseChart;   // ordered pulse sources and high contrast
uniform float DispatchPhase;
uniform vec2 StationAxis;
uniform float Fabrication;
uniform float Forming;
in float frontier;
// x: world / terminal / working terminal. y: signed one-based target.
// Positive is a depth hit, negative a catalogue reference, zero the unmarked overview.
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
    if (inWorld()) {
        // The photosphere spans a larger solid angle at the innermost shutters.
        // Coarse levels integrate many small slits, while retaining the moving terminator.
        if (r > 50. && Construction.x >= 4.) through *= 1.-panelMask(transpose(mat3(Veil))*ray,4.75).r;
        if (r > 70. && Construction.x >= 3.) through *= 1.-panelMask(transpose(mat3(Inner))*ray,4.25).r;
        if (r > 96. && Construction.x >= 2.) through *= 1.-panelMask(transpose(mat3(Middle))*ray,3.85).r;
        return through;
    }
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

// Zero distance is the transmitter. The leading edge reaches both clamps at the shared pulse peak.
float outbound(float distanceLeft) {
    float d = abs(fract(DispatchPhase + distanceLeft + .5) - .5);
    return WorldLoad.w * (.28 + .92*(1.-smoothstep(.018,.18,d)));
}

float arrival(int target, float id) {
    // Each plate needs a rigid shutter. seed is constant across all its triangles.
    return .49 + .081*(3.-float(target)) + .063*id;
}

float wavefront() {
    return transfer(arrival(layer,seed) + .036*edge, .106);
}

// A wave crosses neighbouring tiles in physical order. Use the same 120-tick clock as
// the shutter transfer, with a much smaller timing offset for local variation.
float relayFront(vec3 radial, float track) {
    float at = .17 + .53*dot(radial,vec3(.42,.78,-.46)) + .073*float(layer) + .028*seed;
    return transfer(at + .16*track, .092);
}

float shutterOpening(float at) {
    return smoothstep(.03,.83,transfer(at+.044,.155));
}

// Opposed sliding covers in the recess between the two red windows. The plate stays solid.
vec3 shutter(vec3 metal, vec2 uvPlate, vec2 aaPlate, float grilleFootprint, float openAmount, float sun) {
    vec2 p = abs(uvPlate);
    float footprint = max(aaPlate.x, aaPlate.y);
    if (p.x >= .455 || p.y >= .222 || footprint >= .12) return metal;
    float aa = min(.035, footprint);
    float detail = 1. - smoothstep(.009, .039, grilleFootprint);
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
    // The two advancing lips and the fixed recess pick up the exposed copper winding.
    float warmth = openAmount*(1.-smoothstep(.09,.21,p.y));
    panel += amber*warmth*(.46*bevel+.105*exp(-20.*abs(cut)));
    frame += amber*warmth*(.31*casing+.53*rail);
    float visibility = 1.-smoothstep(.044,.12,footprint);
    return mix(metal,mix(frame,panel,inset),visibility);
}

// Intersect in the stationary frame, then undo only the struck shell's rotation.
// The lookup uses the same directions for all four sets of scaled polygons.
vec4 shellHit(vec3 point, vec3 ray, float r, mat3 basis, bool inside, float lod) {
    if (Construction.x > 0. && (r < 50. ? Construction.x < 4. : r < 70. ? Construction.x < 3.
                                      : r < 100. && Construction.x < 2.)) return vec4(0.);
    float b = dot(point,ray);
    float chord2 = b*b + r*r - dot(point,point);
    if (!inside && (b >= 0. || chord2 <= 0.)) return vec4(0.);
    float travel = (inside ? 1. : -1.)*sqrt(max(0.,chord2)) - b;
    vec3 hit = transpose(basis)*(point + ray*travel)/r;
    return panelMask(hit,lod) * (inside ? 1. : smoothstep(0.,.035*r*r,chord2));
}

// Ring housing and the two narrow latitude bands, seen from inside their cylinders.
// x = coverage, y = light from the equatorial guide. Use a wider footprint for shadows.
vec2 ringHit(vec3 point, vec3 ray, float blur, vec2 blockHit) {
    if (Construction.x > 0. && Construction.x < 5.) return vec2(0.);
    float a = max(dot(ray.xz,ray.xz),.00001);
    float b = dot(point.xz,ray.xz);
    vec2 radius = vec2(139.,120.);
    vec2 t = (sqrt(max(vec2(0.),b*b+a*(radius*radius-dot(point.xz,point.xz))))-b)/a;
    vec2 h = abs(point.y+t*ray.y);
    vec2 width = vec2(5.3,.625)+abs(ray.y)*inversesqrt(a)*vec2(8.,1.25);
    vec2 hit = 1.-smoothstep(width-blur,width+blur,abs(h-vec2(0.,42.)));
    hit *= vec2(unblocked(blockHit,t.x),unblocked(blockHit,t.y));
    float band = 1.-smoothstep(.18,1.3+blur,abs(h.x-1.1));
    return vec2(max(hit.x,hit.y),band*hit.x);
}

vec2 ringHit(vec3 point, vec3 ray, float blur) {
    return ringHit(point,ray,blur,vec2(0.));
}

float visibility(vec3 point) {
    if (!inWorld() || skyPower() <= .001) return 0.;
    vec3 ray = transpose(mat3(ModelViewMat))*skyDirection();
    float r = length(point);
    float miss = length(point - ray * min(0.,dot(point,ray)));
    float shade = smoothstep(StarRadius-.64,StarRadius+.64,miss);
    if (r < 110.) shade *= 1.-.94*shellHit(point,ray,120.,mat3(Outer),true,2.95).r;
    if (r < 76.) shade *= 1.-.94*shellHit(point,ray,84.,mat3(Middle),true,2.75).r;
    if (r < 54.) shade *= 1.-.94*shellHit(point,ray,60.,mat3(Inner),true,2.55).r;
    if (r < 37.) shade *= 1.-.94*shellHit(point,ray,42.,mat3(Veil),true,2.35).r;
    return shade*(1.-.79*ringHit(point,ray,3.8).x);
}

// Water travels vertically, even when the controller is rotated. Trace only the
// larger shells. The small coverage filter softens the moving edges of rain shadows.
float rainPath(vec3 point) {
    const vec3 up = vec3(0,1,0);
    float r = length(point);
    float travel = 1.;
    if (r < 110.) travel *= 1.-shellHit(point,up,120.,mat3(Outer),true,1.15).r;
    if (r < 76.) travel *= 1.-shellHit(point,up,84.,mat3(Middle),true,1.25).r;
    if (r < 54.) travel *= 1.-shellHit(point,up,60.,mat3(Inner),true,1.35).r;
    if (r < 37.) travel *= 1.-shellHit(point,up,42.,mat3(Veil),true,1.5).r;
    return travel;
}

vec3 starImage(vec3 p);
vec3 starHue(float stage);

// A direction selects possible faces, never a colour. Resolve each hit on the
// rotating plate plane in the same UV frame as MillenniumMesh.plate.
uniform sampler2D FacetMap;
vec4 faceData(int row, int col) {
    return texelFetch(FacetMap,ivec2(col,row),0);
}

float plateEdge(vec2 p, int row) {
    vec4 a = faceData(row,2);
    vec4 b = faceData(row,3);
    vec4 c = faceData(row,4);
    return max(max(dot(p,a.xy),dot(p,a.zw)),max(max(dot(p,b.xy),dot(p,b.zw)),
                                                   max(dot(p,c.xy),dot(p,c.zw))));
}

float shellRadius(int i) {
    return i == 0 ? 120. : i == 1 ? 84. : i == 2 ? 60. : 42.;
}

mat3 rotor(int i) {
    return i == 0 ? mat3(Outer) : i == 1 ? mat3(Middle) : i == 2 ? mat3(Inner) : mat3(Veil);
}

// The reflected footprint is continuous through UV and panel-ID seams. It is
// computed before branching, so no derivatives of a discontinuous hit are used.
vec3 reflectedTile(vec4 rect, vec2 p, float aa) {
    vec2 span = rect.zw-rect.xy;
    return textureGrad(Sampler0,rect.xy+span*clamp(fract(p),.032,.968),
                       vec2(span.x*aa,0.),vec2(0.,span.y*aa)).rgb;
}

vec3 secondImage(vec3 hit, vec3 incoming, vec3 normal, int target, float aa) {
    vec3 back = reflect(incoming,normal);
    float t = -dot(hit,back);
    float disc = max(0.,dot(hit,hit)-t*t)/(StarRadius*StarRadius);
    if (t <= 0. || disc > 2.6) return vec3(0.);
    // The actual flat normal can aim the return ray through a completely
    // different gap. Test every intervening shell on that return path.
    float transmission = 1.;
    for (int i = target+1; i <= 3; ++i)
        transmission *= 1.-shellHit(hit,back,shellRadius(i),rotor(i),false,1.35).r;
    if (transmission < .01) return vec3(0.);
    vec3 point = hit+back*(t-StarRadius*sqrt(max(0.,1.-disc)));
    float blur = .12+min(.48,aa*5.);
    float core = 1.-smoothstep(1.-blur,1.+blur,disc);
    vec3 light = vec3(.55,.19,.88)*.8*exp(-2.6*abs(disc-1.));
    if (core > .001) light += starImage(normalize(point))*(1.38*core);
    return light*transmission;
}

vec3 facetColor(vec2 p, float e, float aa, bool lining, bool hub, float id,
                int target, vec3 point, vec3 normal, vec3 ray, vec2 grilleAA) {
    float light = skyPower();
    float sun = light*max(0.,dot(mat3(ModelViewMat)*normal,skyDirection()));
    float at = arrival(target,id);
    float pulse = transfer(at+.036*e,.106);
    float blink = .5+.5*cos(Phase*15.+id*5.1+dot(point,vec3(.054,.037,-.047)));
    float r = length(p);
    if (hub) {
        vec3 hubTile = reflectedTile(Tile3,p*.49+.5,aa);
        float lamp = groove(r-.37,.045,aa)+groove(r,.14,aa);
        return hubTile*(.63+.41*sun)+vec3(1.42,.061,.19)*lamp*(.7+.3*blink)
             + vec3(.57,.72,1.2)*groove(r-.564,.023,aa)
             + vec3(.93,.22,.39)*groove(r-.66,.034,aa)*smoothstep(.3,.6,abs(p.x));
    }
    vec2 q = abs(p);
    if (lining) {
        float lip = smoothstep(.79-aa,.98+aa,e);
        float cut = groove(e-.778,.009,aa);
        float rib = min(q.y,abs(.8660254*q.x-.5*q.y));
        float spokes = groove(rib,.008,aa)*smoothstep(.45,.69,e);
        vec3 silver = reflectedTile(Tile1,p*3.,aa*5.)*(.15+.16*light);
        silver += mix(vec3(.22,.13,.49),vec3(.52,.33,.81),.34+.36*id+.26*light);
        silver += secondImage(point,ray,normal,target,aa);
        silver *= 1.-.72*lip-.57*cut-.26*spokes;
        vec3 rail = mix(vec3(.38,.72,1.2),vec3(1.13,.57,1.48),pulse);
        return silver + rail*(groove(e-.891,.015,aa)+(.42+.71*pulse)*groove(e-.82,.012,aa))
             + vec3(.37,.33,.62)*groove(e-.854,.052,aa)*(.38+.62*pulse);
    }

    // Outer face contracts by BEVEL_INSET. The UVs of the inset are still
    // full-range, like those of the physical shutter and its two windows.
    float bevel = smoothstep(.895-aa,.895+aa,e);
    p /= .895;
    q = abs(p);
    e /= .895;
    vec3 metal = reflectedTile(Tile0,p*.48+.5,aa)*(.32+.22*light+.28*sun+.13*id);
    metal += vec3(.036,.048,.095)*(.59+light+id);
    metal *= 1.-.61*groove(e-.706,.018,aa)-.36*groove(q.x-.59,.061,aa)*groove(q.y,.16,aa);
    float trim = .51*groove(e-.902,.015,aa)+.28*groove(e-.742,.01,aa);
    float interrupted = smoothstep(.058,.105,q.y)*smoothstep(.08,.155,q.x);
    metal += vec3(.53,.71,1.13)*trim*(.58+.32*light+.55*sun);
    metal += vec3(.39,.47,1.04)*interrupted*groove(e-.783,.016,aa)*(.21+.92*pulse);
    metal = shutter(metal,p,grilleAA,grilleAA.x,shutterOpening(at),sun);
    float d = max(q.x-.17,abs(q.y-.344)-.026);
    float led = 1.-smoothstep(-aa,aa,d);
    metal *= .42+.58*smoothstep(.044-aa,.05+aa,d);
    metal += vec3(.38,.01,.047)*exp(-max(d,0.)*16.);
    metal += vec3(1.61,.073,.16)*led*(.76+.24*blink)*min(1.,.055/aa);
    return mix(metal,vec3(.21,.26,.47)*(.53+.64*sun+.39*light),bevel)
         + vec3(.45,.61,.87)*groove(e-1.,.012,aa);
}

// Differentiate the intersection with the already-chosen flat plane. Correct
// the two screen steps along the ray, then measure them in the shutter's U/V.
vec2 reflectedShutterAA(mat2x3 slide, vec3 travel, vec3 normal, vec3 u, vec3 v,
                        float incidence, float scale, float rough) {
    vec3 press = travel / incidence;
    vec3 dx = slide[0]-press*dot(normal,slide[0]);
    vec3 dy = slide[1]-press*dot(normal,slide[1]);
    vec2 span = abs(vec2(dot(u,dx),dot(v,dx))) + abs(vec2(dot(u,dy),dot(v,dy)));
    return clamp(.58*span/(.895*scale)+.043*rough*rough,vec2(.002),vec2(.12));
}

// Trace until the first opaque hit, or see through a gap onto the following
// shell. RGBA is premultiplied radiance and coverage, including at silhouettes.
vec4 adjacentShell(vec3 ray, int first, bool outward, float rough, float footprint,
                   mat2x3 originGrad, mat2x3 rayGrad, vec2 blockHit) {
    // A reflection can only hit a completed shell. Cap the walk before solving
    // the first chord, including outward rays from the cage and collectors.
    int limit = Construction.x > 0. ? min(4,int(Construction.x)) : 4;
    if (outward && first < 4) first = min(first,limit-1);
    if (first < 0 || first >= limit) return vec4(0.);
    int stepIndex = outward ? -1 : 1;
    float forward = -dot(local,ray);
    float impact2 = max(0.,dot(local,local)-forward*forward);
    vec4 result = vec4(0.);
    for (int target = first; target >= 0 && target < limit; target += stepIndex) {
        float radius = shellRadius(target);
        float depth = outward ? 1.52-.04*float(target) : 0.;
        float boundary = radius-depth;
        float chord2 = boundary*boundary-impact2;
        if (chord2 <= 0.) break;
        float t = forward+(outward ? 1. : -1.)*sqrt(chord2);
        if (t <= 0.) break;
        mat3 basis = rotor(target);
        vec3 dir = transpose(basis)*(local+ray*t)/boundary;
        if (dir.y > .16) continue;
        float width = .42*footprint*(length(view)+t)/radius;
        float detail = (1.-smoothstep(.003,.011,width))*(1.-smoothstep(.21,.4,rough));
        if (!outward) detail *= smoothstep(.003,.055,chord2/(radius*radius));
        vec4 plate = vec4(0.);
        if (detail < 1.) {
            float lod = clamp(log2(max(1.,width*430.)) + 2.2*rough,.0,4.);
            vec4 mask = panelMask(dir,lod);
            if (!outward) mask *= smoothstep(0.,.019*radius*radius,chord2);
            plate = vec4(reflectedPanels(mask,outward ? 1. : 0.,skyPower()),mask.r)*unblocked(blockHit,t);
        }
        if (detail > 0.) {
            int size = textureSize(FacetMap,0).x;
            vec2 mapped = .5+.42*dir.xz/(1.-dir.y);
            ivec2 cell = clamp(ivec2(mapped*float(size)),ivec2(0),ivec2(size-1));
            ivec3 indices = ivec3(texelFetch(FacetMap,cell,0).xyz);
            vec3 origin = transpose(basis)*local;
            vec3 travel = transpose(basis)*ray;
            vec4 resolved = vec4(0.);
            for (int k = 0; k < 3; ++k) {
                int row = size+indices[k];
                vec4 plane = faceData(row,0);
                float incidence = dot(travel,plane.xyz);
                if ((outward ? incidence : -incidence) < .045) continue;
                float distanceOnRay = (plane.w*radius-depth-dot(origin,plane.xyz))/incidence;
                if (distanceOnRay <= 0.) continue;
                vec3 hit = origin+travel*distanceOnRay;
                vec4 tangent = faceData(row,1);
                vec3 v = cross(plane.xyz,tangent.xyz);
                float scale = radius*abs(tangent.w);
                vec2 p = vec2(dot(hit,tangent.xyz),dot(hit,v))/scale;
                float aa = clamp(width*radius/(scale*abs(incidence))+.043*rough*rough,.002,.12);
                float e = plateEdge(p,row);
                if (e >= 1.+aa) continue;
                float weight = 1.-smoothstep(1.-aa,1.+aa,e);
                float id = mod(float(indices[k])*73.,256.)/255.;
                vec2 grilleAA = vec2(aa);
                if (BarrierRadius > 0. && !outward && tangent.w > 0. &&
                    all(lessThan(abs(p),.895*vec2(.455,.222)))) {
                    // The rounding of the directional lookup must not affect derivatives.
                    mat2x3 slide = transpose(basis)*(originGrad+distanceOnRay*rayGrad);
                    grilleAA = reflectedShutterAA(slide,travel,plane.xyz,tangent.xyz,v,incidence,scale,rough);
                }
                vec3 color = facetColor(p,e,aa,outward,tangent.w < 0.,id,target,
                                        basis*hit,basis*plane.xyz,ray,grilleAA);
                resolved = vec4(color,1.)*weight*unblocked(blockHit,distanceOnRay);
                break;
            }
            plate = mix(plate,resolved,detail);
        }
        result += plate*(1.-result.a);
        if (result.a > .995) break;
    }
    return result;
}

// A facet can see a neighbouring reflector, the moving ring or the open sky.
// On inward-facing metal, solve the near hit on the stellar sphere in the same frame.
vec3 surroundings(vec3 ray, float rough, float footprint, vec4 hit, vec3 env, vec2 blockHit) {
    if (hit.a == 1.) return hit.rgb;
    float r = length(local);
    float forward = -dot(local,ray);
    bool outward = forward <= 0.;
    vec2 belt = ringHit(local,ray,.48+3.6*rough+65.*footprint,blockHit);
    env = mix(env,vec3(.095,.083,.21),belt.x) + vec3(.36,.26,1.25)*belt.y;
    float disc = max(0.,r*r-forward*forward)/(StarRadius*StarRadius);
    if (!outward && disc < 3.) {
        float blur = .035+rough*.65+min(.7,footprint*r/StarRadius);
        float depth = forward-StarRadius*sqrt(max(0.,1.-disc));
        float through = apertureLight(local/r,r)*unblocked(blockHit,depth);
        float coverage = through*(1.-smoothstep(1.-blur,1.+blur,disc));
        if (coverage > 0.) {
            vec3 image = mix(starImage(normalize(local + ray*depth)),starHue(Construction.x),rough);
            env = mix(env,image*1.64,coverage);
        }
        env += vec3(.59,.23,.85)*through*exp(-1.83*abs(disc-1.));
    }
    return env*(1.-hit.a) + hit.rgb;
}

vec3 panelSpectrum() {
    vec3 hue = starHue(Construction.x);
    if (Forming > 0.) return mix(hue,starHue(Construction.y),Forming);
    return hue;
}

vec3 shell(vec3 n, vec3 dir) {
    float graze = 1.0 - abs(dot(dir, n));
    float light = dot(n, vec3(-0.36, 0.76, 0.54));
    float sun = max(0.0, light);
    float spec = pow(max(0.0, dot(reflect(-dir, n), vec3(-0.36, 0.76, 0.54))), 20.0);
    bool world = inWorld();
    float day = WorldSun.w;
    float sky = .5 + .5 * dot(n, ModelViewMat[1].xyz);
    vec3 reflected = reflect(-dir,n);
    vec3 wi = transpose(mat3(ModelViewMat))*reflected;
    float footprint = length(fwidth(dir));
    float rough = material == 1 ? .085 : material == 7 ? .18 : material == 2 ? .40
                : material == 0 ? .81 : material == 4 ? .58 : .32;
    vec3 environment = vec3(0.);
    vec4 facing = vec4(0.);
    vec2 blockHit = vec2(0.);
    vec3 highlight = vec3(0.);
    if (world) {
        float lightPath = visibility(local);
        float incidence = dot(n,skyDirection());
        day = skyPower()*(.26+.74*lightPath);
        light = incidence * skyPower()*lightPath;
        sun = max(0., light);
        environment = reflectedWorld(view,reflected,ModelViewMat[1].xyz,rough,blockHit);
        highlight = celestial(reflected,ModelViewMat[1].xyz,incidence,lightPath,rough)*(1.-blockHit.y);
        spec = highlight.g;
        bool outward = dot(local,wi) >= 0.;
        facing = adjacentShell(wi,layer+(outward ? -1 : 1),outward,rough,footprint,
                               mat2x3(dFdx(local),dFdy(local)),mat2x3(dFdx(wi),dFdy(wi)),blockHit);
        if (material != 1) environment = surroundings(wi,rough,footprint,facing,environment,blockHit);
    }
    float angle = dot(local, vec3(.054, .037, -.047));
    float pulse = 0.5 + 0.5 * cos(Phase * (world ? 15. : 30.) + seed * 5.1 + angle);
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
            float image = max(0., -dot(ray,wi));
            float bowl = facing.a;
            float disk = max(0.,1.-image*image)*radius*radius/(StarRadius*StarRadius);
            float visible = (1.-bowl)*unblocked(blockHit,image*radius-StarRadius*sqrt(max(0.,1.-disk)));
            float glint = pow(image, 44.) * (.28 + .72 * direct) * visible;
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
            vec3 backing = mix(silver*(.83+.37*direct),environment,surfaceGain(rough,graze))*(1.-bowl) + facing.rgb*1.23;
            vec3 c = cool * (1.-.56*bowl-.21*bounce) + backing * polish;
            c *= 1. - .59 * collar - .16 * join - .19 * spoke * close;
            c += vec3(.44,.56,.80)*ridge*(.36+.42*sky) + highlight*(1.-.69*collar);
            // Apparent angular size of the star seen in the polished plane. The next bowl
            // screens it unless a real aperture lies between this panel and the core.
            float blur = clamp(.75*fwidth(disk),.15,1.3);
            float limb = groove(disk-.96,.16,blur);
            float fieldStop = (1.-smoothstep(.65-blur,1.13+blur,disk))*(1.-collar);
            float shine = direct * visible * (.37+.63*bounce);
            vec3 incident = panelSpectrum();
            vec3 specular = mix(incident,vec3(1.),.28)*(.75*limb);
            if (fieldStop > 0. && image > 0. && shine > .001) {
                vec3 hit = local+wi*(image*radius-StarRadius*sqrt(max(0.,1.-disk)));
                vec3 mirrorStar = starImage(normalize(hit));
                // Let the image replace part of the sky reflection. Adding
                // both at full intensity erases the mottling on near mirrors.
                c *= 1.-.76*shine*fieldStop;
                specular += mix(mirrorStar,starHue(Construction.x),.09+.47*blur)*fieldStop;
            }
            c += .08*vec3(.98,.71,1.)*glint + .93*shine*specular;
            // Light scattered just outside the reflected disc. Keep the image itself sharp.
            c += incident*shine*(1.-fieldStop)*(.30*glint+.22*ridge+.12*collar);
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
            if (Observation.x > .5) {
                // The return coating is etched into the back of the facet. Keep the reflected
                // solar disc clear and soften the fine cuts at oblique angles.
                float gate = (1.-fieldStop*shine)*(.28+.72*direct)*(1.-smoothstep(.055,.17,aa));
                float flow = Fabrication < 0. ? 0. : relayFront(ray,edge);
                float notch = smoothstep(.025,.078,rib);
                float inlay = groove(edge-.62,.014,aa)*notch;
                float channels = groove(rib,.018,max(.002,fwidth(rib)))*smoothstep(.29,.47,edge);
                float ridgeLight = .47*returnRay + .29*ridge + .23*band + .55*inlay;
                vec3 tint = mix(incident,vec3(1.,.89,.73),.33);
                c *= 1.-gate*(.24*inlay + .14*channels + .13*band);
                c += gate*(tint*(.24+flow)*ridgeLight + mix(tint,vec3(.62,.84,1.),edge)
                     * (.19+.62*flow)*channels + incident*.13*flow*(1.-collar));
            }
            return c / (1. + .22 * c);
        }

        float core = clamp((StarRadius * 3.4) / radius, 0., 1.);
        float glint = pow(max(0., dot(reflect(mat3(ModelViewMat) * ray, n), dir)), 18.);
        vec3 mirror = tile(Tile1, uv * 3.0);
        float sweep = pow(max(0.0, cos(angle + Phase * 8.0)), 10.0);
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
            // Light travelling radially inside the guide can be trapped at the cut edge.
            float radius = length(local);
            float through = apertureLight(local/radius, radius);
            float gap = (.055+.87*through) * (.78+.22*sky);
            float internal = guideReflection(dot(n,mat3(ModelViewMat)*(local/radius)));
            vec3 incident = panelSpectrum();
            vec3 spill = mix(incident,vec3(1.),.37) * gap*(.74+.52*internal);
            alloy += (environment*surfaceGain(rough,graze) + highlight)*(.91-.48*lock);
            if (material == 7) {
                float fresnel = graze*graze;
                return alloy + spill * (.18+.68*uv.y+.38*ridge) * (1.-.63*lock)
                     + vec3(.35,.44,.61) * (.13*sky + .3*sun + .2*fresnel)
                     + vec3(.39,.48,.62) * ridge * (.35+.55*sun) - alloy * .4*lock;
            }
            float cut = groove(uv.y-.64,.09,vAA);
            vec3 rail = vec3(.34,.21,.56) * (.12+.42*cut) * (.42+.58*lock);
            return alloy * (.46+.28*lock+.33*lip) + rail + vec3(.48,.55,.72) * lock*ridge
                 + spill * (.53+.63*uv.y+.32*cut) * (1.-.66*lock);
        }
        if (material == 7) return trim * (.57 + sun * .62) + vec3(.065,.068,.12) * (lip + spec + graze);
        return trim * (.41 + light * .16 + .09 * key) + vec3(.24,.012,.036) * key * lip;
    }
    if (material == 4) {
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
            beam += (environment*surfaceGain(rough,graze)+highlight*.54)*(.92-.51*fibre);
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
        if (world) {
            float gate = groove(r-.564,.023,aa);
            // Counter-rotating arcs leave the existing red locator visible.
            vec2 spin = vec2(cos(Phase*17.+seed*6.),sin(Phase*17.+seed*6.));
            float sensor = groove(r-.66,.034,aa) * smoothstep(.32,.60,abs(dot(uv,spin)));
            float stroke = groove(r-.59,.017,aa)*smoothstep(.31,.57,abs(dot(uv,vec2(spin.x,-spin.y))));
            float hit = transfer(.49+.081*(3.-float(layer)),.093);
            hub += (environment*surfaceGain(rough,graze)+highlight)*smoothstep(.18,.49,r);
            return hub*(material == 8 ? .56 : .76) + lamp*1.06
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
        float exposure = .32 + day*(.15+.25*sky) + .52*sun + .12*seed;
        metal = armor * vec3(.89,.91,1.09)*exposure;
        metal += vec3(.064,.069,.13) * (.39*sky + 1.2*glancing + .30*shellRim);
        metal *= 1.-.45*slot - .26*latch - .24*socket;
        float polish = (.92+.08*seed)*(1.-.72*slot-.53*socket-.28*latch);
        float reflection = surfaceGain(rough,graze);
        metal += (environment*reflection + highlight*.12 + skyTint(ModelViewMat[1].xyz)*(.065*sun))*polish;
        metal += vec3(.36,.46,.63) * ((.22+.52*sun+.26*sky)*rim + .19*seamLight
               + (.27*ribs+.18*lip)*close);
        // Slots and an interrupted perimeter guide let a pulse pass across the plate and die out.
        float crest = wavefront();
        float guide = groove(edge-.783,.012,aa);
        float interrupt = smoothstep(.058,.105,p.y)*smoothstep(.08,.155,p.x);
        float trail = groove(edge-.783,.057,aa)*.24;
        float socketLine = groove(p.x-.202,.012,xAA) * groove(p.y-.347,.053,yAA);
        float width = groove(p.x-.482,.012,xAA)*groove(p.y,.229,yAA);
        float trace = groove(p.y-.223,.012,yAA) * groove(p.x-.386,.099,xAA);
        float endCap = groove(p.y-.222,.025,yAA)*groove(p.x-.287,.026,xAA);
        vec3 tint = panelSpectrum();
        vec3 lights = mix(mix(vec3(.29,.53,1.),tint,.38),vec3(.75,.84,1.26),crest);
        // The bevel returns light from the slit behind it. Cut-outs and latches stay dark.
        float lipLight = smoothstep(.73,.99,edge)*(.36+.64*graze);
        float beam = exp(-15.*abs(edge-.783))*interrupt;
        metal += lights*(guide+trail)*interrupt*(.27+.98*crest);
        metal += (tint*lipLight*(.19+.21*crest) + lights*beam*(.085+.25*crest))*polish;
        metal += vec3(1.,.16,.24)*(.32+.52*crest)*socketLine;
        metal += vec3(.49,.57,.97)*close*(.13+.7*crest)*(.55*width+.56*trace+.89*endCap);
        // Reuse filtered panel features. The three production paths stay identifiable in daylight.
        metal += vec3(1.,.54,.09)*WorldLoad.x*(.66*rim + .31*lipLight + .23*beam)*(.63+.63*crest);
        metal += vec3(.48,.29,1.)*WorldLoad.y*((guide+.93*trail)*interrupt + .24*beam
                  + close*(width+trace+endCap))*(.56+.63*pulse);
        metal += vec3(1.,.19,.42)*WorldLoad.z*(.61*slot + .37*beam + .84*socketLine + .17*lipLight);
        if (WorldLoad.w > 0.) {
            float remaining = .36*(1.-dot(normalize(local).xz,StationAxis)) + .052*float(layer);
            metal += vec3(.08,.88,1.)*outbound(remaining)*(.82*seamLight + .48*beam + .31*lipLight + .65*rim);
        }
        if (Observation.x > .5 && Fabrication >= 0.) {
            float flow = relayFront(normalize(local),1.-edge);
            vec3 lightBand = Observation.x > 1.5 ? vec3(.31,.95,1.) : mix(tint,vec3(1.,.78,.54),.42);
            metal += lightBand * flow * ((.92*guide + .66*trail)*interrupt + .085*beam
                 + close*(.72*width+.86*trace+endCap+.52*socketLine));
        }
        float openAmount = shutterOpening(arrival(layer,seed));
        vec2 wet = layer == 0 ? RainCycle.xy : layer == 1 ? RainInner.xy : RainInner.zw;
        if (wet.y > 0.) {
            // Irradiated armour sheds water faster. Preserve dry slots, windows and hot vents.
            float cool = smoothstep(39.,104.,length(local)+15.*wet.y);
            float exposed = cool*rainPath(local)*(1.-.82*slot-.87*socket);
            vec2 paint = uv*(length(local)*.103)+vec2(seed,1.-seed)*17.;
            metal = rainFinish(metal,paint,dot(n,ModelViewMat[1].xyz),graze,exposed,environment,wet);
        }
        metal = shutter(metal, uv, vec2(xAA,yAA), max(xAA,yAA), openAmount, sun);
    }
    // Two independently inset windows, in plate coordinates, with subpixel coverage at distance.
    vec2 q = vec2(p.x, abs(p.y - .344));
    float w = max(.002, .58 * fwidth(uv.y));
    float d = max(q.x - .17, q.y - .026);
    float frame = 1.0 - smoothstep(.043 - w, .052 + w, d);
    float aperture = (1.0 - smoothstep(-w, w, d)) * min(1., .055 / w);
    float led = .84 + .16 * cos(uv.x * 111.) * (world ? 1. - smoothstep(.009,.045,fwidth(uv.x)) : 1.);
    // GT operation readback only accents the narrow bezels. Keep the real lamps and hull intact.
    if (Observation.x > 1.5) metal += vec3(.13,.48,.62) * groove(d-.035,.012,w) * (.64+.36*pulse);
    vec3 lamp = tile(Tile5, vec2(uv.x * 2.5 + .5, q.y * 10.0 + .42));
    float glow = exp(-max(d,0.) * 15.);
    if (world) {
        // Distance to the actual rectangular window, including rounded falloff past its ends.
        vec2 outside = max(q-vec2(.17,.026),vec2(0.));
        float scatter = 1./(1.+dot(outside,outside)*104.);
        float bezel = groove(d-.046,.008,w);
        metal += vec3(1.,.074,.096)*(.59+.41*pulse)
                * (.19*scatter*(1.-aperture)+.54*bezel+.13*glow);
        // A hot filament in the centre leaves the darker ruby glass readable at the edges.
        metal += vec3(.81,.26,.115)*groove(q.y,.009,w)*aperture*led;
    }
    return metal * (1.0 - .57 * frame) + vec3(.27,.006,.039) * glow * (.55 + .45 * pulse)
         + (vec3(.83,.046,.092) + lamp * vec3(.47,.36,.33)) * led * aperture * (.84 + .16 * pulse)
         * (world ? 1.48 : 1.);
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

// Clock multipliers are integers so the 2400-tick world clock wraps without a cut.
// Only advection depends on Phase. The arrival map lives on the unperturbed sphere.
vec3 tuningLight() {
    return stellarTuning(Construction.w);
}

vec3 starHue(float stage) {
    return stellarHue(stage,Construction.w);
}

float longitude(vec3 p) {
    return dot(p.xz,p.xz) < 1.e-10 ? 0. : atan(p.z,p.x);
}

float stellarArrival(vec3 p) {
    float y = p.y, a = longitude(p), r = length(p.xz);
    float ripple = .18*(field(p*4.3)-.5)+.095*(field(p*14.)-.5)+.057*(field(p*37.)-.5);
    float drift = .04*sin(3.*a+6.*y)*r;
    if (Construction.x == 1.) return abs(y+.12*sin(2.*a)*r)+drift+ripple;
    if (Construction.x == 2.) return .48+.34*cos(3.*a+10.*y+.63*sin(4.*a)*r)*r+.21*y+ripple;
    if (Construction.x == 3.) return 1.-abs(y+.105*r*sin(2.*a+3.*y))+drift+ripple;
    if (Construction.x == 4.) return 1.62*abs(abs(y+.055*r*sin(4.*a))-.34)+.13*cos(2.*a)*r+ripple;
    vec2 d = abs(vec2(y-.61*p.x,y+.61*p.x));
    return 1.5*min(d.x,d.y+.11)+.08*sin(3.*a)*r+ripple;
}

float stellarLag(vec3 p) {
    if (Forming <= .11 || Construction.y == Construction.x) return -1.;
    return 1.22*smoothstep(.11,1.,Forming)-.11-clamp(stellarArrival(p),.015,.985);
}

// Gas follows differential rotation. Each octave fades before its wavelength is subpixel.
// Use the same flow and optical bands for the lower-frequency return image in a mirror.
vec3 surfaceFlow(vec3 p, float mu, float stage, float footprint, bool mirror) {
    float t = Phase*(stage == 6. && Construction.w == 3. ? 4. : 2.);
    float y = p.y, r = length(p.xz);
    float a = longitude(p)+Phase+.24*sin(4.*y+t)+(.17+.36*y*y)*sin(t+stage*.44);
    vec3 q = vec3(r*cos(a),y,r*sin(a));
    vec3 wind = vec3(sin(t),cos(t),sin(Phase*3.));
    float plume = field(3.4*q+.72*wind);
    float spiral = sin((6.+stage)*a+12.*plume+16.*y+3.*t);
    float shear = stage == 1. ? 0. : stage == 2. ? .34 : stage == 3. ? .61 : stage == 4. ? .32 : stage == 5. ? .8 : .6;
    float lane = sin((stage<4.?17.:27.)*y+3.3*plume+sin(a*2.+t)*2.);
    q.xz *= 1.+.042*spiral*shear;
    q.y += .025*lane*shear*r;
    vec3 flow = q+.18*vec3(plume,field(6.*q+wind*.28),field(9.*q-wind*.15));
    float mid = field(flow*(stage<2.?7.:11.)+wind*.43);
    float detail = mirror ? 0. : 1.-smoothstep(.5,2.,footprint*(83.+stage*5.));
    float frequency = 20.+3.*stage;
    float grain = field(flow*frequency+mid*.9+wind);
    float fine = detail > .001 ? mix(grain,field(flow*(83.+stage*5.)+grain*1.43-wind),detail) : grain;
    float lace = 1.-smoothstep(.019,.18,abs(.66*grain+.34*fine-.5));
    if (Observation.x > .5 && !mirror) {
        // Integrate unresolved filaments toward their mean coverage, not a white line.
        float distant = smoothstep(.48,1.85,footprint*frequency);
        grain = mix(grain,.34+.32*mid,distant);
        fine = mix(fine,grain,distant);
        lace = mix(lace,.34,distant);
    }
    float hot = .38*mid+.28*plume+.19*fine+.22*lace+.19*grain+.13*mu-.17;
    vec3 dark = vec3(.065,.001,.006), hue = vec3(.91,.042,.005), ice = vec3(1.,.69,.265);
    if (stage == 1.) hot += .18*(field(flow*6.4+wind*.13)-.78)-.035;
    if (stage == 2.) { dark=vec3(.13,.016,.002); hue=vec3(1.,.26,.016); ice=vec3(1.,.95,.60); hot+=.069*lane; }
    if (stage == 3.) { dark=vec3(.077,.003,.059); hue=vec3(.94,.026,.34); ice=vec3(1.,.865,.77); hot+=.091*spiral; }
    if (stage == 4.) { dark=vec3(.002,.013,.115); hue=vec3(.044,.32,1.); ice=vec3(.65,1.,1.); hot+=.077*lane; }
    if (stage == 5.) { dark=vec3(.026,.003,.124); hue=vec3(.29,.12,.98); ice=vec3(.995,.718,.98); hot+=.15*lane; }
    if (stage == 6.) { dark=vec3(.012,.003,.039); hue=vec3(.35,.038,.72); ice=vec3(.89,.95,1.); hot+=.13*spiral; }
    vec3 c = mix(dark,hue,smoothstep(.215,.60,hot));
    c = mix(c,ice,smoothstep(.508,.80,hot));
    c *= .43+.53*mu+.36*fine;
    c += .115*ice*lace;
    if (stage == 2.) {
        float tide = cos(19.*y+sin(4.*a+t)*.68+plume*.56);
        c *= .72+.26*tide;
        c += vec3(.95,.50,.046)*pow(max(0.,tide),7.);
    }
    if (stage == 3.) {
        float arm = cos(3.*a+10.*y+1.4*plume-t*2.);
        c *= .67+.33*arm;
        c += vec3(.69,.07,.24)*pow(max(0.,arm),5.)+.37*ice*pow(max(0.,spiral),9.);
    }
    if (stage >= 4.) c += vec3(.2,.52,.75)*pow(max(0.,cos(y*51.+.5*sin(4.*a+t)+Phase)),18.)*.21;
    if (stage == 5.) c += vec3(1.,.48,.10)*exp(-1800.*pow(abs(abs(y+.04*sin(4.*a+t))-.34),2.));
    if (stage == 6.) {
        vec3 tint = tuningLight();
        float braid = sin(a*3.+8.*y+t*2.+plume);
        float width = Construction.w == 1. ? .89 : 1.;
        float knot = exp(-38.*pow(abs(y-.56*width*braid),2.));
        float diag = exp(-150.*pow(abs(y+.59*width*cos(a-Phase)),2.))
                   + exp(-150.*pow(abs(y-.59*width*cos(a+Phase)),2.));
        c = mix(c*.72,tint*(.54+.64*grain),.42*knot)+tint*(.32+.56*lace)*diag;
        c += tint*.78*pow(max(0.,cos(a*3.-y*9.-3.*t)),12.)*smoothstep(.37,.83,abs(y));
        c *= .89/(1.+.31*c);
    }
    // Dark lanes separate the hot granules. The thin, hot limb is outside the convection field.
    if (!mirror) {
        float laneHeat = smoothstep(.26,.79,hot);
        c *= .62+.55*laneHeat;
        c += ice*(.51*laneHeat*lace*lace);
    }
    c += mix(hue,ice,.67)*pow(1.-mu,2.24)*1.29;
    if (PulsePalette.y > .5) {
        // Pearl plasma crossed by two auroral streams. Keep the star's original granulation,
        // stage-specific flow, and all the same reflection and angular footprint sampling.
        float ridge = abs(abs(y + .075*sin(3.*a+t) + .062*(plume-.5))-.42);
        float filament = exp(-ridge*ridge*320.);
        vec3 ocean = mix(vec3(.006,.016,.065),vec3(.014,.67,.69),smoothstep(.24,.65,hot));
        ocean = mix(ocean,vec3(.75,1.,.98),smoothstep(.54,.87,hot));
        ocean *= .48+.35*mu+.44*fine;
        ocean += vec3(1.32,.59,.13)*filament*(.45+.7*lace);
        ocean += vec3(.53,.97,1.24)*pow(1.-mu,2.24);
        c = mix(c,ocean,.85);
    }
    return max(c,vec3(0.));
}

vec3 stellarImage(vec3 point, float mu, float footprint, bool mirror) {
    float lag = stellarLag(point);
    float w = smoothstep(-.095,.095,lag);
    vec3 c = vec3(0.);
    if (w < 1.) c = surfaceFlow(point,mu,Construction.x,footprint,mirror);
    if (w > 0.) {
        vec3 next = surfaceFlow(point,mu,Construction.y,footprint,mirror);
        c = mix(c,next,w);
        if (w < 1. && Fabrication > 0.) {
            float ridge = exp(-750.*lag*lag)*(.09+.38*field(point*29.+sin(Phase*2.)));
            c += ridge*sqrt(max(next,vec3(.02)));
        }
    }
    // The design shader wrote linear RGB through an sRGB framebuffer. Forge's colour
    // target is already display encoded. Keep some headroom for the local bloom pass.
    return sqrt(c)*.96 + c*.075;
}

vec3 starImage(vec3 p) {
    return stellarImage(p,.74,.036,true);
}

// Sample the actual sphere, so convection never stretches at the poles or wraps at a UV seam.
vec3 photosphere() {
    vec3 p = normalize(local);
    float mu = clamp(dot(mat3(ModelViewMat) * p, normalize(-view)), 0., 1.);
    if (Construction.x > 0.) {
        vec3 color = stellarImage(p,mu,length(fwidth(p)),false);
        if (Observation.y == float(layer+1)) color = mix(color,vec3(.92,.96,1.),1.-smoothstep(.23,.59,mu));
        return color;
    }
    // Standalone loading renderer, before a world snapshot is available.
    float theta = Phase * 2. + p.y * p.y * .46;
    p.xz = mat2(cos(theta), sin(theta), -sin(theta), cos(theta)) * p.xz;
    vec3 flow = vec3(cos(Phase * 5.), sin(Phase * 7.), cos(Phase * 3.));
    vec3 q = p * 5.6;
    float broad = field(q + flow);
    float roll = field(q.yzx * 2.1 - flow.zxy + (broad - .5) * 2.5);
    float grain = field(q.zxy * 4.4 + flow.yzx + roll * 1.9);
    float heat = .49 * broad + .36 * roll + .15 * grain;
    // Fade fine convection before its cells get smaller than a screen pixel.
    float footprint = length(fwidth(q));
    float nearWeight = 1. - smoothstep(.28, 1.5, footprint * 9.);
    float eddy = nearWeight == 0. ? .5 : field(q * 9. + flow.yzx * 2. + vec3(roll, grain, broad) * 3.);
    heat += nearWeight * (eddy - .5) * .112;
    float arc = abs(roll - .52 + (grain - .5) * .22);
    float line = 1. - smoothstep(.018, .068 + .32 * fwidth(arc), arc);
    float filament = 1. - smoothstep(.015,.068,abs(eddy + .27 * grain - .61));

    // Resolve convection into broader violet pools as the real star shrinks. This depends
    // only on pixel footprint, not on GT state; no fullscreen blur or extra texture taps.
    float distant = Observation.x > .5 ? smoothstep(.13, .81, footprint) : 0.;
    heat = mix(heat, .64 * broad + .18, distant);
    line *= 1. - .82 * distant;
    vec3 color = mix(vec3(.14,.016,.36), vec3(.68,.18,.97), smoothstep(.20,.54,heat));
    color = mix(color, vec3(1.,.88,1.), smoothstep(.48,.75,heat));
    color += vec3(.44,.37,.39) * line * (.42 + .58 * grain);
    color += nearWeight * vec3(.26,.16,.21) * filament * (.25 + line);
    if (Observation.x > .5) {
        color = color * vec3(.95,.87,1.12) / (1. + .34 * color);
        color += vec3(.58,.49,.86) * pow(1. - mu, 2.1);
        color += vec3(.19,.16,.21) * distant * (.42 + .58 * mu);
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
        float veil = exp(-h*2.28)*(.092+.215*wind);
        float tail = 1.-smoothstep(1.44,3.40,max(r,length(p)));
        // Only the broad veil is still visible at this height. The stream's
        // maximum contribution there is .97*exp(-1.7*3.45), below 1/255.
        vec3 hue = mix(starHue(Construction.x),starHue(Construction.y),
                       smoothstep(-.12,.12,stellarLag(direction)));
        if (PulsePalette.y > .5) hue = mix(hue,vec3(.18,1.,.91),.82);
        vec3 haze = hue*(.83*veil);
        if (Observation.x > .5 && Fabrication >= 0.) {
            // Plasma rides the rooted plumes outward. Reuse the coarse wind field, so no
            // extra noise octave is evaluated on the large close-up corona.
            float crest = transfer(.025 + .41*h + .26*wind,.146);
            float rays = smoothstep(.32,.86,wind);
            haze += mix(hue,vec3(1.),.21)*rays*(.23+.49*crest)*exp(-1.76*h);
        }
        if (h >= 1.7) return haze*tail;
        float plume = field(direction*19. + 2.3*wind + shift.yzx - h*3.);
        float root = exp(-h*24.)*(.69+.92*wind);
        float stream = exp(-h*(3.45+5.*(1.-wind))) * (.09+.88*plume*plume);
        float jet = 0.;
        // Beyond one radius of altitude the jet falls below one display step.
        if (h < 1.) {
            float filament = field(direction*43. + shift*2. + plume*2.4 - h*2.4);
            float burst = transfer(.06+.21*h,.105);
            float plumeEdge = 1.-smoothstep(.009,.115,abs(filament+.37*plume-.72));
            jet = smoothstep(.38,.84,wind*.57 + filament*.43) * exp(-h*5.6)
                * (.28+.81*burst+.87*plumeEdge);
        }
        return (mix(hue,vec3(1.),.52)*root + hue*stream + haze + mix(hue,vec3(1.),.17)*jet) * tail;
    }
    vec2 d = p / max(length(p), .001);
    float wind = field(vec3(d * 7. + h * 1.7, sin(Phase * 11.) - h * 2.5));
    float plume = field(vec3(d * 21. + wind * 3., cos(Phase * 9.) - h * 4.));
    float rays = exp(-h * (2.8 + 5. * (1. - wind))) * (.17 + .69 * plume);
    float haze = exp(-h * 1.95) * (.32 + .38 * wind);
    float flare = exp(-abs(p.y) * 25.) * .28 + exp(-abs(p.x) * 34.) * .12;
    vec3 hue = Construction.x > 0. ? panelSpectrum() : vec3(.47,.12,.89);
    return (mix(hue,vec3(1.),.36) * rays + hue * haze + mix(hue,vec3(1.),.48) * flare)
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
                         + vec3(.08,.89,1.)*outbound(.96*min(t,1.-t))*(1.18*fringe+.62*beam)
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
             + vec3(.52,.33,1.)*WorldLoad.y*(.73*rim+.92*lens)
             + vec3(.09,.93,1.)*WorldLoad.w*(1.52*lens+.87*spike+.57*rim)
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
                          + vec3(1.,.54,.11)*WorldLoad.x*(.25+.78*knots)*(vein+.42*split+.72*diffuse)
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
        float intensity = smoothstep(.0,.32,frontier);
        vec3 tone = Construction.x == 5. ? vec3(1.,.57,.21) : Construction.x == 6. ? tuningLight() : vec3(.15,.56,1.);
        hot = mix(hot,mix(tone,vec3(1.),.54)*hot.r,frontier);
        flare = mix(flare,tone*flare.r,frontier);
        return intensity*edge*bundle*body*(hot*.93+flare*.62+vec3(1.,.42,.05)*WorldLoad.x*(vein+.52*diffuse));
    }
    float light = energy*energy*energy;
    float gate = .26+.74*smoothstep(.07,.95,.5+.5*cos(phase + Phase*9.));
    float flare = exp(-13.*min(t,1.-t));
    vec3 wire = vec3(.83,.76,1.)*(vein+.6*split);
    vec3 haze = vec3(.30,.17,.93)*(.48*diffuse+.16*bundle);
    vec3 head = vec3(.75,.54,1.)*(.9*light+.84*flare)*diffuse;
    float relay = transfer(.22+.27*t,.062);
    return edge*bundle*(.46*(gate*(wire*(.54+.4*knots)+haze)+head*.8)
            + vec3(1.,.16,.48)*WorldLoad.z*(.33+.81*energy)*(vein+.52*split+.71*diffuse)
            + vec3(.43,.86,1.)*relay*(vein+.48*split+.74*diffuse));
}

// Ray from the wing toward the reflected scene. All intersections and the texture
// on the virtual star are in the same local frame as the visible photosphere.
vec3 wingReflection(vec3 ray, float blur, float footprint, float wingPixel) {
    float forward = -dot(local,ray);
    vec3 closest = (local + forward*ray) / StarRadius;
    float disk = dot(closest,closest);
    vec3 scene;
    vec2 blockHit = vec2(0.);
    if (inWorld()) {
        vec3 exterior = reflectedWorld(view,mat3(ModelViewMat)*ray,ModelViewMat[1].xyz,.18,blockHit);
        // Resolve only when both the reflected scene and the wing have useful
        // pixel area. The distant path still samples the original veil mask alone.
        // A complete fourth shell permits the detailed barrier reflection.
        float detailed = BarrierRadius > 0. ? (1.-smoothstep(.045,.095,blur))
                * (1.-smoothstep(.045,.14,wingPixel)) * (1.-smoothstep(576.,2304.,dot(view,view))) : 0.;
        vec4 hit = vec4(0.);
        if (detailed < 1.) {
            vec4 coarse = shellHit(local,ray,42.,mat3(Veil),true,.78+5.*blur);
            coarse *= unblocked(blockHit,forward+sqrt(max(0.,forward*forward+42.*42.-dot(local,local))));
            hit = (1.-detailed)*vec4(reflectedPanels(coarse,1.,skyPower()),coarse.r);
        }
        if (detailed > 0.)
            hit += detailed*adjacentShell(ray,3,true,.18,footprint,mat2x3(0.),mat2x3(0.),blockHit);
        scene = exterior*(1.-hit.a) + hit.rgb;
    } else {
        // The standalone loading scene has no world textures or weather.
        float openSky = smoothstep(-.11,.11,dot(ray,Veil[1].xyz));
        float horizon = 1.-smoothstep(.012,.14,abs(ray.y+.09));
        scene = mix(vec3(.12,.093,.235),vec3(.29,.42,.73),.5+.5*ray.y);
        scene *= (.42+.58*openSky)*(.25+.75*WorldSun.w);
        scene += vec3(.30,.39,.58)*horizon*(.12+.72*WorldSun.w)*openSky;
    }
    if (forward <= 0. || disk >= 1.+blur) return scene;

    // Near intersection only. Clamp the last antialiasing samples to the limb.
    vec3 normalOnStar = normalize(closest - ray*sqrt(max(0.,1.-disk)));
    float coverage = 1.-smoothstep(1.-blur,1.+blur,disk);
    float limb = groove(disk-.948,.041,blur);
    vec3 image = vec3(.43,.18,.75);
    if (blur < .29) image = mix(starImage(normalOnStar),image,smoothstep(.065,.29,blur));
    float clear = unblocked(blockHit,forward-StarRadius*sqrt(max(0.,1.-disk)));
    return mix(scene,image,coverage*clear) + vec3(.64,.41,.72)*limb*clear;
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
    float path = visibility(local);
    float exposure = dot(n,skyDirection());
    float sunlight = max(0.,exposure)*skyPower()*path;
    float edgeLight = 1.-clamp(dot(n,dir),0.,1.);
    float fresnel = edgeLight*edgeLight*edgeLight*edgeLight*edgeLight;
    float charge = transfer(.19+.041*seed, .076);
    float sweep = .45*pow(.5+.5*cos(seed*12.566371+Phase*10.),6.)+.75*charge;
    vec2 aa = max(vec2(.002),fwidth(uv)*.6);
    vec3 reflected = reflect(-dir,n);
    vec3 ray = normalize(transpose(mat3(ModelViewMat))*reflected);
    float blur = clamp(3.4*length(fwidth(dir))+.15*length(fwidth(local)),.022,.35);
    vec3 mirror = wingReflection(ray,blur,length(fwidth(ray)),max(aa.x,aa.y));
    vec3 spec = celestial(reflected,ModelViewMat[1].xyz,exposure,path,.16);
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
    vec3 glint = celestial(basis*reflected,basis[1],dot(basis*n,skyDirection()),1.,.21);
    float rim = 1.-smoothstep(.09,.51,incidence);
    float hot = max(0.,-n.x+.28*n.y);
    vec3 tint = mix(blue,violet,smoothstep(-.72,.64,n.y));
    vec3 c = vec3(.012,.027,.065)+tint*(.07+.22*cell+.31*rim+.91*fresnel);
    c += gold*hot*(.05+.63*rim)+vec3(.84,.94,1.)*(shine*.68+glint);
    c += (gold+.31*blue)*flash*exp(-6.*d)*1.45;
    c += pulse*(mix(blue,gold,t)*(.24+.51*cell+ring)+violet*.18*sin(39.*front));
    return vec4(c,.23+.12*WorldSun.w+.37*rim+.17*pulse);
}

// The six projector axes, their optical throats and the six regions of the
// containment shell all use Cage space. Match their phase at the focal point.
vec3 projectorAxis(float index) {
    vec3 a = index < 2. ? vec3(1,0,0) : index < 4. ? vec3(0,1,0) : vec3(0,0,1);
    return (1.-2.*mod(index,2.))*a;
}

float barrierRain(vec3 point) {
    if (RainCycle.w <= .001 || point.y < 0.) return 0.;
    return RainCycle.w*smoothstep(0.,.32,point.y/BarrierRadius)*rainPath(point);
}

float projectorPhase(vec3 axis) {
    return Phase*24.+6.2831853*dot(axis,vec3(.13,.31,.49));
}

float projectorPower(vec3 axis) {
    vec3 radial = mat3(Cage)*axis;
    float pulse = .5+.5*cos(projectorPhase(axis));
    return .54+.35*ShelterPulse*pulse+.81*barrierRain(radial*BarrierRadius);
}

vec3 projectorOptics(float power, float phase) {
    vec2 p = 2.*(uv-.5);
    float r = length(p);
    float width = max(.004,.58*fwidth(r));
    float a = atan(p.y,p.x+.0001);
    float iris = smoothstep(.39,.45,r)*(1.-smoothstep(.81,.89,r));
    float vanes = .5+.5*cos(12.*a+9.*r-phase*ShelterPulse);
    float turbine = smoothstep(.43,.55,vanes);
    float index = pow(.5+.5*cos(36.*a),5.);
    vec3 cyan = vec3(.18,1.19,1.69);
    vec3 glass = mix(vec3(.03,.052,.14),vec3(.17,.37,.61),turbine*iris);
    glass += vec3(.54,.26,1.) * (groove(r-.58,.026,width)+.21*iris*vanes);
    glass += cyan*(.51*groove(r-.85,.028,width)+groove(r-.41,.018,width)+.68*index*groove(r-.94,.041,width));
    float pupil = exp(-r*r*15.);
    return glass*(.58+.57*power) + vec3(.57,1.67,2.35)*pupil*(.65+power)+vec3(1.4)*exp(-63.*r*r);
}

vec3 stabilizer(vec3 n) {
    vec3 axis = projectorAxis(floor(seed*255.+.5));
    float power = projectorPower(axis);
    vec3 v = normalize(-view);
    vec3 core = -mat3(ModelViewMat)*normalize(local);
    float facing = max(0.,dot(n,core));
    vec3 cyan = vec3(.16,1.08,1.57);
    float phase = projectorPhase(axis);
    vec3 offset = transpose(mat3(Cage))*local;
    float axial = dot(axis,offset);
    float radius = length(offset-axial*axis);
    if (material == 26) {
        if (edge > .9) return projectorOptics(power,phase);
        float channel = 1.-smoothstep(.25,.5,abs(uv.y-.5));
        float flow = cos(6.2831853*uv.x*3.-2.*phase);
        float crest = pow(.5+.5*flow,7.)*ShelterPulse;
        vec3 band = mix(cyan,vec3(.52,.38,1.45),smoothstep(25.,29.,axial));
        return band*(.24+channel*(.61+.52*crest))*(.38+power)*(.59+edge*.51);
    }
    vec3 ray = reflect(-v,n);
    float grazing = pow(1.-clamp(dot(n,v),0.,1.),3.);
    float path = visibility(local);
    float incidence = dot(n,skyDirection());
    vec3 up = ModelViewMat[1].xyz;
    bool fin = material == 28;
    bool alloy = material == 23;
    bool wire = material == 25;
    vec3 metal = alloy ? vec3(.122,.137,.235) : fin ? vec3(.036,.042,.073)
               : wire ? vec3(.86,.39,.093) : vec3(.50,.59,.73);
    vec2 seam = min(uv,1.-uv);
    float lip = min(seam.x,seam.y);
    float width = max(.004,.61*fwidth(lip));
    float trim = groove(lip-.032,.013,width);
    float line = groove(lip-.076,.008,width);
    float slot = groove(uv.x-.5,.116,width)*groove(uv.y-.78,.045,width);
    float screw = 1.-smoothstep(.009,.024+width,length(seam-.125));
    vec3 coat = tile(Tile0,uv*.5+.25);
    float brush = sin(125.*axial+43.*radius);
    float fine = 1.-smoothstep(.018,.076,length(fwidth(local)));
    metal *= .75+.43*coat+.052*brush*fine;
    float occlusion = .66+.34*smoothstep(.0,.087,lip);
    float spindle = smoothstep(25.4,26.1,axial)*(1.-smoothstep(27.2,27.8,axial));
    occlusion *= 1.-.34*spindle*(1.-smoothstep(1.,1.56,radius));
    vec3 color = metal*(.56+.18*dot(n,up)+.43*facing+.57*max(0.,incidence)*skyPower()*path);
    float reflectedCore = pow(max(0.,dot(ray,core)),13.);
    float cobalt = pow(max(0.,dot(ray,normalize(mat3(ModelViewMat)*mat3(Cage)*vec3(.38,.76,-.53)))),13.);
    float polish = fin ? .16 : alloy ? .50 : 1.;
    vec3 gloss = vec3(.51,.21,.94)*(.19*facing+.66*reflectedCore);
    gloss += vec3(.62,.76,1.)*(.44*cobalt + .18*grazing);
    gloss += celestial(ray,up,incidence,path,.29)*.69 + reflectedWorld(view,ray,up,.34)*surfaceGain(.34,grazing);
    // Violet light returning from the surrounding lining and the narrow copper
    // highlight from the excitation pulse travelling toward the aperture.
    float horizon = dot(ray,up);
    gloss += vec3(.29,.17,.51) * (.14+.52*exp(-5.*abs(horizon+.28))+.27*grazing);
    if (wire) {
        gloss *= vec3(1.3,.74,.37);
        float excitation = .5+.5*cos(phase+3.6*(axial-24.5));
        color += vec3(.74,.30,.042)*spindle*power*(.18+.68*pow(excitation,4.));
        color += vec3(.85,.53,.19)*(.12+.29*power)*groove(seam.y-.072,.039,width);
    }
    color += gloss*polish;
    color += vec3(.16,.59,.95)*power*polish*(.08+.13*grazing+.18*trim);
    color *= occlusion;
    color += (.15*metal+.14*vec3(.38,.59,.93))*trim*polish;
    if (fin && axial > 29.3 && radius < .32) {
        float rw = max(.005,.57*fwidth(radius));
        float gauge = groove(radius-.239,.019,rw)+.5*groove(radius-.19,.013,rw);
        color += vec3(.55,.28,1.29)*power*(gauge+.43*exp(-42.*radius*radius));
    } else if (alloy) {
        float grate = groove(uv.y-.42,.18,width)*groove(uv.x-.50,.22,width);
        float ribs = smoothstep(.39,.59,.5+.5*cos(82.*uv.y+2.*uv.x));
        color *= 1.-.42*line-.37*grate*ribs*fine;
        color += .37*screw*vec3(.57,.64,.74)*fine;
        color += vec3(1.03,.53,.16)*power*slot*.58;
    }
    return wingFinish(color);
}

vec4 barrier() {
    if (material == 22) {
        float rain = barrierRain(local);
        if (rain < .001 || seed > rain) return vec4(0.);
        // edge is the fractional age of the packet. At ignition the droplets
        // briefly scatter warm light; the expanding, rising vapour cools to lilac.
        float age = edge;
        vec2 p = uv;
        p.x += .14*sin(5.*p.y+13.*seed+6.*age)*age;
        float d = length(p);
        float fade = (1.-smoothstep(.63,1.,d))*(1.-age);
        float cloud = wetNoise(p*3.+vec2(seed*36.,-age*2.));
        float density = fade*smoothstep(.0,.19,age)*smoothstep(.09,.88,cloud)*exp(-d*d*1.55);
        float flash = fade*exp(-age*15.)*exp(-d*d*16.);
        vec3 mist = mix(vec3(1.36,.79,.50),vec3(.53,.73,1.1),smoothstep(.0,.48,age));
        vec3 glow = vec3(2.4,1.74,.81)*flash + mist*density*.75;
        return vec4(glow,.41*density)*rain;
    }
    if (material == 27) {
        vec3 axis = projectorAxis(floor(seed*255.+.5));
        float peak = .5+.5*cos(9.*uv.y+projectorPhase(axis)*3.);
        vec3 tint = mix(vec3(.58,.35,1.63),vec3(.27,1.27,1.83),uv.x);
        return vec4(tint*projectorPower(axis)*(.68+.89*peak),.06);
    }
    vec3 normal = normalize(local);
    vec3 q = transpose(mat3(Cage))*normal;
    vec3 a = abs(q);
    vec3 axis = a.x > max(a.y,a.z) ? vec3(sign(q.x),0,0)
              : a.y > a.z ? vec3(0,sign(q.y),0) : vec3(0,0,sign(q.z));
    float radius = length(q-axis)*BarrierRadius;
    float width = max(.018,.61*fwidth(radius));
    float power = projectorPower(axis);
    float falloff = 1.-smoothstep(2.3,9.,radius);
    float focus = groove(radius-1.13,.06,width)+.58*groove(radius-1.49,.033,width);
    float pulse = pow(.5+.5*cos(1.93*radius-projectorPhase(axis)),6.);
    vec3 grid = q*10.;
    vec3 mask = q*q;
    mask *= mask;
    mask /= dot(mask,vec3(1.));
    float cell = dot(mask,vec3(shelterCells(grid.zy),shelterCells(grid.xz),shelterCells(grid.xy)));
    float angle = abs(dot(mat3(ModelViewMat)*normal,normalize(view)));
    float rim = pow(1.-clamp(angle,0.,1.),3.);
    vec3 tint = mix(vec3(.09,.70,1.13),vec3(.13,.89,1.25),falloff);
    if (Construction.x >= 5.) tint = mix(tint,Construction.x == 5. ? vec3(1.,.57,.31) : tuningLight(),.56);
    float light = .019+.21*rim+cell*(.12+.24*rim);
    light += falloff*power*(.045+.18*cell+.16*pulse*ShelterPulse)+power*(focus+.42*exp(-radius*radius));
    float rain = barrierRain(normal*BarrierRadius);
    vec3 image = tint*light;
    if (RainCycle.w > .001) {
        vec2 p = normal.xz*BarrierRadius;
        vec3 drops = rainWave(p*.74,.74*length(fwidth(p)));
        image += rain*(vec3(.18,.68,1.03)*(.072+.35*cell)+vec3(1.23,.79,.52)*drops.z);
    }
    return vec4(image,.015+.09*rim+.045*cell+.026*rain);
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

// The three spokes meet at the actual 03 / 07 / 11 anchors above the rail. A different
// diffraction silhouette identifies each source, even when the display cannot separate hues.
vec3 pulseProjection() {
    int sector = int(seed*255.+.5);
    float code = PulseChart[sector];
    vec3 ink = code < .5 ? vec3(1.42,.64,.09) : code < 1.5 ? vec3(.85,.27,1.49) : vec3(.12,.64,1.53);
    if (material == 30) {
        float aa = max(.018,.56*fwidth(uv.y));
        float graduation = 1.-smoothstep(.002,.010,abs(fract(uv.x*4.+.5)-.5));
        float wire = groove(uv.y,.19+.52*graduation,aa);
        float taper = smoothstep(.005,.091,min(uv.x,1.-uv.x));
        return edge*ink*taper*(wire*(.49+.23*PulseChart.w)+.10*exp(-3.*abs(uv.y)));
    }
    float r = length(uv);
    float aa = max(.008,.62*fwidth(r));
    vec2 p = abs(uv);
    float rays = min(p.x,p.y);
    float diagonal = .7071*abs(p.x-p.y);
    if (code > 1.5) rays = min(rays,diagonal);
    else if (code > .5) rays = diagonal;
    float star = groove(rays,.022+.061*exp(-5.*r),aa)*(1.-smoothstep(.15,1.,r));
    float disc = 1.-smoothstep(.11-aa,.16+aa,r);
    float ring = groove(r-.54,.023+.014*PulseChart.w,aa);
    float glow = exp(-8.7*r*r)*(1.-.45*PulseChart.w);
    return edge*(vec3(1.25)*disc + ink*(star+.65*ring+.87*glow));
}

void main() {
    vec3 relative = transpose(mat3(ModelViewMat)) * view;
    float distanceToEye = Fade.z > .5 ? max(length(relative.xz), abs(relative.y)) : length(view);
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, distanceToEye) * Mist.a : 0.;
    if (material == 29 || material == 30) {
        fragColor = vec4(pulseProjection()*(1.-fog),0.);
        return;
    }
    if (layer == 10) {
        fragColor = barrier()*(1.-fog);
        return;
    }
    if (layer == 9) {
        fragColor = (material >= 19 ? shelterArc() : shelterField()) * (1.-fog);
        return;
    }
    if (material == 28) {
        float lane = floor(seed*255.+.5);
        float pitch = Construction.w == 3. ? 49. : 28.;
        float wave = .5+.5*cos(uv.x*25.132741 + Phase*pitch + lane*2.);
        vec3 dye = lane < 3. ? vec3(1.,.63,.31) : tuningLight();
        float alpha = lane < 3. && Construction.x == 6. ? .51 : 1.;
        float width = max(.026,.5*fwidth(uv.y));
        float shape = .42*exp(-6.*uv.y*uv.y)+.64*groove(uv.y,lane == 0. || lane >= 3. ? .32 : .19,width);
        fragColor = vec4(dye*shape*frontier*alpha*(.66+.34*wave)*(1.-fog),0.);
        return;
    }
    if ((material >= 9 && material <= 12) || material == 16) {
        fragColor = vec4(flux() * (1. - fog), 0.);
        return;
    }
    if (material == 6) {
        fragColor = vec4(corona() * (1. - fog), 0.);
        return;
    }
    vec3 n = normalize(cross(dFdx(view), dFdy(view)));
    vec3 color = layer == 11 ? stabilizer(n)
               : layer == 8 ? collector(n, normalize(-view))
               : material == 5 ? photosphere() : shell(n, normalize(-view));
    if (PulsePalette.x > .5 && layer < 4 && (material == 7 || material == 2)) {
        vec3 opal = mix(vec3(.16,.85,.95),vec3(.79,.35,1.),.5+.5*normalize(local).y);
        color = color*.68 + opal*(.29+.62*strip(uv.y-.24,.15,.12));
    }
    if (frontier >= 0.) {
        // Mechanical lock runs along the bevel before power reaches the panel bus.
        float lane = material == 2 || material == 7 ? uv.x : clamp(edge,0.,1.);
        float ramp = smoothstep(.73,1.,frontier);
        float power = smoothstep(.0,.18,1.18*ramp-.95*lane);
        float cold = dot(color,vec3(.21,.65,.14));
        color = mix(vec3(.049,.074,.112)+vec3(.31,.40,.51)*cold,color,power);
        if (Fabrication > 0.) {
            float contact = 1.-smoothstep(.015,.082,abs(frontier-.63-.068*lane));
            float wave = 1.-smoothstep(.015,.10,abs(lane-ramp));
            float joint = material == 2 || material == 7 ? 1. : smoothstep(.86,.99,edge);
            color += vec3(1.,.53,.19)*joint*contact + vec3(.19,.77,1.2)*wave*(4.*ramp*(1.-ramp));
        }
    }
    // Grade IV prepares only the open struts. A continuous boundary remains strictly
    // gated by the committed grade. The original hot arcs keep their contact envelope.
    if (layer == 4 && Construction.x == 3. && Construction.y == 4. && Fabrication >= 0.) {
        float charge = smoothstep(.57,.99,Construction.z);
        float trace = 1.-smoothstep(.0,.15,abs(uv.x+seed*.3-1.3*charge));
        color += vec3(.69,.29,.08)*charge*(.26+trace*.87);
    }
    if (Observation.x > .5 && dot(PageLightA + PageLightB,vec4(1.)) > 0.) color += routeLight();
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
    if (Observation.x > .5 && layer >= 0 && layer <= 5 && Observation.y == -float(layer + 1)) {
        // The list locates the real material under normal depth testing. No contact pulse
        // and no synthetic cutaway when another shell lies in front of the chosen object.
        float band = layer == 5 ? 1. - abs(dot(n, normalize(-view)))
                   : layer == 4 ? .86 : material == 7 ? 1. : smoothstep(.70,.97,edge);
        fragColor.rgb = mix(fragColor.rgb, vec3(.74,.68,1.), .055 + .25 * band);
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
