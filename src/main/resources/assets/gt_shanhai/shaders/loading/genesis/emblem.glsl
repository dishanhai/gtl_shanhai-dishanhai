const vec2 FireFilmSpan = vec2(.61875, 1.10);
const vec3 FireAmber = vec3(.91, .61, .26);

struct FireLayout {
    vec2 art;
    vec2 q;
    float opacity;
};

FireLayout fireLayout(vec2 p, float shortSide) {
    float gap = shortSide * .034;
    float mark = max(Focus.z, min(Frame.z * .62, Frame.w * .35));
    float start = Focus.x + mark * .5 + gap;
    float remaining = max(1.0, Frame.z - gap - start);
    float size = min(remaining / .98, mark * .99);
    vec2 center = vec2(start + remaining * .5, Focus.y);
    float matte = smoothstep(start, start + gap * .55, p.x);
    if (ReferenceLayout) {
        size = shortSide * .99;
        center = Frame.zw * .5;
        matte = 1.0;
    }
    vec2 q = (p - center) * vec2(1.0, -1.0) / max(size, 1.0);
    vec2 art = .5 + q * FireFilmSpan;
    matte *= smoothstep(0.0, .024, min(1.0 - art.x, art.x));
    return FireLayout(art, q, matte);
}

struct FireAppearance {
    vec3 density;
    vec3 cuts;
    vec3 stream;
    vec3 fibers;
    vec3 gems;
};

FireAppearance fireAppearance(vec3 rgb, vec4 spatial, float depth, float time) {
    float lane = spatial.r;
    float pulse = .5 - .5 * cos(time * .62 - lane * 48.0);
    float minor = .5 + .5 * sin(lane * 151.0 - time * .84);
    vec3 gem = rgb * spatial.a;
    vec3 unapportioned = rgb - gem;
    vec3 fiber = unapportioned * (.75 * spatial.b);
    vec3 cuts = (unapportioned - fiber) * (.68 * spatial.g);
    vec3 body = unapportioned - cuts - fiber;
    vec3 stream = body * (.19 + .25 * depth);
    float wave = .034 * (pulse - (.5 - .5 * cos(lane * 48.0)));
    float node = .032 * (cos(time * (.42 + lane * .37) + 9.7 * lane) - cos(9.7 * lane));
    float crawl = .059 * (minor - (.5 + .5 * sin(lane * 151.0)));
    return FireAppearance(body - stream, cuts * (1.0 + wave), stream * (1.0 + 2.0 * wave),
                          fiber * (1.0 + crawl), gem * (1.0 + node));
}

vec2 fireBackgroundWeight(vec2 q, vec3 space) {
    float lane = exp2(-abs(q.y + .008 + abs(q.x) * .015) * 25.0);
    float shaft = exp2(-abs(q.x + .006) * 45.0) * smoothstep(.09, .23, abs(q.y));
    float dust = clamp(lane + shaft, 0.0, 1.0);
    // The major field stars remain on the fixed chart and only their intensity varies.
    float stars = smoothstep(.065, .32, space.r) * (1.0 - .85 * dust);
    return vec2(dust, stars);
}

vec4 fireOfTheStars(vec2 p, float shortSide, bool emission) {
    FireLayout placement = fireLayout(p, shortSide);
    vec2 art = placement.art;
    if (placement.opacity <= 0.0 || art.y <= 0.0 || art.y >= 1.0) return vec4(0.0);
    float time = FireAnimation > 0.0 ? Motion.x : 0.0;
    float reveal = (.52 + .48 * smoothstep(0.0, .90, Motion.z)) * placement.opacity;
    float quality = Motion.w < 0.0 ? 3.0 : Motion.w;
    float bias = quality >= 3.0 ? .28 : quality == 2.0 ? .12 : quality == 0.0 ? -.20 : 0.0;
    vec4 artwork = texture(FireField, vec3(art, 0.0), FireView == 1 || FireView == 2 ? 0.0 : bias);
    vec4 space = texture(FireField, vec3(art, 1.0), bias);
    vec4 detail = texture(FireField, vec3(art, 2.0), bias);
    if (emission) {
        float top = smoothstep(.46, .81, artwork.r);
        float scale = quality >= 3.0 ? .22 : .34;
        return vec4(artwork.rgb * top * detail.a * reveal * scale, 1.0);
    }
    vec2 q = placement.q;
    float core = 1.0 - smoothstep(.049, .069, length(q - vec2(-.003, .001)));
    float materialTime = quality >= 3.0 ? time * .63 : time;
    FireAppearance material = fireAppearance(artwork.rgb, detail, space.a, materialTime);
    if (FireAnimation > 0.0 && quality <= 1.0) {
        vec2 axis = vec2(dFdx(detail.r), -dFdy(detail.r));
        if (artwork.a > .12 && detail.b > .05) {
            axis /= max(length(axis), .0001);
            vec2 texel = 1.0 / vec2(textureSize(FireField, 0).xy);
            float phase = detail.r * 13.0;
            float offset = .45 * (sin(time * .57 + phase) - sin(phase));
            vec2 warped = art + texel * axis * offset;
            vec4 shifted = texture(FireField, vec3(warped, 0.0), 0.0);
            float filigree = texture(FireField, vec3(warped, 2.0), 0.0).b;
            vec3 detailMotion = (shifted.rgb * filigree - artwork.rgb * detail.b) * (1.0 - detail.a);
            material.fibers = max(vec3(0.0), material.fibers + detailMotion * (.085 * artwork.a * shifted.a));
        }
    }
    vec2 field = fireBackgroundWeight(q, space.rgb);
    vec3 dust = space.rgb * field.x * (1.0 - field.y);
    vec3 background = space.rgb - dust;
    vec3 surface = material.density + material.cuts + material.stream + material.fibers + material.gems;
    if (FireView == 1) return vec4(vec3(artwork.a * reveal), 1.0);
    if (FireView == 2) {
        float inner = 1.0 - smoothstep(.12, .23, length(q));
        return vec4(vec3((1.0 - artwork.a) * inner * reveal), 1.0);
    }
    if (FireView == 3) return vec4(material.density * reveal, 1.0);
    if (FireView == 4) return vec4(material.cuts * reveal, 1.0);
    if (FireView == 5) return vec4(material.stream * reveal, 1.0);
    if (FireView == 6) return vec4(material.fibers * reveal, 1.0);
    if (FireView == 7) return vec4(material.gems * (1.0 - core) * reveal, 1.0);
    if (FireView == 8) return vec4(surface * core * reveal, 1.0);
    if (FireView == 9) return vec4(dust * reveal, 1.0);
    if (FireView == 10) return vec4(background * reveal, 1.0);
    if (FireView == 12) return vec4(0.0);
    if (FireAnimation > 0.0 && Effects.w > 0.0) {
        // The startup completion signal illuminates the core without moving the contour.
        surface *= 1.0 + .12 * Effects.w * core;
    }
    if (ReferenceLayout) {
        // Zero-time sums the independently weighted surface and atmosphere to
        // the registered reference. Motion has no translation on the silhouette.
        float twinkle = .034 * sin(time * .41 + q.y * 17.0) * sin(time * .21);
        float stream = .064 * sin(time * .53) * cos(q.x * 29.0 - time * .28);
        background *= 1.0 + field.y * twinkle;
        dust *= (1.0 + stream) * (Effects.y > 0.0 ? 1.0 : .42);
        if (Effects.x == 0.0) background *= mix(.50, 1.0, field.y);
        surface += background + dust;
        if (Effects.y > 0.0 && FireAnimation > 0.0 && quality < 3.0) {
            vec2 shift = vec2(-time * .0038 * sign(q.x), time * .00072);
            float particles = stars(q + shift, .033, shortSide, vec2(12.3, 7.7), time, .14);
            if (quality == 0.0) {
                particles += .30 * stars(q - shift * .42, .021, shortSide, vec2(4.4, 16.1), time, .10);
            }
            surface += FireAmber * (.044 * particles * field.x * (1.0 - artwork.a) * smoothstep(0.0, .85, time));
        }
    }
    return vec4(surface * reveal, artwork.a * reveal);
}

vec3 fireBloom(vec2 uv) {
    vec3 focus = textureLod(FireGlow, uv, 0.0).rgb;
    vec3 shoulder = textureLod(FireGlow, uv, 1.65).rgb;
    vec3 field = textureLod(FireGlow, uv, 3.2).rgb;
    vec2 axis = vec2(19.0 / Frame.z, 0.0);
    vec3 haze = textureLod(FireGlow, uv - axis, 2.8).rgb + textureLod(FireGlow, uv + axis, 2.8).rgb;
    return max(vec3(0.0), shoulder - focus * .82) * .31 + field * .16 + haze * .085;
}
