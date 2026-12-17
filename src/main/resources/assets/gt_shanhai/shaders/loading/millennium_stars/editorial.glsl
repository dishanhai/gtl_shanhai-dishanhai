// Irregular pinpricks, with a few longer, slightly tilted four-point stars.
float inkFlare(vec2 p, float aa) {
    vec2 b = abs(p);
    float shape = b.x + .68 * b.y + 3.7 * b.x * b.y;
    return 1. - smoothstep(2.1, 3.8, shape);
}

// A small block-printed planet. Occlude only the far half of its orbit.
vec3 ringedPrint(vec3 paper, vec2 p, float aa, float tooth) {
    p = mat2(.93,-.367,.367,.93) * p;
    float d = length(p) + .0012 * tooth;
    float orbit = length(p * vec2(1., 4.2)) - .061 + .001 * tooth;
    vec3 brass = vec3(.99,.73,.34);
    float ring = nib(orbit, .0037, 2. * aa);
    if (p.y > 0.) paper = mix(paper, brass, ring);
    float band = p.y + .22 * p.x + .002 * sin(p.x * 72. + 3. * uInkPhase);
    vec3 clay = mix(vec3(.74,.29,.19), vec3(1.,.68,.34), smoothstep(-.028,.019,band));
    clay *= .84 + .16 * smoothstep(-.5,.8,sin(520. * band + tooth));
    clay += nib(band - .012, .002, aa) * vec3(.22,.20,.13);
    paper = mix(paper, clay, nib(d, .032, aa));
    paper = mix(paper, brass, nib(d - .032, .0012, aa));
    if (p.y <= 0.) paper = mix(paper, vec3(1.,.87,.54), ring);
    return paper;
}

vec3 paintSky(vec2 st, vec2 p, float aa, float tooth, float wash) {
    vec3 night = vec3(.042,.068,.154);
    float aspect = uResolution.x / uResolution.y;
    float t = uInkPhase;
    vec3 sky = night + vec3(.034,.048,.083) * wash;

    // Sweep a sea-green and indigo Milky Way around the open centre.
    float x = st.x;
    float crest = .48 + .32 * sin(6.9 * x - 2.45 + .075 * sin(3. * t))
                      + .067 * sin(15. * x - 1.1 - .22 * cos(4. * t));
    float h = st.y - crest + .095 * (wash - .5);
    float bristle = inkNoise(vec2(15. * p.x + sin(5. * t), 75. * h));
    float edge = h + .017 * (bristle - .5) + .003 * tooth;
    float roll = 12. * x - 6. * t + 8. * h;
    float field = edge + .016 * sin(roll);
    float pigment = .55 + .45 * bristle + .22 * tooth;
    vec3 blue = mix(vec3(.13,.18,.46), vec3(.07,.46,.55), smoothstep(-.12,.15,h));
    vec3 river = blue * (.31 * nib(edge, .18, .09) + .42 * nib(field, .095, .025));
    river += vec3(.09,.34,.33) * nib(field - .046, .027, .009);
    river -= vec3(.04,.06,.09) * nib(edge + .032, .016, .005);
    // Interrupted pencil contours drift along the painted banks.
    float stroke = sin(286. * field + 1.8 * sin(roll) + .62 * tooth);
    river += vec3(.19,.26,.30) * smoothstep(.75,1.,stroke) * nib(field,.137,.044)
             * smoothstep(.23,.77,bristle);
    float gilt = nib(edge - .102, .0017, 1.5 * aa) + .58 * nib(edge - .116, .001, aa);
    river += vec3(.96,.64,.27) * gilt * smoothstep(.12,.6,bristle);
    float margin = smoothstep(.02,.24,st.y) * (1. - smoothstep(.76,.94,st.y));
    sky += river * pigment * uDensity * (.45 + .55 * margin);

    // Scored arcs across the southern sky, with beads travelling along them.
    vec2 q = p - vec2(aspect * .58,.93);
    float orbit = length(q) - .82 + .003 * wash + tooth * .0015;
    float dash = sin(162. * q.x + 5. * q.y - 9. * t);
    sky += vec3(.76,.48,.22) * (.45 * nib(orbit,.00085,aa)
           + nib(orbit + .018,.0014,aa) * smoothstep(.76,.95,dash)) * (.45 + .55 * wash);
    sky += inkField(p, .137, aa, vec3(.45,.78,.85), vec3(1.,.76,.38),
                    .53 + .43 * margin, .16 + .52 * nib(edge,.08,.06));
    vec2 moon = p - vec2(aspect * .934,.694);
    if (aspect > 1.1 && abs(moon.x) < .075 && abs(moon.y) < .075)
        sky = ringedPrint(sky, moon, aa, tooth);
    return sky;
}
