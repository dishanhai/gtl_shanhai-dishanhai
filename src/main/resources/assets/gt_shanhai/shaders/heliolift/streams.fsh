#version 150
#include "fields.glsl"
out vec4 fragColor;
flat in int selected;

centroid in vec4 vPath;
centroid in vec3 vWorld;

void illuminate() {
    // Edge samples of subpixel ribbons can lie past the interpolated strip.
    // Keep the radial profile nonnegative before fractional powers.
    float x = sat(abs(vPath.x)), s = sat(vPath.y), seed = vPath.z, band = vPath.w;
    float a = 1.-x;
    vec3 light = mix(uLight, vec3(1.), .63);
    float t = uTime;
    if (band<2.5) {
        float k = clamp((s-.28)*1.388889, 0., 1.);
        float ray = smoothstep(.1, .36, s)*(1.-smoothstep(.982, 1., s));
        float phase = k*3.78-t*(1.28+uPower*.45)+seed*11.;
        float pulse = pow(.5+.5*cos(6.2831853*phase+sin(k*11.-t*2.)), 6.);
        float flow0 = .64+.55*pulse+.22*cos(k*39.-t*9.+seed*44.);
        float end = smoothstep(.36, 1., k);
        float fall = 1.-smoothstep(.6, 1., x);
        vec3 color = mix(vec3(1., .25, .39), vec3(.98, .07, .12), end);
        if (band<.5) {
            float focus = 1.+.57*cos(6.2831853*k);
            float density = exp(-sq(x)*5.3)*fall*ray;
            vec3 fog = color*(.135+.13*uPower)*(.52*pulse+.57)*focus;
            fragColor = vec4(fog*density, 1.);
        } else if (band<1.5) {
            vec3 core = mix(vec3(1.62, .39, .48), vec3(.97, .005, .018), smoothstep(.0, .28, k));
            float profile = exp(-sq(x)*6.)+.12*(1.-x);
            fragColor = vec4(core*profile*(.98+.51*flow0)*(.81+uPower*.42), 1.);
        } else {
            float bloom = pow(max(.0, .52+.48*sin(k*9.-t*2.62+seed*41.)), .53);
            fragColor = vec4(mix(color, light, .10)*sq(a)*(.086+.44*pulse)*bloom*ray, 1.);
        }
    } else {
        float footprint = .64+.42*cos(6.2831853*s);
        float strand = sq(.55+.45*cos(17.*s+2.31*t+seed*42.));
        float life = .42+.38*cos(seed*376.+t*.55);
        float cloud = n3(vWorld*31.+.148*t);
        float reveal = smoothstep(-.02, .02, sectionPlane(normalize(vWorld)));
        float glow = (band>3.5 ? .19 : 1.74)*(1.-.87*smoothstep(2., 5., uStage)*(1.-reveal));
        vec3 color = mix(uLight*uLight, uLight, .63+strand*.32);
        vec3 arc = color*pow(a, 1.83)*glow*(.16+life)*(.28+footprint+strand*.76)*(.35+1.34*cloud);
        fragColor = vec4(arc, 1.);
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
