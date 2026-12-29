#version 150

#moj_import <fog.glsl>

uniform sampler2D DiffuseMap;
uniform sampler2D NormalMap;
uniform sampler2D SpecularMap;
uniform float Phase;
uniform float Working;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 local;
in vec3 eyePosition;
in vec2 uv;
in vec4 tint;
out vec4 fragColor;

vec3 metal(vec3 base, vec3 normal, vec3 eye) {
    vec3 key = normalize(vec3(-.47, .79, -.52));
    float direct = max(0.0, dot(normal, key));
    float sky = .45 + .55 * normal.y;
    vec3 reflection = vec3(.34, .48, .68) * pow(max(0.0, dot(reflect(-eye, normal), key)), 28.0);
    return base * (.37 + .32 * sky + .58 * direct) + reflection;
}

void main() {
    vec4 texel = texture(DiffuseMap, uv);
    if (texel.a < .02) discard;
    vec3 dx = dFdx(local), dy = dFdy(local);
    vec3 normal = normalize(cross(dx, dy));
    vec3 sourceNormal = texture(NormalMap, uv).xyz * 2.0 - 1.0;
    normal = normalize(normal + sourceNormal * .24);
    vec3 eye = normalize(-eyePosition);
    vec3 base = texel.rgb * tint.rgb;
    float specular = dot(texture(SpecularMap, uv).rgb, vec3(.299, .587, .114));
    float core = 1.0 - smoothstep(11.5, 16.5, length(local.xz));
    float plasma = .5 + .5 * sin(Phase * 18.0 + local.x * .17 + local.y * .11);
    vec3 color = metal(base, normal, eye) * (.82 + .34 * specular);
    // The source mesh carries the capture star as part of the hull. Keep its
    // blue-white photosphere readable while leaving the Kuat panels metallic.
    vec3 star = base * (1.85 + .38 * plasma) + vec3(.08, .22, .48) * (1.0 + plasma);
    color = mix(color, star, core);
    color += Working * vec3(.025, .09, .16) * (0.35 + .65 * plasma);
    fragColor = linear_fog(vec4(color, 1.0), length(eyePosition), FogStart, FogEnd, FogColor);
}
