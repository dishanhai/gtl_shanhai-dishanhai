// Coordinates are the same 16 texels used by the base artwork and the emission atlas.
ivec2 stellarPixel(vec2 uv) {
    return ivec2(clamp(floor(uv * 16.0), vec2(0.0), vec2(15.0)));
}

float stellarSteps(float value) {
    return floor(clamp(value, 0.0, 1.0) * 5.0 + .5) / 5.0;
}

float stellarSweep(float time, float coordinate, float width) {
    return 1.0 - smoothstep(width * .25, width, abs(fract(time - coordinate + .5) - .5));
}

float stellarTravel(float coordinate, float period, vec2 ring) {
    return ring.y > 0.0 ? ring.x * max(1.0, round(ring.y / period)) : coordinate / period;
}

float stellarReveal(ivec2 pixel, float progress) {
    // Four interleaved pixel groups, led by contiguous rows from the top of the face.
    int column = pixel.x, row = pixel.y;
    int group = ((column & 1) ^ (row & 1)) * 2 + (row & 1);
    int rank = (row >> 1) * 8 + group * 2 + ((column >> 1) & 1);
    return step((float(rank) + .5) / 64.0, progress);
}

// RGB classifies individual texels as flow, node or machine state. Alpha is coverage.
// Route phase is shared, while functional faces introduce short, ordered delays.
float stellarNetwork(int role, float tier, ivec2 pixel, vec4 mask, float travel, vec2 ring,
                     vec4 motion, vec4 options, vec4 state) {
    float delay = role == 6 ? 0.0 : role == 5 || role == 11 ? .12 : role == 4 ? .24
            : role == 3 || role == 18 ? .40 : .56;
    float route = stellarTravel(travel, 16.0, ring);
    float pulse;
    if (tier < 2.5) {
        pulse = stellarSweep(motion.x, route + delay, .27);
    } else if (tier < 3.5) {
        bool returnLane = pixel.y >= 8;
        float lane = returnLane ? -motion.x + .5 : motion.x;
        pulse = stellarSweep(lane, route + delay, .23);
    } else {
        float phase = fract(motion.x - route - delay);
        float hop = floor(phase * 4.0);
        int anchor = (pixel.x / 3 + pixel.y / 3) & 3;
        pulse = options.z > 2.5 && options.w > .5
                ? (int(hop) == anchor ? 1.0 : .08)
                : float(hop < 1.0);
        // Short interference near the collector aperture and locally distributed core nodes.
        if (options.z > 2.5 && options.w > .5 && (role == 6 || role == 7 || role == 8 || role == 12)) {
            pulse *= mix(.50, 1.0, float(((pixel.x + pixel.y + int(floor(motion.y * 2.0))) & 3) != 0));
        }
    }
    float drive = motion.z * (1.0 - options.y);
    float focus = role == 6 || role == 7 || role == 12 ? 1.0 : .67;
    float active = drive * focus * (.14 + (.47 + .18 * motion.w) * stellarSteps(pulse));
    float scan = state.x * stellarSweep(motion.y / 1.5, route + delay + float(pixel.y) / 48.0, .24);
    float standby = state.z * (.80 + .20 * cos(TAU * motion.y / 4.0));
    float warning = options.y * (.24 + .32 * step(1.0, mod(floor(motion.y * 2.0), 2.0)));
    float flow = active + state.y * .15 * pulse;
    float node = active * .74 + .26 * scan;
    float status = max(standby, max(warning, .70 * scan)) + .29 * drive;
    return min(.80, max(mask.r * flow, max(mask.g * node, mask.b * status))) * mask.a;
}

float stellarSampleSignal(int role, float tier, ivec2 pixel, float path, float travel, vec2 ring,
                          vec4 motion, vec4 options, vec4 state) {
    float local = float(pixel.x) / 16.0, row = float(pixel.y) / 16.0;
    float time = motion.y;
    float operating = motion.z * (1.0 - options.y);
    float scan = state.x * stellarSweep(time / 1.5, stellarTravel(travel, 28.0, ring) + row * .18, .18);
    float pace = motion.x;
    float center = abs(local - .5) + abs(row - .5);
    float period = tier < 1.5 ? 6.0 : tier < 2.5 ? 8.0 : tier < 3.5 ? 9.0 : 12.0;
    float route = stellarTravel(travel, period, ring);
    bool enhanced = options.z > 1.5;
    float pulse;
    if (tier < 1.5) {
        pulse = role == 12
                ? max(stellarSweep(time / 1.5, row, .21), .30 * stellarSweep(time / 4.0, local, .20))
                : stellarSweep(pace, route, .27);
    } else if (tier < 2.5) {
        float lane = step(8.0, float(pixel.x));
        pulse = max(stellarSweep(pace, route + lane * .31, .29),
                .62 * stellarSweep(time / 4.0, abs(local - .5) + .31 * row, .23));
    } else if (tier < 3.5) {
        float lane = float((pixel.x / 3 + pixel.y / 4) & 1);
        float packet = stellarSweep(pace, route + lane * .35, .31);
        float phase = stellarSweep(time / 6.0, stellarTravel(travel, 13.0, ring) + lane * .52, .26);
        pulse = mix(packet, max(.58 * packet, phase), step(2.5, options.z) * options.w);
    } else {
        float breathing = .48 + .52 * cos(TAU * (time / 12.0 + stellarTravel(travel, 72.0, ring)));
        float resonance = stellarSweep(time / 8.0, center * .42 + stellarTravel(travel, 24.0, ring), .36);
        float cluster = float((pixel.x / 2 + 2 * (pixel.y / 3)) % 5) / 5.0;
        float reorganize = stellarReveal(pixel, .5 + .5 * cos(TAU * (time / 9.0 + cluster)));
        float network = options.z > 3.5 ? max(breathing * resonance, .38 * reorganize) : breathing * resonance;
        pulse = max(.67 * stellarSweep(pace, route, .34), network);
    }
    if (enhanced && role == 3) pulse *= .45 + .55 * stellarSweep(time / 1.5, local + row * .2, .22);
    if (enhanced && role == 5) pulse = max(pulse * .54, stellarSweep(time / 4.0, center + route, .28));
    if (enhanced && role == 6) pulse = max(.28 * pulse, stellarSweep(time / 2.0, row * .65 + abs(local - .5) * .50 + route, .24));
    if (enhanced && role == 7) pulse = max(.25 * pulse, stellarSweep(time / 6.0, center * .72, .26));
    if (enhanced && role == 8) pulse = stellarSweep(pace, route - center * .55, .26);
    if (enhanced && role == 9) pulse = max(.47 * pulse, stellarSweep(time / 1.5, row, .20));
    if (enhanced && role == 10) pulse = stellarSweep(pace, route + center * .55, .27);
    if (enhanced && role == 11) pulse = max(.30 * pulse, stellarSweep(time / 4.0, row < .5 ? .25 : .75, .26));
    if (!enhanced) pulse = stellarSweep(time / 4.0, 0.0, .35) * .53;
    float warning = options.y * (.31 + .32 * step(1.0, mod(floor(time * 2.0), 2.0)));
    float standby = state.z * (.66 + .34 * cos(TAU * time / 4.0));
    float afterglow = .14 * state.y;
    float active = operating * (.31 + (.31 + .17 * motion.w) * stellarSteps(pulse));
    return path * min(.86, max(standby, max(active, max(afterglow, .72 * scan))) + warning);
}

float stellarPlateGlint(ivec2 pixel, float tier, float time, float position) {
    int x = pixel.x, y = pixel.y;
    bool patch = tier < 2.5 ? y == 2 && x >= 3 && x <= 9
            : tier < 3.5 ? y == 3 && x >= 9 && x <= 12
            : y == 2 && x >= 3 && x <= 6 || y == 10 && x >= 11 && x <= 13;
    float moment = stellarSweep(time / 12.0, position / 29.0 + float(x) * .035, .24);
    return patch ? stellarSteps(moment) * .18 : 0.0;
}
