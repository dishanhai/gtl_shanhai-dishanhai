#version 150
in vec2 uv;
out vec4 color;
// @world-sky

void main() {
    color = vec4(worldSky(uv), 1.);
    gl_FragDepth = 1.;
}
