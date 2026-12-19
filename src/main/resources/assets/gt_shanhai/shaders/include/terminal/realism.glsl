// Analytic sphere, ring plane and optically thin layers, in screen-height units.
// All time inputs are periodic so the observation pass can wrap after two minutes.
vec3 obsHash(vec2 p) {
    vec3 v = fract(p.xyx * vec3(.1031,.1030,.0973));
    v += dot(v,v.yzx + 33.33);
    return fract((v.xxy+v.yzz)*v.zyx);
}

float obsNoise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.-2.*f);
    vec4 h = fract((dot(i,vec2(71.,163.)) + vec4(0.,71.,163.,234.))*.1013);
    h *= h + 31.7;
    h = fract(h * (h+h));
    return mix(mix(h.x,h.y,f.x),mix(h.z,h.w,f.x),f.y);
}

float obsCloud(vec2 p) {
    mat2 r = mat2(1.65,1.29,-1.29,1.65);
    float n = .54*obsNoise(p);
    p = r*p + 9.8;
    n += .26*obsNoise(p);
    p = r*p - 2.4;
    return n + .135*obsNoise(p) + .065*obsNoise(r*p);
}

vec3 obsStars(vec2 p, float density, float scale, float angle) {
    vec2 v = p*density;
    vec3 h = obsHash(floor(v));
    vec2 d = (fract(v) - (.12+.76*h.xy)) * scale/density;
    float glow = smoothstep(.38,1.,h.z);
    float a = .77+.23*cos(angle*7. + 180.*h.y);
    float m = dot(d,d);
    float power = exp(-m/(.38+glow*1.38)) + .15*exp(-m*.066);
    if (h.z>.994) {
        vec2 axis = abs(d);
        power += .46*exp(-min(axis.x,axis.y)*2.3 - length(axis)*.22);
    }
    return mix(vec3(.48,.69,1.),vec3(1.,.8,.58),h.x)*power*glow*a;
}

// Resolve just the visible half of a magnetic arch above the limb. Two strands
// share their footpoints, with a knot of hotter plasma travelling along them.
vec3 obsProminence(vec2 axis, vec2 pole, float h, float span, float a, float aa, float grain) {
    float side = dot(axis,vec2(-pole.y,pole.x));
    if (dot(axis,pole)<0. || abs(side)>span+.15) return vec3(0.);
    float breath = .5+.5*sin(7.*a);
    float rise = span*(1.03+.64*breath);
    float y = h/rise;
    float x = (side+.058*h*sin(5.*a)+.014*grain)/span;
    float u = x*3.6-11.*a;
    float warp = (.012*sin(3.*u+4.*y)+.012*grain)*y;
    float arc = (length(vec2(x,y))-1.)*span+warp;
    float d = min(abs(arc),abs(arc+.074*y+.008*sin(2.*u)));
    float width = .012+aa;
    float filament = (1.-smoothstep(.0,width,d))*min(1.,.022/width);
    float knot = .5+.5*cos(u);
    float halo = exp(-d*32.);
    vec3 glow = vec3(.63,.074,.017)*halo+vec3(.88,.42,.13)*filament;
    float apron = (1.-smoothstep(span+.08,span+.15,abs(side)))*smoothstep(.0,.048,h);
    return glow*(.50+.44*knot*knot+.23*breath)*apron;
}

vec3 obsCorona(vec3 space, vec2 p, float a, float aa) {
    float r = length(p);
    float height = max(r-1.,0.);
    vec2 axis = p/max(r,.001);
    vec2 turn = vec2(cos(a),sin(a));
    float field = obsCloud(axis*6. + 2.8*turn - height*1.3);
    float stream = obsCloud(axis*43. + field*3. + turn*4. - height*2.5);
    float flare = (.36+field*field*2.) * (.44+stream*stream*2.4);
    space += vec3(1.,.32,.085) * (.14*exp(-1.31*height) + flare*.74*exp(-height*(8.-5.*field)));
    space += vec3(1.,.85,.49) * .76*exp(-height*45.);
    if (height>0. && height<.62) {
        float grain = stream-.5;
        vec3 loops = obsProminence(axis,vec2(.80,.60),height,.296,a,aa,grain);
        loops += obsProminence(axis,vec2(-.60,.80),height,.223,a+1.39,aa,grain);
        loops += .72*obsProminence(axis,vec2(.28,-.96),height,.165,a+2.67,aa,grain);
        space += loops*(1.-smoothstep(.53,.62,height));
    }
    if (r<1.+aa) {
        float z = sqrt(max(0.,1.-r*r));
        vec2 surface = p/(1.+z)*1.75;
        float convection = obsCloud(surface*4.+turn*1.6);
        float turbulence = obsCloud(surface*18. + convection*3. + turn*3.);
        float cells = obsCloud(surface*62. + turbulence*4. + turn*2.);
        float u = clamp(.58*convection + .42*turbulence + .55*cells - .21,0.,1.);
        vec3 fire = mix(vec3(.95,.19,.025),vec3(1.19,.88,.37),smoothstep(.03,.8,u));
        fire += vec3(.23,.24,.35)*smoothstep(.59,.89,u);
        fire *= .68 + .41*pow(z,.46);
        fire += vec3(.32,.31,.22)*exp(-z*8.);
        space = mix(fire,space,smoothstep(1.-aa,1.+aa,r));
    }
    return space;
}

float obsRings(float r) {
    float belt = smoothstep(1.16,1.36,r)*(1.-smoothstep(1.97,2.07,r));
    float gap = smoothstep(.011,.032,abs(r-1.77))*smoothstep(.002,.011,abs(r-1.87));
    float dust = .24 + .42*obsNoise(vec2(r*34.,4.)) + .32*obsNoise(vec2(r*169.,3.));
    return belt*gap*dust;
}

// The inclined orbit stays outside the ring system even at conjunction.
// Positive z is towards the observer, so it also determines transit order.
vec3 obsMoon(vec3 space, vec2 delta, vec3 orbit, vec3 light, float aa) {
    const float radius = .096;
    float r = length(delta);
    if (r>=radius+aa) return space;
    vec2 xy = delta/radius;
    vec3 n = vec3(xy,sqrt(max(0.,1.-dot(xy,xy))));
    float shadow = length(orbit+light*max(0.,-dot(orbit,light)));
    float sun = smoothstep(.89,1.11,shadow)*sqrt(max(0.,dot(light,n)));
    float relief = .73+.29*obsNoise(n.xy*5.7+n.z*2.);
    vec3 rock = vec3(.075,.11,.18)+vec3(.92,.93,1.)*relief*sun;
    rock += vec3(.07,.14,.25)*max(0.,-dot(n,normalize(orbit)));
    return mix(rock,space,smoothstep(radius-aa,radius+aa,r));
}

// Rotate a point on the sphere instead of wrapping a longitude texture.
// The shear follows latitude and the patch crosses the limb with the clouds.
vec3 obsWeather(vec3 n, vec3 pole, float a) {
    float latitude = dot(n,pole);
    vec2 equator = vec2(n.x,n.z*pole.y-n.y*pole.z);
    float spin = 3.*a-.65;
    vec2 flow = mat2(cos(spin),sin(spin),-sin(spin),cos(spin))*equator;
    vec2 local = vec2(flow.x/.225,(latitude-.32)/.113);
    float d = length(local);
    float vortex = smoothstep(.04,.27,flow.y)*(1.-smoothstep(.74,1.52,d));
    float shear = .19*sin(13.*latitude+2.*a)+.068*sin(36.*latitude-4.*a);
    float turbulence = obsCloud(vec2(flow.x*4.7+shear,latitude*12.+flow.y*1.3));
    float y = latitude+turbulence*.049+vortex*local.x*.049;
    float gas = obsNoise(vec2(y*39.,turbulence*2.));
    float bands = .46+.24*sin(22.*y+turbulence)+.28*gas+.14*sin(123.*y);
    vec3 planet = mix(vec3(.085,.13,.36),vec3(.49,.75,.94),bands);
    planet = mix(planet,vec3(.83,.72,.76),smoothstep(.63,.88,gas)*.55);
    if (vortex>0.) {
        float curl = 4.7*d+9.*a;
        vec2 wind = mat2(cos(curl),sin(curl),-sin(curl),cos(curl))*local;
        float cloud = obsNoise(wind*vec2(1.4,3.8)+2.6);
        float eye = smoothstep(.19,.55,d+.23*(cloud-.5));
        vec3 storm = mix(vec3(.12,.21,.52),vec3(.68,.89,1.),eye);
        planet = mix(planet,storm+vec3(.26,.18,.12)*(cloud-.5),.88*vortex);
    }
    return planet;
}

vec3 obsGiant(vec3 space, vec2 p, float a, float aa) {
    vec2 q = mat2(.903,-.43,.43,.903)*p;
    float r = length(q);
    float t = .27+.038*sin(a);
    vec3 light = normalize(vec3(-.93,.6,.27));
    vec2 node = vec2(.9486833,-.3162278);
    float phase = 2.*a+.72;
    vec3 across = normalize(vec3(node.y*t,-node.x*t,1.));
    vec3 moon = 2.22*(cos(phase)*vec3(node,0.)+sin(phase)*across);
    if (moon.z<0.) space = obsMoon(space,q-moon.xy,moon,light,aa);
    vec3 ring = vec3(q,-q.y/t);
    float rr = length(ring);
    vec3 closest = ring + light*max(0.,-dot(light,ring));
    float lit = smoothstep(.91,1.09,length(closest));
    vec3 ice = mix(vec3(.091,.113,.21),vec3(.74,.84,1.),lit);
    ice *= .7+.55*obsNoise(vec2(rr*63.,2.));
    float density = obsRings(rr);
    if (q.y >= 0.) space = mix(space,ice,density);
    float rim = exp(-abs(r-1.)*18.);
    space += vec3(.29,.56,1.)*rim*max(0.,dot(q,light.xy));
    if (r<1.+aa) {
        vec3 n = vec3(q,sqrt(max(0.,1.-r*r)));
        float mu = dot(n,light);
        vec3 planet = obsWeather(n,normalize(vec3(0.,1.,t)),a);
        float ray = -(q.y+t*n.z)/(light.y+t*light.z);
        if (ray>0.) planet *= 1.-.86*obsRings(length(n+light*ray));
        vec3 toMoon = moon-n;
        float depth = dot(toMoon,light);
        if (depth>0.) {
            float umbra = length(toMoon-light*depth);
            planet *= .18+.82*smoothstep(.072-aa,.12+aa,umbra);
        }
        planet *= .075 + 1.12*sqrt(max(mu,0.));
        planet += vec3(.35,.67,1.)*pow(1.-n.z,3.)*(.13+.87*smoothstep(-.4,.5,mu));
        space = mix(planet,space,smoothstep(1.-aa,1.+aa,r));
    }
    if (q.y < 0.) space = mix(space,ice,density);
    if (moon.z>=0.) space = obsMoon(space,q-moon.xy,moon,light,aa);
    return space;
}

vec3 observatory(vec2 uv, vec2 resolution, float seconds, vec2 focus, int scene) {
    float a = seconds*.05235987756;
    vec2 p = (uv-focus)*vec2(resolution.x/resolution.y,1.);
    vec2 drift = vec2(cos(a),sin(a));
    vec2 gas = mat2(.89,-.46,.46,.89)*p;
    float billow = obsCloud(gas*vec2(2.9,5.1)+drift*.18);
    float veil = obsCloud(gas*vec2(7.,12.)+billow*1.6 - drift*.22);
    float band = exp(-abs(gas.y-.16+billow*.25)*4.2);
    vec3 rgb = vec3(.012,.021,.058)+vec3(.046,.08,.16)*billow;
    vec3 mist = scene==0 ? vec3(.58,.23,.17) : vec3(.24,.18,.48);
    rgb += band*veil*veil*(mist*billow + vec3(.09,.18,.32));
    rgb += obsStars(p,61.,resolution.y,a)*.56 + obsStars(p,18.,resolution.y,-a);
    float radius = scene==0 ? .081 : .086;
    float aa = 1.1/(resolution.y*radius);
    if (scene==0) {
        if (length(p) < .48) rgb = obsCorona(rgb,p/radius,a,aa);
    } else {
        rgb += vec3(.065,.13,.23)*exp(-6.*length(p+vec2(.082,-.08)));
        if (length(p) < .205) rgb = obsGiant(rgb,p/radius,a,aa);
    }
    rgb += (fract(52.982*fract(dot(uv*resolution,vec2(.06711,.00584))))-.5)/220.;
    return clamp(rgb,0.,1.);
}
