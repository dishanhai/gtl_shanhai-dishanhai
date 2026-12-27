#version 150
uniform vec4 Scene;
uniform vec4 ColorModulator;
uniform vec3 Tint;
in vec2 point;
out vec4 fragColor;

float hash(vec2 p){
    vec3 q = fract(vec3(p.xyx)*vec3(.1031,.11369,.13787));
    q += dot(q,q.yzx + 19.19);
    return fract((q.x+q.y)*q.z);
}
float dust(vec2 p) {
    vec2 i = floor(p), f=fract(p);
    f = f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
float stars(vec2 uv, float seed, float phase){
    vec2 cell=floor(uv);
    float q=hash(cell+seed);
    vec2 off=fract(uv)-.2-.6*vec2(fract(q*53.),fract(q*173.));
    float rad=dot(off,off);
    return smoothstep(.82,.98,q)*exp(-rad*620.)*(.69+.29*cos(phase+341.*q));
}
float line(float d, float halfWidth, float aa){
    return 1.-smoothstep(halfWidth,halfWidth+aa,abs(d));
}
float hex(vec2 p) {
    vec2 repeat = vec2(1.,1.73205);
    vec2 a=mod(p,repeat)-.5*repeat, b=mod(p-.5*repeat,repeat)-.5*repeat;
    vec2 h=abs(dot(a,a)<dot(b,b)?a:b);
    return .5-max(h.x,dot(h,vec2(.5,.8660254)));
}
vec4 seal(vec2 p,float d,float aa,float phase){
    p=mat2(.928,.372,-.372,.928)*p;
    float z=sqrt(max(0.,1.-d*d/.3025));
    float grid=line(hex(p*(5.6-1.4*z)),.044,aa*4.);
    float disk=1.-smoothstep(.55,.55+aa,d);
    vec3 body=Tint*(.2+.32*(1.-z)+grid*(.52+.25*cos(phase+z*4.)));
    float angle=atan(p.y,p.x+.0001);
    float ray=line(sin(angle*3.),.044,aa*3.)*smoothstep(.49,.55,d)*(1.-smoothstep(.78,.88,d));
    float track=length(p*vec2(1.,2.55))-.88;
    float ring=line(track,.055,aa*2.)*(p.y>0. ? 1. : 1.-disk);
    float hoop=line(d-.82,.023,aa)*(.68+.32*cos(24.*angle));
    float tick=line(d-.84,.1,aa)*line(sin(3.*angle),.16,aa*2.);
    float glow=exp(-abs(d-.55)*9.);
    vec3 color=mix(Tint,body,disk)+.19*glow;
    color=mix(color,vec3(1.,.26,.23),ray);
    color=mix(color,vec3(.59,.62,.79),max(hoop,ring));
    color=mix(color,vec3(1.,.49,.35),tick);
    return vec4(color,clamp(disk+hoop+tick+ring+ray+glow*.48,0.,1.));
}
void main(){
    float d=length(point), t=Scene.x;
    float pixel=max(.00001,fwidth(d));
    if(Scene.y>.5){
        fragColor=seal(point,d,pixel,t);
        fragColor.a*=ColorModulator.a;
        return;
    }
    // The backup sky uses only the projected coordinates available to the badge shader.
    vec2 p=point;
    vec2 drift=vec2(sin(t),.45*(1.-cos(t)));
    float fog=dust(p*2.5)+.41*dust(6.*p)+.17*dust(16.*p);
    float lane=abs(p.y+.42*p.x+.13-fog*.18);
    vec2 a=p*vec2(.45,.68)+vec2(.81,.75);
    vec2 b=p*vec2(.45,.68)-vec2(.99,.034);
    vec3 sky=vec3(.029,.038,.086)+vec3(.082,.076,.135)*exp(-dot(a,a)*1.97)
            +vec3(.051,.046,.103)*exp(-dot(b,b)*2.41);
    sky+=vec3(.04,.034,.057)*exp(-1.98*d*d);
    sky+=vec3(.026,.015,.014)*fog*fog*exp(-lane*3.);
    float field=stars((p+.024*drift)*6.6,13.,t)+.61*stars((p+.006*drift)*14.2,51.,t);
    sky+=vec3(.32,.32,.36)*field;
    fragColor=vec4(sky*(1.-.76*Scene.z),1.);
}
