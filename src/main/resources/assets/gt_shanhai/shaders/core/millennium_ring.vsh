#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat, ProjMat;
// One 90-second cycle. y=0 also protects the loading cabin, whose tile IDs overlap the model IDs.
uniform vec2 FixtureMotion;
uniform vec4 Construction; // built grade, target, revealed fraction, tuning
uniform vec4 Fleet; // deployment, field strength, working radius, latitude height or second radius
uniform vec4 Polar; // wrapped clock, signed mount height, scale, assembly field (-1 for reduced motion)
uniform mat4 WorkA, WorkB;

out vec2 uv;
out vec3 eye;
out float edge;
out float frontier;
out float orbitPhase;
flat out int part;
flat out int face;

vec2 turn(vec2 v, float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, s, -s, c) * v;
}

// These models use the controller's frame. The physical ring reindexes every 30 ticks.
vec3 fixture(vec3 p, int kind, int paint, float id, out float signal) {
    float t = FixtureMotion.x;
    bool moving = FixtureMotion.y > 0.;
    float az;
    signal = .5;
    if (kind <= 6) {
        az = radians(45. + 90.*id);
        float side = sign(p.y);
        if (kind == 6) {
            vec3 center = vec3(4., side*15.5, 0.);
            vec3 local = p - center;
            // The two inclined windings rotate independently about the floating core.
            float spin = dot(local,local) > 5.35*5.35 ? -6.*t + .72 : 9.*t;
            p.xz = center.xz + turn(local.xz, side * (spin + id));
            p.y += .30 * sin(15.*t + az);
        }
        signal = .5 + .5*cos(15.*t - az - .33*abs(p.y));
        p.x += 150.;
    } else if (kind <= 8) {
        az = radians(22.5 + 45.*id);
        if (kind == 8) {
            // The three panels share a spindle, with a staggered opening and distinct end stops.
            float side = sign(p.y);
            float bank = abs(p.z) > 5. ? sign(p.z) : 0.;
            float reach = bank == 0. ? 33.15 : 25.45 + 1.35*bank;
            float phase = 5.*t - 2.*az - .58*bank;
            float open = moving ? smoothstep(-.94, .94, sin(phase)) : .61;
            float stop = bank == 0. ? 68. : 48. + 7.*bank;
            float angle = mix(17. + 5.*bank, stop, open);
            float root = 1. - smoothstep(.12,1.,p.x/reach);
            signal = (.23 + .77*open)*(.26 + .74*root);
            vec2 pin = vec2(0., 2.*side);
            p.xy = pin + turn(p.xy - pin, side * radians(angle));
        }
        p.x += 150.;
    } else {
        // Conduit, lamps and girders are already in the controller frame.
        if (kind == 11 && moving) signal = smoothstep(.28, 1., cos(30.*t - id*.52359878));
        return p;
    }
    p.xz = turn(p.xz, -az);
    return p;
}

const float PI = 3.14159265;
vec3 polar(float radius, float angle, float height) {
    return vec3(radius*cos(angle), height, radius*sin(angle));
}

// All placements are in the controller frame. WorkA/B are exactly the rotations of the growing mesh.
void worksite(float id, float lane, float side, out vec3 target, out vec3 site, out vec3 pole) {
    float advance = clamp((Construction.z-.18)/.68,0.,1.);
    if (Construction.y <= 4.) {
        float a = id*PI/6. + side*.17*sin(5.*advance);
        float theta = clamp(advance*PI*.5,.025,1.57);
        vec3 radial = polar(1.,a,0.);
        vec3 n = radial*sin(theta) - vec3(0.,cos(theta),0.);
        target = mat3(WorkA)*(n*(Fleet.z+1.2));
        site = mat3(WorkA)*(n*(Fleet.z+16.+mod(id,2.)*5.) + radial*12.);
        // Shells spin about Z. Choose the hemisphere of this half of the fleet.
        pole = vec3(0.,0.,side);
        return;
    }
    float angle = side*clamp(PI*advance, .06, PI-.04);
    float shift = floor(lane*.5);
    float top = mod(lane,2.) == 0. ? 1. : -1.;
    if (Construction.y == 5.) {
        float r = shift == 0. ? Fleet.z : 132.+shift*5.;
        float h = top * (shift == 0. ? Fleet.w : 3.);
        target = polar(r,angle,h);
        site = polar(r+14.,angle+side*.083*(shift-1.),h+top*(17.+2.*shift));
        pole = vec3(0.,top,0.);
    } else {
        // Six machines per inclined belt, distributed over both advancing ends.
        mat3 orbit = top > 0. ? mat3(WorkA) : mat3(WorkB);
        float r = top > 0. ? Fleet.z : Fleet.w;
        float a = angle + side*.034*(shift-1.);
        target = orbit*polar(r+5.*(shift-1.),a,2.);
        site = orbit*polar(r+13.*(shift-1.),a+side*.05,shift == 1. ? -17. : 17.);
        pole = vec3(0.,shift == 1. ? -1. : 1.,0.);
    }
}

// Four falling streams curl into a closed three-strand knot without a beam to the hull.
vec3 filament(float t, float lane, float phase) {
    if (lane < 4.) {
        float q = 1.-t;
        float a = lane*PI*.5 + phase*.5 + 3.7*t + .36*sin(phase+5.*t);
        return vec3(cos(a),sin(a),0.) * (1.3+8.3*q*q) + vec3(0.,0.,1.2+q*8.+1.5*sin(a)*q);
    }
    float a = 2.*PI*t + phase*.5;
    float braid = 3.*a + (lane-4.)*2.*PI/3. + phase;
    vec2 xy = vec2(cos(a),sin(a))*(4.2+1.22*cos(braid));
    return vec3(xy,3.9+1.41*sin(braid)+.31*xy.x);
}

vec3 assembly(vec3 target, mat3 axes, float phase) {
    float lane = float(face);
    if (part == 16) {
        float t = fract(phase/(2.*PI) + lane*.375);
        vec3 p = filament(t,mod(lane,4.),phase);
        vec2 panel = turn(Position.xy,phase+lane)*(1.15-.48*t);
        return target + axes*(p + vec3(panel,.45*panel.y));
    }
    float t = Position.x;
    vec3 point = target + axes*filament(t,lane,phase);
    vec3 tangent = axes*(filament(t+.01,lane,phase)-filament(t-.01,lane,phase));
    vec3 toEye = -transpose(mat3(ModelViewMat))*ModelViewMat[3].xyz - point;
    vec3 across = cross(tangent,toEye);
    across *= inversesqrt(max(1.e-8,dot(across,across)));
    return point + across*Position.y*Fleet.y*(lane < 4. ? .094 : .16);
}

vec3 fleet(float id) {
    float side = id < 6. ? 1. : -1.;
    float lane = mod(id,6.);
    float t = FixtureMotion.x;
    float az = -radians(45.+45.*lane+(lane >= 3. ? 45. : 0.));
    float patrol = .34*sin(5.*t+.83*id);
    vec3 home = polar(138.,az+patrol,side*((Construction.x >= 5. ? 12. : 21.)+3.*sin(10.*t+id)));
    vec3 axis = normalize(polar(1.,az+patrol*(1.-Fleet.x),side*.42));
    vec3 right = normalize(cross(vec3(0,1,0),axis));
    vec3 body = home;
    vec3 target = home;
    if (Fleet.x > 0.) {
        vec3 site, pole;
        worksite(id,lane,side,target,site,pole);
        body = mix(home,site,Fleet.x);
        // Two reflections carry the entire patrol frame through the same rotation.
        // Both bisectors face the lane's fixed pole, even for opposite flight headings.
        vec3 aim = site-target;
        vec3 approach = aim + length(aim)*pole;
        if (dot(approach,approach) > 1.e-8) {
            vec3 departure = normalize(axis+pole);
            vec3 steer = normalize(approach);
            if (Fleet.x < 1.) {
                // Ease long turns through their midpoint instead of snapping through a short chord.
                vec3 midpoint = normalize(departure+steer);
                steer = normalize(mix(departure,steer,Fleet.x)+2.*Fleet.x*(1.-Fleet.x)*midpoint);
            }
            right = reflect(reflect(right,departure),steer);
            axis = reflect(-pole,steer);
        }
    }
    mat3 axes = mat3(right,cross(axis,right),axis);
    edge = .55+.45*Fleet.x;
    if (part == 10) return body + axes*Position*(1.56+.32*Fleet.x);
    return assembly(target,axes,36.*t+id*1.37);
}

// One rigid transform per bearing, mirror, jaw or winding. UV.x is shared by all vertices
// in an assembly so that travel never scales a part or tears its cap away from the wall.
vec3 polarDevice(float joint) {
    vec3 p = Position;
    float t = Polar.x;
    if (joint == 1.) p.xz = turn(p.xz,6.*t);
    if (joint == 2.) {
        p.y -= 6.2;
        p.xy = turn(p.xy,.19*sin(16.*t));
        p.yz = turn(p.yz,.15*cos(16.*t));
        p.y += 6.2;
    }
    float pressure = .5+.5*cos(2.*PI*.67-36.*t);
    if (joint == 3.) p.x -= sign(p.x)*1.68*pressure;
    if (joint == 4.) {
        vec2 pin = vec2(5.,22.);
        p.yz = pin + turn(p.yz-pin,17.*t)*(1.-.34*pressure);
    }
    if (joint == 5.) {
        vec2 pin = vec2(6.4,-2.);
        p.yz = pin + turn(p.yz-pin,6.*t);
    }
    if (Construction.x < 6. && Polar.w >= 0.) {
        // The tallest amplifier stays inside the inner belt even while docking.
        float brake = max(0.,1.-frontier/.56);
        float lock = 1.-smoothstep(.56,.73,frontier);
        float lift = mix(5.4,1.1,smoothstep(.56,.68,uv.x));
        p.y += lift*brake*brake + .22*lock;
        p.z -= 7.*brake*brake*brake + .16*lock;
    }
    p *= Polar.z;
    if (Polar.y < 0.) p.xy = -p.xy;
    p.y += Polar.y;
    return p;
}

void main() {
    part = int(Color.r * 255. + .5);
    face = int(Color.g * 255. + .5);
    uv = UV0;
    edge = Color.a;
    frontier = -1.;
    orbitPhase = 0.;
    vec3 model = Position;
    float id = floor(Color.b * 255. + .5);
    if (part == 19 && Construction.y == 5.) {
        // The two station arms land first. Withdraw whole cradle sectors from the free rim
        // to the aft yoke. A suspended construction keeps the exact same sectors.
        frontier = (Construction.z - .33 - .51 * id / 255.) / .12;
        if (frontier >= 1.) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
    } else if (part == 17) {
        frontier = clamp((Construction.z-.68*uv.x)/.32,0.,1.);
        if (Construction.x < 6. && (frontier <= 0. || ((Polar.w < 0. || id == 4.) && frontier < .73))) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        model = polarDevice(id);
    } else if (Construction.x > 0. && (part == 10 || part == 15 || part == 16)) {
        model = fleet(id);
    } else if (part >= 5 && part <= 12 && FixtureMotion.y != 0.) {
        model = fixture(model, part, face, id, edge);
    }
    if (Construction.x > 0. && part != 10 && part < 15) {
        bool orbit = part >= 13;
        bool trim = orbit && face >= 4;
        float a = 0.;
        if (orbit) {
            // Unwrap around the rigid piece's bearing before interpolating across its triangles.
            a = trim ? -2.*PI*id/36. : -2.*PI*(id+.5)/192.;
            float angle = atan(model.z,model.x);
            orbitPhase = angle + 2.*PI*floor((a-angle)/(2.*PI)+.5);
        }
        if (Construction.x < (orbit ? 6. : 5.)) {
            bool latitude = part == 12 && face >= 19;
            // One pivot per actual chord, socket, relay or wing. The service pipes and
            // continuous frames are stationary and receive their current after the track.
            if (part < 5) a = -2.*PI*id/256.;
            else if (part <= 6) a = -radians(45.+90.*id);
            else if (part <= 8) a = -radians(22.5+45.*id);
            else if (latitude) a = -2.*PI*(id+.5)/192.;
            else if (!orbit) a = atan(model.z,model.x);
            float rank = abs(fract(a/(2.*PI)+.5)-.5)*2.;
            float delay = trim ? .077 : part == 1 || latitude ? .042 : part >= 5 && !orbit ? .073 : 0.;
            float q = (Construction.z-.68*min(1.,rank*.92+delay))/.32;
            bool fixedFrame = part == 9 || part == 11 || (part == 12 && !latitude);
            frontier = clamp(q,.0,1.);
            if (fixedFrame) {
                // These are continuous cable runs rather than separate moving sectors.
                frontier = q;
            } else {
                if (q <= 0. || (FixtureMotion.y < 0. && q < .73)) {
                    gl_Position = vec4(2.,2.,2.,1.);
                    return;
                }
                float brake = max(0.,1.-q/.56);
                float clearance = 1.-smoothstep(.56,.73,q);
                // Feed along a slightly larger orbit, reduce tangential velocity,
                // and engage the radial/axial seat without scaling the segment.
                float coast = brake*brake;
                float bank = orbit ? (part == 13 ? 1. : -1.) : latitude ? sign(model.y) : 1.;
                model.xz = turn(model.xz,sign(sin(a))*.025*coast*brake);
                model.xz += vec2(cos(a),sin(a)) * ((orbit ? 3.4 : 6.4)*coast + .27*clearance);
                model.y += bank*((orbit ? 9. : 4.4)*coast + .34*clearance);
            }
        }
    }
    vec4 p = ModelViewMat * vec4(model, 1.);
    eye = p.xyz;
    gl_Position = ProjMat * p;
}
