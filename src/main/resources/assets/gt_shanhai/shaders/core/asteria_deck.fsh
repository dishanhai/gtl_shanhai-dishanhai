#version 150
uniform float Seconds;
uniform mat4 Feet, Waves;
in vec3 local;
out vec4 fragColor;

float line(float x,float width) {
    float a = clamp(.6*fwidth(x),.002,.13);
    return 1.-smoothstep(max(0.,width-a),width+a,abs(x));
}

vec2 hexOffset(vec2 p) {
    vec2 period = vec2(1.,1.7320508);
    vec2 a = mod(p+.5*period,period)-.5*period;
    vec2 b = mod(p,period)-.5*period;
    return dot(a,a)<dot(b,b) ? a : b;
}

vec3 tone(vec3 c) {
    vec3 x = .81 * max(c,vec3(0.));
    x = clamp(x*(2.51*x+.03)/(x*(2.43*x+.59)+.14),0.,1.);
    return pow(x,vec3(.4545));
}

void main() {
    vec2 p = local.xz, q = abs(p);
    float d = min(4.5-q.x,4.-q.y);
    float y = -local.y;
    vec3 violet = vec3(.537,.314,1.), edge = vec3(.80,.68,1.), silver = vec3(.50,.58,.98);
    float t = Seconds*6.2831853;
    float osc = .5+.5*cos(t*.375+.7*p.x);
    if (y>.0002) {
        float rim = line(y-.018,.017)+.30*line(y-.144,.009);
        float dash = .28+.61*pow(.5+.5*cos(t*.5+2.31*p.x),7.);
        float tooth = line(fract(3.*p.x+.5)-.5,.062)*line(y-.111,.033);
        vec3 c = violet*(.19+rim*1.08+tooth*.63)*dash+edge*(.38*rim+.014);
        fragColor = vec4(tone(c),min(1.,.67+.32*rim));
        return;
    }
    vec2 st = hexOffset(p/.63), cell = p-.63*st;
    float cellDist = .5-max(dot(abs(st),vec2(.5,.8660254)),abs(st.x));
    float lattice = line(cellDist,.012);
    float dotLight = line(length(st),.021);
    float band = pow(.5+.5*cos(dot(cell,vec2(.591,.792))+t*.125),10.);
    float wave = pow(.5+.5*cos(.92*length(cell-vec2(0.,-4.))-t*.25),10.);
    float base = .30+.26*wave+.19*band+.16*osc;
    vec3 color = mix(vec3(.021,.021,.081),vec3(.097,.062,.211),base);
    color += mix(violet,silver,.49)*(.095+.17*wave+.047*band)*lattice;
    color += silver*.14*dotLight*(.42+.63*wave);
    float edgeBand = .7+.30*cos((p.y+4.)*1.5-t*.5);
    float side = line(d-.03,.028);
    float fine = line(d-.145,.009)*(.3+.7*edgeBand);
    float corner = step(3.22,q.x)*step(2.6,q.y);
    color += violet*(.58*exp(-d*6.)+.163*exp(-d*1.68))*edgeBand;
    float rail = (4.5-q.x);
    float emitter = rail*rail+min((p.y+1.5)*(p.y+1.5),(p.y-3.5)*(p.y-3.5));
    color += violet*.46*exp(-emitter*1.8);
    color += edge*((1.52+.55*osc)*side + (.36+.48*corner)*fine);
    color += silver*line(q.x-4.17,.082)*line(fract(.75*p.y+.5)-.5,.022)*.72;
    float alpha = .59+.13*wave+.12*band+.19*lattice+.45*exp(-9.*d)+side;
    // Sustained contact follows the feet. Each pressure wave remains at its own launch point.
    for (int i=0;i<4;i++) {
        vec4 b = Waves[i];
        if (b.w>0.) {
            float delta = length(p-b.xy)-b.z;
            float h = length(cell-b.xy)-b.z;
            float pressure = b.w*exp(-9.*h*h);
            float ripple = b.w*(line(delta,.020)+.30*line(delta+.1,.012)+.29*exp(-16.*delta*delta));
            color += violet*pressure*(.19+1.11*lattice) + edge*1.35*ripple;
            color += violet*.27*b.w*exp(-44.*delta*delta);
            alpha += pressure+ripple;
        }
        vec4 f = Feet[i];
        if (f.z>0.) {
            float r = length(p-f.xy);
            float glow = exp(-2.35*r*r);
            float crest = r-.5-.022*sin(t*.75);
            float h = length(cell-f.xy);
            float panel = exp(-1.46*h*h);
            color += violet*(.11*panel+.30*glow+.82*panel*lattice+.5*line(crest-.09,.008));
            color += violet*.30*exp(-74.*crest*crest);
            color += edge*(1.57*line(crest,.017)+.29*glow+.56*panel*dotLight);
            alpha += glow;
        }
    }
    fragColor = vec4(tone(color),clamp(alpha,0.,1.));
}
