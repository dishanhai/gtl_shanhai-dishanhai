#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform sampler2D GalaxyFrames;
uniform sampler2D SceneDepth;
uniform sampler2D DensityAtlas;
uniform vec4 CosmicField; // Radius, layer size, atlas columns, intensity.
uniform vec4 CopyRect;
uniform vec2 CopyUv;
uniform int HasSceneDepth;
uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform vec4 GalaxyMotion;
uniform int LinearTarget;
uniform int BoundaryClip;
uniform float PocketRadius;
flat in int instanceId;
flat in vec4 coverage;
out vec4 fragColor;

const float TAU = 6.2831853;

vec3 unproject(vec2 ndc, float z) {
    vec4 p = ClipToLocal * vec4(ndc, z, 1.0);
    return p.xyz / p.w;
}

vec2 dustUv(vec2 cell, float layer) {
    float side = CosmicField.y, columns = CosmicField.z;
    vec2 tile = vec2(mod(layer, columns), floor(layer / columns));
    return (cell + side * tile + .5) / vec2(side * columns, side * side / columns);
}

float foregroundDust(vec3 start, vec3 ray, float begin, float end) {
    float dt = (end - begin) / 5.0;
    vec4 column = vec4(0.0);
    for (int i = 0; i < 5; ++i) {
        vec3 p = start + ray * (begin + (float(i) + .5) * dt);
        vec3 grid = clamp(.5 + p / (2.0 * CosmicField.x), 0.0, 1.0) * (CosmicField.y - 1.0);
        float layer = floor(grid.z);
        vec4 front = texture(DensityAtlas, dustUv(grid.xy, layer));
        vec4 back = texture(DensityAtlas, dustUv(grid.xy, min(layer + 1.0, CosmicField.y - 1.0)));
        column += mix(front, back, fract(grid.z));
    }
    return exp(-dot(column, vec4(.012, .027, .22, .042)) * dt * CosmicField.w);
}

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.17);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f *= f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// Form compact HII complexes only at intermittent peaks of an arm-bound
// molecular field. Independent rotated scales avoid a visible lattice.
float formation(vec2 p, float phase, float footprint) {
    vec3 u = vec3(p, phase);
    float cloud = noise(u);
    float subcloud = noise(vec3(mat2(.8, .6, -.6, .8) * p * 2.71, phase + 2.36));
    return smoothstep(.56, .84, cloud * .64 + subcloud * .36)
           * (1.0 - smoothstep(.35, 1.4, footprint));
}

// Returns emitted RGB and local absorption per unit ray length in galaxy radii.
vec4 medium(vec3 p, vec4 shape, vec4 motion, vec3 tint, float resolved, float beam) {
    int type = int(shape.x);
    float r = length(p.xz);
    float theta = atan(p.z, p.x);
    float roll = chaosSpin(GalaxyMotion.x, motion.x, r);
    // The cached secondary stars use the same rotation convention as this inverse sample.
    float azimuth = theta + roll + motion.w;
    vec2 plane = vec2(cos(azimuth), sin(azimuth)) * r;
    vec3 rotated = vec3(plane.x, p.y, plane.y);
    float warp = motion.z * smoothstep(0.39, 1.05, r) * sin(azimuth + .9) * .28;
    float h = abs(p.y - warp);
    float taper = 1.0 - smoothstep(0.72, 1.37, r);
    float nucleus = length(p * vec3(1.0, 1.52, 1.09));
    float core = exp(-nucleus * (type == 2 ? 7.0 : 12.5));
    float disc = exp(-r * 2.67) * exp(-h / shape.y * 1.72) * taper;
    float halo = exp(-length(p * vec3(1.0, 1.65, 1.0)) * 4.7) * taper;
    float arm = 0.0, dust = 0.0, knots = 0.0;
    vec3 offset = vec3(motion.w, motion.w * 1.67, motion.w * 2.31);
    float cloud = mix(.52, noise(rotated * vec3(6.0, 10.0, 6.0) + offset), resolved);
    float grain = .5;
    if (resolved > .08) {
        grain += (noise(rotated * vec3(15.0, 28.0, 15.0) + offset) - .5) * resolved * .76;
        float fine = smoothstep(55.0, 146.0, coverage.z);
        if (fine > 0.0) grain += (noise(rotated * vec3(43.0, 67.0, 43.0) - offset) - .5) * fine * .52;
    }
    if (type == 0 || type == 1 || type == 5 || type == 6 || type == 7) {
        if (type == 5) {
            vec3 companion = rotated - vec3(.69, .12, -.32);
            core += .66 * exp(-length(companion * vec3(1.0, 1.8, 1.0)) * 11.0);
            disc += .56 * exp(-length(companion * vec3(1.0, 3.6, 1.1)) * 5.8);
            r = length(plane * vec2(1.0 + motion.z * sin(2.0 * azimuth), .79));
            float tail = max(0.0, cos(azimuth - 2.4 * r - .5));
            knots = pow(tail, 3.0) * smoothstep(.38, .8, r) * taper * exp(-h * 13.0) * .42;
        }
        // Azimuth is periodic. Convert the wrapped angular separation into a
        // distance normal to the logarithmic arm, in units of the disk radius.
        float winding = shape.w * log(1.0 + 3.0 * r);
        float slope = shape.w * 3.0 * r / (1.0 + 3.0 * r);
        float arc = r / sqrt(1.0 + slope * slope);
        float phase = azimuth - winding;
        float bend = .13 * sin(3.0 * azimuth + 5.4 * r + motion.w)
                   + .11 * sin(10.7 * r - azimuth) + resolved * (cloud - .5) * .28;
        float armAngle = (phase - bend) * shape.z;
        float dist = atan(sin(armAngle), cos(armAngle)) * arc / shape.z;
        float pixel = 1.0 / max(4.0, coverage.z);
        float intrinsic = (.026 + .034 * r) * (.67 + .74 * cloud);
        float width = sqrt(intrinsic * intrinsic + beam * beam * .12 + pixel * pixel * .42);
        float ridge = (intrinsic / width) * exp(-.80 * pow(abs(dist) / width, 1.42));
        // Spurs leave the parent arm over a finite radial interval.
        float forkPhase = armAngle - shape.z * (.10 + 1.82 * (r - .40));
        float forkDist = atan(sin(forkPhase), cos(forkPhase)) * arc / shape.z;
        float spur = exp(-abs(forkDist) / (.58 * width)) * smoothstep(.31, .50, r)
                   * (1.0 - smoothstep(.79, 1.16, r));
        float window = smoothstep(.07, .22, r) * (1.0 - smoothstep(.80, 1.23, r));
        float vertical = exp(-h / (shape.y * (.38 + .19 * r)));
        float segment = resolved > .12 ? noise(vec3(plane * 9.5, 3.7 + motion.w)) : .5;
        float breaks = smoothstep(.28, .68, .48 * cloud + .34 * segment + .18 * grain);
        arm = window * vertical * (ridge + .73 * spur) * (.045 + 1.78 * breaks);
        float laneWidth = .38 * intrinsic;
        float laneFootprint = sqrt(laneWidth * laneWidth + beam * beam * .12 + pixel * pixel * .42);
        float lane = laneWidth / laneFootprint * exp(-abs(dist + intrinsic * (1.08 + .88 * grain)) / laneFootprint);
        dust = window * exp(-h / (shape.y * .27)) * (lane * 3.3 + .17 * ridge)
                * (.44 + grain);
        // A compact stellar association follows the arm in material coordinates.
        // Integrate unresolved associations into the smooth arm emissivity.
        float footprint = sqrt(pixel * pixel + beam * beam * .18);
        float association = .10, complexes = .10;
        if (coverage.z > 18.0) {
            float blend = smoothstep(18.0, 40.0, coverage.z);
            association = mix(.10, formation(plane * 24.7 + offset.xy, motion.w + 1.53, footprint * 24.7), blend);
            complexes = mix(.10, formation(plane * 9.7 - offset.xy, motion.w - .91, footprint * 9.7), blend);
        }
        knots += arm * (.08 + 4.2 * association + 1.7 * complexes);
        arm *= .62 + .65 * grain + .30 * complexes;
        if (type == 1) {
            float bar = (1.0 - smoothstep(.2, .64, abs(plane.x))) * exp(-abs(plane.y) / .13 - 12.0 * h);
            disc += .78 * bar;
            dust += .18 * bar * smoothstep(.014, .11, abs(plane.y));
        }
    } else if (type == 2) {
        disc = exp(-length(p * vec3(1.0, 1.0 / shape.y, 1.55)) * 4.1) * taper;
        halo *= 2.0;
    } else if (type == 3) {
        arm = .16 * exp(-pow((r - .57) * 7.0, 2.0) - h / shape.y * 1.38);
        dust = exp(-pow((r - .49) * 14.0, 2.0) - h / shape.y * 3.0) * (.58 + .42 * grain);
        core += .20 * exp(-nucleus * 5.7);
    } else {
        float clumps = noise(rotated * vec3(4.1, 8.0, 4.1) + offset);
        disc *= .48 + .78 * clumps;
        arm = disc * smoothstep(0.35, 0.86, clumps) * 1.64;
        knots = arm * grain;
        dust = disc * clumps * grain * 0.68;
    }
    vec3 light = mix(tint, vec3(1.0, .72, .45), .65) * core * 1.52;
    light += tint * (disc * (type == 2 ? 1.05 : .31) + halo * .106);
    light += mix(tint, vec3(.23, .48, .94), .49) * arm * 3.30;
    light += mix(vec3(1.0, .27, .37), vec3(.42, .70, 1.0), smoothstep(.38, .68, cloud)) * knots * 1.34;
    // The trailing, clumpy dust lane absorbs light travelling through its foreground.
    return vec4(light, dust * (4.6 + 12.5 * grain) * motion.y);
}

void main() {
    vec4 c = texelFetch(GalaxyFrames, ivec2(instanceId, 0), 0);
    vec4 shape = texelFetch(GalaxyFrames, ivec2(instanceId, 4), 0);
    vec4 motion = texelFetch(GalaxyFrames, ivec2(instanceId, 5), 0);
    vec4 color = texelFetch(GalaxyFrames, ivec2(instanceId, 6), 0);
    mat3 local = transpose(mat3(texelFetch(GalaxyFrames, ivec2(instanceId, 2), 0).xyz,
                                texelFetch(GalaxyFrames, ivec2(instanceId, 1), 0).xyz,
                                texelFetch(GalaxyFrames, ivec2(instanceId, 3), 0).xyz));
    vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, -1.0);
    vec3 ray = normalize(unproject(ndc, 0.25) - start);
    float scale = c.w * coverage.x;
    vec3 origin = local * (start - c.xyz) / scale;
    vec3 direction = local * ray;
    // A lenticular galaxy has a round bulge extending above its thin disk.
    float bulgeExtent = int(shape.x) == 3 ? mix(.23, .78, smoothstep(5.0, 32.0, coverage.z)) : .23;
    vec3 axes = vec3(1.41, max(bulgeExtent, shape.y * 1.81), 1.38);
    vec3 o = origin / axes, d = direction / axes;
    float a = dot(d, d), b = dot(o, d);
    float span = b * b - a * (dot(o, o) - 1.0);
    if (span <= 0.0) discard;
    span = sqrt(span);
    float begin = max(0.0, (-b - span) / a);
    float end = (-b + span) / a;
    float fieldEntry = 0.0;
    if (BoundaryClip != 0 || PocketRadius > 0.0) {
        float chord;
        vec2 surfaces = pocketSurfaces(start, ray, PocketRadius > 0.0 ? PocketRadius : CosmicField.x, chord);
        if (chord <= 0.0) discard;
        fieldEntry = max(0.0, surfaces.x);
        begin = max(begin, fieldEntry / scale);
        end = min(end, surfaces.y / scale);
    }
    if (HasSceneDepth != 0) {
        vec2 pad = .5 / vec2(textureSize(SceneDepth, 0));
        vec2 uv = clamp((gl_FragCoord.xy - CopyRect.xy) * CopyUv / CopyRect.zw, pad, CopyUv - pad);
        float opaque = texture(SceneDepth, uv).r;
        if (opaque < 1.0) end = min(end, dot(unproject(ndc, opaque * 2.0 - 1.0) - start, ray) / scale);
    }
    if (end - begin < 0.0001) discard;
    // Test around the emissive body. A mere near bounding surface would leak through armor.
    vec4 clip = LocalToClip * vec4(start + ray * (scale * (begin * 0.27 + end * 0.73)), 1.0);
    gl_FragDepth = clamp(0.5 + 0.5 * clip.z / clip.w, 0.0, 1.0);
    float detail = clamp(2.0 - GalaxyMotion.w * 0.58, 0.0, 2.0);
    float resolved = smoothstep(5.0, 32.0, coverage.z) * min(1.0, detail);
    vec3 light = vec3(0.0);
    float opacity = 0.0;
    float proxy = smoothstep(2.5, 7.0, coverage.z) * min(1.0, detail + 0.45);
    if (proxy < 1.0) {
        float nearest = clamp(-b / a, begin, end);
        vec3 p = (origin + nearest * direction) / axes;
        float r2 = dot(p, p);
        // Integral of a compact ellipsoid proxy with the shared radius and mean flux.
        light = (color.rgb * 0.43 * exp(-r2 * 4.4) + vec3(0.47, 0.29, 0.14) * exp(-r2 * 19.0))
                * (end - begin) / max(0.24, shape.y);
    }
    if (proxy > 0.0) {
        // Shift samples towards the disk midplane on near-normal rays while still
        // covering the full halo. Edge-on and nearly parallel rays stay uniform.
        float pathLength = (end - begin) * length(direction.xz);
        int steps = coverage.z > 64.0 && detail > 1.0
                ? int(clamp(9.0 + pathLength * 13.0, 9.0, 35.0)) : coverage.z > 18.0 ? 7 : 5;
        float increment = (end - begin) / float(steps);
        float disk = clamp(-origin.y / (abs(direction.y) < .001 ? .001 : direction.y), begin, end);
        float concentration = smoothstep(.20, .75, abs(direction.y)) * .48;
        float transmission = 1.0;
        vec3 resolvedLight = vec3(0.0);
        for (int i = 0; i < 35; i++) {
            if (i >= steps) break;
            float a0 = begin + float(i) * increment;
            float a1 = a0 + increment;
            // Continuous monotone remapping. Derive the optical length from the
            // adjusted interval so a constant density integrates to the same flux.
            float a = (a0 - disk) / max(.001, a0 < disk ? disk - begin : end - disk);
            float b = (a1 - disk) / max(.001, a1 < disk ? disk - begin : end - disk);
            a0 = mix(a0, disk + (a0 - disk) * abs(a), concentration);
            a1 = mix(a1, disk + (a1 - disk) * abs(b), concentration);
            float dt = a1 - a0;
            float t = .5 * (a0 + a1);
            vec4 field = medium(origin + t * direction, shape, motion, color.rgb, resolved, dt * length(direction.xz));
            float extinction = field.a * dt;
            float absorb = exp(-extinction);
            float integral = extinction < 0.001 ? 1.0 : (1.0 - absorb) / extinction;
            resolvedLight += transmission * field.rgb * (dt * integral);
            transmission *= absorb;
        }
        light = mix(light, resolvedLight * (1.5 / max(0.22, 0.32 + shape.y * 0.7)), proxy);
        opacity = (1.0 - transmission) * proxy * min(1.0, coverage.y);
    }
    float scaleFlux = mix(.22, 1.0, smoothstep(.025, .48, c.w));
    light *= color.a * coverage.y * GalaxyMotion.y * scaleFlux * .42;
    if (HasSceneDepth != 0 && coverage.z > 9.0) {
        float bodyDepth = scale * mix(begin, end, .5);
        light *= mix(1.0, foregroundDust(start, ray, fieldEntry, bodyDepth), smoothstep(9.0, 19.0, coverage.z));
    }
    fragColor = vec4(chaosEmission(light, LinearTarget), PocketRadius > 0.0 ? opacity * .78 : 0.0);
}
