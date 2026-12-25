#version 150
uniform sampler2D Sampler0;
uniform vec4 PlateUv;
uniform vec3 InkStyle;
in vec2 uv;
out vec4 fragColor;
void main() {
    vec4 pigment=texture(Sampler0,PlateUv.xy + uv*PlateUv.zw);
    vec2 edge=min(uv,1.0-uv);
    float coverage=mix(1.0,smoothstep(0.0,0.06,min(edge.x,edge.y)),InkStyle.y);
    float a=pigment.a*coverage*InkStyle.x;
    fragColor=vec4(mix(pigment.rgb,pigment.rgb*a,InkStyle.z),a);
}
