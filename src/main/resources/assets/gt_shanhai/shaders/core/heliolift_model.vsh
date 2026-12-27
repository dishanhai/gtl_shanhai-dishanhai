#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 Orbit;
uniform vec4 Reading;
uniform float Radius;
uniform vec3 Tint;
uniform float SurveyLayer;

out vec2 uv;
out float ribbonRadius;
out vec3 ink;
flat out int part;
flat out float chosen;
flat out vec3 panelLight;

const vec3 alloy[18] = vec3[18](
    vec3(.21,.20,.19), vec3(.34,.32,.30), vec3(.69,.66,.64), vec3(.47,.44,.41),
    vec3(.64,.12,.16), vec3(.956,.276,.245), vec3(.976,.26,.16), vec3(1.,.78,.49),
    vec3(1.,.89,.69), vec3(.064,.052,.085), vec3(.145,.12,.18), vec3(.245,.205,.295),
    vec3(1.), vec3(1.), vec3(1.), vec3(1.), vec3(.18,.17,.16), vec3(.47,.34,.33)
);

void main(){
    ivec3 data = ivec3(Color.rgb * 255.0 + .5);
    part = data.x;
    int face = data.y;
    uv = UV0;
    ribbonRadius = 1.;
    vec3 p = mat3(Orbit) * Position;
    float t = Reading.x;
    if (part == 18) {
        panelLight = vec3(0.);
        // A selected ribbon is still subject to the observed channel mask.
        chosen = abs(Reading.z - float(face)) < .1 ? 1.0 : 0.0;
        if ((int(Reading.y) & (1 << face)) == 0) {
            gl_Position = vec4(2.,2.,2.,1.);
            ink = vec3(0.);
            return;
        }
        vec2 axis = p.xy / max(.01, length(p.xy));
        // Interpolate the signed offset and radius separately. Normalizing here
        // would bend the light axis at the diagonal of the tapered quad.
        ribbonRadius = mix(3.9,2.3,UV0.x);
        uv.y *= ribbonRadius;
        p.xy += vec2(-axis.y,axis.x) * uv.y;
        ink = mix(vec3(1.,.12,.18),vec3(1.,.78,.38),chosen);
    } else {
        chosen = abs(float(part) - Reading.w) < .1 ? 1.0 : 0.0;
        vec3 n = Orbit[face/2].xyz * ((face % 2 == 0) ? 1. : -1.);
        // The tangent axes follow HelioliftMesh.emit on all six block faces.
        vec3 key = normalize(vec3(-.52,.61,.59));
        vec3 u = Orbit[face/2 == 0 ? 1 : 0].xyz;
        vec3 v = Orbit[face/2 == 2 ? 1 : 2].xyz;
        panelLight = vec3(dot(u,key), dot(v,key), dot(n,key));
        float sun = max(0., panelLight.z);
        float depth = clamp(.6 + .58*p.z/Radius,.15,1.0);
        float rim = max(0., dot(n, vec3(.7,-.36,-.61)));
        ink = alloy[part] * ((.52 + .73*sun + rim*.4 + .04*float(data.z)) * depth);
        vec3 radial = normalize(p);
        if(part >= 9 && part <= 15){
            float limb = 1.-abs(radial.z);
            float band = .5+.5*sin(dot(Position,vec3(.086,.052,-.077))+t*2.);
            ink += Tint * (.035 + .38*limb*limb + .080*band);
            if(part >= 12) {
                float tide = .5+.5*cos(13.*radial.z-1.5+band+t);
                ink = mix(Tint*Tint,Tint,.16+.51*band+.31*tide);
                ink += part == 15 ? vec3(.36) : vec3(.22*tide+.12*sun);
            }
        } else if (part >= 5 && part <= 8) {
            float pulse = .72+.28*sin(4.*t+Position.x*.1+Position.z*.1);
            ink = alloy[part] * (1.+.45*pulse);
        } else {
            ink += Tint * (.08*rim+.11*max(0.,radial.z));
        }
        if(Reading.w >= 0.) {
            // A physical locator, not a second star. Keep warm gold exclusive
            // to the selected blocks, including on an amber shell.
            float energy = dot(ink,vec3(.27,.58,.15));
            vec3 steel = vec3(.82,.87,1.) * (.12 + .52*energy + .09*rim);
            if (part >= 12 && part <= 15) {
                steel = vec3(1.,.24,.25)*(.42 + .29*energy);
            } else if (part >= 4 && part <= 8) {
                steel = vec3(1.,.17,.22)*(.26 + .49*ink.r);
            }
            ink = mix(steel, vec3(1.22,.67,.18) + .21*sun, chosen);
            // Keep small selected apertures visible at the full-assembly zoom.
            if(chosen > .5) p.z += .12;
        }
        // HLL1 is sorted by Y, Z, X. SurveyLayer is the last inspected block's
        // local Y (-88..88), or -128 when idle or motion is reduced.
        if (SurveyLayer > -96.) {
            float offset = Position.y - SurveyLayer;
            float glow = 1. - smoothstep(0., 4.8, abs(offset));
            ink *= mix(1., .54, smoothstep(0., 5., offset));
            ink = mix(ink, vec3(1., .77, .35), .77*glow);
            ink += vec3(.42, .35, .17)*(1.-smoothstep(.1, 1.15, abs(offset)));
        }
    }
    gl_Position = ProjMat * ModelViewMat * vec4(p,1.);
}
