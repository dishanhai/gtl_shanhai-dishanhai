#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int WorldSurface;

out vec2 texCoord;
out vec3 viewNormal;
out vec3 localPosition;
out float faceTone;
out float cameraDistance;
flat out vec3 surfaceNormal;
flat out float surfaceRole;
flat out float arcRadius;
flat out ivec2 fixture;

void main() {
    int role = UV1.y & 31;
    if (WorldSurface == 2 && role > 12 && role != 18) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    vec4 cameraPosition = ModelViewMat * vec4(Position + (WorldSurface == 2 ? .000055 * Normal : vec3(0.0)), 1.0);
    gl_Position = ProjMat * cameraPosition;
    texCoord = UV0;
    viewNormal = mat3(ModelViewMat) * Normal;
    localPosition = Position;
    faceTone = Color.r;
    cameraDistance = length(cameraPosition.xyz);
    surfaceNormal = Normal;
    surfaceRole = round((Color.r - Color.g) * 255.0);
    arcRadius = float((UV2.x & 15) | ((UV2.y & 15) << 4)) / 160.0;
    fixture = UV1;
}
