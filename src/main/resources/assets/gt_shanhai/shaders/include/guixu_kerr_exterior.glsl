// Coverage of an unresolved luminous rim, also used by the white compatibility pass.
float exteriorBand(float offset, float halfWidth, float footprint) {
    return clamp(.5 + (offset + halfWidth) / footprint, 0.0, 1.0)
         - clamp(.5 + (offset - halfWidth) / footprint, 0.0, 1.0);
}

vec4 exteriorGlint(vec2 px) {
    float d = length(px - uExterior.yz);
    float pixel = max(fwidth(d), 1.0);
    float shadow = clamp(.5 + (.83 - d) / pixel, 0.0, 1.0);
    float ring = exteriorBand(d - 1.24, .34, pixel);
    float power = clamp(uDiskGain * 2.0 * uDiskPhysics.x * uDiskPhysics.w, 0.0, 1.0);
    return vec4(vec3(1.0, .65, .31) * ring * .85 * power, clamp(shadow + .65 * ring * power, 0.0, 1.0));
}

float exteriorDepth(vec3 eye, vec3 view, float distance) {
    vec4 clip = uProjMat * vec4(eye + view * (distance * .5 * uRs), 1.0);
    return clamp(.5 + .5 * clip.z / max(clip.w, 1e-6), 0.0, 1.0);
}

float exteriorSceneLimit(vec2 px, vec3 eye, vec3 view) {
    vec2 local = px - uBgRect.xy;
    if (uDepthGate <= .5 || any(lessThan(local, vec2(0.0)))
        || any(greaterThanEqual(local, uBgRect.zw))) return 1e20;
    float depth = texelFetch(SceneDepth, min(ivec2(local), textureSize(SceneDepth, 0) - 1), 0).r;
    if (depth == 1.0) return 1e20;
    vec4 scene = uInvProj * vec4(px / uScreenSize * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    return max(0.0, dot(scene.xyz / scene.w - eye, view) * (2.0 / uRs));
}

vec2 exteriorCylinder(vec3 p, vec3 ray, float radius) {
    float a = dot(ray.xy, ray.xy);
    if (a < 1e-8) return dot(p.xy, p.xy) < radius * radius ? vec2(-1e6, 1e6) : vec2(1.0, -1.0);
    float center = -dot(p.xy, ray.xy) / a;
    float crossZ = p.x * ray.y - p.y * ray.x;
    float reach = radius * radius * a - crossZ * crossZ;
    if (reach <= 0.0) return vec2(1.0, -1.0);
    float halfSpan = sqrt(reach) / a;
    return vec2(center - halfSpan, center + halfSpan);
}

// Integrate a chord through the atmosphere of the disk. Split at the actual
// inner cavity so a grazing ray can see both walls without sampling empty space.
void exteriorGas(vec3 p, vec3 ray, float t0, float t1, float outer, float thickness, inout vec4 light) {
    if (t1 <= t0 || light.a < .008) return;
    for (int i = 0; i < 3; ++i) {
        float a = mix(t0, t1, float(i) / 3.0);
        float b = mix(t0, t1, float(i + 1) / 3.0);
        vec3 mid = p + ray * (.5 * (a + b));
        float r = sqrt(max(dot(mid.xy, mid.xy) - SPIN * SPIN, ISCO * ISCO));
        float h = max(.014, thickness * r);
        float za = (p.z + ray.z * a) / h, zb = (p.z + ray.z * b) / h;
        if (min(abs(za), abs(zb)) > 3.3 && za * zb > 0.0) continue;
        float dz = zb - za;
        float column = abs(dz) > .06
            ? .88622693 * (erfApprox(zb) - erfApprox(za)) / dz
            : exp(-.25 * (za + zb) * (za + zb));
        float angle = atan(mid.y, mid.x) + .25 * mid.z / r;
        float omega = ROTATION / (r * sqrt(r) + SPIN * ROTATION);
        float logR = log(r);
        float detail = 1.0 - smoothstep(.13, .55, (b - a) / r);
        float structure = mix(emissivityPattern(angle - omega * (uTime.x + 64.0), logR, uTime.y - 1.0, detail),
                              emissivityPattern(angle - omega * uTime.x, logR, uTime.y, detail),
                              smoothstep(0.0, 64.0, uTime.x));
        float edge = smoothstep(ISCO, ISCO + .7, r) * (1.0 - smoothstep(.74 * outer, outer, r));
        float opacity = 1.0 - exp(-column * (b - a) * edge * structure
                                  * (5.0 / r) * min(1.0, 11.0 / r) * uDiskPhysics.w * uDiskPhysics.x);
        // Orbital velocity and thermal gradients are evaluated at the same gas
        // position for the foreground and for every deflected image.
        float approach = ROTATION * (mid.x * ray.y - mid.y * ray.x) / r;
        float beaming = clamp(1.0 + .62 * approach / sqrt(max(r * .14, 1.0)), .43, 1.68);
        float thermal = sqrt(5.5 / r);
        float heat = thermal * beaming * pow(uDiskPhysics.z / 9400.0, .38) * (1.0 + .28 * uDiskHeat);
        vec3 color = mix(vec3(1.0, .095, .034), vec3(1.0, .79, .46), smoothstep(.34, 1.36, heat));
        float brightness = 3.0 * uDiskGain * thermal * thermal * min(1.0, 10.0 / r);
        light.rgb += light.a * opacity * color * (brightness * structure * beaming);
        light.a *= 1.0 - opacity;
    }
}

void exteriorChord(vec3 p, vec3 ray, vec2 range, float inner, float outer, inout vec4 light) {
    if (range.y <= range.x || light.a < .008) return;
    float thickness = uDiskPhysics.y;
    float bound = max(.042, 3.3 * thickness * outer);
    if (abs(ray.z) > 1e-5) {
        vec2 z = (vec2(-bound, bound) - p.z) / ray.z;
        range = vec2(max(range.x, min(z.x, z.y)), min(range.y, max(z.x, z.y)));
    } else if (abs(p.z) >= bound) {
        return;
    }
    vec2 shell = exteriorCylinder(p, ray, outer);
    range = vec2(max(range.x, shell.x), min(range.y, shell.y));
    if (range.y <= range.x) return;
    // Limit quadrature to the dense part of the flared disk. At a shallow
    // angle the original chord remains, so optical depth increases edge-on.
    float mid = clamp(-p.z / (abs(ray.z) > 1e-5 ? ray.z : 1e-5), range.x, range.y);
    float r = length((p + ray * mid).xy);
    float slope = abs(ray.z) - 3.3 * thickness * length(ray.xy);
    if (slope > .05) {
        float localLimit = 3.3 * max(.014, thickness * r) / slope;
        range = vec2(max(range.x, mid - localLimit), min(range.y, mid + localLimit));
    }
    vec2 cavity = exteriorCylinder(p, ray, inner);
    if (cavity.y <= cavity.x || cavity.y <= range.x || cavity.x >= range.y) {
        exteriorGas(p, ray, range.x, range.y, outer, thickness, light);
    } else {
        exteriorGas(p, ray, range.x, cavity.x, outer, thickness, light);
        exteriorGas(p, ray, cavity.y, range.y, outer, thickness, light);
    }
}

vec4 drawKerrExterior(vec2 px) {
    mat3 basis;
    vec3 observer, ray;
    cameraRay(px, basis, observer, ray);
    vec3 view = basis * ray;
    vec3 eye = uInvProj[2].xyz / uInvProj[2].w;
    float closest = -dot(observer, ray);
    if (uShadowPixels <= 1.1 && uCaptureDepthOnly <= .5) {
        if (uKerrDepth > .5) gl_FragDepth = exteriorDepth(eye, view, max(closest, 0.0));
        return exteriorGlint(px);
    }
    // A closest-point origin keeps world-space positions accurate even when
    // the observer is thousands of gravitational radii from the disk.
    vec3 impact = cross(ray, cross(observer, ray));
    float b = length(impact);
    float outer = sqrt(uOuterDisk * uOuterDisk + SPIN * SPIN);
    float inner = sqrt(ISCO * ISCO + SPIN * SPIN);
    float bound = max(18.0, outer * length(vec2(1.0, 3.3 * uDiskPhysics.y)));
    bool inVolume = b < bound && (closest > 0.0 || length(observer) < bound);
    float margin = shadowMargin(observer, ray, vec3(0.0));
    vec2 slope = vec2(dFdx(margin), dFdy(margin));
    float grad = length(slope);
    float visible = shadowVisibility(margin / max(grad, 1e-8), slope / max(grad, 1e-8));
    if (!inVolume && visible >= 1.0) return vec4(0.0);

    float sceneEnd = exteriorSceneLimit(px, eye, view) - closest;
    float captureT = max(-closest, -sqrt(max(0.0, HORIZON * HORIZON + SPIN * SPIN - b * b)));
    bool lensVisible = sceneEnd > captureT;
    if (uCaptureDepthOnly > .5) {
        if (visible >= .5 || !lensVisible) discard;
        if (uKerrDepth > .5) gl_FragDepth = exteriorDepth(eye, view, closest + captureT);
        return vec4(0.0);
    }

    vec4 light = vec4(0.0, 0.0, 0.0, 1.0);
    float first = max(-closest, -sqrt(max(0.0, bound * bound - b * b)));
    bool disk = inVolume && uDiskGain > 0.0 && uDiskPhysics.x * uDiskPhysics.w > 0.0;
    if (disk) {
        // Integrate the incoming sight line, including rays starting in the disk.
        float end = visible < .5 ? captureT : max(0.0, -closest);
        exteriorChord(impact, ray, vec2(first, min(end, sceneEnd)), inner, outer, light);
    }

    // A compact bending model joins two tangent rays by an orbit around the
    // hole. The chords sample the same 3-D gas as the incoming ray. A strong
    // turn by a grazing escape ray exposes the back and underside of the disk.
    vec3 exitRay = ray;
    if (lensVisible && visible > 0.0 && closest > 0.0 && b > .001) {
        vec3 radial = impact / b;
        float axial = cross(radial, ray).z;
        float bendCore = 5.19615 + (1.7 * axial - .35 * SPIN) * SPIN;
        float separation = max(0.0, b - bendCore);
        float pull = 4.0 / b + 4.0 * exp(-separation / 1.05);
        float turn = 2.85 * (1.0 - exp(-pull / 2.85)) * smoothstep(0.0, 4.0, closest)
             * (1.0 - smoothstep(6.5, 13.0, b));
        vec2 rotation = vec2(cos(turn), sin(turn));
        vec3 exitPoint = impact * rotation.x + (b * rotation.y) * ray;
        exitRay = ray * rotation.x - radial * rotation.y;
        if (disk && light.a > .008) {
            vec4 lensed = vec4(0.0, 0.0, 0.0, 1.0);
            if (turn > .025) {
                // Equal-angle chords avoid a sharp kink at closest approach.
                vec2 stepAngle = vec2(cos(turn / 3.0), sin(turn / 3.0));
                vec3 start = impact;
                vec3 tangent = ray;
                for (int i = 0; i < 3; ++i) {
                    vec3 stop = start * stepAngle.x + tangent * (b * stepAngle.y);
                    vec3 chord = stop - start;
                    float span = length(chord);
                    float s0 = dot(start, ray), s1 = dot(stop, ray);
                    // Scene depth is measured on the original camera ray.
                    float portion = sceneEnd >= s1 ? 1.0 : clamp((sceneEnd - s0) / max(s1 - s0, 1e-5), 0.0, 1.0);
                    exteriorChord(start, chord / max(span, 1e-5), vec2(0.0, span * portion), inner, outer, lensed);
                    tangent = tangent * stepAngle.x - (start / b) * stepAngle.y;
                    start = stop;
                }
            }
            float exitDepth = dot(exitPoint, ray);
            if (sceneEnd > exitDepth) {
                float tail = rotation.x > .05 ? (sceneEnd - exitDepth) / rotation.x : 2.0 * bound;
                exteriorChord(exitPoint, exitRay, vec2(0.0, min(2.0 * bound, tail)), inner, outer, lensed);
            }
            light.rgb += light.a * lensed.rgb * visible;
            light.a *= mix(1.0, lensed.a, visible);
        }
    } else if (disk && closest <= 0.0 && visible >= .5) {
        exteriorChord(impact, ray, vec2(first, sceneEnd), inner, outer, light);
    }
    if (lensVisible) light.a *= visible;

    float renderT = max(-closest, captureT);
    if (disk && light.a < .9999) renderT = min(renderT, first);
    if (uKerrDepth > .5) gl_FragDepth = exteriorDepth(eye, view, closest + renderT);

    float skyCoverage = 0.0;
    vec3 incoming = vec3(0.0);
    float edge = (1.0 - smoothstep(15.0, 18.0, b)) * traceCoverage(px);
    if (lensVisible && closest > 0.0 && edge > 0.0 && light.a > .001) {
        float lensDepth = uKerrDepth > .5 ? exteriorDepth(eye, view, closest) : uHoleDepth;
        incoming = background(px, view, vec4(basis * exitRay, 1.0), edge, edge, true, false, 1.0,
                              lensDepth, skyCoverage);
        skyCoverage *= edge;
    }
    vec3 source = toneMap(uDisplay.x * light.rgb);
    vec3 scene = displayEncode(clamp(source + incoming * light.a, 0.0, 1.0));
    return vec4(mix(displayEncode(source), scene, skyCoverage), 1.0 - light.a * (1.0 - skyCoverage));
}
