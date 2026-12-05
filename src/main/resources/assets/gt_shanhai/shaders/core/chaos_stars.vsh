#version 150

#moj_import <gt_shanhai:chaos_color.glsl>
#moj_import <gt_shanhai:chaos_orbit.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform int GalaxyFocus;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D GalaxyFrames;
uniform vec4 Motion; // Local time, activity, projection scale, containment radius.
uniform float DetailTier;
uniform vec2 Viewport;
out vec4 starColor;
flat out vec2 screenCenter;
flat out float projectedSize;

void main() {
    vec3 p = Position;
    int galaxy = int(floor(UV0.x)) - 1;
    if (GalaxyFocus >= 0 && galaxy != GalaxyFocus) {
        gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
        gl_PointSize = 1.0;
        return;
    }
    float tier = fract(UV0.x) * 16.0;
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
    }
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
    float projected = UV0.y * Motion.z / max(0.1, gl_Position.w);
    gl_PointSize = clamp(projected + 2.0, 4.0, 16.0);
    screenCenter = (.5 + .5 * gl_Position.xy / max(.01, gl_Position.w)) * Viewport;
    projectedSize = projected;
    float edge = 1.0 - smoothstep(Motion.w - 1.2, Motion.w - 0.1, length(p));
    float visible = smoothstep(0.0, 1.0, 1.0 + DetailTier - tier);
    starColor = vec4(chaosLinear(Color.rgb), Color.a * Motion.y * edge * visible);
}
