#version 300 es
precision highp float;
layout(location=0) in vec3 source;
layout(location=1) in vec3 collector;
uniform vec3 origin,focus;
uniform mat3 view;
uniform vec2 span;
flat out vec3 a;
flat out vec3 b;
flat out float seed;
out vec2 xy;
void main(){
    a=view*(source-origin-focus);
    b=view*(collector-origin-focus);
    // An interrupted channel changes the draw order. Anchor each pulse to its
    // own emitter direction so neighbouring jets keep their phase.
    seed=dot(normalize(source-origin),vec3(7.41,4.98,3.47));
    vec2 corner=vec2(gl_VertexID&1,gl_VertexID>>1);
    xy=mix(min(a.xy,b.xy)-2.6,max(a.xy,b.xy)+2.6,corner);
    gl_Position=vec4(2.*xy/span,0.,1.);
}
