#version 150
#moj_import <fog.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>
#moj_import <gt_shanhai:stellar_material.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat, ProjMat, Ring0, Ring1, Ring2, Ring3;
uniform vec4 RingRadius, RingWidth, RingHeight, Activity, Rig, Wave, Nodes;
uniform vec4 Config; // plasma phase, detail, visible ring bits, integrated drive phase
uniform vec4 RingOrigins;
uniform vec3 Mount;
uniform vec3 MaterialTimeline;
uniform float MetricScale;
uniform float PanelPass;
uniform int FogShape;

out vec2 materialPoint;
out float vertexDistance;
out vec3 localPosition;
out vec3 localView;
flat out vec4 material; // finish, face, sampled grade, emitted gain
flat out vec4 optic;    // bay ID, warning, upgrade scan, inspection plate
flat out vec2 animationRing;

mat3 ringFrame(int ring) {
    if (ring == 0) return mat3(Ring0);
    if (ring == 1) return mat3(Ring1);
    if (ring == 2) return mat3(Ring2);
    return mat3(Ring3);
}

int panelRing(int slot) {
    int mask = int(Config.z);
    for (int ring = 0; ring < 4; ++ring) {
        if ((mask & (1 << ring)) != 0) {
            if (slot == 0) return ring;
            --slot;
        }
    }
    return 0;
}

void main() {
    int motion = int(UV0.x), index = gl_InstanceID;
    int finish = int(round(Color.r * 255.0)), gate = int(round(Color.g * 255.0));
    bool panel = PanelPass > .5;
    int ring = panel ? panelRing(index / 15) : 0;
    int bay = panel ? index % 15 : sersBay(index);
    int count = ring == 3 ? 15 : 12;
    bool visible = (int(Config.z) & (1 << ring)) != 0 && bay < count;
    float angle = panel ? SERS_TAU * (float(bay) + .05) / float(count) : sersAngle(index, Mount.xy);
    float delay = stellarRingDelay(fract(angle / SERS_TAU), RingOrigins[ring], ring);
    float rebuild = smoothstep(delay + 10.0, delay + 51.0, MaterialTimeline.z);
    float tier = mix(MaterialTimeline.x, MaterialTimeline.y, rebuild);
    float assembly = gate == 1 ? 1.0 : smoothstep(float(gate) - .58, float(gate), tier);
    visible = visible && assembly > .001;
    float upgrade = (1.0 - smoothstep(4.0, 14.0, abs(MaterialTimeline.z - delay - 21.0)))
            * step(.02, abs(MaterialTimeline.y - MaterialTimeline.x));
    vec3 direction = vec3(cos(angle), 0.0, sin(angle)), tangent = vec3(-direction.z, 0.0, direction.x);
    vec3 local = Position, point;
    float gain = 0.0, warning = 0.0;
    if (panel) {
        float sector = SERS_TAU / float(count);
        local.y = mix(sign(local.y) * .487, local.y, assembly);
        local.z *= RingRadius[ring] * sector;
        point = direction * (RingRadius[ring] + local.x * RingWidth[ring])
                + tangent * local.z + vec3(0.0, local.y * RingHeight[ring], 0.0);
        float azimuth = angle - Config.x * (4.0 + float(ring));
        float scan = max(Rig.x, 4.0 * Activity.x * (1.0 - Activity.x));
        float pulse = pow(.5 + .5 * cos(azimuth * 3.0), 5.0);
        gain = .13 * Rig.w + scan * pow(.5 + .5 * cos(azimuth), 18.0) + Activity.x * (.20 + .8 * pulse);
        warning = Activity.z * pow(.5 + .5 * cos(5.0 * azimuth), 6.0);
        local.xy *= vec2(RingWidth[ring], RingHeight[ring]);
    } else {
        float cycle = sersCycle(index, Activity, Rig, Wave, Nodes, tier);
        float deploy = sersDeploy(cycle);
        float hand = motion == 1 ? -1.0 : 1.0;
        if (motion == 1 || motion == 2) {
            // Unlock the side catches, then swing the forks around their mounting pins.
            float hinge = hand * (.02 + .005 * smoothstep(.03, .25, cycle));
            mat2 swing = mat2(cos(deploy), -hand * sin(deploy), hand * sin(deploy), cos(deploy));
            local.xz = swing * (local.xz - vec2(.011, hand * .020)) + vec2(.011, hinge);
        } else if (motion == 3) {
            local.x = mix(.013, local.x, assembly) + SERS_EXTENSION * deploy;
            local.z *= 1.0 + .25 * deploy;
        }
        point = direction * (Mount.z - local.x) + tangent * local.z + vec3(0.0, local.y, 0.0);
        float focus = sersFlux(cycle, Activity, Rig, Wave);
        float arrival = sersArrival(float(index), Config.w, Config.x);
        gain = max(.09 * Rig.w, cycle * .18 + focus * (.34 + .48 * arrival));
        warning = sersFault(index, Wave.z) ? sersWarning(Config.x) : Activity.z * .48;
    }
    vec3 world = ringFrame(ring) * point;
    gl_Position = visible ? ProjMat * ModelViewMat * vec4(world, 1.0) : vec4(2.0, 2.0, 2.0, 1.0);
    vertexDistance = fog_distance(ModelViewMat, world, FogShape);
    localPosition = world;
    localView = -transpose(mat3(ModelViewMat)) * (ModelViewMat * vec4(world, 1.0)).xyz;
    // Use the component's local manufactured axes for its finish. The pivots never shear the pixel grid.
    vec3 facePoint = panel ? local : Position;
    int face = int(UV0.y);
    vec2 plane = face < 2 ? vec2(facePoint.z, -facePoint.y)
            : face < 4 ? facePoint.zx : vec2(facePoint.x, -facePoint.y);
    materialPoint = plane * MetricScale + .5;
    material = vec4(float(finish), float(face), tier, gain);
    animationRing = vec2(fract(angle / SERS_TAU), SERS_TAU * RingRadius[ring] * MetricScale * 2.0);
    optic = vec4(float((ring + 1) * 16 + bay + 1), warning, upgrade,
            panel && finish == 1 && gate == 1 ? smoothstep(.25, 1.2, Config.y) : 0.0);
}
