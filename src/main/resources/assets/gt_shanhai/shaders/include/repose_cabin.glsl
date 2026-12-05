const vec3 warmLamp = vec3(1.0, .56, .26);

CabinMaterial reposeMaterial(int id) {
    if (id == 1) return CabinMaterial(vec3(.040,.055,.068),.24,.68,.08,.44,0.0);
    if (id == 2) return CabinMaterial(vec3(.66,.60,.44),.04,.35,.02,.24,0.0);
    if (id == 3) return CabinMaterial(vec3(.097,.236,.245),.08,.28,.08,.75,0.0);
    if (id == 4) return CabinMaterial(vec3(.34,.105,.040),.0,.82,.30,.17,0.0);
    if (id == 5) return CabinMaterial(vec3(.22,.081,.032),.03,.67,.62,.24,0.0);
    if (id == 6) return CabinMaterial(vec3(.071,.259,.065),.0,.58,.16,.32,0.0);
    if (id == 7) return CabinMaterial(vec3(1.32,.68,.265),.02,.34,.04,.20,1.0);
    if (id == 8) return CabinMaterial(vec3(.040,.155,.145),.0,.78,.34,.17,0.0);
    if (id == 9) return CabinMaterial(vec3(.052,.088,.101),.0,.90,.39,.14,0.0);
    if (id == 12) return CabinMaterial(vec3(.42,.226,.093),.72,.40,.49,.50,0.0);
    if (id == 13) return CabinMaterial(vec3(.059,.042,.023),.0,.93,.04,.09,0.0);
    if (id == 14) return CabinMaterial(vec3(.32,.19,.069),.06,.25,.04,.48,.24);
    return CabinMaterial(vec3(.146,.196,.228),.81,.35,.81,.65,0.0);
}

float reposeWave(float phase) {
    return sin(phase) * (1.0 - smoothstep(.35, 2.8, fwidth(phase)));
}

float reposeContact(vec2 p, vec2 center, vec2 reach) {
    vec2 d = (p - center) / reach;
    return exp(-dot(d,d) * 2.25);
}

vec3 reposeGloss(CabinMaterial material, vec3 n, vec3 view, vec3 axis, vec3 l) {
    vec3 reflected = reflect(-view,n);
    vec3 halfRay = normalize(view + l);
    float fresnel = pow(1.0-max(0.0,dot(n,view)),4.0);
    vec3 f0 = mix(vec3(.036),material.base,material.metalness);
    float spread = exp(-abs(dot(reflected-l,axis)) * (5.0-3.7*material.brush));
    float lobe = pow(max(0.0,dot(n,halfRay)),mix(61.0,6.0,material.roughness)) * spread;
    return (f0 + (1.0-f0)*fresnel*.20) * lobe * max(0.0,dot(n,l));
}

vec4 reposeFurniture() {
    vec3 p = structurePosition;
    vec3 view = normalize(ReposeEye - p);
    vec3 geometric = normalize(cross(dFdx(p), dFdy(p)));
    vec3 n = dot(reposeNormal,reposeNormal) > .01 ? normalize(reposeNormal) : geometric;
    if (dot(n,view) < 0.0) n = -n;
    int id = structurePart;
    float lamps = Repose.y;
    float rim = pow(1.0-clamp(dot(n,view),0.0,1.0),2.0);
    float highlighted = float(reposeObject != 0 && int(ReposeHover) == reposeObject);
    if (id == 10) {
        float sill = exp(-abs(p.y - 1.07)*14.0) + .40*exp(-abs(p.y - 3.35)*8.0);
        float glass = .014 + .095*sill*lamps + rim*.025 + highlighted*rim*.18;
        return vec4(mix(vec3(.075,.124,.17),warmLamp,sill*.60) * glass,glass);
    }
    if (id == 11) {
        ivec2 extent = textureSize(Plaques,0);
        vec2 atlas = structureLocal.xy * vec2(extent) - .5;
        ivec2 lo = clamp(ivec2(floor(atlas)),ivec2(0),extent-1);
        ivec2 hi = min(lo+1,extent-1);
        vec2 t = fract(atlas);
        vec4 mark = mix(mix(texelFetch(Plaques,lo,0),texelFetch(Plaques,ivec2(hi.x,lo.y),0),t.x),
                        mix(texelFetch(Plaques,ivec2(lo.x,hi.y),0),texelFetch(Plaques,hi,0),t.x),t.y);
        if (mark.a < .32) discard;
        return vec4(pow(mark.rgb,vec3(2.2)) * (.43 + .19*lamps), 1.0);
    }
    if (id == 14 && ReposeLight.w < p.y - 1.15) discard;

    CabinMaterial material = reposeMaterial(id);
    float grain = 0.0;
    vec2 surface = vec2(p.x+p.z*.41,p.y+p.z*.77);
    if (Scene.z >= 1.0) {
        if (id == 4 || id == 8 || id == 9)
            grain = .055 * reposeWave(surface.x * 390.0) * reposeWave(surface.y * 445.0);
        else if (id == 5)
            grain = .046 * reposeWave(surface.y*128.0 + sin(surface.x*9.0)*1.8)
                  + .026 * reposeWave(surface.y*57.0 + sin(surface.x*3.9)*2.4);
        else if (material.brush > .35)
            grain = .044 * reposeWave(surface.y * 320.0 + p.x * 18.0);
    }
    material.base *= 1.0 + grain;
    vec3 axis = abs(n.y) > .96 ? vec3(1.0,0.0,0.0) : normalize(cross(n,vec3(0.0,1.0,0.0)));
    n = normalize(n + axis * grain * .24);

    float deck = 1.0 - smoothstep(.025,.18,p.y);
    float wall = smoothstep(3.91,4.77,abs(p.x));
    float contact = 0.0;
    if (deck > .002) {
        vec2 q = p.xz;
        contact = max(reposeContact(q,vec2(-2.50,.49),vec2(.86,1.81)),
                      reposeContact(q,vec2(-2.70,1.92),vec2(.84,1.26)));
        contact = max(contact,reposeContact(q,vec2(.98,1.86),vec2(.77,.71)));
        contact = max(contact,reposeContact(q,vec2(-.50,1.11),vec2(1.04,.58)));
        contact = max(contact,reposeContact(q,vec2(2.80,3.60),vec2(.77,.92)));
        contact = max(contact,reposeContact(q,vec2(-3.58,2.58),vec2(.74,.75)));
    }
    float ao = (1.0 - .68 * contact * deck) * (1.0 - .31 * wall * deck);
    vec3 skyTint = atmosphericLight();
    vec3 key = normalize(ReposeKey);
    vec3 neutral = mix(vec3(.44,.62,.80),skyTint,.37);
    float window = (.34 + .66*smoothstep(-3.4,6.7,p.z)) * clamp(WindowLight.z,.0,1.55);
    float skyDiffuse = max(0.0,dot(n,key));
    vec3 ambient = neutral * ReposeLight.x * (.38 + .62*max(n.y,0.0));
    ambient += vec3(.15,.074,.034) * lamps * max(-n.y,0.0);
    vec3 sconce = mix(vec3(1.0,.79,.54),warmLamp,ReposeLight.z);
    float trough = exp(-abs(3.60-p.y)*2.40) * exp(-abs(abs(p.x) - 4.49)*.89);
    float vault = exp(-abs(abs(p.x)-2.59)*2.70 - abs(p.y-3.93)*5.30);
    float sill = exp(-abs(p.y-1.07)*3.52 - abs(p.z-6.67)*1.69);
    float down = .12 + .52*max(n.y,0.0) + .17*abs(n.x);
    vec3 bounced = sconce * lamps * (down*.23 + trough*.98 + vault*.84 + sill*.54);
    vec3 table = vec3(-.67,.98,1.16) - p;
    float tableGlow = max(.05,dot(n,normalize(table))) / (1.0 + 4.8*dot(table,table));
    vec3 counter = vec3(3.81,1.83,1.21) - p;
    float counterGlow = max(.05,dot(n,normalize(counter))) / (1.0 + 5.6*dot(counter,counter));
    vec3 cabinet = vec3(-3.64,1.68,3.81) - p;
    float cabinetGlow = max(.11,dot(n,normalize(cabinet))) / (1.0 + 3.7*dot(cabinet,cabinet));
    bounced += sconce * ReposeLight.y * (tableGlow * 2.25 + counterGlow * 1.72 + cabinetGlow*.83);
    if (id == 6) bounced += vec3(.43,.67,.16) * max(0.0,dot(-n,key)) * window*.38;
    if (id == 3) bounced *= .80 + rim*.60;

    float glassDiffuse = max(0.0, dot(n, normalize(vec3(key.x,.43,key.z))));
    vec3 color = material.base * (ambient + bounced + skyTint * window * (skyDiffuse*.67 + glassDiffuse*.18)) * ao;
    color += reposeGloss(material,n,view,axis,key) * skyTint * window * .56;
    color += reposeGloss(material,n,view,axis,normalize(table)) * sconce * ReposeLight.y * tableGlow;
    color += material.base * material.emission * mix(lamps,ReposeLight.y,.38) * 1.75;
    color += highlighted * sconce * (.013 + .20*rim*rim);
    if (id == 9) {
        float rug = length((p.xz-vec2(-.44,1.03))/vec2(3.05,2.68));
        float edge = exp(-abs(rug-.956)*190.0) * (1.0 - smoothstep(.007,.02,fwidth(rug)));
        color += ReposeLight.x * edge * vec3(.055,.062,.058) * ao;
    }
    if (id == 0 && deck > .92) {
        vec2 joint = abs(fract((p.xz+vec2(0.0,.25))/vec2(1.45,1.76) + .5) - .5);
        vec2 seam = 1.0 - smoothstep(vec2(.001),vec2(.006) + fwidth(joint),joint);
        color *= 1.0 - max(seam.x,seam.y)*.20;
    }
    return vec4(color,1.0);
}
