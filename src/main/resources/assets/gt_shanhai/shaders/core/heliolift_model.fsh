#version 150

uniform vec4 Reading;
uniform float Contrast;
in vec2 uv;
in float ribbonRadius;
in vec3 ink;
flat in int part;
flat in float chosen;
flat in vec3 panelLight;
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
        // Filter U and V separately. A foreshortened plate can still have one
        // resolved edge. Only the bevel normal rotates, never the block silhouette.
        vec2 detail = 1. - smoothstep(vec2(.10), vec2(.56), footprint);
        vec2 edge = mix(vec2(.11), smoothstep(vec2(.39), vec2(.5), abs(uv)), detail);
        float seam = edge.x + edge.y - edge.x*edge.y;
        vec2 slope = smoothstep(vec2(.32), vec2(.475), abs(uv)) * sign(uv) * detail;
        vec3 normal = normalize(vec3(slope * 1.38, 1.));
        float lift = dot(normal, panelLight) - panelLight.z;
        float bevel = (1.-normal.z) * (1.-seam);
        float spec = max(0., dot(normal, panelLight));
        float shine = bevel * (.22 + 1.7*pow(spec, 12.));
        bool lamp = part >= 12 && part <= 15;
        vec3 surface = ink * (1. - seam * (lamp ? .07 : .30));
        surface += (ink * (.23*lift) + vec3(shine)) * (lamp ? .26 : 1.);
        fragColor = vec4(max(surface,vec3(0.)) * (1.-.21*Contrast),1.);
    }
}
