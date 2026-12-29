#version 300 es
precision highp float;
precision highp int;
layout(location=0) in ivec4 cell;
layout(location=1) in ivec4 finish;
uniform vec3 origin, focus;
uniform mat3 view;
uniform vec2 span;
out vec2 uv;
out vec3 pos;
flat out vec3 normal;
flat out vec2 tile;
flat out int family;
flat out float shade;
const vec3 normals[6]=vec3[6](
    vec3(0,0,1),vec3(1,0,0),vec3(0,0,-1),vec3(-1,0,0),vec3(0,1,0),vec3(0,-1,0));
void main(){
    normal=normals[cell.w];
    vec3 right=normal.y==0. ? vec3(normal.z,0.,-normal.x) : vec3(1,0,0);
    uv=vec2(gl_VertexID&1,gl_VertexID>>1);
    pos=vec3(cell.xyz)-origin+normal*.5+right*(uv.x-.5)+cross(right,normal)*(uv.y-.5);
    vec3 p=view*(pos-focus);
    gl_Position=vec4(2.*p.xy/span,-p.z/1024.,1.);
    family=finish.z;
    shade=1.-.115*float(finish.w);
    tile=vec2(finish.xy)-vec2(1.,0.);
}
