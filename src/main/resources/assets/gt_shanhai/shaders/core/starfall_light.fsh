#version 150

uniform vec4 Pulse;
uniform vec4 FocusPose;
uniform vec4 StarFlux;
uniform float Transit;
uniform mat4 ModelViewMat;

flat in int source;
in vec2 uv;
in vec3 eyeRay;
flat in vec3 centre;
flat in float phase;
flat in float power;
out vec4 fragColor;

// Linear profiles for additive light. Pulse = seconds, charge, beam, gate flash.
const vec3 blue = vec3(.196, .588, 1.0);
const vec3 ice = vec3(.54, .81, 1.0);
const vec3 white = vec3(.88, .97, 1.0);
const float tau = 6.28318530718;

float bell(float x) { return exp(-x*x); }

// Conserve the apparent energy of a thin line as its width drops below one pixel.
float thread(float x, float width, float pixel) {
    float w = sqrt(width*width + pixel*pixel*.18);
    return bell(x/w) * (width/w);
}

// Evaluate the closest point to the photosphere on the real viewing ray. Noise
// directions are in the star's frame, so orbiting the machine reveals new plumes.
vec3 corona() {
    vec3 ray = normalize(eyeRay);
    vec3 offset = ray * dot(ray, centre) - centre;
    float height = max(length(offset) / 5.9 - 1.0, 0.0);
    vec3 dir = (transpose(mat3(ModelViewMat)) * offset) / max(length(offset)*length(ModelViewMat[0].xyz),.00001);
    float t = Pulse.x * (tau / 24.0);
    vec3 q = dir + .046*sin(dir.zxy*9.0+t) + .027*cos(dir.yzx*14.0-t);
    float fan = sin(dot(q,vec3(15,-7,9)) + height*2.0 + t);
    float loops = sin(dot(q,vec3(23,27,-15)) - height*4.0 - t*.5);
    float stream = dot(q, vec3(52.0,-66.0,33.0)) + 3.0*loops + sin(t+height*6.0);
    float filaments = (.5+.5*cos(stream)) * (.5+.5*fan);
    float activity = .5 + .25*fan + .25*loops;
    float span = .14 + .21*activity + .085*power;
    vec3 light = white * (.82 + .16*activity) * exp(-height*17.5);
    light += ice * (.31 + .28*activity + .42*filaments) * exp(-height/span);
    light += blue * (.21 + .19*power) * exp(-height*1.85);
    // Arches turn back into the limb. Keep their brightest ends at the surface.
    float curl = height - (.035 + .21*activity) * max(loops,0.0);
    light += ice * (.16 + .23*power) * bell(curl/.018) * activity * exp(-height*4.0);
    return light * (1.0-smoothstep(.69,1.0,length(uv))) * smoothstep(5.9,7.0,length(centre));
}

// Beam coordinates start at X=3 and end at the fixed gate X=65.
vec2 lensPositions() {
    return (vec2(33.0, 39.0) + FocusPose.zw) / 62.0;
}

// Scattering on the gate and on the two physical lens planes. The ring centre,
// beam intersection and mechanical aperture share the same position.
vec3 aperture() {
    float r = length(uv);
    float a = atan(uv.y, uv.x+.000001);
    float px = fwidth(r);
    bool gate = source == 9;
    float t = Pulse.x * (tau/4.0);
    float reach = gate ? 1.0 : (source == 7 ? lensPositions().x : lensPositions().y);
    float seen = smoothstep(reach-.026, reach, Transit);
    float incoming = (gate ? .34*Pulse.y : 0.0) + .66*Pulse.z*seen;
    float rim = gate ? .693 : .688;
    float winding = (a + .55*sin(r*4.0) + r*r*3.6)*3.0 - t;
    float swirl = sin(winding + .54*sin(winding*2.0 + t));
    float band = .50 + .50*cos(a*(gate ? 8.0 : 12.0) - t);
    float edge = thread(r-rim+.028,.009,px)*(.25+.45*band);
    edge += thread(r-rim+.075,.004,px)*.46;
    vec3 lens = ice * edge + blue * bell((r-rim+.04)/.12)*.45;
    if (gate || source == 12) {
        if (source == 12) {
            // Concentric currents between the photosphere and the inner face of the fixed ring.
            float strip = bell((r-.684)/.17);
            float spiral = a*6.0 + r*16.0 - t*2.0 + .38*sin(9.0*a-t);
            float wisps = .50+.50*cos(3.0*spiral + sin(5.0*spiral));
            return power * strip * (blue*(.19+.07*swirl+.051*wisps)
                    + ice*thread(r-.76-.058*sin(spiral),.006,px)*.19);
        }
        float disc = smoothstep(.09,.23,r) * (1.0-smoothstep(.52,.70,r));
        float fold = .50 + .50*sin(winding*2.0+r*14.0+t);
        float wave = .51 + .043*swirl + .018*fold;
        float fine = winding*5.0 + 51.0*r + 1.8*swirl + sin(7.0*a+t);
        float vapour = sin(3.0*fine+t) * sin(fine) * (1.0-smoothstep(.006,.028,px));
        float filament = thread(r-wave-.014*sin(fine),.006,px);
        lens += blue * (.14+.16*fold+.12*swirl+.065*vapour) * disc;
        lens += ice * (thread(r-wave,.028,px)*.58 + .75*filament) * (.11+.20*fold);
        float sparks = pow(.5+.5*cos(43.0*a-t*3.0+sin(29.0*a)),12.0);
        lens += white * sparks * thread(r-.58-.034*sin(19.0*a+t),.008,px) * .71;
        lens += ice * (.7+.3*band) * thread(r-(.11+.78*(1.0-Pulse.w)),.021,px) * Pulse.w;
    }
    return lens * incoming;
}

vec3 gateFlare() {
    float r = length(uv);
    float arrival = smoothstep(.976,1.0,Transit) * Pulse.z;
    float burst = Pulse.w;
    float a = atan(uv.y,uv.x+.000001);
    float rays = pow(.5+.5*cos(14.0*a+sin(37.0*a)),8.0);
    float streak = bell(uv.y/.013)*exp(-abs(uv.x)*3.0);
    vec3 light = blue * (.21*Pulse.y + .36*arrival) * bell(r*2.65);
    light += ice * (.23*Pulse.y + .47*arrival) * bell(r*5.7);
    light += white * (arrival*.89*bell(r*14.0) + streak*(.14*arrival+.79*burst));
    light += (ice*.43 + white*rays*.53)*burst*exp(-r*2.8);
    return light * (1.0-smoothstep(.72,1.0,r));
}

vec3 beam() {
    float x = uv.y;
    float px = fwidth(uv.x);
    float distance = uv.x / mix(4.5,1.75,x);
    float d = abs(distance);
    float t = Pulse.x * (tau/1.5);
    float front = 1.0-smoothstep(Transit-.015,Transit+.003,x);
    front = mix(front,1.0,smoothstep(.982,1.0,Transit));
    vec2 offsets = x - lensPositions();
    float focus = bell(offsets.x*37.0) + bell(offsets.y*46.0);
    float braid = .12*sin(x*43.0-t) + .021*sin(x*114.0-2.0*t);
    float pxNorm = px / mix(4.5,1.75,x);
    float fibres = thread(distance-braid,.019,pxNorm) + thread(distance+braid,.016,pxNorm);
    float knots = .5+.5*sin(37.0*x-2.0*t);
    vec3 light = blue * (.28+.06*knots+.13*focus)*bell(d*2.32);
    light += ice * (.47+.07*knots)*bell(d*6.4);
    light += white * (.82*thread(distance,.079,pxNorm)+.15*fibres);
    light += ice * .53*bell((Transit-x)*65.0)*bell(d*2.5);
    return light * front * Pulse.z * (1.0-smoothstep(.72,1.0,d)) * (1.0-smoothstep(.99,1.0,x));
}

vec3 discharge() {
    float y = uv.y;
    float x = uv.x / (source == 5 ? 2.4 : 1.7);
    float px = fwidth(x);
    float t = Pulse.x * (tau/2.0) + phase;
    float neck = sin(y*3.14159265);
    float flicker = sin(14.0*y-t) + .33*sin(43.0*y+3.0*t) + .17*sin(94.0*y-5.0*t);
    float arc = (.28+.09*flicker)*neck;
    float other = .25+.083*sin(t*1.5+11.0*y)+.038*cos(t+43.0*y)+.024*sin(y*83.0-t*4.0);
    float bolts = thread(x-arc,.016,px) + thread(x+other*neck,.012,px);
    float width = .21-.078*neck+.015*flicker;
    vec3 light = ice*.38*bell(x/.31) + white*.66*thread(x,width,px);
    light += ice * (.35+.37*neck) * bolts * smoothstep(.28,.92,power);
    return light * power * smoothstep(0.0,.10,y) * (1.0-smoothstep(.90,1.0,y));
}

vec3 exhaust() {
    float x = uv.x / (source == 10 ? 2.25 : 1.35);
    float y = uv.y;
    float t = Pulse.x * (tau/2.4) + phase;
    float billow = sin(y*37.0-t*2.0 + sin(y*19.0-t)) + .44*cos(y*73.0+2.0*x-t*3.0);
    float diffusion = .67 + .06*billow;
    float tip = source == 10 ? .790 : .751;
    float wake = bell((y-tip)/.13);
    float mid = .5+.5*sin(9.0*x+billow+sin(t-y*31.0));
    vec3 mist = blue * (.19+.062*mid+.042*billow) * bell(x/diffusion);
    mist += ice * (.085+.25*wake) * bell(x/.26);
    mist += ice * .11 * bell((abs(x)-.37-.025*billow)/.093) * mid;
    return mist * power * smoothstep(.0,.08,y) * (1.0-smoothstep(tip,1.0,y))
           * (1.0-smoothstep(.75,1.0,abs(x)));
}

void main() {
    vec3 radiance = vec3(0.0);
    if (source == 0) radiance = corona();
    else if (power <= 0.0) discard;
    else if (source == 1) radiance = gateFlare();
    else if (source <= 3) {
        float r = length(uv);
        radiance = (blue*.29*bell(3.1*r) + ice*.42*bell(6.8*r)) * power;
    } else if (source == 4) radiance = beam();
    else if (source <= 6) radiance = discharge();
    else if (source == 10 || source == 11) radiance = exhaust();
    else radiance = aperture();
    float gain = 1.0 - .31 * max(0.0, dot(StarFlux.rgb, vec3(.2126,.7152,.0722)));
    fragColor = vec4((radiance + (radiance.b - radiance.r) * StarFlux.rgb) * gain, 1.0);
}
