// Two sets of cut rays, long cardinals and short diagonals, around a punched halo.
float inkFlare(vec2 p, float aa) {
    vec2 q = abs(p);
    float axis = min(q.x,q.y) + .16 * max(q.x,q.y);
    float bias = abs(q.x-q.y) + .22 * (q.x+q.y);
    float ray = min(axis - 1.02, bias - 1.19);
    return max(1. - smoothstep(-aa,aa,ray), .76 * nib(length(p)-1.74,.19,aa));
}

vec3 paintSky(vec2 st, vec2 p, float aa, float tooth, float wash) {
    float t = uInkPhase;
    float aspect = uResolution.x / uResolution.y;
    vec2 q = p - vec2(.447 * aspect, .766);
    float r = length(q);
    float a = atan(q.y, q.x + 1.e-7);
    float grain = wash - .5 + .09 * tooth;
    float radius = r + .024 * grain;
    // Three arms wound tighter near the eye. Sample on the circle to keep
    // the paper hatching continuous across the polar seam.
    float spin = a + 7.2 * log(1. + 3.2 * r) - 2. * t;
    vec2 brush = vec2(cos(spin),sin(spin));
    float fleck = inkNoise(brush * (4. + 14. * r) + 2. * radius);
    float arm = 3. * spin + 1.8 * grain + .53 * fleck;
    float ridge = .5 + .5 * cos(arm);
    float mask = 1. - smoothstep(.07,.93,r);
    vec3 sky = vec3(.075,.037,.134) + wash * vec3(.062,.031,.081);
    vec3 plum = mix(vec3(.27,.095,.38), vec3(.91,.23,.29), ridge * mask);
    vec3 cloud = plum * (.26 + .6 * smoothstep(.24,.86,ridge));
    cloud += vec3(.95,.46,.12) * (.6 * smoothstep(.83,.98,ridge) + .56 * nib(r,.065,.05));
    float hatch = sin(8. * arm + .56 * tooth + 4. * fleck);
    cloud += vec3(.38,.24,.16) * smoothstep(.53,.98,hatch) * smoothstep(.42,.86,fleck);
    sky += cloud * uDensity * mask * (.45 + .53 * fleck + .26 * tooth);

    // A family of broken copper circles, each overtaking the next.
    float rings = (r + .003 * grain) / .091;
    float band = floor(rings);
    float arc = fract(rings) - .5;
    float chase = cos(3. * a + band * 7.8 - (7. + mod(band,4.)) * t);
    float rails = nib(arc,.013,aa/.091) + .54 * nib(arc-.10,.007,aa/.091);
    vec3 gilt = vec3(1.,.66,.31);
    sky += gilt * rails * smoothstep(-.25,.88,chase) * (.36 + .52 * fleck);
    sky += gilt * nib(arc,.042,aa/.091) * smoothstep(.986,1.,chase);
    sky += inkField(p+4.1,.158,aa,vec3(.98,.50,.61),vec3(1.,.86,.45),.96,.11+.53*mask*ridge);
    sky += vec3(1.,.79,.42) * inkFlare(q / .009,aa / .009);
    return sky * inkVignette(st);
}
