#version 300 es
precision highp float;
precision highp int;
precision highp sampler2DShadow;
uniform vec3 uRight, uUp, uEye, uSun;
uniform mat4 uLight;
uniform sampler2DShadow uShadow;
// Linear colors from the same PBR materials that the editable scene uses.
uniform vec4 alloy[16];   // base color, metallic
uniform vec4 lamp[16];    // emissive color, roughness
in vec3 pos;
in vec3 nrm;
in vec2 local;
flat in int coat;
flat in int part;
layout(location=0) out vec4 surface;
layout(location=1) out vec4 lamps;
layout(location=2) out vec4 viewNormal;
// A cached, unlit map of the two guide colours and pulse arrival time.
// The last channel marks only the visible silhouette of the shadow.
layout(location=3) out vec4 guide;

float sat(float a) { return clamp(a,0.,1.); }
float hash(vec2 uv) {
    vec3 p=fract(uv.xyx*vec3(.1637,.1099,.1927));
    p+=dot(p,p.yzx+31.31);
    return fract((p.x+p.y)*p.z);
}
float pow5(float a) { float a2=a*a; return a2*a2*a; }
float slit(float d,float width,float aa) {
    aa=max(.0001,aa);
    return (1.-smoothstep(width-aa*.55,width+aa*.55,abs(d)))*sat(1.8*width/aa);
}
float plate(float d,float aa) {
    return 1.-smoothstep(-aa*.5,aa*.5,d);
}
float visibility(vec3 n) {
    vec4 p=uLight*vec4(pos+n*.074,1.);
    vec3 coord=p.xyz*.5+.5;
    coord.z-=.00013;
    vec2 stepUV=1.0/vec2(textureSize(uShadow,0));
    vec2 a=vec2(.37,.86)*stepUV, b=vec2(-.86,.37)*stepUV;
    return .25*(texture(uShadow,coord+vec3(a,0.))+texture(uShadow,coord-vec3(a,0.))+
                texture(uShadow,coord+vec3(b,0.))+texture(uShadow,coord-vec3(b,0.)));
}

// Engrave the two curved skins, following their own chord and span coordinates.
// Around the open slot the inner face is a real strip of bronze and luminous glass.
void wing(inout vec3 color,inout float metal,inout float rough,inout vec3 light){
    float u=local.x, v=local.y;
    vec2 fw=max(fwidth(local),vec2(.0001));
    if (v>1.001 || u<7.) return;
    float seam=u-5.8*v;
    float score=slit(seam-21.,.17,fw.x+5.8*fw.y) + slit(u+4.*v-48.,.16,fw.x+4.*fw.y);
    float edge=slit(seam-20.56,.08,fw.x+5.8*fw.y) + slit(u+4.*v-48.46,.08,fw.x+4.*fw.y);
    vec3 gilt=alloy[5].rgb;
    if (coat==0 || coat==1) {
        // Large maintenance panels at the wing root, swept with the leading edge.
        float bed=plate(u-18.-(v-.4)*14.,fw.x+fw.y*14.);
        float fillet=slit(u-18.4-(v-.4)*14.,.11,fw.x+fw.y*14.);
        color=mix(color,alloy[2].rgb,bed*.9);
        color=mix(color,gilt,fillet);
        // Long stepped inlay with a nested diamond and a single fine pin of light.
        vec2 q=vec2((u-39.7+.9*(v-.64))*.143,(v-.632)*12.2);
        float d=abs(q.x)+abs(q.y)*.88;
        float aa=max(.001,.143*fw.x+10.8*fw.y);
        float inset=plate(d-1.,aa);
        float pin=plate(abs(q.x-.08)+abs(q.y)*3.6-.64,aa);
        float gold=plate(d-.94,aa);
        color=mix(color,alloy[2].rgb,inset);
        color=mix(color,gilt,gold);
        color=mix(color,alloy[6].rgb,plate(d-.73,aa));
        color=mix(color,gilt,plate(d-.585,aa));
        color=mix(color,alloy[3].rgb,pin);
        light+=vec3(.6,.87,1.)*plate(abs(q.x-.08)+abs(q.y)*9.-.45,aa);
        metal=mix(metal,.74,gold);
        rough=mix(rough,.27,gold);
        color=mix(color,alloy[8].rgb,sat(score));
        color=mix(color,gilt,sat(edge));
        float slots=slit(fract((u+.5*v)*1.41)-.5,.19,fw.x*1.41);
        slots*=plate(abs(v-.511)-.013,fw.y)*plate(abs(u-29.)-3.12,fw.x);
        color=mix(color,alloy[2].rgb,slots);
        float chevrons=slit(fract((u-v*8.)*.97)-.5,.14,(fw.x+8.*fw.y)*.97);
        chevrons*=plate(abs(v-.717)-.018,fw.y)*plate(abs(u-54.5)-2.72,fw.x);
        color=mix(color,gilt,chevrons);
    }
}

// Split plates, tiny fasteners and narrow relieved seams. Fade subpixel cuts at distance.
void etch(inout vec3 color,inout float rough,inout vec3 n){
    vec2 uv=local;
    if (part==1) uv=vec2(local.x+3.3*local.y,local.y*38.);
    vec2 cell=vec2(6.6,3.9);
    if (part==4) cell=vec2(2.26,1.32);
    if (part==6) cell=vec2(6.8,2.3);
    if (part==5) uv.y+=1.6;
    vec2 px=max(fwidth(uv),vec2(.0001));
    vec2 axis=uv/cell;
    axis.x+=floor(axis.y)*.324;
    float seed=hash(floor(axis)+vec2(7.91,15.73));
    vec2 seam=(fract(axis+.5)-.5)*cell;
    // Small differences in the angles of individual facets break up the reflected sky.
    vec3 facet=vec3(seed-.5,fract(seed*33.41)-.5,fract(seed*8.28)-.5);
    float a=1.-smoothstep(.4,1.3,max(px.x,px.y));
    float thickness=part==4?.026:.046;
    float fine=slit(seam.x,thickness,px.x)+slit(seam.y,thickness,px.y);
    float lip=slit(seam.x-.093,.039,px.x)+slit(seam.y-.093,.04,px.y);
    float bolt=slit(length(abs(seam)-.16),.054,max(px.x,px.y));
    float recess=slit(abs(seam.x)-.24,.046,px.x)*plate(abs(seam.y)-.72,px.y);
    float etching=1.+(.112*seed-.056)*a-.59*sat(fine)-.52*bolt+.26*lip;
    if(seed>.66) etching-=recess*.4;
    if (seed>.81 && part!=4) {
        // A machined notch in the shadow of the lip, not a separate glowing decal.
        float vent=slit(fract(uv.x*2.)-.5,.13,px.x*2.) *
                   plate(abs(seam.y-.58)-.18,px.y)*plate(abs(seam.x)-1.22,px.x);
        etching-=vent*.41;
    }
    float grain=hash(floor(uv*vec2(3.,35.)))-.5;
    float scratching=grain*(1.-smoothstep(.014,.13,px.y));
    color*=max(.11,etching+.105*scratching);
    n=normalize(n+(.037*a+.15*lip-.16*sat(fine))*facet);
    rough+=.085*(seed-.5)*a+.17*sat(fine)+.17*scratching;
}

// A directional studio reflection for metal and glass. No light is painted into the albedo.
vec3 reflectionField(vec3 r,float rough) {
    float a=rough*rough;
    float horizon=exp2(-abs(r.y+.09)*12./(.54+4.*a));
    float sky=smoothstep(-.03,.80,r.y);
    vec3 value=mix(vec3(.018,.026,.042),vec3(.30,.41,.61),sky);
    value+=vec3(.48,.69,1.)*(.45+.68*max(0.,-r.z))*horizon;
    float panel=max(0.,dot(r,normalize(vec3(-.55,.46,.68))));
    value+=vec3(1.,.81,.58)*2.4*pow(panel,25./(.51+5.*a));
    float line=abs(dot(r,normalize(vec3(.04,.96,-.27)))-.42);
    value+=vec3(.76,.91,1.)*exp2(-line*line*650./(.44+12.*a))*sat(-r.x+.35);
    value+=vec3(1.,.48,.17)*.48*pow(max(0.,dot(r,normalize(vec3(-.48,-.6,-.69)))),9.);
    float polar=dot(r,normalize(vec3(-.71,.59,.29)));
    float ribbon=exp2(-abs(polar+.045)*29./(1.+a*5.));
    value+=vec3(.7,.86,1.)*ribbon*.71;
    return value;
}
vec3 sunSpec(vec3 n,vec3 dir,vec3 f0,float rough) {
    vec3 h=normalize(dir+uEye);
    float ndv=max(.025,dot(n,uEye)),ndh=sat(dot(n,h)),ndl=sat(dot(n,dir));
    float a=rough*rough, a2=a*a;
    float denom=ndh*ndh*(a2-1.)+1.;
    float d=a2/(3.141593*denom*denom+.0001);
    vec3 f=f0+(1.-f0)*pow5(1.-sat(dot(uEye,h)));
    float k=(rough+1.)*(rough+1.)*.125;
    return min(vec3(4.),.25*ndl*d*f/(mix(ndv,1.,k)*mix(ndl,1.,k)));
}

vec3 waveguide() {
    float x=pos.x;
    vec2 yz=abs(pos.yz);
    float minorAxis=min(yz.x,yz.y);
    float majorAxis=max(yz.x,yz.y);
    float aa=max(fwidth(minorAxis),.0001);
    vec2 fw=max(fwidth(local),vec2(.0001));
    float path=clamp((x+44.18)/250.3,0.,1.);
    float blue=0.,amber=0.;
    if (part==1) {
        // Sweep both actual faces of each curved blade, avoiding the open slot.
        float u=local.x, v=local.y;
        if (u>=7. && u<=66. && v<=1. && (coat==0 || coat==1)) {
            float f=v-.632;
            float pin=slit(f,.011,fw.y);
            float bleed=exp2(-810.*f*f);
            float pair=slit(abs(f)-.047,.0032,fw.y);
            float gate=slit(fract(u*.51)-.5,.31,fw.x*.51);
            blue=(pin+.34*bleed+.70*pair*gate)*smoothstep(7.,17.,u);
            amber=slit(v-.866,.006,fw.y)*.87;
            // Same arrival time at the wing roots as the main fairings.
            path=.104+.385*clamp((66.-u)/55.,0.,1.);
        }
        if (coat==9) blue=1.;
    } else if (part==5) {
        // Interrupted by the real metal collars. North dock has no rail across its door.
        blue=coat==9 ? 1. : (coat==2 || coat==8) ? .32 : 0.;
        if (coat==2 && minorAxis>1.1) blue*=.3;
        amber=coat==5 ? .34 : 0.;
    } else if (part==6) {
        if (coat==9) blue=1.;
        if (x>=126.8) {
            float d=max(.135,.066*majorAxis);
            blue=max(blue,slit(minorAxis,d,aa));
            blue+=.26*exp2(-minorAxis*minorAxis*1.9);
        } else if (coat==2 && majorAxis>6.) {
            blue=.48*slit(minorAxis,1.08,aa);
        }
        amber=coat==5 ? .28 : 0.;
    } else if (part==0 && coat==9) {
        amber=1.;
    }
    return vec3(sat(blue),sat(amber),.035+.855*path);
}

void main() {
    vec3 n=normalize(nrm);
    if (part==2) {
        // The shadow has depth but no albedo, reflection, surface light or glowing rim.
        surface=vec4(0.,0.,0.,1.);
        lamps=vec4(0.);
        guide=vec4(0.,0.,0.,1.);
        viewNormal=vec4(.5+.5*vec3(dot(n,uRight),dot(n,uUp),dot(n,uEye)),1.);
        return;
    }
    float metal=alloy[coat].w,rough=lamp[coat].w;
    vec3 base=alloy[coat].rgb;
    vec3 light=lamp[coat].rgb;
    if (part==1) wing(base,metal,rough,light);
    if (coat<=8) etch(base,rough,n);
    if (part==6 && coat==5 && pos.x>126.4 && pos.x<175.8) {
        float crossAxis=min(abs(pos.y),abs(pos.z));
        float trace=slit(crossAxis,.057,fwidth(crossAxis));
        float gap=slit(fract((pos.x-1.)*.116)-.5,.074,.116*fwidth(pos.x));
        light+=vec3(.84,.204,.024)*trace*(1.-gap);
    }
    rough=clamp(rough,.14,.85);
    float ao=visibility(n);
    vec3 rim=normalize(vec3(.46,.39,-.79));
    vec3 bounce=vec3(.126,.179,.256)+vec3(.063,.083,.117)*n.y;
    bounce+=vec3(.055,.032,.018)*max(-n.y,0.);
    vec3 direct=vec3(1.19,1.064,.911)*max(0.,dot(n,uSun))*ao;
    vec3 back=vec3(.51,.81,1.34)*max(0.,dot(n,rim));
    vec3 fill=normalize(vec3(-.68,-.67,.13));
    bounce+=vec3(.078,.114,.187)*max(0.,dot(n,fill));
    float ndv=sat(dot(n,uEye));
    vec3 f0=mix(vec3(.042),base,metal);
    vec3 f=f0+(max(vec3(1.-rough),f0)-f0)*pow5(1.-ndv);
    vec3 albedo=(1.-f)*(1.-.72*metal)*base*(bounce+direct+back);
    vec3 spec=reflectionField(reflect(-uEye,n),rough)*f*(1.-.36*rough)*(.38+.62*ao);
    spec+=sunSpec(n,uSun,f0,rough)*vec3(1.21,1.12,.94)*ao;
    spec+=sunSpec(n,rim,f0,rough+.07)*vec3(.76,.92,1.25);
    spec+=sunSpec(n,fill,f0,rough+.12)*vec3(.19,.27,.44);
    if (coat==5 || coat==6 || coat==7) spec*=vec3(1.26,.76,.47);
    vec3 color=max(albedo+spec,vec3(0.));
    surface=vec4(sqrt(color/(1.+color)),1.);
    float path=(pos.x+44.5)/251.;
    lamps=vec4(light,.035+.855*path);
    guide=vec4(waveguide(),0.);
    viewNormal=vec4(.5+.5*vec3(dot(n,uRight),dot(n,uUp),dot(n,uEye)),1.);
}
