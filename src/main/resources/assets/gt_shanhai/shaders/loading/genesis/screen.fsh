#version 150

uniform sampler2D Scene;
uniform vec4 Frame;   // viewport origin and physical dimensions
uniform vec4 Stage;   // physical rectangle for the 1:1 geometry buffer
uniform vec4 Motion;  // seconds, opacity, construction, quality
uniform vec4 Gauge;   // left edge, center, width, native progress
uniform vec4 Effects; // nebula, foreground dust, curvature, completion
uniform vec3 Pointer; // normalized viewport position and damped strength
uniform float GaugeTime;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 a = fract(vec3(p.xyx) * .1031);
    a += dot(a, a.yzx + 33.33);
    return fract((a.x + a.y) * a.z);
}

float stars(vec2 plane, float span, float pixels, vec2 shift, float time, float density) {
    vec2 grid = plane / span + shift;
    vec2 cell = floor(grid);
    float seed = hash(cell);
    if (seed < 1.0 - density) return 0.0;
    vec2 center = vec2(hash(cell + 13.7), hash(cell + 54.1)) * .68 + .16;
    vec2 d = (fract(grid) - center) * (span * pixels);
    float r = dot(d, d);
    if (r > 9.0) return 0.0;
    float twinkle = seed < .985 ? 1.0 : .91 + .09 * sin(seed * 90.0 + time * .63);
    return smoothstep(1.0 - density, .999, seed) * exp2(-r * mix(1.38, .58, seed)) * twinkle;
}

float box(vec2 p, vec2 halfExtent) {
    vec2 d = abs(p) - halfExtent;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0);
}

float pixel(float distance) {
    return clamp(.5 - distance, 0.0, 1.0);
}

void main() {
    vec2 p = gl_FragCoord.xy - Frame.xy;
    vec2 uv = p / Frame.zw;
    float shortSide = min(Frame.z, Frame.w);
    vec2 sky = (p - vec2(.5, .64) * Frame.zw) / shortSide;
    float time = Motion.x;
    vec3 rgb = mix(Void, Space, .45 * smoothstep(.05, .96, uv.y));
    vec2 foreground = sky;
    float dustLight = 0.0;
    if (Motion.w >= 0.0) {
        float drift = sin(time * .063);
        float wake = smoothstep(.0, .23, Motion.z);
        vec2 mouseDelta = (uv - Pointer.xy) * Frame.zw / shortSide;
        float response = Pointer.z * (1.0 - smoothstep(0.0, .075, dot(mouseDelta, mouseDelta)));
        rgb += Blue * (response * .019);
        float burst = sin(smoothstep(.62, .97, Motion.z) * 3.14159) + .8 * sin(Effects.w * 3.14159);
        float distanceSquared = dot(sky, sky);
        float ripple = 0.0;
        if (Effects.z > 0.0 && Motion.w < 2.0 && distanceSquared < .23) {
            float curve = exp2(-30.0 * distanceSquared);
            float rippleRadius = .025 + .38 * max(smoothstep(.62, .94, Motion.z), Effects.w);
            float wave = (length(sky) - rippleRadius) * 84.0;
            ripple = exp2(-wave * wave);
            sky *= 1.0 - (.07 + .024 * drift) * curve - .012 * ripple * burst;
            rgb += Violet * (.018 * curve + .035 * ripple * burst);
        }
        if (Effects.x > 0.0 && Motion.w < 3.0 && distanceSquared < 1.16) {
            vec2 band = mat2(.82, -.57, .57, .82) * sky;
            float lane = band.y + .075 * sin(7.0 * band.x + .43 * drift);
            float nebula = exp2(-5.8 * band.x * band.x - 46.0 * lane * lane);
            float fade = 1.0 - smoothstep(.68, 1.16, distanceSquared);
            rgb += Violet * wake * nebula * fade * (.093 + .038 * drift);
            vec2 embers = sky - vec2(.24, -.11);
            rgb += Gold * .026 * wake * exp2(-27.0 * dot(embers, embers));
        }
        vec2 cloud = mat2(.79, -.61, .61, .79) * (sky - vec2(.38, -.16));
        float cluster = .25 * max(0.0, 1.0 - dot(cloud * vec2(1.3, 4.4), cloud * vec2(1.3, 4.4)));
        float points = stars(sky, .030, shortSide, vec2(.022, -.015) * drift, time, .095 + cluster);
        if (Motion.w < 1.0) points += .39 * stars(sky, .017, shortSide, vec2(-.024, .022) * drift, time, .079);
        rgb += mix(Muted, Origin, .40) * points * mix(.04, .48, wake);
        if (Effects.y > 0.0 && Motion.w < 3.0) {
            foreground += mouseDelta * response * .018 + foreground * burst * ripple * .008;
            dustLight = stars(foreground, .098, shortSide * .70, vec2(.11, -.085) * sin(time * .17), time, .19);
        }
    }
    rgb += mix(Blue, Gold, .33) * dustLight * .37 * smoothstep(.22, .60, Motion.z);
    ivec2 subject = ivec2(floor(p - Stage.xy));
    if (all(greaterThanEqual(subject, ivec2(0))) && all(lessThan(subject, ivec2(Stage.zw)))) {
        vec4 layer = texelFetch(Scene, subject, 0);
        rgb = rgb * (1.0 - layer.a) + layer.rgb;
    }
    float gaugeWidth = Gauge.z;
    if (gaugeWidth > 0.0 && abs(p.y - Gauge.y) < 6.0 && p.x > Gauge.x - 1.0 && p.x < Gauge.x + gaugeWidth + 1.0) {
        float x = p.x - Gauge.x;
        float y = p.y - Gauge.y;
        float halfHeight = clamp(shortSide * .0019, 1.0, 4.5);
        float count = floor(clamp(gaugeWidth / 24.0, 8.0, 28.0));
        float segmentWidth = gaugeWidth / count;
        float gap = pixel(1.10 - abs(mod(x + segmentWidth * .5, segmentWidth) - segmentWidth * .5));
        float track = pixel(box(vec2(x - gaugeWidth * .5, y), vec2(gaugeWidth * .5, halfHeight)));
        float fill = 0.0, signal = 0.0;
        vec3 accent = Blue * .88;
        if (Gauge.w >= 0.0) {
            float tip = gaugeWidth * Gauge.w;
            fill = pixel(x - tip) * step(.001, tip);
            signal = exp2(-abs(x - tip) / 6.0) * fill;
            if (GaugeTime >= 0.0) {
                float current = .5 + .5 * cos((x / gaugeWidth * 4.0 - GaugeTime * 1.3) * 6.2831853);
                signal += .22 * pow(current, 9.0) * fill;
            }
            if (Gauge.w == 1.0) accent = Silver;
        } else {
            float center = gaugeWidth * (GaugeTime < 0.0 ? .5 : .5 - .39 * cos(GaugeTime * 1.65));
            fill = .64 * exp2(-pow((x - center) / max(1.0, gaugeWidth * .12), 2.0));
        }
        vec3 bar = mix(mix(Space, Muted, .25), accent, fill);
        bar = mix(bar, Origin, clamp(signal, 0.0, 1.0));
        rgb = mix(rgb, bar, track * gap);
    }
    fragColor = vec4(rgb * Motion.y, Motion.y);
}
