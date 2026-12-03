uniform vec4 StellarLight; // normalized linear spectrum, photosphere radius
uniform vec3 StellarReceiver; // photometric gain, radiation radius, collector load
uniform vec4 CoronaReceiver; // integrated visible radiance and volume radius
uniform vec4 StellarOccluder0, StellarOccluder1, StellarOccluder2;
uniform float StellarLinear;

float stellarRingShadow(vec4 ring, vec3 outward, float distance, float radius, float halfThickness) {
    if (ring.w <= .01 || distance < ring.w + .07) return 1.0;
    float spread = max(.014, radius * (1.0 / ring.w - 1.0 / distance));
    float plane = abs(dot(outward, ring.xyz));
    return mix(.24, 1.0, smoothstep(halfThickness - spread, halfThickness + spread, plane));
}

vec3 stellarReceiver(vec3 display, vec3 point, vec3 normal, vec3 view, float collector) {
    vec3 base = stellarDecode(display);
    if (StellarLight.a > 0.0) {
        float d = max(length(point), .001);
        vec3 outward = point / d;
        float radiusRatio = min(StellarLight.a / d, .97);
        // Solid angle of the visible disk and a soft limb for grazing receivers.
        float solidAngle = 1.0 - sqrt(1.0 - radiusRatio * radiusRatio);
        float inward = dot(normal, -outward);
        float incidence = max(0.0, inward) + .15 * radiusRatio * smoothstep(-.03, .42, inward);
        if (incidence > .0) {
            float shadow = stellarRingShadow(StellarOccluder0, outward, d, StellarLight.a, .089)
                    * stellarRingShadow(StellarOccluder1, outward, d, StellarLight.a, .078)
                    * stellarRingShadow(StellarOccluder2, outward, d, StellarLight.a, .070);
            vec3 halfway = normalize(view) - outward;
            float halfCosine = dot(normal, halfway) * inversesqrt(max(dot(halfway, halfway), .00001));
            float highlight = pow(max(0.0, halfCosine), 14.0);
            float visibility = 1.0 - smoothstep(StellarReceiver.y * .74, max(.01, StellarReceiver.y), d);
            float flux = min(.43, 1.42 * solidAngle * StellarReceiver.x * visibility) * shadow;
            float transport = .05 * StellarReceiver.z * collector;
            base += StellarLight.rgb * ((.70 * base + .17) * incidence * flux
                    + .19 * highlight * flux + transport * incidence);
            float outerRatio = min(CoronaReceiver.a / d, .998);
            float coronaAngle = max(0.0, 1.0 - sqrt(1.0 - outerRatio * outerRatio) - solidAngle);
            float coronaShadow = stellarRingShadow(StellarOccluder0, outward, d, CoronaReceiver.a, .089)
                    * stellarRingShadow(StellarOccluder1, outward, d, CoronaReceiver.a, .078)
                    * stellarRingShadow(StellarOccluder2, outward, d, CoronaReceiver.a, .070);
            base += CoronaReceiver.rgb * coronaAngle * coronaShadow * visibility * (.6 * base + .4)
                    * (.84 * incidence + .16 * highlight);
        }
    }
    if (StellarLinear > .5) return base;
    return stellarEncode(base / max(1.0, max(base.r, max(base.g, base.b))));
}
