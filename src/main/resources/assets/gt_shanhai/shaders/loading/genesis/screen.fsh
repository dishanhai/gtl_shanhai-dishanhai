#version 150

uniform sampler2D Scene;
uniform sampler2DArray FireField;
uniform sampler2D FireGlow;
uniform vec2 FireGlowSize;
uniform bool FireEmission;
uniform int FireView;
uniform float FireAnimation;
uniform bool ReferenceLayout;
uniform vec4 Frame;   // viewport origin and physical dimensions
uniform vec4 Stage;   // physical rectangle for the 1:1 geometry buffer
uniform vec4 Motion;  // seconds, opacity, construction, quality
uniform vec4 Gauge;   // left edge, center, width, native progress
uniform vec4 Effects; // nebula, foreground dust, curvature, completion
uniform vec3 Focus;   // physical mark center and diameter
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

float granulation(vec2 p) {
    vec2 cell = floor(p);
    vec2 blend = smoothstep(vec2(0.0), vec2(1.0), fract(p));
    return mix(mix(hash(cell), hash(cell + vec2(1, 0)), blend.x),
               mix(hash(cell + vec2(0, 1)), hash(cell + vec2(1, 1)), blend.x), blend.y);
}

vec3 photosphere(vec2 p, float radius, float onePixel, vec3 tint, float time) {
    vec2 face = p / radius;
    float distanceSquared = dot(face, face);
    if (distanceSquared >= 7.29) return vec3(0.0);
    float distance = sqrt(distanceSquared);
    float aa = max(onePixel / radius, .01);
    float disc = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, distance);
    float edge = max(0.0, distance - 1.0);
    float corona = exp2(-5.4 * edge) * (1.0 - smoothstep(1.45, 2.7, distance));
    float rim = exp2(-abs(distance - 1.0) * 29.0);
    vec3 light = tint * (corona * .13 + rim * .19);
    if (disc > 0.0) {
        float limb = sqrt(max(0.0, 1.0 - distanceSquared));
        vec2 surface = (face * (1.22 - .22 * limb) + vec2(time * .019, limb * .18)) * 10.0;
        float cells = granulation(surface + vec2(2.4, 8.5));
        float detail = Motion.w < 3.0 ? granulation(surface * 2.7 + cells * 2.0) : .5;
        vec3 hot = mix(tint, vec3(1.0, .93, .80), .55);
        vec3 plasma = mix(tint * .55, hot, smoothstep(.18, .84, .66 * cells + .34 * detail));
        light = mix(light, plasma * mix(.52, 1.04, limb) + tint * rim * .16, disc);
    }
    return light;
}

float starFlare(vec2 delta, float size, float onePixel) {
    vec2 p = abs(delta) / max(size, onePixel * 2.0);
    if (max(p.x, p.y) > 3.0) return 0.0;
    float diamond = sqrt(p.x * 1.18) + sqrt(p.y * .78);
    float core = 1.0 - smoothstep(.73, 1.08, diamond);
    float halo = exp2(-5.2 * dot(p, p));
    float rays = exp2(-4.0 * p.x - 22.0 * p.y) + exp2(-27.0 * p.x - 3.2 * p.y);
    return core * .61 + halo * .12 + rays * .17;
}

float starLink(vec2 p, vec2 a, vec2 b, float onePixel) {
    vec2 span = b - a;
    vec2 delta = p - a;
    float position = clamp(dot(delta, span) / dot(span, span), 0.0, 1.0);
    float distance = length(delta - span * position) / onePixel;
    return (1.0 - smoothstep(.12, 1.55, distance)) * mix(.46, 1.0, abs(2.0 * position - 1.0));
}

vec3 genesisStellarSky(vec2 uv, vec2 plane, vec2 dimensions, float onePixel, float time, float wake) {
    bool left = uv.x < .5;
    bool lower = uv.y < .5;
    vec3 rgb = vec3(0.0);
    // The plane uses the short side as its unit. Clip lighting away from the mark and text.
    if (abs(uv.x - .5) < .15 || uv.y < .16 || uv.y > .91) return rgb;
    vec2 center = left ? (lower ? vec2(.166, .285) : vec2(.190, .736)) : vec2(.846, .542);
    vec3 tint = left ? (lower ? vec3(.94, .49, .25) : vec3(1.0, .83, .60)) : vec3(1.0, .70, .37);
    float radius = left ? (lower ? .017 : .030) : .045;
    float strength = left ? (lower ? .39 : .56) : .60;
    rgb += photosphere(plane - center * dimensions, radius, onePixel, tint, time) * strength;

    if (left ? (uv.y > .49 && uv.y < .69) : (uv.y > .63 && uv.y < .86)) {
        vec2 a = (left ? vec2(.057, .598) : vec2(.730, .761)) * dimensions;
        vec2 b = (left ? vec2(.127, .655) : vec2(.809, .822)) * dimensions;
        vec2 c = (left ? vec2(.237, .604) : vec2(.917, .728)) * dimensions;
        vec2 d = (left ? vec2(.283, .514) : vec2(.960, .653)) * dimensions;
        float links = max(starLink(plane, a, b, onePixel), starLink(plane, b, c, onePixel));
        links = max(links, starLink(plane, c, d, onePixel));
        rgb += Gold * .081 * links;
        float flares = starFlare(plane - a, .004, onePixel)
                     + starFlare(plane - b, .010, onePixel)
                     + starFlare(plane - c, .007, onePixel)
                     + starFlare(plane - d, .005, onePixel);
        rgb += mix(Gold, vec3(1.0, .93, .80), .36) * flares * (.63 + .07 * sin(time * .61 + a.x * 12.0));
    }

    if (Effects.x > 0.0 && Motion.w < 3.0) {
        vec2 trail = (uv - vec2(left ? .18 : .85, left ? .48 : .57)) * dimensions;
        trail = mat2(.81, -.59, .59, .81) * trail;
        float lane = exp2(-24.0 * trail.x * trail.x - 210.0 * trail.y * trail.y);
        float dust = lane > .05 ? stars(plane, .023, 1.0 / onePixel, vec2(.36, .57), time, .48) : 0.0;
        rgb += Gold * lane * (.009 + .084 * dust);
    }
    // Keep the lighting continuous at the boundary of the text and gauge safe areas.
    float sides = smoothstep(.15, .24, abs(uv.x - .5));
    float height = smoothstep(.16, .23, uv.y) * (1.0 - smoothstep(.86, .91, uv.y));
    return rgb * sides * height * mix(.46, 1.0, wake);
}

// @emblem@

void main() {
    vec2 p = gl_FragCoord.xy - Frame.xy;
    vec2 uv = p / Frame.zw;
    float shortSide = min(Frame.z, Frame.w);
    if (FireEmission) {
        vec2 fullSize = gl_FragCoord.xy / FireGlowSize * Frame.zw;
        fragColor = fireOfTheStars(fullSize, shortSide, true);
        return;
    }
    vec4 artwork = fireOfTheStars(p, shortSide, false);
    vec3 bloom = vec3(0.0);
    if (FireGlowSize.x > 0.0 && (FireView == 0 || FireView == 12)) {
        bloom = fireBloom(uv);
    }
    if (FireView != 0) {
        fragColor = vec4(FireView == 12 ? bloom : artwork.rgb, 1.0);
        return;
    }
    vec2 sky = (p - Focus.xy) / shortSide;
    float time = Motion.x;
    vec3 rgb = Void;
    vec2 foreground = sky;
    float dustLight = 0.0;
    if (Motion.w >= 0.0 && !ReferenceLayout) {
        float drift = sin(time * .063);
        float wake = smoothstep(.0, .23, Motion.z);
        rgb += genesisStellarSky(uv, p / shortSide, Frame.zw / shortSide, 1.0 / shortSide, time, wake);
        vec2 halo = sky * vec2(1.0, 1.36);
        rgb += Gold * (.009 * wake * exp2(-10.0 * dot(halo, halo)));
        vec2 mouseDelta = (uv - Pointer.xy) * Frame.zw / shortSide;
        float response = Pointer.z * (1.0 - smoothstep(0.0, .075, dot(mouseDelta, mouseDelta)));
        rgb += Gold * (response * .011);
        float formation = smoothstep(.53, .94, Motion.z);
        float sweep = Effects.w > 0.0 ? Effects.w : formation;
        float burst = sin(sweep * 3.141593);
        float distanceSquared = dot(sky, sky);
        float ripple = 0.0;
        if (Effects.z > 0.0 && Motion.w < 2.0 && distanceSquared < .23) {
            float curve = exp2(-30.0 * distanceSquared);
            float rippleRadius = .025 + .36 * sweep;
            float wave = (length(sky) - rippleRadius) * 74.0;
            ripple = exp2(-wave * wave);
            sky *= 1.0 - (.07 + .024 * drift) * curve - .012 * ripple * burst;
            rgb += Gold * (.009 * curve + .027 * ripple * burst);
        }
        if (Focus.z > 0.0 && Motion.w < 3.0 && distanceSquared < .23) {
            vec2 light = (p - Focus.xy) / Focus.z;
            float radius = length(light);
            float ignition = smoothstep(.01, .11, Motion.z) * (1.0 - .73 * smoothstep(.15, .44, Motion.z));
            float core = exp2(-120.0 * radius * radius);
            float ray = exp2(-11.0 * abs(light.x) - 160.0 * abs(light.y));
            rgb += Gold * (core * .11 + ray * .06) * (ignition + .54 * burst);
        }
        if (Effects.x > 0.0 && Motion.w < 3.0 && distanceSquared < 1.16) {
            vec2 band = mat2(.82, -.57, .57, .82) * sky;
            float lane = band.y + .075 * sin(7.0 * band.x + .43 * drift);
            float nebula = exp2(-5.8 * band.x * band.x - 46.0 * lane * lane);
            float fade = 1.0 - smoothstep(.68, 1.16, distanceSquared);
            float filament = exp2(-118.0 * (lane + .073) * (lane + .073));
            rgb += Gold * wake * nebula * fade * (.027 + .013 * drift);
            rgb += Gold * wake * filament * fade * (.012 * exp2(-9.0 * band.x * band.x));
            vec2 embers = sky - vec2(.24, -.11);
            rgb += Gold * .026 * wake * exp2(-27.0 * dot(embers, embers));
        }
        vec2 cloud = mat2(.79, -.61, .61, .79) * (sky - vec2(.38, -.16));
        float cluster = .25 * max(0.0, 1.0 - dot(cloud * vec2(1.3, 4.4), cloud * vec2(1.3, 4.4)));
        float points = stars(sky, .030, shortSide, vec2(.022, -.015) * drift, time, .095 + cluster);
        if (Motion.w < 1.0) points += .39 * stars(sky, .017, shortSide, vec2(-.024, .022) * drift, time, .079);
        rgb += Gold * points * mix(.026, .31, wake);
        float clearPoints = stars(sky, .055, shortSide * .82, vec2(-.08, .035) * drift, time, .034);
        float offCenter = smoothstep(.14, .24, abs(uv.x - .5));
        float betweenRows = smoothstep(.17, .26, uv.y) * (1.0 - smoothstep(.84, .94, uv.y));
        rgb += mix(Gold, vec3(1.0, .93, .80), .32) * clearPoints * .46 * offCenter * betweenRows * wake;
        if (Effects.y > 0.0 && Motion.w < 3.0) {
            foreground += mouseDelta * response * .018 + foreground * burst * ripple * .008;
            dustLight = stars(foreground, .098, shortSide * .70, vec2(.11, -.085) * sin(time * .17), time, .19);
        }
    }
    rgb += Gold * dustLight * .23 * smoothstep(.22, .60, Motion.z);
    vec3 emblem = artwork.rgb + bloom;
    float peak = max(emblem.r, max(emblem.g, emblem.b));
    rgb = rgb * (1.0 - artwork.a) + emblem / (1.0 + max(0.0, peak - .90) * .32);
    ivec2 subject = ivec2(floor(p - Stage.xy));
    if (all(greaterThanEqual(subject, ivec2(0))) && all(lessThan(subject, ivec2(Stage.zw)))) {
        vec4 layer = texelFetch(Scene, subject, 0);
        rgb = rgb * (1.0 - layer.a) + layer.rgb;
    }
    float gaugeWidth = Gauge.z;
    if (gaugeWidth > 0.0 && abs(p.y - Gauge.y) < 12.0 && p.x > Gauge.x - 1.0 && p.x < Gauge.x + gaugeWidth + 1.0) {
        float x = p.x - Gauge.x;
        float y = p.y - Gauge.y;
        float halfHeight = clamp(shortSide * .0019, 1.0, 4.5);
        float count = floor(clamp(gaugeWidth / 24.0, 8.0, 28.0));
        float segmentWidth = gaugeWidth / count;
        float gap = pixel(clamp(shortSide * .00085, .7, 1.5)
                - abs(mod(x + segmentWidth * .5, segmentWidth) - segmentWidth * .5));
        float track = pixel(box(vec2(x - gaugeWidth * .5, y), vec2(gaugeWidth * .5, halfHeight)));
        float fill = 0.0, signal = 0.0;
        vec3 accent = Blue * .88;
        if (Gauge.w >= 0.0) {
            float tip = gaugeWidth * Gauge.w;
            fill = pixel(x - tip) * step(.001, tip);
            signal = exp2(-abs(x - tip) / 8.0) * fill;
            if (GaugeTime >= 0.0) {
                float current = .5 + .5 * cos((x / gaugeWidth * 4.0 - GaugeTime * 1.3) * 6.2831853);
                signal += .22 * pow(current, 9.0) * fill;
            }
            if (Gauge.w == 1.0) accent = mix(Blue, Silver, .61 + .29 * (x / gaugeWidth));
        } else {
            float center = gaugeWidth * (GaugeTime < 0.0 ? .5 : .5 - .39 * cos(GaugeTime * 1.65));
            float spread = (x - center) / max(1.0, gaugeWidth * .12);
            fill = .64 * exp2(-spread * spread);
        }
        vec3 bar = mix(mix(Space, Muted, .25), accent, fill);
        bar = mix(bar, Origin, clamp(signal, 0.0, 1.0));
        rgb += accent * (.12 * fill * exp2(-abs(y) / max(1.0, halfHeight)));
        rgb = mix(rgb, bar, track * gap);
    }
    fragColor = vec4(rgb * Motion.y, Motion.y);
}
