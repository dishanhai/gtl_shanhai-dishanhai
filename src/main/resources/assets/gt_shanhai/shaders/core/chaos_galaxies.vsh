#version 150

uniform int GalaxyFocus;
uniform int LodPass;
uniform int HostCount;
uniform float HostDetail[16];
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D GalaxyFrames;
uniform sampler2D GalaxyOrder;
uniform float PocketRadius;
uniform vec2 GalaxyCutoff; // Visible rank limit and the width of its smooth transition.
uniform vec4 GalaxyMotion; // Time, activity, vertical projection pixels, detail.
flat out vec4 centerRadius;
flat out vec4 shape;
flat out vec4 motion;
flat out vec4 emission;
flat out vec3 frameX;
flat out vec3 frameY;
flat out vec3 frameZ;
flat out vec4 coverage;

void main() {
    int instanceId = GalaxyFocus >= 0 ? GalaxyFocus : PocketRadius > 0.0
            ? int(texelFetch(GalaxyOrder, ivec2(gl_InstanceID, 0), 0).r) : gl_InstanceID;
    vec4 c = texelFetch(GalaxyFrames, ivec2(instanceId, 0), 0);
    vec4 center = ModelViewMat * vec4(c.xyz, 1.0);
    float depth = -center.z;
    float pixels = c.w * GalaxyMotion.z / max(depth, .1);
    float widened = max(1.0, 1.15 / max(.01, pixels));
    float radius = c.w * 1.48 * widened;
    vec2 corner = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
    bool fullDetail = pixels > 64.0 && (2.0 - GalaxyMotion.w * .58) > 1.0;
    bool filtered = (LodPass == 1 && !fullDetail) || (LodPass == 2 && fullDetail);
    if (filtered || depth + radius <= 0.0) {
        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
        return;
    }
    vec4 orientation = texelFetch(GalaxyFrames, ivec2(instanceId, 2), 0);
    float visibility = GalaxyCutoff.x > 0.0
            ? smoothstep(0.0, max(.001, GalaxyCutoff.y), GalaxyCutoff.x - orientation.w) : 1.0;
    for (int i = 0; i < HostCount; ++i) {
        float host = HostDetail[i];
        if (int(host) == instanceId + 1) visibility *= 1.0 - 2.0 * fract(host);
    }
    if (visibility <= .001) {
        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
        return;
    }
    coverage = vec4(widened, 1.0 / (widened * widened), pixels, visibility);
    centerRadius = c;
    shape = texelFetch(GalaxyFrames, ivec2(instanceId, 4), 0);
    motion = texelFetch(GalaxyFrames, ivec2(instanceId, 5), 0);
    emission = texelFetch(GalaxyFrames, ivec2(instanceId, 6), 0);
    frameX = orientation.xyz;
    frameY = texelFetch(GalaxyFrames, ivec2(instanceId, 1), 0).xyz;
    frameZ = texelFetch(GalaxyFrames, ivec2(instanceId, 3), 0).xyz;
    if (depth <= radius + 0.2) {
        gl_Position = vec4(corner, 0.0, 1.0);
    } else {
        vec2 centerNdc = (ProjMat * center).xy / depth;
        vec2 extent = (abs(vec2(ProjMat[0][0], ProjMat[1][1])) + abs(centerNdc)) * radius / (depth - radius);
        gl_Position = vec4(clamp(centerNdc + corner * extent, -1.0, 1.0), 0.0, 1.0);
    }
}
