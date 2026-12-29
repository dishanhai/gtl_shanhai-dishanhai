// Fixed sky directions. Work in linear light through the dust, then encode once.
vec4 nsHash(highp uvec4 h) {
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    return vec4(h ^ (h >> 16u)) * (1.0 / 4294967296.0);
}

// A direction on the unit sphere samples a continuous 3D field, including at the poles.
float nsNoise(vec3 p) {
    highp uvec3 c = uvec3(ivec3(floor(p)));
    highp uint base = c.x + 15731u * c.y + 789221u * c.z;
    highp uvec4 corners = base + uvec4(0u, 1u, 15731u, 15732u);
    vec3 f = fract(p);
    f = f*f*(3.0 - 2.0*f);
    vec4 points = mix(nsHash(corners), nsHash(corners + 789221u), f.z);
    vec2 pair = mix(points.xz, points.yw, f.x);
    return mix(pair.x, pair.y, f.y) * 2.0 - 1.0;
}

// Independent tangent charts fade out before their horizons, with different seeds
// on the two hemispheres. The star footprint includes a pixel filter of equal flux.
vec3 nsStars(vec3 p, highp uint seed, float px2, float transmission, bool bright) {
    float face = abs(p.z);
    if (face < 0.42) return vec3(0.0);
    float freq = bright ? 9.0 : 51.0;
    vec2 uv = p.xy * freq;
    highp uvec2 cell = uvec2(ivec2(floor(uv)));
    highp uint n = cell.x + 3793u * cell.y + seed + (p.z < 0.0 ? 731039u : 0u);
    vec4 h = nsHash(n + uvec4(13u, 99991u, 909091u, 74741u));
    if (h.z > (bright ? 0.16 : 0.62)) return vec3(0.0);
    vec2 delta = (fract(uv) - (0.18 + 0.64*h.xy)) / freq;
    float dz = dot(p.xy, delta) / face;
    float r2 = dot(delta, delta) + dz*dz;
    float magnitude = h.w*h.w*h.w;
    magnitude *= magnitude;
    float radius = bright ? 0.00088 : 0.00032 + 0.00031*magnitude;
    float variance = radius*radius + 0.21*px2;
    float light = (bright ? 0.77 + 1.2*magnitude : 0.014 + 0.51*magnitude);
    light *= radius*radius / variance * exp2(-0.72135*r2/variance);
    if (bright) {
        light += (0.005 + 0.022*magnitude) * exp2(-37000.0*r2)
               + (0.0005 + 0.003*magnitude) * exp2(-6300.0*r2);
    }
    // The kernel is zero before the cell boundary, even at thumbnail resolutions.
    light *= 1.0 - smoothstep(0.015, 0.0324, r2*freq*freq);
    float tint = fract(h.z*113.0);
    vec3 star = mix(vec3(0.49,0.72,1.0), vec3(0.93,0.96,1.0), smoothstep(0.02,0.56,tint));
    star = mix(star, vec3(1.0,0.59,0.31), smoothstep(0.72,0.94,tint));
    float opacity = fract(h.z*373.0) < 0.70 ? transmission : 1.0;
    return star * (light * opacity * smoothstep(0.42,0.79,face));
}

vec3 needleSky(vec3 ray) {
    vec3 dx = dFdx(ray), dy = dFdy(ray);
    float px2 = 0.5*(dot(dx,dx) + dot(dy,dy));
    vec3 p = vec3(dot(ray, vec3(0.777573, 0.0, 0.628793)),
                  dot(ray, vec3(0.262125, 0.908966,-0.324147)),
                  dot(ray, vec3(0.571551,-0.416871,-0.706787)));
    float plane = dot(p, vec3(-0.313,0.937,0.087));
    float centre = max(0.0, dot(p,vec3(0.311,-0.085,0.946)));
    float shoulder = max(0.0, dot(p,vec3(-0.41,-0.076,0.909)));
    float cloud = exp2(11.0 * (centre-1.0));
    float dyVeil = p.y+0.069;
    float veil = exp2(19.0 * (shoulder-1.0) - 16.0*dyVeil*dyVeil);

    vec3 q = p * vec3(4.8,6.3,5.2) + vec3(14.7,7.3,3.9);
    float broad = nsNoise(q);
    float fold = nsNoise(q.zxy * 2.27);
    q += vec3(0.16,0.29,0.07) * broad;
    float filaments = nsNoise(q * 4.6) + 0.58*nsNoise(q.yzx * 9.8);
    // Fade unresolved detail before skipping it in small previews or far from the lane.
    float detail = (1.0 - smoothstep(0.24,0.42,abs(plane)))
                 * (1.0 - smoothstep(0.000002,0.000014,px2));
    if (detail > 0.0) {
        filaments += detail * (0.36*nsNoise(q.zxy * 23.1) + 0.22*nsNoise(q * 47.9)
                            + 0.13*nsNoise(q.yzx * 93.2));
    }
    float textureField = broad + 0.61*fold + 0.42*filaments;
    float lane = plane + 0.055*broad + 0.020*fold + 0.012*filaments;
    float halo = lane / (0.085 + 0.137*cloud);
    float spread = exp2(-1.42 * halo*halo);
    float density = clamp(0.78 + 0.41*textureField, 0.17, 1.47);
    // Preserve compact patches of sky between the dust lanes. These positions
    // are functions of the incoming direction, even where the image bends.
    float knots=nsNoise(q*5.7+.7*filaments);
    density *= clamp(.91+.48*knots+.23*filaments,.2,1.59);
    vec3 light = vec3(0.0012,0.0023,0.0067);
    light += vec3(0.01,0.016,0.035)*veil;
    light += vec3(0.017,0.056,0.136) * (0.26+1.04*cloud+0.67*veil) * spread * density;
    // A broad counter-arm on the opposite hemisphere can appear as a secondary
    // image through the lens. Both arms are fixed in the same distant sky.
    float opposite=exp2(5.2*(max(0.,dot(p,vec3(.28,-.203,-.938)))-1.));
    float sidelight=dot(p,vec3(.45,.79,.27))+.18+.072*fold+.046*textureField;
    light+=vec3(.065,.16,.32)*opposite*density*exp2(-40.*sidelight*sidelight);
    float rim = lane - 0.097 + 0.011*fold;
    light += vec3(0.029,0.044,0.076) * exp2(-1790.0*rim*rim) * (cloud+.41*veil) * density;
    // An offset filament separates from the lane and rejoins it near the bright rim.
    float fork = smoothstep(-0.08,0.19,p.x)*(1.0 - smoothstep(0.19,0.52,p.x));
    float branch = plane - 0.032 - 0.079*fork + 0.068*broad + 0.021*filaments;
    float tau = (0.32+1.68*cloud) * (exp2(-392.0*lane*lane)
              + 0.72 * exp2(-2200.0*branch*branch));
    float transmission = 0.15 + 0.85*exp(-tau);
    light *= transmission;
    light += nsStars(p,     8171u, px2,transmission,false)
           + nsStars(p,     4973u, px2,transmission,false)*(.16+spread*.81)
           + nsStars(p.yzx, 1559u, px2,transmission,false)
           + nsStars(p.zxy, 3079u, px2,transmission,false)
           + nsStars(p,     4906u, px2,transmission,true)
           + nsStars(p.yzx, 7321u, px2,transmission,true)
           + nsStars(p.zxy, 9839u, px2,transmission,true);
    vec3 srgb = mix(12.92*light, 1.055*pow(light,vec3(1.0/2.4))-0.055,
                    greaterThan(light,vec3(0.0031308)));
    return clamp(srgb, 0.0, 1.0);
}
