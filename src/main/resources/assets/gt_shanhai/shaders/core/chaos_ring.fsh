#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform int CompatibilityDepth;
uniform vec4 CopyRect;
uniform sampler2D SceneDepth;

uniform vec4 Rail; // Time, stage intensity, receipt demand, detail.
uniform int Mode;
uniform int LinearTarget;
in vec2 track;
in vec3 sitePosition;
flat in int panelTransfer;
out vec4 fragColor;

float packet(float p, float width) {
    float d = abs(fract(p + 0.5) - 0.5);
    float footprint = fwidth(p);
    float aa = min(.24, .5 * footprint + .004);
    float local = 1.0 - smoothstep(width - aa, width + aa, d);
    return mix(local, 2.0 * width, smoothstep(.18, .9, footprint));
}

float clockCycle(float rate) {
    return fract(Rail.x * floor(rate * 18000.0 + 0.5) / 18000.0);
}

void main() {
    if (CompatibilityDepth != 0 && pocketDepthHole(SceneDepth, gl_FragCoord.xy, CopyRect, gl_FragCoord.z)) discard;
    if (Mode == 3) {
        int flags = int(track.y + .5);
        bool frame = (flags & 1) != 0;
        bool powered = panelTransfer != 0;
        float panel = float((flags & 2047) / 64);
        int axis = (flags / 16) & 3;
        vec2 plane = axis == 0 ? sitePosition.zy : axis == 1 ? sitePosition.xz : sitePosition.xy;
        vec2 xy = abs(fract(plane + .5) - .5);
        vec2 aa = min(vec2(.09), fwidth(plane) * .55 + .003);
        float arrival = track.x * .055 + panel * .173;
        float scan = powered ? packet(arrival + clockCycle(.145), .080) : 0.0;
        float echo = powered && Rail.w < 2.0 ? packet(arrival - clockCycle(.095) + .31, .045) : 0.0;
        if ((flags & 2048) != 0) {
            float side = (flags & 8192) != 0 ? -1.0 : 1.0;
            float height = clamp((fract(side * sitePosition[axis] - .5) - .002) / .32, 0.0, 1.0);
            float across = (flags & 4096) != 0 ? xy.y : xy.x;
            float rim = 1.0 - smoothstep(.008, .047, abs(across - (.060 + .11 * height)));
            float body = 1.0 - smoothstep(.04, .23, across);
            float active = powered ? max(scan, .48 * echo) : .05;
            float flux = active * (.08 * body * height + .35 * rim) * (.25 + .75 * sqrt(height));
            // Isolated panels show the standing local constraint only. A moving carrier marks a connected span.
            if (powered && Rail.w < 3.0) flux += scan * .28 * body * packet(track.x * .27 + clockCycle(.48), .13);
            vec3 fieldColor = powered ? vec3(.99,.72,.37) : vec3(.26,.68,.83);
            fragColor = vec4(chaosEmission(Rail.y * fieldColor * flux, LinearTarget), 1.0);
            return;
        }
        float wave;
        if (frame) {
            int links = (flags / 4) & 3;
            vec2 rail = 1.0 - smoothstep(vec2(.085) - aa, vec2(.085) + aa, xy);
            float strut = max((links & 1) != 0 ? rail.y : 0.0, (links & 2) != 0 ? rail.x : 0.0);
            float joint = 1.0 - smoothstep(.095, .17, max(xy.x, xy.y));
            wave = (.006 + .17 * scan + .055 * echo) * max(strut, joint);
        } else {
            float inset = max(xy.x, xy.y);
            float wire = 1.0 - smoothstep(.012, .045 + max(aa.x, aa.y), abs(inset - .36));
            float front = powered ? packet(arrival + clockCycle(.145) + .025, .018) : 0.0;
            wave = (.004 + .060 * scan + .019 * echo) * wire
                    + .023 * front * (1.0 - smoothstep(.33, .46, inset));
        }
        vec3 tint = powered ? vec3(.91, .55, .21) : vec3(.21, .49, .64);
        tint = mix(tint, powered ? vec3(1.0,.85,.57) : vec3(.61,.79,.92), frame ? .60 : scan * .26);
        fragColor = vec4(chaosEmission(Rail.y * tint * wave, LinearTarget), 1.0);
        return;
    }
    if (track.y < 0.0) {
        float address = track.x * 8.0;
        float ping = packet(address - clockCycle(Mode == 0 ? .14 : Mode == 1 ? .81 : .23), .17);
        vec3 tint = Mode == 0 ? vec3(.53,.48,.92) : Mode == 1 ? vec3(.08,.62,.87) : vec3(.96,.62,.30);
        float flux = (.06 + (.30 + .35 * Rail.z) * ping) * (track.y < -1.5 ? .51 : 1.0);
        fragColor = vec4(chaosEmission(tint * flux * Rail.y, LinearTarget), 1.0);
        return;
    }
    float lane = floor(track.y * 0.5);
    float u = (track.y - 2.0 * lane) * 2.0 - 1.0;
    float s = track.x;
    float edge = 1.0 - smoothstep(.76, .995, abs(u));
    float spine = exp(-u * u * (Mode == 2 ? 3.3 : 6.0));
    float longFlow;
    float pulses;
    float grit;
    float structure;
    vec3 tint;
    if (Mode == 0) {
        tint = mix(vec3(0.49, 0.41, 0.95), vec3(0.92, 0.94, 1.0), spine);
        float outgoing = packet(s / 104.0 - clockCycle(.052) + lane * .033 + .12 * u, .102);
        float incoming = packet(s / 104.0 + clockCycle(.052) - lane * .033 - .12 * u, .079);
        float reference = packet(s / 104.0, .027);
        longFlow = .20 + .34 * max(outgoing, incoming);
        pulses = .72 * outgoing + .53 * incoming + (1.22 + .40 * Rail.z) * outgoing * incoming;
        grit = packet(s / 3.25, .085);
        structure = packet(s / 13.0, .059) * smoothstep(.21, .44, abs(u)) * .55
                + grit * smoothstep(.56, .82, abs(u)) * .30 + reference * (.22 + .28 * outgoing);
    } else if (Mode == 1) {
        tint = mix(vec3(0.015, 0.30, 0.87), vec3(0.20, 0.85, 1.0), spine);
        float reverse = mod(lane, 2.0) * 2.0 - 1.0;
        float split = sin(6.2831853 * s / 39.0);
        float lanes = max(exp(-44.0 * pow(u - .43 - .17 * split, 2.0)), exp(-44.0 * pow(u + .43 + .17 * split, 2.0)));
        float direction = u > .0 ? reverse : -reverse;
        longFlow = .24 + .4 * lanes * (.46 + .54 * packet(s / 38.0 + clockCycle(.21) * direction, .27));
        float address = s / mix(25.0, 13.0, Rail.z) + clockCycle(.55 + lane * .09) * direction + .09 * split;
        float word = packet(address, .18) * (.38 + .62 * packet(address * 5.0, .28));
        pulses = 1.65 * lanes * word;
        grit = packet(s / 1.95 + clockCycle(1.18) * direction, .061);
        structure = lanes * (.18 + .22 * Rail.z) + .30 * packet(s / 39.0, .055) * edge;
    } else {
        tint = mix(vec3(0.82, 0.44, 0.15), vec3(1.0, 0.86, 0.68), spine);
        float exchange = packet(s / 58.0, .11);
        float bank = .5 + .5 * cos(6.2831853 * (atan(sitePosition.z, sitePosition.x) * 1.27324 - clockCycle(.069)));
        float wave = packet(s / 58.0 - clockCycle(.13) + .26 * abs(u) + lane * .09, .18);
        longFlow = .35 + .46 * wave + .28 * bank;
        pulses = .83 * wave + .75 * exchange * (.35 + .65 * Rail.z) * bank;
        grit = packet(s / 3.8 - clockCycle(0.86), 0.065);
        structure = (.14 + Rail.z * .25) * exchange * (1.0 - smoothstep(.16, .73, abs(u)));
    }
    float particulate = grit * (1.0 - smoothstep(0.9, 2.8, Rail.w))
            * (1.0 - smoothstep(0.13, 0.39, abs(u + 0.29)));
    float unresolved = smoothstep(.23, .95, fwidth(u));
    float carrier = Mode == 2 ? 0.21 : Mode == 1 ? 0.15 : 0.125;
    float field = (1.0 - smoothstep(.62, 1.0, abs(u))) * (.07 + .10 * longFlow);
    float flux = Rail.y * edge * (carrier + (0.16 + 0.26 * spine) * longFlow
            + .29 * pulses * (Mode == 1 ? 1.0 : spine) + .16 * particulate + structure + field);
    flux = mix(flux, Rail.y * edge * (carrier + .16 * longFlow), unresolved * .63);
    fragColor = vec4(chaosEmission(tint * flux, LinearTarget), 1.0);
}
