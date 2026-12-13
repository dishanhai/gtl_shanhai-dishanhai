#version 150

#moj_import <fog.glsl>
#moj_import <gt_shanhai:stellar_radiance.glsl>
#moj_import <gt_shanhai:stellar_plasma_field.glsl>
#moj_import <gt_shanhai:stellar_corona.glsl>
#moj_import <gt_shanhai:star_lifter_collectors.glsl>

in vec3 localPosition;
in vec2 uv;
in vec4 tint;
in float vertexDistance;

uniform sampler2D Blackbody;
uniform vec3 EyeLocal;
uniform float PlasmaPhase;
uniform float StellarAge;
uniform vec4 Activity, Rig, Wave, Nodes;
uniform float EngineeringTier;
uniform vec4 StellarThermal, StellarConvection, StellarLimb, StellarMagnetism, StellarInspectionColor;
uniform vec4 StellarContinuum, StellarLines;
uniform float StellarLinear, SurfaceDetail;
uniform float SurfaceRelief;
uniform mat4 CollectorFrame;
uniform float ContactAngle;
uniform float ReserveFraction;
uniform vec3 Field; // containment, energy, integrated ring phase
uniform float ObservationExposure;
uniform float FogStart, FogEnd;
uniform vec4 FogColor;

out vec4 fragColor;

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
    float wake = sersFlow(collector, Activity, Rig, Wave, Nodes, EngineeringTier);
    float launch = sersPacketClock(float(collector), Field.z, PlasmaPhase);
    float ripple = sersPacket(launch - distance * .22);
    return halo * (.34 + .94 * ripple) * wake * (1.0 + Activity.y * .32);
}

vec3 thermalEmission(float logTemperature) {
    float release = smoothstep(.018, .16, logTemperature);
    vec3 core = mix(StellarContinuum.rgb, vec3(1.0, .988, .954), release);
    if (StellarThermal.x == 0.0) {
        // Fictional continuum: overlapping white and gold components with their own field response.
        return core * exp2(2.9 * logTemperature);
    }
    float logY;
    // The visible continuum can form above the effective photosphere in an absorbing envelope.
    vec3 rgb = stellarBlackbody(Blackbody, StellarThermal.x * exp2(logTemperature - StellarLimb.w), logY);
    return mix(rgb * clamp(exp2((logY - StellarThermal.w) * .60), .48, 1.84),
            core * exp2(2.9 * logTemperature), StellarContinuum.a);
}

vec3 photosphere(vec3 n) {
    float mu = clamp(dot(n, normalize(EyeLocal - localPosition)), 0.0, 1.0);
    float lat = n.y;
    float phase = PlasmaPhase;
    float spin = mod(StellarAge * (.00604 - .00167 * lat * lat * StellarConvection.z), 6.28318530718);
    vec3 p = n;
    p.xz = mat2(cos(spin), -sin(spin), sin(spin), cos(spin)) * p.xz;
    vec3 slowClock = vec3(cos(phase), sin(phase), sin(2.0 * phase));
    vec3 fastClock = vec3(sin(4.0 * phase), cos(3.0 * phase), sin(5.0 * phase));
    vec3 clock = mix(slowClock, fastClock, StellarConvection.w);

    float pixel = stellarFootprint(p);
    vec4 circulation = stellarSimplex(p * 3.7 + slowClock * .38);
    vec3 curl = cross(circulation.yzw, normalize(vec3(.26, .92, .29)));
    vec3 advected = p + curl * (.053 * StellarConvection.z);
    advected += .038 * vec3(sin(7.2 * p.y + 2.0 * p.z + clock.x),
            sin(6.7 * p.z + 3.5 * p.x + clock.y), cos(8.1 * p.x + 2.2 * p.y + clock.z));
    float macro = circulation.x * stellarBand(pixel * 3.7);
    float scaled = StellarConvection.x;
    vec3 convect = advected * scaled + clock * .55;
    float footprint = stellarFootprint(convect);
    float flow = stellarFbm(convect * vec3(.77, .52, .77), fastClock * .41, footprint * .72);
    float cells = 0.0;
    float cellGain = StellarConvection.y * smoothstep(.08, .28, StellarConvection.y) * stellarBand(footprint)
            * (.65 + .35 * clamp(SurfaceDetail, 0.0, 1.0));
    if (cellGain > .025) {
        vec2 site = stellarCells(convect, clock);
        float boundary = smoothstep(.02, .28 + .30 * footprint, site.y - site.x);
        float upflow = 1.0 - smoothstep(.20, .84, site.x);
        cells = (.56 * boundary + .44 * upflow - .54) * cellGain;
    }
    float grainPixel = footprint * 3.1;
    float micro = 0.0;
    float fine = stellarBand(grainPixel) * smoothstep(.08, 1.1, SurfaceDetail);
    if (fine > .005) micro = .12 * stellarNoise(convect * 3.1 + fastClock + vec3(flow * .31)) * fine;
    float belt = 1.0 - smoothstep(.20, .68, abs(p.y + .15 * flow));
    float active = smoothstep(.45, .73, macro + .21 * flow) * belt * StellarMagnetism.w;
    float contained = StellarMagnetism.z * sin(18.0 * p.y + 5.0 * p.z + 6.0 * flow)
            * (.46 + .54 * cos(3.0 * phase + 4.0 * macro)) * stellarBand(pixel * 18.0);
    float eventPhase = .5 + .5 * cos(5.0 * phase + (5.0 + 12.0 * StellarMagnetism.y) * macro);
    float flare = active * pow(eventPhase, 7.0) * (1.0 + .20 * Activity.y);
    float contact = collectorHeating(mat3(CollectorFrame) * n);
    float thermal = .54 * macro + .72 * flow + 1.42 * cells + micro + .37 * contained
            + 1.65 * flare - .32 * active + .28 * contact;
    float temperature = StellarThermal.z * thermal - .073 * (1.0 - ReserveFraction);
    float limb = 1.0 - StellarLimb.x * (1.0 - mu) - StellarLimb.y * (1.0 - mu) * (1.0 - mu);
    vec3 spectrum = thermalEmission(temperature);
    float rim = pow(1.0 - mu, 4.0) * StellarLimb.z;
    spectrum += StellarLines.rgb * rim * (.66 + .34 * flow);
    float contrast = 1.0 + .22 * macro + .21 * flow + .49 * cells + .14 * contained;
    return spectrum * (StellarThermal.y * limb * contrast * mix(.68, 1.0, ReserveFraction))
            + thermalEmission(.13 + temperature) * (.76 * flare + .13 * contact + .13 * Field.y * rim);
}

void main() {
    bool surface = uv.x < 1.0;
    float fog = linear_fog_fade(vertexDistance, FogStart, FogEnd);
    float surfaceContact = 0.0;
    vec4 light;
    if (surface) {
        vec3 photosphericLight = photosphere(normalize(localPosition));
        photosphericLight = mix(photosphericLight, StellarInspectionColor.rgb * dot(photosphericLight, STELLAR_LUMA),
                StellarInspectionColor.a);
        light = vec4(mix(stellarDecode(FogColor.rgb), photosphericLight, fog), 1.0);
    } else {
        light = coronaVolume(localPosition.xy, surfaceContact) * fog * tint.a;
    }
    vec3 radiance = light.rgb * ObservationExposure;
    vec3 color = radiance;
    if (StellarLinear < .5) {
        vec3 mapped = stellarToneMap(radiance);
        // The LDR destination photosphere has already gone through the exposure shoulder.
        // Across that disk, approximate the remaining display headroom with a small linear increment.
        color = mix(stellarEncode(mapped), mapped * .095, CoronaQuality.z < .5 ? surfaceContact : 0.0);
        color = clamp(color + stellarDither(gl_FragCoord.xy)
                * smoothstep(0.0, .025, dot(color, STELLAR_LUMA)) / 255.0, 0.0, 1.0);
    }
    fragColor = vec4(color, light.a);
}
