#version 300 es
precision highp float;
precision highp int;
layout(location=0) in vec3 position;
layout(location=1) in vec3 normal;
layout(location=2) in vec2 texcoord;
layout(location=3) in float surface;

uniform vec3 uRight, uUp, uEye, uOrigin;
uniform vec2 uCenter, uScale;
out vec3 pos;
out vec3 nrm;
out vec2 local;
flat out int coat;
flat out int part;

void main(){
    vec3 p = position+uOrigin;
    vec2 xy = vec2(dot(p,uRight),dot(p,uUp));
    gl_Position = vec4((xy-uCenter)*uScale, -dot(p,uEye)/300., 1.);
    pos = position;
    nrm = normal;
    local = texcoord;
    coat = int(surface) & 15;
    part = int(surface) >> 4;
}
