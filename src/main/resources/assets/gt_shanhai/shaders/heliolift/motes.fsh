#version 150
out vec4 fragColor;
flat in int selected;

in vec3 vData;
uniform vec3 uLight;
uniform float uTime;

void illuminate() {
    vec2 p = (gl_PointCoord-.5)*2.;
    float r = length(p);
    vec3 col = mix(vec3(1., .60, .86), vec3(1., .065, .122), vData.x);
    if (vData.z>.5) {
        float f = exp(-15.6*r)+.17*exp(-5.2*r);
        float glint = exp(-abs(p.y)*226.)*exp(-abs(p.x)*3.2);
        float blink = .85+.18*cos(uTime*3.21+vData.y*41.);
        fragColor = vec4(mix(col, vec3(1.), .15)*(f*.49+.17*glint)*(1.-smoothstep(.6, 1., r))*blink, 1.);
    } else {
        float b = exp(-7.2*r*r)*sin(vData.x*3.14159)*(.095+.27*vData.y);
        fragColor = vec4(mix(col, vec3(1.), .3)*b, 1.);
    }
}

void main() {
    illuminate();
    // Inspect the very same strands, endcaps and beacons. No second beam pass.
    if (selected != 0) {
        float peak = max(max(fragColor.r, fragColor.g), fragColor.b);
        fragColor.rgb = vec3(1.34, .76, .14) * peak;
    }
}
