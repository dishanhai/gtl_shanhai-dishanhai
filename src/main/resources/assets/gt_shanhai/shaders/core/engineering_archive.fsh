#version 150

in vec2 uv;
out vec4 fragColor;
uniform vec4 Scene;
uniform vec2 Pointer;
uniform vec4 Weights;
uniform int Mode;
uniform sampler2D ArchiveFrame;

float trace(float d, float softness) {
    return 1.0 - smoothstep(0.0, max(fwidth(d) * 1.55, softness), abs(d));
}

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(113.53, 71.23))) * 36453.874);
}

void main() {
    if (Mode == 2) {
        fragColor = texture(ArchiveFrame, vec2(uv.x, 1.0 - uv.y));
        return;
    }
    vec2 p = (uv - 0.5) * vec2(Scene.x, 1.0) + Pointer * .024;
    vec3 color = mix(vec3(.022,.035,.059), vec3(.060,.105,.151), exp(-dot(p,p) * 2.6));
    float t = Scene.y * .02617994;
    vec2 grid = abs(fract(p * 12.0 + .5) - .5);
    float coordinates = trace(grid.x, .003) + trace(grid.y, .003);
    vec2 orbit = p + vec2(-.26,.09);
    float rings = trace(length(orbit * vec2(.84,1.38)) - .46,.001)
                + trace(length(orbit * vec2(.84,1.38)) - .66,.001);
    vec2 cell = p * 24.0;
    vec2 id = floor(cell);
    vec2 pin = vec2(hash(id), hash(id + 8.0)) * .66 + .17;
    float star = step(.94, hash(id - 3.0)) * (1.0 - smoothstep(.015,.075,length(fract(cell) - pin)));
    vec2 diagonal = mat2(.8,.6,-.6,.8) * p;
    float network = trace(abs(diagonal.x) + .57 * abs(diagonal.y) - .41,.002)
                  + trace(abs(diagonal.y) + .58 * abs(diagonal.x) - .66,.002);
    float timeGrid = trace(grid.x,.004) * (.38 + .62 * pow(.5 + .5 * sin(p.y * 14.0 - t * 3.0),5.0));
    float topology = trace(length(diagonal * vec2(.72,1.45)) - .48 + .055 * cos(diagonal.x * 14.0 + t),.002);
    color += coordinates * vec3(.008,.021,.032) * (.25 + Weights.y * .65);
    color += rings * vec3(.018,.043,.062) * (.27 + Weights.y);
    color += star * vec3(.11,.17,.22);
    if (Scene.z > .5) {
        color += network * vec3(.020,.056,.067) * Weights.x;
        color += timeGrid * vec3(.035,.048,.060) * Weights.z;
        color += topology * vec3(.059,.046,.087) * Weights.w;
        color += exp(-dot(orbit, orbit) * 4.0) * vec3(.018,.024,.038) * (.8 + .2 * cos(t));
    }
    fragColor = vec4(mix(vec3(.020,.032,.052), color, Scene.w), 1.0);
}
