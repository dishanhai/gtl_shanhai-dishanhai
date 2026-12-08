#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform mat4 ClipToLocal;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform vec4 Field; // Time, field strength, extraction, sphere radius.
uniform int ExtractorMask;
uniform int LinearTarget;
uniform int CompatibilityDepth;
uniform sampler2D SceneDepth;
uniform vec4 CopyRect;
out vec4 fragColor;

vec3 interfaceRadiance(vec3 n, float limb, bool inside) {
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
    float interfaceLight = (inside ? .013 : .042) * limb;
    return vec3(.45, .64, .96) * interfaceLight * calibration
         + port * (vec3(.68, .78, .99) * spring + vec3(.74, .88, 1.0) * exchange);
}

void main() {
    vec2 ndc = gl_FragCoord.xy * (2.0 / Viewport) - 1.0;
    vec3 start = pocketUnproject(ClipToLocal, ndc, -1.0);
    vec3 ray = normalize(pocketUnproject(ClipToLocal, ndc, .5) - start);
    float chord;
    vec2 surfaces = pocketSurfaces(start, ray, Field.w, chord);
    float aa = max(.00008, fwidth(chord));
    if (chord <= 0.0 || surfaces.y <= 0.0) discard;
    bool inside = surfaces.x <= 0.0;
    vec3 hit = start + ray * (inside ? surfaces.y : surfaces.x);
    gl_FragDepth = pocketDepth(LocalToClip, hit);
    if (CompatibilityDepth != 0 && pocketDepthHole(SceneDepth, gl_FragCoord.xy, CopyRect, gl_FragDepth)) discard;
    // Fade the front sheet before crossing the near plane and recover the inner
    // sheet over the same distance on the other side.
    float observerFade = smoothstep(0.0, 1.15, min(abs(surfaces.x), surfaces.y));
    float limb = exp(-chord / max(.038, 2.0 * aa)) * smoothstep(0.0, .028, chord) * .46;
    float coverage = smoothstep(0.0, aa, chord);
    vec3 radiance = interfaceRadiance(normalize(hit), limb, inside) * (coverage * observerFade * Field.y);
    fragColor = vec4(chaosEmission(radiance, LinearTarget), 1.0);
}
