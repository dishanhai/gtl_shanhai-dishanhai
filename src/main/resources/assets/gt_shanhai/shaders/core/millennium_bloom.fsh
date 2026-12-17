#version 150
uniform sampler2D Radiance, Blur, SceneDepth;
uniform vec2 CopyUv;
uniform int Pass;
in vec2 uv;
out vec4 fragColor;

float depthAt(vec2 p) {
    vec2 pad = .5 / vec2(textureSize(SceneDepth,0));
    return texture(SceneDepth,clamp(p * CopyUv,pad,CopyUv-pad)).r;
}

float keep(float z, float here) {
    // Allow a source on a closer surface, never diffuse distant plasma over a nearby silhouette.
    float range = max(1.e-6,1.-here);
    return 1.-smoothstep(.018,.13,(z-here)/range);
}

vec3 bright(vec2 p, float here) {
    ivec2 size = textureSize(Radiance,0);
    ivec2 texel = clamp(ivec2(p*vec2(size)),ivec2(0),size-1);
    vec3 c = max(texelFetch(Radiance,texel,0).rgb,vec3(0.));
    float peak = max(c.r,max(c.g,c.b));
    float y = dot(c,vec3(.2126,.7152,.0722));
    // Saturated red windows and blue guides carry energy even at low photopic luminance.
    float strength = smoothstep(.60,1.13,max(.58*y+.42*peak,.82*peak));
    if (strength == 0.) return vec3(0.);
    return min(c,vec3(2.8))*strength*keep(texelFetch(SceneDepth,texel,0).r,here);
}

vec3 sampleGlow(ivec2 pixel, float here) {
    vec4 glow = texelFetch(Blur,clamp(pixel,ivec2(0),textureSize(Blur,0)-1),0);
    return glow.rgb * keep(1.-glow.a,here);
}

vec3 tap(vec2 p, float here) {
    vec2 q = p*vec2(textureSize(Blur,0))-.5;
    ivec2 i = ivec2(floor(q));
    vec2 t = fract(q);
    // Reject each of the four neighbours individually before bilinear upsampling.
    return mix(mix(sampleGlow(i,here),sampleGlow(i+ivec2(1,0),here),t.x),
               mix(sampleGlow(i+ivec2(0,1),here),sampleGlow(i+ivec2(1,1),here),t.x),t.y);
}

vec3 quad(vec3 a, vec3 b, vec3 c, vec3 d, vec2 t) {
    return mix(mix(a,b,t.x),mix(c,d,t.x),t.y);
}

// With even dimensions the centre is .25 or .75 within its bilinear footprint.
// The four diagonal taps span disjoint 2x2 squares around that centre. The middle
// 2x2 is already filtered against this pixel's depth, so use it a second time.
vec3 resolveEven(vec2 r, float here) {
    vec2 size = vec2(textureSize(Blur,0));
    vec2 centre = uv*size-.5;
    ivec2 i = ivec2(floor(centre));
    vec2 lo = fract((uv-r)*size-.5), hi = fract((uv+r)*size-.5);
    vec3 a = sampleGlow(i,here);
    vec3 b = sampleGlow(i+ivec2(1,0),here);
    vec3 c = sampleGlow(i+ivec2(0,1),here);
    vec3 d = sampleGlow(i+ivec2(1,1),here);
    vec3 se = quad(d, sampleGlow(i+ivec2(2,1),here), sampleGlow(i+ivec2(1,2),here), sampleGlow(i+ivec2(2,2),here), hi);
    vec3 nw = quad(sampleGlow(i-ivec2(1),here), sampleGlow(i-ivec2(0,1),here), sampleGlow(i-ivec2(1,0),here), a, lo);
    vec3 ne = quad(sampleGlow(i+ivec2(1,-1),here), sampleGlow(i+ivec2(2,-1),here), b, sampleGlow(i+ivec2(2,0),here), vec2(hi.x,lo.y));
    vec3 sw = quad(sampleGlow(i+ivec2(-1,1),here), c, sampleGlow(i+ivec2(-1,2),here), sampleGlow(i+ivec2(0,2),here), vec2(lo.x,hi.y));
    return quad(a,b,c,d,fract(centre))*.36 + (se+nw+ne+sw)*.16;
}

// Terminal-only antialiasing on premultiplied coverage, before compositing the sky.
// Crossing gradients identify stair steps. Leave aligned cuts and isolated lamps sharp.
float edgeSignal(vec4 c) {
    return dot(min(c.rgb,vec3(1.)),vec3(.21,.72,.07)) + .36*c.a;
}

vec4 smoothDiagonal(vec4 centre, vec2 px) {
    vec4 l = texture(Radiance,uv-vec2(px.x,0.));
    vec4 r = texture(Radiance,uv+vec2(px.x,0.));
    vec4 t = texture(Radiance,uv+vec2(0.,px.y));
    vec4 b = texture(Radiance,uv-vec2(0.,px.y));
    float dx = abs(edgeSignal(l)-edgeSignal(r));
    float dy = abs(edgeSignal(t)-edgeSignal(b));
    float blend = .47*smoothstep(.055,.27,min(dx,dy));
    return mix(centre,(t+b+l+r)*.25,blend);
}

void main() {
    if (Pass == 0) { fragColor = texelFetch(Radiance,ivec2(gl_FragCoord.xy),0); return; }
    vec2 px = 1./vec2(textureSize(Radiance,0));
    float here = depthAt(uv);
    if (Pass == 1) {
        // Half-resolution disc, with inner taps for pin lights and a wider skirt for the hot limb.
        vec3 glow = bright(uv,here)*.14;
        for (int i=0;i<16;++i) {
            float f = (float(i)+.5)/16.;
            float a = float(i)*2.39996323;
            vec2 v = vec2(cos(a),sin(a));
            glow += bright(uv+px*v*(1.35+15.8*f*f),here)*(.078-.047*f);
        }
        fragColor = vec4(glow,1.-here);
        return;
    }
    vec4 base = texelFetch(Radiance,ivec2(gl_FragCoord.xy),0);
    if (Pass == 3) base = smoothDiagonal(base,px);
    vec2 r = px*2.4;
    // Odd sizes use independent tap coordinates because the scale is no longer exactly 2:1.
    bool exactHalf = all(equal(textureSize(Radiance,0),textureSize(Blur,0)*2));
    vec3 haze = exactHalf ? resolveEven(r,here) : tap(uv,here)*.36 +
                (tap(uv+r,here)+tap(uv-r,here)+tap(uv+vec2(r.x,-r.y),here)+tap(uv+vec2(-r.x,r.y),here))*.16;
    vec3 c = max(base.rgb,vec3(0.)) + haze*.36;
    // Soft shoulder retains the warm core of a saturated highlight without lifting the blacks.
    vec3 excess = max(c-.74,vec3(0.));
    fragColor = vec4(min(c,vec3(.74)) + .26*(1.-exp(-excess/.26)),base.a);
}
