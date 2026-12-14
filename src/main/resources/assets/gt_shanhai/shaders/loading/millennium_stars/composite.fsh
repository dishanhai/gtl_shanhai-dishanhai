#version 150
in vec2 uv;
out vec4 color;
uniform sampler2D uScene, uBloom;
uniform vec4 uPost;
uniform ivec4 uFeatures;

void main() {
    vec3 light = texture(uScene, uv).rgb * uPost.x;
    if (uFeatures.y > 0) {
        float top = float(uFeatures.y - 1);
        vec3 bloom = .58 * textureLod(uBloom, uv, min(1.5, top)).rgb
                   + .42 * textureLod(uBloom, uv, min(3.8, top)).rgb;
        light += min(vec3(.42), bloom) * uPost.y;
    }
    color = vec4(light, uPost.z);
}
