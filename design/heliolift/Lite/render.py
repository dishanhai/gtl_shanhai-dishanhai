"""Render the Lite blueprints with the WebGL viewer's shaders and Builder textures."""
import base64
from io import BytesIO
import json
import math
import subprocess
import sys

import moderngl as gl
import numpy as np
from PIL import Image

from Live.build import HERE as LIVE, LITE, atlas, cells, shaders
from construct import TYPES
from ctm import FRAMES, planar_masks
from materials import BASE, I

DURATION = 18
FPS = 30
SHADERS = shaders()


def shader(filename):
    """Only translate the GLSL ES preamble for the desktop OpenGL context."""
    source = SHADERS[filename]
    return '\n'.join(line for line in source.replace('#version 300 es', '#version 330').splitlines()
                     if not line.startswith('precision '))


def geometry(table):
    """Match Live/surface.js, including the six independent joins and four shadow probes."""
    pos = table[:, :3]
    faces = table[:, 3]
    family = np.asarray(BASE)[faces]
    masks = planar_masks(pos, family)
    cell, side = np.nonzero(masks >= 0)
    points = pos - pos.min(axis=0) + 1
    occupied = np.zeros(points.max(axis=0) + 2, dtype=bool)
    occupied[tuple(points.T)] = True
    axes = np.asarray(list(FRAMES.values()))
    rows = np.empty((len(cell), 8), dtype='i2')
    rows[:, :3] = pos[cell]
    rows[:, 3] = side
    rows[:, 4] = faces[cell]
    rows[:, 5] = masks[cell, side]
    rows[:, 6] = family[cell]
    rows[:, 7] = 0
    front = points[cell] + axes[side, 0]
    for axis in (1, 2):
        direction = axes[side, axis]
        rows[:, 7] += occupied[tuple((front - direction).T)]
        rows[:, 7] += occupied[tuple((front + direction).T)]
    return rows


def channels(table, spec):
    """Trace the supplied centred tier in its original orientation, as in Live/ports.js."""
    plane = {(x, y, z): BASE[face] for x, y, z, face in table if y == 0 or x == z == 0}

    def lens(point):
        return point[3] == 'flare' and plane.get(tuple(point[:3])) == I['flare']

    return [(beam['start'], beam['end']) for beam in spec['beams']
            if any(map(lens, beam['sources'])) and any(map(lens, beam['sinks']))
            and all(tuple(p) not in plane for p in beam['path'])]


class Scene:
    def __init__(self, tier, size, ss=2):
        self.tier, self.size = tier, size
        self.radius, self.belt = (v / 2 for v in TYPES[tier][:2])
        spec = json.loads((LIVE / 'beams.json').read_text(encoding='utf-8'))[tier]
        table = cells(tier)
        mesh = geometry(table)
        self.beams = channels(table, spec)
        self.ctx = c = gl.create_standalone_context(require=330)

        def program(vs, fs):
            return c.program(vertex_shader=shader(vs + '.vert'), fragment_shader=shader(fs + '.frag'))

        self.opaque = program('hull', 'hull')
        self.fx = program('lift', 'lift')
        self.grade = program('quad', 'compose')
        stars = program('quad', 'deep')
        self.solid = c.vertex_array(self.opaque, [(c.buffer(mesh), '4i2 4i2 /i', 'cell', 'finish')])
        self.visible = len(mesh)
        endpoints = np.asarray(self.beams, dtype='f4') if self.beams else np.zeros(6, dtype='f4')
        self.jet = c.vertex_array(self.fx, [(c.buffer(endpoints), '3f 3f /i', 'source', 'collector')])
        self.quad = c.vertex_array(self.grade, [])

        # Use the same base-colour atlas and square-root RGBA8 framebuffers as scene.js.
        with Image.open(BytesIO(base64.b64decode(atlas()))) as image:
            self.tiles = c.texture(image.size, 3, image.convert('RGB').tobytes(), alignment=1)
        self.tiles.build_mipmaps(0, 4)
        big = tuple(round(d * ss) for d in size)
        self.layer = c.texture(big, 4)
        self.main = c.framebuffer([self.layer], c.depth_renderbuffer(big))
        self.back = c.texture(size, 4)
        self.out = c.framebuffer([c.texture(size, 4)])
        for tex in (self.tiles, self.layer, self.back):
            tex.repeat_x = tex.repeat_y = False
            tex.filter = (gl.LINEAR if tex is self.back else gl.LINEAR_MIPMAP_NEAREST, gl.LINEAR)
        sky = c.framebuffer([self.back])
        sky.use()
        stars['pixel'].value = size
        c.vertex_array(stars, []).render(gl.TRIANGLE_STRIP, vertices=4)
        c.front_face = 'cw'
        c.blend_func = gl.ONE, gl.ONE
        defaults = dict(origin=(0, 0, 0), ball=self.radius, belt=self.belt, tint=spec['tint'],
                        panels=0, hull=1, sky=2, lit=1., shell=1., grid=.85, rails=.8, bloom=.9, exposure=1.43)
        for p in (self.opaque, self.fx, self.grade):
            for key, value in defaults.items():
                if key in p:
                    p[key].value = value

    def camera(self, t, detail, beam):
        # controls.js presets. The orbit returns to the wide shot after one lap.
        az, el, roll = .14 + t, .63 + .38 * math.sin(t), -.995 - .21 * math.sin(t)
        focus, height = (0., 0., 0.), self.belt * 2.83
        if detail:
            lon = math.pi / (4 if self.tier == 'Standard' else 6)
            az, el, roll = lon + .21, .4, -.13
            focus = (self.belt * math.cos(lon), 0., self.belt * math.sin(lon))
            height = 23.
        elif beam and self.beams:
            start, end = np.asarray(self.beams[0])
            dx, dy, dz = end - start
            az = .21 if abs(dy) > 1 else math.atan2(dz, dx) + 1.35
            el, roll = .29, -.43
            focus = (start + end) / 2
            height = max(23., math.hypot(dx, dy, dz) * 1.64)
        x = np.array([math.sin(az), 0., -math.cos(az)])
        z = np.array([math.cos(az) * math.cos(el), math.sin(el), math.sin(az) * math.cos(el)])
        y = np.cross(z, x)
        c, s = math.cos(roll), math.sin(roll)
        view = np.stack((x * c + y * s, y * c - x * s, z)).T.astype('f4').tobytes()
        w, h = self.size
        height *= max(1., h / w)
        return view, focus, (height * w / h, height)

    def frame(self, t=0, on=True, detail=False, *, beam=False):
        t %= math.tau
        view, focus, span = self.camera(t, detail, beam)
        for p in (self.opaque, self.fx, self.grade):
            p['view'].write(view)
            p['focus'].value = focus
            p['span'].value = span
            if 'time' in p:
                p['time'].value = t * DURATION / math.tau
        c = self.ctx
        self.main.use()
        c.enable_only(gl.DEPTH_TEST | gl.CULL_FACE)
        c.clear(0, 0, 0, 0)
        self.tiles.use(0)
        self.solid.render(gl.TRIANGLE_STRIP, vertices=4, instances=self.visible)
        if self.beams and on and not detail:
            self.fx['power'].value = 1.
            c.enable_only(gl.DEPTH_TEST | gl.BLEND)
            self.main.depth_mask = False
            self.jet.render(gl.TRIANGLE_STRIP, vertices=4, instances=len(self.beams))
            self.main.depth_mask = True
        c.enable_only(0)
        self.out.use()
        self.layer.build_mipmaps(0, 6)
        self.layer.use(1)
        self.back.use(2)
        self.quad.render(gl.TRIANGLE_STRIP, vertices=4)
        return self.out.read(components=3, alignment=1)

    def still(self, path, on=True, detail=False, *, beam=False):
        pixels = self.frame(on=on, detail=detail, beam=beam)
        Image.frombytes('RGB', self.size, pixels, 'raw', 'RGB', 0, -1).save(path)

    def movie(self):
        import imageio_ffmpeg
        width, height = self.size
        args = [imageio_ffmpeg.get_ffmpeg_exe(), '-hide_banner', '-loglevel', 'error', '-y',
                '-f', 'rawvideo', '-pix_fmt', 'rgb24', '-s', f'{width}x{height}', '-r', str(FPS),
                '-i', '-', '-vf', 'vflip', '-an', '-c:v', 'libx264', '-threads', '6', '-crf', '16',
                '-preset', 'fast', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', str(LITE/'Orbit.mp4')]
        with subprocess.Popen(args, stdin=subprocess.PIPE) as enc:
            frames = DURATION * FPS
            for i in range(frames):
                enc.stdin.write(self.frame(t=math.tau * i / frames))
            enc.stdin.close()
            if enc.wait():
                raise RuntimeError('H.264 encode failed')


if __name__ == '__main__':
    name = sys.argv[1] if len(sys.argv) > 1 else 'O'
    if 'movie' in sys.argv[2:]:
        Scene(name, (1920, 1080)).movie()
    else:
        scene = Scene(name, (2000, 1600))
        scene.still(LITE / (name + '.png'))
        scene.still(LITE / (name + '-hull.png'), False)
        if name == 'O':
            scene.still(LITE / 'Ring.png', detail=True)
            scene.still(LITE / 'Beam.png', beam=True)
