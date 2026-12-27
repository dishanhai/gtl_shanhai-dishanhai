#version 150
out vec4 fragColor;
in vec3 vA;

void main() {
    vec2 p = gl_PointCoord*2.-1.;
    float r = length(p), l = pow(vA.x, 98.);
    float w = .3/(1.+3.1*l);
    float a = exp(-r*r/(w*w))*(.08+vA.y*.55+1.38*l);
    float c = exp(-r*5.)*.34;
    float spike = (exp(-abs(p.x)*116.)+exp(-abs(p.y)*116.))*exp(-r*3.6);
    float mag = .18+.53*pow(vA.x, 3.)+l*3.2;
    float b = (a+l*(c+spike*.22))*mag*(1.-smoothstep(.6, 1., r));
    vec3 col = mix(vec3(.45, .66, 1.), vec3(1., .75, .49), pow(vA.z, 2.));
    fragColor = vec4(col*b, 1.);
}
