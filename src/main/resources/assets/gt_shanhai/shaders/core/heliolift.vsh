#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 uv;
out vec3 point;
out vec3 eye;
flat out vec3 normal;
flat out int material;

void main() {
    vec4 p = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * p;
    // Both light vectors and the VBO live in star-relative world space.
    point = Position;
    eye = transpose(mat3(ModelViewMat)) * -p.xyz;
    uv = UV0;
    normal = (round(Color.rgb * 255.0) - 128.0) / 127.0;
    material = int(round(Color.a * 255.0));
}
