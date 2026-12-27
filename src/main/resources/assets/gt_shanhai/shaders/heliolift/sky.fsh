#version 150
#include "fields.glsl"
out vec4 fragColor;
in vec3 vRay;

void main() {
    vec3 d = normalize(vRay);
    vec3 p = d*5.2+vec3(1.09, 9.32, -4.12);
    vec3 q = p+nvec(p*1.6)*.56;
    float density = fbm(q*.91);
    vec3 w = q+J*(nvec(q*4.7)-.5)*.16;
    float f = fbm(w*2.+.38);
    float fil = ridged(w*5.12);
    float cloud = fbm(w*3.1+J*w+9.3);
    float dust = fbm(w*9.1+.7);
    float grit = n3(w*283.);
    vec3 horizon = normalize(vec3(-.14, .76, .45));
    float band = dot(d, horizon);
    float neb = .42+1.26*exp(-sq((band-.06)*4.16));
    float alpha = sat((.37*density+.27*f+.22*fil+.14*cloud-.32)*3.55);
    float hot = pow(sat((.52*density+.27*cloud+.21*dust-.375)*2.51), 2.);
    float wisps = pow(sat(fil*1.41+.3*cloud-.32), 3.);
    float fold = smoothstep(.27, .68, dust*.46+f*.54);
    float extinction = smoothstep(.24, .6, .5*f+.31*fil+.19*dust);
    float cool = smoothstep(.18, .71, .38*cloud+.36*density+.26*fbm(q*.65+4.1));
    vec3 ink = vec3(.0006, .00029, .00093);
    vec3 copper = mix(vec3(.155, .034, .017), vec3(.77, .212, .057), hot);
    vec3 blue = mix(vec3(.006, .006, .014), vec3(.022, .031, .080), hot);
    float region = smoothstep(.34, .65, n3(p*.48-1.64)+.19*d.x);
    vec3 pigment = mix(blue, copper, region);
    pigment += .115*uLight*hot*hot;
    float reach = pow(alpha, 2.22)*(.11+hot*.83+.26*wisps)*neb*(.23+fold*.77);
    vec3 color = ink+pigment*reach*extinction*(1.09+.72*cool)*(.78+.46*grit);
    float cirrus = dot(d, normalize(vec3(.53, -.3, .79)));
    float stream = exp(-sq((cirrus-.15+(.5-density)*.095)*17.));
    float ash = pow(sat(.64*f+.36*fil+.7*dust-.54), 1.65);
    color += stream*vec3(.52, .156, .043)*ash*(.42+.85*wisps)*(.69+.53*grit);
    color += .0013*vec3(.4, .24, 1.)*(.22+f);
    float blueStar = smoothstep(-.12, .74, uLight.b-uLight.r);
    vec3 cold = vec3(color.r*.35+color.b*.62, color.g*.73+color.b*.33, color.r*.91+color.b*1.27);
    vec3 referenceAxis = normalize(vec3(-.59, .922, .062));
    float strand = dot(d, referenceAxis);
    float volume = exp(-sq((strand-.082+(f-.5)*.083)*16.));
    float left = smoothstep(.06, .29, -dot(d, vec3(.645, -.024, -.764)));
    float cirrusBlue = pow(sat((.42*f+.30*fil+.18*cloud+.10*dust-.39)*2.9), 2.);
    float filamentDust = fbm(q*12.5+J*q*5.1+1.6);
    vec3 skyBlue = vec3(.014, .0079, .025)+vec3(.018, .009, .052)*alpha*wisps;
    skyBlue += vec3(.007, .066, .36)*volume*(.22+cirrusBlue*1.75)*(.15+.92*left)*(.14+1.63*filamentDust);
    skyBlue += vec3(.005, .046, .18)*volume*volume*wisps*left;
    color = mix(color, cold*.11+skyBlue*.66, blueStar);
    fragColor = vec4(color, 1.);
}
