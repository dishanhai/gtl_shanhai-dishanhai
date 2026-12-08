#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_pocket_ray.glsl>

uniform int CompatibilityDepth;
uniform vec4 CopyRect;
uniform sampler2D SceneDepth;

in vec4 vertexColor;
uniform int LinearTarget;
out vec4 fragColor;

void main() {
    if (CompatibilityDepth != 0 && pocketDepthHole(SceneDepth, gl_FragCoord.xy, CopyRect, gl_FragCoord.z)) discard;
    vec3 light = chaosLinear(vertexColor.rgb) * vertexColor.a;
    fragColor = vec4(chaosEmission(light, LinearTarget), 1.0);
}
