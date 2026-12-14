#version 150
uniform sampler2D Sampler0;
uniform vec4 Tiles[9];
in vec2 uv;
in vec3 eye;
flat in int part;
out vec4 color;

void main() {
    vec4 frame = Tiles[part];
    vec2 span = frame.zw - frame.xy;
    vec3 albedo = textureGrad(Sampler0, frame.xy + span * clamp(uv, .032, .968),
                              dFdx(uv) * span, dFdy(uv) * span).rgb;
    vec3 normal = normalize(cross(dFdx(eye), dFdy(eye)));
    float face = .68 + .28 * dot(normal, normalize(vec3(-.35, .72, .60)));
    color = vec4(albedo * (part == 0 ? face : 1.), 1.);
}
