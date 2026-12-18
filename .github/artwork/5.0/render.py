"""Export the announcement shader for Markdown. Requires ModernGL and Pillow."""
from pathlib import Path

import moderngl
from PIL import Image

OUTPUT = Path(__file__).resolve().parent
SHADERS = OUTPUT.parents[2] / "src/main/resources/assets/gt_shanhai/shaders/core"
SIZE = (1200, 250)
FRAMES = 48
VERTEX = """#version 150
out vec2 uv;
void main() {
    // Read the bottom row first, in the same order as Minecraft's GUI coordinates.
    uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(uv * 2. - 1., 0., 1.);
}
"""


def main():
    context = moderngl.create_standalone_context(require=320)
    program = context.program(vertex_shader=VERTEX,
                              fragment_shader=(SHADERS / "announcement_print.fsh").read_text("utf-8"))
    quad = context.vertex_array(program, [])
    target = context.simple_framebuffer(tuple(2 * n for n in SIZE))
    target.use()

    def frame(index):
        program["Phase"].value = index / FRAMES
        quad.render(vertices=3)
        return Image.frombytes("RGB", target.size, target.read(alignment=1)).resize(
            SIZE, Image.Resampling.LANCZOS)

    # Fix the inks across frames to keep the sky and paper grain stationary.
    palette = frame(0).quantize(96)

    def print_strip(name, frames):
        pages = [image.quantize(palette=palette, dither=Image.Dither.NONE) for image in frames]
        pages[0].save(OUTPUT / (name + ".gif"), save_all=True, append_images=pages[1:],
                      duration=100, loop=0, optimize=True)

    frames = [frame(i) for i in range(FRAMES)]
    print_strip("stars", frames)
    for name, center in (("millennium", 253), ("asteria", 947)):
        square = (center - 125, 0, center + 125, 250)
        print_strip(name, (page.crop(square).resize((120, 120), Image.Resampling.LANCZOS)
                           for page in frames))


if __name__ == "__main__":
    main()
