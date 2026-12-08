#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform int GalaxyFocus;
uniform float PointDetail[16];
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D GalaxyFrames;
uniform sampler2D MatterAtlas;
uniform vec2 MatterGrid;
uniform float MatterWeight;
uniform vec4 Motion; // Local time, activity, projection scale, containment radius.
uniform vec4 CosmicEvent;
uniform vec2 CosmicActivity;
uniform float DetailTier;
uniform vec2 ProxyShape;
uniform float ClusterTier;
uniform vec2 Viewport;
out vec4 starColor;
flat out vec2 screenCenter;
flat out float projectedSize;

vec2 matterUv(vec2 cell, float layer) {
    float side = MatterGrid.x, columns = MatterGrid.y;
    vec2 tile = vec2(mod(layer, columns), floor(layer / columns));
    return (cell + tile * side + 0.5) / vec2(side * columns, side * side / columns);
}

float dustTransmission(vec3 star) {
    vec3 eye = -transpose(mat3(ModelViewMat)) * ModelViewMat[3].xyz;
    vec3 delta = star - eye;
    float distance = length(delta);
    if (distance <= .001) return 1.0;
    vec3 ray = delta / distance;
    float b = dot(eye, ray);
    float c = dot(eye, eye) - Motion.w * Motion.w;
    float entry = clamp(-b - sqrt(max(0.0, b * b - c)), 0.0, distance);
    float increment = (distance - entry) / 6.0;
    float optical = 0.0;
    for (int i = 0; i < 6; ++i) {
        vec3 p = eye + ray * (entry + (float(i) + .5) * increment);
        vec3 grid = clamp(.5 + p / (2.0 * Motion.w), 0.0, 1.0) * (MatterGrid.x - 1.0);
        float layer = floor(grid.z);
        vec3 front = textureLod(MatterAtlas, matterUv(grid.xy, layer), 0.0).gba;
        vec3 back = textureLod(MatterAtlas, matterUv(grid.xy, min(layer + 1.0, MatterGrid.x - 1.0)), 0.0).gba;
        optical += dot(mix(front, back, fract(grid.z)), vec3(.022, .33, .026));
    }
    return exp(-optical * increment * MatterWeight);
}

void main() {
    vec3 p = Position;
    int galaxy = int(floor(UV0.x)) - 1;
    if (GalaxyFocus >= 0 && galaxy != GalaxyFocus) {
        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
        gl_PointSize = 1.0;
        return;
    }
    float tierCode = fract(UV0.x) * 16.0;
    float rawTier = floor(tierCode);
    int body = int(round(fract(tierCode) * 32.0)) - 1;
    bool cluster = rawTier >= 8.0;
    float tier = rawTier - (cluster ? 8.0 : 0.0);
    float visible = smoothstep(0.0, 1.0, 1.0 + (cluster ? min(DetailTier, ClusterTier) : DetailTier) - tier);
    if (body >= 0) visible *= 1.0 - PointDetail[body];
    if ((cluster || body >= 0) && visible == 0.0) {
        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
        gl_PointSize = 1.0;
        return;
    }
    float luminosity = 1.0;
    if (galaxy >= 0) {
        vec4 center = texelFetch(GalaxyFrames, ivec2(galaxy, 0), 0);
        vec4 orbit = texelFetch(GalaxyFrames, ivec2(galaxy, 1), 0);
        vec3 offset = p - center.xyz;
        float height = dot(orbit.xyz, offset);
        float radial = length(offset - orbit.xyz * height) / center.w;
        float phase = chaosSpin(Motion.x, orbit.w, radial);
        float c = cos(phase), s = sin(phase);
        p = center.xyz + offset * c + cross(orbit.xyz, offset) * s
                + orbit.xyz * dot(orbit.xyz, offset) * (1.0 - c);
        luminosity += .034 * sin(phase + dot(Position, vec3(1.7, 2.2, -.9)));
    }
    if (CosmicEvent.w > 0.0 && (CosmicActivity.y < .5 || abs(CosmicActivity.y - 4.0) < .5)) {
        vec3 offset = (p - CosmicEvent.xyz) / CosmicEvent.w;
        luminosity += .70 * CosmicActivity.x * (1.0 - smoothstep(.04, 1.0, dot(offset, offset)));
    }
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
    float projected = UV0.y * Motion.z / max(0.1, gl_Position.w);
    // Keep unresolved flux visible. Large distant proxies remain subordinate to actual resolved surfaces.
    float shaped = mix(projected, projected * ProxyShape.x, smoothstep(.55, 2.5, projected));
    projected = min(shaped, ProxyShape.y);
    gl_PointSize = clamp(projected + 2.0, 4.0, 16.0);
    screenCenter = (.5 + .5 * gl_Position.xy / max(.01, gl_Position.w)) * Viewport;
    projectedSize = projected;
    float edge = 1.0 - smoothstep(Motion.w - 1.2, Motion.w - 0.1, length(p));
    float transmission = MatterWeight > .001 && gl_Position.w > 0.0 && edge * visible > .001
            ? dustTransmission(p) : 1.0;
    starColor = vec4(chaosLinear(Color.rgb), Color.a * Motion.y * luminosity * edge * visible * transmission);
}
