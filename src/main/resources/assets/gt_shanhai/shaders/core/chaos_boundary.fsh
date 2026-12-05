#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform vec4 Field; // Time, field strength, extraction, sphere radius.
uniform int ExtractorMask;
uniform int LinearTarget;
out vec4 fragColor;

vec3 unproject(vec2 ndc, float depth) {
    vec4 p = ClipToLocal * vec4(ndc, depth, 1.0);
    return p.xyz / p.w;
}

void main() {
    vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
    vec3 start = unproject(ndc, -1.0);
    vec3 ray = normalize(unproject(ndc, .5) - start);
    float b = dot(start, ray);
    float circle = (b * b - dot(start, start)) / (Field.w * Field.w) + 1.0;
    float aa = max(.00008, fwidth(circle));
    if (circle < -aa) discard;
    float halfChord = sqrt(max(0.0, circle));
    float nearSurface = -b - halfChord * Field.w;
    float farSurface = -b + halfChord * Field.w;
    if (farSurface <= 0.0) discard;
    bool inside = nearSurface < 0.0;
    vec3 hit = start + ray * (inside ? farSurface : nearSurface);
    vec3 n = normalize(hit);
    vec4 depth = LocalToClip * vec4(hit, 1.0);
    gl_FragDepth = clamp(.5 + .5 * depth.z / depth.w, 0.0, 1.0);

    float coverage = smoothstep(-aa, aa, circle);
    // One narrow interface in screen space, even at grazing incidence or far LOD.
    float limb = exp(-max(0.0, circle) / max(.00065, .78 * aa));
    float phase = 6.2831853 * fract(Field.x * (3460.0 / 18000.0));
    float calibration = .81 + .19 * cos(dot(n, vec3(3.6, -1.9, 2.5)) - phase);
    vec3 a = abs(n);
    int axis = a.x >= max(a.y, a.z) ? 0 : a.y >= a.z ? 1 : 2;
    float proximity = n[axis];
    int portIndex = 2 * axis + (proximity > 0.0 ? 1 : 0);
    float port = float((ExtractorMask >> portIndex) & 1);
    float distanceToAxis = sqrt(max(0.0, 1.0 - proximity * proximity));
    float clock = phase + float(portIndex) * 1.21;
    vec2 face = axis == 0 ? n.yz : axis == 1 ? n.zx : n.xy;
    face /= max(distanceToAxis, .0001);
    float lobe = dot(face, vec2(cos(clock), sin(clock)));
    float shear = .009 * (2.0 * lobe * lobe - 1.0) * Field.z;
    float footprint = max(.003, .76 * fwidth(distanceToAxis));
    float ridge = .055 + shear + .007 * sin(clock);
    float spring = (1.0 - smoothstep(0.0, footprint + .006, abs(distanceToAxis - ridge)))
            * (.010 + .010 * max(0.0, lobe));
    float contact = 1.0 - smoothstep(.007, .035, distanceToAxis);
    float wave = distanceToAxis * 17.0 - phase / 6.2831853 + shear * 10.0;
    float crest = 1.0 - smoothstep(.015, .14 + min(.16, footprint * 12.0), abs(fract(wave + .5) - .5));
    float exchange = Field.z * (.038 * contact + .020 * crest * max(.0, lobe)
            * (1.0 - smoothstep(.04, .18, distanceToAxis)));
    float interfaceLight = (inside ? .009 : .022) * limb;
    vec3 radiance = vec3(.42, .58, .91) * interfaceLight * calibration
            + port * (vec3(.54, .62, .91) * spring + vec3(1.0, .81, .54) * exchange);
    fragColor = vec4(chaosEmission(radiance * coverage * Field.y, LinearTarget), 1.0);
}
