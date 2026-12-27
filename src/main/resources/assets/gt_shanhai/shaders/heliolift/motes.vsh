#version 150
uniform int channels;
uniform int focus;
flat out int selected;

bool activeChannel(float tag) {
    int channel = int(tag);
    selected = channel >= 0 && channel == focus ? 1 : 0;
    return channel < 0 || (channels & (1 << max(0, channel))) != 0;
}
uniform mat4 viewMatrix;
uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;
uniform vec3 cameraPosition;
in vec3 position;

in vec4 spec;
in float terminal;
uniform float uTime, uHeight, uStage, uPower, uScale;
out vec3 vData;

void main() {
    if (!activeChannel(spec.x)) {
        gl_Position = vec4(2., 2., 2., 1.);
        gl_PointSize = 1.;
        return;
    }
    float s = fract(spec.y+.40*uTime*(.73+spec.z*.81+uPower*.48));
    float t = spec.w*164.6+4.4*s+uTime*.91;
    vec3 n = position;
    vec3 x = normalize(cross(abs(n.y)<.9?vec3(0., 1., 0.):vec3(1., 0., 0.), n));
    vec3 y = cross(n, x);
    float r = (.022+.081*spec.w)*(1.-.72*s);
    float size = .0034+.009*spec.z;
    float kind = 0.;
    if (spec.y>1.) {
        r = 0.;
        s = spec.y>2.5 ? .973 : .052;
        size = .56;
        kind = spec.y-1.;
    }
    vec3 p = mix(1.1630, terminal, s)*n+r*(cos(t)*x+sin(t)*y);
    vData = vec3(s, spec.z, kind);
    gl_Position = projectionMatrix*viewMatrix*modelMatrix*vec4(p, 1.);
    gl_PointSize = max(1.65, uHeight*size*uScale*1.8/gl_Position.w);
}
