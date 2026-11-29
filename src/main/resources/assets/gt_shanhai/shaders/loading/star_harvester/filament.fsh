#version 150
#include "shared.glsl"
in float edge;
in float along;
in float depth;
flat in float kind;
flat in int thread;
flat in float seed;
uniform vec4 uActivity;
uniform ivec2 uDetail;
uniform float uIgnition;
out vec4 color;

void main() {
    float body = 1.0 - smoothstep(.05, .49, abs(edge));
    float fringe = pow(max(0.0, 1.0 - abs(edge)), 2.45);
    float end = smoothstep(0.0, .09, along) * (1.0 - smoothstep(.985, 1.0, along));
    float travel = TAU * along * (1.05 + .90 * along);
    float packet = pow(.5 + .5 * cos(travel - uFlowPhase + seed), 8.0);
    gl_FragDepth = depth;
    if (kind > 1.5) {
        float impulse = pow(.5 + .5 * cos(20.0 * uPhase + seed), 3.0);
        float thermal = (.19 + .63 * impulse) * (.26 + .74 * uActivity.z + .32 * uActivity.w);
        vec3 light = mix(vec3(.29,.61,1.14), vec3(1.45,.54,.18), .52 * impulse);
        color = vec4(light * thermal * uIgnition * end * (body + .38 * fringe), 0);
        return;
    }
    float threadWeight = thread == 0 ? 1.0 : .35;
    float guide = (.18 + .52 * packet) * threadWeight * uActivity.y;
    float matter = (.09 + 1.55 * packet) * threadWeight * uActivity.z;
    if (kind > .5) {
        guide *= .62;
        matter *= .48;
    }
    if (uDetail.x == 0) guide = 0.0;
    if (uDetail.y == 0) matter = 0.0;
    vec3 magnetic = vec3(.065, .43, .94) * guide * (body + .36 * fringe);
    vec3 plasma = mix(vec3(.99,.27,.055), vec3(1.28,.86,.39), packet) * matter *
                  (.75 * body + .57 * fringe);
    color = vec4((magnetic + plasma) * end, 0);
}
