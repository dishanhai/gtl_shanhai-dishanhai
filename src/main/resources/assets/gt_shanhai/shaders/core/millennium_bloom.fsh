#version 150
uniform sampler2D Radiance, Blur, SceneDepth, Wide;
uniform vec2 CopyUv;
uniform int Pass, WideEnabled;
in vec2 uv;
out vec4 fragColor;

#moj_import <gt_shanhai:millennium_light.glsl>
#moj_import <gt_shanhai:millennium_irradiance.glsl>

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

vec3 sampleGlow(sampler2D layer, ivec2 pixel, float here) {
    vec4 glow = texelFetch(layer,clamp(pixel,ivec2(0),textureSize(layer,0)-1),0);
    return glow.rgb * keep(1.-glow.a,here);
}

vec3 sampleGlow(ivec2 pixel, float here) {
    return sampleGlow(Blur,pixel,here);
}

vec3 tap(sampler2D layer, vec2 p, float here) {
    if (here == 1.) return textureLod(layer,p,0.).rgb;
    vec2 q = p*vec2(textureSize(layer,0))-.5;
    ivec2 i = ivec2(floor(q));
    vec2 t = fract(q);
    // Reject each of the four neighbours individually before bilinear upsampling.
    return mix(mix(sampleGlow(layer,i,here),sampleGlow(layer,i+ivec2(1,0),here),t.x),
               mix(sampleGlow(layer,i+ivec2(0,1),here),sampleGlow(layer,i+ivec2(1,1),here),t.x),t.y);
}

// A rotated Gaussian at 1/8 resolution. Taps lie on the half-resolution texel grid.
// Keep the receiver's depth, never the average of a foreground post and a distant emitter.
vec3 wideGlow(float here) {
    const float kernel[3] = float[3](.32,.234,.106);
    ivec2 centre = ivec2(uv*vec2(textureSize(Blur,0)));
    vec3 glow = vec3(0.);
    for (int y=-2; y<=2; ++y) {
        for (int x=-2; x<=2; ++x) {
            ivec2 offset = ivec2(7*x-3*y,3*x+7*y);
            glow += sampleGlow(centre+offset,here) * (kernel[abs(x)]*kernel[abs(y)]);
        }
    }
    return glow;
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
    // These four bilinear footprints cover the exact 4x4 neighbourhood. A zero sum
    // proves there is no light to depth-filter, since the glow is non-negative.
    vec2 q = vec2(i)/size, step2 = 2./size;
    vec3 energy = textureLod(Blur,q,0.).rgb + textureLod(Blur,q+step2,0.).rgb
                + textureLod(Blur,q+vec2(step2.x,0.),0.).rgb + textureLod(Blur,q+vec2(0.,step2.y),0.).rgb;
    if (all(equal(energy,vec3(0.)))) return vec3(0.);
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

// Constant trip counts let the driver fold the spiral offsets at compile time.
vec3 disc(int count, float reach, vec2 px, float here) {
    vec3 glow = bright(uv,here)*.14;
    for (int i=0;i<count;++i) {
        float f = (float(i)+.5)/float(count);
        float a = float(i)*2.39996323;
        vec2 v = vec2(cos(a),sin(a));
        glow += bright(uv+px*v*(1.35+reach*f*f),here)*((.078-.047*f)*(16./float(count)));
    }
    return glow;
}

void main() {
    if (Pass == 0) { fragColor = texelFetch(Radiance,ivec2(gl_FragCoord.xy),0); return; }
    vec2 px = 1./vec2(textureSize(Radiance,0));
    float here = depthAt(uv);
    if (Pass == 5) {
        fragColor = vec4(wideGlow(here),1.-here);
        return;
    }
    if (Pass == 1) {
        // With a second diffusion scale we can concentrate fewer samples closer
        // to the source. Keep the terminal's original radius and total energy.
        vec3 glow = WideEnabled != 0 ? disc(12,10.8,px,here) : disc(16,15.8,px,here);
        fragColor = vec4(glow,1.-here);
        return;
    }
    // Evaluate derivatives before diverging at silhouettes.
    vec2 slope = vec2(dFdx(here),dFdy(here));
    if (Pass == 4) {
        fragColor = vec4(here > 0. && here < 1. ? receiverLight(here,px,slope,0.) : vec3(0.),0.);
        return;
    }
    vec4 base = texelFetch(Radiance,ivec2(gl_FragCoord.xy),0);
    if (Pass == 3) base = smoothDiagonal(base,px);
    vec2 r = px*2.4;
    // Odd sizes use independent tap coordinates because the scale is no longer exactly 2:1.
    bool exactHalf = all(equal(textureSize(Radiance,0),textureSize(Blur,0)*2));
    vec3 haze;
    vec3 c = max(base.rgb,vec3(0.));
    if (Pass == 2 && WideEnabled != 0) {
        // The wide layer carries distant energy. Resolve just the central footprint
        // of the narrow layer, preserving fine slits without five full-size gathers.
        vec3 local = textureLod(Blur,uv,0.).rgb;
        vec3 veil = textureLod(Wide,uv,0.).rgb;
        // Linear filtering of nonnegative energy can only return black for an empty footprint.
        if (any(greaterThan(local+veil,vec3(0.)))) {
            if (here < 1.) {
                if (any(greaterThan(local,vec3(0.)))) local = tap(Blur,uv,here);
                if (any(greaterThan(veil,vec3(0.)))) veil = tap(Wide,uv,here);
            }
            float peak = max(c.r,max(c.g,c.b));
            float reflected = max(veil.r,max(veil.g,veil.b));
            // Keep small lamps brilliant, but retain convection when the source fills the view.
            haze = .60*local + .52*veil;
            c += haze / (1. + 1.69*peak + 1.46*reflected);
        }
    } else {
        vec2 d = vec2(r.x,-r.y);
        haze = exactHalf && here < 1. ? resolveEven(r,here) : tap(Blur,uv,here)*.36 +
               (tap(Blur,uv+r,here)+tap(Blur,uv-r,here)+tap(Blur,uv+d,here)+tap(Blur,uv-d,here))*.16;
        c += haze*(Pass == 2 ? .43 : .36);
    }
    if (Pass == 2 && LightCount > 0 && base.a < 1. && here > 0. && here < 1.)
        c += receiverLight(here,px,slope,base.a)*(1.-base.a);
    // Soft shoulder retains the warm core of a saturated highlight without lifting the blacks.
    if (max(c.r,max(c.g,c.b)) <= .74) { fragColor = vec4(c,base.a); return; }
    vec3 excess = max(c-.74,vec3(0.));
    vec3 mapped = min(c,vec3(.74)) + .26*(1.-exp(-excess/.26));
    if (Pass == 2 && WideEnabled != 0) {
        // Compress along the original colour as well as per channel. A hot violet
        // filament or blue guide keeps its hue even when two channels exceed one.
        float peak = max(c.r,max(c.g,c.b));
        float gain = max(mapped.r,max(mapped.g,mapped.b))/max(peak,.001);
        mapped = mix(mapped,c*gain,.43*smoothstep(.78,1.42,peak));
    }
    fragColor = vec4(mapped,base.a);
}
