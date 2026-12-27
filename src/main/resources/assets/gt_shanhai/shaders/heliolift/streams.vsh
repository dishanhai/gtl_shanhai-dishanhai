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

in vec3 tangent0;
in vec4 path;
in vec4 spec;
uniform float uTime;
uniform float uStage;
uniform float uScale;
uniform float uPower;
centroid out vec4 vPath;
centroid out vec3 vWorld;
const float PI = 3.14159265359;

void main() {
    vPath = path;
    if (!activeChannel(spec.x)) {
        gl_Position = vec4(2., 2., 2., 1.);
        return;
    }
    vec3 D = position, X = tangent0, Y = cross(D, X);
    float s = path.y, side = path.x, seed = path.z, band = path.w;
    float t = uTime;
    float width = spec.y;
    vec3 center, dir;
    if (band<2.5) {
        float k = clamp((s-.28)*1.388889, 0., 1.);
        float twist = k*(6.1+seed*3.)-t*(1.8+.36*seed)+seed*279.6;
        float wav = sin(k*14.-t*3.+seed*34.);
        float radius = (.044-.025*k)*(.85+.12*wav+.04*cos(s*27.+seed*222.));
        radius *= mix(1.14, .65, smoothstep(.0, .32, s));
        if (band<1.5) radius = 0.;
        center = D*mix(1.061, spec.z, s)+radius*(X*cos(twist)+Y*sin(twist));
        center += .0042*sin(k*PI)*(sin(t*2.4-k*10.)*X+cos(t*1.78-k*7.8)*Y);
        dir = D;
        width *= 1.+.49*(1.-k)+.28*uPower;
        if (band>1.5) width *= .86+.18*wav;
    } else {
        // A real arch with two fixed footpoints and a bundle of offset strands.
        float arch = sin(PI*s), a = (s-.5)*spec.w;
        float w = seed*100.;
        float amp = spec.z*(.82+.14*cos(t*.38+w));
        float h = arch*amp-.010;
        h += arch*(.004*sin(17.*s+w-t*.99)+.003*sin(31.*s+t*1.54+w));
        vec3 U = D*cos(a)+X*sin(a);
        center = (1.061+h)*U+Y*arch*(.019*sin(5.2*s+w-t*.38)+.041*cos(w));
        dir = normalize(spec.w*(X*cos(a)-D*sin(a))+PI*cos(PI*s)*amp*U);
        width *= .66+.32*cos(3.14159*(s-.5));
    }
    vec3 V = normalize(cameraPosition/uScale-center);
    vec3 transverse = normalize(cross(dir, V)+vec3(.000001));
    vWorld = center+side*width*transverse;
    gl_Position = projectionMatrix*viewMatrix*modelMatrix*vec4(vWorld, 1.);
}
