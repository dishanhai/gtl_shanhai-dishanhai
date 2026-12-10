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
uniform int MaterialRing;
uniform float MaterialTier;
uniform sampler2D MaterialCells;

out vec2 texCoord;
out vec3 viewNormal;
out vec3 localPosition;
out vec3 localView;
out float faceTone;
out float cameraDistance;
out float studyViewZ;
flat out vec3 surfaceNormal;
flat out float surfaceRole;
flat out float arcRadius;
flat out ivec2 fixture;
flat out int reliefWall;

const vec3 FACE_NORMALS[6] = vec3[6](vec3(0,-1,0), vec3(0,1,0), vec3(0,0,-1),
        vec3(0,0,1), vec3(-1,0,0), vec3(1,0,0));

void main() {
    int role = UV1.y & 31;
    if (WorldSurface == 2 && role > 12 && role != 18) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        return;
    }
    bool relief = MaterialRing < 0 && (UV2.y & 16) != 0;
    reliefWall = relief && (UV2.y & 8) != 0 ? 1 : 0;
    vec3 faceNormal = relief ? FACE_NORMALS[UV2.y & 7] : Normal;
    vec3 position = Position;
    if (relief) {
        float tier = MaterialTier;
        if (tier < 0.0) tier = round(texelFetch(MaterialCells, ivec2(UV1.x % 128, UV1.x / 128), 0).r * 255.0);
        if (reliefWall != 0 && (tier < 1.5 || WorldSurface == 2)) {
            gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
            return;
        }
        float depth = tier < 1.5 ? 0.0 : (.50 + .25 * (tier - 2.0)) * float(UV2.x) / (68.0 * 16.0);
        position -= faceNormal * depth;
    }
    vec4 cameraPosition = ModelViewMat * vec4(position + (WorldSurface == 2 ? .000055 * faceNormal : vec3(0.0)), 1.0);
    gl_Position = ProjMat * cameraPosition;
    texCoord = UV0;
    viewNormal = mat3(ModelViewMat) * Normal;
    localPosition = Position;
    localView = -transpose(mat3(ModelViewMat)) * cameraPosition.xyz;
    faceTone = Color.r;
    cameraDistance = length(cameraPosition.xyz);
    studyViewZ = cameraPosition.z;
    surfaceNormal = faceNormal;
    surfaceRole = round((Color.r - Color.g) * 255.0);
    arcRadius = float((UV2.x & 15) | ((UV2.y & 15) << 4)) / 160.0;
    fixture = UV1;
}
