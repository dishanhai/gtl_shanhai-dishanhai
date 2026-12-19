#version 150
#moj_import <gt_shanhai:stellar_deck.glsl>
uniform vec2 Radii;
in vec3 local;
flat in int skirt;
out vec4 fragColor;

void main() {
    vec2 p = local.xz;
    vec2 q = p / Radii;
    vec3 ice = vec3(.23,.68,.94), silver = vec3(.74,.90,1.);
    float t = 6.2831853 * Seconds;
    // Three broad highlights orbit the fixed perimeter. All periods divide the eight-second clock.
    vec2 q2 = vec2(q.x*q.x-q.y*q.y,2.*q.x*q.y);
    vec2 q3 = vec2(dot(q2,vec2(q.x,-q.y)),dot(q2,q.yx));
    float gleam = .5+.5*dot(q3,vec2(cos(t*.125),sin(t*.125)));
    if (skirt != 0) {
        float strip = line(local.y+.026,.016) + .45*line(local.y+.139,.009);
        vec3 color = ice*(.08+.11*gleam) + silver*strip*(.46+.54*gleam);
        fragColor = vec4(tone(color),min(1.,.51+.37*strip));
        return;
    }

    vec2 cell;
    float lattice, dotLight;
    deckGrid(p,cell,lattice,dotLight);
    float tide = pow(.5+.5*cos(.88*length(cell)-t*.25),8.);
    float sheen = pow(.5+.5*cos(.54*cell.x+.32*cell.y+t*.125),6.);
    vec3 color = vec3(.022,.087,.133) + ice*(.052*tide+.022*sheen);
    color += ice*(.28+.21*tide+.13*sheen)*lattice + silver*.18*dotLight;
    float alpha = .25+.064*tide+.042*sheen+.39*lattice+.12*dotLight;

    // Approximate signed distance in block units at the rim, uniform in width along either axis.
    float radius = length(q);
    float d = (1.-radius)*max(.1,radius)/max(.01,length(q/Radii));
    float rim = line(d-.045,.029) + .46*line(d-.19,.012);
    float bleed = exp(-4.2*d);
    color += mix(ice,vec3(.51,.34,.92),.18)*bleed*(.21+.32*gleam);
    color += silver*rim*(.65+.34*gleam);
    alpha += .24*bleed+.53*rim;
    deckContact(p,cell,lattice,dotLight,t,ice,silver,color,alpha);
    fragColor = vec4(tone(color),clamp(alpha,0.,1.));
}
