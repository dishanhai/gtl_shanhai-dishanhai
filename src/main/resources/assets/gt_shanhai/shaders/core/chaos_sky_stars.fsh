#version 150
in vec3 Color;
in float Flux;
in float Bright;
in float Support;
out vec4 fragColor;

void main() {
    // Size-normalised detector footprint: faint points remain compact, bright stars have a fine PSF.
    vec2 p = (2.0*gl_PointCoord - 1.0)*Support;
    float r2 = dot(p,p);
    float width = mix(1.03,1.34,Bright);
    float core = exp2(-r2/(width*width));
    float wings = .32*Bright*exp2(-r2*.099);
    vec2 q = abs(vec2(.968*p.x+.250*p.y, -.250*p.x+.968*p.y));
    float diffraction = .40*Bright*Bright
                      * exp2(-min(q.x,q.y)*min(q.x,q.y)*3.1 - max(q.x,q.y)*.31);
    float edge = 1.0 - smoothstep(.78*Support, Support, max(abs(p.x), abs(p.y)));
    vec3 rgb = Color * (core + wings + diffraction);
    rgb = mix(rgb, vec3(core)+Color*(wings+diffraction), .27*Bright);
    fragColor = vec4(Flux*rgb*edge, 0.0);
}
