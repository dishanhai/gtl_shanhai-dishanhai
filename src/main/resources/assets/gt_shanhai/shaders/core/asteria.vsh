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
flat out float tile;
flat out float frontHeat;

const vec3 N[6] = vec3[6](vec3(0,0,1),vec3(1,0,0),vec3(0,0,-1),vec3(-1,0,0),vec3(0,1,0),vec3(0,-1,0));
const vec3 U[6] = vec3[6](vec3(1,0,0),vec3(0,0,-1),vec3(-1,0,0),vec3(0,0,1),vec3(1,0,0),vec3(1,0,0));
const vec3 V[6] = vec3[6](vec3(0,1,0),vec3(0,1,0),vec3(0,1,0),vec3(0,1,0),vec3(0,0,-1),vec3(0,0,1));

void main() {
    uvec4 data = texelFetch(Faces, ivec2(gl_InstanceID & 1023, gl_InstanceID >> 10), 0);
    float until = float(data.w & 65535u);
    if (Part == 3 && (Work.y < float(data.w >> 16u) || Work.y >= until)) {
        gl_Position = vec4(2.,2.,2.,1.);
        return;
    }
    ivec3 grid = ivec3(int(data.x) >> 16, int(data.x << 16u) >> 16, int(data.y) >> 16);
    int f = int((data.y >> 8u) & 255u);
    kind = int(data.y & 255u);
    float speed = float((data.z >> 8u) & 255u);
    tile = float(data.z >> 16u) + (speed > 0. ? mod(floor(Work.x / speed), 16.) : 0.);
    ao = float(data.z & 255u) / 255.;
    frontHeat = 1. - smoothstep(0., 1250., until - Work.y);
    uv = vec2(gl_VertexID >> 1, gl_VertexID & 1);
    if (Part >= 8) {
        // Layers 8+ reuse the exact emitter faces, including the telescoping collector rings.
        vec3 source = vec3(grid) + .535*N[f];
        if (Part == 10) source.y -= (grid.y > 26 ? 12. : 6.) * (1.-Work.w);
        point = mat3(Rotation)*source;
        normal = mat3(Rotation)*N[f];
        vec4 origin = ModelViewMat*vec4(point,1.);
        view = transpose(mat3(ModelViewMat)) * -origin.xyz;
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
    vec3 local = vec3(grid) + .5*N[f] + (uv.x-.5)*U[f] + (.5-uv.y)*V[f];
    if (Part == 2) local.y -= (grid.y > 26 ? 12. : 6.) * (1.-Work.w);
    if (Part == 3) {
        int r = (grid.x*57 + grid.y*89 + grid.z*107) ^ (grid.x*grid.y*47 + grid.z*grid.z*19);
        if ((r & 2) != 0) uv = 1. - uv;
        if ((r & 1) != 0) uv = vec2(1.-uv.y,uv.x);
    }
    sourcePoint = local;
    point = mat3(Rotation) * local;
    normal = mat3(Rotation) * N[f];
    vec4 eye = ModelViewMat * vec4(point,1.);
    view = transpose(mat3(ModelViewMat)) * -eye.xyz;
    gl_Position = ProjMat * eye;
}
