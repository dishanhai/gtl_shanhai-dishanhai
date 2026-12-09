#version 150
#moj_import <gt_shanhai:chaos_sky_objects.glsl>
in vec2 SkyNdc;
uniform vec4 SkyCamera;
uniform vec2 SkyOptics;
uniform float SkyDetail;
uniform float SkyPhase;
uniform float SkyLight;
uniform vec4 SkyQuasarPose, SkySupernovaPose, SkyLensPose;
uniform float SkyLensWeight, SkyWeather;
uniform vec4 SkyPhaseOffsets;
out vec4 fragColor;

// ICRS axes. These orient the artistic strata, not an observed luminosity map.
const vec3 GALACTIC_CENTER = vec3(-.05487556,-.87343709,-.48383502);
const vec3 GALACTIC_EAST = vec3(.49410943,-.44482963,.74698224);
const vec3 GALACTIC_NORTH = vec3(-.86766615,-.19807637,.45598378);

float gauss(float x) { return exp2(-x*x); }

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.1030,.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y)*q.z);
}

float noise(vec2 p) {
    vec2 b = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(hash(b),hash(b+vec2(1,0)),f.x),
               mix(hash(b+vec2(0,1)),hash(b+vec2(1,1)),f.x),f.y);
}

vec3 galacticBanks(vec3 ray, vec2 drift, bool detail) {
    float latitude = dot(ray,GALACTIC_NORTH);
    if (abs(latitude) >= .27) return vec3(0.0);
    vec2 span = vec2(dot(ray,GALACTIC_EAST),dot(ray,GALACTIC_CENTER));
    // Angular structures stay on the sky dome; only the two dust reliefs drift.
    vec2 uv = span*vec2(13.0,7.1) + latitude*vec2(11.6,24.3);
    float depth = noise(uv*.38 + vec2(2.7,7.9));
    float folds = noise(uv + drift*1.9);
    float grain = detail ? noise(uv*4.6 + vec2(3.7,2.1) - drift*3.1) : folds;
    float middle = latitude + .062*(depth-.5) + .027*(folds-.5);
    float salt = .30 + .70*folds;
    // Two different sheets: a colder diffuse bank behind a finer, gapped silver crest.
    float skirt = gauss((middle+.009)*9.5);
    float farBank = gauss((middle+.045)*15.0) * salt;
    float nearRidge = gauss((middle-.043 + .020*(grain-.5))*24.0)
                    * smoothstep(.25,.66,.67*folds+.33*grain);
    float cleft = gauss((middle-.004+.012*(grain-.5))*39.0) * (.53+.43*grain);
    float taper = 1.0 - smoothstep(.19,.27,abs(latitude));
    vec3 distant = skirt * vec3(.016,.023,.035) + farBank * vec3(.041,.071,.113);
    vec3 edge = nearRidge * mix(vec3(.052,.082,.116),vec3(.120,.090,.068), smoothstep(.27,.77,depth));
    return (distant + edge) * (1.0-.90*cleft) * taper;
}

// Small tangent-plane pockets, tied to specific star-forming regions, not extra point sources.
vec2 offsetFrom(vec3 ray, vec3 target) {
    vec3 right = normalize(vec3(target.y,-target.x,0.0));
    return vec2(dot(ray,right),dot(ray,cross(right,target)));
}

vec3 ionizedPockets(vec3 ray, vec2 drift, bool detail) {
    const vec3 orion = vec3(.10716174,.98979242,-.09395381);
    const vec3 rosette = vec3(-.13832543,.98663129,.08616706);
    vec3 glow = vec3(0.0);
    if (dot(ray, orion) > .99825) {
        vec2 p = offsetFrom(ray, orion)*40.0;
        p = mat2(.924,-.383,.383,.924)*p;
        float texture = noise(p*3.1 + vec2(8.6,3.4) + drift*1.3);
        // Splayed sheets on either side of a material notch. No flat radial smoke sprite.
        float split = p.y - .22*sin(2.0*p.x) + .24*(texture-.5);
        float fan = gauss(p.x*1.25) * gauss((split-.31*p.x)*2.60);
        float curl = gauss((p.x+.37)*1.67) * gauss((split+.38+.38*p.x)*4.9);
        float notch = gauss((split+.15)*8.5) * smoothstep(-.83,.07,p.x);
        float distanceFade = 1.0-smoothstep(1.35,2.20,length(p));
        glow += (1.0-.72*notch)*distanceFade*(.55+.45*texture)
              * (vec3(.165,.102,.124)*fan + vec3(.080,.134,.172)*curl);
    }
    if (detail && dot(ray, rosette) > .9990) {
        vec2 p = offsetFrom(ray, rosette)*49.0;
        float texture = noise(p*3.6 + vec2(2.9,8.2) - drift);
        float r = length(p*vec2(1.27,.91));
        // One bright wall and a fainter broken lip; keep the cavity open.
        float shoulder = gauss((r-.91-.18*(texture-.5))*4.15);
        float gap = smoothstep(-.71,.77,p.x+.37*p.y);
        glow += vec3(.119,.061,.055)*(.13+.87*gap)*shoulder*(.47+.53*texture)
              * (1.0-smoothstep(1.33,1.87,r));
    }
    return glow;
}

vec2 skyRotate(vec2 p, float a) {
    float c=cos(a), s=sin(a);
    return vec2(p.x*c-p.y*s,p.x*s+p.y*c);
}

vec3 quasar(vec2 p, float phase, bool detail) {
    vec2 q = skyRotate(p,-.61);
    float y = abs(q.y), side = step(0.0,q.y);
    float lengthCap = mix(.91,1.27,side);
    float bend = mix(-.14,.11,side)*y*y + .065*y*sin(6.0*q.y);
    float width = .014+.062*y+.042*y*y;
    float x = abs(q.x-bend);
    float fades = (1.0-smoothstep(.75*lengthCap,lengthCap,y));
    float wave = .5+.5*sin(31.0*y-9.0*phase+3.0*sin(6.0*q.y));
    float scallops = .27+.73*wave*wave;
    float spine = gauss(x/width)*(.43+.57*scallops);
    float sheath = detail ? .24*gauss((x-width*1.10)/(width*.43))*(.39+.61*wave) : 0.0;
    float baseJet = (spine+sheath)*fades*(.36+.64*gauss(1.44*y))*(.58+.42*side);
    float hotSpot = gauss((y-.89*lengthCap)/.080)*gauss(x/(width*1.48))*.16;
    float diskRadius = length(vec2(q.x,q.y*3.7));
    float disk = gauss((diskRadius-.247)/.101)*(.52+.48*smoothstep(-.29,.18,q.x));
    float nucleus = gauss(length(q)/.064);
    return baseJet*mix(vec3(.36,.20,.53),vec3(.42,.71,1.04),side)
         + hotSpot*vec3(.39,.54,.74) + disk*vec3(.14,.27,.42)
         + nucleus*vec3(1.73,2.12,2.29);
}

vec2 holeBend(vec2 p) {
    float r = length(p);
    float volume = smoothstep(.32,.42,r)*(1.0-smoothstep(.72,1.16,r));
    return p*(1.0-.32*volume/(r*r+.45));
}

vec3 accretion(vec2 q, float phase, bool detail) {
    vec2 diskPlane=vec2(q.x,q.y);
    float r=length(diskPlane);
    float annulus=smoothstep(.39,.48,r)*(1.0-smoothstep(.92,1.16,r));
    if (annulus <= 0.0) return vec3(0.0);
    float angle=atan(diskPlane.y,diskPlane.x);
    float flow=.5+.5*sin(angle*3.0+r*33.0-3.0*phase);
    float filaments=detail ? (.56+.44*noise(diskPlane*vec2(12.0,8.0)+vec2(r*6.0,1.4*sin(phase)))) : .86;
    float darkGroove=.67+.33*(.5+.5*sin(r*55.0+angle*2.0+.6*flow));
    float temp=gauss((r-.453)/.221);
    float doppler=mix(.49,1.36,smoothstep(-.79,.72,q.x));
    vec3 metal=mix(vec3(.62,.18,.055),vec3(1.31,.91,.54),temp);
    return metal*annulus*filaments*(.70+.30*flow)*darkGroove*doppler;
}

vec3 ellipticalBlackHole(vec2 p, float phase, bool detail) {
    vec2 q=skyRotate(p,.24);
    float rp=length(q);
    float cover=skyOccultation(q,SKY_HOLE_SHADOW);
    // Finite disk thickness, with the near side crossing the silhouette.
    float face=.197+.058*gauss(q.x*1.9);
    vec3 direct=accretion(vec2(q.x,(q.y+.075)/face),phase,detail);
    direct *= 1.0-cover*smoothstep(-.174,-.061,q.y);
    // Cheap higher image of the receding disk, bent above the shadow, not a painted circle.
    float lifted = .542*max(0.0,1.0-.86*q.x*q.x)-.047;
    vec3 rear=accretion(vec2(q.x,(q.y-lifted)/.178),phase+.69,detail)
             *smoothstep(-.051,.21,q.y)*(.52+.27*gauss(q.x));
    float photon=gauss((rp-SKY_HOLE_SHADOW-.012)/.015)
                *(.10+.29*smoothstep(-.22,.31,q.x))*(.62+.38*smoothstep(-.10,.24,q.y));
    float returningLight=.11*gauss((rp-.435)/.061)*smoothstep(-.20,.43,q.y);
    return direct+rear+(photon+returningLight)*vec3(.81,.54,.29);
}

vec3 magnetar(vec2 p, float phase, bool detail) {
    float spin = 18.0*phase;
    vec2 q=skyRotate(p,.51+.13*sin(spin));
    float r=length(q);
    float cover=skyOccultation(p,SKY_PULSAR_SURFACE);
    // Front hemisphere intersection produces real normal variation instead of a flat disc.
    vec2 xy=q/SKY_PULSAR_SURFACE;
    vec3 n=vec3(xy,sqrt(max(0.0,1.0-dot(xy,xy))));
    vec3 mag=normalize(vec3(.21*sin(spin),.79,.42+.10*cos(spin)));
    float cap=pow(clamp(abs(dot(n,mag)),0.0,1.0),17.0);
    float grain=noise(n.xy*12.0+vec2(n.z*5.3, sin(spin)*.7));
    float fine=detail ? noise(n.xy*29.0+vec2(n.z*8.1,.13*cos(spin))) : grain;
    float eddies=.5+.5*sin(19.0*n.y+7.0*n.z+4.0*grain);
    float light=clamp(dot(n,vec3(-.37,.62,.69)),0.0,1.0);
    vec3 body=mix(vec3(.067,.071,.172),vec3(.53,.52,.87),light)
             * (.61+.39*(.64*grain+.36*fine))*(.71+.29*eddies)
             + cap*vec3(.91,.62,1.26);
    float sinTheta2=q.x*q.x/max(.001,r*r);
    float pulse=.72+.28*gauss((abs(q.y)-.24-.15*sin(spin+.86))/.221);
    float loop=max(gauss((r-.71*sinTheta2)/.025),
                     .56*gauss((r-.93*sinTheta2)/.022));
    float dipole=loop*pulse*smoothstep(.23,.41,r)*(1.0-smoothstep(.79,1.10,r));
    float polar=abs(q.y), cone=.022+.19*max(0.0,polar-.29);
    float bend=.21*q.y*q.y + .018*sin(8.0*q.y+sin(spin));
    float beam=gauss((q.x-bend)/cone)*smoothstep(.20,.36,polar)
             *(1.0-smoothstep(.72,mix(.91,1.18,step(0.0,q.y)),polar));
    float movingRidge=.45+.55*gauss((polar-(.60+.20*sin(spin)))/.18);
    vec3 jet=mix(vec3(.24,.53,1.04),vec3(.89,.39,.89),smoothstep(-.12,.18,q.y));
    float limb=gauss((r-SKY_PULSAR_SURFACE)/.029);
    return body*cover + (1.0-cover)*(dipole*vec3(.26,.24,.53)*(detail ? .65 : .32)
         + jet*beam*movingRidge*.63) + limb*vec3(.15,.19,.36);
}

vec3 expandingRemnant(vec2 p, float phase, bool detail) {
    float t=fract(.34+8.0*phase/6.28318531);
    float onset=smoothstep(0.0,.15,t), disappear=1.0-smoothstep(.81,1.0,t);
    float r=length(p), a=r>.0001 ? atan(p.y,p.x) : 0.0;
    vec2 spoke=p/max(r,.002);
    float lump=noise(spoke*4.5+vec2(11.5,7.4));
    float fiber=detail ? noise(spoke*17.0+vec2(2.8,9.6)) : lump;
    float bend=.101*sin(3.0*a+.2)+.042*sin(7.0*a-1.2)+.073*(lump-.5);
    float front=.41+.46*t+bend;
    float filaments=gauss((r-front-.048*(fiber-.5))/(.023+.020*lump));
    float dustyRind=gauss((r-front-.084-.035*sin(a*5.0))/.036)*(1.0-lump);
    float broken=smoothstep(.19,.64,.72*lump+.28*fiber)*(.42+.58*gauss((r-front+.03)/.21));
    float gashes=.28+.72*smoothstep(-.53,.56,sin(2.0*a+.75)+.49*sin(5.0*a));
    float turbulence=detail ? noise(p*23.0 - spoke*(3.1*t) + vec2(3.6,6.5)) : lump;
    float thrust=gauss((r-front+.115+.095*lump)/.088)*pow(fiber,2.8);
    float finger=thrust*(.13+.87*smoothstep(.32,.69,turbulence+.17*lump));
    float recoil=gauss((r-front-.136-.067*lump)/.032)*pow(lump,5.0);
    vec3 cooled=mix(vec3(.14,.42,.58),vec3(.63,.26,.39),fiber);
    vec3 wire=mix(vec3(.24,.63,.81),vec3(.84,.36,.32),smoothstep(.29,.75,lump));
    float flash=gauss(r/(.071+.093*t))*exp2(-7.3*t);
    return onset*disappear*(1.0-smoothstep(1.071,1.16,r))*(wire*filaments*broken*gashes*1.07
        + cooled*(.38*finger + .28*dustyRind + 1.14*recoil)
        + flash*vec3(.98,.64,.58));
}

// One deflection map and two displaced background galaxies give arcs and their counter-images.
// No glow ring is layered on top of the visible foreground mass.
float lensedSource(vec2 p, vec2 offset, float roll, float aspect) {
    vec2 q=skyRotate(p-offset,roll)*vec2(1.0,aspect);
    float r=length(q);
    float arm=gauss((q.y-.18*q.x-.012*sin(19.0*q.x))/.045)*gauss(q.x/.143);
    float knot=gauss(r/.047);
    return (.46*gauss(r/.127)+.39*arm+.36*knot);
}

float lensMember(vec2 p, vec2 center, float angle, float size) {
    vec2 q=skyRotate(p-center,angle)*vec2(1.0,2.18)/size;
    return .56*gauss(length(q))+.34*gauss(length(q)*2.78);
}

vec3 gravityCluster(vec2 p, bool detail) {
    float r2=dot(p,p);
    vec2 reduced=p-p*(.395/(r2+.052))+vec2(.078*p.x,-.078*p.y);
    float gap = smoothstep(.135,.27,length(p));
    float blue = lensedSource(reduced,vec2(-.145,.116),.36,2.12);
    float gold = detail ? lensedSource(reduced,vec2(.140,-.105),-.83,2.26) : 0.0;
    float foreground = .89*lensMember(p,vec2(.026,-.015),.64,.194)
                     + .47*lensMember(p,vec2(-.220,.204),-.49,.092)
                     + .38*lensMember(p,vec2(.239,.149),.51,.077)
                     + .31*lensMember(p,vec2(-.212,-.176),1.15,.071)
                     + .35*lensMember(p,vec2(.175,-.220),.93,.085);
    return gap*(blue*vec3(.22,.53,.82)+gold*vec3(.73,.41,.23))
         + foreground*vec3(.56,.43,.33);
}


void main() {
    vec3 center = vec3(SkyCamera.xy*SkyCamera.z,SkyCamera.w);
    vec3 east = vec3(-SkyCamera.y,SkyCamera.x,0.0);
    vec3 north = cross(center,east);
    vec2 scale = SkyOptics.x*vec2(SkyOptics.y,1.0);
    vec3 ray = normalize(center-east*SkyNdc.x*scale.x+north*SkyNdc.y*scale.y);
    vec3 backdropRay=ray;
    vec3 energy=vec3(0.0);
    float opaque=0.0;
    bool detail=SkyDetail>.5;
    bool seeded=SkySeeded>.5;
    vec4 weights=skyWeights();
    vec4 phases=vec4(SkyPhase)+(seeded ? SkyPhaseOffsets : vec4(0.0));
    float lensWeight=seeded ? SkyLensWeight : 1.0;
    vec4 quasarPose=seeded ? SkyQuasarPose : SKY_QUASAR;
    vec4 hole=skyHole();
    vec4 pulsar=skyPulsar();
    vec4 supernova=seeded ? SkySupernovaPose : SKY_SUPERNOVA;
    vec4 lens=seeded ? SkyLensPose : SKY_LENS;
    if (weights.x>0.0 && dot(ray,quasarPose.xyz)>.984) {
        energy+=weights.x*quasar(skyPlane(ray,quasarPose),phases.x,detail);
    }
    if (weights.y>0.0 && dot(ray,hole.xyz)>.985) {
        vec2 p=skyPlane(ray,hole);
        vec3 bent=skyDirection(holeBend(p),hole);
        backdropRay=weights.y>=1.0 ? bent : normalize(mix(ray,bent,weights.y));
        opaque=max(opaque,weights.y*skyOccultation(p,SKY_HOLE_SHADOW));
        energy+=weights.y*ellipticalBlackHole(p,phases.y,detail);
    }
    if (weights.z>0.0 && dot(ray,pulsar.xyz)>.989) {
        vec2 p=skyPlane(ray,pulsar);
        opaque=max(opaque,weights.z*skyOccultation(p,SKY_PULSAR_SURFACE));
        energy+=weights.z*magnetar(p,phases.z,detail);
    }
    if (weights.w>0.0 && dot(ray,supernova.xyz)>.989) {
        energy+=weights.w*expandingRemnant(skyPlane(ray,supernova),phases.w,detail);
    }
    if (lensWeight>0.0 && dot(ray,lens.xyz)>.990) {
        energy+=lensWeight*gravityCluster(skyPlane(ray,lens),detail);
    }
    vec3 ink=mix(vec3(.022,.029,.046),vec3(.034,.044,.071),.50+.50*backdropRay.z);
    vec2 drift=vec2(.078*sin(SkyPhase),.058*sin(2.0*SkyPhase));
    float weather=seeded ? SkyWeather : 1.0;
    vec3 strata=weather>0.0 ? galacticBanks(backdropRay,drift,detail)+ionizedPockets(backdropRay,drift,detail) : vec3(0.0);
    vec3 sky=(1.0-.995*opaque)*(ink+SkyLight*weather*strata);
    vec3 lum=1.0-exp(-energy*SkyLight);
    fragColor=vec4(sky+(1.0-sky)*lum,1.0);
}
