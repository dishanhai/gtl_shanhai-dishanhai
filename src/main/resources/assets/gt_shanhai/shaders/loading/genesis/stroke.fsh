#version 150

uniform int DepthOnly;
noperspective in vec3 stroke;
noperspective in vec4 tint;
out vec4 fragColor;

void main() {
    float d = abs(stroke.x) - stroke.y;
    float footprint = clamp(fwidth(stroke.x), .85, 1.42);
    float coverage = clamp(.5 - d / footprint, 0.0, 1.0) * clamp(1.0 + stroke.z, 0.0, 1.0);
    if (DepthOnly != 0 && (coverage < .56 || tint.a < .36)) discard;
    float alpha = tint.a * coverage;
    fragColor = vec4(tint.rgb * alpha, alpha);
}
