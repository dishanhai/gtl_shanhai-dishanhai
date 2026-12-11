#version 150
uniform float HologramOpacity;
uniform float HologramTime;
uniform float HologramActivity;
in vec4 ink;
in vec2 mapUV;
in float activeInk;
out vec4 fragColor;
void main() {
    // Only the die and its stabilizer symbol breathe. The chart, route and room IDs remain still.
    float cursor = abs(mapUV.y - fract(HologramTime * .18));
    float scan = activeInk * HologramActivity * exp(-cursor * 18.0);
    float alpha = clamp(ink.a * HologramOpacity, 0.0, 1.0);
    vec3 colour = mix(ink.rgb, vec3(.88,.82,1.0), scan * .11);
    fragColor = vec4(colour, alpha);
}
