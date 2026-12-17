// Five-pointed gold-leaf stars, outlined in the dark of the paper.
float inkFlare(vec2 p, float aa) {
    float a = mod(atan(p.x,p.y + 1.e-7) + .628319, 1.256637) - .628319;
    vec2 q = length(p) * vec2(abs(sin(a)),cos(a));
    float edge = dot(q,vec2(.934,.357)) - 1.74;
    return max(nib(edge,.23,aa), .53 * (1. - smoothstep(-aa,aa,edge+.46)));
}

// A bank of overlapping scallops. Brush marks follow each successive rim.
vec3 cloudBank(vec3 sky, vec2 p, float t, float tooth, float aa, vec3 dye) {
    float drift = p.x + .036 * sin(3. * t) + .013 * sin(12. * p.x + 4. * t);
    float swell = .167 + .087 * sin(5. * drift + .31 * cos(2. * t));
    vec2 q = vec2(drift, p.y - swell);
    if (q.y > .22 || q.y < -.15) return sky;
    float d = 1.;
    for (int i = -1; i <= 1; ++i) {
        float cell = floor(q.x / .147) + float(i);
        vec3 r = inkHash(vec2(cell,4.));
        vec2 c = vec2((cell + .5) * .147, .074 * r.x);
        d = min(d, length(q - c) - .076 - .053 * r.y);
    }
    d += .0018 * tooth + .004 * (inkNoise(51. * p) - .5);
    float shade = .38 + .53 * smoothstep(-.14,0.,d);
    float lines = smoothstep(.5,.96,cos(345. * d + tooth)) * nib(d,.057,.016);
    vec3 cloud = dye * (shade + .23 * tooth + .2 * lines);
    cloud += vec3(1.,.68,.35) * (nib(d,.0021,aa) + .5 * nib(d+.009,.0012,aa));
    return mix(sky,cloud * max(1.,uDensity),min(1.,uDensity) * (1. - smoothstep(.001,.006,d)));
}

vec3 paintSky(vec2 st, vec2 p, float aa, float tooth, float wash) {
    float t = uInkPhase;
    vec3 sky = vec3(.069,.048,.138) + vec3(.123,.058,.046) * wash;
    sky += inkField(p+5.3,.147,aa,vec3(.98,.5,.38),vec3(1.,.82,.41),1.,.14+.32*wash);
    sky = cloudBank(sky, vec2(-p.x-.16,1.13-p.y),-t,tooth,aa,vec3(.46,.134,.16));
    sky = cloudBank(sky, p,t,tooth,aa,vec3(.88,.32,.13));
    sky = cloudBank(sky, vec2(p.x-.18,p.y+.127),-t,tooth,aa,vec3(.51,.11,.14));

    // Two interlaced threads, strung with sliding lozenges.
    vec3 gold = vec3(1.,.77,.38);
    for (int i = 0; i < 2; ++i) {
        float side = i == 0 ? -1. : 1.;
        float wave = (6.7 + .54 * side) * p.x + side * 2. * t;
        float d = p.y - .45 - side * .21 * sin(wave) - .042 * cos(2. * wave);
        float knot = abs(fract(8. * p.x + side * 7. * t / 6.2831853) - .5) * .125;
        float string = nib(d+.001*tooth,.0013,1.5*aa) * (.32 + .42 * wash);
        sky += gold * (string + nib(knot * 1.7 + abs(d),.010,aa));
    }

    // A crescent carved from a brushed disk.
    vec2 moon = p - vec2(.94 * uResolution.x / uResolution.y, .728 + .009 * sin(3. * t));
    float r = length(moon) + .0015 * tooth;
    float cut = length(moon - vec2(.021,.011));
    float crescent = nib(r,.051,aa) * smoothstep(.046-aa,.046+aa,cut);
    sky = mix(sky,gold + vec3(.16,.11,.12) * sin(490. * moon.y + tooth),crescent);
    return (sky + gold * nib(r-.065,.0009,aa) * .52) * inkVignette(st);
}
