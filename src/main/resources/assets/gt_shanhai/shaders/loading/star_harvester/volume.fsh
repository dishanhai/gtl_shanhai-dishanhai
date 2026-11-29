#version 150
#include "shared.glsl"
in vec2 uv;
out vec4 color;
uniform sampler2D uDepth;
uniform mat3 uCollector;
uniform vec2 uCollectorPort;
uniform int uPorts;
uniform int uSamples;
uniform ivec3 uVolumeLayers; // Corona, field, transport.
uniform vec4 uActivity;
uniform float uIgnition;

vec3 plasma(vec3 p, float r, float stepSize) {
    vec3 flux = vec3(0);
    if (uVolumeLayers.x > 0 && r >= uStarRadius && r <= uStarRadius + .24) {
        float altitude = r - uStarRadius;
        vec3 n = p / r;
        float drift = sin(9.0 * uPhase);
        float turbulence = noise3(n * 8.0 + vec3(drift * .26, .32 * cos(7.0*uPhase), .3));
        float strand = noise3(n * vec3(15.0, 6.0, 15.0) + vec3(drift * .26,2,5.1));
        float streamer = pow(.20 + .50 * turbulence + .30 * strand, 4.0);
        float scaleHeight = .022 + .045 * streamer + .018 * uActivity.z;
        float confinement = exp(-altitude / scaleHeight);
        float temperature = exp(-altitude * 9.0);
        vec3 emission = mix(uStellarLight * vec3(.29,.49,.85), uStellarLight, temperature);
        float latitude = asin(clamp(n.y, -1.0, 1.0));
        float longitude = atan(n.z, n.x + 1e-7);
        float arch = uStarRadius + (.014 + .048 * cos(latitude * 6.0) * cos(latitude * 6.0));
        float prominence = exp(-abs(r - arch) / max(.005, stepSize*.60)) *
            pow(max(0.0, cos(5.0 * longitude - 17.0*uPhase)), 13.0) *
            exp(-14.0 * abs(latitude + .24)) * (.24 + 2.0 * uActivity.w);
        if (uVolumeLayers.x < 2) prominence *= .38;
        flux += emission * uIgnition * (confinement * (.65 + streamer * 5.6) + prominence * 4.0);
    }
    if ((uVolumeLayers.y > 0 || uVolumeLayers.z > 0) && r > uStarRadius * .95 && r < uCollectorPort.x + .16) {
        vec3 q = transpose(uCollector) * p;
        float radial = length(q.xz);
        float theta = atan(q.z, q.x + 1e-8);
        float origin = uStarRadius * .91;
        float span = max(.035, uCollectorPort.x - origin);
        float t = clamp((radial - origin) / span, 0.0, 1.0);
        float mask = smoothstep(origin - .02, origin, radial) *
                     (1.0 - smoothstep(uCollectorPort.x, uCollectorPort.x + .012, radial));
        float curving = -.32 * (1.0 - t) * (1.0 - t);
        float phase = (theta - uCollectorPort.y - curving) * float(uPorts) / TAU;
        float separation = (fract(phase + .5) - .5) * TAU * radial / float(uPorts);
        float arch = .065 * sin(t * 3.141593) + .105 * (1.0 - t);
        float height = abs(q.y) - arch;
        height -= .015 * uActivity.w * sin(theta * 9.0 + 3.0 * uFlowPhase) * sin(t * 3.141593);
        float distanceToLine = length(vec2(separation, height));
        float width = max(.006 + .005 * uActivity.z, stepSize * .56);
        float tube = exp(-2.0 * distanceToLine / width) * mask;
        if (uVolumeLayers.y > 0) {
            float glow = exp(-2.4 * distanceToLine / (2.2 * width)) * mask;
            flux += vec3(.10, .62, 1.36) * uActivity.y * (4.9 * tube + 1.05 * glow);
            if (uVolumeLayers.y >= 3) {
                float secondary = length(vec2(separation + .012 * sin(t * TAU), abs(q.y) - arch * 1.42));
                flux += vec3(.27,.31,1.2) * uActivity.y * exp(-2.2 * secondary / width) * 1.8 * mask;
            }
        }
        if (uVolumeLayers.z > 0) {
            // Phase increases toward the port. Increasing the path derivative slows the flow near the extractor.
            float travel = (t * (1.3 + 1.15 * t)) * TAU;
            float packetPhase = travel - uFlowPhase + floor(phase + .5) * 2.39996;
            float packet = pow(.5 + .5 * cos(packetPhase), 5.0);
            if (uVolumeLayers.z >= 2) packet += .23 * pow(.5 + .5 * cos(2.0 * packetPhase - 2.1), 9.0);
            float core = exp(-3.2 * distanceToLine / width);
            float filaments = uVolumeLayers.z >= 3 ? .22 * noise3(p * 49.0 + .22 * cos(uFlowPhase)) : 0.0;
            flux += vec3(1.9, .72, .17) * (tube * (1.0 + filaments) + 2.5 * core * packet * mask) * uActivity.z * 7.5;
        }
    }
    return flux;
}

void main() {
    vec3 ray = viewRay(uv);
    float depth = texture(uDepth, uv).r;
    float distanceToSurface = depth * DEPTH_RANGE / max(.1, dot(ray, uCamera[2]));
    vec2 interval = sphere(uEye, ray, max(uStarRadius + .24, uCollectorPort.x + .16));
    float near = max(0.0, interval.x);
    float far = min(interval.y, distanceToSurface);
    color = vec4(0,0,0,depth);
    if (far <= near) return;
    int count = min(uSamples, max(4, int(ceil((far - near) * float(uSamples) * .94))));
    float stepSize = (far - near) / float(count);
    float transmittance = 1.0;
    for (int i = 0; i < 40; ++i) {
        if (i >= count || transmittance < .035) break;
        vec3 p = uEye + ray * (near + (float(i) + .5) * stepSize);
        vec3 emission = plasma(p, length(p), stepSize);
        color.rgb += emission * stepSize * transmittance;
        transmittance *= exp(-.32 * max(max(emission.r, emission.g), emission.b) * stepSize);
    }
}
