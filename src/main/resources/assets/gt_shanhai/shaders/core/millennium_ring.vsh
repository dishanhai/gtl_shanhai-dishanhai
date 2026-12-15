#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat, ProjMat;
// One 90-second cycle. y=0 also protects the loading cabin, whose tile IDs overlap the model IDs.
uniform vec2 FixtureMotion;

out vec2 uv;
out vec3 eye;
out float edge;
flat out int part;
flat out int face;

vec2 turn(vec2 v, float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, s, -s, c) * v;
}

// These models use the controller's frame. The physical ring reindexes every 30 ticks.
vec3 fixture(vec3 p, int kind, int paint, float id, out float signal) {
    float t = FixtureMotion.x;
    bool moving = FixtureMotion.y > 0.;
    float az;
    signal = .5;
    if (kind <= 6) {
        az = radians(45. + 90.*id);
        float side = sign(p.y);
        if (kind == 6) {
            vec3 center = vec3(4., side*15.5, 0.);
            vec3 local = p - center;
            // The two inclined windings rotate independently about the floating core.
            float spin = dot(local,local) > 5.35*5.35 ? -6.*t + .72 : 9.*t;
            p.xz = center.xz + turn(local.xz, side * (spin + id));
            p.y += .30 * sin(15.*t + az);
        }
        signal = .5 + .5*cos(15.*t - az - .33*abs(p.y));
        p.x += 150.;
    } else if (kind <= 8) {
        az = radians(22.5 + 45.*id);
        if (kind == 8) {
            // The three panels share a spindle, with a staggered opening and distinct end stops.
            float side = sign(p.y);
            float bank = abs(p.z) > 5. ? sign(p.z) : 0.;
            float reach = bank == 0. ? 33.15 : 25.45 + 1.35*bank;
            float phase = 5.*t - 2.*az - .58*bank;
            float open = moving ? smoothstep(-.94, .94, sin(phase)) : .61;
            float stop = bank == 0. ? 68. : 48. + 7.*bank;
            float angle = mix(17. + 5.*bank, stop, open);
            float root = 1. - smoothstep(.12,1.,p.x/reach);
            signal = (.23 + .77*open)*(.26 + .74*root);
            vec2 pin = vec2(0., 2.*side);
            p.xy = pin + turn(p.xy - pin, side * radians(angle));
        }
        p.x += 150.;
    } else if (kind == 9 || kind == 11 || kind == 12) {
        // Conduit, lamps and girders are already in the controller frame.
        if (kind == 11 && moving) signal = smoothstep(.28, 1., cos(30.*t - id*.52359878));
        return p;
    } else {
        // A service arc per drone. The smoothed turnaround gives it time to scan the rail.
        float side = id < 6. ? 1. : -1.;
        float lane = mod(id, 6.);
        float cycle = 4.*t + .83*id;
        float swing = sin(cycle);
        float stop = smoothstep(.71,.94,abs(swing));
        float center = 45. + 45.*lane + (lane >= 3. ? 45. : 0.);
        az = radians(center + 22.5*(2.*smoothstep(-.87,.87,swing)-1.));
        float altitude = 9.5 + .46*sin(12.*t + id) - .65*stop;
        signal = moving ? stop : 0.;
        if (paint == 13) {
            // Collapse the thin inspection ray into its emitter in flight and in reduced motion.
            vec3 lens = vec3(0., -1.04, -.36);
            float reach = clamp((lens.y-p.y)/7.36, 0., 1.);
            p.x += side*reach*2.65;
            p.z += reach*1.55*sin(27.*t + id);
            p.y += reach*(9.54-altitude);
            p = mix(lens, p, signal);
        }
        p.xy = vec2(138., 0.) + side*(p.xy + vec2(0.,altitude));
    }
    p.xz = turn(p.xz, -az);
    return p;
}

void main() {
    part = int(Color.r * 255. + .5);
    face = int(Color.g * 255. + .5);
    uv = UV0;
    edge = Color.a;
    vec3 model = Position;
    if (part >= 5 && FixtureMotion.y != 0.) {
        model = fixture(model, part, face, floor(Color.b * 255. + .5), edge);
    }
    vec4 p = ModelViewMat * vec4(model, 1.);
    eye = p.xyz;
    gl_Position = ProjMat * p;
}
