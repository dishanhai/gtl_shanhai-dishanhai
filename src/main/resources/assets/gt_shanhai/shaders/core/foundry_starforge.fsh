#version 150

#moj_import <fog.glsl>

uniform sampler2D DiffuseMap;
uniform sampler2D NormalMap;
uniform sampler2D SpecularMap;
uniform mat4 ModelViewMat;
uniform float Phase;
uniform float Working;
uniform float StarRadius;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 local;
in vec3 eyePosition;
in vec2 uv;
in vec4 tint;
in vec2 panel;
out vec4 fragColor;

const vec3 blue = vec3(.40, .72, 1.);
const vec3 frost = vec3(.73, .9, 1.);

// A signed tangent frame preserves the UV orientation on the rotated end caps and side plates.
mat3 panelFrame() {
    vec3 dx = dFdx(local), dy = dFdy(local);
    vec2 u = dFdx(uv), v = dFdy(uv);
    vec3 n = normalize(cross(dx, dy));
    float det = u.x * v.y - u.y * v.x;
    vec3 t = dx * v.y - dy * u.y;
    if (abs(det) < 1e-12 || dot(t,t) < 1e-18) return mat3(vec3(0.), vec3(0.), n);
    t = normalize(t) * sign(det);
    return mat3(t, cross(n, t) * sign(det), n);
}

// In chamber space the two armour leaves are centred at (+/-1.441, 1.65).
// Shape the crown and the two scarf joints in block units, independent of camera distance.
float armour(vec3 base, float pitch, inout vec2 slope, inout float rough) {
    vec2 q = vec2(abs(panel.x) - 1.441, panel.y - 1.65);
    float facing = dot(base, normalize(local));
    float plate = smoothstep(.85, .98, facing) * smoothstep(.84, .89, tint.r)
        * (1. - smoothstep(1.044, 1.07, abs(q.x))) * (1. - smoothstep(5.54, 5.58, abs(q.y)));
    float across = q.x * sign(panel.x);
    // A second patch of the source normal map fills one leaf without tiling. Evaluate
    // the gradients before branching and fade out before the detail becomes subpixel.
    vec2 detail = vec2(panel.x < 0. ? 288. : 672., 544.)
        + vec2(across, -q.y) * vec2(127./2.098, 639./11.098);
    vec2 detailUV = detail / 1024.;
    vec2 size = vec2(textureSize(NormalMap, 0));
    float detailPitch = max(length(dFdx(detailUV)*size), length(dFdy(detailUV)*size));
    float closeUp = plate * (1. - smoothstep(.65, 1.15, detailPitch));
    if (closeUp > 0.) {
        vec2 grain = 2. * textureLod(NormalMap, detailUV, 0.).ga - 1.;
        slope += .62 * closeUp * grain;
    }
    float width = max(.008, pitch * .64);
    float inset = max(0., min(1.05 - abs(q.x), 5.55 - abs(q.y)));
    float joint = abs(q.y + .32) - 3.73 - .38 * max(0., q.x - .22);
    float trench = 1. - smoothstep(.018, .039 + width, abs(joint));
    float lip = (1. - smoothstep(.038, .09 + width, abs(joint))) * (1. - trench);
    float contact = exp(-inset * 14.);
    float visibility = 1. - smoothstep(.038, .18, pitch);
    slope.x += plate * across * (.135 + .18*contact);
    slope.y -= plate * (.035*q.y + .24*lip*sign(q.y+.32)*sign(joint)*visibility);
    rough = mix(rough, .235, plate * lip * visibility);
    float seam = (trench*.57 + lip*.16) * (.32 + .68*visibility);
    float shoulder = 1. - .12*smoothstep(3.73, 3.82, abs(q.y + .32));
    return mix(1., (1. - seam) * (1. - .26*contact) * shoulder, plate);
}

// Side plates share the SIDE window, with +U along chamber Z and +V down the hull.
// Model the broad curvature and shadows of the straps and coupling collars in block
// space. These stay visible when their normal-map detail is smaller than one pixel.
float flank(inout vec2 slope, inout float rough) {
    float x = abs(panel.x);
    if (x < 3.06 || x > 3.45 || tint.r < .86 || tint.r > .94) return 1.;
    vec2 p = clamp((uv * 1024. - vec2(264.,678.)) / vec2(55.5,269.5), -1., 1.);
    float heel = step(3.3, x);
    float z = p.x * mix(.703, 1.157, heel);
    float collar = length(vec2(z, abs(panel.y + 3.91) - 1.07)) - .57;
    float brace = abs(abs(panel.y - 2.97) - 1.73) - .09;
    float contact = exp(-max(0., mix(brace, collar, heel)) * 7.5);
    float edge = max(abs(p.x), abs(p.y));
    float shoulder = smoothstep(.69, 1., edge);
    slope += p * (vec2(.24,.14) + vec2(.12,.055)*shoulder);
    rough = mix(rough, .34 + .115*contact, .67);
    return (.91 - .41*contact) * (1. - .18*shoulder);
}

// GGX distribution and correlated Smith visibility for the directional highlight.
float specular(vec3 n, vec3 v, vec3 l, float rough) {
    vec3 halfway = (v+l) * inversesqrt(max(1e-6, dot(v+l,v+l)));
    float nl = max(0., dot(n,l)), nv = max(.03, dot(n,v)), nh = max(0., dot(n,halfway));
    float a2 = rough*rough*rough*rough;
    float d = nh*nh*(a2 - 1.) + 1.;
    float visibility = nl*sqrt(nv*nv*(1.-a2)+a2) + nv*sqrt(nl*nl*(1.-a2)+a2);
    return nl*a2 / max(.00001, 6.2831853*d*d*visibility);
}

void main() {
    vec3 albedo = texture(DiffuseMap, uv).rgb;
    vec4 relief = texture(NormalMap, uv);
    vec2 finish = texture(SpecularMap, uv).ga;
    mat3 frame = panelFrame();
    float pitch = max(fwidth(panel.x), fwidth(panel.y));
    // Independent atlas windows have no shared mip chain. At high minification blend
    // toward each finish's average, keeping the geometry and four-bit lights intact.
    vec2 mapSize = vec2(textureSize(NormalMap, 0));
    float footprint = max(length(dFdx(uv)*mapSize), length(dFdy(uv)*mapSize));
    float lit = step(.03, tint.a);
    float hull = (1. - lit) * (1. - smoothstep(4., 12., footprint));
    float fine = mix(1. - smoothstep(.9, 4., footprint), 1., .24*hull);
    float detail = mix(1. - smoothstep(1.1, 6., footprint), 1., .37*hull);
    vec3 meanPaint = mix(vec3(.374,.377,.385), vec3(.38,.47,.63), lit);
    albedo = mix(meanPaint, albedo, detail);
    finish = mix(mix(vec2(.092,.377), vec2(.135,.465), lit), finish, detail);
    vec2 slope = (2.*relief.ga - 1.) * (1.80 * fine);
    float rough = clamp(.65 - .69*finish.y + .085*(1.-fine), .24, .66);
    float coverage = armour(frame[2], pitch, slope, rough);
    coverage *= flank(slope, rough);
    vec3 n = normalize(frame * vec3(slope, sqrt(max(.045, 1. - dot(slope,slope)))));
    vec3 v = normalize(transpose(mat3(ModelViewMat)) * -eyePosition);
    vec3 sun = normalize(-local);
    vec3 key = normalize(vec3(-.61, .77, -.41));
    vec3 r = reflect(-v,n);
    float nv = clamp(dot(n,v), 0., 1.);
    float rim = pow(1. - nv, 4.);
    float direct = max(dot(n,key), 0.);
    float stellar = smoothstep(-.63, .82, dot(n,sun));
    // A dark well receives little sky light. Leave the emissive material independent of this term.
    float cavity = smoothstep(.24, .91, tint.r);
    float sky = clamp(.53 + .47*n.y, 0., 1.);
    vec3 paint = max(vec3(.018), .37 + (albedo - .37)*1.36) * tint.rgb;
    vec3 metal = paint * (vec3(.31,.41,.58) + sky*vec3(.21,.25,.3)
        + direct*vec3(.56,.67,.75) + 1.23*stellar*blue);
    float strength = clamp(.08 + 3.95*finish.x, .13, .79);
    vec3 fresnel = mix(blue*strength, frost, rim);
    // Sample a broad sky reflection, a narrow polished band and the actual angular stellar disc.
    float elevation = dot(r, normalize(vec3(.36,1.,.12)));
    float skyBand = exp(-abs(elevation - .29) / (.06 + rough*.29));
    float line = exp(-abs(elevation + .24) / (.014 + rough*rough*.14));
    float cosRadius = sqrt(max(0., 1.-StarRadius*StarRadius/dot(local,local)));
    float disc = smoothstep(cosRadius - .57*rough, cosRadius + .57*rough, dot(r,sun));
    vec3 reflection = vec3(.105,.154,.209) + frost*(.59*skyBand + .67*line)
        + blue * (1.19*disc + .26*stellar);
    reflection += vec3(.97,.97,1.) * min(1.8, .76*specular(n,v,key,rough));
    metal += reflection * fresnel * (1.18 - .68*rough);
    metal *= coverage * mix(.38,1.,cavity);

    // The spine and the two retaining rails spill light only onto their immediate neighbours.
    float pulse = .5 + .5*cos(Phase*480. + local.y*.62);
    float flux = 1. + Working * (.20 + .54*pulse);
    float slot = length(vec2(panel.x, max(abs(panel.y-3.12)-3.025,0.)));
    float rail = abs(abs(panel.x)-2.832) + max(0.,abs(panel.y-.12)-6.625);
    float outward = smoothstep(.12,.92,-dot(frame[2],sun));
    metal += blue * outward * (.34*exp(-6.8*slot) + .145*exp(-8.*rail)) * flux;
    float glow = max(mix(.48*lit, relief.b, fine), tint.a);
    metal += (glow*vec3(.57,.76,.96) + Working*blue*(.021+.046*pulse)) * flux;
    // Soft-clip only the brightest metal glints, retaining the near-white axial lights.
    vec3 excess = max(metal - .8, 0.);
    metal = min(metal, .8) + .2*(1.-exp(-5.*excess));

    float gap = abs(length(cross(local, v)) / StarRadius - 1.);
    float distant = smoothstep(.5, 1.8, length(eyePosition) / StarRadius);
    float haze = exp(-gap * 11.) * distant;
    // Scattered light from the photosphere softens silhouettes at overview distance.
    float fill = distant * coverage * cavity * (1. - smoothstep(.37,.58,metal.g));
    metal += vec3(.077,.073,.068) * fill;
    metal = mix(metal, vec3(.57,.74,.95), .18 * distant * (1. - smoothstep(.2,.75, gap)));
    float behind = 1. - smoothstep(-.39, .02, dot(local, v) / StarRadius);
    metal = mix(metal, vec3(.78, .92, 1.04), .57 * haze);
    float scatter = behind * distant * (1. - smoothstep(.006, .171, gap));
    metal = mix(metal, vec3(1., 1.09, 1.17) - gap * vec3(2.6, 1.7, .6), scatter);
    fragColor = linear_fog(vec4(metal, 1.0), length(eyePosition), FogStart, FogEnd, FogColor);
}
