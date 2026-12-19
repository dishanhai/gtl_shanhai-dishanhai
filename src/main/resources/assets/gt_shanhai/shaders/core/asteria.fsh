#version 150

uniform sampler2D Atlas;
uniform vec4 Work;
uniform mat4 HitsA, HitsB;
uniform int Part;
in vec2 uv;
in vec3 point;
in vec3 view;
in vec3 sourcePoint;
flat in vec3 normal;
flat in int kind;
flat in float ao;
flat in vec3 tiles;
flat in float frontHeat;
out vec4 fragColor;

float saturate(float v) { return clamp(v,0.,1.); }

float falloff(vec3 delta, float range) {
    float v = max(0.,1.-dot(delta,delta)/(range*range));
    return v*v/(1.+.31*dot(delta,delta));
}

vec4 material(float tile, vec2 dx, vec2 dy) {
    vec2 cell = vec2(mod(tile,128.),floor(tile/128.));
    // Preserve the authored pixel grid up close. When a screen pixel covers many
    // texels, integrate four samples inside the tile, never the neighbouring CTM.
    vec2 lo = (cell + .03125)/128., hi = (cell + .96875)/128.;
    vec2 p = (cell + uv)/128.;
    if (max(dot(dx,dx), dot(dy,dy)) < .006)
        return textureLod(Atlas,clamp(p,lo,hi),0.);
    vec2 a = (dx + dy)/512., b = (dx - dy)/512.;
    return .25 * (textureLod(Atlas,clamp(p+a,lo,hi),0.) + textureLod(Atlas,clamp(p-a,lo,hi),0.)
                + textureLod(Atlas,clamp(p+b,lo,hi),0.) + textureLod(Atlas,clamp(p-b,lo,hi),0.));
}

void main() {
    if (Part >= 8) {
        vec2 offset = uv*2.-1.;
        float r2 = dot(offset,offset);
        float glow = (.78*exp(-9.*r2)+.22*exp(-3.5*r2))*(1.-smoothstep(.65,1.,r2));
        bool light = kind == 2 || kind == 30;
        vec3 hue = kind == 30 ? vec3(1.,.83,.69) : light ? vec3(.62,.73,1.) : vec3(.64,.36,1.);
        float outputLevel = light ? (kind == 2 ? .064 : .128) : .014+.076*Work.z;
        if (Part == 13 && !light) outputLevel = .085+.052*Work.z;
        if (Part == 10) outputLevel = .12*Work.w;
        fragColor = vec4(hue,glow*outputLevel*frontHeat*ao);
        return;
    }
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    vec4 surface = material(tiles.x, dx, dy);
    if (tiles.z > 0.) surface = mix(surface,material(tiles.y, dx, dy),tiles.z);
    vec3 albedo = pow(surface.rgb, vec3(2.2));
    vec3 eye = normalize(view);
    vec3 key = normalize(vec3(-100.,159.,66.)), rim = normalize(vec3(75.,63.,-136.));
    float a = saturate(dot(key,normal)), b = saturate(dot(rim,normal));
    vec3 ambient = vec3(.18,.175,.234) * (.77+.28*normal.y) + .105*saturate(dot(normal,eye));
    vec3 diffuse = 1.19*a*vec3(1.,.895,.82) + 1.57*b*vec3(.84,.82,1.) +
            vec3(.34,.325,.45)*saturate(dot(normal,vec3(.752,-.49,.425))) +
            vec3(.29,.24,.205)*saturate(dot(normal,vec3(-.74,-.44,-.45)));
    float glint = .21*pow(saturate(dot(normal,normalize(key+eye))),42.) +
            .36*pow(saturate(dot(normal,normalize(rim+eye))),35.);
    bool ceramic = kind == 23 || kind == 25;
    vec3 c = albedo * (ambient*ao*ao + diffuse*(.09+.91*ao*ao)) * (ceramic ? .78 : .94);
    float fresnel = pow(1.-saturate(dot(normal,eye)),3.);
    c += (glint + .005 + .034*fresnel) * ao * (Part == 3 ? .11 : ceramic ? .52 : .76) * (.39+.61*surface.b);
    float power = Work.z;
    if (Part == 3) {
        bool gem = kind == 1 || kind == 3 || kind == 28;
        float vein = kind == 17 ? 2.1 : gem || kind == 16 ? .54 : .0;
        float heat = power * frontHeat;
        c += albedo * ((.18 + vein*.24)*ao + vein * power);
        c += vec3(1.,.285,.049) * (heat*heat) * (.14+vein*.76);
        for (int i=0; i<8; i++) {
            vec4 hit = i<4 ? HitsA[i] : HitsB[i-4];
            vec3 delta = point - hit.xyz;
            float hot = falloff(delta,6.5)*hit.w;
            c += vec3(1.,.31,.055)*hot*(.16+albedo)*(5.2+vein);
            c += vec3(1.,.76,.48)*hot*hot*1.7;
        }
    } else {
        float emission = 0.;
        if (kind == 2 || kind == 30) emission = kind == 2 ? .96 : 2.3;
        if (kind == 10 || kind == 15 || kind == 18) emission = (Part == 5 ? .82 : .21) + 1.25*power;
        if (kind == 9 || kind == 12 || kind == 13 || kind == 14 || kind == 8) emission = .14+.37*power;
        c += albedo*emission;
        if (Part == 0 || Part == 2) {
            // Light the two intake throats in ring-local coordinates as their lenses rise.
            vec3 q = sourcePoint;
            float r = min(length(q.xz-vec2(-15.,98.)),length(q.xz-vec2(62.,77.)));
            float glow = exp(-.018*r*r)*smoothstep(5.,12.,q.y);
            c += (.13+albedo)*vec3(.58,.26,1.)*Work.w*glow;
        }
        if (Part == 4) c += vec3(.055,.021,.19)*Work.w + vec3(.16,.175,.20)*fresnel;
        if (Part == 5) {
            vec3 rel = vec3(abs(point.x),point.yz);
            float core = falloff(rel - vec3(0.,clamp(rel.y,-4.,0.),147.62),6.6);
            float task = falloff(rel - vec3(min(rel.x,2.),-9.,143.55),5.4);
            float pier = falloff(rel - vec3(5.,clamp(rel.y,-13.,-9.),144.55),4.);
            float sill = falloff(rel - vec3(clamp(rel.x,7.,17.),0.,143.-.21*rel.x),4.6);
            vec3 pool = vec3(.62,.31,1.)*((1.05+.8*power)*core+.50*pier);
            pool += vec3(.70,.79,1.)*(.63*task+.37*sill);
            c += pool*(.135+albedo)*(.42+.58*ao);
            if (point.y < -7. && abs(point.x) < 9.) {
                vec3 delta = point - clamp(point,vec3(-4.5,-13.5,142.5),vec3(4.5,-13.5,150.5));
                c += (.22+albedo)*vec3(.235,.14,.53)*max(.40,normal.y)/(1.+.49*dot(delta,delta));
            }
            if (point.y > -2.5 && point.y < 3. && abs(point.x)>4.6 && abs(point.x)<18.5 && point.z<141.8)
                c += albedo*vec3(.48,.63,.86);
        }
        if (Part == 6) c += vec3(.12,.23,.39)*max(0.,.82+.29*point.y+.16*sin(point.x*1.9+point.y));
    }
    fragColor = vec4(pow(max(c,vec3(0.))/(1.+.55*c),vec3(.4545)),Part == 4 || Part == 6 ? surface.a : 1.);
}
