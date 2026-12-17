// Fold onto the nearest of six crystal branches. Each tip carries two barbs.
float inkFlare(vec2 p, float aa) {
    vec2 q = abs(p);
    if (q.x > .57735 * q.y) q = abs(mat2(.5,.866,-.866,.5) * q);
    float shaft = max(q.x - .36, q.y - 5.7);
    float barb = max(abs(q.y - q.x - 2.8) * .707 - .32, q.x - 1.42);
    return 1. - smoothstep(-aa,aa,min(shaft,barb));
}

// A translucent curtain woven from vertical dry-brush strokes. The hem
// ripples independently of the sheets of pigment rising above it.
vec3 veil(vec2 p, float t, float tooth, float aa) {
    float fold = p.x + .13 * p.y + .028 * sin(11. * p.x + 4. * t);
    float edge = .63 + .11 * cos(6. * fold - 3. * t) + .076 * sin(15. * fold + 2. * t);
    float h = p.y - edge;
    float rib = inkNoise(vec2(fold * 87., h * 2.6 - cos(t * 5.)));
    float fiber = sin(fold * 574. + 4. * rib + tooth);
    float shade = smoothstep(-.018,.016,h) * (1. - smoothstep(.02,.43,h + .07 * rib));
    vec3 dye = mix(vec3(.08,.95,.67), vec3(.21,.29,.77), smoothstep(0.,.24,h));
    vec3 curtain = dye * shade * (.22 + .67 * rib + .14 * fiber + .26 * tooth);
    float hem = h + .005 * (rib - .5) + .002 * tooth;
    curtain += vec3(.46,.94,.79) * (nib(hem,.0022,2.*aa) + .42 * nib(hem+.01,.001,aa))
               * (.24 + .62 * rib);
    return curtain;
}

vec3 paintSky(vec2 st, vec2 p, float aa, float tooth, float wash) {
    float t = uInkPhase;
    vec3 sky = vec3(.022,.065,.144) + vec3(.011,.098,.12) * wash;
    vec3 curtain = veil(p,t,tooth,aa);
    curtain += .68 * veil(vec2(-p.x + .3,1.1 - p.y),-t,tooth,aa).zxy;
    sky += curtain * uDensity;

    // A shower of paired silver scratches cut across the vertical curtains.
    vec2 q = mat2(.82,-.572,.572,.82) * p;
    float lane = floor(q.y / .105);
    vec3 seed = inkHash(vec2(lane,7.2));
    float d = q.y - .105 * (lane + .22 + .56 * seed.x) + .0016 * tooth;
    float run = fract(q.x * .93 + seed.y + (3. + floor(seed.z * 4.)) * t / 6.2831853);
    float tail = smoothstep(.0,.012,run) * (1. - smoothstep(.009,.14 + .28 * seed.x,run));
    float twin = nib(d,.0014,aa) + .46 * nib(d-.006,.0008,aa);
    float head = nib(length(vec2(d,run-.013)),.0036,aa);
    sky += vec3(.62,.93,1.) * (head + twin * tail * (.62 + .48 * tooth));
    sky += inkField(p+1.3,.158,aa,vec3(.6,.94,1.),vec3(.75,.74,1.),1.,.13+.35*wash);
    return sky * inkVignette(st);
}
