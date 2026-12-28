#version 150
out vec4 fragColor;
in vec2 uv0;
uniform sampler2D source, b0, b1, b2, b3, b4, b5;
uniform vec2 delta;
uniform float gain, exposure;
uniform float contrast, overlay, plate;
uniform float worldPass;

float hash(vec2 p) {
    return fract(52.982*fract(.06711056*p.x+.00583715*p.y));
}

vec3 tent(sampler2D tex, vec2 offs) {
    vec2 a = vec2(.65*offs.x, .65*offs.y);
    return .25*(texture(tex, uv0-a).rgb+texture(tex, uv0+a).rgb+
                texture(tex, uv0+vec2(a.x, -a.y)).rgb+texture(tex, uv0+vec2(-a.x, a.y)).rgb);
}

vec3 film(vec3 x) {
    vec3 a = x*(2.51*x+.03);
    vec3 b = x*(2.43*x+.59)+.14;
    vec3 y = a/b;
    float m = max(max(x.r, x.g), x.b);
    vec3 l = y*max(.0, 1.-smoothstep(1.1, 8., m)*.08);
    return mix(l, x/(.67+x), .21);
}

vec3 srgb(vec3 a) {
    return mix(12.92*a, 1.055*pow(max(a, vec3(.0)), vec3(1./2.4))-.055, step(.0031308, a));
}

void main() {
    // One native-resolution sample. Only the bright-pass pyramid diffuses.
    vec4 scene = texelFetch(source, ivec2(uv0*vec2(textureSize(source, 0))), 0);
    vec3 col = scene.rgb;
    if (plate > .5) col = pow(max(col, vec3(0.)), vec3(2.35))*.74;
    vec3 halo = .22*tent(b0, delta*2.)+.26*tent(b1, delta*4.)+.24*tent(b2, delta*8.);
    halo += .25*tent(b3, delta*16.)+.33*tent(b4, delta*32.)+.42*tent(b5, delta*64.);
    col += gain*halo*mix(1., .29, plate);
    vec2 p = uv0-.5;
    if (worldPass < .5) col *= 1.-.43*smoothstep(.04, .52, dot(p, p));
    col = film(max(vec3(0.), col*exposure));
    col = srgb(clamp(col, 0., 1.));
    col += .034*smoothstep(.73, .985, col);
    if (worldPass > .5) {
        // Outside the actual optics, leave every bit of the world untouched. Hot translucent
        // strands retain their hue against daylight; their halo remains additive.
        float peak = max(col.r, max(col.g, col.b));
        float ink = max(scene.a, .86*smoothstep(.12, 1., peak));
        fragColor = vec4(col, ink);
        return;
    }
    col += (hash(gl_FragCoord.xy)-.5)*.006;
    // Taper only stray light where the instrument meets the glass. Opaque hardware stays sharp.
    vec2 edge = min(uv0, 1.-uv0);
    float fade = mix(1., smoothstep(.0, .088, min(edge.x, edge.y)), overlay*(1.-scene.a));
    fragColor = vec4(col*fade*(1.-.21*contrast), scene.a);
}
