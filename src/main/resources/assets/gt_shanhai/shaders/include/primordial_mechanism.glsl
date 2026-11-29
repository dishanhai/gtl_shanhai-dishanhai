float primordialBand(float radius, float inner, float outer, float pixel) {
    return smoothstep(inner - pixel, inner + pixel, radius)
         * (1.0 - smoothstep(outer - pixel, outer + pixel, radius));
}

vec3 primordialGear(vec2 p, int teeth, float pitch, float depth, float spin, float flood, float pixel) {
    float radius = max(length(p), pixel);
    float angle = atan(p.y, p.x + .00001);
    float chord = cos(float(teeth) * (angle - spin));
    float edge = pitch + depth * smoothstep(-.18, .23, chord);
    float metal = primordialBand(radius, pitch * .71, edge, pixel);
    float rim = line(radius - edge + .009, pixel * .7, pixel) * metal;
    float bevel = line(radius - pitch * .74, pixel, pixel) * metal;
    float tangent = clamp(.52 + .36 * cos(angle + 1.0) + .11 * cos(2.0 * angle - .37), .04, 1.0);
    float brushing = .5 + .5 * cos((radius - pitch) * 730.0 + chord * .13);
    float filtered = 1.0 - smoothstep(.38, 1.3, fwidth(radius) * 730.0);
    return vec3(.588, .451, .259) * metal * (tangent + brushing * filtered * .12) * (.55 + flood * .45)
         + vec3(.886, .773, .545) * (rim * tangent * .60 + bevel * .24);
}

vec3 primordialMechanism(vec2 p, vec2 page, vec2 aspect, float pixel, float time, float quality) {
    const vec3 bronze = vec3(.588, .451, .259);
    const vec3 gold = vec3(.886, .773, .545);
    const vec3 blue = vec3(.220, .431, .784);
    const vec3 existence = vec3(.878, .945, 1.0);
    float boot = PrimordialBoot;
    float power = clamp(Scene.z, 0.0, 1.0);
    float radius = length(p);
    float theta = atan(p.y, p.x + .000001);
    vec2 plate = page * aspect;
    vec2 brick = plate * vec2(5, 13);
    brick.x += .5 * mod(floor(brick.y), 2.0);
    vec2 edge = min(fract(brick), 1.0 - fract(brick));
    float seam = 1.0 - smoothstep(.009, .032 + pixel * 6.0, min(edge.x, edge.y));
    float brushed = plate.x * 166.0 + sin(plate.y * 9.0) * 1.5;
    float grain = cos(brushed) * (1.0 - smoothstep(.5, 2.0, fwidth(brushed)));
    vec3 color = vec3(.063, .055, .047);
    color += bronze * (.043 + (.023 * grain * quality) - .037 * seam);
    color += bronze * .075 * exp(-radius * 3.0) * smoothstep(.0, .17, boot);

    if (radius < .73) {
        float engage = smoothstep(.11, .36, boot);
        float drive = smoothstep(.26, .49, boot);
        float rotation = time * 2.0;
        float illumination = smoothstep(.05, .70, power);
        vec2 axle = vec2(.887, -.462) * mix(.65, .444, drive);
        vec2 offset = p - axle;
        float shaft = length(offset);
        color *= 1.0 - .42 * exp(-abs(radius - .293) * 36.0) * engage;
        color *= 1.0 - .47 * exp(-abs(shaft - .107) * 28.0) * drive;
        color += primordialGear(p, 24, mix(.416, .309, engage), .022, rotation, illumination, pixel) * engage;
        color += primordialGear(offset, 8, .103, .017, -rotation * 3.0 + .21, illumination, pixel) * drive;
        color += bronze * primordialBand(shaft, .034, .063, pixel) * drive * .66;
        vec2 carrier = vec2(.9239 * p.x + .3827 * p.y, -.3827 * p.x + .9239 * p.y);
        carrier.y *= 1.30;
        float innerAngle = atan(carrier.y, carrier.x + .00001);
        float tines = smoothstep(.39, .64, cos((innerAngle + time * 3.0) * 6.0));
        color += gold * primordialBand(length(carrier), .169 - .032 * tines, .204, pixel)
                 * drive * (.21 + .20 * cos(innerAngle - .7));

        if (quality > .18 && boot > .30) {
            vec2 steam = p - vec2(0.0, -.22 - .04 * sin(time * 8.0));
            float vapor = exp(-18.0 * abs(steam.x + .045 * sin(steam.y * 17.0 + rotation))
                              - 10.0 * abs(steam.y));
            color += existence * vapor * quality * (.10 + power * .16)
                     * smoothstep(.30, .46, boot) * (1.0 - smoothstep(.68, .96, boot) * .83);
        }

        float ignite = smoothstep(.42, .60, boot) * (.035 + .965 * smoothstep(.02, .65, power));
        float pulse = .86 + .14 * cos(time * 9.0);
        float core = 1.0 - smoothstep(.066 - pixel, .066 + pixel, radius);
        vec2 lens = p * vec2(1.14, .84) / (1.0 + .22 * exp(-radius * 10.0) * ignite);
        color += blue * (core * .66 + .46 * exp(-radius * 13.0)) * ignite * pulse;
        color += existence * (line(length(lens) - .066, pixel, pixel) * .67
                 + .73 * exp(-dot(lens, lens) * 1050.0)) * ignite;

        float projection = smoothstep(.57, .76, boot) * ignite;
        vec2 orbit = vec2(.866 * lens.x - .5 * lens.y, .5 * lens.x + .866 * lens.y);
        float diamond = line(abs(lens.x) + abs(lens.y) - .238, pixel * .72, pixel);
        float causal = line(length(orbit * vec2(.84, 1.62)) - .204, pixel * .8, pixel);
        float second = line(length(carrier * vec2(1.22, .87)) - .251, pixel * .52, pixel);
        color += blue * (diamond * .57 + causal * (.73 + .22 * cos(theta * 3.0 - rotation))
                         + second * (.31 + .22 * cos(theta * 4.0 + time * 4.0))) * projection;
        if (quality > .42 && boot > .69) {
            float images = 0.0;
            for (int i = 0; i < 4; ++i) {
                float a = float(i) * 1.570796 + time;
                vec2 q = p - vec2(cos(a), sin(a)) * .225;
                images += line(abs(q.x) + abs(q.y) - .030, pixel * .7, pixel);
            }
            color += existence * images * quality * (.20 + .40 * power) * smoothstep(.69, .88, boot) * ignite;
        }
        color += gold * line(radius - .218, pixel * 1.4, pixel) * Reveal.w * ignite * .29;
    }
    return color;
}
