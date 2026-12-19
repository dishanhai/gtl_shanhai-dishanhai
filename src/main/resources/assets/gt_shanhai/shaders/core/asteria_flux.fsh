#version 150

in vec4 tint;
in vec2 local;
uniform float FluxTime;
out vec4 fragColor;

void main() {
    // Ribbons use a signed transverse distance. Sprites occupy a separate UV band.
    bool spot = local.y > 1.5;
    vec2 offset = vec2(local.x, spot ? local.y - 3. : 0.);
    float r2 = dot(offset, offset);
    // Integrate thin filaments over the pixel footprint to avoid distant shimmer.
    float pixel = max(length(dFdx(offset)), length(dFdy(offset)));
    float width = spot ? .145 : .069;
    float filtered = sqrt(width * width + .14 * pixel * pixel);
    float core = exp2(-r2 / (filtered * filtered)) * width / filtered;
    float corona = exp2(-r2 * (spot ? 11. : 19.));
    float halo = exp2(-r2 * 4.8);
    vec3 white = mix(tint.rgb, vec3(1., .976, 1.), .76);
    vec3 light = white * (.62 * core) + tint.rgb * (.31 * corona + .18 * halo);
    // Three packets per ribbon. The phase matches on both sides of a closed
    // focusing ring. A negative time means reduced motion.
    if (!spot && FluxTime >= 0.) {
        float d = fract(3.*local.y - 1.5*FluxTime + .5) - .5;
        float pulse = exp2(-d*d*75.);
        light += pulse * (.34*white*core + .28*tint.rgb*corona + .13*tint.rgb*halo);
    }
    fragColor = vec4(light, tint.a * (1. - smoothstep(.52, 1., r2)));
}
