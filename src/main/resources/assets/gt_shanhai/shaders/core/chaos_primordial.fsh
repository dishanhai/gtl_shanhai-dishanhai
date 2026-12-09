#version 150

#moj_import <gt_shanhai:chaos_pocket_ray.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>

uniform sampler2D PocketColor;
uniform sampler2D SceneDepth;
uniform sampler2D CoreMedium;
uniform vec4 VolumeGrid;
uniform vec2 GridSize;
uniform mat4 LocalToClip;
uniform mat4 ClipToLocal;
uniform vec2 Viewport;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec4 InternalWindow;
uniform int HasSceneDepth;
uniform float PocketRadius;
uniform vec4 CoreAxis;  // spin axis in pocket space, photosphere radius in blocks
uniform vec4 CoreState; // presentation seconds, seed phase, emission strength, lens strength
uniform int CoreSteps, CoreLayer;
uniform float GenesisPulse;
uniform vec2 GenesisRelease; // Shared propagation distance in core radii, extraction receipt strength.
out vec4 fragColor;

const vec3 platinum = vec3(1.0, .91, .76);
const vec3 silverBlue = vec3(.38, .66, 1.0);
const vec3 warmGas = vec3(1.0, .54, .24);
const float plasmaExtent = 1.40;

float ridge(float x) { return exp(-x * x); }

vec2 sphereSpan(vec3 p, vec3 d, float r) {
    float chord;
    vec2 span = pocketSurfaces(p, d, r, chord);
    return chord > 0.0 ? span : vec2(1e5, -1e5);
}

// Axis-aligned envelope of the bipolar streams in the object's own frame.
vec2 jetSpan(vec3 p, vec3 d) {
    vec3 inv = mix(vec3(-1.0), vec3(1.0), step(vec3(0.0), d)) / max(abs(d), vec3(.000001));
    vec3 a = (-vec3(.98, 5.85, .98) - p) * inv;
    vec3 b = ( vec3(.98, 5.85, .98) - p) * inv;
    vec3 lo = min(a, b), hi = max(a, b);
    return vec2(max(lo.x, max(lo.y, lo.z)), min(hi.x, min(hi.y, hi.z)));
}

vec3 plasmaCoordinates(vec3 p, float slow, float motion) {
    return (p + vec3(.16 * sin(3.2 * p.y + slow), .075 * cos(4.1 * p.z - slow),
                     .13 * cos(2.9 * p.x - slow) + .04 * sin(5.1 * p.y + motion))) * vec3(1.04, .94, 1.08);
}

void plasma(vec3 q, float slow, float motion, out vec3 emission, out float extinction) {
    float r = length(q);
    float envelope = 1.0 - smoothstep(.62, .995, r);
    float circulation = sin(5.8 * q.x + 3.2 * q.z + 1.2 * sin(5.4 * q.y - slow));
    float eddy = circulation * cos(7.2 * q.y - 2.1 * q.z + motion);
    float compression = smoothstep(-.38, .64, eddy);
    float heat = 1.0 - smoothstep(.09, .74, r);
    float throat = heat * heat * (4.3 + 2.2 * compression + 1.25 * GenesisPulse);
    vec3 strata = mix(silverBlue, platinum, compression * compression);
    emission = envelope * (vec3(1.0, .967, .913) * throat + strata * (.13 + .76 * compression));
    extinction = envelope * (.24 + 1.65 * compression + 2.9 * heat);
}

vec3 plasmaFilaments(vec3 q, float slow, float motion, float footprint) {
    vec3 drift = vec3(sin(slow), cos(motion), cos(slow));
    vec3 warp = vec3(noise(5.0*q+drift), noise(5.0*q.zxy-3.4), noise(5.0*q.yzx+1.8)) - .5;
    float folds = noise(q*15.0 + 3.2*warp + drift);
    float strand = ridge(3.6 * sin(12.0*q.y + 7.0*q.x + 10.5*warp.y + 4.2*folds + motion));
    float weight = 1.0 - smoothstep(.017, .059, footprint);
    float grain = weight > 0.0 ? mix(.5, noise(q*34.0 + 4.0*warp), weight) : .5;
    float pockets = smoothstep(.25, .72, folds + .18*warp.x);
    return mix(silverBlue, platinum, pockets) * (strand*(.23 + .95*pockets) + pockets*pockets*(.17 + .70*grain));
}

vec4 integratePlasma(vec3 p, vec3 d, vec2 span, float slow, float motion, float pixelSpread) {
    int steps = CoreSteps <= 54 ? 9 : 15;
    float stepLength = (span.y - span.x) / float(steps);
    vec3 light = vec3(0.0);
    float transmit = 1.0;
    for (int i = 0; i < 15; ++i) {
        if (i >= steps || transmit < .006) break;
        vec3 em;
        float ex;
        float t = span.x + (float(i) + .5) * stepLength;
        plasma(plasmaCoordinates(p + t*d, slow, motion), slow, motion, em, ex);
        float pass = exp(-ex * stepLength);
        light += transmit * em * (ex > .001 ? (1.0 - pass) / ex : stepLength);
        transmit *= pass;
    }
    if (transmit < .999) {
        // Retain the warped fluid filaments within the near optical depth of the plasma.
        float layer = mix(span.x, span.y, .32);
        vec3 q = plasmaCoordinates(p + d * layer, slow, motion);
        float envelope = (1.0 - smoothstep(.60, .92, length(q))) * (1.0 - transmit);
        light += .98 * envelope * plasmaFilaments(q, slow, motion, layer * pixelSpread);
    }
    return vec4(light, transmit);
}

// Average thin Gaussian streams over the finite ray step rather than point-sampling them.
// The widened footprint preserves integrated brightness instead of filling the sheet with bloom.
float segmentRidge(float distance, float width, float sweep) {
    float inv = inversesqrt(width * width + sweep * sweep / 6.0);
    return (width * inv) * ridge(distance * inv);
}

void equatorialFlow(vec3 p, vec3 delta, float r, float radial, float slow, float motion, float pulse,
                    out vec3 emission, out float extinction) {
    float angle = atan(p.z, p.x + .000001);
    float azimuth = angle + .56 * sin(p.y * 2.2 + slow);
    float shellRadius = 1.16 + .08 * sin(3.0 * azimuth - slow + p.y) + .045 * sin(7.0 * angle + p.y * 3.0);
    float fractures = smoothstep(.04, .77, cos(2.0 * azimuth + p.y * 3.8 - slow));
    float shell = ridge((r - shellRadius) / .085) * fractures * (.24 + .76 * ridge(2.8 * sin(3.0 * azimuth + p.y * 4.0)));
    float spread = smoothstep(.91, 1.12, r) * (1.0 - smoothstep(1.7, 3.05, r));
    float streams = 0.0;
    // Break the ejecta sheet into irregular sectors. Nearly radial lanes carry independent outward pulses.
    if (spread > 0.0) {
        float opening = smoothstep(-.38, .42, .71 * cos(3.0 * angle + .29 * radial - slow)
                                                + .45 * sin(5.0 * angle - .71 * radial - slow));
        if (opening > 0.0) {
            float radialSweep = dot(p.xz, delta.xz) / max(.01, radial);
            float angularSweep = (p.x * delta.z - p.z * delta.x) / max(.01, radial * radial);
            float rise = 2.0 * angle - slow + .64 * radial;
            float fold = 3.0 * angle + .29 * radial;
            float height = .22 + .060 * radial, pitch = .10 + .032 * radial;
            float riseHeight = sin(rise), foldHeight = cos(fold);
            float lifted = p.y - height * riseHeight - pitch * foldHeight;
            float liftSweep = delta.y - height * cos(rise) * (2.0 * angularSweep + .64 * radialSweep)
                                      + pitch * sin(fold) * (3.0 * angularSweep + .29 * radialSweep)
                                      - (.060 * riseHeight + .032 * foldHeight) * radialSweep;
            float sheet = segmentRidge(lifted, .041 + .023 * radial, liftSweep);
            if (sheet > .00001) {
                float warp = 2.0 * angle + .56 * radial - slow;
                float lane = 4.0 * angle - 1.1 * radial + .58 * sin(warp);
                float crest = sin(lane) - .36 * sin(warp - .87);
                float warpSweep = 2.0 * angularSweep + .56 * radialSweep;
                float crestSweep = cos(lane) * (4.0 * angularSweep - 1.1 * radialSweep + .58 * cos(warp) * warpSweep)
                                   - .36 * cos(warp - .87) * warpSweep;
                float threads = segmentRidge(crest, .112, crestSweep)
                                + .46 * segmentRidge(crest - .31, .078, crestSweep);
                streams = opening * spread * sheet * threads;
            }
        }
    }
    float wave = .5 + .5 * cos(6.0 * radial - pulse + .65 * sin(azimuth + slow));
    float age = fract(pulse / 6.2831853);
    float frontRadius = mix(1.19, 2.98, age) + .19 * sin(azimuth + p.y - slow) + .08 * cos(4.0 * azimuth + p.y);
    float shockHeight = .18 + .25 * sin(2.0 * azimuth + slow);
    float visibleFront = smoothstep(0.0, .15, age) * (1.0 - smoothstep(.52, 1.0, age));
    float shock = visibleFront * ridge((r - frontRadius) / (.052 + .050 * age))
                  * ridge((p.y - shockHeight) / (.30 + .20 * age)) * (.18 + .82 * fractures);
    float genesisFront = smoothstep(.72, 1.18, GenesisRelease.x) * (1.0 - smoothstep(2.4, 3.03, GenesisRelease.x));
    if (genesisFront > 0.0) {
        float shellTravel = GenesisRelease.x + .20 * sin(azimuth + slow) + .10 * sin(4.0 * azimuth + p.y);
        shock += 1.4 * genesisFront * ridge((r - shellTravel) / .094)
                 * ridge((p.y - shockHeight) / .57) * (.24 + .76 * fractures);
        float wake = smoothstep(.67, .92, GenesisRelease.y);
        shock += wake * genesisFront * ridge((r - shellTravel + .31 + .12 * fractures) / .069)
                 * ridge((p.y + .70 * shockHeight) / .33) * (1.0 - .56 * fractures);
    }
    emission = silverBlue * (.56 * shell + .53 * shock)
             + mix(platinum, warmGas, .30 + .23 * sin(azimuth + r)) * streams * (1.56 + 2.86 * wave * wave);
    emission+=GenesisPulse*ridge(1.62*sin(azimuth-slow))*(shell+streams*.64)*platinum;
    extinction = .36 * shell + .21 * streams + .12 * shock;
}

// Emission and extinction per unit length. Skip support outside the sheets and the thin jet envelope.
void medium(vec3 p, vec3 delta, float slow, float motion, float forkPhase, float pulse, out vec3 emission, out float extinction) {
    emission=vec3(0.0); extinction=0.0;
    float h=abs(p.y), radial2=dot(p.xz,p.xz), r2=radial2+p.y*p.y;
    if (r2 < 9.3025 && (h < 1.36 || r2 < 2.5))
        equatorialFlow(p,delta,sqrt(r2),sqrt(radial2),slow,motion,pulse,emission,extinction);
    float widthBound = h < 4.25 ? .29 + .14*h : 1.04;
    if (h < .78 || h > 5.85 || radial2 > widthBound*widthBound) return;
    float signY = p.y < 0.0 ? -1.0 : 1.0;
    float travel = h * (3.02 + signY * .26) - motion + signY * .72;
    vec2 bend = vec2(sin(h * 1.64 - slow + signY * .43), cos(h * 1.26 - slow))
              * (.019 + .026 * h) * signY;
    vec2 crossJet = p.xz - bend;
    float rho = length(crossJet), theta = atan(crossJet.y, crossJet.x + .000001);
    float width = .092 + (.045 + signY * .009) * h + .038 * sin(travel) * smoothstep(.78, 2.2, h);
    float jetLimit = smoothstep(.78, 1.07, h) * (1.0 - smoothstep(4.75, 5.85, h));
    float spine = ridge(rho / (.24 * width));
    float winding = 2.0 * theta - signY * h * 5.7 + motion;
    float pitch = signY * (3.6 * h + .86 * sin(h * 1.41 - slow)) - motion;
    vec2 twist = vec2(cos(pitch), sin(pitch));
    float branch = smoothstep(.9, 2.7, h) * smoothstep(-.68, .48, sin(.77 * (h * (3.02 + signY * .26) + signY * .72) - forkPhase + signY));
    vec2 fork = twist * (.72 + .69 * branch) + vec2(-twist.y, twist.x) * (.50 * branch);
    float braid = ridge(length(crossJet / width - fork) / (.22 + .13 * branch))
                + .56 * ridge(length(crossJet / width + .77 * twist) / .27);
    float sheath = ridge((rho / width - 1.38) * 7.0) * (.065 + .74 * ridge(3.4 * sin(winding + h)));
    float knots = .18 + .82 * ridge(2.3 * sin(travel - .42 * rho / width));
    if (GenesisRelease.x > .42 && GenesisRelease.x < 8.2) {
        float arrival = GenesisRelease.x * (1.0 + .085 * signY) - h;
        float ionized = smoothstep(.42, .83, GenesisRelease.x) * (1.0 - smoothstep(7.0, 8.2, GenesisRelease.x));
        knots = mix(knots, 1.0, ionized * ridge(arrival / (.27 + .075 * h)));
    }
    float cap = ridge((h - 5.04 - .22 * signY + rho * rho * 2.9 - .19 * sin(pulse + signY)) / .12)
              * ridge((rho - .38) / .275) * (.30 + .70 * ridge(1.6 * sin(theta - slow)));
    emission += jetLimit * ((3.3 + 6.2 * knots) * spine * mix(platinum, vec3(.62,.84,1), h / 6.0)
               + braid * silverBlue * (2.38 + 2.85 * knots) + sheath * vec3(.52, .34, .87))
               + cap * (.31 + .32 * knots) * silverBlue;
    extinction += jetLimit * (.42 * spine + .24 * braid + .1 * sheath) + .06 * cap;
}

void integrateMedium(vec3 p, vec3 d, vec2 span, vec2 inner, vec2 jets, float slow, float motion, float pulse,
                     vec3 plasmaOcclusion, out vec3 light, out float transmit) {
    float stepLength = (span.y - span.x) / float(CoreSteps);
    light = vec3(0.0);
    transmit = 1.0;
    float forkPhase = chaosPhase(CoreState.x, 1.30 * .77) + .77 * CoreState.y;
    for (int i = 0; i < 96; ++i) {
        if (i >= CoreSteps || transmit < .006) break;
        float t = span.x + (float(i) + .5) * stepLength;
        if ((t < inner.x || t > inner.y) && (t < jets.x || t > jets.y)) continue;
        vec3 em;
        float ex;
        medium(p + d * t, d * stepLength, slow, motion, forkPhase, pulse, em, ex);
        float pass = exp(-ex * stepLength);
        float obscured = plasmaOcclusion.z * smoothstep(plasmaOcclusion.x, plasmaOcclusion.y, t);
        light += (1.0 - obscured) * transmit * em * (ex > .001 ? (1.0 - pass) / ex : stepLength);
        transmit *= pass;
    }
}

float worldLimit(vec2 pixel, vec3 start, vec3 ray) {
    if (HasSceneDepth == 0) return 1e6;
    vec2 uv = pocketCopyUv(pixel, CopyRect, CopyUv, textureSize(SceneDepth, 0));
    float z = texture(SceneDepth, uv).r;
    if (z >= 1.0) return 1e6;
    vec3 point = pocketUnproject(ClipToLocal, pixel * (2.0 / Viewport) - 1.0, z * 2.0 - 1.0);
    return dot(point - start, ray);
}

// The only pass which samples internal color. The destination is a different attachment.
void bendBackground(vec2 uv, vec3 start, vec3 ray, float limit, float slow) {
    float closest=-dot(start,ray), impact=length(cross(start,ray))/CoreAxis.w;
    if (closest<=0.0 || closest>=limit || impact<.56 || impact>=2.95) discard;
    vec4 projected=LocalToClip*vec4(0,0,0,1);
    if(projected.w<=0.0) discard;
    vec2 delta=uv-(.5+.5*projected.xy/projected.w);
    float collar=smoothstep(.56,1.05,impact)*(1.0-smoothstep(1.14,2.95,impact));
    float stretch=collar*(.38+.16*ridge((impact-1.35)/.13)+.048*GenesisPulse*sin(4.0*impact))*CoreState.w;
    vec2 shift=(delta*stretch+vec2(-delta.y,delta.x)*(.055*collar*sin(slow+impact)*CoreState.w))*Viewport;
    vec2 pixel=uv*Viewport;
    vec2 room=max(vec2(0.0),mix(pixel-InternalWindow.xy,InternalWindow.zw-pixel,step(vec2(0.0),shift)));
    // Compress displacement continuously before it can leave the immutable color snapshot.
    vec2 dp=pixel+shift*(room/max(vec2(.0001),room+abs(shift)));
    if(any(lessThan(dp,InternalWindow.xy)) || any(greaterThan(dp,InternalWindow.zw))) discard;
    vec2 donor=dp/Viewport;
    vec3 origin=pocketUnproject(ClipToLocal,donor*2.0-1.0,-1.0);
    vec3 dir=normalize(pocketUnproject(ClipToLocal,donor*2.0-1.0,.5)-origin);
    vec2 domain=sphereSpan(origin,dir,PocketRadius);
    if(domain.y<=max(domain.x,0.0) || worldLimit(dp,origin,dir)<domain.y) discard;
    gl_FragDepth=pocketDepth(LocalToClip,start+ray*closest);
    fragColor=texture(PocketColor,donor);
}

bool resolveGas(vec2 pixel, vec3 start, vec3 ray, float limit, float exitDistance,
                out vec3 light, out float transmit) {
    vec2 grid = (pixel - VolumeGrid.xy) / VolumeGrid.zw - .5;
    vec2 base = floor(grid), blend = fract(grid);
    vec4 sum = vec4(0);
    float total = 0.0;
    for (int i = 0; i < 4; ++i) {
        vec2 corner = vec2(float(i & 1), float(i >> 1));
        vec2 at = clamp(base + corner, vec2(0), GridSize - 1.0);
        vec4 gas = texelFetch(CoreMedium, ivec2(at), 0);
        vec2 weights = mix(1.0 - blend, blend, corner);
        float w = weights.x * weights.y;
        if (HasSceneDepth != 0) {
            vec2 p = VolumeGrid.xy + (at + .5) * VolumeGrid.zw;
            float z = texture(SceneDepth, pocketCopyUv(p, CopyRect, CopyUv, textureSize(SceneDepth, 0))).r;
            float cut = z >= 1.0 ? exitDistance : min(exitDistance,
                    dot(pocketUnproject(ClipToLocal, p * (2.0 / Viewport) - 1.0, 2.0*z - 1.0) - start, ray));
            w *= 1.0 - smoothstep(.07, .55, abs(cut - limit));
        }
        sum += w * gas;
        total += w;
    }
    light = sum.rgb / max(.001, total);
    transmit = 1.0 - clamp(sum.a / max(.001, total), 0.0, 1.0);
    return total > .08;
}

void main() {
    vec2 pixel = CoreLayer == 2 ? VolumeGrid.xy + gl_FragCoord.xy * VolumeGrid.zw : gl_FragCoord.xy;
    vec2 uv = pixel / Viewport, ndc = uv * 2.0 - 1.0;
    vec3 start = pocketUnproject(ClipToLocal, ndc, -1.0);
    vec3 ray = normalize(pocketUnproject(ClipToLocal, ndc, .5) - start);
    float pixelSpread = max(length(dFdx(ray)), length(dFdy(ray)));
    vec2 pocket = sphereSpan(start, ray, PocketRadius);
    float limit = min(pocket.y, worldLimit(pixel, start, ray));
    if (limit <= max(0.0,pocket.x)) discard;
    float slow = chaosPhase(CoreState.x, .29) + CoreState.y;
    if(CoreLayer==0) { bendBackground(uv,start,ray,limit,slow); return; }
    float coreRadius = CoreAxis.w;
    vec3 y = normalize(CoreAxis.xyz);
    vec3 x = normalize(cross(vec3(0.0, 0.0, 1.0), y));
    mat3 toBody = transpose(mat3(x, y, cross(x, y)));
    vec3 p = toBody * start / coreRadius, d = toBody * ray;
    vec2 inner = sphereSpan(p, d, 3.08), jets = jetSpan(p, d);
    if (jets.x >= jets.y) jets=vec2(1e5,-1e5);
    float begin = max(max(0.0, pocket.x / coreRadius), min(inner.x, jets.x));
    float end = min(limit / coreRadius, max(inner.y, jets.y));
    if (end <= begin) discard;
    gl_FragDepth = pocketDepth(LocalToClip, start + ray * (begin * coreRadius));

    float motion = chaosPhase(CoreState.x, 1.30) + CoreState.y;
    float pulse = chaosPhase(CoreState.x, .78) + CoreState.y;
    vec2 coreSpan = sphereSpan(p, d, plasmaExtent);
    coreSpan = vec2(max(begin, coreSpan.x), min(end, coreSpan.y));
    bool core = coreSpan.y > coreSpan.x;
    vec3 plasmaOcclusion = vec3(0.0, 1.0, 0.0);
    if (core) {
        float nearest = clamp(-dot(p,d), coreSpan.x, coreSpan.y);
        float impact = length(plasmaCoordinates(p + nearest*d, slow, motion));
        float support = 1.0 - smoothstep(.34, .99, impact);
        plasmaOcclusion = vec3(nearest - .42, nearest + .28,
                             .94 * support * smoothstep(0.0, 1.42, coreSpan.y - coreSpan.x));
    }
    vec3 light;
    float transmit;
    if (CoreLayer != 3 || !resolveGas(pixel,start,ray,limit,pocket.y,light,transmit))
        integrateMedium(p,d,vec2(begin,end),inner,jets,slow,motion,pulse,plasmaOcclusion,light,transmit);
    if (CoreLayer == 2) {
        fragColor = vec4(light, 1.0 - transmit);
        return;
    }
    if (core) {
        // Resolve broad gas separately so the near-view plasma keeps its spatial frequencies.
        vec4 hot = integratePlasma(p,d,coreSpan,slow,motion,pixelSpread);
        light += hot.rgb * sqrt(transmit);
        transmit *= hot.a;
    }
    float closest = -dot(p, d);
    float impact = length(cross(p, d));
    if (closest >= begin && closest < limit / coreRadius && impact > .96 && impact < 2.2) {
        vec3 peri = p + closest * d;
        float phi = atan(peri.z, peri.x + .000001);
        float bend = .13 * peri.y + .08 * sin(2.0 * phi - slow);
        float arc = ridge((impact - 1.16 - bend) / .033) * smoothstep(.23, .86, cos(phi - slow + peri.y));
        float secondary = ridge((impact - 1.53 + .19 * peri.y - .13 * cos(3.0 * phi + slow)) / .029)
                        * smoothstep(.38, .89, cos(2.0 * phi + slow - 1.8 * peri.y))
                        * (.24 + .76 * smoothstep(-.12, .57, sin(3.0 * phi + 2.4 * peri.y - slow)));
        light += silverBlue * 1.20 * arc + mix(silverBlue, platinum, .69) * .53 * secondary;
    }
    fragColor = vec4(light * CoreState.z, (1.0 - transmit) * clamp(CoreState.z,0.0,1.0));
}
