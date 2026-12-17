#version 150

uniform sampler2D Scene;
uniform vec4 Viewport; // origin and extent in destination pixels
uniform vec4 Scale;    // inverse logical size, then half a source texel
uniform vec4 Panel;    // width, height and radius in logical units
uniform vec4 Optics;   // quality, borrowed source, pressure, fade out
uniform vec2 Pointer;  // top-left logical coordinates, negative when inactive
in vec2 uv;
out vec4 fragColor;

#moj_import <gt_shanhai:millennium_glass.glsl>

void main() {
    vec2 screen = (gl_FragCoord.xy - Viewport.xy) / Viewport.zw;
    vec2 delta = vec2(screen.x, 1.0 - screen.y) / Scale.xy - Pointer;
    fragColor = millenniumGlass(uv, Panel.xy, Panel.z, screen, Scale.xy, delta, float(Pointer.x >= 0.),
                                Optics.z, Optics.y * (1.0 - Optics.w));
}
