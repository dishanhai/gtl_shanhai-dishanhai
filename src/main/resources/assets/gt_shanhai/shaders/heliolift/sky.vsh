#version 150
uniform mat4 viewMatrix;
uniform mat4 projectionMatrix;
uniform mat4 modelMatrix;
uniform vec3 cameraPosition;

out vec3 vRay;

void main() {
    vec2 position = vec2((gl_VertexID<<1)&2, gl_VertexID&2)*2.-1.;
    // The star points use the full off-center projection. Undo the lens
    // shift for the procedural sky so the two move as a single celestial sphere.
    vec2 p = position.xy+projectionMatrix[2].xy;
    vRay = (vec4(p.x/projectionMatrix[0][0], p.y/projectionMatrix[1][1], -1., 0.)*viewMatrix).xyz;
    gl_Position = vec4(position.xy, 1., 1.);
}
