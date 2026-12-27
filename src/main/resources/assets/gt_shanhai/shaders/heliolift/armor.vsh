#version 150
uniform mat4 viewMatrix;
uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;
uniform vec3 cameraPosition;
in vec3 position;

in vec4 detail;
out vec3 vP;
out vec3 vLocal;
out vec4 vD;

void main() {
    vec4 p = modelMatrix*vec4(position, 1.);
    vP = p.xyz;
    vLocal = position;
    vD = detail;
    gl_Position = projectionMatrix*viewMatrix*p;
}
