#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float HelioPhase;

flat out int role;
flat out float seed;
out float energy;
flat out float span;
out vec2 local;
flat out vec2 accent;
out vec3 field;

float sq(float x) { return x * x; }

void main() {
    // RGB stores role, channel and length in eighths. The corona carries diameter and coverage,
    // lens faces carry channel and incidence. All positions are relative to the star.
    vec3 data = floor(Color.rgb * 255.0 + 0.5);
    role = int(data.r);
    seed = data.g * 2.74;
    span = data.b * 0.125;
    local = UV0;
    energy = 1.0;
    accent = vec2(0.0);
    field = vec3(0.0);
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    float range = length(eye.xyz);
    vec3 ray = eye.xyz / max(0.0001, range);
    vec3 normal = mat3(ModelViewMat) * (Position / max(1.0, length(Position)));

    if (role == 7) {
        // Place the scattering layer just above the outer corners of the honeycomb.
        // UV.x goes from the front pole to the limb (0..1), then into the sky (1..2).
        float radius = data.g * 0.5 + 1.9;
        float distanceRatio = range / radius;
        energy = smoothstep(0.5, 0.94, Color.b) * smoothstep(1.25, 2.0, distanceRatio);
        if (energy <= 0.0) {
            gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        vec3 axis = abs(ray.y) > 0.99 ? vec3(1, 0, 0) : vec3(0, 1, 0);
        vec3 u = normalize(cross(ray, axis));
        vec3 radial = cos(UV0.y) * u + sin(UV0.y) * cross(ray, u);
        float theta = min(1.0, UV0.x) * acos(1.0 / distanceRatio);
        float outside = 0.69 * max(0.0, UV0.x - 1.0);
        vec3 offset = (1.0 + outside) * sin(theta) * radial - cos(theta) * ray;
        eye.xyz += radius * offset;
        // The field is fixed to the world even when looking straight down the polar axis.
        field = offset * mat3(ModelViewMat);
        float facing = UV0.x >= 1.0 ? 0.0 : max(0.0, -dot(offset, normalize(eye.xyz)));
        local = vec2(facing, outside);
    } else if (role == 8) {
        // Real faces in the channel buffer share the arrival pulse of the two endpoints.
        energy = Color.b * (0.78 + 0.22 * cos(6.0 * HelioPhase - seed));
    } else if (role == 0) {
        // World-space beam. Only its cross section faces the viewer. Foreshortening is continuous.
        vec3 side = cross(ray, normal);
        float aperture = length(side);
        local *= vec2(span, 1.65);
        eye.xyz += side * (2.25 * local.y / max(0.001, aperture));
        energy = smoothstep(0.025, 0.28, aperture);
    } else {
        float size;
        float farView = smoothstep(15.0, 85.0, range);
        float facing = clamp(-dot(normal, ray), -1.0, 1.0);
        if (role == 1) {
            // The two optical contacts are recessed into the collector faces.
            float pulse = 0.5 + 0.5 * cos(6.0 * HelioPhase - seed);
            size = mix(4.2, 8.2, farView);
            energy = (0.89 + 0.21 * pulse) * mix(0.61, 1.0, farView);
            accent = vec2(farView, pulse);
            eye.xyz -= ray * (0.080 + 0.44 * farView);
        } else {
            // Advance past the emitting cube. Only distant glow can spread over the adjacent trim.
            vec3 dir = abs(ray * mat3(ModelViewMat));
            float advance = 0.5 / max(0.5, max(dir.x, max(dir.y, dir.z)));
            eye.xyz -= ray * (advance + 0.025 + 0.53 * farView);
            if (role == 2 || role == 3) {
                // Apparent radius comes from the angle of the surface to the camera ray.
                // A slow magnetic wave traverses the real grid, strongest in a broken belt.
                float longitude = dot(Position, vec3(0.073, 0.052, -0.045));
                float drift = dot(Position, vec3(-0.041, 0.069, 0.077));
                float tide = sin(longitude - 2.0 * HelioPhase);
                float front = cos(drift - 3.0 * HelioPhase + 0.47 * tide);
                float belt = exp(-27.0 * sq(facing - 0.74 - 0.095 * tide));
                float spark = pow(0.5 + 0.5 * front, 7.0);
                float crown = belt * (0.69 + 0.31 * front) + 0.19 * spark;
                float limb = smoothstep(0.015, 0.48, facing);
                energy = (0.31 + 0.073 * tide + 0.86 * crown) * (0.18 + 0.82 * limb)
                       * mix(0.26, 1.0, farView);
                size = role == 3 ? mix(1.9, 3.85, farView) : mix(1.26, 1.88, farView);
                accent = vec2(crown, size);
            } else {
                // Distinguish inner, star-facing ports from the small red lights on the outer truss.
                float angle = abs(Position.y) < 5.0 ? atan(Position.z + 0.0001, Position.x)
                                                     : atan(Position.y, length(Position.xz) + 0.0001);
                float along = dot(Position, vec3(0.062, 0.034, -0.055));
                float passing = 0.5 + 0.5 * cos(6.0 * angle - 3.0 * HelioPhase + along);
                float flash = pow(passing, 7.0);
                if (role == 6) {
                    float inward = 1.0 - smoothstep(-0.55, 0.64, facing);
                    size = mix(1.75, 3.3 + 1.3 * inward, farView);
                    energy = (0.10 + 0.35 * inward + 0.41 * flash) * mix(0.37, 1.0, farView);
                    accent = vec2(inward, flash);
                } else {
                    size = role == 5 ? 2.08 : 1.32;
                    energy = (0.24 + 0.80 * flash) * (role == 5 ? 1.0 : 0.54);
                }
            }
        }
        energy *= smoothstep(0.8, 4.0, range);
        if (energy == 0.0) {
            gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
            return;
        }
        eye.xy += size * UV0;
    }
    gl_Position = ProjMat * eye;
}
