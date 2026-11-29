#version 150

uniform vec3 MarkFrame; // stage pixel dimensions and mark size
uniform vec4 MarkMotion; // construction, time, exit, enable morphing
in vec3 Position; // canonical SVG coordinates and layer
in vec3 Edge; // signed physical-pixel outset and coverage
in vec2 Color; // contour and reveal coordinate
noperspective out vec3 material;
flat out float layer;
flat out float contour;

mat2 rotate(float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, s, -s, c);
}

void main() {
    layer = Position.z;
    contour = Color.x;
    float stage = MarkMotion.x;
    float core = 1.0 - step(.1, abs(layer - 3.0));
    float delay = .019 * mod(Color.x + layer, 4.0);
    float morph = smoothstep(.43 + delay, .79 + delay, stage);
    float grow = smoothstep(.015, .19, stage);
    float tilt = (1.0 - morph) * MarkMotion.w * (1.0 - core);
    float heading = -.62 + .42 * Color.x + .29 * layer;
    // Rotate each foreshortened orbit into plane while opening the original
    // contour. Positive scale keeps interior triangles from folding or crossing.
    vec2 aspect = mix(vec2(1.0), vec2(1.36, .16 + .073 * mod(Color.x + layer, 4.0)), tilt);
    mat2 projection = rotate(heading * tilt);
    vec2 shape = projection * (Position.xy * aspect) * mix(1.0, grow, core);
    vec2 normal = projection * (Edge.xy / aspect);
    vec2 pixel = shape * MarkFrame.z + .90 * normal * inversesqrt(max(1.0, dot(normal, normal)));
    vec2 clip = 2.0 * pixel / MarkFrame.xy;
    float depth = mix(.40 + .25 * sin(Position.x * 7.0 + layer), .96 + .004 * layer, morph);
    gl_Position = vec4(clip.x, -clip.y, -depth * .58, 1.0);
    material = vec3(Edge.z, morph, Color.y);
}
