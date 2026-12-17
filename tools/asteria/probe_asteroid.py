"""Exercise the shipped asteroid shaders without a game, world, CPU culling or beam traversal.

Requires ModernGL 5, NumPy and Pillow. Only --movie needs imageio-ffmpeg.
The same immutable mesh is submitted on every frame, including the empty last frame.
"""
import argparse
import gzip
import hashlib
import io
from pathlib import Path
import struct
from zipfile import ZipFile

import moderngl as gl
import numpy as np
from PIL import Image

from columns import decode


def camera(width, height):
    eye = np.array([39., 39., 99.])
    back = eye / np.linalg.norm(eye)
    right = np.cross([0., 1., 0.], back)
    right /= np.linalg.norm(right)
    view = np.eye(4)
    view[:3, :3] = [right, np.cross(back, right), back]
    view[:3, 3] = -view[:3, :3] @ eye
    scale = 1. / np.tan(np.deg2rad(20.))
    near, far = .1, 256.
    proj = np.array([[scale * height / width, 0, 0, 0], [0, scale, 0, 0],
                     [0, 0, -(far + near) / (far - near), -2 * near * far / (far - near)],
                     [0, 0, -1, 0]])
    return view, proj


def probe(jar, movie):
    width, height = 1600, 1200
    ctx = gl.create_standalone_context(require=330)
    print(ctx.info["GL_RENDERER"], "SHA-256", hashlib.sha256(jar.read_bytes()).hexdigest())
    base = "assets/gt_shanhai/"
    with ZipFile(jar) as package:
        shader = base + "shaders/core/asteria."
        program = ctx.program(vertex_shader=package.read(shader+"vsh").decode(),
                              fragment_shader=package.read(shader+"fsh").decode())
        path = base + "asteria/asteroid.bin"
        raw = (gzip.decompress(package.read(path + ".gz")) if path + ".gz" in package.namelist()
               else decode(package.read(path + ".xz")))
        magic, count = struct.unpack_from(">4sI", raw)
        if magic != b"ASR1" or not 0 < count <= 512000 or len(raw) != 8 + count * 16:
            raise ValueError("Invalid asteroid face texture")
        with Image.open(io.BytesIO(package.read(base+"asteria/atlas.png"))) as image:
            atlas = ctx.texture(image.size, 4, image.convert("RGBA").tobytes())
    rows = (count + 1023) // 1024
    data = np.zeros((rows * 1024, 4), dtype=np.uint32)
    data[:count] = np.frombuffer(raw, dtype=">u4", offset=8).reshape(count, 4)
    mesh = ctx.texture((1024, rows), 4, data.tobytes(), dtype="u4")
    atlas.filter = mesh.filter = gl.NEAREST, gl.NEAREST
    target = ctx.simple_framebuffer((width, height), components=4)
    target.use()
    ctx.enable_only(gl.DEPTH_TEST | gl.CULL_FACE)
    atlas.use(0)
    mesh.use(1)
    program["Atlas"] = 0
    program["Faces"] = 1
    program["Part"] = 3
    model, projection = camera(width, height)
    for name, matrix in (("ModelViewMat", model), ("ProjMat", projection), ("Rotation", np.eye(4)),
                         ("HitsA", np.zeros((4, 4))), ("HitsB", np.zeros((4, 4)))):
        program[name].write(matrix.T.astype("f4").tobytes())
    vao = ctx.vertex_array(program, [])

    def draw(cut, tick=0., power=1.):
        target.clear(.015, .018, .034, 0.)
        program["Work"].value = (tick, float(cut), power, 0.)
        vao.render(mode=gl.TRIANGLE_STRIP, vertices=4, instances=count)

    # Hold time, camera and lighting fixed. Only the uniform Work.y changes.
    previous = None
    for cut in (0, 16384, 32768, 49152, 65534, 65535):
        draw(cut)
        rgba = target.read(components=4)
        mask = np.frombuffer(rgba, dtype="u1").reshape(height, width, 4)[:, :, 3] > 0
        print("threshold", cut, "instances", count, "occupied pixels", mask.sum(),
              "RGBA SHA-256", hashlib.sha256(rgba).hexdigest())
        if (cut < 65535) != mask.any() or mask[[0, -1]].any() or mask[:, [0, -1]].any():
            raise AssertionError("Missing surface, clipped model or residual pixels")
        if previous is None:
            first = rgba
        elif mask.sum() >= previous.sum() or np.any(mask & ~previous):
            raise AssertionError("Excavation added material")
        previous = mask
    draw(0)
    if target.read(components=4) != first or ctx.error != "GL_NO_ERROR":
        raise AssertionError("Restart did not reproduce the initial asteroid")
    if movie:
        import imageio_ffmpeg
        if movie.exists():
            raise FileExistsError(movie)
        writer = imageio_ffmpeg.write_frames(
            str(movie), (width, height), fps=30, codec="libx264", quality=None,
            output_params=["-vf", "vflip", "-preset", "fast", "-threads", "4", "-crf", "16", "-movflags", "+faststart"])
        writer.send(None)
        try:
            for frame in range(480):
                phase = frame / 480.
                cut = int(65535 * min(1., max(0., (phase - .08) / .775)))
                u = min(1., phase / .065)
                draw(cut, 320. * phase, u * u * (3. - 2. * u))
                writer.send(target.read(components=3))
        finally:
            writer.close()
        if not movie.stat().st_size or ctx.error != "GL_NO_ERROR":
            raise RuntimeError("Movie export failed")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--movie", type=Path)
    options = parser.parse_args()
    probe(options.jar, options.movie)
