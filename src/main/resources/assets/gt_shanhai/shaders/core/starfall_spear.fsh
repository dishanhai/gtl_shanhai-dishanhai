#version 150

uniform sampler2D Sampler0;
uniform mat4 ModelViewMat;
uniform float Ambient;
uniform vec4 Pulse;
uniform vec4 StarFlux;
uniform float Transit;

flat in int material;
flat in int motor;
flat in float bank;
in vec3 localPos;
in vec3 panelPos;
in vec3 eyePos;
in vec2 uv;
out vec4 fragColor;

// Recolour the stellar emission and its reflections, never the underlying alloy.
vec3 emission(vec3 light) {
    return light + (light.b - light.r) * StarFlux.rgb;
}

float hash(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float turbulence(vec3 p) {
    vec3 a = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec3 e = vec3(1.0, 0.0, 0.0);
    return mix(mix(mix(hash(a), hash(a + e.xyy), f.x),
                   mix(hash(a + e.yxy), hash(a + e.xxy), f.x), f.y),
               mix(mix(hash(a + e.yyx), hash(a + e.xyx), f.x),
                   mix(hash(a + e.yxx), hash(a + e.xxx), f.x), f.y), f.z);
}

// Sample the sphere in 3D. The material has no polar seam or fixed camera-facing features.
vec3 star(vec3 ray, vec3 normal) {
    // Small eddies are part of the surface, not a layer of screen noise. Suppress
    // them once they would alias, keeping the large bright cells visible at range.
    vec3 p = normalize(localPos);
    float area = max(length(dFdx(p)), length(dFdy(p)));
    float t = Pulse.x * .130899694;
    vec3 drift = vec3(sin(t),cos(t),sin(t*1.4))*.53;
    float flow = turbulence(p*4.8 + drift);
    float roll = turbulence(p*7.3 - drift.zxy);
    vec3 warp = p + vec3(flow-.5,roll-.5,.5-flow)*.139;
    vec3 q = warp*18.0 + drift;
    float cells = turbulence(q);
    float ripples = turbulence(q*2.33 - 2.0*drift);
    float fine = (turbulence(q*5.71 - drift.yzx)-.5) * (1.0-smoothstep(.006,.024,area));
    float grain = (turbulence(q*13.2 + drift)-.5) * (1.0-smoothstep(.002,.009,area));
    float field = .51*cells + .32*ripples + .17*flow + .19*fine + .15*grain;
    float heat = smoothstep(.29,.71,field);
    float arcs = 1.0 - smoothstep(.01,.094,abs(ripples+.47*fine+.16*grain-.58));
    float mu = clamp(abs(dot(normal, ray)),0.0,1.0);
    float rim = 1.0 - smoothstep(.04,.64,mu+.15*(flow-.5)+.12*(field-.5));
    vec3 gas = mix(vec3(.125,.275,.56),vec3(.63,.866,1.0),heat);
    gas += vec3(.27,.19,.115)*arcs*smoothstep(.25,.68,field);
    gas += vec3(.225,.17,.12) * smoothstep(.64,.79,field);
    gas = mix(gas,vec3(.98,1.0,1.0),rim*.92);
    gas = gas + vec3(.047,.059,.069) * Pulse.y + vec3(.082,.065,.045)*rim;
    gas += vec3(.074,.097,.115) * StarFlux.w * (1.0 - .70*heat);
    // Achromatic A/F stars shift more flux into green. Keep their bright cells
    // distinct in the LDR framebuffer, without lowering the original blue star.
    float gain = 1.0 - .31 * max(0.0, dot(StarFlux.rgb, vec3(.2126,.7152,.0722)));
    return emission(gas) * gain;
}

// Use the draft's neutral channel for albedo and turn its red accents into dark titanium.
vec3 hull(int id, vec3 channels) {
    float value = channels.g;
    if (id == 0) return mix(vec3(.043,.071,.115), vec3(.32,.38,.46),
                            clamp((value - .025) * 4.6, 0.0, 1.0));
    if (id == 1) return mix(vec3(.042,.066,.105), vec3(.24,.31,.40), clamp(value * 2.2, 0.0, 1.0));
    float trim = clamp((channels.r - channels.g) * 1.4, 0.0, 1.0);
    vec3 titanium = mix(vec3(.063,.095,.155), vec3(.45,.56,.67), clamp((value - .060) * 2.65, 0.0, 1.0));
    return mix(titanium, vec3(.12,.21,.32), trim);
}

vec3 alloy(int id) {
    if (id == 4) return vec3(.094, .129, .169);
    if (id == 5) return vec3(.247, .320, .400);
    if (id == 6) return vec3(.52, .585, .656);
    if (id == 7) return vec3(.452, .810, 1.0);
    if (id == 8) return vec3(.215, .286, .324);
    if (id == 9) return vec3(.36, .40, .458);
    return vec3(.880, .969, 1.0);
}

// Filter the cut to the projected pixel footprint. Normal slopes fade out sooner
// than the dark centre, so distant armour does not turn into a sparkling grid.
float band(float d, float w, float dx) {
    float aa = max(.0001, dx * .55);
    return (1.0 - smoothstep(w-aa, w+aa, abs(d))) * min(1.0, w/aa);
}

float repeatAt(float x, float size) {
    return (fract(x / size + .5) - .5) * size;
}

struct Finish {
    vec2 slope;
    float cavity;
    float roughness;
    float lip;
    float inlay;
};

void scribe(inout Finish f, float d, float size, vec2 axis, float dx) {
    float cut = band(d, size, dx);
    float lip = band(abs(d)-size*1.7, size*.57, dx);
    f.cavity *= 1.0 - .72*cut;
    f.slope -= axis * sign(d) * .78 * band(abs(d)-size, size*.91, dx)
               * (1.0-smoothstep(size, 4.0*size, dx));
    f.lip += lip * .38;
    f.roughness += .10 * cut - .07 * lip;
}

void rollEdge(inout Finish f, float d, float size, vec2 axis, float dx) {
    float roll = band(d, size, dx);
    f.slope += axis * roll * .85;
    f.lip += .69 * roll;
    f.roughness -= .13 * roll;
}

// Recess with a chamfered frame, individually angled vanes and a dark backing.
// Clamp the grating to its mean coverage before it can alias at a distance.
void vent(inout Finish f, vec2 q, vec2 size, float stepSize, vec2 pixel) {
    vec2 box = abs(q)-size;
    float d = max(max(box.x,box.y), dot(box,vec2(.7071))+.024);
    float aa = max(pixel.x,pixel.y);
    float window = 1.0-smoothstep(-aa,aa,d);
    float slot = repeatAt(q.x-.22*q.y,stepSize)/stepSize;
    float fine = 1.0-smoothstep(.23,.74,(pixel.x+.22*pixel.y)/stepSize);
    float slat = mix(.43,band(slot,.21,.09),fine);
    float frame = band(d-.018,.017,aa);
    f.cavity *= 1.0-window*(.83-.36*slat);
    f.lip += .62*frame + window*slat*.35;
    f.roughness += window*(.15-.26*slat) - .13*frame;
    f.slope += vec2(.65,-.17)*window*slat*fine;
}

void socket(inout Finish f, vec2 offset, vec2 pixel) {
    float r = length(offset);
    float dx = max(pixel.x,pixel.y);
    float seat = band(r-.036,.014,dx);
    f.cavity *= 1.0-.72*seat;
    f.lip += .85*band(r,.024,dx)+.42*band(r-.058,.009,dx);
    f.slope += offset/max(r,.001)*seat*.57;
}

// Surface coordinates are in model units. Never use the screen or a rotating
// world-space axis as a texture projection.
vec2 plateCoordinates(vec3 p, vec3 n) {
    if (material >= 4) {
        // Each axis is mapped to local X, the polished edges share the stock radius.
        bool gate = motor == 0;
        float pitch = gate ? 32.0 : motor < 7 ? 8.0 : 12.0;
        float sector = atan(p.z,p.y) * (pitch/6.28318530718);
        float arc = sector * (motor < 7 && !gate ? 6.0 : 1.0);
        float radius = gate ? 4.68 : motor >= 7 ? 3.24 : motor%2 == 1 ? 7.875 : 9.0;
        float scale = motor == 8 ? 2.0 : 1.0;
        float depth = p.x - (gate || motor < 7 ? 0.0 : motor == 7 ? 36.0 : 42.0);
        return vec2(arc, abs(n.x) > .64 ? length(p.yz)*scale-radius : depth*scale);
    }
    if (material == 1) {
        vec2 yz = p.yz * vec2(1.0, .999883);
        float sector = atan(yz.y, yz.x) * 5.729577951;
        float radius = length(yz) * cos((fract(sector)-.5)*.174532925) * 1.00381984;
        // Unwrap along the actual cross section of each mirrored half-ring.
        vec2 profile = vec2(abs(p.x+.014985)-1.08, radius-11.46);
        return vec2(sector*2.0, atan(profile.y, profile.x));
    }
    if (material == 3 && p.x > 19.20) {
        float h = max(.47, .7795 - .0180*(p.x-19.251));
        float transverse = abs(p.y) > abs(p.z) ? p.z : p.y;
        return vec2(p.x - 21.3563, transverse/h * .63);
    }
    if (material == 0) {
        float height = abs(p.y-.093366);
        return abs(n.z) > .57 ? vec2(p.x,height) : vec2(abs(n.y)>.55?p.x:height,p.z);
    }
    return abs(n.z) > .56 ? p.xy : (abs(n.y) > .56 ? p.xz : p.yz);
}

void armour(inout Finish f, vec2 st, vec2 pixel, vec3 normal, vec3 p) {
    vec2 u = vec2(1,0), v = vec2(0,1);
    float x = st.x, y = st.y;
    float interval = 2.0;
    if (material >= 4) {
        bool stator = motor == 0;
        bool orbit = motor > 0 && motor < 7;
        float join = repeatAt(x, 1.0);
        float bevel = orbit ? .017 : .032;
        float edge = orbit ? .055 : stator ? .087 : .165;
        if (abs(normal.x) < .64) edge = orbit ? .056 : stator ? .132 : .181;
        float d = abs(y)-edge;
        rollEdge(f,d,bevel,sign(y)*v,pixel.y);
        scribe(f,abs(y)-edge*.68,bevel*.22,sign(y)*v,pixel.y);
        scribe(f,join,orbit ? .006 : .012,u,pixel.x);
        f.cavity *= 1.0-.45*smoothstep(edge-.012,edge+.025,abs(y));
        f.slope.y += .30*clamp(y/edge,-1.0,1.0);
        f.roughness = (material == 6 || material == 9 ? .27 : .41) - .10*f.lip;
        // Break the broad silver parts into a bright lip, a depressed track and
        // dark inserts on either side of each joint. Pins stay put as the rings turn.
        if (!orbit) {
            float end = abs(join)-.406;
            float pin = length(vec2(end*1.27,abs(y)-edge*.50));
            float dotSize = max(pixel.x,pixel.y);
            f.cavity *= 1.0-.81*band(pin,.024,dotSize);
            f.lip += .75*band(pin-.029,.009,dotSize);
            f.inlay += .42*band(y,.009,pixel.y)*band(join,.26,pixel.x);
            f.cavity *= 1.0-.42*band(y,.022,pixel.y);
            f.lip += .3*band(abs(y)-.038,.009,pixel.y);
        }
        interval = 1.0;
    } else if (material == 1) {
        // The two annuli each have 36 sectors. Keep the exposed shoulders wide
        // and put the finer expansion joints in the recessed central track.
        float joint = repeatAt(x, 2.0);
        float rib = abs(repeatAt(y-.18, 3.14159265));
        scribe(f,joint,.024,u,pixel.x);
        scribe(f,abs(joint)-.16,.008,sign(joint)*u,pixel.x);
        scribe(f,rib-.42,.034,sign(repeatAt(y-.18,3.14159265))*v,pixel.y);
        float inner = 1.0-smoothstep(.34,.44,rib);
        f.cavity *= 1.0-.32*inner;
        f.inlay += inner * band(rib-.12,.018,pixel.y) * smoothstep(.25,.34,abs(joint)) * .46;
        f.slope.y += .19 * sin(y*4.0);
        rollEdge(f,abs(y)-1.32,.063,sign(y)*v,pixel.y);
        rollEdge(f,abs(y)-1.93,.047,sign(y)*v,pixel.y);
        float hatch = abs(joint)-.52;
        vent(f, vec2(hatch,rib-.77),vec2(.26,.136),.073,pixel);
        socket(f,vec2(abs(joint)-.088,rib-.76),pixel);
        f.lip += .20 * band(hatch,.052,pixel.x) * band(rib-1.08,.030,pixel.y);
    } else if (material == 0) {
        interval = 4.46;
        float h = abs(p.y-.093366);
        float side = abs(normal.z);
        float bay = floor(h/2.13);
        float joint = repeatAt(x-10.36+.58*bay,interval);
        scribe(f,joint,.022,u,pixel.x);
        scribe(f,joint-.095,.007,u,pixel.x);
        float slot = abs(p.z) < .905 ? 1.0 : 0.0;
        if (side > .57) {
            float first = abs(h-4.4436)-.4524;
            float second = abs(h-6.86584)-.66382;
            float ledge = min(abs(first),abs(second));
            float lipDir = first*first < second*second ? sign(h-4.4436)*sign(first)
                                                       : sign(h-6.86584)*sign(second);
            rollEdge(f,ledge, .071,-v*lipDir,pixel.y);
            rollEdge(f,h-8.65,.075,v,pixel.y);
            scribe(f,h-3.04,.022,v,pixel.y);
            scribe(f,h-8.31,.015,v,pixel.y);
            scribe(f,h-1.75,.018,v,pixel.y);
            f.cavity *= 1.0-slot*.50*band(ledge,.12,pixel.y);
            f.roughness -= slot*.08;
            float line = band(h-3.17,.012,pixel.y) + band(h-8.42,.014,pixel.y);
            f.inlay += line * band(joint+.60,.34,pixel.x) * .64;
            vent(f, vec2(joint-.79,h-2.48),vec2(.51,.28),.094,pixel);
            socket(f,vec2(abs(joint)-.186,abs(h-2.40)-.44),pixel);
            // Recessed backing plate behind the two long armour ledges.
            float stripe = abs(h-6.86584);
            float trim = band(stripe-.44,.039,pixel.y);
            f.cavity *= 1.0-.56*band(stripe-.566,.067,pixel.y)-.25*trim;
            f.lip += .45*band(stripe-.373,.023,pixel.y);
            f.lip += .36*band(abs(joint)-.22,.065,pixel.x)*band(stripe-.44,.081,pixel.y);
            f.roughness -= .085 * band(stripe,.39,pixel.y);
            f.slope.y += .28*sign(h-6.86584)*trim;
            f.lip += band(abs(joint)-.13,.027,pixel.x)*band(repeatAt(h,.38),.021,pixel.y);
            f.slope.y += .065*sin(h*3.1);
        } else {
            scribe(f,abs(y)-.71,.021,v*sign(y),pixel.y);
            rollEdge(f,abs(y)-1.17,.065,v*sign(y),pixel.y);
        }
    } else if (material == 3 && p.x > 19.20) {
        interval = 6.3083;
        float joint = repeatAt(x, interval);
        float crossRail = abs(y)-.466;
        scribe(f,joint,.025,u,pixel.x);
        scribe(f,abs(joint)-.115,.008,sign(joint)*u,pixel.x);
        scribe(f,crossRail,.019,sign(y)*v,pixel.y);
        rollEdge(f,abs(y)-.604,.057,sign(y)*v,pixel.y);
        f.slope.y += .28*y + sign(y)*.17*smoothstep(.41,.50,abs(y));
        float strip = band(crossRail+.065,.014,pixel.y);
        f.inlay += strip * (.13 + .63*band(joint-.34,.24,pixel.x));
        f.lip += .23*band(abs(y)-.525,.031,pixel.y);
        f.cavity *= 1.0-.28*smoothstep(.43,.51,abs(y));
        f.roughness -= .062*band(y,.38,pixel.y);
        // Fine engraved service panels, interrupted at every structural joint.
        vent(f,vec2(joint+.63,y),vec2(.38,.149),.091,pixel);
        socket(f,vec2(abs(joint)-.196,abs(y)-.29),pixel);
        float inset = max(abs(joint-1.12)-.53,abs(y)-.197);
        f.cavity *= 1.0-.44*band(inset,.013,max(pixel.x,pixel.y));
        f.inlay += band(joint-1.3,.175,pixel.x)*band(y+.083,.014,pixel.y)*.64;
        scribe(f,repeatAt(x-1.9,interval),.009,u,pixel.x);
    } else {
        interval = .86;
        scribe(f,repeatAt(x,interval),.011,u,pixel.x);
        f.lip += .35 * band(repeatAt(y,.34),.016,pixel.y);
        f.roughness += .03;
    }
    float seed = hash(vec3(floor(x/interval+.5), floor(y+.5), float(material)));
    f.cavity *= .94 + .10*seed;
    f.roughness += .065*(seed-.5);
    // The mill marks run along each part. Attenuate finer wavelengths before
    // they get smaller than a fragment, including oblique views.
    float brush = 1.0 - smoothstep(.002,.024,pixel.y);
    float streaks = turbulence(vec3(x*.62,y*62.0,float(material)))-.5;
    f.roughness += .089 * streaks * brush;
    f.slope.y += .048 * streaks * brush;
    f.cavity *= 1.0 + brush * streaks * .086;
}

// Use an independent UV frame for relief in the original paint layer. The four
// taps provide both bilinear albedo and its gradients without a new texture unit.
vec3 skin(inout Finish f, inout vec3 normal, vec3 a, vec3 b) {
    vec2 size = vec2(textureSize(Sampler0,0));
    vec2 p = uv*size-.5;
    vec2 t = fract(p);
    vec2 texel = (floor(p)+.5)/size;
    vec2 stepUV = 1.0/size;
    vec3 aa = textureLod(Sampler0,texel,0.0).rgb;
    vec3 ba = textureLod(Sampler0,texel+vec2(stepUV.x,0),0.0).rgb;
    vec3 ab = textureLod(Sampler0,texel+vec2(0,stepUV.y),0.0).rgb;
    vec3 bb = textureLod(Sampler0,texel+stepUV,0.0).rgb;
    vec3 albedo = mix(mix(aa,ba,t.x),mix(ab,bb,t.x),t.y);
    vec2 grad = vec2(mix(ba.g-aa.g,bb.g-ab.g,t.y),mix(ab.g-aa.g,bb.g-ba.g,t.x));
    vec2 dx = dFdx(p), dy = dFdy(p);
    float fade = 1.0-smoothstep(.8,3.5,max(length(dx),length(dy)));
    vec3 gu = a*dx.x + b*dy.x, gv = a*dx.y + b*dy.y;
    float inv = inversesqrt(max(1e-16,max(dot(gu,gu),dot(gv,gv))));
    normal = normalize(normal - (gu*grad.x + gv*grad.y)*inv*1.35*fade);
    f.roughness += clamp(.21-albedo.g,-.21,.21)*.49;
    return hull(material,albedo);
}

// The sky reflection consists of a broad cool hemisphere and two narrow strip
// highlights. This changes continuously with the reflected direction.
vec3 reflections(vec3 v, float roughness) {
    float horizon = dot(v, vec3(-.16,.976,.148));
    vec3 sky = mix(vec3(.026,.048,.092),vec3(.23,.33,.47),.5+.5*horizon);
    float soft = .023 + roughness*roughness*.61;
    float top = (horizon-.57)/soft;
    float bottom = (horizon+.30)/(soft*1.6);
    sky += vec3(.73,.89,1.0)*exp(-top*top) * (.84-.88*roughness);
    sky += vec3(.26,.43,.72)*exp(-bottom*bottom)*(.76-roughness);
    return sky;
}

float lobe(vec3 n, vec3 v, vec3 l, float roughness) {
    vec3 h = normalize(l+v);
    float nh = max(0.0,dot(n,h));
    float alpha = roughness*roughness;
    float d = (nh*nh)*(alpha*alpha-1.0)+1.0;
    float peak = alpha*alpha/max(.00001,d);
    return peak*peak*min(1.0, 7.0*max(dot(n,l),0.0));
}

void main() {
    vec3 eye = normalize(-eyePos);
    vec3 radial = normalize(mat3(ModelViewMat) * localPos);
    if (material == 11) {
        fragColor = vec4(star(eye, radial), 1.0);
        return;
    }
    vec3 dpdx = dFdx(eyePos), dpdy = dFdy(eyePos);
    vec3 normal = normalize(cross(dpdx, dpdy));
    Finish f = Finish(vec2(0),1.0,.38,0.0,0.0);
    vec3 base = alloy(material);
    if (material != 7 && material != 10) {
        vec3 face = normalize(cross(dFdx(panelPos),dFdy(panelPos)));
        vec2 st = plateCoordinates(panelPos,face);
        vec2 dx = dFdx(st), dy = dFdy(st);
        vec2 pixel = max(abs(dx)+abs(dy),vec2(.00001));
        armour(f,st,pixel,face,panelPos);
        vec3 a = cross(dpdy,normal), b = cross(normal,dpdx);
        vec3 u = a*dx.x+b*dy.x, v = a*dx.y+b*dy.y;
        normal = normalize(normal + f.slope.x*u*inversesqrt(max(dot(u,u),1e-16))
                                  + f.slope.y*v*inversesqrt(max(dot(v,v),1e-16)));
        if (material < 4) base = skin(f,normal,a,b);
    }
    vec3 reflected = reflect(-eye, normal);
    vec3 r = normalize(transpose(mat3(ModelViewMat)) * reflected);
    vec3 key = normalize(mat3(ModelViewMat) * vec3(-.44, .84, -.53));
    float fresnel = pow(1.0-clamp(dot(normal,eye),0.0,1.0),4.0);
    float radiance = min(1.0, 130.0 / max(dot(localPos,localPos),1.0));
    float roughness = clamp(f.roughness,.19,.73);
    float core = max(dot(normal,-radial),0.0) * radiance;
    float keyLight = max(dot(normal,key),0.0);
    vec3 coat = mix(base,vec3(.51,.65,.81),clamp(f.lip*.56,0.0,.82));
    vec3 metal = coat * (.31 + .16*Ambient + .58*keyLight);
    vec3 spec = reflections(r,roughness)*(.22+coat*.61+.31*fresnel);
    spec += vec3(.77,.89,1)*lobe(normal,eye,key,roughness)*.64;
    spec += vec3(.20,.36,.61)*fresnel*.48;
    // Treat the star as an extended emitter subtending an angle at the metal,
    // with stronger highlights on the inside of the stator than on the distant tips.
    float width = clamp(1.0-17.4/max(36.0,dot(localPos,localPos)),.6,.992);
    float glint = smoothstep(width-roughness*.23,width+.007,dot(reflected,-radial));
    float rod = material == 2 || material == 3 ? bank : StarFlux.w;
    float power = max(Pulse.y, .77*rod);
    metal += spec + emission(vec3(.35,.64,1.0))*(.28*core + glint*(.35+.37*radiance))*(.66+.31*power);
    metal *= f.cavity;
    metal += emission(vec3(.24,.69,1.0))*f.inlay*(.65+.74*power);
    // The barrel and focus rings reflect the travelling pulse only when it reaches them.
    float spill = Pulse.z * smoothstep(-1.2,1.8,3.0+62.0*Transit-localPos.x);
    if (material == 0) {
        float axis = dot(localPos.yz,localPos.yz);
        metal += emission(vec3(.10,.23,.42)) * spill * exp(-.085 * axis);
    } else if (material == 2 || material == 3) {
        float falloff = exp(-.23 * abs(panelPos.x - 16.4));
        metal += emission(vec3(.145,.32,.57)) * (.11 + power) * falloff;
    } else if (material > 3 && motor >= 7) {
        metal += emission(vec3(.085,.21,.39)) * (.31 + .69*abs(dot(radial,normal))) * spill;
    }
    // Soft shoulder protects the structure of bright inner surfaces in the LDR buffer.
    vec3 highlight = max(metal-.67,vec3(0));
    metal = min(metal,vec3(.67)) + .33*highlight/(.33+highlight);
    if (material == 7 || material == 10) metal = emission(base) * (.86 + .50 * power);
    fragColor = vec4(metal, 1.0);
}
