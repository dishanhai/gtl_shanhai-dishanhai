#version 150

#moj_import <gt_shanhai:chaos_color.glsl>

in vec4 vertexColor;
uniform int LinearTarget;
out vec4 fragColor;

void main() {
    vec3 light = chaosLinear(vertexColor.rgb) * vertexColor.a;
    fragColor = vec4(chaosEmission(light, LinearTarget), 1.0);
}
