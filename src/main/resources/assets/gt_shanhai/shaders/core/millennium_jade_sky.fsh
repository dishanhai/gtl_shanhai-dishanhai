#version 150

in vec2 uv;
out vec4 fragColor;
// Panel size in GUI units, 14.4 s phase, opacity including the user's background intensity.
uniform vec4 Sky;
uniform float Motif;
const float TAU = 6.28318531;

float seed(vec2 cell) {
    vec3 p = fract(vec3(cell.xyx) * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float star(vec2 v, float size, float aa) {
    vec2 p = abs(v) / size;
    return 1. - smoothstep(1. - aa / size, 1. + aa / size,
                            p.x * 1.16 + p.y + 7. * p.x * p.y);
}

float stroke(float d, float thickness, float aa) {
    return 1. - smoothstep(max(0., thickness - aa), thickness + aa, abs(d));
}

void main() {
    vec2 p = uv * (Sky.xy - 2.) + 1.;
    float t = TAU * Sky.z;
    float aa = max(.12, fwidth(p.x) * .62);
    float seedAngle = Motif * 1.718;
    float wash = .5 + .5 * cos(seedAngle);
    vec3 dusk = mix(vec3(.205,.188,.366), vec3(.115,.313,.404), wash);
    vec3 dawn = vec3(.98,.735,.425);
    vec3 haze = vec3(.45,.692,.85);
    vec3 night = vec3(.035,.074,.135);

    // An uneven, layered band of gouache above the readings. The two edges drift independently.
    float x = uv.x;
    float y = p.y;
    float top = 1. - smoothstep(30.,47.,y);
    float sway = 1.65 * sin(t + 6. * x + seedAngle) + .85 * sin(2. * t - 9. * x);
    float bank = y - 33. + 29. * x - 5. * sin(6. * x - .7) - sway;
    float tooth = .22 * sin(.62 * p.x) + .11 * sin(1.72 * p.x + .32 * p.y);
    float edge = bank + tooth;
    float band = smoothstep(-16., -1., bank) * (1. - smoothstep(3., 16., bank));
    float pools = (.20 + .33 * band + .21 * (1. - smoothstep(2., 2.9, edge))
                      + .11 * (1. - smoothstep(-3., -2.5, edge + sin(x * 19. + t))));
    vec3 ink = mix(night, dusk, pools * top);
    ink += vec3(.062,.042,.087) * band * top;

    // Wide arcs leave the middle of the instrument strip free. The near limb is lit at grazing angles.
    vec2 q = vec2(p.x - Sky.x - 11., y + 19.);
    float radius = length(q);
    float r = radius - 54. + .34 * sin(q.x * .29) + .15 * sin(q.y * .68);
    float limb = (1. - smoothstep(-1.,0.,r)) * smoothstep(-24.,0.,r);
    float rim = stroke(r,.31,aa);
    ink += top * (dusk * .67 * limb + mix(haze,dawn,.54) * rim * .56);
    float orbit = r - 11. - 2. * sin(t + seedAngle);
    float fine = stroke(orbit,.17,aa) + .58 * stroke(orbit - 5.3,.14,aa);
    ink += haze * fine * top * .38;
    // Star on the orbit passes outside the visible arc, fading at both ends.
    float angle = 2.92 - .96 * fract(Sky.z * 2. + .17);
    vec2 light = (65. + 2. * sin(t + seedAngle)) * vec2(cos(angle),sin(angle));
    float transit = smoothstep(6.,15.,light.y - 19.) * (1. - smoothstep(32.,39.,light.y - 19.));
    ink += dawn * transit * (star(q - light, 3., aa) + .28 * stroke(orbit,.42,aa)
                                  * (1. - smoothstep(.5,11.,length(q - light))));

    // Fixed paper grain and sparse stars. Only their brightness and arm length change.
    vec2 cell = floor(p / 15.);
    float pick = seed(cell + Motif);
    vec2 spot = fract(p / 15.) - (.2 + .6 * vec2(pick, seed(cell + 8.)));
    float pulse = .5 + .5 * sin(t * 3. + 29. * pick);
    float sparkle = pick > .81 ? star(spot * 15., 1.15 + 1.04 * pulse, aa)
                               : stroke(length(spot * 15.), .24 + .16 * pulse, aa);
    float coast = smoothstep(.66,1.,x);
    float sky = top * (.43 + .57 * coast) + .12 * coast;
    ink += mix(haze,dawn,pick) * sparkle * (.35 + .48 * pulse) * sky;

    // A quieter return stroke in the foot margin, below the scale.
    float foot = Sky.y - y;
    float tide = foot - 1. - 12. * x * x + 1.6 * sin(8. * x - t);
    ink += dusk * .41 * (1. - smoothstep(-6., 7., tide));
    ink += haze * .25 * coast * stroke(tide + .45 * tooth,.24,aa);
    ink += (seed(floor(p * 2.)) - .5) * .028;
    float amount = max(top, max(.18 * coast, 1. - smoothstep(7.,19.,foot)));
    fragColor = vec4(clamp(ink,0.,1.), Sky.w * amount);
}
