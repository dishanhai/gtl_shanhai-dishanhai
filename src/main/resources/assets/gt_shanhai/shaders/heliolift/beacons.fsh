#version 150
out vec4 fragColor;
flat in int selected;

in vec3 vLight;

void illuminate() {
    vec2 p = gl_PointCoord*2.-1.;
    float d = length(p);
    float glint = exp(-abs(p.y)*55.-abs(p.x)*5.2);
    float halo = exp(-4.7*d)*.33+exp(-11.4*d);
    float core = exp(-263.*dot(p, p))*3.71;
    vec3 iced = vec3(.98, .98, 1.49)*(core+halo*.88+glint*.22);
    vec3 red = vec3(1.43, .023, .09)*(core*.33+halo*.83+glint*.12);
    vec3 col = vLight.x<.5?iced:red*(vLight.x>1.5?1.1:.245);
    if (vLight.x>2.5) {
        vec3 glow = mix(vec3(.34, .66, 1.95), vec3(.43, 1.25, 2.03), smoothstep(.76, .93, vLight.z));
        col = glow*(core*.42+halo*1.43+glint*.33);
    }
    fragColor = vec4(col*vLight.y*(1.-smoothstep(.69, 1., d)), 1.);
}

void main() {
    illuminate();
    // Inspect the very same strands, endcaps and beacons. No second beam pass.
    if (selected != 0) {
        float peak = max(max(fragColor.r, fragColor.g), fragColor.b);
        fragColor.rgb = vec3(1.34, .76, .14) * peak;
    }
}
