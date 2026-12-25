#version 150

uniform mat4 ModelViewMat;
uniform vec4 Assembly; // sweep phase, moving, awaiting material, server work fraction
uniform vec2 Fade;
in vec3 cube;
in vec3 local;
in vec3 view;
flat in int material;
out vec4 fragColor;

float line(float d, float width, float aa) {
    return 1. - smoothstep(width - aa, width + aa, abs(d));
}

void main() {
    // The two smaller coordinates lie in the face. Use their derivatives to filter subpixel engraving.
    vec3 a = abs(cube);
    float major = min(max(a.x, a.y), min(max(a.y, a.z), max(a.x, a.z)));
    float minor = min(a.x, min(a.y, a.z));
    float d = .5 - major;
    float aa = clamp(.48 * length(fwidth(cube)), .001, .16);
    float detail = 1. - smoothstep(.035, .105, aa);
    float chamfer = line(d - .044, .013, aa);
    float joint = line(d - .104, .009, aa) * smoothstep(.22, .29, minor);
    float notch = line(d - .048, .019, aa) * line(minor, .085, aa);
    float fillet = exp(-16. * d);

    vec3 normal = normalize(cross(dFdx(local), dFdy(local)));
    vec3 eye = -normalize(view);
    vec3 radial = normalize(local);
    vec3 face = mat3(ModelViewMat) * normal;
    float edge = 1. - max(0., dot(face, eye));
    float sun = max(0., dot(normal, vec3(.36, .81, -.46)));
    float core = max(0., dot(normal, -radial));
    vec3 halfLight = normalize(eye + mat3(ModelViewMat) * vec3(-.36, .81, .46));
    float polish = pow(max(0., dot(face, halfLight)), 22.);
    float band = dot(local, vec3(.37, .80, -.48)) * .053 - Assembly.x;
    float scan = Assembly.y * pow(.5 + .5 * cos(6.2831853 * band), 20.);
    float glint = pow(.5 + .5 * dot(radial, vec3(-.51, .81, .28)), 12.);
    vec3 ice = vec3(.38, .81, 1.);
    vec3 silver = vec3(.85, .95, 1.);
    vec3 status = mix(ice, vec3(1., .55, .17), Assembly.z);
    bool mirror = material == 2;
    bool lamp = material == 3;
    vec3 coat = mirror ? mix(vec3(.36,.46,.68), silver, .42 + .34 * core)
                       : mix(vec3(.024,.053,.12), vec3(.16,.28,.43), sun);
    if (material == 1 || material == 4) coat *= .64;
    coat += ice * (.11 * edge * edge + .14 * glint + .26 * scan);
    coat += silver * (.29 * polish + .14 * fillet);
    float alpha = mirror ? .57 : .48;
    float wire = detail * (.54 * chamfer + .84 * joint);
    float contact = detail * notch;
    if (lamp) {
        float port = length(vec2(major, minor));
        coat = vec3(.64, .05, .12) + vec3(.42,.49,.35) * line(port, .21, aa);
        wire = detail * line(port - .33, .027, aa);
        contact = 0.;
        alpha = .42;
    }
    vec3 trace = mix(ice, silver, .28 + .49 * scan);
    coat = mix(coat, trace, min(1., wire));
    coat = mix(coat, status, contact);
    coat += status * (.16 + .1 * Assembly.w) * fillet * detail;
    alpha = max(alpha + .19 * scan, max(wire, contact));
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, length(view)) : 0.;
    fragColor = vec4(coat, alpha * (1. - fog));
}
