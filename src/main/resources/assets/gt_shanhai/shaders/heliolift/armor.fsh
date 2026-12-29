#version 150
#include "fields.glsl"
out vec4 fragColor;
uniform float survey;

in vec3 vP;
in vec3 vLocal;
in vec4 vD;
uniform float uKind;

vec3 metal(float id) {
    if (id<.5) return vec3(.079, .092, .106);
    if (id<1.5) return vec3(.185, .222, .242);
    if (id<2.5) return vec3(.46, .245, .095);
    if (id<3.5) return vec3(.455, .50, .52);
    if (id<4.5) return vec3(.042, .076, .108);
    if (id<5.5) return vec3(.019, .025, .035);
    if (id<6.5) return vec3(.038, .26, .32);
    if (id<7.5) return vec3(.8, .246, .034);
    if (id<14.5) return vec3(.036, .042, .056);
    if (id<15.5) return vec3(.059, .069, .077);
    return vec3(.084, .093, .098);
}

float band(float dist, float wid, float aa) {
    return 1.-smoothstep(wid, wid+aa, abs(dist));
}

void shadeSurface() {
    vec3 V = normalize(cameraPosition-vP);
    vec3 R = normalize(vP);
    vec3 n = normalize(cross(dFdx(vP), dFdy(vP)));
    if (dot(n, V)<0.) n = -n;
    float id = floor(vD.z+.5), seed = floor(fract(vD.w)*1024.+.5)/1024.;
    float facing = sat(dot(n, V));
    float rim = pow(1.-facing, 3.);
    float r = length(vLocal);
    bool skin = uKind>.5&&uKind<1.5;
    float cut = sectionPlane(R);
#ifndef HELIOLIFT_INTACT
    if (skin&&cut>0.) discard;
#endif
    float icy = cold();
    float rr = length(cross(vP, V))/(1.115*uScale);
    float outer = smoothstep(.4, .93, rr);
    float cloudy = exp(-sq((rr-.97)*2.98));
    float hidden = smoothstep(-.4, .34, -dot(R, normalize(cameraPosition)));
    vec3 air = mix(vec3(.018, .006, .014), vec3(.044, .023, .106), icy);
    vec3 aerial = air*(.26+.55*cloudy+.82*cloudy*hidden);
    vec3 emit = vec3(0.);
    if (id>7.5&&id<13.5) {
        float b = .88+.12*sin(seed*56.+uTime*1.64);
        if (id == 8.) emit = vec3(.52, .051, .117);
        if (id == 9.) emit = vec3(.91, .119, .194)*(.27+.67*step(.47, seed));
        if (id == 10.) emit = vec3(1.1, .037, .084);
        if (id == 11.) emit = vec3(1.22, 1.38, 1.46);
        if (id == 12.) emit = vec3(2.25, .087, .164)*(.68+.66*pow(.5+.5*cos(uTime*2.8+seed*26.), 7.));
        if (id == 13.) emit = vec3(.086, .008, .016)*(.61+1.25*pow(.5+.5*sin(dot(vLocal, vec3(4.15, 4.9, 2.1))-uTime*1.5), 6.));
        fragColor = vec4(emit*b*(.57+.53*seed)+aerial, 1.);
        return;
    }
    vec3 base = metal(id)*(.79+seed*.4);
    vec3 coords = vLocal*12.4;
    float grain = hash3(floor(coords*24.));
    float plate = hash3(floor(coords*3.+seed));
    float painted = hash3(floor(coords*1.8+seed+.1));
    float matte = .42+seed*.21;
    float coat = 1., accent = 0., panelGlint = 0.;
    if (id >= 14.) {
        // Material coordinates are tied to each wedge, never to the screen.
        // Filter the engraving and fine slats with local pixel derivatives.
        float x = vD.x, u = 2.*vD.y-x, b = x-abs(u), sector = floor(vD.w);
        float face = hash(vec2(sector+.42, seed*159.));
        float aa = clamp(max(fwidth(x), fwidth(u)*.61)*.64, .0006, .086);
        float detail = 1.-smoothstep(.020, .061, aa);
        float fine = 1.-smoothstep(.005, .020, aa);
        float cell = smoothstep(.247, .288, x)*(1.-smoothstep(.639, .666, x))*smoothstep(.038, .082, b);
        float hub = 1.-smoothstep(.145, .16, x);
        float gasket = band(x-.710, .014, aa)+band(x-.199, .017, aa);
        float radial = band(b, .009, aa)*smoothstep(.161, .249, x)*(1.-smoothstep(.733, .749, x));
        float rail = band(x-.766, .019, aa);
        float trim = band(x-.674, .0037, aa)+band(x-.272, .003, aa)+band(b-.041, .003, aa)*cell;
        float collector = 1.-step(.58, seed);
        float battens = step(.58, seed)*(1.-step(.84, seed));
        float row = mod(floor((abs(u)+.01)*8.), 3.);
        float subcell = 1.-smoothstep(.0028, .0028+aa, abs(fract(u*8.+.5)-.5)*.125);
        float rowLine = band(x-.474, .0024, aa);
        float fins = band(abs(fract(x*15.)-.5)*.0667, .004, aa);
        float bus = band(u-.081, .017, aa)+band(u+.077, .007, aa);
        float vent = band(x-.595, .029, aa)*band(abs(u)-.296, .161, aa)*step(.61, face);
        float rib = (.5+.5*cos(u*233.))*fine;
        float panels = cell*(1.-.27*vent);
        float grating = .5+.24*cos(170.*x+face*4.)+.16*cos(u*322.)+.10*cos(x*433.);
        float wire = band(x-.749, .0016, aa)*smoothstep(.17, .26, abs(u));
        float cap = band(x-.1, .009, aa)*hub;
        float faceting = collector*(rowLine+subcell*.57)+battens*(.58*fins+.9*bus)+(1.-collector-battens)*(.24*subcell+bus);
        float channel = sat(gasket*.91+radial*.82+cell*faceting*detail+.62*cap);
        accent = sat(rail*.51+trim*.38*detail+wire*.35*fine);
        panelGlint = smoothstep(.63, .98, face)*cell;
        coat = 1.+(face-.5)*.105+(.099*(row-1.)+.19*(grating-.61))*panels*detail;
        coat *= 1.-.69*channel*detail;
        coat *= 1.-.31*vent*(1.-rib)*detail;
        coat += .18*accent*detail;
        coat *= .91+.18*seed;
        coat -= .21*hub;
        base *= mix(vec3(1.), vec3(.76, .85, 1.02), panels);
        base *= 1.02+.28*accent;
        base *= .90+.20*grain;
        float lamp = band(u-.205, .042, aa)*band(x-.708, .007, aa);
        float pins = band(abs(u)-.596, .024, aa)*band(x-.768, .014, aa);
        if (face>.81) emit += vec3(.47, .31, .196)*lamp*detail;
        if (face<.08) emit += vec3(.082, .35, .204)*lamp*detail;
        emit += pins*detail*vec3(.062, .031, .015)*step(.41, face);
        float hot = pow(sat((x-.576)*4.21), 3.);
        emit += .013*uLight*hot*(.28+seed);
        matte = .39+.16*face+.15*panels;
        n = normalize(mix(n, R, .13+.13*cell));
    } else {
        float micro = .5+.5*sin(540.*vLocal.y+seed*234.);
        float dim = hash(floor(vec2(vD.x*293., vD.y*221.)));
        base *= .78+.16*grain+.16*plate+.10*dim+.025*micro;
        if (skin) {
            float hotWall = 1.-smoothstep(1.107, 1.114, r);
            float heatsink = .5+.5*cos((r-1.085)*1840.);
            float vent = 1.-smoothstep(.001, .003, fwidth(r));
            float edgeLight = hotWall*(.57+.36*heatsink*vent);
            emit += mix(uLight, vec3(.56, .36, .28), .52)*(edgeLight*.36+.007)*(.42+.63*seed);
            coat = .50+.38*plate;
        }
    }
    vec3 H = reflect(-V, n);
    float inward = sat(dot(n, -R));
    float shadow = smoothstep(1.13, 1.77, r);
    float sky = .135+.115*n.y+.07*n.x;
    vec3 key = normalize(vec3(-.43, .69, .50));
    vec3 ice = normalize(vec3(.78, .29, -.49));
    vec3 gold = normalize(vec3(-.7, -.5, -.48));
    vec3 lighting = vec3(.56, .78, 1.14)*(.24+sky);
    lighting += vec3(.89, .915, .97)*(.8*sat(dot(n, key)));
    lighting += vec3(.39, .77, 1.32)*(.48*sat(dot(n, ice)));
    lighting += uLight*(.12+.41*sat(dot(n, gold))+.21*rim);
    float ambient = (.68+.32*painted);
    float power = (1.0-.085*max(0., uStage-1.));
    lighting += uLight*(3.6*inward*(.87+shadow*.41)+.09)*power;
    float lightCone = smoothstep(.67, 1., dot(-R, H));
    float sun = lightCone*(.12+inward*.7)*power;
    float keySpec = pow(sat(dot(H, key)), mix(88., 18., matte));
    float iceSpec = pow(sat(dot(H, ice)), 32.);
    float specLine = pow(1.-abs(H.y-.35)*.5, 26.);
    vec3 spec = vec3(.59, .74, .91)*keySpec+vec3(.21, .58, 1.)*iceSpec*.67;
    spec += vec3(.15, .28, .44)*specLine*.45+uLight*(sun*1.38+rim*.045);
    vec3 albedo = base*lighting*ambient+spec*(.09+base*1.10+rim*.58);
    if (skin) {
        float head = sat(dot(V, R));
        float steel = pow(1.-head, 3.);
        vec3 patina = mix(uLight, vec3(.21, .185, .22), .10+.14*steel);
        float scroll = uTime*2.*.25;
        float variation = fbm(R*3.85+vec3(.03, scroll, .044));
        float penumbra = 1.-smoothstep(.945, .997, max(abs(R.x), max(abs(R.y), abs(R.z))));
        float bright = (.88+.24*variation)*(.73+.27*penumbra);
        albedo *= mix(vec3(.205, .148, .073), vec3(.26, .21, .22), 1.-head);
        albedo += patina*(.016+.019*head)*(.73+.27*seed+.21*plate)*bright;
        albedo += vec3(.007, .006, .009)*(1.-head*head);
        float gloss = .44*pow(sat(dot(H, ice)), 84.)+.52*pow(sat(dot(H, key)), 67.);
        float rolled = pow(sat(dot(n, normalize(vec3(-.92, .74, -.15)))), 9.);
        albedo += vec3(.11, .12, .135)*gloss*(.28+.62*panelGlint);
        albedo += vec3(.056, .054, .057)*rolled*(.18+accent+.42*panelGlint);
        albedo += vec3(.041, .031, .023)*accent*sat(.15+.8*dot(n, key));
        float glancing = sat(dot(H, normalize(vec3(-.59, .73, -.04))));
        float sheen = pow(glancing, 9.)*.044*(.47+.36*seed);
        albedo += vec3(.74, .85, 1.)*sheen*(.85+accent);
        albedo += vec3(.36, .49, .71)*.013*sq(1.-head)*sat(n.y+.4);
        // Light travels through the shield gaps. Its optical path length
        // rises at the limb, with a separate cooler veil on the near panels.
        vec3 ambientBlue = vec3(.043, .028, .084)+vec3(.023, .017, .244)*outer*outer;
        float edge = .8+.27*sin(2.7*R.y+1.73*R.x+.25*uTime);
        float edgeGlow = exp(-sq((rr-.877)*8.3))*edge;
        vec3 diffuseGlow = ambientBlue+vec3(.021, .012, .056)*edgeGlow;
        albedo = mix(albedo, albedo*.61+diffuseGlow, icy);
        albedo *= mix(coat, .52+.48*coat, icy);
        albedo += icy*edgeGlow*vec3(.023, .014, .069);
        emit += uLight*1.85*(1.-smoothstep(0., .012, abs(cut)))*uCut;
    } else {
        float etched = hash3(floor(vLocal*vec3(99., 74., 145.)));
        albedo = mix(albedo, vec3(dot(albedo, vec3(.3, .52, .18))), .65);
        albedo *= .056*(.37+.99*etched);
        albedo += spec*vec3(.077, .064, .059)*smoothstep(.36, .66, plate);
        albedo += vec3(.062, .046, .036)*pow(sat(dot(n, key)), 5.)*pow(etched, 2.8);
        vec3 windowCell = floor(vLocal*vec3(182., 159., 171.));
        float dotLight = step(.985, hash3(windowCell+vec3(5.35, 2.36, 7.2)));
        albedo += vec3(.19, .030, .063)*dotLight*step(.18, seed)*step(.6, id);
        albedo += aerial*(.95+.55*hidden);
        albedo += vec3(.018, .003, .009)*(.13+.85*etched)*step(1.65, r);
    }
    fragColor = vec4(albedo+emit, 1.);
}

void main() {
    shadeSurface();
    fragColor.rgb = surfaceColor(fragColor.rgb);
    // The rig reaches 1.932 radii. Fade before the sweep exits so extrapolated
    // coordinates on thin MSAA edges cannot leave isolated hot pixels behind.
    if (abs(survey) < 2.10) {
        // HLL1 up maps to -X. The dense equatorial rig crosses the sweep all at once.
        // Limit its contribution before bloom and keep the unlit surface unchanged.
        float sweep = band(-vLocal.x - survey, 0., .155) * (1. - smoothstep(1.85, 2.10, abs(survey)));
        float strength = uKind < .5 ? mix(.10, .33, smoothstep(.04, .28, abs(vLocal.x))) : 1.;
        fragColor.rgb += vec3(.32, .158, .022) * (sweep * strength);
    }
}
