#version 150

uniform sampler2D Scene;     // read-only, before the first UI primitive
uniform vec4 Viewport;       // destination origin + extent, bottom-up framebuffer pixels
uniform vec4 Scale;          // inverse logical size, then half a source texel
uniform vec4 Panel;          // width, height, corner (GU); 0 chrome / 1 sheet / 2 lens
uniform vec4 Optics;         // quality, borrowed source, press, increased opacity
in vec2 uv;                  // top-down, local to this rectangle
out vec4 fragColor;

vec3 sceneAt(vec2 p) {
    return texture(Scene, clamp(p, Scale.zw, vec2(1.0) - Scale.zw)).rgb;
}

void main() {
    float dense = float(Panel.w == 1.0);
    float lens = float(Panel.w == 2.0);
    float press = Optics.z;
    vec2 p = (uv - 0.5) * Panel.xy;
    vec2 halfSize = Panel.xy * (0.5 - 0.008 * press);
    float radius = min(Panel.z, min(halfSize.x, halfSize.y));
    vec2 q = abs(p) - halfSize + radius;
    vec2 bend = max(q, 0.0);
    float arc = length(bend);
    float depth = radius - arc - min(max(q.x, q.y), 0.0);
    // Coverage terminates INSIDE the mask, even at 1x or a fractional GUI scale.
    float pixel = max(fwidth(depth), 0.001);
    if (depth <= 0.0) discard;
    float coverage = smoothstep(0.0, 0.76 * pixel, depth);
    vec3 silver = vec3(0.866, 0.907, 1.0);
    vec3 iris = vec3(0.708, 0.691, 0.970);
    vec3 ink = mix(vec3(0.049, 0.068, 0.125), vec3(0.034, 0.048, 0.094), dense);
    vec3 base = ink + vec3(0.041, 0.054, 0.081) * (1.0 - uv.y) * (1.0 - 0.5 * dense);
    base = mix(base, mix(vec3(0.220, 0.232, 0.392), vec3(0.127, 0.150, 0.284), uv.y), lens);
    base *= 1.0 - 0.27 * Optics.w;
    float rim = 1.0 - smoothstep(0.18, 0.86 + pixel * 0.40, depth);
    if (Optics.x < 0.5) {
        vec3 fixedTint = base + silver * (0.042 * (1.0 - smoothstep(0.0, 0.28, uv.y)));
        fragColor = vec4(mix(fixedTint, mix(vec3(0.31, 0.37, 0.49), iris, lens), rim), coverage);
        return;
    }

    // A single rounded contour supplies both the bevel normal and the optical mask.
    vec2 face = q.x > q.y ? vec2(1.0, 0.0) : vec2(0.0, 1.0);
    vec2 normal = sign(p) * (arc > 0.0001 ? bend / arc : face);
    float thickness = mix(3.50, 2.45, lens);
    float edge = 1.0 - smoothstep(0.0, thickness, depth);
    float back = 0.0;
    if (Optics.y > 0.5) {
        vec2 source = (gl_FragCoord.xy - Viewport.xy) / Viewport.zw;
        vec2 inward = normal * vec2(-1.0, 1.0);
        // Independent of panel motion. The displacement is identically zero in the text bed.
        vec2 at = source + inward * (1.32 * edge) * Scale.xy;
        vec2 t = Scale.xy * mix(2.25, 0.64, edge);
        vec3 transmitted = (sceneAt(at + t * vec2(0.86, 0.38)) + sceneAt(at - t * vec2(0.86, 0.38))
                          + sceneAt(at + t * vec2(0.38,-0.86)) + sceneAt(at - t * vec2(0.38,-0.86))) * 0.25;
        if (edge > 0.0) transmitted = mix(transmitted, sceneAt(at), edge * 0.68);
        back = dot(transmitted, vec3(0.213, 0.715, 0.072));
        // Attenuate bright cores under small type without desaturating their edge reflections.
        float through = (0.156 - 0.061 * dense - 0.078 * lens) / (1.0 + 1.15 * back);
        base = mix(base, transmitted, mix(through, 0.33, edge));
    }

    float u = uv.x;
    float leftLight = 1.0 - smoothstep(0.0, 0.52, abs(u - 0.156));
    float tailLight = smoothstep(0.58, 0.99, u);
    float lit = max(0.0, dot(normal, vec2(-0.486,-0.874)));
    float bounce = max(0.0, dot(normal, vec2(0.680, 0.733)));
    float arcY = uv.y * Panel.y + 0.54 * press;
    float sweep = 1.0 - smoothstep(0.0, min(23.0, Panel.y * 0.48) * (0.55 + 0.45 * leftLight), arcY);
    float glaze = (0.10 + 0.065 * leftLight) * sweep * (0.28 + 0.72 * edge);
    vec3 under = base + silver * glaze * (1.0 - dense * 0.50);
    under += iris * (0.025 * lens * tailLight * (1.0 - uv.y));
    // A dark return, a narrow inner reflection and two opposing glints, all fixed to the surface.
    float hollow = 1.0 - smoothstep(0.0, 1.28, abs(depth - 1.70));
    float pearl = 1.0 - smoothstep(0.0, 0.83, abs(depth - 2.53));
    float glint = lit * (0.27 + 0.66 * leftLight) + bounce * (0.10 + 0.57 * tailLight);
    under *= 1.0 - 0.35 * hollow;
    under += mix(silver, iris, tailLight) * (0.075 * pearl * glint + edge * (0.056 + 0.18 * glint + back * 0.065));
    vec3 mirror = mix(silver, iris, min(1.0, 0.46 * lens + 0.43 * bounce));
    float line = min(0.96, 0.20 + 0.64 * glint + 0.40 * lens);
    fragColor = vec4(mix(under, mirror, rim * line), coverage);
}
