// Both programs use eye-space normals. WorldSun.xyz remains a unit vector at night.
// SkyAxis.xyz is the U axis of Minecraft's sun quad, w is moonlight after weather and phase.
uniform vec4 WorldSun, SkyAxis;
uniform float MoonPhase;
uniform sampler2D CelestialMap, PanelMap;
// Current rainfall, stored surface water, world seconds modulo 120, rain above the cage.
uniform vec4 RainCycle;

// The photosphere, the guide and the surfaces they illuminate share the same spectrum and clock.
vec3 stellarTuning(float profile) {
    return profile == 1. ? vec3(1.,.59,.12)
         : profile == 2. ? vec3(.13,.92,1.)
         : profile == 3. ? vec3(.90,.39,1.) : vec3(.82,.68,1.);
}

vec3 stellarHue(float stage, float profile) {
    return stage == 1. ? vec3(1.,.14,.027) : stage == 2. ? vec3(1.,.52,.11)
         : stage == 3. ? vec3(1.,.15,.49) : stage == 4. ? vec3(.09,.54,1.)
         : stage == 5. ? vec3(.56,.24,1.) : mix(vec3(.37,.10,.93),stellarTuning(profile),.63);
}

float conduitPower(float angle, float sweep) {
    float wave = 8.*angle - 2.*sweep;
    float head = .5+.5*cos(wave);
    float tail = .5+.5*cos(wave+.83);
    return .78*pow(max(head,0.),15.)+.39*tail*tail*tail;
}

// In the controller frame the guide ducks under the socket, then rejoins the equator.
const float guideRadius = 145.48;
float guideHeight(float angle) {
    return -11.*(1.-smoothstep(radians(5.),radians(17.5),abs(angle)));
}

vec3 guideLight(float crest) {
    return mix(vec3(.105,.51,1.),vec3(.34,.90,1.),crest)*(.40+.17*crest);
}

vec3 relayLight(float pulse) {
    return mix(vec3(.56,.22,1.),vec3(.18,.86,1.),pulse);
}

bool inWorld() { return dot(WorldSun.xyz, WorldSun.xyz) > .5; }
vec3 skyDirection() { return SkyAxis.w > 0. ? -WorldSun.xyz : WorldSun.xyz; }
float skyPower() { return WorldSun.w + .38*SkyAxis.w; }

vec3 skyTint(vec3 up) {
    float height = dot(WorldSun.xyz,up);
    return SkyAxis.w > 0. ? vec3(.49,.72,1.)
        : mix(vec3(1.,.51,.22),vec3(1.,.945,.83),smoothstep(.04,.65,height));
}

// Use the game's own celestial quad sizes and 4x2 moon atlas. Only a polished
// reflection near the disc needs a texture lookup. The broad lobe survives minification.
vec3 celestial(vec3 ray, vec3 up, float incidence, float visibility, float rough) {
    float energy = skyPower()*visibility*smoothstep(0.,.115,incidence);
    if (energy <= .0001) return vec3(0.);
    float alignment = clamp(dot(ray,skyDirection()),0.,1.);
    float d = 1.-alignment;
    float width = .002 + .074*rough*rough;
    float halo = exp(-d/width)*(.59-.44*rough) + .125*exp(-d/(.039+width));
    vec3 highlight = vec3(halo);
    if (alignment > .91 && dot(SkyAxis.xyz,SkyAxis.xyz) > .5) {
        bool moon = SkyAxis.w > 0.;
        vec2 pos = vec2(dot(ray,SkyAxis.xyz),dot(ray,cross(SkyAxis.xyz,WorldSun.xyz)))/alignment;
        vec2 disc = .5 + pos * (moon ? vec2(-2.5,2.5) : vec2(1./.6));
        if (all(lessThan(abs(disc-.5),vec2(.5)))) {
            vec2 cell = vec2(mod(MoonPhase,4.),floor(MoonPhase*.25));
            vec2 coord = moon ? (cell + disc) * vec2(.25,.5) : disc;
            vec4 light = textureLod(CelestialMap,coord,0.);
            highlight += light.rgb*light.a*(1.-rough)*(moon ? 3.1 : 1.9);
        }
    }
    return highlight * skyTint(up) * energy;
}

vec3 reflectedSky(vec3 ray, vec3 up, float rough) {
    float h = dot(ray,up);
    float horizon = 1.-smoothstep(.008,.13+.28*rough,abs(h+.035));
    float dusk = 1.-smoothstep(.02,.54,abs(dot(WorldSun.xyz,up)));
    float towardSun = max(0.,dot(ray,WorldSun.xyz));
    vec3 sky = mix(vec3(.037,.043,.096),vec3(.29,.52,.94),smoothstep(-.13,.49,h));
    sky += mix(vec3(.59,.74,1.),vec3(1.3,.49,.18),dusk*towardSun)*horizon;
    return sky*(.115+.885*WorldSun.w) + vec3(.075,.13,.25)*SkyAxis.w*(.44+horizon+.31*h);
}

// Rough coatings return a dim, broad lobe even at grazing angles. Optical surfaces
// keep fine colour detail. Never feed emission or a terminal overlay into this map.
float surfaceGain(float rough, float grazing) {
    float polish = 1. - clamp(rough, 0., 1.);
    float base = .027 + .90 * polish * polish * polish;
    return base + (.04+.38*polish)*(1.-base)*pow(clamp(grazing,0.,1.),5.);
}

uniform sampler2D LocalBlocks;
uniform mat4 ProbeBasis;
uniform vec4 ProbeSky;

vec4 volumeCell(int index) {
    return texelFetch(LocalBlocks, ivec2(index & 511, index >> 9), 0);
}

// Distance and coverage of a local block, in the same units as the analytic hull intersections.
// A panel behind the block may only contribute through the uncovered portion of the ray.
float unblocked(vec2 blockHit, float distanceOnRay) {
    return distanceOnRay > blockHit.x ? 1.-blockHit.y : 1.;
}

vec3 reflectedWorld(vec3 eyePoint, vec3 eyeRay, vec3 eyeUp, float rough, out vec2 blockHit) {
    blockHit = vec2(0.);
    vec3 sky = reflectedSky(eyeRay,eyeUp,rough);
    if (ProbeSky.w < .5) return sky;
    sky = mix(sky,ProbeSky.rgb,.52*smoothstep(-.19,.35,dot(eyeRay,eyeUp)));
    if (ProbeSky.w < 1.5) return sky;
    vec3 ray = mat3(ProbeBasis)*eyeRay;
    vec3 origin = (ProbeBasis*vec4(eyePoint,1.)).xyz;
    float range = max(max(abs(origin.x-32.),abs(origin.y-32.)),abs(origin.z-32.));
    if (range >= 32.) return sky;
    // Traverse 4-block empty bricks in a single step. Once occupied, mirror finishes
    // trace individual blocks, while rough lobes integrate the footprint of the brick.
    vec3 positive = step(vec3(0.),ray);
    vec3 inverseRay = (positive*2.-1.)/max(abs(ray),vec3(.00001));
    float travel = .08;
    float blur = clamp(rough*rough*1.64,0.,1.);
    // At 24 blocks a diagonal can cross 42 voxel boundaries even inside occupied bricks.
    for (int i=0; i<48; i++) {
        vec3 at = origin + ray*travel;
        if (any(lessThan(at,vec3(0.))) || any(greaterThanEqual(at,vec3(64.)))) break;
        ivec3 cell = ivec3(at);
        ivec3 block = cell >> 2;
        vec4 mean = volumeCell(262144 + block.x + block.y*16 + block.z*256);
        vec3 plane = (vec3(block)+positive)*4.;
        if (mean.a > .0) {
            vec4 sampleColor = volumeCell(cell.x + 64*cell.y + 4096*cell.z);
            if (sampleColor.a > .0 || blur > .80) {
                float diffuse = .32+.68*skyPower();
                vec3 surface = mix(sampleColor.rgb,mean.rgb,blur);
                surface *= diffuse + max(0.,sampleColor.a-.5)*1.75;
                float weight = mix(1.,mean.a,blur)*(1.-smoothstep(26.,32.,range));
                blockHit = vec2(travel,weight*(1.-smoothstep(24.,48.,travel)));
                return mix(sky, surface, blockHit.y);
            }
            plane = vec3(cell)+positive;
        }
        vec3 stepTo = (plane-origin)*inverseRay;
        travel = min(stepTo.x,min(stepTo.y,stepTo.z))+.002;
        if (travel >= 48.) break;
    }
    return sky;
}

vec3 reflectedWorld(vec3 eyePoint, vec3 eyeRay, vec3 eyeUp, float rough) {
    vec2 ignored;
    return reflectedWorld(eyePoint,eyeRay,eyeUp,rough,ignored);
}

// MillenniumPanelMap stores coverage, polished trim, lamps and facet brightness.
// All channels are premultiplied. A ray in a real inter-panel slit can see the next layer.
vec4 panelMask(vec3 direction, float lod) {
    if (direction.y > .16) return vec4(0.);
    return textureLod(PanelMap, .5+.42*direction.xz/(1.-direction.y), lod);
}

vec3 reflectedPanels(vec4 mask, float inward, float light) {
    vec3 base = mix(vec3(.105,.16,.31),vec3(.49,.28,.76),inward);
    vec3 trim = mix(vec3(.57,.76,1.),vec3(.89,.58,1.),inward);
    vec3 lamp = mix(vec3(1.75,.12,.21),vec3(.52,.25,1.),inward);
    return (base*mask.a + trim*mask.g)*(.48+.52*light) + lamp*mask.b;
}

// Rays already inside the optical guide (index 1.49) reflect fully above the
// critical angle. Filter just the transition at the edge of the guide.
float guideReflection(float cosine) {
    float sin2 = 1.49*1.49*max(0.,1.-cosine*cosine);
    return smoothstep(.94,1.06,sin2);
}

float rainHash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}

float wetNoise(vec2 p) {
    vec2 cell = floor(p), f = fract(p);
    f = f*f*(3.-2.*f);
    return mix(mix(rainHash(cell),rainHash(cell+vec2(1,0)),f.x),
               mix(rainHash(cell+vec2(0,1)),rainHash(cell+vec2(1,1)),f.x),f.y);
}

// Expanding wave and its dimmer trailing crest. Keep the leading radius inside
// its cell, then overlap two staggered grids to avoid clipping ripples at seams.
vec3 rainWave(vec2 p, float footprint) {
    vec2 cell = floor(p);
    float key = rainHash(cell);
    float age = fract(RainCycle.z*1.5+key);
    vec2 q = fract(p)-.5+.23*vec2(key-.5,rainHash(cell+9.)-.5);
    float r = length(q);
    float d = r-.34*age;
    float aa = max(.012,.61*footprint);
    float crest = (1.-smoothstep(.002,aa+.005,abs(d)))*min(1.,.022/aa);
    float trail = .42*(1.-smoothstep(.002,aa+.006,abs(d+.075)));
    float scale = (1.-age)*smoothstep(0.,.085,age)*(1.-smoothstep(.08,.24,footprint));
    scale *= .36+.64*rainHash(cell+17.);
    float splash = (1.-smoothstep(.0,.13,age))*(1.-smoothstep(0.,.034+aa,r));
    return vec3(q/max(r,.01)*(crest-trail)*scale,(crest+trail)*scale+1.8*splash);
}

// p follows the material, not the eye. Shallow basins join as the film fills.
// A tilted plate sheds its water; underside paint and emissive apertures stay intact.
vec3 rainFinish(vec3 dry, vec2 p, float slope, float grazing, float exposed, vec3 reflected, vec2 wet) {
    float footprint = max(.001,length(fwidth(p)));
    float film = wet.y*exposed*smoothstep(.16,.86,slope);
    if (film <= .001) return dry;
    float detail = 1.-smoothstep(.11,.48,footprint);
    float relief = .67*wetNoise(p*.47) + .23*wetNoise(p*1.34) + .10*wetNoise(p*4.);
    float fill = .58*film - 1.20*(1.-slope) - relief;
    float aa = .012 + min(.19,.34*footprint);
    float pool = smoothstep(-aa,aa,fill)*smoothstep(.62,.92,slope);
    float meniscus = (1.-smoothstep(.002,aa+.009,abs(fill)))*detail*smoothstep(.7,.94,slope);
    vec3 wave = vec3(0.);
    if (wet.x > .001 && detail > 0.) {
        wave = rainWave(p*1.13,footprint*1.13)+rainWave(p*1.52+4.63,footprint*1.52);
        wave *= wet.x*detail;
    }
    float sheen = .14+.76*pow(clamp(grazing+.17*wave.x-.22*wave.y,0.,1.),3.);
    vec3 sky = vec3(.17,.27,.42)+vec3(.26,.32,.36)*WorldSun.w;
    vec3 surface = dry*(.64-.24*pool) + (sky+reflected)*(.20+.80*pool)*(.31+sheen);
    surface += vec3(.38,.59,.85)*meniscus*(.10+.23*grazing);
    surface += vec3(.60,.87,1.12)*wave.z*(.106+.78*pool);
    float lamp = smoothstep(.68,1.06,max(dry.r,max(dry.g,dry.b)));
    return mix(dry,surface,sqrt(film)*(1.-.84*lamp));
}
