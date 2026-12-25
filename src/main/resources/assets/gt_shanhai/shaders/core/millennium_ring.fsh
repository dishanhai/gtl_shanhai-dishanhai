#version 150

uniform sampler2D Sampler0;
#moj_import <gt_shanhai:millennium_light.glsl>
// Eye-space opening axis of the outer half-shell and its radius, independent of the rotor.
uniform vec4 RingShade;
uniform vec3 RingEast;
uniform vec4 RainRing;
uniform vec4 Construction;
uniform vec4 Fleet;
uniform vec4 PolarWave; // common transmission phase, world up in eye coordinates
uniform vec2 FixtureMotion;
uniform vec4 Frame, Fade, Mist;
uniform float Sweep;
uniform float PulseSpectrum;
uniform float FixturePulse;
uniform vec3 TrackAxis;
uniform mat4 ModelViewMat;
uniform vec4 PageLightA, PageLightB, PageTimeA, PageTimeB;
in vec2 uv;
in vec3 eye;
in float edge;
in float frontier;
in float orbitPhase;
flat in int part;
flat in int face;
out vec4 fragColor;

float stripe(float distance, float width) {
    float footprint = max(.002, .56 * fwidth(distance));
    return (1. - smoothstep(width - footprint, width + footprint, abs(distance)))
          * min(1., width / footprint);
}

// Eight travelling crests referenced to the fixed socket, continuous through a 30-tick pitch reset.
float railPower(float a) {
    return conduitPower(a,Sweep);
}

vec3 tuning() {
    if (Construction.w == 1.) return vec3(1.64,.71,.21);
    if (Construction.w == 2.) return vec3(.28,1.24,1.65);
    if (Construction.w == 3.) return vec3(1.04,.52,1.70);
    return part == 13 ? vec3(.74,.64,1.24) : vec3(.44,1.05,1.35);
}

// One crest crosses the processor, mirror and five coils. It then divides at the two
// closest sections of the outer orbit, following the track as its inclination precesses.
float polarPulse(float station) {
    return mix(.36,pow(.5+.5*cos(8.419468*station-PolarWave.x),5.),FixturePulse);
}

vec3 polarFinish(float key, vec3 sheen, float grazing) {
    vec3 mode = Construction.w == 0. ? vec3(.89,.75,1.24) : tuning();
    float pulse = polarPulse(uv.y);
    float gain = Construction.w == 1. ? .78 : Construction.w == 2. ? 1.18 : Construction.w == 3. ? 1.08 : 1.;
    // Material numbers are MillenniumFixtures.Paint. Self-lit tracks have no mirror response.
    if (face == 3 || face == 8 || face == 10 || face == 11) {
        vec3 lamp = face == 3 ? vec3(.78,.62,1.24) : face == 8 ? vec3(.35,.86,1.13)
                  : face == 10 ? vec3(1.28,.74,.27) : vec3(.25,1.04,.79);
        float live = Construction.x >= 6. ? 1. : .42 + .58*max(Fleet.y,smoothstep(.88,1.,Construction.z));
        return mix(lamp,mode,.17+.71*pulse)*(.5+.65*pulse)*gain*live;
    }
    float lit = .24+.79*key;
    if (face == 4) return mode*(.74+.19*pulse) + .18*grazing;
    if (face == 9) return mix(vec3(.25,.31,.57),mode,.23)*lit + .91*sheen;
    vec3 albedo = face == 0 ? vec3(.15,.23,.33) : face == 1 ? vec3(.53,.65,.77)
                : face == 2 ? vec3(.071,.12,.21) : face == 5 ? vec3(.76,.48,.31)
                : face == 15 ? vec3(.84,.89,.96) : vec3(.30,.40,.51);
    return albedo*lit + sheen + vec3(.062,.085,.12)*grazing*grazing;
}

vec3 inclined(float key, vec3 sheen, float grazing) {
    float angle = part == 13 ? orbitPhase : -orbitPhase;
    float pulse = mix(.3,railPower(angle),FixturePulse);
    vec3 guide = tuning()*(.82+.68*pulse);
    if (part == 14 && Construction.x >= 6. && FixturePulse > 0.) {
        vec3 normal = ModelViewMat[1].xyz;
        vec3 direction = 50.*TrackAxis + 135.6*PolarWave.yzw;
        vec3 nearest = direction - normal*dot(direction,normal);
        nearest *= inversesqrt(max(1.e-6,dot(nearest,nearest)));
        vec3 radial = normalize(eye-ModelViewMat[3].xyz);
        float arc = acos(clamp(abs(dot(radial,nearest)),0.,1.));
        float wave = polarPulse(1.04+.72*arc);
        guide += (Construction.w == 0. ? vec3(.89,.75,1.24) : tuning())*.76*wave;
    }
    vec3 silver = vec3(.65,.73,.88)*key + sheen*1.23 + .16*grazing;
    vec3 inlay = vec3(.11,.17,.28)*key + sheen*.45;
    if (face >= 4) {
        if (face == 12) return guide;
        if (face == 9) return vec3(.92,.56,.25)*key + sheen*.7;
        return face == 5 ? silver : inlay;
    }
    float side = abs(uv.y-.5);
    float joint = stripe(abs(uv.x-.5)-.47,.028);
    if (face >= 2) return mix(inlay,silver,.28*joint+.6*stripe(side-.37,.067)) + guide*stripe(side,.20);
    float pipe = stripe(side-.32,.037);
    float seal = stripe(side-.43,.025) + stripe(side-.218,.019);
    float chevron = stripe(uv.x-.5+.92*(side-.26),.083)*stripe(side,.19);
    vec3 coat = mix(inlay,silver,.34+.37*chevron+.23*seal);
    return (coat*(1.-.72*joint)+guide*(pipe+.31*seal+.29*chevron))*(.88+.12*edge);
}

vec3 fieldColor() {
    if (part == 16) {
        float rim = smoothstep(.62,.9,length(uv));
        return mix(vec3(.24,.42,.64),vec3(.49,1.21,1.54),rim) * Fleet.y;
    }
    vec3 lamp = face < 4 ? vec3(.27,.78,1.39) : face == 4 ? vec3(.39,1.54,1.8)
              : face == 5 ? vec3(1.21,.74,1.77) : vec3(1.49,1.02,.6);
    float stroke = .78+.42*(1.-uv.y*uv.y);
    float crest = .81+.31*cos(18.849556*uv.x-3.*Sweep+float(face));
    return lamp*(stroke*crest*Fleet.y);
}

// The ring lies outside the sphere. Either intersection may land on its plated (-Y) half.
// Filter both the limb and the opening; a rough reflection has a wider footprint than sunlight.
vec4 shellImage(vec3 p, vec3 ray, float blur, float lod, vec2 blockHit) {
    float along = -dot(p,ray);
    if (along <= 0. || RingShade.w <= 0.) return vec4(0.);
    vec3 closest = p + ray*along;
    float chord2 = RingShade.w*RingShade.w - dot(closest,closest);
    float margin = 2.*RingShade.w*blur;
    if (chord2 < -margin) return vec4(0.);
    mat3 toShell = transpose(mat3(RingEast, RingShade.xyz, cross(RingEast,RingShade.xyz)));
    float halfLength = sqrt(max(chord2,0.));
    vec3 chord = ray*halfLength;
    vec4 hit = panelMask(toShell*normalize(closest-chord),lod)*unblocked(blockHit,along-halfLength);
    if (hit.r < .995) hit += (1.-hit.r)*panelMask(toShell*normalize(closest+chord),lod)
                           * unblocked(blockHit,along+halfLength);
    return hit * smoothstep(-margin,margin,chord2);
}

vec4 shellImage(vec3 p, vec3 ray, float blur, float lod) {
    return shellImage(p,ray,blur,lod,vec2(0.));
}

// One narrow band of polished violet alloy. Silver facets pick up the sky.
// UV.x counts chords in a bay; the periodic fittings do not move or emit light.
vec3 latitude(float key, vec3 sheen, float grazing) {
    float x = min(uv.x, 8.-uv.x);
    float y = abs(uv.y-.5);
    float seam = abs(fract(uv.x*.5+.5)-.5);
    float joint = stripe(x,.068);
    vec3 silver = vec3(.80,.805,.935)*key + 1.22*sheen;
    vec3 gold = vec3(1.,.76,.47)*key + sheen*vec3(1.2,.94,.67);
    vec3 shell = vec3(.295,.255,.408)*key + .92*sheen;
    vec3 dark = vec3(.125,.112,.214)*key + .39*sheen;
    if (face == 20) {
        vec3 edgeMetal = mix(silver*.74,silver,uv.y);
        return mix(edgeMetal,gold,joint);
    }
    bool deck = face == 19;
    float trim = deck ? .402 : .354;
    float line = stripe(y-trim,deck ? .011 : .024);
    float lip = stripe(y-.47,.031);
    float cut = max(.0,.21-x)*.60;
    float shoulder = stripe(y+cut,trim-.036);
    float shoulderLight = smoothstep(.12,.34,y);
    vec3 plum = mix(vec3(.435,.31,.65)*key + 1.17*sheen,shell,shoulderLight);
    // A shallow milled channel catches light on one wall and shades the other.
    float channel = deck ? .234 : .181;
    plum = mix(plum,dark,.60*stripe(y-channel,.017));
    plum += silver*(.21*stripe(y-channel-.022,.006) + .10*stripe(y-.17,.013));
    plum *= .94 + .06*smoothstep(.22,.45,uv.y);
    vec3 body = mix(dark,plum,shoulder);
    body = mix(body,silver,.57*line+.24*lip);
    body = mix(body,dark,.72*stripe(seam,.004));
    // Milled breaks and paired champagne contacts sit flush with the band.
    float seat = stripe(x,.16-.15*y);
    body = mix(body,dark,seat);
    body = mix(body,silver,.75*stripe(x+.15*y-.14,.009));
    body = mix(body,gold,joint*stripe(y,.44));
    body = mix(body,shell,stripe(x,.045)*stripe(y,.43));
    float notch = stripe(x-.24,.047)*stripe(y-.308,.030);
    float stud = stripe(x,.027)*stripe(y,.125);
    float mark = stripe(abs(x-4.)-.082,.043)*stripe(y,.056);
    float keyway = stripe(x+.21*y-.52,.22)*stripe(y,.094);
    body = mix(body,dark,.75*keyway);
    body = mix(body,silver,.65*keyway*stripe(y,.023));
    body = mix(body,gold, max(notch,max(stud,mark)));
    // Brushed shoulders catch a longer reflection than the recessed violet centre.
    float polish = stripe(y-trim+.028,.024) + .51*stripe(y-.465,.029);
    return body + .13*grazing*grazing*silver
         + (sheen*.83 + silver*(.16+.44*grazing))*polish*(1.-seat);
}

// Fixtures share the shell shadow and reflected sky with the running surface. Here "face" is
// MillenniumFixtures.Paint, and the vertex stage supplies local heat, charge or light intensity in "edge".
vec3 fixtureSurface(vec3 metal, float key, vec3 sheen, float grazing) {
    vec2 rim = min(uv, 1.-uv);
    float bead = stripe(min(rim.x,rim.y) - .046,.019);
    float pulse = mix(.45,edge,FixturePulse);
    vec3 steel = (.9*metal + vec3(.052,.065,.094))*key + .64*sheen;
    if (face == 17 || face == 18) {
        // Panels follow the fixed 3.75 degree bays. Keep the conduit and track as the brightest lines.
        float joint = stripe(rim.x,.027);
        float cut = stripe(rim.y-.17,.037);
        float corner = stripe(rim.x-.058-max(.25-rim.y,0.)*.41,.015);
        float stud = stripe(rim.x-.132,.030)*stripe(uv.y-.5,.117);
        float notch = stripe(rim.x-.32,.049)*stripe(uv.y-.5,.084);
        vec3 body = steel + vec3(.057,.075,.127)*key;
        vec3 nickel = vec3(.38,.48,.67)*key + 1.28*sheen;
        body = mix(body,body*.35,max(joint,cut));
        body += nickel*(.48*bead+.41*corner+.20*stripe(rim.y-.24,.021));
        if (face == 18) {
            float inset = stripe(uv.y-.5,.192)*(1.-smoothstep(.32,.42,abs(uv.x-.5)));
            return mix(body,body*.46,inset) + nickel*(.37*stud+.33*notch)
                 + vec3(.30,.24,.65)*stripe(uv.y-.5,.029)*inset;
        }
        return body + vec3(1.20,.64,.18)*stud + nickel*notch
             + vec3(.32,.26,.84)*stripe(uv.y-.50,.039)*smoothstep(.20,.28,rim.x);
    }
    if (part == 5) {
        float y = abs(dot(eye - ModelViewMat[3].xyz, ModelViewMat[1].xyz));
        float glow = (1.-smoothstep(1.,8.5,abs(y-15.5)))*(.54+.46*pulse);
        vec3 coil = relayLight(pulse)*glow;
        steel += coil*(.31+.18*bead);
        sheen += coil*(.27+.35*grazing);
    }
    if (face == 0) {
        vec3 armor = steel + (.08+.18*key)*bead*vec3(.66,.74,1.);
        if (part == 7 || part == 8) {
            float recess = stripe(uv.x-.5,.23) * smoothstep(.09,.17,rim.y);
            float rivet = stripe(rim.x-.145,.032)*stripe(rim.y-.13,.035);
            armor = mix(armor,steel*.38,recess) + vec3(.58,.44,.32)*key*rivet;
            if (part == 7) return armor + vec3(.30,.24,.56)*key*stripe(uv.x-.5,.063)*recess;
            float slot = stripe(rim.x-.235,.039)*smoothstep(.07,.16,rim.y);
            return armor + vec3(.99,.29,.064)*(.22+.78*edge)*slot;
        }
        if (part == 5) armor += vec3(.14,.12,.27)*stripe(min(rim.x,rim.y)-.14,.036);
        return armor;
    }
    if (face == 1) return vec3(.53,.63,.78)*key + 1.52*sheen + .10*bead + .15*grazing;
    if (face == 2) return steel*.34 + vec3(.012,.015,.027);
    if (face == 3) {
        if (part == 7) {
            vec2 p = abs(uv-.5);
            float nut = max(max(p.x,p.y),.707107*(p.x+p.y));
            float collar = stripe(nut-.32,.042);
            float slot = stripe(uv.y-.5,.063)*stripe(uv.x-.5,.18);
            return mix(vec3(.35,.25,.68)*key + .64*sheen, steel*.45, slot)
                 + collar*key*vec3(.31,.28,.40);
        }
        return vec3(.45,.28,1.)*(.84+.56*pulse) + .25*sheen + vec3(.18,.13,.21)*bead;
    }
    if (face == 4) return vec3(.76,.55,1.)*(1.06+.97*pulse) + .25*bead + .36*sheen;
    if (face == 5) {
        vec3 copper = vec3(.63,.30,.14)*(key+.23*bead) + sheen*vec3(1.4,.82,.49);
        if (part == 8) copper = mix(copper, steel*.75, stripe(rim.x-.19,.022)*smoothstep(.04,.14,rim.y));
        return copper;
    }
    if (face == 6) {
        // Filter the long narrow cooling channels as they shrink below a pixel.
        float pitch = 10.*uv.x;
        float slats = mix(.5+.5*cos(6.2831853*pitch), .5, smoothstep(.19,.65,fwidth(pitch)));
        float rib = stripe(abs(uv.y-.5)-.33, .014);
        float seam = stripe(uv.x-.5,.044);
        vec3 graphite = steel*.46 + vec3(.037,.021,.034);
        vec3 hot = mix(vec3(.33,.044,.019),vec3(1.4,.51,.095),edge);
        float grille = stripe(abs(uv.y-.5)-.23,.008);
        vec3 fin = graphite + hot * (.08 + .81*slats*slats) * (1.-.66*grille) + .26*sheen;
        return mix(fin, steel+.12*hot, max(seam,max(rib,bead)));
    }
    if (face == 7) {
        float core = stripe(uv.y-.5,.26)*smoothstep(.02,.10,rim.x);
        vec3 heat = mix(vec3(.51,.092,.028),vec3(1.08,.42,.092),edge);
        return mix(.35*steel + .40*heat, heat, core) + .18*sheen;
    }
    if (face == 8) return vec3(.52,.87,1.24) + .32*sheen;
    if (face == 9) return vec3(.018,.069,.14)*(.60+key) + 1.6*sheen + vec3(.09,.37,.55)*grazing;
    if (face == 10) return vec3(1.2,.65,.22);
    if (face == 11) {
        // Four longitudinal fibres under a reflective jacket. Both phases wrap at the UV seam.
        float a = 6.2831853*uv.x;
        float crest = mix(.36,railPower(a),FixturePulse);
        float band = cos(25.1327412*(uv.y+.0625));
        float fibre = smoothstep(.50,.98,band);
        float rail = smoothstep(.74,.94,-band);
        float blur = smoothstep(.032,.16,fwidth(uv.y));
        fibre = mix(fibre,.24,blur);
        rail = mix(rail,.17,blur);
        vec3 jacket = vec3(.095,.13,.39) + sheen*1.38 + vec3(.08,.29,.43)*grazing;
        vec3 light = mix(vec3(.18,.60,1.36),vec3(.48,1.53,1.92),crest);
        // Refraction through the jacket, then incidence on the 45-degree return facet.
        float sine = sqrt(max(0.,1.-(1.-grazing)*(1.-grazing)))/1.49;
        float trapped = inWorld() ? guideReflection(.707107*(sqrt(1.-sine*sine)-sine)) : 0.;
        vec3 filament = mix(light,vec3(1.58,2.05,2.32),.65*fibre);
        return mix(jacket + filament*(.31 + .67*fibre + .59*crest + .35*trapped*fibre),
                   steel + .14*light, rail);
    }
    if (face == 14 || face == 15) {
        // U runs up the lens. A bright band sits below the ribbed outer cover.
        float line = stripe(uv.x-.50,.114);
        float ribs = stripe(abs(uv.x-.50)-.32,.032);
        float bevel = smoothstep(.0,.17,rim.x);
        vec3 lens = face == 14 ? vec3(.98,.054,.045)*(.83+.94*pulse)
                               : vec3(.78,.88,1.)*(1.19-.38*pulse);
        vec3 filament = face == 14 ? vec3(1.,.29,.105)*(.54+.93*pulse) : vec3(.56,.67,.73);
        return lens*(.48+.52*bevel) + filament*(line+.39*ribs)
             + 1.18*sheen + vec3(.11,.14,.23)*grazing*grazing;
    }
    if (face == 16) {
        float swirl = sin(12.566371*uv.x + 8.*uv.y + Sweep)*sin(3.141593*uv.y);
        float wave = cos(18.85*uv.y + 2.1*swirl - 2.*Sweep);
        float arc = stripe(wave-.18,.095);
        vec3 plasma = mix(vec3(.33,.16,1.18),vec3(.34,1.12,1.82),.5+.5*wave);
        return plasma*(.82+.38*pulse) + vec3(.77,.74,1.)*(arc+.93*grazing*grazing);
    }
    return vec3(.21,1.23,1.39)*(.67+.59*pulse);
}

// One is reserved for self-lit surfaces. They do not sample either the world or the solar disc.
float surfaceRoughness() {
    if (part == 17) {
        if (face == 3 || face == 4 || face == 8 || face == 10 || face == 11) return 1.;
        if (face == 9) return .08;
        if (face == 1 || face == 15) return .21;
        if (face == 5) return .38;
        return face == 6 ? .57 : .81;
    }
    if (part == 13 || part == 14) {
        if (face == 12) return 1.;
        return face == 5 ? .22 : face == 9 ? .39 : face >= 2 ? .72 : .45;
    }
    if (part == 12 && face >= 19) return face == 20 ? .19 : .34;
    if (part >= 5) {
        if ((face == 3 && part != 7) || face == 4 || face == 8 || face == 10
                || (face >= 12 && face <= 16)) return 1.;
        if (face == 2) return .81;
        return face == 1 || face == 9 || face == 11 ? .18 : .50;
    }
    return part == 1 || part == 3 ? .23 : (part == 2 || face >= 2 ? .69 : .42);
}

// Only the front intersection lies between a ring plate and the photosphere. The
// back of the shell can occlude the external sky but cannot eclipse the star.
float coreTransmission(vec3 radial, vec3 toCore) {
    if (dot(radial,radial) <= RingShade.w*RingShade.w || RingShade.w <= 0.) return 1.;
    mat3 basis = mat3(RingEast,RingShade.xyz,cross(RingEast,RingShade.xyz));
    return 1.-panelMask(transpose(basis)*(-toCore),3.4).r;
}

// Project the specular and diffuse directions into the cross-section of the
// stationary guide. The reflection slides across the girders as the eye moves.
vec3 guideReturn(vec3 radial, vec3 up, vec3 n, vec3 reflected, float rough, float angle) {
    float height = dot(radial,up);
    vec3 horizontal = radial - height*up;
    float radius = length(horizontal);
    if (abs(radius-guideRadius) >= 18. || abs(height+5.5) >= 23.5) return vec3(0.);
    vec3 outward = horizontal/radius;
    vec3 toward = outward*(guideRadius-radius) + up*(guideHeight(angle)-height);
    float d2 = dot(toward,toward);
    float facing = dot(n,toward);
    if (d2 >= 324. || facing <= 0.) return vec3(0.);
    toward *= inversesqrt(max(.01,d2));
    vec2 r = vec2(dot(reflected,outward),dot(reflected,up));
    float alignment = max(0.,dot(reflected,toward))*inversesqrt(max(.04,dot(r,r)));
    float spec = pow(min(1.,alignment),mix(36.,5.,rough));
    float diffuse = max(0.,dot(n,toward));
    float crest = mix(.36,railPower(angle),FixturePulse);
    float falloff = (1.-smoothstep(100.,324.,d2))/(1.+.035*d2);
    return guideLight(crest)*falloff*(.62*diffuse+spec*(1.4-rough));
}

vec3 plate(vec3 n, out vec3 waterImage) {
    waterImage = vec3(0.);
    vec3 v = normalize(-eye);
    vec3 l = normalize(vec3(-.42, .75, .56));
    float key = .65 + .34 * max(0., dot(n,l));
    float reflection = pow(max(0., dot(reflect(-l,n),v)), 14.);
    float grazing = 1. - abs(dot(n,v));
    bool world = inWorld();
    vec3 radial = eye - ModelViewMat[3].xyz;
    float az = 0.;
    float contact = 1.;
    vec3 sheen = vec3(0.);
    float rough = surfaceRoughness();
    if (world && rough < 1.) {
        if (part < 5) az = atan(dot(radial,cross(ModelViewMat[1].xyz,TrackAxis)),dot(radial,TrackAxis));
        // Station sockets occupy ±9° with a 3.2° half width, beginning at radius 129.
        if (part < 5 && part != 3) {
            float gap = abs(abs(az)-radians(9.))-radians(3.2);
            contact -= .56*(1.-smoothstep(0.,.022,gap))*smoothstep(127.,129.,length(radial));
        }
        if (part == 2 && face < 2) contact *= .5+.5*smoothstep(.08,.43,min(uv.y,1.-uv.y));

        float day = WorldSun.w;
        vec3 source = skyDirection();
        float incidence = dot(n,source);
        float shade = skyPower() > 0. ? shellImage(radial,source,2.6,2.7).r : 0.;
        float sun = max(incidence,0.) * skyPower() * (1.-.96*shade);
        key = .36 + .26*day*(1.-.43*shade) + .54*sun + .07*SkyAxis.w;
        vec3 ray = reflect(-v,n);
        vec3 up = dot(PolarWave.yzw,PolarWave.yzw) > .5 ? PolarWave.yzw : ModelViewMat[1].xyz;
        vec2 blockHit;
        vec3 exterior = reflectedWorld(eye,ray,up,rough,blockHit);
        vec4 hit = shellImage(radial,ray,1.+5.*rough,.35+3.*rough,blockHit);
        vec3 environment = exterior*(1.-hit.r) + reflectedPanels(hit,0.,skyPower());
        vec3 toCore = -normalize(radial);
        vec3 star = stellarHue(Construction.x,Construction.w);
        if (Construction.y != Construction.x) star = mix(star,stellarHue(Construction.y,Construction.w),Construction.z);
        float facing = dot(n,toCore);
        vec3 spill = vec3(0.);
        if (facing > 0.) {
            vec3 incident = star*coreTransmission(radial,toCore);
            float corona = pow(max(0.,dot(ray,toCore)),105.);
            environment += incident*(2.15*corona*(1.-blockHit.y)+.43*facing);
            spill = incident*facing*(.13+.13*rough);
        }
        if (Construction.x >= 5. && part <= 12 && part != 10 && !(part == 12 && face >= 19)
                && !(part == 9 && face == 11)) {
            float angle = part < 5 ? az : atan(dot(radial,cross(up,TrackAxis)),dot(radial,TrackAxis));
            spill += guideReturn(radial,up,n,ray,rough,angle);
        }
        waterImage = environment + spill;
        vec3 specular = celestial(ray,up,incidence,1.-shade,rough)*(1.-blockHit.y);
        reflection = specular.g;
        sheen = spill + environment * surfaceGain(rough,grazing)
              + specular*(.97-.66*rough) + .12*skyTint(up)*sun;
    }
    if (part == 17) return polarFinish(key,sheen,grazing);
    if (part == 13 || part == 14) return inclined(key,sheen,grazing);
    if (part == 12 && face >= 19) return latitude(key, sheen, grazing);
    vec2 span = Frame.zw - Frame.xy;
    vec3 metal = textureGrad(Sampler0, Frame.xy + span * clamp(uv,.032,.968),
                              dFdx(uv) * span, dFdy(uv) * span).rgb;
    if (part >= 5) return fixtureSurface(metal, key, sheen, grazing);
    vec3 body = metal * (.87 + key * .46) + vec3(.014,.025,.052);
    vec3 trim = vec3(.44,.54,.72) * key + vec3(.09,.10,.13) * grazing;
    vec3 inset = vec3(.105,.132,.214);
    vec3 violet = vec3(.62,.46,1.);
    vec3 amber = vec3(.91,.693,.41);
    float lit = .84 + .16 * cos(Sweep);
    float h = uv.y - .5;
    float shoulder = stripe(h, .09);
    float lip = stripe(abs(h) - .39, .050);
    float cut = stripe(edge - .924,.045);
    float band = stripe(uv.y - .76,.031);
    float tooth = stripe(uv.x - .18, .071);
    float inlay = stripe(uv.x - .26 - .46 * abs(h), .022);
    float latch = stripe(abs(uv.x - .5) - .32, .045);
    float channel = stripe(h, .045);
    float pair = stripe(abs(h) - .19, .044);
    float glint = .075 * reflection;
    if (world) {
        float joint = stripe(abs(uv.x-.5)-.39,.021);
        float rib = stripe(abs(uv.x-.5)-.326,.012);
        float trench = stripe(abs(h)-.221,.015);
        float highlight = stripe(abs(h)-.252,.008);
        // Contact shading affects the metal under the guide; its light remains emissive.
        body = contact*(body*(.48+.64*key) + .64*sheen);
        inset = contact*(inset*(.51+.59*key) + .16*sheen);
        trim = contact*(trim + sheen + vec3(.12,.17,.23)*grazing*grazing);
        glint *= contact;
        float crest = mix(.36,railPower(az),FixturePulse);
        // Match the final bidirectional pulse on the two guide strips, including at the clamps.
        float arc = clamp((3.14159265-abs(az))/(.95*3.14159265),0.,1.);
        float dt = abs(fract(Sweep/6.2831853 - (.837+.121*arc) + .5) - .5);
        float release = FixturePulse*(1.-smoothstep(.009,.076,dt));
        crest += .69*release;
        body += vec3(.075,.225,.29)*release*(.35+.65*shoulder);
        amber += vec3(.07,.32,.51)*release;
        if (part == 0 && face < 2) {
            float recessed = stripe(h,.27)*joint;
            body *= 1.-.39*recessed-.34*trench;
            body += trim*(highlight*.28 + .46*recessed*pair + .21*rib*shoulder);
            float chevron = stripe(abs(uv.x-.44+.63*abs(h))-.097,.014)*stripe(h,.142);
            float line = stripe(abs(h)-.185,.014);
            float diode = stripe(abs(uv.x-.5)-.32,.065)*line;
            vec3 path = mix(vec3(.46,.47,.93),vec3(.9,.77,1.),crest);
            body += path*((.067+.84*crest)*chevron+(.14+.6*crest)*line+.62*diode);
            body += vec3(.055,.04,.15)*crest*stripe(h,.22);
        } else if (part == 0) {
            body += violet * crest * (.35*lip+.74*channel);
        } else if (part == 2) {
            inset += violet * (.12+.7*crest)*channel;
        } else if (part == 3 || part == 4) {
            lit = .63+.45*crest;
            inset += amber*(.19+.55*crest)*stripe(uv.x-.27-.46*abs(h),.046);
        }
        if (part == 1) {
            float thread = stripe(h,.043);
            vec3 line = mix(violet,vec3(.56,.86,1.25),.68*release);
            vec3 wall = line*(.14+.19*crest)*exp(-6.*abs(h))*contact;
            return body*.67 + trim*(lip+.22*joint) + wall + line*((.45+.31*crest)*stripe(h,.165)
                    + (.55+.98*crest)*thread);
        }
    }
    if (part == 3 || part == 4) {
        // Fixed mirror-image clamps point back towards the control cabin.
        if (face >= 2) {
            vec3 flank = mix(body * .78 + trim * (.55 * lip + .17), inset, shoulder);
            return flank + (part == 3 ? lit : .48) * amber * channel * (.56 + .44 * latch);
        }
        if (part == 4) return mix(trim, inset, shoulder) + amber * .65 * stripe(h,.024);
        vec3 socket = mix(vec3(.77,.839,.91) * key, body, step(.78,edge));
        socket = mix(socket, inset, stripe(h,.325));
        return socket + trim * (.73 * cut + .22 * pair) + amber * lit * (inlay + pair * latch * .60) + glint;
    }
    if (part == 2) return inset + trim * (.21 + .3 * lip);
    if (part == 1) {
        float ribbon = stripe(h,.165);
        return body * .7 + trim * lip + ribbon * (violet * lit + vec3(.16,.22,.19));
    }
    if (face >= 2) {
        return body * .56 + trim * lip + violet * (.12 + .54 * tooth) * shoulder;
    }
    float chamfer = max(.002,.62*fwidth(edge));
    vec3 panel = mix(body, inset, world ? smoothstep(.81-chamfer,.81+chamfer,edge) : step(.81,edge));
    panel += trim * (.69 * cut + .35 * band) + glint;
    panel += violet * (tooth * .72 + .14) * band;
    return panel;
}

float routeWave(float t, float point, float width) {
    float d = point - mix(-.16,1.16,t*t*(3.-2.*t));
    return smoothstep(.02,.17,t) * (1.-smoothstep(.76,1.,t))
        * (stripe(d,width) + .28*stripe(d+.16,width*.37));
}

vec3 routeContact(vec3 base) {
    vec3 radial = eye - ModelViewMat[3].xyz;
    float az = abs(atan(dot(radial,cross(ModelViewMat[1].xyz,TrackAxis)),dot(radial,TrackAxis)));
    float arc = 1. - clamp(az / 3.14159265,0.,1.);
    bool fixedPart = part == 3 || part == 4;
    bool top = face < 2;
    float mid = uv.y - .5;
    float channel = stripe(mid,.24);
    vec3 light = vec3(0.);
    float glaze = 0.;
    if (PageLightA.x > 0. && part == 1) {
        float wave = routeWave(PageTimeA.x, .23+.74*arc,.19);
        float wake = smoothstep(.0,.083,PageTimeA.x) * (1.-smoothstep(.16,.40,PageTimeA.x));
        light += vec3(.69,.77,1.) * (wave+.56*wake) * PageLightA.x * (.35+.65*channel);
    }
    if (PageLightA.z > 0. && (part == 1 || part == 2)) {
        float wave = routeWave(PageTimeA.z, .34+.55*(1.-arc),.22);
        light += vec3(.61,.74,1.) * PageLightA.z * (.09+.76*wave) * (.68+.32*channel);
    }
    if (PageLightA.w > 0.) {
        // The swept trace closes towards the two genuine sockets, then remains on the contact pads.
        float wave = routeWave(PageTimeA.w, fixedPart ? .82+.16*uv.y : .75*arc,.21);
        float mask = fixedPart ? .63+.37*channel : (.36+.64*stripe(mid,.12)) *
            (1.-smoothstep(.48,1.40,az));
        light += vec3(.72,.61,1.) * PageLightA.w * mask * ((fixedPart ? .38 : .05)+.80*wave);
        if (fixedPart) glaze += PageLightA.w * (part == 3 ? .30 : .15);
    }
    if (PageLightB.z > 0. && fixedPart) {
        // A short two-stage recognition sweep across the actual housing and its adjoining arms.
        float y = part == 4 ? .08+.47*uv.y : .52+.45*uv.y;
        float wave = routeWave(PageTimeB.z,y,.23);
        float mask = .60+.40*(top ? stripe(abs(mid)-.19,.082) : channel);
        light += vec3(.75,.86,1.) * PageLightB.z * mask * ((part == 4 ? .47 : .28)+.77*wave);
        glaze += PageLightB.z * .38;
    }
    return mix(base,base*vec3(.79,.92,1.04),min(1.,glaze)) +
        light / (1. + .55*max(light.r,max(light.g,light.b)));
}

void main() {
    bool pending = Construction.x > 0. && part != 10 && part < 15 && Construction.x < (part >= 13 ? 6. : 5.);
    if (pending && frontier <= (part == 9 || part == 11 || (part == 12 && face < 19) ? .64 : 0.)) discard;
    vec3 relative = transpose(mat3(ModelViewMat)) * eye;
    float distanceToEye = Fade.z > .5 ? max(length(relative.xz), abs(relative.y)) : length(eye);
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, distanceToEye) * Mist.a : 0.;
    vec3 n = normalize(cross(dFdx(eye),dFdy(eye)));
    vec3 image = vec3(0.);
    vec3 color = part == 15 || part == 16 ? fieldColor() : plate(n,image);
    // A retiring section sheds its current only after its replacement has seated.
    if (part == 19 && frontier > 0.) {
        float q = smoothstep(0.,1.,frontier);
        color = mix(color,vec3(.065,.095,.17),q);
        color += vec3(.28,.80,1.10) * stripe(uv.x-q,.13) * (4.*q*(1.-q));
    }
    if (pending || (part == 17 && Construction.x < 6.)) {
        float lane = part == 17 ? uv.y : part == 12 && face >= 19 ? fract(uv.x) : clamp(uv.x,0.,1.);
        float ramp = smoothstep(.73,1.,frontier);
        float current = smoothstep(.0,.17,ramp*1.17-lane);
        vec3 cold = vec3(.092,.14,.21)+vec3(.29,.36,.46)*dot(color,vec3(.24,.55,.21));
        color = mix(cold,color,current);
        if (FixtureMotion.y > 0. && (part != 17 || Fleet.y > 0.)) {
            float latch = 1.-smoothstep(.018,.079,abs(frontier-.635));
            float seam = 1.-smoothstep(.0,.109,min(lane,1.-lane));
            float wave = 1.-smoothstep(.036,.19,abs(lane-ramp));
            color += vec3(1.,.54,.16)*seam*latch+vec3(.17,.86,1.21)*wave*(4.*ramp*(1.-ramp));
        }
    }
    if (Construction.x >= 6. && Construction.w > 0. && part == 1) {
        color += tuning()*(.35+.45*stripe(uv.y-.5,.16));
    }
    if (PulseSpectrum > .5 && !pending && (part == 1 || part == 12 || part == 13 || part == 14)) {
        // A stationary spectrum across successive tiles, without a pitch reset on the moving rotor.
        vec3 radial = normalize(eye - ModelViewMat[3].xyz);
        float key = dot(radial,TrackAxis);
        vec3 opal = mix(vec3(.09,.87,1.15),vec3(.84,.29,1.14),smoothstep(-.89,.62,key));
        opal = mix(opal,vec3(1.19,.65,.18),smoothstep(.61,1.,key));
        color = color*.59 + opal*(.41+.69*stripe(uv.y-.5,.17));
    }
    vec2 wet = part == 12 ? RainRing.zw : RainRing.xy;
    if (wet.y > 0. && part < 15 && (part < 5 || part == 12 || face < 7) && surfaceRoughness() < 1.) {
        vec3 radial = eye - ModelViewMat[3].xyz;
        vec3 up = ModelViewMat[1].xyz;
        vec2 p = vec2(dot(radial,TrackAxis),dot(radial,cross(TrackAxis,up)));
        // UVs on each rotor tile travel continuously through the 30-tick pitch wrap.
        if (part < 3 && face < 2) p = uv * (part == 0 ? vec2(11.6,10.) : part == 1 ? vec2(12.5,2.25) : vec2(2.8,2.));
        float exposure = 1.-shellImage(radial,up,.45,1.).r;
        // The top latitude band shelters the matching band below it.
        if (part == 12 && dot(radial,up) < 0.) exposure = 0.;
        color = rainFinish(color,p,dot(n,up),1.-abs(dot(n,normalize(eye))),exposure,image,wet);
    }
    if (part < 5 && dot(PageLightA,vec4(1.)) + PageLightB.z > 0.) color = routeContact(color);
    if (Fade.w > .5) {
        if (fog >= 1.) discard;
        fragColor = vec4(color, 1. - fog);
    } else {
        fragColor = vec4(mix(color, Mist.rgb, fog), 1.);
    }
}
