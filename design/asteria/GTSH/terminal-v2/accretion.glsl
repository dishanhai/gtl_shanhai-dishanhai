// Stylized lens transfer, not a numerical GR solver. The projected front disc
// occludes the shadow; far-side images pass above and below it.
vec3 discEmission(float r, float angle, float doppler) {
    float heat=1.-smoothstep(1.12,4.84,r);
    float flow=angle-.36*t/pow(max(r,.84),1.33)+2.7*log(max(r,.04));
    vec2 arc=vec2(cos(flow),sin(flow));
    float n=rough(arc*vec2(5.1,6.9)+r*3.7);
    float curl=r+.018*n+.024*sin(flow*4.+r*9.);
    float rings=wash(vec2(curl*49.,arc.x*2.5+arc.y));
    float filaments=wash(vec2(curl*92.,arc.x*9.+n));
    float plasma=.67+.45*n+.48*rings+.27*filaments;
    float inner=smoothstep(1.025,1.21,r+.045*n);
    float light=pow(heat,2.2)*inner*max(.03,plasma)*(1.22+.87*doppler);
    vec3 col=mix(vec3(.676,.178,.078),vec3(1.,.585,.244),heat);
    col=mix(col,vec3(1.,.854,.674),sat(heat*heat*(.43+.54*doppler+.25*rings)));
    return col*light;
}

vec3 accretion(vec2 p) {
    float portrait=1.-smoothstep(675.,1380.,w);
    float poster=1.-framing;
    vec2 center=vec2(w*mix(.484,.224,framing)+portrait*w*.11,482.-157.*framing);
    float radius=mix(min(w*.235,169.),min(73.,w*.081),framing);
    vec2 q=rot(.245+.028*sin(.063*t))*(p-center)/radius;
    float r=length(q);
    vec2 n=q/max(r,.0001);
    float a=atan(q.y,q.x+.000001);
    vec2 bend=(p-center)*(1.-1.1/(r*r+.15));
    vec3 c=deepStars(center+bend);
    float cloud=rough(bend*vec2(.002,.004)+vec2(.016*t,2.));
    c+=vec3(.036,.05,.105)*sat(.35+cloud)*exp(-.125*abs(q.y));
    float rim=abs(r-1.);
    float fade=1.-smoothstep(2.,5.,r);
    float blue=sat(.5-.49*n.x);
    c+=vec3(.371,.137,.067)*exp(-1.84*rim)*(.65+.56*cloud);
    c*=smoothstep(.981,1.014,r);
    if (r<5.) {
        // Relativistic image of the back of the disk. Narrower secondary
        // arc below the umbra, redder and less intense on its receding edge.
        float side=smoothstep(-.065,.065,n.y);
        float height=mix(.477,.172,side)*(.67+.33*abs(n.y));
        float mapped=1.03+(r-1.003)/height;
        float gain=(.38+.83*blue)*(1.-.5*side);
        c+=discEmission(mapped,a,blue)*gain*smoothstep(.978,1.07,r);
        vec3 hot=mix(vec3(1.,.569,.249),vec3(.996,.923,.798),blue);
        float core=exp(-rim*198.)+.37*exp(-rim*34.);
        c+=hot*(core+.075*exp(-rim*5.))*(1.02+blue);
        c*=smoothstep(.956,.997,r);
        // In front of the shadow only matter on the near side is visible.
        float h=q.y+.09+.021*sin(.26*t);
        float inclination=.177+.016*sin(.19*t);
        float radiusOnPlane=length(vec2(q.x,h/inclination));
        float angle=atan(h/inclination,q.x);
        float occ=smoothstep(-.09,.006,h+abs(q.x)*.047);
        float optical=occ*smoothstep(1.05,1.32,radiusOnPlane)*(1.-smoothstep(2.1,4.6,radiusOnPlane));
        vec3 front=discEmission(radiusOnPlane,angle,sat(.5-.37*q.x));
        c=c*(1.-.96*optical)+front*occ*1.71;
        float haze=exp(-abs(h-.17)*3.22)*fade;
        c+=haze*vec3(.24,.066,.029)*(.88-.35*q.x);
    }
    // Mild warm bloom in the lens plane. Compress highlights to a film curve.
    float flare=exp(-abs(q.y+.08)*13.)*exp(-.49*abs(q.x));
    c+=vec3(.53,.171,.098)*flare*(.26+.74*smoothstep(.78,1.21,r));
    c+=diffraction(p-vec2(.709*w,574.-300.*poster),vec3(.594,.703,1.),.82);
    return vec3(1.)-exp(-1.27*c);
}
