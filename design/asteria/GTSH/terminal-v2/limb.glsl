// Orbital sunrise. The surface is sampled in a rotating spherical chart.
// Only the planet pixels evaluate the weather and coastal lights.
float limbWeather(vec2 p) {
    const mat2 turn=mat2(1.57,1.37,-1.37,1.57);
    return wash(p)+.58*wash(turn*p+27.)+.34*wash(turn*turn*p-63.);
}

vec3 limbSurface(vec3 n, float depth, float longitude, float radius, float hot) {
    vec2 surface=vec2(longitude,asin(clamp(n.z,0.,1.)))*radius;
    float rotation=105.*sin(t*.016);
    surface.x-=rotation;
    vec2 coast=surface*.0037;
    float region=rough(coast+vec2(4.,7.));
    float shore=region+.28*rough(coast*5.+8.);
    float dry=smoothstep(-.02,.035,shore);
    float incidence=dot(n,vec3(-.152,-.558,-.815));
    float sun=smoothstep(-.32,.41,incidence);
    float dusk=exp(-abs(incidence)*7.8);
    vec3 ocean=mix(vec3(.012,.023,.052),vec3(.035,.148,.313),sun);
    vec3 land=mix(vec3(.013,.022,.043),vec3(.112,.209,.228),sun);
    land+=sun*region*vec3(.149,.079,.028);
    vec3 planet=mix(ocean,land,dry);

    // Nearby storm eye and wrapped bands of cirrus. The long fronts drift
    // more slowly than the high, finely broken cloud cover.
    vec2 uv=surface+vec2(0.,7.*sin(.08*t));
    vec2 v=uv-vec2(.163*radius,.55*radius);
    float vortex=exp(-dot(v,v)*.000018);
    vec2 gust=vec2(wash(uv*.014),wash(uv*.018+6.));
    vec2 field=rot(-2.35*vortex-.28)*(v+11.*gust);
    field+=75.*vec2(limbWeather(field*.004),limbWeather(field*.005+56.));
    vec2 front=field*vec2(.008,.018);
    float banks=limbWeather(front);
    vec2 q=field*.041+.51*gust;
    q+=1.1*vec2(wash(q*.31),wash(q*.3+20.));
    float fine=limbWeather(q);
    float tops=limbWeather(q*3.8+7.+.86*gust);
    float mass=banks+.77*fine+.45*tops+.16*vortex;
    float density=smoothstep(-.16,.49,mass);
    float strands=abs(limbWeather(field*vec2(.009,.046)+vec2(t*.019,6.)));
    float cloud=sat(.93*density+.38*smoothstep(.2,.62,strands+.4*banks));
    float light=sat(.62+.41*mass+.30*tops);
    vec3 vapor=mix(vec3(.063,.101,.177),vec3(.745,.816,.91),sun);
    vapor=mix(vapor,vec3(.81,.515,.37),.24*dusk);
    vapor*=.49+.65*light;
    planet=mix(planet,vapor,cloud);
    planet+=cloud*light*light*vec3(.19,.154,.126)*sun;
    planet+=vec3(.196,.105,.068)*hot*(1.-cloud)*exp(-depth*.009);

    if(incidence<.025 && shore>-.09) {
        vec2 city=surface*vec2(.56,.36);
        float coastGlow=exp(-abs(shore)*7.);
        float network=rough(surface*.023+13.);
        float urban=smoothstep(.105,.48,network+.17*coastGlow);
        float lights=smoothstep(.14,.44,wash(city)+.18*wash(city*1.83));
        float activity=urban*(1.-sun)*(1.-.93*cloud)*smoothstep(-.09,.03,shore);
        planet+=activity*(lights+.066)*vec3(.944,.58,.248);
    }

    // Aerosol attenuation along the foreshortened surface.
    float air=.72*exp(-depth*.011)+.24*exp(-depth*.0038);
    vec3 scatter=mix(vec3(.079,.253,.555),vec3(.63,.433,.411),hot);
    return mix(planet,scatter,air);
}

vec3 limb(vec2 p) {
    float portrait=1.-smoothstep(690.,1340.,w);
    float radius=max(w*1.06,1040.);
    float top=439.+92.*portrait+6.*sin(.071*t);
    vec2 center=vec2(-.045*w,top+radius);
    vec2 d=(p-center)/radius;
    float r=length(d), altitude=(r-1.)*radius;
    float angle=atan(d.x,-d.y);
    float sunrise=asin((.244*w+13.*sin(.042*t))/radius);
    float arc=(angle-sunrise)*radius;
    float elevation=-3.+6.*sin(.103*t);
    float solar=length(vec2(arc,altitude-elevation));
    float hot=exp(-abs(arc)*.0044);
    float day=.32+.68*exp(-abs(arc)*.00184);

    vec3 c=vec3(0.);
    if(altitude> -px) {
        c=deepStars(p);
        float haze=exp(-max(0.,altitude)*.051);
        c+=day*vec3(.056,.17,.443)*haze;
        c+=day*vec3(.036,.077,.151)*exp(-max(0.,altitude)*.013);
        c+=vec3(.99,.705,.392)*smoothstep(-px,px,altitude)*fill(solar-13.);
    }
    if(altitude<px) {
        vec3 n=vec3(d,sqrt(max(0.,1.-dot(d,d))));
        vec3 earth=limbSurface(n,max(-altitude,0.),angle,radius,hot);
        c=mix(c,earth,fill(altitude));
    }
    float scale=max(1.,px*.84);
    float ridge=exp(-abs(altitude-1.)/(3.5*scale));
    float blue=exp(-abs(altitude-3.)/13.);
    float ozone=exp(-abs(altitude+13.)/12.);
    c+=day*blue*mix(vec3(.073,.225,.416),vec3(.442,.242,.111),hot);
    c+=ridge*day*mix(vec3(.291,.46,.59),vec3(1.,.586,.23),hot);
    c+=ozone*hot*vec3(.34,.116,.057);

    // Tangential scattering at sunrise and the broadened solar disc.
    float limbRay=exp(-abs(arc)*.006-abs(altitude)*.081);
    float bloom=1.42*exp(-solar*.044)+.48*exp(-solar*.011);
    float glow=1./(1.+solar*solar*.000037);
    c+=vec3(1.,.498,.193)*limbRay*.61;
    c+=vec3(1.,.632,.31)*bloom;
    c+=vec3(.12,.048,.022)*glow;
    c+=vec3(.66,.469,.286)*exp(-abs(arc)*.005-abs(altitude-3.)*.36);
    c+=vec3(1.,.776,.562)*exp(-solar*.079);
    // A soft shoulder for the white-hot core leaves the blue rim in gamut.
    vec3 high=max(vec3(0.),c-.7);
    return min(vec3(.7),c)+.3*(1.-exp(-high/.3));
}
