#version 150

uniform vec4 Reading;
uniform float Contrast;
in vec2 uv;
in float ribbonRadius;
in vec3 ink;
flat in int part;
flat in float chosen;
out vec4 fragColor;

// Eight taps across the pixel, only on the optical ribbons. Accumulate the
// narrow core with its coverage before returning to source-alpha blending.
vec2 ribbonProfile(vec4 d) {
    vec4 halo = exp(-d*d*8.)*.58;
    vec4 alpha = min(vec4(1.), halo + 1. - smoothstep(.07,.19,d));
    vec4 core = alpha * (1. - smoothstep(.01,.12,d));
    return vec2(dot(alpha,vec4(.125)),dot(core,vec4(.125)));
}

void main(){
    float d = uv.y / ribbonRadius;
    vec2 footprint = fwidth(vec2(uv.x,d));
    if (part == 18) {
        vec4 x = vec4(.0625,.1875,.3125,.4375) * min(footprint.y,2.);
        vec2 signal = ribbonProfile(abs(d - x)) + ribbonProfile(abs(d + x));
        float carrier = cos(uv.x*12.5663706-Reading.x*10.);
        float stream = .5+.5*carrier*(1.-smoothstep(.125,.35,footprint.x));
        vec3 beam = ink + vec3(1.,.68,.62)*(signal.y/max(signal.x,.0001))*(.7+.3*stream);
        fragColor = vec4(beam,signal.x);
    } else {
        // The two half seams cover .11 of a panel along each axis. Fade each
        // to its mean independently so a glancing face retains its long edge.
        vec2 edge = smoothstep(vec2(.39), vec2(.5), abs(uv));
        edge = mix(edge, vec2(.11), smoothstep(vec2(.11),vec2(.60),footprint));
        float seam = edge.x + edge.y - edge.x*edge.y;
        float shade = 1.-seam*(part>=12 && part<=15 ? .07 : .25);
        fragColor = vec4(ink * shade * (1.-.21*Contrast),1.);
    }
}
