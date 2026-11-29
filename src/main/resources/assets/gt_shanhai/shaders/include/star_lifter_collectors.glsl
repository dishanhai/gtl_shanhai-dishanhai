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
float sersInlet(float baseRadius, float deploy) { return baseRadius - .014 - .035 * deploy; }

float sersFlow(int index, vec4 activity, vec4 rig, vec4 wave, vec4 nodes, float tier) {
    float focused = smoothstep(.74, .99, sersCycle(index, activity, rig, wave, nodes, tier));
    float reserve = smoothstep(0.0, .18, wave.w);
    return focused * reserve * (1.0 - .74 * rig.z) * (.60 + .40 * activity.y);
}
