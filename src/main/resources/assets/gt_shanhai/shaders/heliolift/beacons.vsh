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

uniform float uTime, uHeight, uScale, uStage, uCut;

float sectionPlane(vec3 radial) {
    vec3 right = vec3(viewMatrix[0][0], viewMatrix[1][0], viewMatrix[2][0]);
    vec3 up = vec3(viewMatrix[0][1], viewMatrix[1][1], viewMatrix[2][1]);
    vec3 plane = normalize(normalize(cameraPosition)*.60-right*.79+up*.12);
    return dot(radial, plane)-(1.01-uCut*.82);
}

uniform vec3 uLight;
in vec4 info;
out vec3 vLight;

void main() {
    if (!activeChannel(info.x)) {
        gl_Position = vec4(2., 2., 2., 1.);
        gl_PointSize = 1.;
        return;
    }
    vec3 p = (modelMatrix*vec4(position, 1.)).xyz;
    vec3 v = normalize(cameraPosition-p);
    float mu = dot(normalize(p), v);
    float fac = info.y<.5?smoothstep(.06, .75, -mu):smoothstep(-.21, .51, mu);
    if (info.y>1.5) fac = max(.25, fac);
    float flicker = .80+.19*cos(uTime*1.52+info.w*38.);
    if (info.y>2.5) {
        float limb = exp(-pow(abs(mu-.486)*6.1, 2.));
        fac = (.024+.98*limb)*smoothstep(.04, .29, mu)*step(sectionPlane(normalize(p)), 0.);
        fac *= mix(.19, 1., smoothstep(.0, .8, uLight.b-uLight.r));
        fac *= .19+1.43*pow(info.w, 3.);
    }
    // A fully hidden beacon adds no radiance but its sprite can span 240 x 240 pixels.
    if (fac == 0.) {
        gl_Position = vec4(2., 2., 2., 1.);
        gl_PointSize = 1.;
        return;
    }
    vLight = vec3(info.y, fac*flicker*(.70+.43*info.w), info.w);
    p += v*uScale*.022;
    gl_Position = projectionMatrix*viewMatrix*vec4(p, 1.);
    gl_PointSize = clamp(info.z*uHeight*uScale*1.84/gl_Position.w, 2., 240.);
}
