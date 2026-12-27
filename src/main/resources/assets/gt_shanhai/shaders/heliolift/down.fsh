#version 150
out vec4 fragColor;
uniform sampler2D source;
uniform vec2 delta;
uniform float threshold;
in vec2 uv0;

vec3 pick(vec2 p) {
    vec3 c = texture(source, p).rgb;
    float peak = max(max(c.r, c.g), c.b);
    return min(c, vec3(9.))*mix(1., smoothstep(.28, 1.6, peak), threshold);
}

void main() {
    vec2 d = delta;
    vec3 c = pick(uv0)*4.;
    c += pick(uv0+d)+pick(uv0-d)+pick(uv0+vec2(d.x, -d.y))+pick(uv0+vec2(-d.x, d.y));
    c += 2.*(pick(uv0+vec2(d.x, 0.))+pick(uv0-vec2(d.x, 0.))+pick(uv0+vec2(0., d.y))+pick(uv0-vec2(0., d.y)));
    fragColor = vec4(c/16., 1.);
}
