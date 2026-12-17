// The polar night. Combed ribbons of light pass behind a small satellite.
// p.y increases from the upper edge of the plate to the bottom.
const vec3 auroraMint=vec3(.532,.757,.612);
const vec3 auroraIce=vec3(.724,.823,.707);
const vec3 auroraLilac=vec3(.495,.441,.716);
const vec3 auroraDeep=vec3(.053,.073,.165);

vec3 auroraCurtain(vec3 c,vec2 p,float layer) {
    // Stretch the plates to the page, but keep the spacing of the engraved strokes.
    float high=1.-layer;
    float drift=sin(t*.14+layer*2.1);
    float x=p.x+.13*(p.y-400.)*(p.x/w-.42)+8.*sin(.011*p.y+.16*t+layer);
    float u=.5+(x-.5*w)/max(w,890.);
    float a=TAU*u+.13*drift;
    float fold=sin(a*2.35-.24*t+1.6*layer);
    float dogleg=sin(a*3.4+1.3+layer+.11*t);
    float portrait=1.-smoothstep(570.,1320.,w);
    float skirt=380.+(117.-38.*portrait)*cos(a-.18)+42.*fold+40.*dogleg;
    skirt+=high*(89.*cos(1.28*a-1.86)-115.)+layer*43.;
    float delta=skirt-p.y;
    if(delta < -105.) return c;

    // Adjacent rays light up in groups, with broken tips along a darker hem.
    vec2 scroll=vec2(x+t*(7.+4.*layer),layer*7.8+t*.083);
    float pleat=wash(scroll*vec2(.019,1.));
    float filament=wash(scroll*vec2(.174,1.));
    float shaft=wash(scroll*vec2(.063,1.));
    float scatter=wash(p*vec2(.073,.035));
    float v=delta+12.*pleat+3.*filament+1.45*scatter+1.4*grain;
    float lengthRay=226.+87.*dogleg+32.*drift+126.*pleat+78.*shaft+48.*filament;
    float z=max(v,0.)/max(69.,lengthRay);
    float mask=sat(.72+.2*fold+.16*dogleg+pleat*.40);
    float base=hatch(v-1.7*scatter,6.7,.61);
    float cuts=hatch(x+3.*shaft+3.*pleat+.65*grain,4.4,.62);
    float widen=sat(.32+.72*shaft+.58*filament+.21*grain);
    float haze=exp(-abs(v)*.011)*mask;
    vec3 pigment=mix(auroraLilac,auroraMint,layer);
    vec3 frost=mix(vec3(.732,.64,.784),auroraIce,layer);
    c=mix(c,pigment,.134*haze);
    float bloom=(1.-smoothstep(.04,1.15,z))*smoothstep(-39.,8.,v);
    float body=mix(fill(-v),smoothstep(-13.,18.,v),.32)*mask;
    float brush=sat(.57+.38*shaft+.31*filament+.27*pleat+.12*scatter);
    float block=fill(v-lengthRay*(.57+.22*shaft));
    float rays=body*(.64*bloom+.28*block+.12*(1.-smoothstep(.08,.36,z)));
    vec3 top=mix(auroraLilac,vec3(.20,.289,.511),layer);
    vec3 paint=mix(pigment,top,smoothstep(.08,.8,z));
    c=mix(c,paint,sat((body*.22*bloom+rays*(brush+.29*cuts))*1.11));
    c=mix(c,frost,.60*cuts*body*fill(z*180.-154.)*widen*(1.-smoothstep(.12,1.,z)));
    c=mix(c,frost,.25*body*base*fill(v-27.)*sat(1.2*pleat+.68));
    c=mix(c,auroraDeep,.41*nib(v+4.3,.83)*mask);
    c=mix(c,frost,nib(v-1.3,1.4)*mask*(.67+.27*shaft));
    c=mix(c,pigment,nib(v+10.,.57)*sat(.38+2.*pleat)*mask);
    return c;
}

vec3 auroraSatellite(vec3 c,vec2 p,float radius) {
    float r=length(p);
    if(r>radius+24.)return c;
    float edge=r-radius;
    float dry=wash(p*.13)+grain*.69;
    vec2 a=rot(-.53)*p/radius;
    float z=sqrt(max(0.,1.-dot(a,a)));
    float phase=(a.x+.46*z)*radius+dry;
    float fault=rough(vec2(a.y*3.2+.44*z,a.x*2.2)+vec2(.06*t,6.7));
    float scratch=hatch((a.y+.16*z)*radius+3.2*fault+dry,4.3,.76);
    vec3 basalt=mix(auroraDeep,vec3(.36,.343,.55),.44+.42*fault+.39*scratch);
    vec3 light=mix(vec3(.889,.516,.328),PAPER,sat(.6+.73*fault-.33*scratch));
    vec3 disk=mix(basalt,light,fill(-phase));
    disk=mix(disk,GOLD,nib(phase+4.,.6));
    c=mix(c,INK,fill(edge-2.));
    c=mix(c,disk,fill(edge+dry));
    c=mix(c,PAPER,nib(edge+dry,.92));
    c=mix(c,GOLD,nib(edge-5.+dry,.51));
    // Sparse copper incisions on the bright rim.
    if(edge<6.)return c;
    float angle=atan(p.y,p.x)/TAU;
    float marks=hatch(angle*TAU*r,TAU*r/40.,.55);
    return mix(c,GOLD,marks*fill(8.-edge)*fill(edge-12.-8.*pow(abs(cos(angle*TAU*4.)),12.))*.76);
}

// Piecewise linear ice shelves, with a separate ink cut down each shaded face.
float auroraRidge(float x,float seed) {
    float i=floor(x);
    return mix(hash(vec2(i,seed)),hash(vec2(i+1.,seed)),fract(x))-.5;
}
vec3 auroraMountains(vec3 c,vec2 p,float plate) {
    float x=p.x*(.85+.28*plate)+plate*530.;
    float u=p.x/w;
    float relief=abs(u-.462)*2.;
    float dist=abs(u-.169);
    float shoulder=max(0.,1.-dist*8.);
    float high=836.+plate*94.-134.*relief-117.*shoulder;
    float slope=auroraRidge(x/128.,3.7)*142.+auroraRidge(x/53.,12.4)*67.;
    float rock=auroraRidge(x/19.,.53)*24.+auroraRidge(x/6.,1.8)*8.;
    float depth=p.y-high-slope-rock-grain*1.7;
    if(depth < -6.) return c;

    float vein=p.x+.49*p.y+15.*wash(p*.009);
    float h=wash(vec2(vein*.07,p.y*.009));
    float light=auroraRidge(x/53.,12.4)-auroraRidge((x+9.)/53.,12.4)
        +1.6*(auroraRidge(x/128.,3.7)-auroraRidge((x+10.)/128.,3.7));
    float ridge=depth-24.-48.*h-161.*light;
    float hat=hatch(vein+2.6*h+grain,5.7,.79);
    float back=hatch(x-.69*p.y+1.8*h,6.6,.61);
    float frost=fill(ridge)*sat(.41+light*5.+.49*h);
    vec3 shade=mix(vec3(.202,.244,.404),vec3(.045,.065,.137),plate*.49);
    vec3 ice=mix(vec3(.448,.506,.653),vec3(.272,.382,.455),plate*.50);
    vec3 face=mix(shade,ice,.69*frost);
    face=mix(face,auroraIce,hat*frost*.67);
    face=mix(face,auroraDeep,back*.63*sat(.54+h-light*3.));
    face=mix(face,auroraDeep,.41*fill(depth-104.)*sat(.05-4.*light-.39*h));
    face=mix(face,auroraIce,nib(depth-1.,.76)*.52);
    face=mix(face,shade,.77*smoothstep(15.,165.,depth));
    float haze=(1.-plate*.5)*smoothstep(31.,174.,depth);
    face=mix(face,vec3(.485,.447,.595),.49*haze);
    return mix(c,face,fill(-depth));
}

vec3 aurora(vec2 p) {
    vec2 uv=p/vec2(w,1000.);
    float snow=rough(p*.0033+vec2(-.02*t,3.2));
    vec3 sky=mix(vec3(.051,.064,.149),vec3(.145,.145,.318),sat(uv.y*1.48+snow*.23));
    float dawn=smoothstep(.51,.88,uv.y+.056*snow);
    sky=mix(sky,vec3(.588,.391,.462),.72*dawn);
    vec3 c=auroraCurtain(sky,p,0.);
    c=auroraCurtain(c,p,1.);
    float well=1.-smoothstep(.10,.36,length((uv-vec2(.46,.46))*vec2(1.34,.89)));
    c=mix(c,auroraDeep,well*(.18+.62*framing));
    c+=(.67*sparks(p,22.,.56,5.)+.71*sparks(p,44.,.92,3.))*(1.-.62*well*framing);
    vec2 drift=vec2(5.1*sin(.12*t),6.2*cos(.1*t));
    vec2 u=p-drift;
    vec2 cell=u/143., id=floor(cell);
    float seed=hash(id+1.74);
    vec2 loc=(fract(cell)-.2-.6*vec2(hash(id+22.),hash(id-7.)))*143.;
    if(seed>.33)c=star(c,loc,3.+seed*9.,seed*26.);
    c=star(c,u-vec2(.217*w,264.),20.,15.);
    c=star(c,u-vec2(.281*w,528.),12.,7.);
    c=star(c,u-vec2(.091*w,587.),17.,4.);
    c=star(c,u-vec2(.647*w,602.),18.,1.);
    c=star(c,u-vec2(.831*w,169.),22.,12.);
    c=falling(c,p-vec2(.252*w,376.),164.,.45);
    c=falling(c,p-vec2(.694*w,229.),174.,.78);
    float radius=mix(29.,45.,smoothstep(600.,1300.,w));
    c=auroraSatellite(c,p-vec2(.703*w,489.)+drift,radius);
    if(p.y<493.)return c;
    c=auroraMountains(c,p,0.);
    c=auroraMountains(c,p,1.);
    return auroraMountains(c,p,2.);
}
