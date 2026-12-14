#version 150

uniform sampler2D Sampler0;
uniform vec4 Frame, Fade, Mist;
uniform float Sweep;
uniform mat4 ModelViewMat;
in vec2 uv;
in vec3 eye;
in float edge;
flat in int part;
flat in int face;
out vec4 fragColor;

float stripe(float distance, float width) {
    float footprint = max(.002, .56 * fwidth(distance));
    return (1. - smoothstep(width - footprint, width + footprint, abs(distance)))
          * min(1., width / footprint);
}

vec3 plate() {
    vec3 n = normalize(cross(dFdx(eye), dFdy(eye)));
    vec3 v = normalize(-eye);
    vec3 l = normalize(vec3(-.42, .75, .56));
    float key = .65 + .34 * max(0., dot(n,l));
    float reflection = pow(max(0., dot(reflect(-l,n),v)), 14.);
    float grazing = 1. - abs(dot(n,v));
    vec2 span = Frame.zw - Frame.xy;
    vec3 metal = textureGrad(Sampler0, Frame.xy + span * clamp(uv,.032,.968),
                              dFdx(uv) * span, dFdy(uv) * span).rgb;
    vec3 body = metal * (.87 + key * .46) + vec3(.014,.025,.052);
    vec3 trim = vec3(.44,.54,.72) * key + vec3(.09,.10,.13) * grazing;
    vec3 inset = vec3(.105,.132,.214);
    vec3 violet = vec3(.62,.46,1.);
    vec3 amber = vec3(.91,.693,.41);
    float lit = .84 + .16 * cos(Sweep);
    float h = uv.y - .5;
    float shoulder = stripe(h, .09);
    float lip = stripe(abs(h) - .39, .050);
    float cut = stripe(edge - .924,.045);
    float band = stripe(uv.y - .76,.031);
    float tooth = stripe(uv.x - .18, .071);
    float inlay = stripe(uv.x - .26 - .46 * abs(h), .022);
    float latch = stripe(abs(uv.x - .5) - .32, .045);
    float channel = stripe(h, .045);
    float pair = stripe(abs(h) - .19, .044);
    float glint = .075 * reflection;
    if (part == 3 || part == 4) {
        // Fixed mirror-image clamps point back towards the control cabin.
        if (face >= 2) {
            vec3 flank = mix(body * .78 + trim * (.55 * lip + .17), inset, shoulder);
            return flank + (part == 3 ? lit : .48) * amber * channel * (.56 + .44 * latch);
        }
        if (part == 4) return mix(trim, inset, shoulder) + amber * .65 * stripe(h,.024);
        vec3 socket = mix(vec3(.77,.839,.91) * key, body, step(.78,edge));
        socket = mix(socket, inset, stripe(h,.325));
        return socket + trim * (.73 * cut + .22 * pair) + amber * lit * (inlay + pair * latch * .60) + glint;
    }
    if (part == 2) return inset + trim * (.21 + .3 * lip);
    if (part == 1) {
        float ribbon = stripe(h,.165);
        return body * .7 + trim * lip + ribbon * (violet * lit + vec3(.16,.22,.19));
    }
    if (face >= 2) {
        return body * .56 + trim * lip + violet * (.12 + .54 * tooth) * shoulder;
    }
    vec3 panel = mix(body, inset, step(.81,edge));
    panel += trim * (.69 * cut + .35 * band) + glint;
    panel += violet * (tooth * .72 + .14) * band;
    return panel;
}

void main() {
    vec3 relative = transpose(mat3(ModelViewMat)) * eye;
    float distanceToEye = Fade.z > .5 ? max(length(relative.xz), abs(relative.y)) : length(eye);
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, distanceToEye) * Mist.a : 0.;
    vec3 color = plate();
    if (Fade.w > .5) {
        if (fog >= 1.) discard;
        fragColor = vec4(color, 1. - fog);
    } else {
        fragColor = vec4(mix(color, Mist.rgb, fog), 1.);
    }
}
