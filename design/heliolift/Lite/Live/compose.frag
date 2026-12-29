#version 300 es
precision highp float;
uniform vec2 span;
uniform vec3 focus,tint;
uniform mat3 view;
uniform sampler2D hull,sky;
uniform float ball,exposure,bloom,grid,shell,lit;
in vec2 uv;
out vec4 color;
vec3 gather(float level){
    vec2 dx=.67*exp2(level)/vec2(textureSize(hull,0));
    vec3 a=textureLod(hull,uv+dx,level).rgb;
    a+=textureLod(hull,uv-dx,level).rgb;
    a+=textureLod(hull,uv+dx*vec2(-1,1),level).rgb;
    a+=textureLod(hull,uv+dx*vec2(1,-1),level).rgb;
    return a*.25;
}
void main(){
    vec4 raw=textureLod(hull,uv,0.);
    vec2 p=(uv-.5)*span+(view*focus).xy;
    float limb=abs(length(p)/ball-1.);
    vec3 backdrop=texture(sky,uv).rgb;
    vec3 space=backdrop*backdrop;
    space+=shell*grid*tint*(.28*exp(-limb*14.)+.041*exp(-limb*3.5));
    vec3 bg=mix(vec3(.006,.009,.019),space,lit);
    vec3 hdr=raw.rgb*raw.rgb*12.+bg*(1.-raw.a);
    if(bloom>.001){
        vec3 sharp=gather(1.)*.48+gather(2.)*.32+gather(3.)*.2;
        vec3 veil=gather(4.)*.42+gather(5.)*.34+gather(6.)*.24;
        hdr+=bloom*((sharp*sharp)*3.2+(veil*veil)*7.2)*vec3(1.,.91,1.16);
    }
    float vignette=1.-.44*dot(uv-.5,uv-.5);
    vec3 display=1.-exp(-hdr*exposure*vignette);
    color=vec4(pow(max(display,vec3(0.)),vec3(.574,.574,.562)),1.);
}
