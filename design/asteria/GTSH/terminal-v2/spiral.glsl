// Three impressions on the paper: iris wash, the engraved spirals, then ivory pinlights.
const vec3 spiralInk = vec3(.056,.047,.133);
const vec3 spiralIris = vec3(.352,.263,.635);
const vec3 spiralLilac = vec3(.676,.544,.878);
const vec3 spiralIvory = vec3(1.,.949,.813);

// Cut a few long points into the bright knots; a second, shorter nib breaks the symmetry.
vec3 spiralLight(vec3 c, vec2 p, float size, float seed) {
    if (max(abs(p.x),abs(p.y))>1.7*size) return c;
    float flicker=.5+.5*sin(seed+t*.96);
    float a=size*(.88+.17*flicker);
    vec2 v=rot(.22*sin(seed)+.04*sin(t*.4))*p;
    vec2 b=abs(rot(.785)*v);
    float lines=nib(min(b.x,b.y),.49)*fill(length(b)-.64*a);
    vec2 f=abs(v)*vec2(1.24,.87);
    float ray=starShape(f,a)+grain*.61;
    c=mix(c,spiralLilac,lines*.89);
    c=mix(c,spiralIvory,fill(ray));
    if (size>21.) {
        c=mix(c,spiralInk,fill(ray+a*.20));
        c=mix(c,spiralIvory,fill(ray+a*.35));
        c=mix(c,spiralLilac,nib(length(v)-a*.52+grain,.49)*.83);
    }
    return c;
}

// A distant companion, nearly edge-on. Leave a sliver of paper between the
// dust lane and its reflected light, like a split nib on a single brush stroke.
vec3 spiralNeedle(vec3 c, vec2 p, float size) {
    vec2 point=rot(.52+.035*sin(.11*t))*p;
    if (abs(point.x)>size*1.62 || abs(point.y)>size*.67) return c;
    float k=point.x/size;
    float broken=wash(vec2(point.x*.046+.085*t,point.y*.68));
    float curve=point.y+size*k*k*k*.16+2.8*broken+grain*1.92;
    float lens=length(vec2(point.x*.93,curve*4.3))/size;
    float drop=1.-smoothstep(.5,1.43,lens);
    float ridges=hatch(curve+broken,4.2,.73);
    c=mix(c,spiralIris,drop*(.61+.45*broken));
    c=mix(c,spiralLilac,drop*ridges*.8);
    c=mix(c,spiralIvory,drop*fill(lens*size-size*(.59+.32*broken))*.81);
    c=mix(c,spiralInk,drop*nib(curve-size*.024,2.2));
    c=mix(c,spiralIvory,drop*nib(curve+size*.024,.65));
    float knot=length(point*vec2(.54,.91));
    c=mix(c,spiralIvory,fill(knot-size*.097+broken));
    return c;
}

vec3 spiral(vec2 p) {
    float portrait=1.-smoothstep(700.,1490.,w);
    vec2 drift=vec2(6.*sin(.11*t),5.*sin(.132*t));
    vec2 center=mix(vec2(w*.478,484.),vec2(w*mix(.228,.354,portrait),344.+54.*portrait),framing)+drift;
    float size=mix(min(.377*w,638.),min(.214*w,352.),framing);
    size*=1.+portrait*.39;
    vec2 q=rot(.31)*(p-center)/size;
    q.y*=1.45;

    float fog=rough(p*vec2(.0023,.0037)+vec2(-.014*t,12.));
    float hazy=1.-smoothstep(.42,1.58,length(q)+fog*.24);
    vec3 c=mix(vec3(.031,.035,.089),vec3(.158,.127,.293),sat(.19+fog*.26+.54*hazy));

    // Wind the press plates together. Working in Cartesian coordinates keeps the
    // marks continuous on both sides of the polar seam, even under rotation.
    if (length(q)<1.53) {
        vec2 disk=rot(-.024*t)*q;
        vec2 ripple=vec2(wash(disk*4.3+9.),wash(disk*5.1-6.));
        disk+=ripple*.037;
        float r=length(disk);
        vec2 arm=rot(4.42*log(.129+r)+.82-.18*sin(.094*t)/(r+.24))*disk;
        float cut=rough(arm*vec2(12.,8.)+13.);
        float grainy=wash(disk*size*.16);
        float rock=rough(disk*13.);
        float quill=grain*.77+grainy*.83;
        float d=(arm.y+.041*cut+.026*rock+.011*grainy)*size*.26;
        float width=size*(.024+.039*r)*max(.4,1.+cut*.72);
        float grad=abs(d)/width;
        float far=1.-smoothstep(.64,1.19,r+.22*cut+.12*rock);
        float mid=1.-smoothstep(.08,.82,r);
        float band=far*sat(1.33-grad*.72);
        float ridge=far*fill(abs(d)-width*(.55+.53*rock)+quill*2.);
        float pool=far*fill(abs(d)-width*(.94+.69*cut)+quill);
        c=mix(c,spiralIris,band);
        c=mix(c,spiralLilac,.25*pool+.2*ridge);
        c=mix(c,spiralIvory,ridge*sat(-.07+1.06*rock+.41*mid));

        // A second, broken arm trails behind the first. The cuts deliberately
        // wander across the edge of the colour block.
        float fork=d-width*(1.53+.44*sin(arm.x*8.)+.48*cut);
        float tail=far*sat(.64+rock*1.5);
        c=mix(c,spiralLilac,fill(abs(fork)-.32*width+quill)*tail*.66);
        float pen=(arm.y+.027*cut+.007*rock)*size*.26+quill;
        float hatchA=hatch(pen,5.8,.63);
        float hatchB=hatch(pen+disk.x*size*.16,8.4,.57);
        c=mix(c,spiralInk,hatchB*pool*sat(.34-rock));
        c=mix(c,spiralIvory,hatchA*band*sat(.29+cut+grainy));
        c=mix(c,spiralLilac,hatchA*tail*sat(2.-abs(fork)/width)*.65);
        float dry=wash(vec2(arm.x*36.,pen*.73))+.58*grainy+grain*.43;
        c=mix(c,spiralIvory,band*smoothstep(.33,.59,dry+mid*.12));
        c=mix(c,spiralInk,ridge*fill(abs(d-.34*width)-width*.091+grain)*sat(.66+cut));
        c=mix(c,spiralIvory,tail*nib(fork+quill,.88));
        c=mix(c,spiralIvory,far*nib(d+width+quill,.79)*sat(.63+rock));

        float core=length(disk*vec2(.97,1.1))+.041*rock;
        c=mix(c,spiralIvory,(1.-smoothstep(.03,.192,core))*.93);
        c=mix(c,spiralIvory,fill((core-.092)*size+quill)*.91);
        c=mix(c,spiralIris,hatchA*smoothstep(.032,.148,core)*(1.-smoothstep(.14,.27,core))*.49);

        float scratch=wash(vec2(r*size*.063,d*.1))+grain;
        float edge=d+.59*width+quill;
        c=mix(c,spiralIvory,nib(edge,1.5)*far*smoothstep(-.26,.24,scratch));
        float angled=hatch((q.x+.65*q.y)*size+quill,5.1,.84);
        c=mix(c,spiralInk,angled*pool*sat(.48-cut)*smoothstep(.14,.31,r));
        vec3 knots=sparks(arm*size,14.,1.29,4.);
        c+=knots*mix(spiralLilac,spiralIvory,band)*far*(.29+.91*band);
    }

    vec2 other=mix(vec2(.841*w,677.),vec2(.693*w,564.),framing)-drift;
    other=mix(other,vec2(.625*w,816.)-drift,portrait);
    c=spiralNeedle(c,p-other,mix(119.,85.,framing)*(1.-.36*portrait));
    c+=sparks(p,27.,.75,2.)*vec3(.87,.77,1.)*.78+sparks(p,58.,1.09,8.)*vec3(.97,.83,.94);
    vec2 cell=(p-drift*.73)/133.;
    vec2 id=floor(cell);
    float seed=hash(id+41.);
    if (seed>.52) {
        vec2 loc=(fract(cell)-.2-.6*vec2(hash(id+17.),hash(id-2.)))*133.;
        c=spiralLight(c,loc,4.+6.*seed,37.*seed);
    }
    c=spiralLight(c,p-center,max(23.,size*.069),2.);
    c=spiralLight(c,p-drift-vec2(.696*w,246.),24.,13.);
    c=spiralLight(c,p+drift-vec2(.193*w,687.),21.,4.);
    c=spiralLight(c,p-drift-vec2(.663*w,705.),17.,7.);
    return c;
}
