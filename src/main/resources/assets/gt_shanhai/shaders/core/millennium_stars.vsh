#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;

uniform mat4 ModelViewMat, ProjMat;
uniform mat4 Outer, Middle, Inner, Veil, Cage, Swarm, SwarmA, SwarmB;
uniform mat4 ShelterOrbit;
uniform vec4 WorldSun;
uniform vec2 Observation;
uniform float StarRadius;
uniform int BuiltShells, RingAssembly;
uniform float BarrierRadius;
uniform vec4 RainCycle;

out vec2 uv;
out vec3 local;
out vec3 view;
out float edge;
flat out int layer;
flat out int material;
flat out float seed;

uniform float Phase;
uniform vec2 StationAxis;

const float PI = 3.14159265;

vec3 azimuth(vec3 axis) {
    return normalize(cross(abs(axis.y) < .97 ? vec3(0,1,0) : vec3(1,0,0), axis));
}

// t runs from one submerged foot to the other, or from the star to an actual rotating receiver.
vec3 filament(float t, vec3 n, vec3 u, vec3 w, float phase, float reach) {
    float bow = sin(PI*t);
    if (material == 9) {
        // Both feet stay buried. The apex rises, leans with the rotation and rains back.
        float surge = .5+.5*cos(phase+Phase*12.);
        float lift = (3.45 + 4.25*surge) * bow * (1.+.11*sin(phase+t*6.28+Phase*9.));
        float span = (3.8 + 1.35*cos(phase*2.)) * cos(PI*t);
        float curl = (1.36*sin(5.*t+phase+Phase*7.) + .18*sin(t*13.-Phase*17.)) * bow;
        return n * (StarRadius-1.55+lift) + u * (span + bow*(1.3*sin(phase+Phase*8.)-.55)) + w*curl;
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
    // Cache one mesh for all installations. Only the installed hulls write depth or colour.
    if (layer >= BuiltShells && layer < 4) {
        gl_Position = vec4(2.,2.,2.,1.);
        return;
    }
    material = int(Color.g * 255.0 + 0.5);
    // Before IV, the authoritative hazard strips replace the decorative star arches.
    if (layer == 7 && (((material == 9 || material == 10) && BuiltShells < 4) || (material == 12 && RingAssembly == 0))) {
        gl_Position = vec4(2.,2.,2.,1.);
        return;
    }
    seed = Color.b;
    edge = Color.a;
    uv = UV0;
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
    vec4 p = vec4(Position, 1.0);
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
    view = eye.xyz;
    gl_Position = ProjMat * eye;
}
