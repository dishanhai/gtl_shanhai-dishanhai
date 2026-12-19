// Shared deck optics. Compute derivatives before cell wrapping and keep all contact points in local block units.
uniform float Seconds;
uniform mat4 Feet, Waves;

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

void deckGrid(vec2 p, out vec2 cell, out float lattice, out float dotLight) {
    // Take derivatives before wrapping. Opposite sides of a hex can have equal unsigned distances.
    vec2 uv = p/.63, st = hexOffset(uv);
    vec2 dx = dFdx(uv), dy = dFdy(uv);
    float detail = 1.-smoothstep(.22,.9,max(length(dx),length(dy)));
    cell = p-.63*st*detail;
    vec2 axis = vec2(.5,.8660254);
    float diagonal = dot(abs(st),axis);
    vec2 normal = sign(st)*(diagonal > abs(st.x) ? axis : vec2(1.,0.));
    float span = abs(dot(normal,dx))+abs(dot(normal,dy));
    lattice = stroke(.5-max(diagonal,abs(st.x)),.012,span)*detail;
    dotLight = line(length(st),.021)*detail;
}

void deckContact(vec2 p, vec2 cell, float lattice, float dotLight, float t, vec3 flux, vec3 edge,
                 inout vec3 color, inout float alpha) {
    // Sustained contact follows the feet. Each pressure wave remains at its own launch point.
    for (int i=0;i<4;i++) {
        vec4 b = Waves[i];
        if (b.w>0.) {
            float delta = length(p-b.xy)-b.z;
            float h = length(cell-b.xy)-b.z;
            float pressure = b.w*exp(-9.*h*h);
            float ripple = b.w*(line(delta,.020)+.30*line(delta+.1,.012)+.29*exp(-16.*delta*delta));
            color += flux*pressure*(.19+1.11*lattice) + edge*1.35*ripple;
            color += flux*.27*b.w*exp(-44.*delta*delta);
            alpha += pressure+ripple;
        }
        vec4 f = Feet[i];
        if (f.z>0.) {
            float r = length(p-f.xy);
            float glow = exp(-2.35*r*r);
            float crest = r-.5-.022*sin(t*.75);
            float h = length(cell-f.xy);
            float panel = exp(-1.46*h*h);
            color += flux*(.11*panel+.30*glow+.82*panel*lattice+.5*line(crest-.09,.008));
            color += flux*.30*exp(-74.*crest*crest);
            color += edge*(1.57*line(crest,.017)+.29*glow+.56*panel*dotLight);
            alpha += glow;
        }
    }
}
