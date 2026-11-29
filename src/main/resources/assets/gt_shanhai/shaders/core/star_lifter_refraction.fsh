#version 150

uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform vec4 CopyRect;
uniform vec2 TextureSize;
uniform vec4 Lens;
uniform vec4 Field;
uniform vec3 Node0, Node1, Node2, Node3;

out vec4 fragColor;

vec2 gradient(vec2 p, vec3 node) {
    vec2 delta = p - node.xy;
    float support = max(0.0, 1.0 - dot(delta, delta) / .31);
    return delta * (node.z * support * support);
}

void main() {
    vec2 local = (gl_FragCoord.xy - Lens.xy) / Lens.z;
    float radius = length(local);
    if (radius >= 1.0 || radius <= .41) discard;
    vec2 point = gl_FragCoord.xy - CopyRect.xy;
    vec2 uv = point / TextureSize;
    float occluder = texture(SceneDepth, uv).r;
    if (occluder <= Lens.w) discard;
    float limb = .69 * Field.w;
    float boundary = smoothstep(.41, limb, radius) * (1.0 - smoothstep(.79, 1.0, radius));
    vec2 deflection = local * exp(-23.0 * (radius - limb) * (radius - limb)) * 4.5;
    deflection += 9.0 * (gradient(local, Node0) + gradient(local, Node1) + gradient(local, Node2));
    vec2 delta = local - Node3.xy * Field.z;
    float distance = length(delta);
    float wavefront = mix(limb * .83, .03, Field.z) + Field.y * .74;
    float band = max(.015 + .015 * Field.y, 1.5 / Lens.z);
    float ring = 1.0 - smoothstep(band, band * 2.5, abs(distance - wavefront));
    float pulse = smoothstep(0.0, .12, Field.y) * (1.0 - smoothstep(.23, .98, Field.y));
    deflection += delta * ring * pulse * 3.6;
    vec2 shift = deflection * Field.x * boundary;
    shift *= min(1.0, 5.5 / max(length(shift), .001));
    vec2 shifted = clamp(point + shift, vec2(1.5), CopyRect.zw - vec2(1.5)) / TextureSize;
    float shiftedDepth = texture(SceneDepth, shifted).r;
    float valid = smoothstep(Lens.w, min(1.0, Lens.w + .000025), shiftedDepth);
    // Linear color filtering must also avoid drawing any of the rig through the bent edge.
    vec2 texel = 1.0 / TextureSize;
    valid *= step(Lens.w, texture(SceneDepth, shifted + vec2(texel.x, 0.0)).r);
    valid *= step(Lens.w, texture(SceneDepth, shifted - vec2(texel.x, 0.0)).r);
    valid *= step(Lens.w, texture(SceneDepth, shifted + vec2(0.0, texel.y)).r);
    valid *= step(Lens.w, texture(SceneDepth, shifted - vec2(0.0, texel.y)).r);
    vec3 original = texture(SceneColor, uv).rgb;
    fragColor = vec4(mix(original, texture(SceneColor, shifted).rgb, valid), 1.0);
}
