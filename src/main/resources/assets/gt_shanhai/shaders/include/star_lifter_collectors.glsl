const float SERS_TAU = 6.28318530718;

int sersBay(int index) {
    // The controller energizes balanced triplets instead of loading adjacent bearings.
    int bank = index / 3;
    return 4 * (index % 3) + (bank == 0 ? 0 : bank == 1 ? 2 : bank == 2 ? 1 : 3);
}

float sersAngle(int index, vec2 mount) {
    return mount.x + mount.y * float(sersBay(index));
}

bool sersFault(int index, float flags) {
    return (int(flags) & (1 << sersBay(index))) != 0;
}

float sersDemand(int index, float load, float tier) {
    float bank = float(index / 3);
    float readiness = bank < .5 ? 1.0 : smoothstep(.13 + bank * .165, .29 + bank * .165, load);
    return readiness * smoothstep(bank + .6, bank + 1.0, tier);
}

float sersAvailability(int index, float faults, vec4 nodes) {
    int bay = sersBay(index);
    int encoded = int(nodes[bay / 4]);
    float anchor = float((encoded >> ((bay % 4) * 5)) & 31) / 31.0;
    return mix(anchor, sersFault(index, faults) ? 0.0 : 1.0, nodes.w);
}

float sersCycle(int index, vec4 activity, vec4 rig, vec4 wave, vec4 nodes, float tier) {
    float slot = float(index);
    float stage = smoothstep(.17 + slot * .018, .82 + slot * .012, activity.x);
    float charge = max(stage * sersDemand(index, activity.y, tier), rig.x * .42 * (index < 3 ? 1.0 : 0.0));
    return clamp(charge * (1.0 - .85 * activity.z), 0.0, 1.0) * sersAvailability(index, wave.z, nodes);
}

float sersDeploy(float cycle) { return smoothstep(.22, .79, cycle); }
const float SERS_EXTENSION = .027;

float sersInlet(float baseRadius, float cycle, vec2 inlet) {
    return baseRadius - inlet.x - inlet.y * SERS_EXTENSION * sersDeploy(cycle);
}

float sersFlux(float cycle, vec4 activity, vec4 rig, vec4 wave) {
    float focused = smoothstep(.74, .99, cycle);
    float reserve = smoothstep(0.0, .18, wave.w);
    return focused * reserve * (1.0 - .74 * rig.z) * (.60 + .40 * activity.y);
}

float sersFlow(int index, vec4 activity, vec4 rig, vec4 wave, vec4 nodes, float tier) {
    return sersFlux(sersCycle(index, activity, rig, wave, nodes, tier), activity, rig, wave);
}

// Unwrapped turns interpolate across a ribbon segment. Integer harmonics keep both clocks seamless.
float sersPacketClock(float index, float drive, float plasma) {
    return (14.0 * drive + 8.0 * plasma) / SERS_TAU - .381966 * index;
}

const float SERS_TRANSIT = .85;

float sersPacket(float turns) {
    float age = fract(turns + .25) - .25;
    return smoothstep(-.075, 0.0, age) * (1.0 - smoothstep(.015, .36, age));
}

float sersArrival(float index, float drive, float plasma) {
    return sersPacket(sersPacketClock(index, drive, plasma) - SERS_TRANSIT);
}

float sersWarning(float plasma) {
    return .81 + .18 * cos(36.0 * plasma);
}
