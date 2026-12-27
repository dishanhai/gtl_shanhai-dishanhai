#version 150
uniform mat4 viewMatrix;
uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;
uniform vec3 cameraPosition;
in vec3 position;

out vec3 vN;
out vec3 vP;

void main() {
    vN = position;
    vP = (modelMatrix*vec4(position, 1.)).xyz;
    gl_Position = projectionMatrix*viewMatrix*vec4(vP, 1.);
}
