uniform mat4 viewMatrix;
uniform vec3 cameraPosition;

uniform sampler3D uField;
uniform vec3 uLight;
uniform float uTime;
uniform float uStage;
uniform float uCut;
uniform float uPower;
uniform float uScale;
uniform float uMiniature;

// The exhibit writes directly to the world. Compress its highlights here while the
// terminal and full-size station keep their linear colours for the HDR composite.
vec3 surfaceColor(vec3 linearColor) {
    if (uMiniature < .5) return linearColor;
    vec3 c = max(linearColor, vec3(0.));
    return pow(c / (.56 + c), vec3(1. / 2.2));
}

float sectionPlane(vec3 radial) {
    vec3 right = vec3(viewMatrix[0][0], viewMatrix[1][0], viewMatrix[2][0]);
    vec3 up = vec3(viewMatrix[0][1], viewMatrix[1][1], viewMatrix[2][1]);
    vec3 plane = normalize(normalize(cameraPosition)*.60-right*.79+up*.12);
    return dot(radial, plane)-(1.01-uCut*.82);
}

float cold() {
    return smoothstep(.025, .79, uLight.b-uLight.r);
}

float sat(float a) {
    return clamp(a, 0., 1.);
}

float sq(float s) {
    return s*s;
}

vec3 sat(vec3 a) {
    return clamp(a, 0., 1.);
}

float hash(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx)*vec3(.1031, .1030, .0973));
    p3 += dot(p3, p3.yzx+33.33);
    return fract((p3.x+p3.y)*p3.z);
}

float hash3(vec3 p) {
    p = fract(p*.1031);
    p += dot(p, p.zyx+31.32);
    return fract((p.x+p.y)*p.z);
}

mat2 spin(float t) {
    float s = sin(t), c = cos(t);
    return mat2(c, s, -s, c);
}
const mat3 J = mat3(0., .8, .6, -.8, .36, -.48, -.6, -.48, .64);

float n3(vec3 p) {
    vec3 f = fract(p);
    return textureLod(uField, (floor(p)+f*f*(3.-2.*f)+.5)/64., 0.).r;
}

vec3 nvec(vec3 p) {
    vec3 f = fract(p);
    return textureLod(uField, (floor(p)+f*f*(3.-2.*f)+.5)/64., 0.).rgb;
}

float fbm(vec3 p) {
    float s = .5*n3(p);
    p = J*p*2.08+1.73;
    s += .25*n3(p);
    p = J*p*2.03+.29;
    s += .125*n3(p);
    p = J*p*2.07+3.8;
    s += .0625*n3(p);
    p = J*p*2.11-.37;
    return s+.0625*n3(p);
}

float ridged(vec3 p) {
    float a = .5;
    float s = 0.;
    for (int i = 0;i<5;i++) {
        float f = abs(n3(p)-.5)*2.;
        s += a*(1.-f);
        p = J*p*2.09+1.26;
        a *= .52;
    }
    return s;
}
