#version 150
// Fixed sky behind the scrolling Shanhai chapter. The host supplies viewport aspect,
// periodic phase in radians, detail mode and high contrast, in that order.
uniform vec4 frame;
in vec2 uv;
out vec4 fragColor;

float sq(float x) { return x*x; }
float bell(float x) { return exp2(-x*x); }

// Four lattice samples at once. Unsigned wrap keeps the field stable across GPUs.
vec4 lattice(uvec4 i) {
    i ^= i >> 16u;
    i *= 0x7feb352du;
    i ^= i >> 15u;
    i *= 0x846ca68bu;
    i ^= i >> 16u;
    return vec4(i) * (1.0 / 4294967296.0);
}
uvec4 keys(vec2 cell) {
    ivec2 k = ivec2(floor(cell));
    return uint(k.x) + 65537u*uint(k.y) + uvec4(0u,1u,65537u,65538u);
}
float noiseAt(vec2 p) {
    vec2 f = fract(p);
    f = f*f*(3.-2.*f);
    vec4 a = lattice(keys(p));
    vec2 b = mix(a.xz,a.yw,f.x);
    return mix(b.x,b.y,f.y);
}
float wisps(vec2 p) {
    const mat2 turn = mat2(1.72,1.23,-1.23,1.72);
    float a = .52*noiseAt(p);
    p = turn*p + 7.1;
    a += .27*noiseAt(p);
    p = turn*p - 9.2;
    a += .14*noiseAt(p);
    return a + .07*noiseAt(turn*p);
}

// The star seed never depends on time. At low resolution preserve integrated light
// instead of switching stars on and off as their radius falls below one pixel.
vec3 stars(vec2 p, float frequency, float px, bool nearLayer) {
    vec2 cell = p*frequency;
    vec4 a = lattice(keys(cell)*43u + uvec4(0u,13u,372u,631u));
    vec2 d = abs(fract(cell) - (.17 + .66*a.xy));
    float power = sq(sq(a.z));
    float r = nearLayer ? .010 + .017*power : .013 + .034*power;
    float width = max(.94*px*frequency, r);
    float r2 = dot(d,d);
    float light = exp2(-1.9*r2/sq(width))*sq(r/width)*(.22 + .78*power);
    if (nearLayer) {
        float halo = exp2(-r2*235.);
        float ray = exp2(-min(d.x,d.y)*226. - r2*139.);
        light += smoothstep(.87,.99,a.z)*(.021*halo + .14*ray);
    }
    return mix(vec3(.51,.73,1.),vec3(1.,.80,.67),sq(a.w)) * light * step(.48,a.z);
}

vec3 firmament(vec2 p, float px, float t) {
    vec3 col = vec3(.0012,.0026,.009) + vec3(.0015,.004,.010)*sq(1.-p.y);
    float y = p.y - (.84 + .125*p.x + .036*sin(4.1*p.x));
    float extinction = 1.;
    if (abs(y) < .32) {
        // Keep the dense blue-violet portion on the left. The dark lane also
        // attenuates distant point sources but never the sparse near field.
        vec2 q = vec2(p.x,y);
        vec2 drift = vec2(.052*cos(t),.023*sin(t));
        float core = bell((p.x+.405)*2.65);
        float n = wisps(q*vec2(4.3,8.1) + 17.46 + drift);
        float spine = y + .148*(n-.51);
        float f = wisps(vec2(13.*p.x,26.*spine) + 8.5 + drift);
        vec2 fibers = vec2(83.*p.x,154.*spine) + 2.9*f;
        float dust = .67*noiseAt(fibers) + .33*noiseAt(fibers*vec2(2.2,2.8));
        float filaments = spine + .052*(f-.49) + .017*(dust-.5);
        float density = (.14+.86*core)*bell(spine*7.4)*(1.-smoothstep(.245,.32,abs(y)));
        float lane = bell(filaments*36.)*(.67+1.39*f);
        lane += bell((filaments+.058-.092*n)*81.) * smoothstep(.17,.75,1.-n);
        extinction = exp2(-2.8*lane);
        float cloud = density * sq(max(0.,1.03*n+1.29*f+.46*dust-.54));
        vec3 gas = mix(vec3(.025,.115,.27),vec3(.159,.068,.208),smoothstep(.20,.83,n));
        col += gas * cloud * (.065+.935*extinction);
        col += vec3(.017,.038,.087)*density + vec3(.237,.129,.114)*bell(filaments*17.)*cloud*extinction;
        col += 1.3*stars(p+2.9,165.,px,false)*density*extinction;
    }
    col += .32*stars(p+7.3,83.,px,false)*extinction;
    col += .81*stars(p+3.4,21.,px,true);
    return col;
}

vec3 ringedPlanet(vec3 sky, vec2 p, float px, float phase) {
    // Coordinates in equatorial radii. A tilted circular ring passes in front
    // of the night hemisphere and disappears behind the illuminated pole.
    vec2 q = mat2(.95106,-.30902,.30902,.95106)*p;
    float d = length(q);
    float r = length(vec2(q.x,q.y/.21));
    vec3 haze = vec3(.18,.47,.85);
    const vec3 light = vec3(-.47,.76,-.45);
    float sun = clamp(.53 + dot(q,vec2(-.25,.40)),0.,1.);
    sky += haze*sq(sun)*.098*exp2(-abs(1.-d)*10.);
    if (d < 1.+px) {
        float z = sqrt(max(0.,1.-d*d));
        vec3 normal = vec3(q,z);
        float diff = max(0.,dot(normal,light));
        float lat = q.y*.978 + z*.21;
        vec2 surface = vec2(q.x*.93-.41*z + .042*sin(phase),lat);
        float storm = wisps(surface*vec2(3.4,5.6)+11.37);
        float band = lat + (storm-.5)*.14;
        float clouds = noiseAt(vec2(surface.x*8.,band*71.));
        float ice = smoothstep(.25,.75,.72*storm+.35*clouds);
        vec3 albedo = mix(vec3(.029,.092,.225),vec3(.29,.41,.59),ice);
        albedo *= .60+.40*clouds;
        vec3 body = vec3(.0015,.0035,.012) + (.022+diff*1.03)*albedo;
        body += vec3(.025,.07,.15)*sun*sq(1.-z);
        sky = mix(body,sky,smoothstep(1.-px,1.+px,d));
    }
    float rim = bell((d-1.)/max(.008,px));
    sky += sun*sun*(haze*rim*.48 + vec3(.042,.089,.17)*exp2(-32.*abs(d-1.)));
    if (r > 1.13 && r < 1.97) {
        float w = max(.006,px*2.4);
        float inner = smoothstep(1.15,1.41,r)*(1.-smoothstep(1.48-w,1.48+w,r));
        float outer = smoothstep(1.535-w,1.535+w,r)*(1.-smoothstep(1.58,1.86,r));
        float strand = bell((r-1.88)/w)*min(1.,.011/w);
        float density = (.66*inner+outer)*(.66+.34*noiseAt(vec2(94.*r,3.))) + .24*strand;
        float visible = q.y < 0. ? 1. : smoothstep(1.-px,1.+px,d);
        // Distance from the planet centre to the sun ray from this ring particle.
        vec3 particle = vec3(q,-.978*q.y/.21);
        vec3 closest = particle - light*min(0.,dot(particle,light));
        float sunlight = smoothstep(.86,1.17,dot(closest,closest));
        vec3 dust = mix(vec3(.046,.092,.182),vec3(.26,.26,.31),sunlight);
        sky = mix(sky,dust,density*visible*.54);
    }
    return sky;
}

// Three mountain silhouettes use the same abscissa for the lake reflection.
vec3 ridges(float x) {
    vec3 h = vec3(0.);
    float gain = .53;
    for (int i=0; i<6; ++i) {
        uint j = uint(int(floor(x)));
        uvec4 seeds = uvec4(31u,1366u,5084u,9031u);
        h += gain*mix(lattice(j+seeds).xyz,lattice(j+1u+seeds).xyz,fract(x));
        x = 2.14*x + 6.73;
        gain *= .49;
    }
    return h;
}
vec3 landscape(vec3 sky, vec2 p, float px, float phase, float sunX) {
    const float shore = .092;
    float depth = max(0.,shore-p.y);
    float y = p.y + 2.*depth;
    float x = p.x;
    float ripples = 0.;
    if (depth > 0.) {
        vec2 local = vec2(x*31.,depth*605.);
        ripples = noiseAt(local + vec2(.72*cos(phase*3.),sin(phase*4.)));
        ripples += .46*noiseAt(local*vec2(.38,1.47)+vec2(sin(phase),cos(phase)));
        x += .041*(ripples-.73);
        y += (.008+.35*depth)*(ripples-.73);
    }
    float glow = bell((x-sunX)*3.5);
    float valley = 1.-.64*bell((x-sunX)*4.6);
    vec3 heights = vec3(.127,.104,.078) + ridges(x*6.3+13.41)*valley*vec3(.216,.143,.119);
    float fog = bell((y-.116)*17.);
    float grain = noiseAt(vec2(x*260.,y*184.));
    float slope = noiseAt(vec2((x-y*1.12)*78.,y*15.) + grain*.60);
    float fold = noiseAt(vec2((x+y*.81)*48.,y*11.));
    float facing = slope*.48+fold*.31+grain*.21;
    float snow = smoothstep(.38,.68,facing+(y-heights.x)*8.);
    vec3 ice = vec3(.018,.045,.102)*(.77+.39*fold) + vec3(.081,.111,.156)*snow;
    ice += vec3(.054,.071,.102)*fog + vec3(.074,.051,.069)*glow;
    ice += vec3(.066,.045,.031)*snow*bell((y-heights.x)*143.);
    vec3 rock = vec3(.005,.016,.041)*(.86+.28*slope) + fog*vec3(.015,.027,.051);
    vec3 cliff = vec3(.001,.004,.013)*(.62+.75*fold);
    vec3 mask = smoothstep(heights-px,heights+px,vec3(y));
    vec3 col = mix(ice,sky,mask.x);
    col = mix(rock,col,mask.y);
    col = mix(cliff,col,mask.z);
    if (depth > 0.) {
        float fleck = sq(max(0.,ripples-.79));
        col = mix(vec3(.002,.009,.021),col,.48-.34*smoothstep(0.,.095,depth));
        col *= .53+.64*ripples;
        col += vec3(.44,.35,.38)*fleck*(.1+glow)*exp2(-12.*depth);
    }
    return col;
}
void main() {
    float aspect = frame.x;
    float phase = frame.y;
    float px = max(.00001,abs(dFdy(uv.y)));
    vec2 p = vec2((uv.x-.5)*aspect,uv.y);
    vec3 col = p.y > .126 ? firmament(p,px,phase) : vec3(.002,.006,.018);
    float sunX = .224*aspect;
    float dawn = bell((p.x-sunX)*3.7);
    col += vec3(.023,.065,.15)*bell((p.y-.169)*6.9)*(.63+dawn);
    col += vec3(.245,.094,.058)*bell((p.y-.168)*18.)*dawn;
    float radius = min(.126,aspect*.102);
    vec2 q = (p-vec2(.294*aspect,.833))/radius;
    if (abs(q.x)<2. && abs(q.y)<1.85) col = ringedPlanet(col,q,px/radius,phase);
    if (p.y<.35) col = landscape(col,p,px,phase,sunX);
    float quiet = bell((uv.x-.5)*3.6)*bell((uv.y-.51)*4.2);
    float vignette = 1.-.67*dot(uv-.5,uv-.5);
    col *= vignette*(1.-.43*quiet)*(1.-.59*frame.z)*(1.-.84*frame.w);
    col = sqrt(max(vec3(0.),col)/(vec3(1.)+col));
    float dither = fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711,.00584)))) - .5;
    fragColor = vec4(col+dither/255.,1.);
}
