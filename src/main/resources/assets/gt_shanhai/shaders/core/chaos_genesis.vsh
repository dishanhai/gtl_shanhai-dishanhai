#version 150
uniform sampler2D MaterialPaths;
uniform mat4 LocalToClip;
uniform vec2 Viewport;
uniform float Pixels;
flat out vec4 inlet;
flat out vec4 outlet;
flat out vec4 material;

void main() {
    int id=gl_InstanceID;
    inlet=texelFetch(MaterialPaths,ivec2(id,0),0);
    outlet=texelFetch(MaterialPaths,ivec2(id,1),0);
    material=texelFetch(MaterialPaths,ivec2(id,2),0);
    vec4 a=LocalToClip*vec4(inlet.xyz,1),b=LocalToClip*vec4(outlet.xyz,1);
    vec2 corner=vec2(float(gl_VertexID&1),float(gl_VertexID>>1));
    float radius=3.6*inlet.w;
    if(max(a.w,b.w)<-radius) { gl_Position=vec4(2,2,0,1); return; }
    if(min(a.w,b.w)<radius+.02) { gl_Position=vec4(corner*2.0-1.0,0,1); return; }
    vec2 pa=a.xy/a.w,pb=b.xy/b.w;
    vec2 pad=(radius*Pixels/min(a.w-radius,b.w-radius)+2.0)*2.0/Viewport;
    gl_Position=vec4(mix(clamp(min(pa,pb)-pad,-1.0,1.0),clamp(max(pa,pb)+pad,-1.0,1.0),corner),0,1);
}
