#version 150

in vec4 tint;
in vec2 uv;
uniform vec2 OutputSize;
uniform sampler2D Scene;
out vec4 fragColor;

void main() {
    // The gradient of the *projected* edge is the normal even when looking across a plate.
    vec2 pixel = max(fwidth(uv), vec2(0.00001));
    vec2 edge = min(uv, 1.0 - uv) / pixel;
    float d = min(edge.x, edge.y);
    vec2 normal = edge.x < edge.y ? vec2(dFdx(uv.x), dFdy(uv.x)) * sign(0.5 - uv.x)
                                  : vec2(dFdx(uv.y), dFdy(uv.y)) * sign(0.5 - uv.y);
    normal /= max(length(normal), 0.00001);
    float bevel = 1.0 - smoothstep(0.0, 11.0, d);
    vec2 p = (gl_FragCoord.xy + normal * (1.0 + 7.0 * bevel)) / OutputSize;
    vec2 r = vec2(1.15) / vec2(textureSize(Scene, 0));
    vec3 blurred = texture(Scene, p).rgb * 0.36;
    blurred += (texture(Scene,p+r).rgb + texture(Scene,p-r).rgb
              + texture(Scene,p+vec2(-r.x,r.y)).rgb + texture(Scene,p+vec2(r.x,-r.y)).rgb) * 0.16;
    float light = dot(blurred, vec3(0.22, 0.68, 0.10));
    vec3 film = mix(vec3(0.024,0.036,0.093), vec3(0.083,0.106,0.205), uv.y);
    vec3 field = mix(blurred, tint.rgb * light, 0.47);
    vec3 result = film + field * (0.26 + bevel * 0.32);
    float glint = max(0.0, dot(normal, vec2(0.58, -0.81)));
    result += tint.rgb * (bevel * (0.025 + 0.13 * glint) + 0.035 * pow(uv.y, 6.0));
    fragColor = vec4(result, tint.a);
}
