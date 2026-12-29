#version 150

#moj_import <fog.glsl>

uniform float Phase;
uniform float Working;
uniform float Temper;
uniform int Sockets;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in vec3 local;
in vec3 eyePosition;
in vec2 uv;
in vec4 alloy;
out vec4 fragColor;

float segment(vec2 p, vec2 a, vec2 b) {
    vec2 v = b - a;
    return length(p - a - v * clamp(dot(p - a, v) / dot(v, v), 0.0, 1.0));
}

// Engraved couplers. Three bits come from each installed GT part, independently of slot order.
vec3 socketFace(vec2 p, int kind, float aa) {
    vec3 dye = vec3(.32, .43, .54);
    float d = max(abs(p.x) - .46, abs(p.y));
    if (kind == 1 || kind == 2) {
        dye = kind == 1 ? vec3(.28, .96, .79) : vec3(1., .62, .23);
        if (kind == 2) p.y = -p.y;
        d = min(segment(p, vec2(0., .54), vec2(0., -.19)),
                segment(vec2(abs(p.x), p.y), vec2(.32,.09), vec2(0., -.24)));
        d = min(d, segment(p, vec2(-.47,-.49), vec2(.47,-.49)));
    } else if (kind == 3) {
        dye = vec3(.21, .71, 1.);
        d = p.y < -.12 ? abs(length(p + vec2(0.,.12)) - .36) :
                segment(vec2(abs(p.x), p.y), vec2(.36,-.12), vec2(0., .53));
    } else if (kind == 4) {
        dye = vec3(1., .81, .19);
        d = min(segment(p, vec2(.15,.52), vec2(-.26,0.)), segment(p, vec2(-.26,0.), vec2(.26,0.)));
        d = min(d, segment(p, vec2(.26,0.), vec2(-.15,-.52)));
    } else if (kind == 5) {
        dye = vec3(.87, .78, 1.);
        d = segment(p, vec2(-.39,-.42), vec2(.14,.11));
        d = min(d, max(abs(length(p - vec2(.18,.17)) - .285), min(p.x-.11,p.y-.12)));
    }
    float radius = length(p);
    float border = abs(radius - .832);
    float ink = 1. - smoothstep(.047, .089 + aa, min(d, border));
    // Recessed enamel behind a machined lip. The GT role remains visible in the centre.
    float collar = smoothstep(.86,.915,radius);
    float chamfer = collar * (1.-smoothstep(.95,1.,radius));
    float sweep = pow(clamp(.51 + .42*p.y - .28*p.x,0.,1.), 3.);
    vec3 enamel = vec3(.023,.045,.072) + vec3(.054,.086,.13) * sweep;
    enamel *= 1. - .54*smoothstep(.57,.8,radius);
    enamel += chamfer * (vec3(.075,.106,.16) + vec3(.46,.59,.71)*sweep);
    return enamel + dye * (ink + .15*exp(-6.*d) + .21*exp(-11.*border));
}

vec3 metal(vec3 n, vec3 v, vec3 sun, float fresnel, float footprint, float rim) {
    vec3 key = normalize(vec3(-.47,.79,-.52));
    float sky = .5 + .5*n.y;
    float direct = max(0.,dot(n,key));
    float bounce = max(0.,dot(n,sun));
    vec3 r = reflect(-v,n);
    float steel = smoothstep(.12,.59,alloy.r);
    vec3 irradiance = vec3(.23,.27,.36) + vec3(.26,.30,.35)*sky + vec3(.66,.61,.56)*direct;
    irradiance += vec3(.28,.63,1.03)*bounce;
    float glint = pow(max(0.,dot(r,key)),34.);
    float flank = pow(max(0.,dot(r,normalize(vec3(.6,-.19,.78)))),12.);
    float lightDisc = smoothstep(.28,.8,dot(r,sun));
    float ribbon = exp(-abs(r.y-.23)*22.) + .47*exp(-abs(r.y+.58)*35.);
    vec3 reflection = glint*vec3(1.,.95,.82) + flank*vec3(.52,.27,.12);
    reflection += vec3(.26,.55,.94) * (.74*lightDisc + .22*ribbon + fresnel);
    // Fade the brushed finish before individual grooves become subpixel.
    float brush = sin(uv.y*461. + 2.8*sin(uv.x*9.)) * (1.-smoothstep(.001,.008,footprint));
    float polish = .87 + .056*brush + .115*uv.y + .052*sin(uv.x*3.14159);
    vec3 body = alloy.rgb * irradiance * polish;
    float dial = length(vec2(local.x-round(local.x),local.y+45.));
    float contact = exp(-abs(dial-.394)*21.) * smoothstep(13.17,13.30,-local.z)
        * (1.-smoothstep(13.39,13.435,-local.z)) * (1.-smoothstep(5.33,5.55,abs(local.x)));
    float stripe = exp(-abs(dot(r,normalize(vec3(.42,.91,.12))) - .23)*8.);
    reflection += vec3(.36,.49,.65)*stripe;
    body += reflection * (.067 + .48*steel + .24*fresnel);
    body *= 1. - .41*contact;
    body += (.026+.15*steel)*rim*vec3(.71,.85,1.);
    return body;
}

void main() {
    vec3 dx = dFdx(local), dy = dFdy(local);
    vec3 n = normalize(cross(dx,dy));
    vec3 ex = dFdx(eyePosition), ey = dFdy(eyePosition);
    vec3 en = normalize(cross(ex,ey));
    vec3 eye = normalize(-eyePosition);
    float fresnel = pow(1. - clamp(dot(eye,en),0.,1.), 3.);
    vec3 sun = length(local) < 3. ? vec3(0.,.99,.14) : normalize(-local);
    vec2 delta = fwidth(uv);
    float footprint = max(delta.x,delta.y);
    vec2 edge = min(uv, 1.-uv) - .02;
    float rim = (1. - smoothstep(.0,.017 + footprint,min(edge.x,edge.y))) * (1. - smoothstep(.025,.24,footprint));
    vec3 color;
    if (alloy.a > .54 && alloy.a < .73 && local.z < -13.3 && abs(local.y + 45.) < .4) {
        float x = round(local.x);
        int slot = int(x) + (x < 0. ? 5 : 4);
        vec2 face = (local.xy - vec2(x, -45.)) / .293;
        color = socketFace(face, (Sockets >> (3*slot)) & 7, min(.2, length(dx+dy)*2.));
    } else if (alloy.a > .03) {
        float wave = .5+.5*cos(local.y*.83 + local.x*.19 - Phase*600.);
        float flux = 1. + Working*(.17 + .42*wave);
        color = alloy.rgb * (.68 + alloy.a*.56) * flux;
        color += pow(alloy.a,4.) * vec3(.11,.19,.27) * Working;
        if (Temper > 0.) color = mix(color, vec3(.28,.35,.43) + alloy.rgb*.21, Temper);
    } else {
        // Transform the view ray into this surface's tangent frame for view-dependent highlights.
        vec3 tangent = normalize(dx);
        vec3 screenTangent = normalize(ex);
        vec3 view = tangent*dot(eye,screenTangent) + cross(n,tangent)*dot(eye,cross(en,screenTangent)) + n*dot(eye,en);
        color = metal(n, view, sun, fresnel, footprint, rim);
        if (Working > 0. && local.y < -39.) {
            float heat = max(0., 1.-length((local-vec3(0.,-43.66,-7.))*vec3(.18,.29,.24)));
            color += vec3(.52,.118,.022)*heat*heat;
        }
    }
    fragColor = linear_fog(vec4(color,1.),length(eyePosition),FogStart,FogEnd,FogColor);
}
