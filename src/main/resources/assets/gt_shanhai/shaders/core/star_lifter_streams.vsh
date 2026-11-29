#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>
#moj_import <gt_shanhai:stellar_material.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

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
uniform vec4 Visibility; // visible ring bits, stellar detail, fixed control, collection
uniform vec2 CollectorAngle;
uniform float CollectorRadius;
uniform float StarRadius;
uniform float PlasmaPhase;
uniform int FogShape;

out vec4 vertexColor;
out float vertexDistance;
out float ribbonEdge;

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

vec3 prominence(float t, float index, float edge, float axis, out float alpha) {
    float azimuth = PlasmaPhase + index * GOLDEN_ANGLE;
    float hemisphere = mod(index, 2.0) == 0.0 ? 1.0 : -1.0;
    float latitude = hemisphere * (.20 + .14 * floor(index * .5));
    vec3 ray = radial(azimuth) * cos(latitude) + UP * sin(latitude);
    vec3 east = radial(azimuth + PI * .5);
    vec3 across = .80 * east + (.60 * hemisphere) * cross(east, ray);
    vec3 side = cross(across, ray);
    float arch = max(0.0, sin(PI * t));
    float lift = .073 + .026 * sin(4.0 * PlasmaPhase + index * 1.72) + .037 * Activity.y;
    float angle = (t - .5) * (.34 + .045 * index);
    vec3 direction = cos(angle) * ray + sin(angle) * across;
    vec3 center = direction * (StarRadius - .003 + lift * arch)
            + side * (.018 * arch * sin(TAU * t + 3.0 * PlasmaPhase + index));
    alpha = arch * (.16 + .31 * peak(2.0 * TAU * t - 7.0 * PlasmaPhase + index));
    return center + edge * (.002 + .007 * arch) * (axis == 0.0 ? side : direction);
}

vec3 extractionPoint(float t, float index, float filament) {
    float phase = index * GOLDEN_ANGLE;
    float bow = max(0.0, sin(PI * t));
    float grade = smoothstep(2.0, 3.0, EngineeringTier);
    float bend = grade * .12 * sin(TAU * t * 2.0 - 8.0 * PlasmaPhase + phase);
    float angle = portAngle(index) + bow * (.48 + bend + .13 * sin(8.0 * PlasmaPhase + phase - t * 3.0))
            - .11 * (1.0 - t) + filament * (.24 + .09 * grade) * bow;
    float side = mod(index, 2.0) == 0.0 ? 1.0 : -1.0;
    float coherence = smoothstep(3.0, 4.0, EngineeringTier);
    float y = bow * side * (.138 + .050 * sin(11.0 * PlasmaPhase + phase - t * 3.4) - filament * .084)
            * (1.0 - .45 * coherence * t);
    float inlet = sersInlet(CollectorRadius, sersDeploy(sersCycle(int(index), Activity, Rig, Wave, Nodes, EngineeringTier)));
    float throat = t * (.68 + .32 * t);
    return radial(angle) * mix(StarRadius, inlet, throat) + UP * y;
}

vec3 extraction(float t, float index, float edge, float axis, float filament, out float alpha, out vec3 tint) {
    vec3 center = extractionPoint(t, index, filament);
    vec3 tangent = normalize(extractionPoint(min(1.0, t + .008), index, filament)
            - extractionPoint(max(0.0, t - .008), index, filament));
    vec3 lateral = normalize(cross(UP, tangent));
    vec3 across = axis == 0.0 ? cross(tangent, lateral) : lateral;
    float bow = max(0.0, sin(PI * t));
    // The coordinate gradient shrinks towards the intake, accelerating each packet in local space.
    float wave = signal(TAU * 1.8 * log(1.0 + 1.8 * t) + index * GOLDEN_ANGLE, 24.0 * Energy.x + 9.0 * PlasmaPhase);
    float packet = wave * wave * wave;
    float width = mix(.012, .003, t) + (.010 + .006 * packet) * bow;
    width *= (1.0 + .32 * Activity.y) * (.84 + .24 * peak(index * GOLDEN_ANGLE));
    if (filament > 0.0) width *= .26;
    alpha = captureWake(index) * (.74 + .26 * bow) * (.61 + .36 * packet);
    alpha *= 1.0 - smoothstep(.15, .95, Rig.z + .45 * (1.0 - t));
    if (filament > 0.0) alpha *= .40;
    tint = filament > 0.0 ? stellarEnergy(EngineeringTier) : mix(GOLD, WHITE, .08 + .69 * packet);
    if (abs(edge) > .5) tint = stellarEnergy(EngineeringTier);
    return mat3(Ring0) * (center + edge * width * across);
}

vec3 transport(float t, int index, float edge, float axis, out float alpha, out vec3 tint) {
    int ring = index / 4;
    float lane = float(ring);
    // Pulse phase rolls outward from the collectors, with the fixed outer pickup at positive X.
    float phase = trackPhase();
    float sense = (ring % 2 == 0) ? 1.0 : -1.0;
    float length = enabled(16) ? .42 + .23 * ringWake(ring) + .24 * Activity.y : .17;
    float angle = sense * (phase - length * t) - .63 * lane + TAU * float(index % 4) * .25;
    float front = smoothstep(0.0, .14, t);
    float tail = 1.0 - t;
    float packet = signal((1.0 + Activity.y) * PI * t + lane * .6, 8.0 * Energy.x + PlasmaPhase);
    float width = RingWidth[ring] * (.052 + .011 * Activity.y);
    vec3 point = radial(angle) * (RingRadius[ring] + edge * width)
            + UP * ((axis * 2.0 - 1.0) * RingHeight[ring] * .159);
    alpha = front * tail * (.22 + .63 * ringWake(ring)) * (ring == 3 ? .88 : ring == 0 ? 1.0 : .53);
    alpha *= max(Rig.w * .085, max(Rig.x * .6, Activity.x))
            * (1.0 - .70 * Activity.z * peak(22.0 * PlasmaPhase + lane * 2.0)) * (.73 + .27 * Energy.y);
    tint = mix(stellarEnergy(EngineeringTier), GOLD, ringWake(ring) * packet * (ring == 3 ? .82 : ring == 0 ? .73 : .18));
    return ringRotation(ring) * point;
}

vec3 collectorSeal(float t, float index, float edge, out float alpha, out vec3 tint) {
    float angle = portAngle(index);
    vec3 ray = radial(angle);
    vec3 side = cross(UP, ray);
    float sweep = t * TAU;
    float charge = peak(4.0 * PlasmaPhase - angle + .7);
    float cycle = sersCycle(int(index), Activity, Rig, Wave, Nodes, EngineeringTier);
    float lock = smoothstep(.12, .67, cycle);
    float radius = .011 + lock * (.003 + .005 * peak(10.0 * PlasmaPhase - index));
    float pulse = mix(pow(peak(sweep - 11.0 * PlasmaPhase + index), 2.0),
            pow(peak(sweep - 19.0 * PlasmaPhase + index), 2.0), Activity.y);
    float wake = captureWake(index);
    alpha = lock * .16 + wake * (.16 + .43 * pulse);
    alpha *= 1.0 - .66 * Activity.z * peak(27.0 * PlasmaPhase + index * 2.0);
    tint = mix(stellarEnergy(EngineeringTier), WHITE, charge * wake * .41);
    return mat3(Ring0) * (ray * (sersInlet(CollectorRadius, sersDeploy(cycle)) - .002) + (UP * cos(sweep) + side * sin(sweep))
            * (radius + edge * (.0011 + wake * .0011)));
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

vec3 mote(float t, float index, float edge, float axis, out float alpha) {
    float age = fract(7.0 * Energy.x / TAU + PlasmaPhase / TAU + index * .137);
    float port = mod(index, 12.0);
    float along = pow(age, 1.48);
    vec3 a = extractionPoint(along, port, 0.0);
    vec3 b = extractionPoint(min(1.0, along + .015), port, 0.0);
    vec3 from = extractionPoint(max(0.0, along - .010), port, 0.0);
    vec3 across = axis == 0.0 ? UP : normalize(cross(UP, b - from));
    alpha = smoothstep(.02, .15, age) * (1.0 - smoothstep(.49, .88, age))
            * (.13 + .24 * Activity.y) * captureWake(port)
            * smoothstep(1.0 + index / 8.0, 2.0 + index / 8.0, Detail.x);
    return mat3(Ring0) * (mix(a, b, t) + edge * .0021 * across);
}

vec3 calibration(float t, int index, float edge, out float alpha, out vec3 tint) {
    int ring = index / 6;
    int node = index % 6;
    float lane = float(ring);
    float step = float(node) / 6.0;
    float angle = TAU * step + (t - .5) * (node == 0 ? .049 : .024);
    float scan = Activity.x * 3.4 - .22 * lane - step * .76;
    float check = smoothstep(0.0, .24, scan) * (1.0 - smoothstep(.27, .61, scan));
    float secure = (1.0 - smoothstep(.30, .67, Activity.x)) * (node == 0 ? .39 : .06);
    float warning = Activity.z * peak(7.0 * PlasmaPhase - step * TAU - lane);
    float scanPulse = pow(peak(step * TAU - 5.0 * PlasmaPhase - lane * .55), 9.0);
    alpha = max(check * .74, secure * max(Rig.w * .25, Activity.x)) * (1.0 - Activity.z)
            + warning * .51 + Rig.x * scanPulse * .63;
    tint = mix(mix(CYAN, GOLD, secure), vec3(1.0, .40, .14), Activity.z);
    return ringRotation(ring) * (radial(angle) * (RingRadius[ring] + .26 * RingWidth[ring] + edge * .005)
            + UP * .516 * RingHeight[ring]);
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

vec3 inletTransfer(float t, float index, float edge, out float alpha, out vec3 tint) {
    float gain = captureWake(index);
    float deploy = sersDeploy(sersCycle(int(index), Activity, Rig, Wave, Nodes, EngineeringTier));
    float reach = smoothstep(0.0, .66, t);
    float angle = portAngle(index) + .075 * smoothstep(.49, 1.0, t);
    float radius = mix(sersInlet(CollectorRadius, deploy), RingRadius.x, reach) + edge * .0027;
    float height = RingHeight.x * .161 * smoothstep(0.0, .41, t) + .044 * sin(PI * t);
    float coordinate = TAU * 1.8 * log(2.8) + TAU * .56 * t + index * GOLDEN_ANGLE;
    float arrival = pow(signal(coordinate, 24.0 * Energy.x + 9.0 * PlasmaPhase), 3.0);
    alpha = gain * (.14 + .70 * arrival) * (1.0 - smoothstep(.76, 1.0, t));
    tint = mix(GOLD, CYAN, t);
    return mat3(Ring0) * (radial(angle) * radius + UP * height);
}

void main() {
    int family = int(UV0.x);
    float t = Position.x, index = Position.y, edge = Position.z, axis = UV0.y;
    float alpha = 0.0;
    vec3 tint = BLUE_WHITE;
    vec3 point = vec3(0.0);
    if (family == 0 && Visibility.y > 0.0) {
        point = prominence(t, index, edge, axis, alpha);
    } else if (family == 9 && enabled(4) && Visibility.y > 0.0) {
        point = axisFlow(t, int(index), edge, alpha, tint);
    } else if (family == 10 && enabled(2) && Visibility.y > 0.0 && (Rig.x > .01 || Rig.y > .35)) {
        point = fieldContour(t, int(index), edge, alpha, tint);
    } else if (family == 11 && enabled(2) && Visibility.y > 0.0 && Wave.x < 1.0) {
        point = gravityWave(t, index, edge, alpha, tint);
    } else if (Visibility.w > 0.0) {
        if (family == 1 && ringVisible(0) && captureWake(index) > 0.0) {
            point = extraction(t, index, edge, axis, 0.0, alpha, tint);
        } else if (family == 2 && ringVisible(int(index) / 4)) {
            point = transport(t, int(index), edge, axis, alpha, tint);
        } else if (family == 3 && ringVisible(0) && captureWake(index) > 0.0) {
            point = extraction(t, index, edge, axis, 1.0, alpha, tint);
        } else if (family == 4 && ringVisible(0)) {
            point = collectorSeal(t, index, edge, alpha, tint);
        } else if (family == 5 && Visibility.z > 0.0 && (index < 2.0 || index > 3.0 || Activity.w > 0.0)) {
            point = controlFlow(t, int(index), edge, alpha, tint);
        } else if (family == 6 && enabled(2) && (Activity.x > .55 || Activity.z > .01)
                && ringVisible(0) && ringVisible(int(index) / 2 + 1)) {
            point = fieldCoupling(t, index, edge, alpha, tint);
        } else if (family == 7 && enabled(8) && Visibility.y > 0.0) {
            point = mote(t, index, edge, axis, alpha);
        } else if (family == 8 && enabled(1) && ringVisible(int(index) / 6)) {
            point = calibration(t, int(index), edge, alpha, tint);
        } else if (family == 12 && ringVisible(0) && captureWake(index) > .001) {
            point = inletTransfer(t, index, edge, alpha, tint);
        }
    }
    // Keep zero-gain vertices on their path, including the ends of a feathered strip.
    gl_Position = ProjMat * ModelViewMat * vec4(point, 1.0);
    if (family >= 2 && Activity.z < .5) {
        vec3 spectrum = EngineeringTier >= 4.0 ? vec3(1.0, .84, .56)
                        : EngineeringTier >= 3.0 ? vec3(.71, .43, 1.0)
                        : vec3(.32, .87, 1.0);
        float engineered = step(2.0, EngineeringTier) * (.22 + .28 * Activity.x);
        tint = mix(tint, spectrum, engineered);
    }
    vertexColor = vec4(tint, Color.a * clamp(alpha, 0.0, 1.0));
    vertexDistance = fog_distance(ModelViewMat, point, FogShape);
    ribbonEdge = edge;
}
