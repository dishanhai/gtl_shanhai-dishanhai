#version 150

#moj_import <fog.glsl>
#define STELLAR_VERTEX
#moj_import <gt_shanhai:stellar_plasma_field.glsl>

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 CoronaClip;
uniform float StellarScale;
uniform float PlasmaPhase;
uniform float SurfaceRelief;
uniform int FogShape;

out vec3 localPosition;
out vec2 uv;
out vec4 tint;
out float vertexDistance;

void main() {
    bool volume = UV0.x >= 2.0;
    float surface = StellarScale;
    if (!volume && SurfaceRelief > 0.0) surface *= 1.0 + stellarShape(normalize(Position), PlasmaPhase, SurfaceRelief);
    vec3 position = Position * surface;
    vec2 clip = mix(CoronaClip.xy, CoronaClip.zw, Position.xy * .5 + .5);
    gl_Position = volume ? vec4(clip, 0.0, 1.0) : ProjMat * ModelViewMat * vec4(position, 1.0);
    localPosition = volume ? vec3(clip, 0.0) : position;
    uv = UV0;
    tint = Color;
    vertexDistance = fog_distance(ModelViewMat, volume ? vec3(0.0) : position, FogShape);
}
