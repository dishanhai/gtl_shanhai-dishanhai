#version 150
#moj_import <gt_shanhai:stellar_deck.glsl>
in vec3 local;
flat in int skirt;
out vec4 fragColor;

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
    vec2 cell;
    float lattice, dotLight;
    deckGrid(p,cell,lattice,dotLight);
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
    deckContact(p,cell,lattice,dotLight,t,violet,edge,color,alpha);
    float coverage = clamp(.5+min(border.x/pixel.x,border.y/pixel.y),0.,1.);
    fragColor = vec4(tone(color),clamp(alpha,0.,1.)*coverage);
}
