#version 150

in vec2 uv;
out vec4 fragColor;
uniform float Icon;
uniform vec4 Ink;
uniform float Progress;

// One pen gesture. The caller holds Progress at 1 when motion is reduced.
float sweep;
float lift;

vec2 turn(vec2 p, float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c,s,-s,c)*p;
}

// A 24-unit drawing grid, with rounded pen strokes that thicken under pressure.
float pen(vec2 p, vec2 a, vec2 b, float start, float end) {
    vec2 line = b-a;
    float u = clamp(dot(p-a,line)/dot(line,line),0.,1.);
    return length(p-a-line*u)-mix(start,end,u);
}

float circle(vec2 p, float radius, float weight) {
    return abs(length(p)-radius)-weight;
}

float lens(vec2 p) {
    p = turn(p,.082*lift);
    vec2 q = p+vec2(2.25,2.3);
    float rim = circle(q*vec2(1.,.97),6.65,1.08+.02*q.y);
    return min(rim,pen(p,vec2(2.3,2.5),vec2(8.45,8.6),1.03,1.53));
}

float links(vec2 p) {
    p = turn(p,-.14*lift);
    vec2 q = vec2(p.x-p.y,p.x+p.y)*.707107;
    q *= q.x < 0. ? -1. : 1.;
    // Two open hooks leave air around the connecting stroke even at 12 px.
    vec2 hook = vec2(q.x-clamp(q.x,4.55,7.15-.8*lift),abs(q.y));
    float loop = hook.y < -hook.x ? length(hook-vec2(-2.86,2.86))-.96 : circle(hook,4.05,1.);
    return min(loop,pen(q,vec2(0.),vec2(5.1,-.18),1.1,.95));
}

float checkMark(vec2 p) {
    // Press down on the short stroke, then ease off on the rising sweep.
    vec2 joint = vec2(-2.75,6.1);
    vec2 end = vec2(8.9,-7.1)-vec2(4.9,-5.6)*sweep;
    float down = pen(p,vec2(-8.6,-.25),joint,1.06,1.5);
    float up = pen(p,joint,end,1.5,.96);
    return min(down,up);
}

float history(vec2 p) {
    vec2 q = p-vec2(.7,.3);
    float dial = circle(q,8.3,1.03);
    if (q.x < 0. && q.y < -.66*q.x && q.y > .14*q.x)
        dial = min(length(q-vec2(-8.22,-1.15)),length(q-vec2(-6.93,4.57)))-1.03;
    float tip = min(pen(p,vec2(-10.,-6.3),vec2(-7.5,-.85),.93,1.18),
                    pen(p,vec2(-7.5,-.85),vec2(-3.35,-4.),1.18,.91));
    float hands = min(pen(q,turn(vec2(.1,-5.),1.16*sweep),vec2(0.),.91,1.13),
                      pen(q,vec2(0.),vec2(3.8,2.35),1.13,.87));
    return min(min(dial,tip),hands);
}

float globe(vec2 p) {
    float outer = circle(p,9.12,.97);
    float breadth = max(0.,1.-p.y*p.y/83.);
    float meridian = max(abs(abs(p.x-1.4*lift*breadth)-4.52*breadth)-.77,length(p)-9.);
    return min(min(outer,meridian),pen(p,vec2(-8.9,-.16),vec2(9.,.2),.81,.9));
}

float sliders(vec2 p) {
    vec2 q = p.y < 0. ? p : -p;
    q.y += 4.8;
    float knob = length(q+vec2(3.35-4.1*sweep,0.));
    float bar = pen(q,vec2(-9.1,.12),vec2(9.,-.23),1.15,.97);
    return min(abs(knob-2.85)-1.03,max(bar,3.-knob));
}

float muteBell(vec2 p) {
    p = turn(p,.074*lift);
    // Flare only the lip of the bell. Keep the clapper separate from the rim.
    vec2 q = vec2(abs(p.x),p.y+2.);
    float lip = smoothstep(2.,7.6,q.y);
    float bell = abs(length(vec2(q.x-2.18*lip,min(q.y,0.)))-6.35)-.97;
    float edge = pen(p,vec2(-8.53,4.87),vec2(8.53,5.12),1.,.95);
    bell = min(max(bell,q.y-7.),edge);
    bell = min(bell,length(p-vec2(1.4*lift,8.72))-1.54);
    float slash = pen(p,vec2(-8.9,-9.),vec2(8.85,8.75),.95,1.23);
    return min(slash,max(bell,1.78-slash));
}

float contents(vec2 p) {
    float row = clamp(floor((p.y+3.25)/6.5),-1.,1.);
    p.y -= 6.5*row;
    float dotMark = length(p+vec2(8.3,.1)) - 1.52;
    float edge = row > .5 ? 5.8 : 8.9;
    edge -= 4.3*smoothstep(.26-.13*row,.86-.13*row,sweep);
    return min(dotMark,pen(p,vec2(-3.1,0.),vec2(edge,.23*row),1.2,.94));
}

float chevron(vec2 p) {
    p.y -= 1.74*lift;
    vec2 tip = vec2(.2,3.6);
    return min(pen(p,vec2(-6.7,-3.),tip,1.04,1.4),
               pen(p,tip,vec2(6.8,-3.55),1.4,1.05));
}

// Masthead stamp: a four-point star with an interrupted orbit and a small companion.
float stamp(vec2 p) {
    p *= 1.055;
    vec2 q = turn(p+vec2(.9,-.2),-.21);
    vec2 a = abs(q);
    float star = max(max(a.x-7.5,a.y-10.),(a.x+.94)*(a.y+.76)*.2-1.99);
    vec2 arc = turn(p,.41-.21*sweep);
    vec2 ellipse = vec2(arc.x,arc.y*3.45);
    float orbit = abs(length(ellipse)-10.5)/max(1.,length(vec2(ellipse.x,3.45*ellipse.y))*.094)-.51;
    orbit = max(orbit,min(5.-abs(arc.x),-arc.y));
    vec2 pin = abs(p-vec2(6.55,-7.45));
    return min(min(orbit,star),pin.x+pin.y*.72-1.86-.53*lift);
}

float mark(vec2 p, int id) {
    if (id == 0) return lens(p);
    if (id == 1) return links(p);
    if (id == 2) return checkMark(p);
    if (id == 3) return history(p);
    if (id == 4) return globe(p);
    if (id == 5) return sliders(p);
    if (id == 6) return min(chevron(vec2(p.y,-p.x-4.8+.6*lift)),
                            pen(p,vec2(-8.-1.14*lift,.2),vec2(9.-.9*lift,-.35),1.16,1.01));
    if (id == 7) return muteBell(p);
    if (id == 8) return contents(p);
    if (id == 9) return chevron(p);
    if (id == 10) return chevron(-p);
    if (id == 11) return chevron(vec2(p.y,-p.x));
    if (id == 12) return chevron(vec2(-p.y,p.x));
    if (id == 13) return stamp(p);
    return 24.;
}

void main() {
    sweep = 1.-smoothstep(0.,1.,Progress);
    lift = 4.*sweep*(1.-sweep);
    vec2 p = (uv-.5)*24.;
    float pixel = max(fwidth(p.x),fwidth(p.y));
    // Fixed irregularity, independent of time, position on screen and GUI scale.
    p += vec2(.15,.13)*sin(p.yx*vec2(.56,.68)+vec2(.36,.74));
    int id = int(Icon+.5);
    // A heavy small-size correction would fill the gaps between meridians.
    float pressure = id == 4 ? .06 : .17;
    float distanceToInk = mark(p,id)-pressure*smoothstep(1.35,2.,pixel);
    float coverage = 1.-smoothstep(-.61*pixel,.61*pixel,distanceToInk);
    if (coverage <= 0.) discard;
    fragColor = vec4(Ink.rgb,Ink.a*coverage);
}
