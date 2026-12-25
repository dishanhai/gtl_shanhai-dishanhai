#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat, ProjMat;
uniform mat4 Outer, Middle, Inner, Veil, Cage, Swarm, SwarmA, SwarmB;
uniform mat4 ShelterOrbit;
uniform vec4 WorldSun;
uniform vec2 Observation;
uniform float WorkbenchPart;
uniform float StarRadius;
uniform float BarrierRadius;
uniform vec4 RainCycle;
// Zero selects the standalone loading renderer. Live views always carry a committed grade.
uniform vec4 Construction;
uniform float Fabrication;
uniform float Forming;
out float frontier;

out vec2 uv;
out vec3 local;
out vec3 view;
out float edge;
flat out int layer;
flat out int material;
flat out float seed;

uniform float Phase;
uniform vec2 StationAxis;
uniform float PulseRadius;

const float PI = 3.14159265;

vec3 azimuth(vec3 axis) {
    return normalize(cross(abs(axis.y) < .97 ? vec3(0,1,0) : vec3(1,0,0), axis));
}

// t runs from one submerged foot to the other, or from the star to an actual rotating receiver.
vec3 filament(float t, vec3 n, vec3 u, vec3 w, float phase, float reach) {
    float bow = sin(PI*t);
    if (material == 9) {
        // Start on MillenniumFlares' 14 paths. This collapsing strand is optical only.
        // The hot server-matched strand is still drawn separately through tick 59.
        float id = floor((Position.y+1.)*7.);
        bool major = id < 12. && mod(id,2.) < .5;
        float lift = (major ? 10.1 : 4.2) + 1.25*cos(phase+Phase*12.);
        float span = (major ? 5.6 : 3.2) + .55*cos(phase*2.);
        float side = span*cos(PI*t) + bow*sin(phase+8.*Phase);
        float curl = bow*(1.4*cos(PI*t)+.62*sin(phase+3.*PI*t+Phase*7.));
        return n*(StarRadius-1.85+bow*lift*mix(1.,.53,frontier)) + u*side + w*curl;
    }
    if (material == 16) {
        float braid = phase + 4.*t - Phase*12.;
        return n*mix(StarRadius-.22,reach,t) + bow*(u*cos(braid)+w*sin(braid))*.52;
    }
    float spin = phase + Phase*6. - t*2.7;
    float turn = bow * (3.9 + .42*sin(phase+t*13.-Phase*17.));
    return n * mix(StarRadius-.32, reach, t) + (u*cos(spin) + w*sin(spin))*turn;
}

// Extrude in the eye-facing direction perpendicular to the true 3-D curve. No screen-space paths.
vec3 ribbon() {
    float phase = 6.2831853*seed;
    vec3 n = Position;
    if (material == 9) {
        float a = -Phase*2. - n.y*n.y*.46;
        n.xz = mat2(cos(a),sin(a),-sin(a),cos(a))*n.xz;
    } else {
        n = normalize((material == 16 ? mat3(Swarm) : mat3(Veil))*Position);
    }
    // Transport the basis with the collector. Rebuilding it at a world pole flips the path.
    vec3 east = material == 9 ? azimuth(n)
              : (material == 16 ? mat3(Swarm) : mat3(Veil))*azimuth(normalize(Position));
    vec3 u = east*cos(phase) + cross(n,east)*sin(phase);
    vec3 w = cross(n,u);
    float t = UV0.x;
    float reach = length(Position);
    vec3 c = filament(t,n,u,w,phase,reach);
    // Roughly half a segment on each side keeps the tangent stable in single precision.
    const float dt = 1./64.;
    vec3 d = filament(t+dt,n,u,w,phase,reach) - filament(t-dt,n,u,w,phase,reach);
    vec3 centre = (ModelViewMat*vec4(c,1.)).xyz;
    vec3 side = cross(mat3(ModelViewMat)*d,centre);
    float projected = length(side)/max(.00001,length(d)*length(centre));
    side *= inversesqrt(max(dot(side,side),1e-8));
    float halfWidth = material == 9 ? 1.05+.54*sin(PI*t)
                    : material == 16 ? .47 : .58+.74*sin(PI*t);
    local = c;
    edge = smoothstep(1.2,5.,length(centre))*smoothstep(.03,.52,projected);
    return centre + side * UV0.y * halfWidth;
}

// A glow physically attached to the face. Tilt it with the receiver so that the rim occludes it.
vec3 lens(vec3 back) {
    vec3 n = normalize(back);
    vec3 towardEye = -transpose(mat3(ModelViewMat))*ModelViewMat[3].xyz - back;
    float facing = dot(n,towardEye) / max(.001,length(towardEye));
    float signN = facing > 0. ? 1. : -1.;
    vec3 x = azimuth(normalize(Position));
    if (layer == 0) x = mat3(Outer)*x;
    else if (layer == 1) x = mat3(Middle)*x;
    else if (layer == 2) x = mat3(Inner)*x;
    else x = mat3(Veil)*x;
    vec3 y = cross(n,x)*signN;
    float r = length(back);
    vec3 centre = back + n*(signN < 0. ? -.065 : Color.a*2.55+.065);
    local = vec3(signN,0.,0.);
    edge = smoothstep(.12,.59,abs(facing)) * smoothstep(.025,.17,length(towardEye)/r);
    return (ModelViewMat*vec4(centre + (x*UV0.x+y*UV0.y)*(.136*r),1.)).xyz;
}

// End at ±9° from the controller. The two strips follow the upper and lower rail, not the camera.
vec3 guide() {
    float a = mix(.05*PI,1.95*PI,UV0.x);
    vec2 d = mat2(StationAxis.x,StationAxis.y,-StationAxis.y,StationAxis.x)*vec2(cos(a),-sin(a));
    vec3 c = vec3(d.x*Position.x, Position.y, d.y*Position.x);
    vec3 centre = (ModelViewMat*vec4(c,1.)).xyz;
    vec3 tangent = mat3(ModelViewMat)*vec3(d.y,0.,-d.x);
    vec3 side = cross(tangent,centre);
    float along = length(side)/max(.001,length(centre));
    side *= inversesqrt(max(dot(side,side),1e-8));
    edge = smoothstep(2.,11.,length(centre))*smoothstep(.03,.36,along);
    local = c;
    return centre + side*UV0.y*.97;
}

// Antipodal centres in the tilted plane. Only translate the shells to keep both
// windings outward. Pass the incoming direction in the same frame as the normals.
vec3 shelter() {
    float side = 1. - 2.*seed;
    vec3 ball = side * ShelterOrbit[3].xyz;
    if (material <= 18) {
        local = Position / UV0.x;
        vec3 incoming = side * ShelterOrbit[2].xyz;
        uv = incoming.xz;
        edge = .5 + .5*incoming.y;
        return (ModelViewMat * vec4(ball + Position,1.)).xyz;
    }
    float a = PI*(UV0.x-.5);
    vec3 radial = vec3(cos(a),0.,-sin(a));
    vec3 direction = vec3(radial.z,0.,-radial.x);
    // Differentiate the deflection so each guide faces the camera through the bend.
    float pull = .26 * Position.y * exp(-180.*a*a);
    float radius = Position.x + Position.y - pull;
    vec3 c = side * (mat3(ShelterOrbit) * (radius*radial));
    vec3 tangent = side * (mat3(ShelterOrbit) * (radius*direction + 360.*a*pull*radial));
    local = c;
    vec3 centre = (ModelViewMat*vec4(c,1.)).xyz;
    vec3 normal = cross(mat3(ModelViewMat)*tangent,centre);
    float along = length(normal)/max(.001,length(centre)*length(tangent));
    normal *= inversesqrt(max(dot(normal,normal),1e-8));
    edge = smoothstep(.015,.26,along) * smoothstep(1.,6.,length(centre));
    vec3 toBall = (ModelViewMat*vec4(ball,1.)).xyz - centre;
    vec3 ray = -centre/max(.001,length(centre));
    float alongRay = clamp(dot(toBall,ray),0.,length(centre));
    edge *= .5 + .5*smoothstep(1.25,1.5,length(toBall-ray*alongRay));
    return centre + normal*UV0.y*Position.z;
}

void main() {
    layer = int(Color.r * 255.0 + 0.5);
    material = int(Color.g * 255.0 + 0.5);
    // A dedicated uniform is also the capability check for old packs that only implement highlighting.
    if (WorkbenchPart > 0.) {
        bool shown = WorkbenchPart == 6. ? material == 5 || material == 6
            : layer == int(WorkbenchPart) - 1 && material != 11;
        if (!shown) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
    }
    seed = Color.b;
    edge = Color.a;
    uv = UV0;
    vec3 assembled = Position;
    frontier = -1.;
    if (material == 29 || material == 30) {
        // Fix the chart to the stationary controller. Only the stellar discs face the eye.
        vec2 d = mat2(StationAxis.x,StationAxis.y,-StationAxis.y,StationAxis.x)*Position.xz;
        local = vec3(d.x*PulseRadius,Position.y,d.y*PulseRadius);
        view = (ModelViewMat*vec4(local,1.)).xyz;
        edge = smoothstep(3.,14.,length(view));
        if (material == 29) {
            view.xy += UV0 * 9.0;
        } else {
            vec3 tangent = mat3(ModelViewMat)*vec3(d.y,0.,-d.x);
            vec3 side = cross(tangent,view);
            edge *= smoothstep(.025,.24,length(side)/max(.001,length(view)));
            view += side*inversesqrt(max(dot(side,side),1.e-8))*UV0.y*.84;
        }
        gl_Position = ProjMat * vec4(view,1.);
        return;
    }
    if (Construction.x > 0.) {
        bool absent = layer < 4 && float(layer) >= Construction.y;
        bool unlocked = layer == 8 || layer >= 10 || material == 10 || material == 16;
        if (material == 9) {
            float delay = .12+.28*(1.-abs(Position.y));
            frontier = Construction.x >= 4. ? 1. : Construction.y == 4. ? smoothstep(delay,delay+.58,Forming) : 0.;
            absent = frontier <= 0.;
        }
        if (material == 28) {
            float grade = seed*255. < 2.5 ? 5. : 6.;
            frontier = Construction.x >= grade ? 1. : Construction.y == grade
                    ? smoothstep(.0,.19,Construction.z-.80*abs(UV0.x*2.-1.)) : 0.;
            if (Construction.y < grade) absent = true;
        }
        bool rail = layer == 9 || material == 12;
        bool lensPending = material == 11 && float(layer) >= Construction.x;
        if (absent || (unlocked && Construction.x < 4.) || (rail && Construction.x < 5.) || lensPending) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        if (layer < 4 && material != 11) {
            vec2 key = floor(.25*UV0+.5);
            uv -= key*4.;
            if (float(layer) >= Construction.x) {
                float a = key.x*PI/256.;
                float theta = key.y*PI/512.;
                float order = min(1.,theta/(.5*PI)*.96+.035*seed);
                float q = (Construction.z-.68*order)/.32;
                if (q <= 0. || (Fabrication < 0. && q < .73)) {
                    gl_Position = vec4(2.,2.,2.,1.);
                    return;
                }
                frontier = min(q,1.);
                // A rigid plate approaches from outside. Brake to the latch, then take up
                // the last 0.38 blocks of clearance. The rear lining uses the same seed.
                float brake = max(0.,1.-q/.56);
                float seat = 1.-smoothstep(.56,.73,q);
                vec3 radial = vec3(cos(a)*sin(theta),-cos(theta),sin(a)*sin(theta));
                vec3 drift = vec3(-sin(a),0.,cos(a)) * (seed < .5 ? -1. : 1.);
                assembled += radial*(8.8*brake*brake+.38*seat) + drift*(2.8*brake*brake*brake);
            }
        }
    }
    if (layer == 10 || layer == 11) {
        if (BarrierRadius <= 0. || (material == 22 && RainCycle.w <= .001)) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        local = Position;
        if (material == 21) {
            // A single transparent boundary, with the nearer face on either side.
            if (length(ModelViewMat[3].xyz) < BarrierRadius) local = -local;
        } else if (material == 27) {
            int axis = int(seed*255.+.5);
            vec3 p = axis % 2 == 0 ? Position : Position*vec3(-1.,1.,-1.);
            local = mat3(Cage)*(axis < 2 ? p.zxy : axis < 4 ? p.yzx : p);
        } else if (layer == 11) {
            local = mat3(Cage)*Position;
        }
        view = (ModelViewMat*vec4(local,1.)).xyz;
        if (material == 22) {
            // Anchor remains at the rain contact for the occlusion test. The plume
            // rises in world Y and is swept sideways as it cools.
            float age = fract(seed+RainCycle.z*1.25);
            float size = .72 + .66*edge;
            vec3 drift = vec3(.25+.32*sin(seed*97.),2.45*size,.26*cos(seed*82.));
            view += mat3(ModelViewMat)*(age*drift+normalize(local)*(.07+.42*age));
            view.xy += uv*size*vec2(.54+.64*age,.50+1.13*age);
            edge = age;
        }
        gl_Position = ProjMat*vec4(view,1.);
        return;
    }
    if (layer == 9) {
        if (dot(WorldSun.xyz,WorldSun.xyz) <= .5 && Observation.x <= .5) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        view = shelter();
        gl_Position = ProjMat * vec4(view,1.);
        return;
    }
    vec4 p = vec4(assembled, 1.0);
    if (layer == 0) p = Outer * p;
    else if (layer == 1) p = Middle * p;
    else if (layer == 2) p = Inner * p;
    else if (layer == 3) p = Veil * p;
    else if (layer == 4) p = Cage * p;
    else if (layer == 8) {
        // The loading view keeps its original model; the terminal uses the live geometry.
        if (dot(WorldSun.xyz,WorldSun.xyz) <= .5 && Observation.x <= .5) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        int group = int(Color.a * 255. + .5);
        if (group == 1) p = SwarmA * p;
        else if (group == 2) p = SwarmB * p;
        else p = Swarm * p;
    }
    local = p.xyz;
    vec4 eye = ModelViewMat * p;
    if (layer == 6) {
        eye = ModelViewMat[3];
        eye.xy += UV0 * (StarRadius * 3.5);
    }
    if (material == 9 || material == 10 || material == 16) eye.xyz = ribbon();
    if (material == 11) eye.xyz = lens(p.xyz);
    if (material == 12) eye.xyz = guide();
    if (material == 28) {
        // Eye-facing light ribbons keep their width from both sides of the equator.
        float slope = seed*255. < 2.5 ? 1.30 : seed*255. < 3.5 ? .93 : 1.13;
        float tilt = seed*255. < 2.5 ? .04 : seed*255. < 3.5 ? .70 : -.73;
        vec3 right = vec3(cos(tilt),sin(slope)*sin(tilt),-cos(slope)*sin(tilt));
        vec3 up = vec3(0.,cos(slope),sin(slope));
        float a = 2.*PI*fract(UV0.x);
        vec3 center = Position.x*(cos(a)*right + sin(a)*up) + vec3(0.,Position.y,0.);
        eye = ModelViewMat*vec4(center*(Construction.w == 1. ? .89 : 1.),1.);
        vec3 tangent = cos(a)*up - sin(a)*right;
        vec3 side = cross(mat3(ModelViewMat)*tangent,eye.xyz);
        eye.xyz += side*inversesqrt(max(1.e-8,dot(side,side)))*UV0.y*.44;
    }
    view = eye.xyz;
    gl_Position = ProjMat * eye;
}
