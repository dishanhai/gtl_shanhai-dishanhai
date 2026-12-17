// The same octave stack drives both extinction and thin ionisation fronts.
// Rotating the lattice at every step keeps the dust from acquiring a grid.
vec2 nebulaCloud(vec2 q) {
    vec2 field=vec2(0.);
    float a=1.;
    for(int i=0;i<8;i++) {
        float v=wash(q);
        field+=a*vec2(v,abs(v)-.18);
        q=mat2(1.59,1.46,-1.46,1.59)*q+vec2(5.3,3.9);
        a*=.637;
        if(i==6)a*=1.-smoothstep(.67,1.62,px);
    }
    return field;
}

float nebulaFalloff(vec2 p) {
    return exp(-dot(p,p));
}

vec3 nebula(vec2 p) {
    vec2 aspect=vec2(w,1000.);
    float slim=1.-smoothstep(570.,1450.,w);
    vec2 drift=vec2(34.*sin(t*.094),20.*sin(t*.126));
    vec2 offset=framing*vec2(.048,.046);
    vec2 key=vec2(.271+.052*slim,.515)-offset;
    vec2 companion=vec2(.714-.046*slim,.267)-.31*offset;
    vec2 sky=(p-drift*.38)/aspect;
    vec2 u=(sky-.5+offset*(1.-.69*smoothstep(.25,.73,sky.x)))*vec2(1.78-slim*.99,1.);
    vec2 q=rot(.47)*u;
    vec2 f=vec2(rough(q*3.5),rough(3.7*q+21.+.19*sin(.11*t)));
    vec2 a=q+f*.092;
    // Ionised gas, a closer molecular cloud and the fine grains move in parallax.
    vec2 gas=nebulaCloud(a*vec2(4.3,4.8)+8.7);
    vec2 veil=nebulaCloud((q-drift*.00081+f*.041)*vec2(5.7,3.4)+4.2);
    float grainy=rough((q-drift*.00037)*91.);
    float spine=a.y-.095*sin(a.x*6.2+.49)-gas.x*.172-gas.y*.12;
    float wall=spine-.091+.094*veil.x+.014*grainy;
    float clouds=.58+.7*gas.x+.46*veil.y+.19*grainy;
    float strands=abs(gas.x+.41*veil.y+.13*grainy);
    float thread=exp(-strands*13.);
    float scatter=.78+thread*.46;
    float gold=nebulaFalloff((u+vec2(.35,-.14))*vec2(3.63,4.87));
    float blue=nebulaFalloff((u-vec2(.385,-.186))*vec2(3.2,4.));
    // A soft light echo travels along each front at a different rate.
    float amber=sin(.76*t-14.*length(sky-key));
    float azure=sin(.57*t-10.*length(sky-companion));
    gold*=.96+.16*amber;
    blue*=.94+.13*azure;
    vec3 neb=mix(vec3(.46,.098,.227),vec3(.174,.237,.599),smoothstep(-.23,.46,u.x+.3*gas.x));
    float back=exp(-abs(spine)*5.2);
    vec3 c=neb*(.055+.94*back)*exp(clouds*.97-.88)*scatter;
    c+=vec3(.302,.27,.633)*exp(-abs(spine+.236)*8.)*sat(.30+veil.x+gas.y+.13*grainy);
    c+=vec3(.40,.59,.94)*blue*sat(.25+.63*gas.x-.64*veil.x+.12*grainy);
    c+=vec3(1.09,.552,.193)*gold*sat(.33+gas.x-.38*veil.y);
    vec3 hue=mix(neb,vec3(1.2,.76,.341),sat(gold*1.58));
    hue=mix(hue,vec3(.69,.812,1.),sat(blue));
    float cliff=smoothstep(-.012,.014,wall);
    float rim=exp(-abs(wall+.008)*33.);
    float edge=exp(-abs(wall+.001)*133.);
    c*=1.-cliff*.84;
    c+=hue*(rim*.41+edge*.72)*sat(.67+.61*veil.x+.5*gas.y+.19*grainy);
    c+=hue*cliff*exp(-abs(wall)*8.)*sat(.37-veil.x+.46*veil.y+.3*grainy)*.53;
    // The broken lane is in front of both the glow and the background stars.
    float darkLane=spine+.09+.16*veil.x-.18*veil.y+.01*grainy;
    float extinction=exp(-abs(darkLane)*24.)*sat(.87+gas.y-veil.x+.29*grainy)*.99;
    c*=1.-extinction;
    vec3 stars=deepStars(p);
    c+=stars*(1.-.58*cliff)*(1.-.81*extinction);
    vec2 hot=p-key*aspect-drift*.46;
    vec2 cold=p-companion*aspect-drift*.16;
    c+=diffraction(hot*.63,vec3(1.,.75,.457),1.5+.11*sin(.72*t));
    c+=diffraction(hot-vec2(31.,-12.),vec3(1.,.796,.64),.76);
    c+=diffraction(cold*.78,vec3(.58,.74,1.),1.38-.12*sin(.93*t));
    return c;
}
