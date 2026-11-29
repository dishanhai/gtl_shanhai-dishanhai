#version 150

uniform vec4 MarkMotion;
uniform float MarkEnergy;
noperspective in vec3 material;
flat in float layer;
flat in float contour;
out vec4 fragColor;

void main() {
    float core = 1.0 - step(.1, abs(layer - 3.0));
    float delay = .019 * mod(contour + layer, 4.0);
    float start = .18 + delay;
    float reveal = clamp((MarkMotion.x - start) / .29, 0.0, 1.0);
    float line = smoothstep(material.z - .045, material.z + .045, reveal);
    float visible = mix(line * smoothstep(start, start + .075, MarkMotion.x),
                        smoothstep(.015, .19, MarkMotion.x), core);
    float accent = step(4.5, layer);
    float light = .79 + .19 * (1.0 - material.z);
    float time = MarkMotion.y;
    float travel = fract(time * .091);
    float distance = abs(material.z - mix(travel, MarkMotion.z, step(.001, MarkMotion.z)));
    float pulse = exp2(-360.0 * distance * distance) * (.075 + MarkMotion.z * .27);
    pulse += core * (.036 + .034 * sin(time * 1.21) + .13 * sin(MarkMotion.z * 3.14159));
    vec3 metal = mix(Silver * light, Gold * .74, accent * .48);
    vec3 rgb = mix(Blue * .66, metal, material.y);
    rgb = mix(rgb, Origin, (pulse * MarkEnergy + core * .11) * material.y);
    float alpha = material.x * visible * mix(.48, .97, material.y);
    fragColor = vec4(rgb * alpha, alpha);
}
