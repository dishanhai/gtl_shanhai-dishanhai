#version 150
uniform float Seconds;
uniform mat4 Feet, Waves;
in vec3 local;
flat in int skirt;
out vec4 fragColor;

// Integrate both edges so a subpixel stroke loses intensity instead of flickering.
float stroke(float x, float width, float pixel) {
    float a = max(.00001, .55*pixel);
    return smoothstep(-a,a,x+width) - smoothstep(-a,a,x-width);
}

float line(float x, float width) {
    return stroke(x,width,fwidth(x));
}

float ticks(float x, float width) {
    float pixel = fwidth(x);
    return mix(stroke(fract(x+.5)-.5,width,pixel), 2.*width, smoothstep(.4,1.,pixel));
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
    vec2 border = vec2(4.5,4.)-q;
    float d = min(border.x,border.y);
    vec2 pixel = max(fwidth(p),vec2(.00001));
    float y = -local.y;
    vec3 violet = vec3(.537,.314,1.), edge = vec3(.80,.68,1.), silver = vec3(.50,.58,.98);
    float t = Seconds*6.2831853;
    float osc = .5+.5*cos(t*.375+.7*p.x);
    if (skirt != 0) {
        float rim = line(y-.018,.017)+.30*line(y-.144,.009);
        float dash = .28+.61*pow(.5+.5*cos(t*.5+2.31*p.x),7.);
        float tooth = ticks(3.*p.x,.062)*line(y-.111,.033);
        vec3 c = violet*(.19+rim*1.08+tooth*.63)*dash+edge*(.38*rim+.014);
        float coverage = clamp(.5+min(border.x/pixel.x,(.163-y)/max(fwidth(y),.00001)),0.,1.);
        fragColor = vec4(tone(c),min(1.,.67+.32*rim)*coverage);
        return;
    }
    // Take derivatives before wrapping. Opposite sides of a hex can have equal unsigned distances.
    vec2 uv = p/.63, st = hexOffset(uv);
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    float detail = 1.-smoothstep(.22,.9,max(length(dx),length(dy)));
    vec2 cell = p-.63*st*detail;
    vec2 axis = vec2(.5,.8660254);
    float diagonal = dot(abs(st),axis);
    vec2 normal = sign(st)*(diagonal > abs(st.x) ? axis : vec2(1.,0.));
    float span = abs(dot(normal,dx))+abs(dot(normal,dy));
    float lattice = stroke(.5-max(diagonal,abs(st.x)),.012,span)*detail;
    float dotLight = line(length(st),.021)*detail;
    float band = pow(.5+.5*cos(dot(cell,vec2(.591,.792))+t*.125),10.);
    float wave = pow(.5+.5*cos(.92*length(cell-vec2(0.,-4.))-t*.25),10.);
    float base = .30+.26*wave+.19*band+.16*osc;
    vec3 color = mix(vec3(.021,.021,.081),vec3(.097,.062,.211),base);
    color += mix(violet,silver,.49)*(.095+.17*wave+.047*band)*lattice;
    color += silver*.14*dotLight*(.42+.63*wave);
    float edgeBand = .7+.30*cos((p.y+4.)*1.5-t*.5);
    float edgePixel = border.x < border.y ? pixel.x : pixel.y;
    float side = stroke(d-.03,.028,edgePixel);
    float fine = stroke(d-.145,.009,edgePixel)*(.3+.7*edgeBand);
    float corner = step(3.22,q.x)*step(2.6,q.y);
    color += violet*(.58*exp(-d*6.)+.163*exp(-d*1.68))*edgeBand;
    float rail = (4.5-q.x);
    float emitter = rail*rail+min((p.y+1.5)*(p.y+1.5),(p.y-3.5)*(p.y-3.5));
    color += violet*.46*exp(-emitter*1.8);
    color += edge*((1.52+.55*osc)*side + (.36+.48*corner)*fine);
    color += silver*line(q.x-4.17,.082)*ticks(.75*p.y,.022)*.72;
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
    float coverage = clamp(.5+min(border.x/pixel.x,border.y/pixel.y),0.,1.);
    fragColor = vec4(tone(color),clamp(alpha,0.,1.)*coverage);
}
