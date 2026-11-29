#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:stellar_photosphere.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>

in vec3 localPosition;
in vec2 uv;
in vec4 tint;
in float vertexDistance;

uniform vec3 EyeLocal;
uniform float PlasmaPhase;
uniform vec3 SurfaceDrift;
uniform vec3 CoronaDrift;
uniform vec4 Activity;
uniform vec4 Rig, Wave, Nodes;
uniform float EngineeringTier;
uniform int Spectrum;
uniform float SurfaceDetail;
uniform mat4 CollectorFrame;
uniform float ContactAngle;
uniform float ReserveFraction;
uniform vec3 Field; // containment, stored EU, production progress
uniform float ObservationExposure;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

out vec4 fragColor;

// Linear color and relative convection scale. The spectral ID comes from the observed home star.
const vec4 PHOTOSPHERES[10] = vec4[10](
    vec4(.69, .82, 1.0, 1.00), vec4(1.0, .38, .15, 1.19), vec4(1.0, .73, .36, 1.03),
    vec4(.91, .93, 1.0, 1.10), vec4(.40, .60, 1.0, .90), vec4(1.0, .25, .10, .63),
    vec4(.34, .59, 1.0, .81), vec4(.76, .54, 1.0, .72), vec4(1.0, .84, .71, .88),
    vec4(.69, .92, .83, 1.11)
);

vec3 expose(vec3 color) {
    vec3 radiance = color * ObservationExposure;
    return radiance / (1.0 + .52 * max(max(radiance.r, radiance.g), radiance.b));
}

float collectorHeating(vec3 local) {
    if (Activity.x <= .46) return 0.0;
    float band = .10 + .043 * Activity.y;
    if (abs(local.y) >= band) return 0.0;
    float angle = atan(local.z, local.x) - ContactAngle;
    const float pitch = SERS_TAU / 12.0;
    int bay = int(mod(floor(angle / pitch + .5), 12.0));
    int offset = bay % 4;
    int bank = offset == 0 ? 0 : offset == 2 ? 1 : offset == 1 ? 2 : 3;
    int collector = 3 * bank + bay / 4;
    float along = mod(angle + pitch * .5, pitch) - pitch * .5;
    float distance = length(vec2(along * .84, local.y)) / band;
    float halo = 1.0 - smoothstep(.11, 1.0, distance);
    float ripple = (.5 + .5 * cos(19.0 * distance - 23.0 * PlasmaPhase)) * halo;
    float wake = sersFlow(collector, Activity, Rig, Wave, Nodes, EngineeringTier);
    return (halo * .44 + ripple * .42) * wake * (1.0 + Activity.y * .32);
}

vec3 reserveColor(vec3 color) {
    vec3 cooled = vec3(color.r * .83 + color.b * .09, color.g * .66, color.b * .94);
    return mix(cooled, color, ReserveFraction);
}

float surfaceHeat(vec3 normal, float scale, out float coolLane) {
    float spin = PlasmaPhase + .28 * normal.y;
    vec3 field = normal;
    field.xz = mat2(cos(spin), -sin(spin), sin(spin), cos(spin)) * field.xz;
    float circulation = noise(field * (5.5 * scale) + .65 * SurfaceDrift);
    vec3 cells = field * (21.0 * scale) + circulation * 3.3 + SurfaceDrift * .83;
    float cell = noise(cells);
    float lane = smoothstep(.16, .42, abs(cell - .5));
    vec3 grains = field * (73.0 * scale) - 1.17 * SurfaceDrift + cell * 1.9;
    float grainWidth = max(length(dFdx(grains)), length(dFdy(grains)));
    float grainGain = (1.0 - smoothstep(.45, 1.22, grainWidth)) * smoothstep(0.0, .85, SurfaceDetail);
    float grain = grainGain > .005 ? (noise(grains) - .5) * grainGain : 0.0;
    float region = smoothstep(.53, .78, circulation) * (.58 + .42 * cos(5.0 * PlasmaPhase + field.x * 8.0));
    coolLane = lane * (.48 + .52 * circulation);
    return .28 + .39 * cell + .32 * circulation + .21 * grain + .12 * region - .19 * coolLane;
}

vec3 photosphere() {
    vec3 normal = normalize(localPosition);
    float mu = max(0.0, dot(normal, normalize(EyeLocal - localPosition)));
    vec3 local = mat3(CollectorFrame) * normal;
    float contact = collectorHeating(local);
    // A shallow tangent offset bends the near-limb convection layer around the active intakes.
    vec3 axis = transpose(mat3(CollectorFrame)) * vec3(0.0, 1.0, 0.0);
    float shear = Rig.y * pow(1.0 - mu, 3.0) * (contact * .045 + .014 * local.y);
    vec3 lensedNormal = normalize(normal + (axis - normal * dot(axis, normal)) * shear);
    vec4 profile = PHOTOSPHERES[clamp(Spectrum, 0, 9)];
    float lane;
    float heat = surfaceHeat(lensedNormal, profile.w, lane);
    float center = .55 + .45 * sqrt(mu);
    float limb = pow(1.0 - mu, 5.0) * (.32 + heat * .32);
    vec3 hot = mix(profile.rgb, vec3(1.0, .94, .86), smoothstep(.39, .83, heat) * .43);
    float convection = (.14 + 1.80 * heat * heat) * center;
    float activity = .81 + .15 * Field.x + .11 * Field.y + .03 * Field.z;
    vec3 light = hot * convection + profile.rgb * limb * (.84 - .32 * lane);
    light += mix(profile.rgb, vec3(1.0, .9, .69), .24) * contact * (.24 + .28 * heat);
    return expose(reserveColor(light * activity));
}

vec4 corona(vec2 p) {
    float lengthSquared = dot(p, p);
    if (lengthSquared < (.995 / 1.62) * (.995 / 1.62) || lengthSquared >= 1.0) discard;

    float inverseLength = inversesqrt(lengthSquared);
    float radius = (1.0 / inverseLength) * 1.62;
    vec2 direction = p * inverseLength;
    float altitude = radius - 1.0;
    vec3 drift = CoronaDrift;
    float clouds = noise(vec3(direction * 5.5, 0.0) + drift);
    float shear = sin(9.0 * direction.x + 11.0 * altitude - 5.0 * PlasmaPhase) * exp(-10.0 * altitude);
    vec2 curl = vec2(-direction.y, direction.x) * shear * (.16 + .44 * Activity.y);
    float threads = noise(vec3(direction * (18.0 + 13.0 * altitude) + curl, 0.0) - 1.5 * drift);
    float breath = .5 + .5 * sin(3.0 * PlasmaPhase + 2.0 * direction.x - direction.y);
    float crest = .025 + .042 * clouds + .044 * threads + .016 * breath;
    float limb = 1.0 - smoothstep(.004, crest, altitude);
    float veil = exp(-altitude * (5.6 - 2.1 * clouds)) * (.23 + .16 * threads);
    float wisps = exp(-altitude * 6.1) * smoothstep(.32, .83, clouds * .55 + threads * .45) * .33;
    float fade = 1.0 - smoothstep(1.29, 1.62, radius);
    float angle = atan(direction.y, direction.x);
    float spiral = 8.0 * angle + altitude * (10.0 + 7.0 * clouds) - 3.0 * PlasmaPhase;
    float plumes = pow(.5 + .5 * cos(spiral), 7.0) * smoothstep(.015, .075, altitude)
            * exp(-altitude * 4.8) * (.35 + .65 * threads);
    // Nested isocontours of one continuous field; derivative-bounded edges stay stable in the distance.
    float shape = altitude + .016 * cos(angle * 4.0 + 2.0 * PlasmaPhase)
            + .012 * Activity.y * sin(angle * 9.0 - 3.0 * PlasmaPhase);
    float contourWidth = max(.005, fwidth(shape));
    float charge = max(smoothstep(.48, .96, Rig.y), Rig.x * .6);
    float boundary = 1.0 - smoothstep(contourWidth, 2.4 * contourWidth, abs(shape - .108 - .028 * charge));
    float second = 1.0 - smoothstep(contourWidth, 2.8 * contourWidth, abs(shape - .220 - .047 * charge));
    float rippleRadius = mix(.03, .36, smoothstep(.56, .85, Field.x));
    float impulse = (1.0 - smoothstep(.79, .85, Field.x)) * smoothstep(.55, .61, Field.x);
    float wave = 1.0 - smoothstep(.008, .034 + contourWidth, abs(shape - rippleRadius));
    float gravity = smoothstep(1.0, 2.0, EngineeringTier);
    float phase = smoothstep(2.0, 3.0, EngineeringTier);
    float fieldGlow = (.30 * boundary * gravity + .17 * second * phase) * charge + wave * impulse * .22;
    float opacity = min(.85, limb * .60 + veil * .63 + wisps * .70 + (.36 + .19 * Activity.y) * plumes + fieldGlow) * fade;
    vec3 spectral = PHOTOSPHERES[clamp(Spectrum, 0, 9)].rgb;
    vec3 color = spectral * (.52 + .45 * exp(-altitude * 9.0));
    color = mix(color, mix(spectral, vec3(1.0, .92, .82), .35), limb * .65);
    color = mix(color, spectral * .82, plumes);
    vec3 field = mix(vec3(.42, .73, .75), vec3(.73, .65, .88), phase);
    field = mix(field, vec3(.92, .85, .67), smoothstep(3.0, 4.0, EngineeringTier));
    color = mix(color, field, clamp(fieldGlow * 1.45, 0.0, .65));
    return vec4(reserveColor(color), opacity * mix(.76, .98, ReserveFraction));
}

void main() {
    if (uv.x < 1.0) {
        fragColor = linear_fog(vec4(photosphere(), 1.0), vertexDistance, FogStart, FogEnd, FogColor);
    } else {
        fragColor = corona(vec2(uv.x - 2.0, uv.y) * 2.0 - 1.0) * tint;
        fragColor.a *= linear_fog_fade(vertexDistance, FogStart, FogEnd) * ObservationExposure;
    }
}
