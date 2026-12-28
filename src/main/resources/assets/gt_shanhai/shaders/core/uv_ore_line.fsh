#version 150

#moj_import <fog.glsl>

uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 eyePos;
in float distanceToEye;
in vec2 local;
in vec4 alloy;
in float light;
out vec4 fragColor;

void main() {
    // Screen derivatives give a flat normal for each machined facet, even on a mirrored build.
    vec3 normal = normalize(cross(dFdx(eyePos), dFdy(eyePos)));
    vec3 view = normalize(-eyePos);
    vec3 reflection = reflect(-view, normal);
    float edge = pow(1.0 - clamp(dot(normal, view), 0.0, 1.0), 3.0);
    float run = step(1.5, local.x);
    vec2 uv = local - vec2(2.0 * run, 0.0);
    vec2 dist = min(uv, 1.0 - uv);
    vec2 width = max(vec2(.0001), fwidth(uv));
    vec2 inset = smoothstep(vec2(.0), width * 1.3 + .012, dist);
    float chamfer = 1.0 - inset.x * inset.y;
    float diffuse = max(0.0, dot(normal, normalize(vec3(-.48, .78, .62))));
    float horizon = smoothstep(-.12, .27, reflection.y);
    float specular = pow(max(dot(reflection, normalize(vec3(-.5, .75, .48))), 0.0), 22.0);
    float brush = sin(uv.y * 173.0 + .8 * sin(uv.x * 6.28)) * .025 * (1.0 - smoothstep(.008, .04, width.y));
    vec3 color = alloy.rgb * (.48 + .46 * diffuse + .16 * horizon + brush);
    color += vec3(.82, .91, 1.0) * (.40 * specular + .18 * edge + .085 * chamfer);
    if (alloy.a > .8) {
        // The same prism is seen from both sides. Internal reflections travel with the cut faces.
        float cut = abs(uv.x - .5) * 2.0;
        float ray = sin(uv.x * 8.0 + uv.y * 5.0 + reflection.x * 3.0);
        float ribbon = pow(max(ray, 0.0), 10.0);
        float depth = clamp(.46 + normal.y * .44 + .23 * reflection.x + .21 * uv.y, 0.0, 1.0);
        color = mix(vec3(.044,.105,.31), vec3(.04,.73,.94), depth);
        color = mix(color, vec3(.38,1.0,.90), .5 * ribbon + .20 * run);
        color += (.18 * cut + .44 * chamfer + .25 * edge + specular) * vec3(.71,.96,1.0);
    } else if (alloy.a > .4) {
        color = alloy.rgb * (.70 + .22 * run + .12 * horizon) + vec3(.16 * chamfer + .22 * specular);
    } else {
        color *= mix(vec3(.81,.85,1.0), vec3(1.0), light) * light;
    }
    fragColor = linear_fog(vec4(color, 1.0), distanceToEye, FogStart, FogEnd, FogColor);
}
