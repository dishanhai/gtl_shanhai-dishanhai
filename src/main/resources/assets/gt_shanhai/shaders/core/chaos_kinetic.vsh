#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 Parts[32];
uniform int Field;
out vec2 uv;
out vec2 maskUV;
out vec3 normal;
out vec3 tangent;
out vec3 local;
out float signal;
flat out float phase;
flat out float energyCore;
out vec3 towardEye;
void main() {
    mat4 part = Parts[gl_InstanceID];
    vec3 n = normalize(transpose(inverse(mat3(part))) * Normal);
    vec3 t = normalize(abs(Normal.y) < .9 ? cross(vec3(0,1,0),Normal) : cross(vec3(0,0,1),Normal));
    normal = n;
    tangent = normalize(mat3(part)*t);
    uv = UV0;
    maskUV = vec2(UV2)/32767.;
    local = Position;
    phase = part[1].w;
    energyCore = part[2].w;
    signal = Color.r * part[0].w;
    vec3 p = (part * vec4(Position,1)).xyz;
    if (Field == 1) p += n * (.018 + .015*signal);
    vec4 eyePosition = ModelViewMat * vec4(p,1);
    towardEye = -eyePosition.xyz;
    towardEye = transpose(mat3(ModelViewMat)) * towardEye;
    gl_Position = ProjMat * eyePosition;
}
