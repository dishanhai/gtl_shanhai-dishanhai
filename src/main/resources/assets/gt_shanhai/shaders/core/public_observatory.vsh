#version 150

in vec3 Position;
in vec2 UV0;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 Scene;
uniform vec2 Camera;
uniform vec3 Repose;
uniform vec3 ReposeEye;
uniform vec3 ReposeView;

out vec2 uv;
out vec3 structurePosition;
out vec3 structureLocal;
flat out int structurePart;
flat out int reposeObject;
out vec3 reposeNormal;

const float tau = 6.283185307;

vec3 cabinStructure(int instance) {
    float aspect = Scene.x;
    float depth = .060 + Position.z * .112;
    if (instance < 24) {
        // Curved front and back faces share the same edges between adjoining beam segments.
        float s = (float(instance) + .5 + Position.x) * .080 - .96;
        float s2 = s * s;
        float arch = .105 + .125 * s2 + .16 * s2 * s2;
        structurePart = 0;
        return vec3(s * aspect * .5, arch - .023 + Position.y * .023 + Position.z * .013, depth);
    }
    int section = (instance - 24) % 10;
    float side = instance < 34 ? -1.0 : 1.0;
    float y = .269 + (float(section) + .5 + Position.y) * .077;
    float bend = (y - .28) * 3.2;
    float edge = .968 - .092 * exp(-bend * bend) - .08 * smoothstep(.54, .89, y);
    float flare = .042 * smoothstep(.70,.90,y);
    float x = (edge + .042 + flare) * aspect * .5 + Position.x * .029 - Position.z * .021;
    structurePart = 1;
    return vec3(side * x, y, depth);
}

vec3 projectorStructure(int instance) {
    int shelf = instance / 28;
    float angle = (float(instance % 28) + .5 + Position.x) * (tau / 28.0);
    float outer = shelf == 0 ? .140 : (shelf == 1 ? .116 : .127);
    float y = shelf == 0 ? .908 : (shelf == 1 ? .894 : .881);
    vec2 direction = vec2(cos(angle), sin(angle));
    vec2 sq = direction * direction;
    float shape = shelf == 0 ? inversesqrt(sqrt(dot(sq,sq))) : 1.0;
    vec2 ring = (outer - (.5 + Position.y) * .018) * direction * shape;
    structurePart = shelf + 2;
    float scale = min(1.0, Scene.x * 1.15);
    return vec3(ring.x * scale, y + ring.y * .124 + Position.z * .011,
        .044 - ring.y * .30 - Position.z * .006);
}

void main() {
    uv = UV0;
    structurePosition = vec3(0);
    structureLocal = vec3(0);
    structurePart = 0;
    reposeObject = 0;
    reposeNormal = vec3(0.0);
    if (Scene.w < 8.0) {
        gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
        return;
    }
    if (Repose.x > .5) {
        structurePart = int(UV0.x);
        reposeObject = int(UV0.y);
        structureLocal = vec3(fract(UV0) * 2.0, 0.0);
        if (structurePart != 11 && dot(structureLocal.xy,structureLocal.xy) > .000001) {
            vec2 oct = (structureLocal.xy - .5) / .498;
            reposeNormal = vec3(oct,1.0-abs(oct.x)-abs(oct.y));
            if (reposeNormal.z < 0.0) reposeNormal.xy = (1.0-abs(oct.yx)) * mix(vec2(-1),vec2(1),step(0.0,oct));
            reposeNormal = normalize(reposeNormal);
        }
        vec3 point = Position;
        if (structurePart == 6) {
            float bend = clamp(point.y - .64, 0.0, 1.2);
            point.xz += bend * bend * .020 * vec2(sin(Scene.y * 1.25 + point.z),cos(Scene.y * .81 + point.x));
        }
        structurePosition = point;
        vec3 delta = point - ReposeEye;
        float cy = cos(ReposeView.x), sy = sin(ReposeView.x);
        float cp = cos(ReposeView.y), sp = sin(ReposeView.y);
        float forward = dot(delta.xz, vec2(sy,cy));
        float depth = cp * forward + sp * delta.y;
        vec2 plane = vec2(dot(delta.xz, vec2(cy,-sy)), sp * forward - cp * delta.y);
        vec2 uvTimesDepth = .5 * depth + .5 * plane / (ReposeView.z * vec2(Scene.x, 1.0));
        gl_Position = ProjMat * ModelViewMat * vec4(uvTimesDepth, 0.0, depth);
        gl_Position.z = 1.00535 * depth - .16043; // near .08 m, far 30 m
        return;
    }
    vec3 point = Scene.w == 8.0 ? cabinStructure(gl_InstanceID) : projectorStructure(gl_InstanceID);
    structureLocal = Position;
    structurePosition = vec3(point.xy, -point.z);
    vec2 origin = vec2(0.0, Scene.w == 8.0 ? .53 : .889);
    vec2 view = (point.xy - origin) / (1.0 + point.z * .87) + origin
        + Camera * (1.0 - point.z * 1.3);
    uv = vec2(.5 + view.x / Scene.x, view.y);
    gl_Position = ProjMat * ModelViewMat * vec4(uv, 0.0, 1.0);
    gl_Position.z = (point.z * 2.0 - 1.0) * gl_Position.w;
}
