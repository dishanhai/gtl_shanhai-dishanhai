#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Pulse;
uniform vec4 FocusPose;
uniform vec4 Banks;
uniform vec4 StarFlux;

flat out int source;
out vec2 uv;
out vec3 eyeRay;
flat out vec3 centre;
flat out float phase;
flat out float power;

void main() {
    source = int(round(Color.r * 255.0));
    // Before ignition, only the collector and the paid pairs of jets are active.
    // The two focus planes and the gate only see the server-timed firing pulse.
    bool jet = source == 2 || source == 3 || source == 5 || source == 6 || source == 10 || source == 11;
    float stored = jet ? Banks[int(round(Color.b * 255.0))] * .77 :
                   (source == 0 || source == 12 ? StarFlux.w * .86 : 0.0);
    power = max(Pulse.y, stored);
    uv = UV0;
    vec3 origin = Position;
    vec2 plane = UV0;
    if (source == 7 || source == 8) {
        float a = source == 7 ? FocusPose.x : FocusPose.y;
        origin.x += source == 7 ? FocusPose.z : FocusPose.w;
        plane = mat2(cos(a), sin(a), -sin(a), cos(a)) * UV0;
    }
    vec3 eye = (ModelViewMat * vec4(origin, 1.0)).xyz;
    float scale = length(ModelViewMat[0].xyz);
    centre = eye / scale;
    phase = dot(Position,Position) > .001 ? dot(normalize(Position),vec3(0,4.1,8.7)) : 0.0;
    if ((source >= 7 && source <= 9) || source == 12) {
        float size = source == 7 ? 4.4 : source == 8 ? 2.2 : source == 9 ? 6.5 : 13.0;
        eye += mat3(ModelViewMat)*vec3(0.0, plane*size);
    } else if (source < 4) {
        float radius = source == 0 ? 15.0 : source == 1 ? 8.0 + Pulse.w * 2.0 :
                       source == 2 ? 6.8 : 5.0;
        // The corona is centred on the direction to the star even at the edge of the screen.
        vec3 forward = length(eye) > .0001 ? normalize(eye) : vec3(0,0,-1);
        vec3 axis = abs(forward.y) < .999 ? vec3(0,1,0) : vec3(0,0,1);
        vec3 u = normalize(cross(forward, axis));
        vec3 v = cross(u, forward);
        eye += (UV0.x * u + UV0.y * v) * (radius * scale);
    } else {
        // The local ray passes through the star. Its offset is perpendicular to the
        // plane containing both endpoints and the eye, including at oblique angles.
        vec3 axis = mat3(ModelViewMat) * Position;
        vec3 normal = cross(eye, axis);
        vec3 side = dot(normal, normal) > .000001 ? normalize(normal) : vec3(0.0, 1.0, 0.0);
        float width = source == 4 ? mix(4.5, 1.75, UV0.y) :
                      source == 5 ? 2.4 : source == 6 ? 1.7 : source == 10 ? 2.25 : 1.35;
        // Interpolate physical offsets, never normalised UVs across a tapered quad's diagonal.
        uv.x *= width;
        eye += side * (uv.x * scale);
    }
    eyeRay = eye / scale;
    gl_Position = ProjMat * vec4(eye, 1.0);
    if (source != 0 && power <= 0.0) gl_Position = vec4(2.0,2.0,2.0,1.0);
}
