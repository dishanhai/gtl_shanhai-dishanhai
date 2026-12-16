#version 150
// Author: dishanhai. One world-space volume pass with a bounded deflection, not a GRRT solve.
uniform sampler2D SceneColor;
uniform sampler2D SceneDepth;
uniform mat4 uInvProj, uProjMat;
uniform vec3 uBhView, uDiskNormal, uEquatorialX, uSkyMix;
uniform vec4 uBgRect, uKerrParameters, uDiskPhysics;
uniform vec4 uWhiteHole, uWhiteTime, uWhiteStyle, uWhiteExtraBursts0, uWhiteExtraBursts1;
uniform vec2 uScreenSize, uTime, uDisplay;
uniform float uRs, uDiskHeat, uDiskGain, uOuterDisk, uWhiteObserverBeta, uDetail;
uniform float uStrength, uKerrDepth, uCaptureDepthOnly, uSampleBackground, uDepthGate, uGateEps;
out vec4 fragColor;

#moj_import <gt_shanhai:guixu_white_emission.glsl>

// Space is measured in 3*sqrt(3) M. Every density sample is a position in the
// rotating disk frame, never a function of screen radius or of the camera heading.
float gxOpticalDepth(vec3 eye, vec3 ray, float distance) {
    vec4 clip = uProjMat * vec4(eye + ray * (2.59807621 * uRs * max(distance, 0.0)), 1.0);
    return clamp(.5 + .5 * clip.z / max(clip.w, 1e-6), 0.0, 1.0);
}
float gxSceneEnd(vec2 ndc, vec3 eye, vec3 ray) {
    vec2 local = gl_FragCoord.xy - uBgRect.xy;
    if (uDepthGate < .5 || min(local.x, local.y) < .0 || any(greaterThanEqual(local, uBgRect.zw))) return 1e5;
    float z = texelFetch(SceneDepth, ivec2(local), 0).r;
    if (z >= 1.0) return 1e5;
    vec4 world = uInvProj * vec4(ndc, 2.0*z - 1.0, 1.0);
    return max(.0, dot(world.xyz / world.w - eye, ray) / (2.59807621 * uRs));
}

// Integrate a finite Gaussian atmosphere along an oblique chord. The integral
// and its centroid are analytic; a grazing ray does not become a zero-thickness sheet.
vec2 gxColumn(float a, float b, float curvature, float pivot) {
    vec2 v = clamp(curvature * (vec2(a, b) - pivot), -4.0, 4.0);
    vec2 x = abs(v);
    vec2 t = 1.0 / (1.0 + .47047 * x);
    vec2 g = exp(-v*v);
    vec2 f = sign(v) * (1.0 - g*t*(.3480242 + t*(-.0958798 + .7478556*t)));
    float integral = .88622693*(f.y - f.x);
    float columnCentre = pivot + .5*(g.x-g.y) / (max(integral,.00001)*curvature);
    return vec2(max(.0, integral/curvature), clamp(columnCentre,a,b));
}

// Orbiting streaks are anchored to the same equatorial basis in the front and rear
// lensed images. Harmonics have integral winding, including across the azimuth cut.
float gxInflow(vec3 pos, float r, float filterWidth, float grazing) {
    float a = atan(pos.y, pos.x);
    float t = uKerrParameters.w * (uTime.x + 64.0*uTime.y);
    float s = log2(r);
    float seam = 2.0*a - .033*t + 4.8*s;
    float torque = 1.18*sin(seam) + .7*sin(3.0*a + 8.3*s - .029*t);
    float web = sin(11.3*s + torque + 3.0*a - .041*t);
    float fluid = .86 + .19*web + .16*sin(seam+web) + .15*sin(5.0*a-.078*t-4.0*s+web);
    vec2 swirl = vec2(cos(a - .023*t), sin(a - .023*t));
    float knots = gxWhiteKnots(swirl*3.35 + vec2(6.4,2.5)*s + torque*.30);
    float z = pos.z / max(.018,uDiskPhysics.y*1.36);
    float flank = z * (.09 + .91*grazing);
    float folds = 2.8*knots + 1.15*web + .76*torque + .8*flank + .4*sin(3.0*flank+web);
    float flock = gxWhiteKnots(swirl*6.1 + vec2(15.5,6.2)*s + vec2(.73,1.46)*flank + torque*.4 - .15*folds);
    float stepSize = filterWidth/r;
    float broad = (1.0-.15*grazing)*(1.0-smoothstep(.034,.095,stepSize));
    float fine = (1.0-.48*grazing)*(1.0-smoothstep(.014,.044,stepSize));
    float streak = sin(33.0*s + 4.0*a - .092*t + folds + 1.55*flock);
    fluid = .88 + broad*(fluid-.86 + .39*(knots-.47)) + fine*(.38*(flock-.5) + (.06+.26*knots)*streak);
    // Resolve broad eddies along the exposed flank even where compressed
    // radial strands merge within a pixel. This coordinate is in the disk.
    float roll = 12.0*a - .204*t + 3.25*z + 1.18*torque + 3.8*knots;
    float wave = sin(roll + .81*sin(2.0*roll + 6.0*z + 3.4*knots + .95*web));
    fluid += .26*grazing*(1.0-smoothstep(.045,.13,stepSize)) * wave;
    float detail = uDetail * fine * (1.0-smoothstep(.008, .026, stepSize));
    if (detail > .0) {
        float eddy = gxWhiteKnots(swirl*10.5 + vec2(22.7,9.9)*s + .61*folds + vec2(-1.4,2.7)*flank);
        float filament = sin(71.0*s + 8.0*a - .119*t + 1.9*folds + 1.2*streak + 4.0*eddy);
        fluid += detail*((.065+.22*flock)*filament + .37*(eddy-.5));
    }
    return max(.12, fluid);
}

// Front-to-back transfer; alpha holds transmittance. The sign of the line-of-sight
// velocity follows the selected orbit sense, not which side of the image is bright.
void gxPlasma(vec3 pos, vec3 v, float column, float inner, float outer, float px, inout vec4 result) {
    if (column < .000025 || result.a < .003) return;
    float r = max(.05,length(pos.xy));
    float edge = smoothstep(inner-.06,inner+.26,r) * (1.0-smoothstep(.66*outer,outer,r));
    if (edge <= .0) return;
    float clumps = gxInflow(pos,r,px,1.0-smoothstep(.015,.20,abs(v.z)));
    float recede = uKerrParameters.w*(pos.x*v.y-pos.y*v.x)/r;
    float doppler = 1.0 / (1.0+.40*recede*inversesqrt(max(.86,r)));
    float heat = sqrt(1.32/max(.68,r)) * doppler * (.92+.15*clumps+.2*uDiskHeat) * pow(uDiskPhysics.z/9400.0,.4);
    float density = edge * uDiskPhysics.x * uDiskPhysics.w * (1.5+.8*clumps) * 3.8;
    float alpha = 1.0-exp(-density*column);
    vec3 warm = mix(vec3(1.0,.047,.011),vec3(1.0,.32,.080),smoothstep(.38,1.03,heat));
    vec3 tint = mix(warm,vec3(1.0,.91,.79),smoothstep(.95,1.6,heat));
    float power = (2.05*uDiskGain) * clumps * clumps * doppler*doppler / (r*r+.4);
    power *= 1.0 + min(1.0, uDisplay.y)*.18;
    result.rgb += result.a * alpha * power * tint;
    result.a *= 1.0-alpha;
}

// p is the closest point on this tangent, perpendicular to v. The density
// exp(-r^2/L^2 - z^2/H^2) has a closed integral, even looking straight down the disk.
void gxTangent(vec3 p, vec3 v, float start, float stop, float inner, float outer, float px, inout vec4 result) {
    if (stop <= start || result.a < .003) return;
    float h = max(.018,uDiskPhysics.y*1.28);
    float l = 1.99;
    float h2 = h*h+.19*px*px;
    float radial = 1.0/(l*l);
    float k = 1.0/h2 - radial;
    float av = radial + k*v.z*v.z;
    float centre = -p.z*v.z*k/av;
    float z = p.z+v.z*clamp(centre,start,stop);
    if (z*z > 14.0*h2) return;
    vec2 moment = gxColumn(start,stop,sqrt(av),centre);
    float rho = exp(-radial*(dot(p,p)+p.z*p.z*k/av));
    float integral = moment.x*rho*h*inversesqrt(h2);
    vec3 gas = p + v*moment.y;
    // Propagate the curved ray footprint to the tangent centroid on the disk.
    // At a grazing crossing a one-pixel shift moves the centroid many pixels.
    float slope = abs(dot(gas.xy,v.xy)) / max(.10,length(gas.xy));
    float spread = 1.0 + (.05+.75*slope)*sqrt(max(.0,k)/av);
    gxPlasma(gas,v,integral,inner,outer,px*spread,result);
}

// A bounded orbit connects the incoming and outgoing tangents. Sample the same
// gas at its node, with a finite optical column across the bent path.
void gxTurning(vec3 n, vec3 v, float b, float turn, float inner, float outer, float px, inout vec4 result) {
    if (turn < .002 || result.a < .003) return;
    float tilt = max(.0001, length(vec2(n.z,v.z)));
    float node = tilt < .00012 ? .5*turn : atan(-n.z,v.z);
    node += 3.14159265 * floor((.5*turn-node)/3.14159265+.5);
    float h = max(.018,uDiskPhysics.y*1.28);
    float spread = sqrt(h*h+.19*px*px);
    float closest = node-clamp(node,0.0,turn);
    if (abs(closest)*b*tilt > 3.5*spread) return;
    vec2 point = gxColumn(0.0,turn,max(.01,b*tilt/spread),node);
    vec2 c = vec2(cos(point.y),sin(point.y));
    vec3 gas = (n*c.x+v*c.y)*b;
    vec3 tangent = v*c.x-n*c.y;
    float column = point.x*b*exp(-.203*b*b)*h/spread;
    gxPlasma(gas,tangent,column,inner,outer,px,result);
}

vec3 encode(vec3 radiance) {
    // Match the existing display transform. Bound HDR first to keep extreme bursts finite.
    vec3 c = clamp(radiance * uDisplay.x, 0.0, 1024.0);
    float peak = max(c.r, max(c.g, c.b));
    vec3 film = clamp(c * (2.51*c + .03) / (c * (2.43*c + .59) + .14), 0.0, 1.0);
    vec3 hue = c * (max(film.r, max(film.g, film.b)) / max(.00001, peak));
    c = mix(hue, film, .18 + .70 * smoothstep(.65, 3.1, peak));
    return mix(12.92*c, 1.055*pow(c, vec3(1.0/2.4)) - .055, step(vec3(.0031308), c));
}

// Premultiplied sky. A rejected sample keeps the real framebuffer intact, not a black patch.
vec4 lensedSky(vec3 ray, vec3 centre, float radius, float chord, float depth) {
    if (uSampleBackground < .5 || radius >= 3.65) return vec4(0.0);
    float edge = 1.0 - smoothstep(1.55, 3.65, radius);
    float bend = uStrength * .89 * edge / max(.6, radius*radius);
    vec3 bent = normalize(ray + bend * (centre - ray));
    vec4 layer = vec4(0.0, 0.0, 0.0, uSkyMix.z * edge);
    if (uSkyMix.x > .0 && uStrength > .0) {
        vec4 clip = uProjMat * vec4(bent, 1.0);
        vec2 from = (.5 + .5 * clip.xy / max(.0001, clip.w)) * uScreenSize - uBgRect.xy;
        vec2 margin = min(from, uBgRect.zw - from);
        float weight = uSkyMix.x * edge * smoothstep(1.0, 5.0, min(margin.x, margin.y));
        vec2 uv = from / vec2(max(textureSize(SceneColor,0),ivec2(1)));
        if (uDepthGate > .5 && weight > .0) {
            float z = textureLod(SceneDepth, uv, 0.0).r;
            weight *= smoothstep(depth - max(uGateEps, 1e-6), depth, z);
        }
        if (weight > .0) layer += vec4(textureLod(SceneColor, uv, 0.0).rgb, 1.0) * weight;
    }
    if (uSkyMix.y > .0) {
        vec3 x = normalize(uEquatorialX);
        vec3 p = vec3(dot(x,bent), dot(cross(uDiskNormal,x),bent), dot(uDiskNormal,bent)) * 71.0;
        vec3 cell = floor(p + .5);
        vec3 d = p - cell;
        float seed = fract(sin(dot(cell, vec3(37.1, 11.7, 61.3))) * 4375.183);
        float star = smoothstep(.91, 1.0, seed) * exp2(-82.0 * dot(d,d));
        star *= 1.0 - smoothstep(.006, .018, chord);
        layer += vec4(vec3(.019, .025, .046) + star * vec3(.69,.78,.97), 1.0) * uSkyMix.y * edge;
    }
    return layer;
}

vec4 gxBlackVolume(vec2 ndc, vec3 eye, vec3 ray, vec3 bh) {
    vec3 axis = normalize(uDiskNormal);
    vec3 east = normalize(uEquatorialX - axis*dot(uEquatorialX,axis));
    mat3 basis = mat3(east,cross(axis,east),axis);
    vec3 v = ray*basis;
    vec3 camera = (-bh*basis) / (2.59807621*uRs);
    float d = length(camera);
    float close = -dot(camera,v);
    vec3 impact = cross(v,cross(camera,v));
    float b = length(impact);
    vec3 radial = impact / max(.000001,b);
    float px = clamp(max(length(dFdx(impact)),length(dFdy(impact))),.0001,3.0);
    float local = sqrt(max(.0,1.0-.38490018/max(d,.01)));
    float horizon = length(uKerrParameters.xy)*.19245009;
    float crit = max(horizon,local);
    float band = max(.0002,px*.58);
    float margin = d>.57735027 ? b-crit : crit-b;
    if (close < .0 && d>.57735027) margin=1.0;
    if (close > .0 && d<=.57735027) margin=-1.0;
    float shadow = 1.0 - smoothstep(-band,band,margin);
    float hit = max(-close,-horizon*sqrt(max(.0,1.0-b*b/(crit*crit))));
    float limit = gxSceneEnd(ndc,eye,ray)-close;
    bool front = limit <= hit;
    if (uCaptureDepthOnly > .5) {
        if (front || shadow < .5) discard;
        if (uKerrDepth > .5) gl_FragDepth = gxOpticalDepth(eye,ray,close+hit);
        return vec4(.0);
    }
    float inner = max(.65, length(uKerrParameters.xz)*.19245009);
    float outer = min(5.6,uOuterDisk*.19245009);
    float rim = sqrt(max(.0,outer*outer-b*b));
    float cavity = inner * (1.0 - smoothstep(.0,1.55,b/inner));
    float a = max(-close,-rim);
    float end = min(limit,-cavity);
    bool activeDisk = b < outer && uDiskGain*uDiskPhysics.x*uDiskPhysics.w > .0;
    if (!activeDisk && (b >= 3.65 || close <= .0) && shadow <= .0) discard;
    vec4 light = vec4(.0,.0,.0,1.0);
    if (activeDisk) gxTangent(impact,v,a,end,inner,outer,px,light);
    float first = light.a < .99999 ? a : max(-close,hit);
    if (front) {
        if (light.a >= .99999) discard;
        shadow = .0;
    }
    float x = clamp(crit/max(b,.00001),.0,.985);
    float turn = min(3.07,-log(1.0-x) - .21*x - .16*x*x);
    turn *= smoothstep(.0,1.65,close) * (1.0-smoothstep(3.8,5.5,b));
    vec2 c = vec2(cos(turn),sin(turn));
    vec3 outgoing = v*c.x-radial*c.y;
    if (!front && activeDisk && close > .0) {
        // Unresolved light from the critical orbit. It disappears with the gas.
        float offset = margin-.022;
        float width = .012+.010*uDisplay.y;
        float thickness = sqrt(width*width + .21*px*px);
        float stripe = (width/thickness)*exp2(-offset*offset/(thickness*thickness));
        float arc = uKerrParameters.w*(radial.x*v.y - radial.y*v.x);
        light.rgb += light.a*vec3(1.0,.56,.21)*stripe*(.65-.35*arc)*uDiskGain*uDiskPhysics.w*min(uDiskPhysics.x,1.5);
    }
    light.a *= 1.0-shadow;
    if (activeDisk && !front && limit > .0 && light.a > .003) {
        float footprint = px*(1.0+.68*x*x/max(.018,1.0-x));
        if (b >= inner) gxTurning(radial,v,b,min(turn,limit/max(.001,b)),inner,outer,footprint,light);
        vec3 point = (radial*c.x+v*c.y)*b;
        gxTangent(point,outgoing,max(cavity,-close),min(rim,limit),inner,outer,footprint,light);
    }
    if (uKerrDepth > .5) gl_FragDepth = gxOpticalDepth(eye,ray,close+first);
    vec3 color = encode(light.rgb);
    float covered = max(1.0-light.a,max(color.r,max(color.g,color.b)));
    if (covered > .99999 || front || close <= .0 || b>=3.65) return vec4(color,covered);
    float reference = gxOpticalDepth(eye,ray,close);
    vec4 sky = lensedSky(ray,normalize(bh),b,px,reference);
    return vec4(color,covered)+(1.0-covered)*sky;
}

void main() {
    vec2 ndc = 2.0 * gl_FragCoord.xy / uScreenSize - 1.0;
    vec4 nearPoint = uInvProj * vec4(ndc, -1.0, 1.0);
    vec3 eye = uInvProj[2].xyz / uInvProj[2].w;
    vec3 ray = normalize(nearPoint.xyz - eye * nearPoint.w);
    vec3 bh = uBhView - eye;
    gl_FragDepth = gl_FragCoord.z;
    if (uWhiteHole.x <= .5) {
        fragColor = gxBlackVolume(ndc,eye,ray,bh);
        return;
    }
    float dist = max(length(bh), 1e-6);
    vec3 forward = bh / dist;
    float facing = clamp(dot(ray, forward), -1.0, 1.0);
    // Schwarzschild static-observer critical angle. A chord parameterisation remains
    // continuous as the observer passes the photon sphere and the shadow exceeds 90°.
    float invD = clamp(uRs / dist, 0.0, 1.0);
    float sin2 = min(1.0, 6.75 * invD * invD * (1.0 - invD));
    float mu = sqrt(1.0 - sin2);
    float oneMinus = invD < .66666667 ? sin2 / (1.0 + mu) : 1.0 + mu;
    vec3 reference = abs(forward.y) < .999 ? vec3(0,1,0) : vec3(0,0,1);
    vec3 east = normalize(cross(forward, reference));
    vec3 up = cross(east, forward);
    vec2 p = vec2(dot(ray, east), dot(ray, up)) * inversesqrt(max(1e-12, (1.0 + facing) * oneMinus));
    float r = length(p);
    float pixel = max(length(dFdx(p)), length(dFdy(p)));
    if (facing < -.999999 || r >= 4.0) discard;
    gl_FragDepth = gl_FragCoord.z;
    if (uKerrDepth > .5) {
        vec4 clip = uProjMat * vec4(eye + ray * max(0.0, dot(bh, ray)), 1.0);
        gl_FragDepth = clamp(.5 + .5 * clip.z / max(clip.w, 1e-6), .0, 1.0);
    }
    vec2 axis = vec2(dot(uDiskNormal, east), dot(uDiskNormal, up));
    axis = length(axis) > .0001 ? normalize(axis) : vec2(0.0, 1.0);
    float ci = clamp(-dot(uDiskNormal, forward), -1.0, 1.0);

    if (uCaptureDepthOnly > .5) discard;
    vec4 object = guixuWhiteEmission(p, axis, ci, pixel, uDetail);
    vec4 background = object.a > .9999 ? vec4(.0)
            : lensedSky(ray, forward, r, pixel * sqrt(2.0 * oneMinus), gl_FragDepth);
    // Local analytical bloom only: no pyramid, history texture, or additional rays.
    if ( uDisplay.y > .0) {
        float halo = gxWhiteBand(r - .95, .36, pixel) * min(uWhiteHole.z, 3.0) * uWhiteStyle.w;
        object.rgb += vec3(.07, .105, .21) * (uDisplay.y * halo);
    }
    vec3 light = encode(object.rgb);
    // Keep the radiance premultiplied even where no scene copy was possible.
    // A bright sky should neither clip the jets to white nor tint warm plasma cyan.
    float coverage = max(object.a, max(light.r, max(light.g, light.b)));
    fragColor = vec4(light, coverage) + (1.0 - coverage) * background;
}
