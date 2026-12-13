#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>
#moj_import <gt_shanhai:stellar_material.glsl>

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 Ring0;
uniform mat4 Ring1;
uniform mat4 Ring2;
uniform mat4 Ring3;
uniform mat4 Heading;
uniform mat4 WaveFrame;
uniform vec4 RingRadius;
uniform vec4 RingWidth;
uniform vec4 RingHeight;
uniform vec4 ControlAnchor;
uniform vec4 Activity;   // ignition, high load, fault, live Guixu resonance
uniform vec4 Rig;        // scan, curvature, cooldown, standby
uniform vec4 Wave;       // wave age, source bay, fault bits, photosphere reserve
uniform vec4 Nodes;
uniform vec4 Energy;     // integrated drive phase, stored EU, recipe progress, residual shutdown charge
uniform float EngineeringTier;
uniform vec2 Detail;     // continuous LOD, module bits
uniform vec3 Visibility; // visible ring bits, stellar detail, fixed control
uniform vec2 CollectorAngle;
uniform float CollectorRadius;
uniform vec2 Inlet; // actual face depth, slide enabled
uniform float StarRadius;
uniform vec3 StreamSpectrum;
uniform float CollectionFlux;
uniform float PlasmaPhase;
uniform int FogShape;

out vec4 vertexColor;
out float vertexDistance;
out vec3 ribbon; // signed width, path fraction, unwrapped pulse coordinate
flat out int ribbonFamily;

const float PI = 3.141592653589793;
const float GOLDEN_ANGLE = 2.39996323;
const vec3 GOLD = vec3(1.0, .81, .43);
const vec3 WHITE = vec3(1.0, .96, .82);
const vec3 CYAN = vec3(.23, .80, 1.0);
const vec3 VIOLET = vec3(.62, .34, 1.0);
const vec3 BLUE_WHITE = vec3(.67, .83, 1.0);
const vec3 UP = vec3(0.0, 1.0, 0.0);

mat3 ringRotation(int ring) {
    if (ring == 0) return mat3(Ring0);
    if (ring == 1) return mat3(Ring1);
    if (ring == 2) return mat3(Ring2);
    return mat3(Ring3);
}

bool ringVisible(int ring) {
    return (int(Visibility.x) & (1 << ring)) != 0;
}

vec3 radial(float angle) {
    return vec3(cos(angle), 0.0, sin(angle));
}

float peak(float phase) {
    return .5 + .5 * cos(phase);
}

float trackPhase() {
    return 4.0 * Energy.x + PlasmaPhase;
}

float scanBearing() { return 10.0 * PlasmaPhase; }

bool enabled(int bit) { return (int(Detail.y) & bit) != 0; }

float signal(float coordinate, float phase) {
    float forward = peak(coordinate - phase);
    float recovery = peak(coordinate + phase);
    return mix(forward, recovery, smoothstep(.02, .55, Energy.w));
}

float ringWake(int ring) {
    return smoothstep(.13 + .12 * float(ring), .56 + .09 * float(ring), Activity.x);
}

float captureWake(float index) {
    return sersFlow(int(index), Activity, Rig, Wave, Nodes, EngineeringTier);
}

float portAngle(float index) {
    return sersAngle(int(index), CollectorAngle);
}


// A cubic arch in the bay's radial frame. The beam, its filaments and motes share
// endpoints and an analytic tangent, even when the photosphere changes radius.
vec3 extractionPoint(float t, float index, float filament, float cycle, out vec3 tangent) {
    float phase = index * GOLDEN_ANGLE;
    float angle = portAngle(index);
    vec3 ray = radial(angle);
    vec3 side = cross(ray, UP);
    vec3 pole = mod(index, 2.0) == 0.0 ? UP : -UP;
    vec3 start = radial(angle - .11) * StarRadius;
    vec3 end = ray * sersInlet(CollectorRadius, cycle, Inlet);
    float sweep = .155 + .037 * sin(6.0 * PlasmaPhase + phase);
    float lift = .104 + .028 * sin(9.0 * PlasmaPhase - phase);
    vec3 rise = side * (StarRadius * (sweep + .08)) + pole * lift;
    vec3 fall = side * (.46 * sweep) + pole * (.66 * lift);
    vec3 bow = mix(rise, fall, t) + filament * (.027 * side - .034 * pole);
    float arc = 4.0 * t * (1.0 - t);
    tangent = normalize(end - start + 4.0 * (1.0 - 2.0 * t) * bow + arc * (fall - rise));
    return mix(start, end, t) + arc * bow;
}

// Work in the rotating collector frame. A single camera-facing strip replaces the crossed pair,
// without doubling the center line or changing its depth as the ring turns.
vec3 beamNormal(vec3 center, vec3 tangent) {
    mat3 frame = mat3(ModelViewMat) * mat3(Ring0);
    vec3 eye = ProjMat[3][3] == 0.0 ? -ModelViewMat[3].xyz - frame * center : vec3(0.0, 0.0, 1.0);
    vec3 across = cross(tangent, transpose(frame) * eye);
    return across * inversesqrt(max(dot(across, across), 1e-12));
}

vec3 extraction(float t, float index, float edge, float filament, float cycle, float gain,
                out float alpha, out vec3 tint) {
    vec3 tangent;
    vec3 center = extractionPoint(t, index, filament, cycle, tangent);
    vec3 across = beamNormal(center, tangent);
    ribbon.z = sersPacketClock(index, Energy.x, PlasmaPhase) - SERS_TRANSIT * t * (1.32 - .32 * t);
    float width = (mix(.008, .006, t) + .042 * t * (1.0 - t)) * (1.0 + .19 * Activity.y);
    alpha = gain * (1.0 - smoothstep(.08, .96, Rig.z * (1.8 - t)));
    tint = mix(vec3(1.0, .60, .21), StreamSpectrum, .32);
    if (filament > 0.0) {
        width *= .22;
        alpha *= .51 * smoothstep(1.0, 2.0, Detail.x);
        tint = mix(CYAN, StreamSpectrum, .32);
    } else {
        // Keep the three primary beams legible against a bright sky at low throughput.
        alpha *= 1.0 + .62 * (1.0 - smoothstep(.0, .74, Activity.y));
    }
    return mat3(Ring0) * (center + edge * width * across);
}

vec3 transport(float t, int index, float edge, float axis, out float alpha, out vec3 tint) {
    int ring = index / 4;
    float lane = float(ring);
    // Pulse phase rolls outward from the collectors, with the fixed outer pickup at positive X.
    float phase = trackPhase() + lane * PlasmaPhase;
    float sense = (ring % 2 == 0) ? 1.0 : -1.0;
    float length = enabled(8) ? .42 + .23 * ringWake(ring) + .24 * Activity.y : .17;
    float angle = sense * (phase - length * t) - .63 * lane + TAU * float(index % 4) * .25;
    float tail = 1.0 - t;
    float packet = signal((1.0 + Activity.y) * PI * t + lane * .6, 8.0 * Energy.x + PlasmaPhase);
    float width = .037 + .038 * tail + .008 * Activity.y;
    // Ride the exposed shoulders of the two box rails. The ribs still occlude the traces.
    vec3 point = radial(angle) * (RingRadius[ring] + (.408 + edge * width) * RingWidth[ring])
            + UP * ((axis * 2.0 - 1.0) * RingHeight[ring] * .509);
    float drive = max(Rig.w * .035, max(Rig.x * .64, ringWake(ring)));
    alpha = drive * (.89 + .11 * packet) * (1.0 - .72 * Activity.z);
    tint = mix(CYAN, stellarEnergy(EngineeringTier), .36 * packet);
    return ringRotation(ring) * point;
}

vec3 collectorSeal(float t, float index, float edge, out float alpha, out vec3 tint) {
    float angle = portAngle(index);
    vec3 ray = radial(angle);
    vec3 side = cross(UP, ray);
    float sweep = t * TAU;
    float cycle = sersCycle(int(index), Activity, Rig, Wave, Nodes, EngineeringTier);
    float lock = smoothstep(.12, .67, cycle);
    float wake = sersFlux(cycle, Activity, Rig, Wave);
    float arrival = sersArrival(index, Energy.x, PlasmaPhase) * wake;
    float scan = enabled(1) ? Rig.x * pow(peak(angle - scanBearing()), 9.0) : 0.0;
    float sectors = smoothstep(.06, .55, peak(3.0 * sweep - 6.0 * PlasmaPhase + angle));
    float radius = .025 + .010 * scan - .007 * arrival;
    float width = .006 + .006 * (arrival + scan);
    alpha = (.23 * lock + .56 * wake + .86 * scan) * sectors + .75 * arrival;
    tint = mix(CYAN, WHITE, arrival);
    if (sersFault(int(index), Wave.z)) {
        // Only the interlocked bay carries the two stationary, broken arcs.
        float warning = max(Activity.z, max(Activity.x, Rig.x)) * (1.0 - sersAvailability(int(index), Wave.z, Nodes));
        radius = mix(radius, .035, warning);
        width += .004 * warning;
        alpha = mix(alpha, smoothstep(.30, .68, abs(cos(sweep))) * sersWarning(PlasmaPhase), warning);
        tint = mix(tint, vec3(1.0, .31, .13), warning);
    }
    return mat3(Ring0) * (ray * (sersInlet(CollectorRadius, cycle, Inlet) - .002) + (UP * cos(sweep) + side * sin(sweep))
            * (radius + edge * width));
}

vec3 controlFlow(float t, int index, float edge, out float alpha, out vec3 tint) {
    bool resonance = index == 2 || index == 3;
    float side = index % 2 == 0 ? 1.0 : -1.0;
    float block = ControlAnchor.w;
    float intake = smoothstep(0.0, .37, Activity.x);
    float packet = pow(signal(TAU * t + side, (resonance ? 12.0 : 8.0) * Energy.x + 2.0 * PlasmaPhase), 3.0);
    vec3 point;
    if (index < 2) {
        // A thin lit face follows the spine above and below the unobstructed rim.
        point = vec3(mix(-18.0, .52, t), side * mix(7.51, 3.51, smoothstep(.73, 1.0, t)),
                side * 11.0 - ControlAnchor.z / block);
    } else if (resonance) {
        // This short local return path describes the paired endpoint, including across dimensions.
        float arch = sin(PI * t);
        point = vec3(.86 + 4.1 * arch, side * (1.0 + 2.6 * arch), side * mix(0.0, 7.0, t));
    } else if (index < 6) {
        point = vec3(.515, side * (.58 + edge * .09), mix(side * 8.0, 0.0, t));
    } else {
        point = vec3(.53, side * mix(3.52, .92, t), .75 * sin(TAU * t) + edge * .18);
    }
    point.y += edge * (resonance ? .30 : .12);
    alpha = sin(PI * t) * (resonance ? .29 + .58 * packet : .12 + .52 * packet);
    alpha *= resonance ? Activity.w * intake : (.035 * Rig.w + .88 * intake + .30 * Rig.x);
    alpha *= 1.0 - .52 * Activity.z * peak(31.0 * PlasmaPhase + float(index));
    tint = resonance ? mix(stellarEnergy(EngineeringTier), WHITE, packet * .5)
            : mix(stellarEnergy(EngineeringTier), GOLD, intake * packet * .54);
    return mat3(Heading) * (ControlAnchor.xyz + point * block);
}

vec3 fieldCoupling(float t, float index, float edge, out float alpha, out vec3 tint) {
    int lane = int(index) / 2;
    bool outer = (int(index) % 2) == 1;
    int ring = lane + 1;
    float angle = portAngle(float(lane)) + .22;
    vec3 root = mat3(Ring0) * radial(angle) * (outer ? RingRadius.x + RingWidth.x * .59 : StarRadius + .010);
    mat3 target = ringRotation(ring);
    float bayArc = TAU / (ring == 3 ? 15.0 : 12.0);
    vec3 tip = target * radial(bayArc * (float(lane * 3) + (outer ? .55 : .48)))
            * (RingRadius[ring] - RingWidth[ring] * .47);
    vec3 normal = target * UP;
    float bow = sin(PI * t);
    float signal = pow(peak(TAU * t * 1.4 - 11.0 * PlasmaPhase + index), 3.0);
    float open = smoothstep(.55, .93, Activity.x) * (outer ? 1.0 : .48 + Activity.y * .52);
    float interlock = smoothstep(.89, .995, peak(19.0 * PlasmaPhase + index)) * .42;
    open = mix(open, interlock, Activity.z) * (lane == 0 ? 1.0 : smoothstep(0.0, float(lane), Detail.x));
    float gravity = smoothstep(1.0, 2.0, EngineeringTier);
    float phase = smoothstep(2.0, 3.0, EngineeringTier);
    alpha = bow * (.13 + .40 * signal) * open * (outer ? gravity : phase);
    tint = stellarEnergy(EngineeringTier);
    return mix(root, tip, t) + normal * (bow * (outer ? .10 : -.13) + edge * (.003 + .002 * signal));
}

vec3 mote(float t, float index, float edge, float port, float cycle, float gain, out float alpha) {
    float age = fract(sersPacketClock(port, Energy.x, PlasmaPhase) - .09 * floor(index / 12.0));
    float along = min(age / SERS_TRANSIT, 1.0);
    // Invert the quadratic travel time so the bright flecks follow the same moving front.
    along = (1.32 - sqrt(1.32 * 1.32 - 1.28 * along)) / .64;
    vec3 tangent;
    vec3 point = extractionPoint(along, port, 0.0, cycle, tangent);
    vec3 lateral = normalize(cross(UP, tangent));
    point += lateral * (.015 * sin(PI * along) * cos(index * GOLDEN_ANGLE + 3.0 * PlasmaPhase));
    vec3 across = beamNormal(point, tangent);
    alpha = smoothstep(.02, .13, age) * (1.0 - smoothstep(.68, SERS_TRANSIT, age))
            * (.58 + .36 * Activity.y) * gain
            * smoothstep(1.0 + index / 8.0, 2.0 + index / 8.0, Detail.x);
    return mat3(Ring0) * (point + (t - .5) * .023 * tangent + edge * .0036 * across);
}

vec3 calibration(float t, int index, float edge, out float alpha, out vec3 tint) {
    int ring = index / 6;
    int node = index % 6;
    float lane = float(ring);
    float step = float(node) / 6.0;
    float angle = TAU * step + (t - .5) * ((node == 0 ? .049 : .024) + .069 * Rig.x);
    float scan = Activity.x * 3.4 - .22 * lane - step * .76;
    float check = smoothstep(0.0, .24, scan) * (1.0 - smoothstep(.27, .61, scan));
    float secure = (1.0 - smoothstep(.30, .67, Activity.x)) * (node == 0 ? .39 : .06);
    float warning = Activity.z * peak(7.0 * PlasmaPhase - step * TAU - lane);
    float scanPulse = pow(peak(step * TAU - scanBearing() - lane * .55), 9.0);
    alpha = max(check * .89, secure * max(Rig.w * .25, Activity.x)) * (1.0 - Activity.z)
            + warning * .51 + Rig.x * (.13 + scanPulse * .78);
    tint = mix(mix(CYAN, GOLD, secure), vec3(1.0, .40, .14), Activity.z);
    return ringRotation(ring) * (radial(angle) * (RingRadius[ring] + .26 * RingWidth[ring] + edge * .007)
            + UP * .527 * RingHeight[ring]);
}

vec3 scanMeridian(float t, float edge, out float alpha, out vec3 tint) {
    // A great circle always crosses the visible hemisphere, including a pole-on view.
    float angle = t * TAU;
    vec3 ray = radial(scanBearing());
    vec3 normal = ray * cos(angle) + UP * sin(angle);
    float head = pow(peak(angle), 9.0);
    alpha = Rig.x * (.83 + .17 * head);
    tint = mix(vec3(.035, .39, .68), vec3(.06, .65, .87), head);
    return mat3(Ring0) * (normal * (StarRadius + .003) + cross(ray, UP) * (.011 * edge));
}

vec3 axisFlow(float t, int index, float edge, out float alpha, out vec3 tint) {
    float side = (index % 2 == 0) ? 1.0 : -1.0;
    float phase = float(index / 2) * PI;
    float pulse = pow(signal(t * 2.0 * TAU + phase, 24.0 * Energy.x + 2.0 * PlasmaPhase), 4.0);
    float standing = peak(3.0 * PI * t - phase) * peak(7.0 * PlasmaPhase + phase);
    float width = .018 + .013 * standing + .011 * pulse;
    float angle = side * t * PI * .70 + phase;
    vec3 point = UP * (side * mix(StarRadius - .008, .530, t)) + radial(angle) * (width + edge * .009);
    alpha = sin(PI * t) * (.17 + .48 * pulse) * smoothstep(.31, .81, Activity.x)
            * (1.0 - .88 * Activity.z) * (.65 + .25 * Energy.y + .10 * Energy.z);
    tint = mix(CYAN, WHITE, pulse);
    return point;
}

vec3 fieldContour(float t, int index, float edge, out float alpha, out vec3 tint) {
    float angle = t * TAU;
    float lane = float(index / 2);
    float hemisphere = index % 2 == 0 ? 1.0 : -1.0;
    float scan = Rig.x;
    vec3 ray = radial(angle);
    float gradient = 0.0;
    for (int bank = 0; bank < 3; ++bank) {
        int node = bank + 3 * (index / 2);
        float separation = 1.0 - dot(ray, radial(portAngle(float(node))));
        gradient += exp(-11.0 * separation) * max(scan * .54, captureWake(float(node)));
    }
    float scanHead = pow(peak(2.0 * PlasmaPhase - angle - .6 * lane), 9.0);
    float strength = max(scan * scanHead, smoothstep(.35, .96, Rig.y) * (.42 + .58 * gradient));
    float radius = mix(StarRadius + .033 + .032 * lane, StarRadius + .016 + .050 * lane, scan);
    float y = hemisphere * (.055 + .025 * lane + .048 * gradient * Rig.y);
    float constrained = .026 * gradient * Rig.y;
    alpha = strength * (.11 + .15 * gradient) * (lane == 0.0 ? 1.0 : smoothstep(lane, lane + .7, Detail.x))
            * smoothstep(1.0 + lane, 2.0 + lane, EngineeringTier);
    tint = stellarEnergy(EngineeringTier);
    return mat3(Ring0) * (ray * (radius + constrained + edge * .0031) + UP * y);
}

vec3 gravityWave(float t, float index, float edge, out float alpha, out vec3 tint) {
    float age = Wave.x;
    float theta = TAU * t;
    bool local = Wave.y >= 0.0;
    vec3 sourceRay = radial(CollectorAngle.x + CollectorAngle.y * max(0.0, Wave.y));
    vec3 source = local ? sourceRay * CollectorRadius : vec3(0.0);
    vec3 ray = index < .5 ? radial(theta) : vec3(cos(theta), sin(theta), 0.0);
    float radius = (local ? .012 : StarRadius) + age * (local ? .38 : .45);
    float envelope = smoothstep(0.0, .12, age) * (1.0 - smoothstep(.19, 1.0, age));
    alpha = envelope * envelope * (index < .5 ? .42 : .20) * (.50 + .50 * Rig.y)
            * smoothstep(1.0, 2.0, EngineeringTier) * max(Rig.x, max(Activity.x, Activity.z));
    tint = stellarEnergy(EngineeringTier);
    return mat3(WaveFrame) * (source + ray * (radius + edge * (.006 + .008 * age)));
}

vec3 inletTransfer(float t, float index, float edge, float cycle, float gain, out float alpha, out vec3 tint) {
    float angle = portAngle(index) + .27 * smoothstep(.33, 1.0, t);
    float rail = RingRadius.x + .408 * RingWidth.x;
    float radius = mix(sersInlet(CollectorRadius, cycle, Inlet), rail, smoothstep(.0, .60, t));
    float height = RingHeight.x * .509 * smoothstep(.0, .39, t) + .024 * sin(PI * min(1.0, t * 1.65));
    ribbon.z = sersPacketClock(index, Energy.x, PlasmaPhase) - SERS_TRANSIT - .48 * t;
    alpha = gain * (1.0 - smoothstep(.73, 1.0, t));
    tint = mix(GOLD, CYAN, smoothstep(.0, .48, t));
    return mat3(Ring0) * (radial(angle) * (radius + edge * .0058) + UP * height);
}

void main() {
    int family = int(UV0.x);
    float t = Position.x, index = Position.y, edge = Position.z, axis = UV0.y;
    float alpha = 0.0;
    vec3 tint = BLUE_WHITE;
    vec3 point = vec3(0.0);
    ribbonFamily = family;
    ribbon = vec3(edge, t, 0.0);
    if (family == 13 && enabled(1) && Rig.x > .01 && Visibility.y > 0.0 && ringVisible(0)) {
        point = scanMeridian(t, edge, alpha, tint);
    } else if (family == 9 && enabled(4) && Visibility.y > 0.0) {
        point = axisFlow(t, int(index), edge, alpha, tint);
    } else if (family == 10 && enabled(2) && Visibility.y > 0.0 && (Rig.x > .01 || Rig.y > .35)) {
        point = fieldContour(t, int(index), edge, alpha, tint);
    } else if (family == 11 && enabled(2) && Visibility.y > 0.0 && Wave.x < 1.0) {
        point = gravityWave(t, index, edge, alpha, tint);
    } else {
        if ((family == 1 || family == 3 || family == 7 || family == 12) && ringVisible(0)) {
            float port = mod(index, 12.0);
            float cycle = sersCycle(int(port), Activity, Rig, Wave, Nodes, EngineeringTier);
            float gain = sersFlux(cycle, Activity, Rig, Wave);
            if (gain > .001) {
                if (family == 12) {
                    point = inletTransfer(t, port, edge, cycle, gain, alpha, tint);
                } else if (family == 7) {
                    point = mote(t, index, edge, port, cycle, gain, alpha);
                } else {
                    point = extraction(t, port, edge, family == 3 ? 1.0 : 0.0, cycle, gain, alpha, tint);
                }
            }
        } else if (family == 2 && ringVisible(int(index) / 4)) {
            point = transport(t, int(index), edge, axis, alpha, tint);
        } else if (family == 4 && ringVisible(0)) {
            point = collectorSeal(t, index, edge, alpha, tint);
        } else if (family == 5 && Visibility.z > 0.0 && (index < 2.0 || index > 3.0 || Activity.w > 0.0)) {
            point = controlFlow(t, int(index), edge, alpha, tint);
        } else if (family == 6 && enabled(2) && (Activity.x > .55 || Activity.z > .01)
                && ringVisible(0) && ringVisible(int(index) / 2 + 1)) {
            point = fieldCoupling(t, index, edge, alpha, tint);
        } else if (family == 8 && enabled(1) && ringVisible(int(index) / 6)) {
            point = calibration(t, int(index), edge, alpha, tint);
        }
    }
    // Keep zero-gain vertices on their path, including the ends of a feathered strip.
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
    if ((family == 5 || family == 6 || family >= 9 && family <= 11) && Activity.z < .5) {
        vec3 spectrum = EngineeringTier >= 4.0 ? vec3(1.0, .84, .56)
                        : EngineeringTier >= 3.0 ? vec3(.71, .43, 1.0)
                        : vec3(.32, .87, 1.0);
        float engineered = step(2.0, EngineeringTier) * (.22 + .28 * Activity.x);
        tint = mix(tint, spectrum, engineered);
    }
    if ((family == 1 || family == 3 || family == 12) && Activity.z < .5) {
        alpha *= CollectionFlux;
    }
    vertexColor = vec4(tint, clamp(alpha, 0.0, 1.0));
    vertexDistance = fog_distance(ModelViewMat, point, FogShape);
}
