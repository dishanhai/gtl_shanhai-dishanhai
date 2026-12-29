#version 300 es
precision highp float;
uniform vec2 pixel;
in vec2 uv;
out vec4 color;
float rand(vec2 p){
    vec3 a=fract(vec3(p.xyx)*vec3(.1031,.103,.0973));
    a+=dot(a,a.yzx+33.33);
    return fract((a.x+a.y)*a.z);
}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(rand(i),rand(i+vec2(1,0)),f.x),
               mix(rand(i+vec2(0,1)),rand(i+1.),f.x),f.y);
}
float cloud(vec2 p){
    float a=.54,n=0.;
    for(int i=0;i<8;i++){
        n+=a*noise(p);
        a*=.48;
        p=mat2(1.61,-1.21,1.21,1.61)*p+vec2(8.27,13.52);
    }
    return n;
}
vec3 stars(vec2 p,float density,float width){
    vec2 id=floor(p);
    if(rand(id)>density) return vec3(0.);
    vec2 c=vec2(rand(id+15.67),rand(id+8.91))*.76+.12;
    vec2 d=(fract(p)-c)/width;
    float r=dot(d,d);
    float glow=pow(rand(id+5.4),6.);
    float strength=(.04+glow*2.)*exp(-r*1.73)+glow*.026*exp(-r*.036);
    strength+=glow*.096*exp(-52.*abs(d.x*d.y)-r*.034);
    return strength*mix(vec3(.52,.65,1.),vec3(1.,.73,.56),rand(id+6.71));
}
void main(){
    vec2 p=(uv-.5)*vec2(pixel.x/pixel.y,1.);
    float vapor=cloud(p*4.9+vec2(17.3,2.));
    float flow=cloud(p*5.7+vapor*vec2(2.4,1.9));
    float band=p.y-p.x*.34+.08+.4*(flow-.5);
    float dust=exp(-band*band*23.)*pow(max(0.,vapor+flow*.94-.41),3.);
    vec3 hue=mix(vec3(.013,.089,.43),vec3(.117,.022,.224),smoothstep(-.53,.44,p.x+.5*flow-.2));
    vec3 field=vec3(.001,.0011,.005)+dust*hue+vec3(.008,.016,.074)*pow(vapor,4.);
    field+=vec3(.021,.021,.069)*exp(-6.*dot(p,p));
    field+=stars(p*246.,.094,.15)+stars(p*90.,.11,.065)+stars(p*35.,.086,.043);
    color=vec4(sqrt(field),1.);
}
