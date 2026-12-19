"""Export the announcement shader for Markdown. Requires ModernGL and Pillow."""
from argparse import ArgumentParser
from pathlib import Path

import moderngl
from PIL import Image

OUTPUT = Path(__file__).resolve().parent
SHADERS = OUTPUT.parents[2] / "src/main/resources/assets/gt_shanhai/shaders/core"
SIZE = (1200, 250)
FRAMES = 48
SPOTS = ("chaos", "harvester", "omega", "patterns", "nexus", "credits", "shell", "rings")
VERTEX = """#version 150
out vec2 uv;
void main() {
    // Read the bottom row first, in the same order as Minecraft's GUI coordinates.
    uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(uv * 2. - 1., 0., 1.);
}
"""


def export(context, source, spots, *, dark=False):
    destination = OUTPUT / "dark" if dark else OUTPUT
    destination.mkdir(exist_ok=True)
    size = (168, 168) if spots else SIZE
    if spots:
        # Reuse the game's inks, paper, stars and geometry helpers without shipping
        # the release-only illustrations in the client shader.
        header, entry, _ = source.partition("void main()")
        if not entry:
            raise ValueError("Missing announcement shader entry point")
        source = header + (OUTPUT / "spots.fsh").read_text("utf-8")
    else:
        source = source.replace("#version 150", "#version 150\n#define PRINT_STRIP", 1)
    program = context.program(vertex_shader=VERTEX, fragment_shader=source)
    quad = context.vertex_array(program, [])
    target = context.simple_framebuffer(tuple(2 * n for n in size))
    target.use()

    def frame(index):
        program["Phase"].value = index / FRAMES
        quad.render(vertices=3)
        return Image.frombytes("RGB", target.size, target.read(alignment=1)).resize(
            size, Image.Resampling.LANCZOS)

    def print_strip(name, frames, palette, *, repeat=False):
        pages = [image.quantize(palette=palette, dither=Image.Dither.NONE) for image in frames]
        pages[0].save(destination / (name + ".gif"), save_all=True, append_images=pages[1:],
                      duration=100, optimize=True, **({"loop": 0} if repeat else {}))

    # Fix the inks across frames to keep the sky and paper grain stationary.
    if spots:
        program["Dark"].value = dark
        for index, name in enumerate(SPOTS):
            program["Subject"].value = index
            # One short gesture. The still frame at either end is a complete drawing.
            phases = (0, 3, 5, 7, 8.5, 9.5, 10.25, 10.5)
            print_strip(name, (frame(i) for i in phases), frame(phases[-1]).quantize(96))
        return

    frames = [frame(i) for i in range(FRAMES)]
    palette = frames[0].quantize(96)
    print_strip("stars", frames, palette, repeat=True)
    print_strip("nightfall", frames[:8], palette)
    for name, center in (("millennium", 253), ("asteria", 947)):
        square = (center - 125, 0, center + 125, 250)
        print_strip(name, (page.crop(square).resize((120, 120), Image.Resampling.LANCZOS)
                           for page in frames), palette, repeat=True)


def main():
    parser = ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--spots", action="store_true", help="Only export the additional release illustrations")
    mode.add_argument("--dark-spots", action="store_true", help="Only export the dark README illustrations in dark/")
    options = parser.parse_args()
    with moderngl.create_standalone_context(require=320) as context:
        source = (SHADERS / "announcement_print.fsh").read_text("utf-8")
        if not options.spots and not options.dark_spots:
            export(context, source, False)
        export(context, source, True, dark=options.dark_spots)


if __name__ == "__main__":
    main()
