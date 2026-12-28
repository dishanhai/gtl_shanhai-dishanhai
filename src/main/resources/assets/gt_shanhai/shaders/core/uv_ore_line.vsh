#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;

out vec3 eyePos;
out float distanceToEye;
out vec2 local;
out vec4 alloy;
out float light;

void main() {
    eyePos = (ModelViewMat * vec4(Position, 1.0)).xyz;
    gl_Position = ProjMat * vec4(eyePos, 1.0);
    distanceToEye = fog_distance(ModelViewMat, Position, FogShape);
    float level = floor(UV0.x * .25);
    light = mix(.46, 1.0, level / 15.0);
    local = vec2(UV0.x - 4.0 * level, UV0.y);
    alloy = Color;
}
