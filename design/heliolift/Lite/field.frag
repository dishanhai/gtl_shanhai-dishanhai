#version 300 es
precision highp float;
flat in vec3 a;
flat in vec3 b;
flat in float seed;
in vec2 xy;
uniform float time,power;
out vec4 color;
float sq(float v){return v*v;}
void main(){
    vec3 delta=b-a;
    float len=length(delta);
    vec2 axis=delta.xy/max(length(delta.xy),.0001);
    float along=dot(xy-a.xy,axis);
    float ortho=dot(xy-a.xy,vec2(-axis.y,axis.x));
    float f=clamp(along/max(.0001,length(delta.xy)),0.,1.);
    float s=f*len;
    vec3 spot=a+delta*f;
    float d=length(xy-spot.xy);
    float cap=f>0.5?1.:-1.;
    float ds=min(length(xy-a.xy),length(xy-b.xy));
    float footprint=max(.014,fwidth(ortho)*.45);
    if(d>1.65 && ds>2.55) discard;
    // Whole harmonics keep both the packets and the cooling stream seamless
    // at the end of the 18 second reference orbit.
    float clock=time*.3490658504;
    float angle=s*1.12-clock*9.+seed;
    float wind=sin(f*3.14159265);
    float scatter=.27+.41*wind;
    float wave=.5+.5*cos(1.15*s-15.*clock+seed);
    float packet=pow(wave,8.);
    float aperture=max(.001,length(delta.xy)/len);
    float fade=smoothstep(.04,.35,aperture);
    float fiber=0., ions=0.;
    for(int i=0;i<5;i++){
        float phase=angle+float(i)*1.256637;
        float drift=scatter*sqrt(max(0.,wind))*cos(phase);
        float glint=pow(max(0.,cos(s*2.36-30.*clock+phase*2.)),14.);
        float strand=exp(-sq((ortho-drift)/(.037+footprint)))*.063/(.037+footprint);
        fiber+=strand*(.15+.09*sin(phase)+glint*.93);
        float curl=sin(phase*.5+clock*.5)*wind;
        float pellet=exp(-sq((ortho-drift-.61*curl)/(.042+footprint)));
        ions+=pellet*pow(max(0.,cos(s*2.9-39.*clock+float(i)*4.53)),38.);
    }
    float edge=exp(-sq((d-abs(ortho))/.12));
    float core=exp(-sq(d/(.127+.042*packet)));
    float sheath=exp(-sq(d/(.33+wind*.043)));
    float heat=exp(-sq(d/.86));
    float contact=(exp(-sq(ds/.48))+.18*exp(-sq(ds/1.35)))*(1.-smoothstep(1.45,2.5,ds));
    vec3 flux=vec3(1.,.009,.031)*(1.55*sheath+.081*heat);
    flux+=vec3(5.,.98,.72)*core*(.61+1.76*packet);
    flux+=(vec3(1.87,.084,.092)*fiber+vec3(2.8,.7,.46)*ions)*edge;
    flux*=1.-smoothstep(1.32,1.65,d);
    flux+=contact*vec3(4.3,1.16,.81)*(.96+.18*sin(12.*clock+seed+cap));
    // Test the projected beam centre against the same depth attachment as the hull.
    gl_FragDepth=clamp(.5-spot.z/2048.,0.,1.);
    color=vec4(sqrt(max(flux*power*fade,vec3(0.))/12.),0.);
}
