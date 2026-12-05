#version 150

uniform vec4 MarkMotion;
uniform float MarkEnergy;
noperspective in vec4 material;
flat in float layer;
flat in float core;
flat in vec3 ink;
out vec4 fragColor;

void main() {
    float delay = .018 * mod(layer, 5.0);
    float start = .18 + delay;
    float reveal = clamp((MarkMotion.x - start) / .29, 0.0, 1.0);
    float line = smoothstep(material.z - .045, material.z + .045, reveal);
    float visible = mix(line * smoothstep(start, start + .075, MarkMotion.x),
                        smoothstep(.015, .19, MarkMotion.x), core);
    float travel = fract(MarkMotion.y * .16);
    float sweep = material.z - travel;
    float pulse = .22 * exp2(-220.0 * sweep * sweep) * sin(travel * 3.141593);
    float closeout = MarkMotion.z;
    float radial = (material.w - .60 * closeout) * 17.0;
    pulse += .76 * exp2(-radial * radial) * sin(closeout * 3.141593);
    vec3 rgb = mix(ink * .65, ink * (.86 + .14 * (1.0 - material.z)), max(material.y, core));
    rgb = mix(rgb, Origin, clamp(MarkEnergy * pulse + core * .08, 0.0, 1.0));
    float alpha = material.x * visible * mix(.55, 1.0, max(material.y, core));
    fragColor = vec4(rgb * alpha, alpha);
}
