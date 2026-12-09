#version 150
in vec3 Position;
in vec2 UV0;
uniform vec4 SkyCamera;
uniform vec2 SkyOptics;
uniform float PointScale;
out vec3 Color;
out float Flux;
out float Halo;

void main() {
    vec3 center = vec3(SkyCamera.xy * SkyCamera.z, SkyCamera.w);
    vec3 east = vec3(-SkyCamera.y, SkyCamera.x, 0.0);
    vec3 north = cross(center, east);
    float z = dot(Position, center);
    vec2 t = SkyOptics.x * vec2(SkyOptics.y, 1.0);
    // East is left looking toward the sky with north up. Behind-camera stars are clipped.
    gl_Position = z > 0.0 ? vec4(-dot(Position, east) / t.x, dot(Position, north) / t.y, 0.0, z)
                          : vec4(2.0, 2.0, 2.0, 1.0);
    float m = UV0.x, bv = UV0.y;
    Halo = 1.0 - smoothstep(-0.8, 1.45, m);
    gl_PointSize = PointScale * mix(3.05, 7.2, Halo);
    // Fixed display compression of relative V flux; no random twinkle or advertising photometric accuracy.
    Flux = min(1.20, 0.34 * pow(10.0, -0.22 * (m - 2.8)));
    vec3 hot = vec3(0.54, 0.72, 1.0), warm = vec3(1.0, 0.56, 0.33);
    Color = bv < -32.0 ? vec3(0.88) : mix(mix(hot, vec3(0.95, 0.98, 1.0),
            smoothstep(-0.30, 0.54, bv)), warm, smoothstep(0.54, 1.65, bv));
}
