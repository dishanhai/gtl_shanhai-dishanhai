#version 150

uniform sampler2D Sampler0;
// Six low-resolution block sprites. The photosphere and corona are entirely procedural.
uniform vec4 Tile0, Tile1, Tile2, Tile3, Tile4, Tile5;
uniform mat4 ModelViewMat, Middle, Inner, Veil;
uniform float Phase, StarRadius;
// x: world / terminal / working terminal. y: real picked layer + 1, or zero.
uniform vec2 Observation;
// Fog start, end, shape (0 sphere / 1 cylinder), fade to the shader pack's own sky.
uniform vec4 Fade;
uniform vec4 Mist;

in vec2 uv;
in vec3 local;
in vec3 view;
in float edge;
flat in int layer;
flat in int material;
flat in float seed;
out vec4 fragColor;

vec3 tile(vec4 rect, vec2 p) {
    vec2 span = rect.zw - rect.xy;
    return textureGrad(Sampler0, rect.xy + span * clamp(fract(p), 0.032, 0.968),
                       dFdx(p) * span, dFdy(p) * span).rgb;
}

float strip(float d, float w, float aa) {
    return 1.0 - smoothstep(w - aa, w + aa, abs(d));
}

vec3 shell(vec3 n, vec3 dir) {
    float graze = 1.0 - abs(dot(dir, n));
    float light = dot(n, vec3(-0.36, 0.76, 0.54));
    float sun = max(0.0, light);
    float spec = pow(max(0.0, dot(reflect(-dir, n), vec3(-0.36, 0.76, 0.54))), 20.0);
    float angle = dot(local, vec3(.054, .037, -.047));
    bool terminal = Observation.x > .5;
    bool working = Observation.x > 1.5;
    float pulse = terminal ? 0. : 0.5 + 0.5 * cos(Phase * 30.0 + seed * 5.1 + angle);
    float aa = max(.002, .58 * fwidth(edge));
    vec2 p = abs(uv);
    if (material == 1) {
        // Moving openings cast a broad penumbra across the reflectors behind them.
        float radius = length(local);
        vec3 ray = local / radius;
        float direct = 1.;
        if (radius > 50.) direct *= smoothstep(-.31, .31, dot(ray, Veil[1].xyz));
        if (radius > 70.) direct *= smoothstep(-.23, .23, dot(ray, Inner[1].xyz));
        if (radius > 96.) direct *= smoothstep(-.16, .16, dot(ray, Middle[1].xyz));
        float core = clamp((StarRadius * 3.4) / radius, 0., 1.);
        float glint = pow(max(0., dot(reflect(mat3(ModelViewMat) * ray, n), dir)), 18.);
        vec3 mirror = tile(Tile1, uv * 3.0);
        float sweep = terminal ? 0. : pow(max(0.0, cos(angle + Phase * 8.0)), 10.0);
        float border = smoothstep(.90 - aa, .975 + aa, edge);
        float rim = strip(edge - .89, .012, aa);
        float exposure = .59 + .24 * core + .15 * direct + .075 * light - .20 * graze - .26 * border;
        vec3 silver = mirror * mix(vec3(.83,.91,1.11), vec3(1.04,.92,1.04), core) * exposure;
        vec3 violet = vec3(.31,.115,.44) * core * direct * (.10 + .66 * glint + .16 * sweep);
        return silver + violet + vec3(.23,.22,.26) * (spec + .48 * rim + .22 * sweep);
    }
    if (material == 7 || material == 2) {
        vec3 trim = tile(Tile2, vec2(uv.x * 3.0, uv.y * .96));
        float lip = strip(uv.y - .12, .047, max(.01, fwidth(uv.y)));
        float key = strip(uv.x - .5, .056, max(.01, fwidth(uv.x)));
        if (terminal && material == 7) return trim * (.46 + .78 * sun)
                + vec3(.35,.49,.73) * (.57 * lip + .82 * spec + .19 * graze) * (.34 + sun);
        if (material == 7) return trim * (.57 + sun * .62) + vec3(.065,.068,.12) * (lip + spec + graze);
        return trim * (.41 + light * .16 + .09 * key) + vec3(.24,.012,.036) * key * lip;
    }
    if (material == 4) {
        if (terminal) {
            // Phase is one revolution per 120 s, held at zero for reduced motion.
            float flow = working ? strip(fract(uv.x - Phase * 3.81972 + seed) - .5, .09, .068) : 0.;
            float joint = strip(min(uv.x, 1.-uv.x), .058, .032);
            return tile(Tile4, vec2(uv.x * 8., uv.y)) * (.51 + .19 * light)
                 + vec3(.41,.32,.68) * joint + vec3(.87,.76,1.) * flow;
        }
        float run = strip(fract(uv.x - Phase * 3.81972 + seed) - .5, .075, .085);
        return tile(Tile4, vec2(uv.x * 8., uv.y)) * (.53 + .18 * light + .18 * pulse)
             + vec3(.44,.19,.81) * (run + strip(min(uv.x, 1.-uv.x), .048, .032));
    }
    if (material == 8 || material == 3) {
        float r = length(uv);
        float arc = strip(r - .37, .045, aa);
        float pin = strip(r, .14, aa);
        vec3 hub = tile(Tile3, uv * .49 + .5) * (material == 8 ? 1.8 : .81 + .42 * sun);
        vec3 lamp = vec3(1., .065,.158) * (arc * (.4 + pulse * .4) + pin * (.77 + pulse * .23));
        if (material == 3) {
            float ribs = strip(p.y, .027, aa) * strip(p.x - .52, .26, aa);
            ribs += strip(p.x, .027, aa) * strip(p.y - .46, .14, aa);
            lamp += ribs * vec3(.96,.15,.22);
        }
        if (terminal) return hub * vec3(.46,.57,.85) + (working ? vec3(.72,.64,.96) : vec3(.31,.16,.24)) * lamp.r;
        return hub + lamp;
    }
    vec3 armor = tile(Tile0, uv * .48 + .5);
    float seam = strip(edge - .82, .014, aa) + strip(edge - .93, .008, aa);
    float face = .68 + sun * .53 + seed * .13 + spec * .52;
    vec3 metal = armor * face + vec3(.038,.045,.084) * (graze * graze + seam * .41);
    // Two independently inset windows, in plate coordinates, with subpixel coverage at distance.
    vec2 q = vec2(p.x, abs(p.y - .344));
    float w = max(.002, .58 * fwidth(uv.y));
    float d = max(q.x - .17, q.y - .026);
    float frame = 1.0 - smoothstep(.043 - w, .052 + w, d);
    float aperture = (1.0 - smoothstep(-w, w, d)) * min(1., .055 / w);
    float led = .84 + .16 * cos(uv.x * 111.);
    vec3 lamp = tile(Tile5, vec2(uv.x * 2.5 + .5, q.y * 10.0 + .42));
    float glow = exp(-max(d,0.) * 15.);
    return metal * (1.0 - .57 * frame) + vec3(.27,.006,.039) * glow * (.55 + .45 * pulse)
         + (vec3(.83,.046,.092) + lamp * vec3(.47,.36,.33)) * led * aperture * (.84 + .16 * pulse);
}

// Four corners of a lattice plane. Both planes use the same integer-space hash.
vec4 hashes(vec4 p) {
    p = fract(p * .1031);
    p *= p + 33.33;
    return fract((p + p) * p);
}

float field(vec3 p) {
    vec3 v = floor(p);
    vec3 f = fract(p);
    f = f * f * (3. - 2. * f);
    vec4 cell = dot(v, vec3(1., 59., 157.)) + vec4(0., 1., 59., 60.);
    vec4 h = mix(hashes(cell), hashes(cell + 157.), f.z);
    return mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
}

// Sample the actual sphere, so convection never stretches at the poles or wraps at a UV seam.
vec3 photosphere() {
    vec3 p = normalize(local);
    float mu = clamp(dot(mat3(ModelViewMat) * p, normalize(-view)), 0., 1.);
    float theta = Phase * 2. + p.y * p.y * .46;
    p.xz = mat2(cos(theta), sin(theta), -sin(theta), cos(theta)) * p.xz;
    vec3 flow = vec3(cos(Phase * 5.), sin(Phase * 7.), cos(Phase * 3.));
    vec3 q = p * 5.6;
    float broad = field(q + flow);
    float roll = field(q.yzx * 2.1 - flow.zxy + (broad - .5) * 2.5);
    float grain = field(q.zxy * 4.4 + flow.yzx + roll * 1.9);
    float heat = .49 * broad + .36 * roll + .15 * grain;
    // Fade fine convection before its cells get smaller than a screen pixel.
    float nearWeight = 1. - smoothstep(.28, 1.5, length(fwidth(q)) * 9.);
    float eddy = field(q * 9. + flow.yzx * 2. + vec3(roll, grain, broad) * 3.);
    heat += nearWeight * (eddy - .5) * .112;
    float arc = abs(roll - .52 + (grain - .5) * .22);
    float line = 1. - smoothstep(.018, .068 + .32 * fwidth(arc), arc);
    vec3 color = mix(vec3(.14,.016,.36), vec3(.68,.18,.97), smoothstep(.20,.54,heat));
    color = mix(color, vec3(1.,.88,1.), smoothstep(.48,.75,heat));
    color += vec3(.44,.37,.39) * line * (.42 + .58 * grain);
    float filament = 1. - smoothstep(.015,.068,abs(eddy + .27 * grain - .61));
    color += nearWeight * vec3(.26,.16,.21) * filament * (.25 + line);
    if (Observation.x > .5) {
        color = color * vec3(.95,.87,1.12) / (1. + .34 * color);
        color += vec3(.58,.49,.86) * pow(1. - mu, 2.1);
        if (Observation.y == float(layer + 1)) color = mix(color, vec3(.92,.96,1.), 1. - smoothstep(.23,.59,mu));
        return color;
    }
    return color + vec3(.79,.68,.97) * pow(1. - mu, 2.1);
}

vec3 corona() {
    vec2 p = uv * 3.5;
    // Distance from the sight line to the star, in stellar radii. The visible limb
    // projects beyond a flat disc at close range.
    float r = length(cross(normalize(view), ModelViewMat[3].xyz)) / StarRadius;
    if (length(p) > 3.5) return vec3(0.);
    float h = max(0., r - 1.);
    vec2 d = p / max(length(p), .001);
    float wind = field(vec3(d * 7. + h * 1.7, sin(Phase * 11.) - h * 2.5));
    float plume = field(vec3(d * 21. + wind * 3., cos(Phase * 9.) - h * 4.));
    float rays = exp(-h * (2.8 + 5. * (1. - wind))) * (.17 + .69 * plume);
    float haze = exp(-h * 1.95) * (.32 + .38 * wind);
    float flare = exp(-abs(p.y) * 25.) * .28 + exp(-abs(p.x) * 34.) * .12;
    return (vec3(.73,.40,.99) * rays + vec3(.47,.12,.89) * haze + vec3(.75,.53,1.) * flare)
         * (1. - smoothstep(1.35, 3.5, max(r, length(p))));
}

void main() {
    vec3 relative = transpose(mat3(ModelViewMat)) * view;
    float distanceToEye = Fade.z > .5 ? max(length(relative.xz), abs(relative.y)) : length(view);
    float fog = Fade.y > Fade.x ? smoothstep(Fade.x, Fade.y, distanceToEye) * Mist.a : 0.;
    if (material == 6) {
        fragColor = vec4(corona() * (1. - fog), 0.);
        if (Observation.x > .5) fragColor.rgb *= .64;
        return;
    }
    vec3 color = material == 5 ? photosphere() : shell(normalize(cross(dFdx(view), dFdy(view))), normalize(-view));
    if (Observation.x > .5) {
        if (material == 1) color *= vec3(.64,.77,.87);
        if (material == 0) {
            // Regrade the two existing red windows, retaining the alloy shading and sprite detail.
            float inlay = max(0., color.r - max(color.g, color.b));
            color *= vec3(1.08,1.22,1.36);
            color += inlay * (Observation.x > 1.5 ? vec3(-.39,.78,.94) : vec3(-.76,.02,.04));
        }
    }
    if (Fade.w > .5) {
        if (fog >= 1.) discard;
        fragColor = vec4(color, 1. - fog);
    } else {
        fragColor = vec4(mix(color, Mist.rgb, fog), 1.);
    }
    if (Observation.y == float(layer + 1) && layer < 5) {
        // Highlight only visible faces of the actual selected mesh. No overlay or extra depth pass.
        float accent = material == 4 ? .42 + .52 * strip(min(uv.x, 1. - uv.x), .12, .06)
                     : material == 7 ? .25 + .62 * strip(uv.y - .24,.15,.12)
                     : material == 2 ? .13 : .46 * smoothstep(.938,1.,edge);
        fragColor.rgb = mix(fragColor.rgb, vec3(.86,.93,1.), accent);
    }
}
