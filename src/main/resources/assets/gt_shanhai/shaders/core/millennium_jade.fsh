#version 150

in vec2 uv;
out vec4 fragColor;
// Motif, phase of a 4.8 s cycle, Jade opacity, motion enabled.
uniform vec4 Plate;

const float TAU = 6.28318531;
const vec3 paper = vec3(.984, .915, .78);
const vec3 gold = vec3(.95, .743, .427);
const vec3 clay = vec3(.93, .554, .346);
const vec3 sky = vec3(.566, .756, .839);
const vec3 lilac = vec3(.722, .657, .873);
const vec3 mint = vec3(.516, .805, .763);
const vec3 navy = vec3(.055, .106, .173);
vec4 ink = vec4(0.);
float feather;

void paint(float distanceToInk, vec3 pigment) {
    float coverage = 1. - smoothstep(-feather, feather, distanceToInk);
    ink = mix(ink, vec4(pigment, 1.), coverage);
}

vec2 turn(vec2 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c,s,-s,c) * p;
}

// Signed distance to a gently bowed stroke. The nib widens on the downstroke.
float pen(vec2 p, vec2 a, vec2 b, float width, float bow) {
    vec2 axis = b - a;
    float len = length(axis);
    vec2 dir = axis / len;
    vec2 local = vec2(dot(p - a, dir), dot(p - a, vec2(-dir.y, dir.x)));
    float t = clamp(local.x / len, 0., 1.);
    float pressure = t * (1. - t) * 4.;
    local -= vec2(len * t, pressure * bow);
    return length(local) - width * (.345 + .12 * pressure - .055 * t);
}

void stroke(vec2 p, float x, float y, float u, float v, float width, float bow) {
    paint(pen(p, vec2(x,y), vec2(u,v), width, bow), paper);
}

float oval(vec2 p, vec2 r) {
    float k = length(p / r);
    return k * (k - 1.) / max(.0001, length(p / (r * r)));
}

float box(vec2 p, vec2 size, float rounding) {
    vec2 q = abs(p) - size + rounding;
    return length(max(q, vec2(0.))) + min(max(q.x, q.y), 0.) - rounding;
}

void spark(vec2 p, float r, vec3 color) {
    if (r < .1) return;
    p.x += p.y * .09;
    p = abs(p) * vec2(1.15, 1.);
    paint((sqrt(p.x + .12) + sqrt(p.y + .12) - sqrt(r) - .29) * max(1.,sqrt(r)), color);
}

float lift(float t, float lag) {
    return smoothstep(lag, lag + .31, t) * (1. - smoothstep(lag + .34, lag + .76, t));
}

void controller(vec2 p, float phase, float wave) {
    vec2 q = p - vec2(60,50);
    float angle = TAU * (phase + .38) + .23 * wave;
    vec2 moon = vec2(48. * cos(angle), 13. * sin(angle));
    q.y += .42 * q.x;
    float ring = abs(oval(q,vec2(48,13)));
    float satellite = length(q - moon);
    if (q.y < 0.) paint(ring - 1.32, paper);
    if (moon.y < 0.) paint(satellite - 5., paper);
    vec2 sun = p - vec2(60,50);
    float disk = oval(sun,vec2(31,32));
    paint(disk, gold);
    paint(max(disk, -oval(sun + vec2(5,6), vec2(31,31))), vec3(.85,.535,.29));
    paint(max(abs(disk + 4.) - 1., sun.x + sun.y + 21.), paper);
    paint(pen(p,vec2(38,41),vec2(50,29),4.,-2.),navy);
    paint(pen(p,vec2(41,50),vec2(47,42),3.,-.7),navy);
    if (q.y >= 0.) {
        paint(ring - 3.7, navy);
        paint(ring - 1.6, paper);
    }
    if (moon.y >= 0.) {
        paint(satellite - 7., navy);
        paint(satellite - 5.2, paper);
    }
    spark(p - vec2(24,21), 10. + wave, paper);
    spark(p - vec2(97,74), 7. - wave, paper);
    paint(length(p - vec2(106,65)) - 1.6, gold);
}

void armor(vec2 p, float a, float b) {
    vec2 q = p - vec2(60, 66);
    q.y += .04 * q.x;
    for (int i = 0; i < 3; ++i) {
        float shift = i == 0 ? 0. : (i == 1 ? 18. + 3. * a : 35. + 6. * b);
        vec2 v = vec2(abs(q.x), q.y + shift);
        if (i == 2) {
            float lozenge = (v.x * .41 + abs(v.y)) - 16.;
            paint(lozenge, lilac);
            paint(abs(lozenge) - 1.55, paper);
            paint(pen(q + vec2(0,shift), vec2(-24,0), vec2(-7,-7), 3., -.7),navy);
            paint(length(q + vec2(-19,shift-1.)) - 2.1, paper);
        } else {
            paint(pen(v,vec2(0,16),vec2(40,0),5.3,.7),paper);
            paint(pen(v,vec2(0,21),vec2(39,5),3.7,.55),lilac);
            stroke(v,39,5,40,0,3.6,.1);
        }
    }
}

void rim(vec2 p, float a, float b) {
    vec2 q = p - vec2(60,50);
    vec2 v = abs(q);
    stroke(v,4,36,36,18,5.4,-.6);
    stroke(v,36,18,37,4,5.,-.2);
    paint(pen(v,vec2(4,29),vec2(30,14),2.9,-.4),sky);
    paint(length(vec2(q.x,v.y-34.))-4.1,gold);
    v.x -= 5. * (q.x < 0. ? a : b);
    paint(box(vec2(v.x-36.,q.y),vec2(11,12),2.),sky);
    paint(pen(vec2(v.x,q.y),vec2(20,0),vec2(37,1),4.,-.4),navy);
    paint(length(vec2(v.x-38.,q.y))-3.3,navy);
    paint(length(vec2(v.x-38.,q.y))-1.65,paper);
}

void mirrorPlate(vec2 p, float t) {
    vec2 q = turn(p - vec2(59, 48), .38);
    float bowl = max(oval(q, vec2(42, 29)), 6. - q.y - q.x*q.x*.004);
    stroke(p,60,76,65,86,5.,-.6);
    stroke(p,44,87,82,86,4.6,-.5);
    paint(bowl, sky);
    paint(abs(bowl)-1.65,paper);
    paint(pen(q,vec2(-31,11),vec2(29,11),2.6,12.),navy);
    float sweep = smoothstep(0., .68, t);
    vec2 ray = q - vec2(25. * sweep - 12., 15.);
    float glint = sin(sweep * 3.14159);
    if (glint > .05) {
        paint(pen(ray,vec2(-7,2),vec2(1,-4),5.*glint,-.2),paper);
        paint(pen(ray,vec2(1,3),vec2(7,-2),3.*glint,-.5),paper);
    }
    spark(p - vec2(50,26), 17. + 4. * lift(t,.14), gold);
    spark(p - vec2(73,31), 6., paper);
}

void beacons(vec2 p, float t) {
    stroke(p,27,80,91,78,5.,.45);
    vec2 q = p - vec2(60,40);
    float beat = lift(t, q.x < 0. ? 0. : .215);
    q.x = abs(q.x) - 23.;
    stroke(q,0,38,0,11,5.5,-.45);
    stroke(q,-9,16,10,16,4.,.25);
    stroke(q,-7,33,7,33,3.6,-.35);
    paint(length(q) - 11.5 - beat, mix(clay, gold, beat));
    paint(max(abs(length(q)-12.2-beat)-1.25,q.y-2.),paper);
    paint(length(q + vec2(2,2)) - 3.8, paper);
    vec2 rays = q / (1. + .11 * beat);
    stroke(rays,-8,-18,-14,-25,4.5,-.2);
    stroke(rays,7,-20,10,-29,4.5,.4);
    stroke(rays,19,-8,27,-13,4.7,.4);
}

void hub(vec2 p, float a, float b) {
    vec2 q = p - vec2(60,53);
    vec2 spoke = turn(q, .115 * a);
    vec2 end = vec2(0,-40);
    for (int i = 0; i < 5; ++i) {
        vec2 next = turn(end, TAU / 5.);
        paint(pen(q,end,next,5.,.65),paper);
        paint(pen(spoke,vec2(0),end,3.8,-.76),paper);
        paint(length(q - end) - 4.1,gold);
        paint(length(q - end) - 1.8,navy);
        end = next;
    }
    paint(length(q) - 16., navy);
    paint(abs(length(q) - 15.2) - 1.2, lilac);
    paint(length(q) - 12. - b, lilac);
    paint(length(q) - 4.6, navy);
}

void lattice(vec2 p, float wave) {
    vec2 q = turn(p - vec2(60,50), .04 * wave);
    vec2 v = abs(q);
    stroke(v,0,39,35,20,4.8,.55);
    stroke(v,35,20,36,0,4.7,.25);
    stroke(v,0,39,0,21,4.2,.3);
    stroke(v,35,20,17,10,4.1,.15);
    paint(pen(v,vec2(0,38),vec2(35,0),2.7,.6),lilac);
    paint(length(v-vec2(35,20))-3.3,gold);
    spark(turn(q, -.14 * wave), 23. + 2.*wave,lilac);
}

void core(vec2 p, float wave, float a, float b) {
    vec2 q = p - vec2(60,50);
    float disk = oval(q,vec2(35,36));
    paint(disk,clay);
    paint(max(disk, -oval(q+vec2(4,6),vec2(34,35))),vec3(.80,.39,.22));
    paint(max(abs(disk+4.)-1.1,q.x+q.y+22.),gold);
    vec2 v = turn(q, .12 * wave);
    paint(pen(v,vec2(-26,-8),vec2(-14,-22),4.6,-2.),navy);
    paint(pen(v,vec2(-23,1),vec2(-16,-6),3.4,-.6),navy);
    paint(pen(v,vec2(17,24),vec2(27,10),4.,1.8),navy);
    spark((q - vec2(3,-1)) * vec2(1. + .10*b,1. - .14*a), 24., paper);
    spark(q-vec2(35,-27),7.+1.4*b,gold);
    spark(q+vec2(34,-24),5.-a,paper);
}

void corona(vec2 p, float wave, float t) {
    vec2 q = p - vec2(60,50);
    paint(abs(oval(q, vec2(25,26))) - 2.1, paper);
    paint(max(abs(length(q)-20.)-1.3,q.x+q.y+5.),gold);
    spark(q-vec2(16,19),8.+wave,gold);
    vec2 v = turn(q, .09 * wave);
    vec2 ray = vec2(1,0);
    for (int i = 0; i < 10; ++i) {
        float amount = lift(t, .024 * mod(float(i), 5.));
        float reach = 42. + 4. * amount + 1.5 * cos(float(i));
        paint(pen(v,34.*ray,reach*ray,5.,.4), i % 2 == 0 ? gold : paper);
        ray = turn(ray,TAU*.1);
    }
}

void doors(vec2 p, float a, float b) {
    vec2 q = turn(p - vec2(60,50),.024);
    vec2 v = vec2(abs(q.x),q.y);
    paint(abs(box(q,vec2(36,31),4.)) - 1.95,paper);
    stroke(v,17,-37,30,-37,3.5,.25);
    stroke(v,17,37,30,37,3.5,-.3);
    spark(q,14.,gold);
    v.x -= (q.x < 0. ? a : b) * 8.;
    paint(box(v - vec2(17,0),vec2(14,26),2.),sky);
    paint(pen(v,vec2(13,-6),vec2(13,7),4.5,.5),navy);
    paint(length(vec2(v.x-25.,abs(v.y)-20.))-2.,navy);
    paint(pen(v,vec2(9,-19),vec2(16,-19),3.,.25),paper);
}

void fuel(vec2 p, float a, float b) {
    vec2 q = p - vec2(60,53);
    paint(abs(box(q,vec2(27,33),10.))-2.,paper);
    paint(abs(box(q + vec2(0,37),vec2(17,5),3.))-1.85,paper);
    stroke(q,-20,-11,-20,-21,3.3,.45);
    stroke(q,-14,39,15,39,4.2,.55);
    paint(length(q-vec2(12.+a,-13.-7.*b))-2.5+a,gold);
    q.x *= 1. + .05 * b;
    q.y = (q.y - 25.) / (1. + .1 * a) + 25.;
    float y = clamp((q.y + 29.) / 36., 0., 1.);
    q.x += 6.*sin(q.y * .12 + b*1.8) * (1.-y);
    paint(max(-29.-q.y, length(vec2(q.x,max(q.y-7.,0.))) - 18.*y),clay);
    paint(max(-1.-q.y, length(vec2(q.x+1.,max(q.y-16.,0.))) - 8.*clamp((q.y+1.)/17.,0.,1.)),paper);
}

void transmit(vec2 p, float a, float b) {
    stroke(p,53,64,40,85,4.7,.3);
    stroke(p,40,85,80,84,4.7,-.3);
    stroke(p,80,84,67,67,4.5,-.1);
    vec2 q = turn(p - vec2(56,43),-.68);
    float dish = max(oval(q,vec2(40,29)), -q.y);
    paint(dish,mint);
    paint(abs(dish)-1.85,paper);
    paint(pen(q,vec2(-27,7),vec2(18,14),3.,8.),navy);
    stroke(p,52,52,68,32,4.3,.4);
    vec2 v = p - vec2(68,32);
    paint(length(v)-6.,paper);
    float inner = abs(length(v)-(12.+5.*a));
    float outer = abs(length(v)-(21.+5.*b));
    paint(max(min(inner,outer)-1.85,max(-v.x,v.y)-1.),mix(mint,paper,b));
}

void receive(vec2 p, float t) {
    vec2 q = p - vec2(60,50);
    float x = abs(q.x);
    float bend = .006 * (x-35.)*(x-35.);
    vec2 page = vec2(x-19.5, q.y-12.-bend);
    float book = box(page,vec2(19.5,16),1.8);
    paint(book,lilac);
    paint(abs(book)-1.8,paper);
    paint(pen(page,vec2(-10,0),vec2(8,-1),3.1,.5),navy);
    paint(pen(page,vec2(-10,6),vec2(4,6),2.9,-.3),navy);
    stroke(page,-19,21,23,21,3.5,.45);
    stroke(page,23,21,23,-9,3.4,-.5);
    float u = t - (q.x < 0. ? 0. : .06);
    float fall = smoothstep(0.,.62,u);
    float size = 1. - smoothstep(.39,.61,u) + smoothstep(.67,.89,u);
    if (u > .65) fall = 0.;
    if (q.x < 0.) spark(p-vec2(39,25)-vec2(10,11)*fall,12.*size,paper);
    else spark(p-vec2(77,21)-vec2(-9,13)*fall,16.*size,gold);
}

void main() {
    int id = int(Plate.x + .5);
    float phase = fract(Plate.y) * Plate.w;
    float wave = sin(phase * TAU);
    float t = fract(phase * 2.);
    float a = lift(t,0.), b = lift(t,.05);
    vec2 p = uv * vec2(120,100);
    feather = max(.34, fwidth(p.x) * .63);
    // Keep the same imperfect drawing at every scale. Only the lightest contour variation is held at 10 Hz.
    float held = sin(floor(phase * 48.) * TAU * (7./48.)) * .14;
    p += vec2(.39,.46) * sin(.103*p.yx + vec2(1.2,.3)) + (.18 + held) * sin(.29*p.yx + .07*p.xy);
    switch (id) {
        case 0: controller(p, phase, wave); break;
        case 1: armor(p,a,b); break;
        case 2: rim(p,a,b); break;
        case 3: mirrorPlate(p,t); break;
        case 4: beacons(p,t); break;
        case 5: hub(p,a,b); break;
        case 6: lattice(p,wave); break;
        case 7: core(p,wave,a,b); break;
        case 8: corona(p,wave,t); break;
        case 9: doors(p,a,b); break;
        case 10: fuel(p,a,b); break;
        case 11: transmit(p,a,b); break;
        case 12: receive(p,t); break;
    }
    if (ink.a < .002) discard;
    fragColor = vec4(ink.rgb / ink.a, ink.a * Plate.z);
}
