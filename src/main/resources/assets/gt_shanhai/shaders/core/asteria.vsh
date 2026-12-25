#version 150

uniform usampler2D Faces;
uniform mat4 ModelViewMat, ProjMat, Rotation;
uniform vec4 Work; // ticks, removed mass threshold, reactor load, focus extension
uniform int Part;
out vec2 uv;
out vec3 point;
out vec3 view;
out vec3 sourcePoint;
flat out vec3 normal;
flat out int kind;
flat out float ao;
flat out vec3 tiles;
flat out float frontHeat;

vec3 toEye(vec4 p) {
    // The terminal is orthographic. Off-axis faces see the same eye direction
    // as the centre, even when focusing on one end of the ring.
    vec3 ray = ProjMat[3][3] == 1. ? vec3(0.,0.,1.) : -p.xyz;
    return transpose(mat3(ModelViewMat)) * ray;
}

void main() {
    int faceIndex = (gl_VertexID >> 2) + gl_InstanceID;
    uvec4 data = texelFetch(Faces, ivec2(faceIndex & 1023, faceIndex >> 10), 0);
    float until = float(data.w & 65535u);
    if (Part == 3 && (Work.y < float(data.w >> 16u) || Work.y >= until)) {
        gl_Position = vec4(2.,2.,2.,1.);
        return;
    }
    ivec3 grid = ivec3(int(data.x) >> 16, int(data.x << 16u) >> 16, int(data.y) >> 16);
    int f = int((data.y >> 8u) & 255u);
    // The six ASR1 faces are +Z, +X, -Z, -X, +Y, -Y.
    vec3 n = vec3(float(f == 1) - float(f == 3), float(f == 4) - float(f == 5), float(f == 0) - float(f == 2));
    vec3 u = f < 4 ? vec3(n.z, 0., -n.x) : vec3(1.,0.,0.);
    vec3 v = f < 4 ? vec3(0.,1.,0.) : vec3(0.,0.,-n.y);
    kind = int(data.y & 255u);
    float speed = float((data.z >> 8u) & 255u);
    float base = float(data.z >> 16u);
    tiles = vec3(base, base, 0.);
    if (speed > 0.) {
        float frame = mod(Work.x / speed, 16.);
        tiles = vec3(base + floor(frame), base + mod(floor(frame) + 1., 16.), fract(frame));
    }
    ao = float(data.z & 255u) / 255.;
    frontHeat = 1. - smoothstep(0., 1250., until - Work.y);
    uv = vec2((gl_VertexID >> 1) & 1, gl_VertexID & 1);
    if (Part >= 8) {
        // Layers 8+ reuse the exact emitter faces, including the telescoping collector rings.
        vec3 source = vec3(grid) + .535*n;
        if (Part == 10) source.y -= (grid.y > 26 ? 12. : 6.) * (1.-Work.w);
        point = mat3(Rotation)*source;
        normal = mat3(Rotation)*n;
        vec4 origin = ModelViewMat*vec4(point,1.);
        view = toEye(origin);
        float facing = dot(normalize(view),normal);
        if (facing <= .025 || origin.z > -.15) {
            gl_Position = vec4(2.,2.,2.,1.);
            return;
        }
        frontHeat = smoothstep(.025,.70,facing)*smoothstep(.15,2.,-origin.z);
        float radius = (kind == 2 ? 1.75 : kind == 30 ? 2.05 : 2.45);
        radius *= clamp(-origin.z*.145,.24,1.);
        origin.xy += (uv*2.-1.)*radius;
        gl_Position = ProjMat*origin;
        return;
    }
    vec3 local = vec3(grid) + .5*n + (uv.x-.5)*u + (.5-uv.y)*v;
    if (Part == 2) local.y -= (grid.y > 26 ? 12. : 6.) * (1.-Work.w);
    if (Part == 3) {
        int r = (grid.x*57 + grid.y*89 + grid.z*107) ^ (grid.x*grid.y*47 + grid.z*grid.z*19);
        if ((r & 2) != 0) uv = 1. - uv;
        if ((r & 1) != 0) uv = vec2(1.-uv.y,uv.x);
    }
    sourcePoint = local;
    point = mat3(Rotation) * local;
    // The ore can scale in as it is seated; keep its unit lighting normal unchanged.
    normal = Part == 3 ? n : mat3(Rotation) * n;
    vec4 eye = ModelViewMat * vec4(point,1.);
    view = toEye(eye);
    gl_Position = ProjMat * eye;
}
