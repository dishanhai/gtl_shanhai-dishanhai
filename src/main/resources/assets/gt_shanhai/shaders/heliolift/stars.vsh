#version 150
uniform mat4 viewMatrix;
uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;
uniform vec3 cameraPosition;
in vec3 position;

in vec3 stellar;
uniform float uHeight;
out vec3 vA;

void main() {
    vA = stellar;
    float luminosity = pow(stellar.x, 98.);
    vec4 p = viewMatrix*vec4(position+cameraPosition, 1.);
    gl_Position = projectionMatrix*p;
    gl_Position.z = gl_Position.w;
    gl_PointSize = max(2., (2.5+luminosity*13.4+pow(stellar.x, 5.)*1.23)*uHeight/950.);
}
