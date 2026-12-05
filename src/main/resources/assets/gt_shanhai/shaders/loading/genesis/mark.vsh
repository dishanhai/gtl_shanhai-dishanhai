#version 150

uniform vec3 MarkFrame; // stage pixel dimensions and mark size
uniform vec4 MarkMotion; // construction, time, exit, enable morphing
in vec3 Position; // canonical SVG coordinates and layer
in vec3 Edge; // signed physical-pixel outset and coverage
in vec4 Color; // SVG ink and reveal coordinate
noperspective out vec4 material;
flat out float layer;
flat out float core;
flat out vec3 ink;

mat2 rotate(float angle) {
    float c = cos(angle), s = sin(angle);
    return mat2(c, s, -s, c);
}

void main() {
    layer = floor(Position.z);
    core = step(.25, fract(Position.z));
    ink = Color.rgb;
    float stage = MarkMotion.x;
    float delay = .018 * mod(layer, 5.0);
    float morph = smoothstep(.43 + delay, .79 + delay, stage);
    float grow = smoothstep(.015, .19, stage);
    float tilt = (1.0 - morph) * MarkMotion.w * (1.0 - core);
    float heading = -.68 + .25 * layer;
    // Rotate each foreshortened orbit into plane while opening the original
    // contour. Positive scale keeps interior triangles from folding or crossing.
    vec2 aspect = mix(vec2(1.0), vec2(1.28, .22 + .068 * mod(layer, 4.0)), tilt);
    mat2 projection = rotate(heading * tilt);
    vec2 shape = projection * (Position.xy * aspect) * mix(1.0, grow, core);
    vec2 normal = projection * (Edge.xy / aspect);
    vec2 pixel = shape * MarkFrame.z + .90 * normal * inversesqrt(max(1.0, dot(normal, normal)));
    vec2 clip = 2.0 * pixel / MarkFrame.xy;
    gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);
    material = vec4(Edge.z, morph, Color.a, length(Position.xy));
}
