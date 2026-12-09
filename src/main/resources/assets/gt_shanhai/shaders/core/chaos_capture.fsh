#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D Clearance;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform vec2 Viewport;
uniform vec4 Intake; // Mouth position and axial reach.
uniform vec4 Axis; // Inward direction and conservative radius at the mouth.
uniform float Taper;
uniform vec4 Activity; // Time, working strength, receipt load and sample budget.
uniform int PathRow;
uniform int Diagnostic;
uniform int LinearTarget;
out vec4 fragColor;

const float TAU = 6.2831853;

vec3 unproject(vec2 ndc, float depth) {
    vec4 p = ClipToLocal * vec4(ndc, 2.0 * depth - 1.0, 1.0);
    return p.xyz / p.w;
}

float clockPhase(float cyclesPerSecond) {
    return TAU * fract(Activity.x * floor(cyclesPerSecond * 18000.0 + .5) / 18000.0);
}

float ribbon(vec2 across, vec2 width, float footprint) {
    vec2 filtered = width + footprint;
    vec2 uv = across / filtered;
    float core = max(0.0, 1.0 - dot(uv, uv));
    return core * core * (width.x * width.y) / (filtered.x * filtered.y);
}

bool clipPlane(float start, float rate, inout float begin, inout float end) {
    if (abs(rate) < .00001) return start <= 0.0;
    float crossing = -start / rate;
    if (rate > 0.0) end = min(end, crossing);
    else begin = max(begin, crossing);
    return end > begin;
}

void main() {
    vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, 0.0);
    vec3 ray = normalize(unproject(ndc, .75) - start);
    vec3 origin = start - Intake.xyz;
    float axialStart = dot(origin, Axis.xyz);
    float axialRay = dot(ray, Axis.xyz);
    vec3 radialStart = origin - axialStart * Axis.xyz;
    vec3 radialRay = ray - axialRay * Axis.xyz;
    vec3 side = vec3(Axis.z, 0.0, -Axis.x);
    float sideStart = dot(radialStart, side), sideRay = dot(radialRay, side);
    float offset = axialStart * Taper - Axis.w, slope = axialRay * Taper;
    float begin = 0.0, end = 2000.0;
    if (!clipPlane(-axialStart, -axialRay, begin, end)) discard;
    if (!clipPlane(axialStart - Intake.w, axialRay, begin, end)) discard;
    if (!clipPlane(sideStart + offset, sideRay + slope, begin, end)) discard;
    if (!clipPlane(-sideStart + offset, -sideRay + slope, begin, end)) discard;
    if (!clipPlane(radialStart.y + offset, radialRay.y + slope, begin, end)) discard;
    if (!clipPlane(-radialStart.y + offset, -radialRay.y + slope, begin, end)) discard;
    vec2 uv = (gl_FragCoord.xy - CopyRect.xy) * CopyUv / CopyRect.zw;
    float opaque = texture(SceneDepth, uv).r;
    if (opaque < 1.0) end = min(end, dot(unproject(ndc, opaque) - start, ray));
    float chord = end - begin;
    if (chord <= .001) discard;
    vec4 clip = LocalToClip * vec4(start + begin * ray, 1.0);
    gl_FragDepth = clamp(.5 + .5 * clip.z / clip.w, 0.0, 1.0);

    vec2 dimensions = vec2(textureSize(Clearance, 0));
    int steps = int(clamp(ceil(chord * .72), 6.0, Activity.w));
    float dt = chord / float(steps);
    float densityIntegral = 0.0, transmission = 1.0;
    vec3 scattered = vec3(0.0);
    vec3 filament = vec3(0.0);
    float turn = clockPhase(.055);
    vec2 spin = vec2(cos(turn), sin(turn));
    float clock = clockPhase(.09);
    float eddyClock = clockPhase(.09 * 5.7), currentClock = clockPhase(.09 * 2.7);
    for (int i = 0; i < 38; i++) {
        if (i >= steps) break;
        float t = begin + (float(i) + .5) * dt;
        float station = clamp((axialStart + t * axialRay) / Intake.w, 0.0, 1.0);
        vec2 profileUv = vec2(.5 + station * (dimensions.x - 1.0), float(2 * PathRow) + .5) / dimensions;
        vec4 profile = texture(Clearance, profileUv);
        if (profile.w < .09) continue;
        vec3 radial = radialStart + t * radialRay - profile.xyz;
        // This basis matches the solid particles, which use the outward path normal.
        vec2 crossSection = vec2(-dot(radial, side), radial.y) / profile.w;
        float radialSquared = dot(crossSection, crossSection);
        if (radialSquared > .94) continue;
        vec4 frame = texture(Clearance, profileUv + vec2(0.0, 1.0 / dimensions.y));
        vec2 axis = vec2(frame.x * spin.x - frame.y * spin.y, dot(frame.xy, spin.yx));
        vec2 local = vec2(dot(crossSection, axis), dot(crossSection, vec2(-axis.y, axis.x)));
        // Nearest of three lanes in its rotating frame, without a per-sample azimuth.
        float lane = local.x * 1.7320508 >= abs(local.y) ? 0.0 : (local.y >= 0.0 ? 1.0 : -1.0);
        vec2 direction = vec2(1.0 - 1.5 * abs(lane), .8660254 * lane);
        float shear = dot(frame.zw, direction);
        float radius = (.58 - .36 * station) * (1.0 + .19 * shear);
        vec2 across = vec2(dot(local, direction) - radius, dot(local, vec2(-direction.y, direction.x)));
        float footprint = min(.09, dt * .22 / profile.w);
        // The same exponential travel clock as the debris: velocity quadruples toward the throat.
        float age = log2(1.0 + 3.0 * station) * .5;
        float advected = TAU * age - clock;
        float braid = 2.0 * advected + TAU * lane / 3.0 + .76 * shear;
        vec2 swirl = vec2(cos(braid), sin(braid));
        float eddy = cos(5.7 * TAU * age - eddyClock + 4.1 * shear);
        vec2 widths = mix(vec2(.062, .097), vec2(.10, .12), station);
        float primary = ribbon(across - (.042 + .029 * eddy) * swirl, widths, footprint);
        float fork = smoothstep(.11,.36,station) * (1.0 - smoothstep(.65,.93,station));
        vec2 weave = (.08 + .16 * fork) * swirl;
        float fine = ribbon(across - weave, vec2(.053, .046), footprint);
        if (Activity.w > 20.0) {
            vec2 wake = .61*vec2(weave.y,-weave.x) + vec2(.056*eddy,.033*shear);
            fine += (.32 + .34*fork) * ribbon(across + wake, vec2(.039, .06), footprint);
        }
        float ingress = smoothstep(0.0, .17, station) * (1.0 - smoothstep(.967, 1.0, station));
        float compression = smoothstep(.55, .94, station);
        float current = .73 + .20 * cos(2.7 * TAU * age - currentClock + 2.4 * shear) + .07 * eddy;
        float throat = max(0.0, 1.0 - radialSquared / .045) * compression;
        float density = ingress * (.50 + .50 * Activity.z) * (.62 + 1.35 * compression)
                * ((2.70 * primary + 2.05 * fine) * current + .36 * throat);
        float extinction = density * dt * Activity.y * .027;
        float remaining = exp(-extinction);
        vec3 color = mix(vec3(.24, .32, .49), vec3(.64, .70, .80), min(1.0, 1.4 * primary + 1.35 * fine));
        color = mix(color, vec3(.69, .52, .36), compression * (.26 + .27 * Activity.z));
        float integral = extinction < .001 ? 1.0 : (1.0 - remaining) / extinction;
        vec3 radiance = transmission * integral * Activity.y * dt * density * color;
        scattered += radiance * .024;
        filament += radiance * (.017 * primary);
        transmission *= remaining;
        densityIntegral += density * dt;
        if (transmission < .04) break;
    }
    if (Diagnostic != 0) {
        float density = 1.0 - exp(-.28 * densityIntegral);
        fragColor = vec4(vec3(density), density);
    } else {
        float opacity = 1.0 - transmission;
        // Composite the attenuating body in the display target and keep the emitting filaments additive.
        vec3 color = LinearTarget != 0 ? scattered + filament
                : opacity * chaosEmission(scattered / max(opacity, 1e-6), 0) + chaosEmission(filament, 0);
        fragColor = vec4(color, opacity);
    }
}
