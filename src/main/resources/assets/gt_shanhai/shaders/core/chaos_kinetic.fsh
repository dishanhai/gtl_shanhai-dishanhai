#version 150
uniform sampler2D Atlas;
uniform int Field;
uniform int DebugView;
uniform float Daylight;
in vec2 uv;
in vec2 maskUV;
in vec3 normal;
in vec3 tangent;
in vec3 local;
in float signal;
flat in float phase;
flat in float energyCore;
in vec3 towardEye;
out vec4 fragColor;
void main() {
    vec3 light = normalize(vec3(-.37,.84,.39));
    vec3 n = normalize(normal);
    if (Field == 1) {
        vec4 mask = texture(Atlas,maskUV);
        float wave = .79 + .21*cos(6.283185*(local.x*1.6 + local.z*.31 - phase));
        if (energyCore > .5) {
            vec3 p = normalize(local);
            float band = pow(.5 + .5 * cos(28.0*p.y + 7.0*p.x*p.z - 6.283185*phase), 6.0);
            float cells = .5 + .5 * cos(dot(p, vec3(24.0,17.0,21.0)));
            vec3 platinum = mix(vec3(1.0,.72,.36), vec3(1.0,.97,.89), .32 + .68 * band);
            fragColor = vec4(platinum * (1.03 + .44*band), signal * (.38 + .48*band + .09*cells));
        } else {
            float power = mask.a * signal * wave;
            if (power < .01) discard;
            fragColor = vec4(mask.rgb * 1.3, power * .85);
        }
    } else {
        vec3 coat = texture(Atlas,uv).rgb;
        if (DebugView == 2) fragColor = vec4(coat,1.);
        else if (DebugView == 3) fragColor = vec4(n*.5+.5,1.);
        else if (DebugView == 4) {
            float nearWeight = 1.0 / (1.0 + length(towardEye)*.022);
            fragColor = vec4(vec3(nearWeight),1.);
        } else if (DebugView == 5) fragColor = vec4(.74,.85,.94,1.);
        else {
            float diffuse = max(dot(n,light),0.);
            float fill = max(dot(n,normalize(vec3(.69,.33,-.64))),0.);
            vec3 halfAngle = normalize(light + normalize(towardEye));
            float brushing = pow(abs(dot(normalize(tangent),halfAngle)),8.);
            float highlight = pow(max(dot(n,halfAngle),0.),14.);
            vec3 metal = coat*(.69 + .49*diffuse + .22*fill)
                       + vec3(.046,.051,.058) + (.025+.12*brushing)*highlight;
            fragColor = vec4(metal*Daylight,1.);
        }
    }
}
