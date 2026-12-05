"""Render and time the production observatory shader on a hidden desktop OpenGL context."""

import argparse
import csv
import json
import math
import re
import struct
from pathlib import Path
from statistics import median, quantiles
from time import perf_counter_ns

import glfw
import moderngl
import numpy as np
from PIL import Image


ROOT = Path(__file__).resolve().parents[2]
SHADER = ROOT / "src/main/resources/assets/gt_shanhai/shaders/core/public_observatory.fsh"
LAYERS = ("DeepSpace", "Stars", "Nebula", "Bodies", "Glass", "Cabin", "Projector", "Composite")
BUDGET = (4096, 790000, 400000, 1680000, 990000, 2100000, 1680000)
THEMES = {
    "terrestrial": ((.21, .36, .61), (.32, .40, 1, .88)),
    "gas": ((.71, .38, .20), (.47, .29, 1, .75)),
    "ice-giant": ((.18, .47, .68), (.20, .46, 1, .76)),
    "rock": ((.48, .35, .26), (.56, .18, 1, .50)),
    "frozen": ((.35, .49, .69), (.39, .53, 1, .80)),
    "ringed": ((.64, .43, .22), (.65, .32, 1, .94)),
    "compact-star": ((.90, .48, .21), (.24, .48, 0, 1.25)),
    "magnetic-star": ((.16, .48, .91), (.73, .68, 0, 1.30)),
    "nebula": ((.44, .30, .72), (.94, 1.14, 0, .70)),
    "megastructure": ((.85, .53, .22), (.39, .57, 0, 1.10)),
    "black-hole": ((.64, .29, .14), (.78, .22, 0, .61)),
    "white-hole": ((.41, .65, .91), (.15, .70, 0, 1.23)),
    "main-sequence": ((.70, .49, .29), (.28, .31, 0, 1.16)),
    "red-supergiant": ((.79, .32, .16), (.54, .43, 0, .98)),
    "blue-supergiant": ((.22, .48, .88), (.63, .62, 0, 1.24)),
}
VERTEX = """#version 150
out vec2 uv;
out vec3 structurePosition;
out vec3 structureLocal;
flat out int structurePart;
void main() {
    vec2 corner = vec2((gl_VertexID == 1 || gl_VertexID == 2) ? 1 : 0, gl_VertexID >= 2 ? 1 : 0);
    uv = vec2(corner.x, 1 - corner.y);
    structurePosition = vec3(0);
    structureLocal = vec3(0);
    structurePart = 0;
    gl_Position = vec4(corner * 2 - 1, 0, 1);
}
"""
STRUCTURE_INSTANCES = {5: 44, 6: 84}


def repose_mesh(path):
    data = path.read_bytes()
    signature, count = struct.unpack_from('<4sI',data)
    if signature != b'RPS2':
        raise ValueError('Unexpected cabin mesh format')
    offset, pieces = 8, []
    for _ in range(count):
        material, group, size = struct.unpack_from('<BBH',data,offset)
        offset += 4
        points = np.frombuffer(data,dtype='<i2',count=5*size,offset=offset).reshape(-1,5).astype('f4')
        points[:, :3] /= 2048
        points[:, 3:] /= 32000
        points[:, 3:] += (material,group)
        pieces.append(points)
        offset += size*10
    assert offset == len(data)
    return np.concatenate(pieces)


def repose_camera(view):
    eye = np.array(view['eye'])
    delta = np.array(view['at']) - eye
    yaw = math.atan2(delta[0],delta[2])
    pitch = math.atan2(delta[1],math.hypot(delta[0],delta[2]))
    return eye, yaw, pitch, math.tan(math.radians(view['fov']/2))


def repose_projection(direction, yaw, pitch, lens, aspect):
    sy,cy,sp,cp = math.sin(yaw),math.cos(yaw),math.sin(pitch),math.cos(pitch)
    right,forward = (cy,0,-sy),(sy*cp,sp,cy*cp)
    depth = np.dot(direction,forward)
    if depth <= .08:
        return 2.,2.
    scale = .5 / (depth*lens)
    return .5 + scale*np.dot(direction,right)/aspect,.5 - scale*np.dot(direction,np.cross(forward,right))

def shader_source(path):
    src = path.read_text(encoding="utf-8")
    return re.sub(r"#moj_import <gt_shanhai:([a-z0-9_]+\.glsl)>",
                  lambda match: (path.parent.parent / "include" / match[1]).read_text(encoding="utf-8"), src)


class Renderer:
    def __init__(self, ctx, shader, size, production, scale_limit=1.0, budgets=BUDGET):
        self.ctx = ctx
        self.size = size
        start = perf_counter_ns()
        source = shader_source(shader)
        self.has_mesh = "vec4 solidStructure()" in source
        vertex_path = shader.with_suffix(".vsh")
        vertex = shader_source(vertex_path) if self.has_mesh else VERTEX
        self.program = ctx.program(vertex_shader=vertex, fragment_shader=source)
        self.has_modes = "Visibility" in self.program
        self.repose_v2 = "ReposeEye" in self.program
        self.repose_vao = None
        self.plaques = None
        self.repose_storage = 0
        self.production = production or self.has_modes
        if self.has_modes:
            data = json.loads(shader.with_suffix(".json").read_text(encoding="utf-8"))
            for entry in data["uniforms"]:
                if entry["name"] in ("MainSequence", "RedSupergiant", "BlueSupergiant"):
                    self.program[entry["name"]].value = tuple(entry["values"])
        self.buffers = []
        if self.has_mesh:
            transform = np.array([[2, 0, 0, -1], [0, -2, 0, 1], [0, 0, 1, 0], [0, 0, 0, 1]], dtype="f4")
            self.program["ModelViewMat"].write(np.eye(4, dtype="f4").tobytes())
            self.program["ProjMat"].write(transform.T.tobytes())
            self.vao = self.mesh([(x, y, 0, x, y) for x, y in [(0, 1), (1, 1), (1, 0), (0, 0)]])
            faces = ((0, 2, 3, 1), (4, 5, 7, 6), (0, 1, 5, 4), (2, 6, 7, 3), (0, 4, 6, 2), (1, 3, 7, 5))
            faces = (face[index] for face in faces for index in (0, 1, 2, 0, 2, 3))
            self.structure = self.mesh([((i & 1) - .5, (i >> 1 & 1) - .5, (i >> 2) - .5, 0, 0) for i in faces])
        else:
            self.vao = ctx.vertex_array(self.program, [])
        self.compile_ms = (perf_counter_ns() - start) / 1e6
        self.textures = []
        self.targets = []
        self.depth_targets = {}
        self.storage = 0
        start = perf_counter_ns()
        w, h = size
        for i, budget in enumerate(budgets):
            if not budget:
                self.textures.append(None)
                self.targets.append(None)
                continue
            scale = min(scale_limit, math.sqrt(budget / (w * h)))
            layer_size = (max(1, math.floor(w * scale + .5)), max(1, math.floor(h * scale + .5)))
            self.storage += math.prod(layer_size) * 8
            self.add_target(layer_size, "f2")
            if self.has_mesh and i in STRUCTURE_INSTANCES:
                depth = ctx.depth_renderbuffer(layer_size)
                self.depth_targets[i] = (ctx.framebuffer([self.textures[-1]], depth), depth)
                self.storage += math.prod(layer_size) * 4
        self.add_target(size, "f1")
        self.dummy = ctx.texture((1, 1), 4)
        ctx.finish()
        self.allocation_ms = (perf_counter_ns() - start) / 1e6
        for i, name in enumerate(LAYERS[:-1]):
            self.program[name].value = i

    def load_repose(self, assets):
        start = perf_counter_ns()
        points = repose_mesh(assets/'repose/cabin.mesh')
        self.repose_vao = self.mesh(points)
        self.repose_storage = points.nbytes
        with Image.open(assets/'textures/branding/repose_plaques.png') as image:
            self.plaques = self.ctx.texture(image.size,4,image.tobytes())
            self.repose_storage += math.prod(image.size)*4
        self.program['Plaques'].value = 7
        self.ctx.finish()
        return (perf_counter_ns() - start)/1e6

    def add_target(self, size, dtype):
        tex = self.ctx.texture(size, 4, dtype=dtype)
        tex.repeat_x = tex.repeat_y = False
        tex.filter = (moderngl.LINEAR, moderngl.LINEAR)
        self.textures.append(tex)
        self.targets.append(self.ctx.framebuffer([tex]))

    def mesh(self, vertices):
        buffer = self.ctx.buffer(np.asarray(vertices, dtype="f4").tobytes())
        self.buffers.append(buffer)
        return self.ctx.vertex_array(self.program, [(buffer, "3f 2f", "Position", "UV0")])

    def draw(self, theme, clock, passes=range(8), query=False, attitude=(0., 0., 0.), mode=(0., 0.),
             repose=None, quality=2, quiet=0, view=None, hover=0, pour=0.):
        w, h = self.size
        aspect = w / h
        weights = [0.] * len(THEMES)
        weights[list(THEMES).index(theme)] = 1.
        p = self.program
        p["Body"].value = (min(.27 * aspect, .87), .476, min(.288, aspect * .335))
        if "WindowLight" in p:
            x, y, framing, light = {
                "ringed": (.230, .476, .85, .94),
                "main-sequence": (.270, .452, .90, 1.31),
                "red-supergiant": (.234, .500, 1.10, 1.47),
                "blue-supergiant": (.257, .425, .99, 1.92),
            }.get(theme, (.270, .476, 1.0, THEMES[theme][1][3]))
            narrow = aspect < 1.12
            center = (min(x * aspect * (.75 if narrow else 1), .87), y + (.075 if narrow else 0))
            exposure = min(1.23, max(.69, 1.18 - .31 * (light - .76)))
            p["Body"].value = (*center, min(.288, aspect * .335) * framing)
            p["WindowLight"].value = (*center, light, exposure)
            p["BackgroundCamera"].value = (0., 0.)
            p["Presentation"].value = (1., 1.)
        phase = .82 + clock * .070
        p["Moon"].value = (-2.37 * math.cos(phase), -.711 * math.sin(phase),
                           -2.37 * math.sqrt(.91) * math.sin(phase), min(.028 / p["Body"].value[2], .14))
        p["BodyMix"].value = weights[:4]
        p["BodyMixExtra"].value = weights[4:8] if self.production else weights[4:6]
        if self.production:
            p["BodyMixDeep"].value = weights[8:12]
            p["Environment"].value, p["Optics"].value = THEMES[theme]
            p["Attitude"].value = attitude
        if self.has_modes:
            p["StellarMix"].value = weights[12:]
            p["Visibility"].value = mode
        if "Repose" in p:
            p["Repose"].value = (0., 0., 0.)
        camera = (0., 0.)
        if repose is not None:
            camera = (0., -.041 * quiet)
            x, y, radius = repose["near"]
            center = (x * aspect, y + camera[1] * .36)
            if self.repose_v2:
                eye, yaw, pitch, lens = view
                key = (x*1.24-.012,(.5-y)*.79-.058,1.)
                u,v = repose_projection(key,yaw,pitch,lens,aspect)
                center = ((u-.5)*aspect,v)
                radius *= .40/lens
                camera = (yaw*1.35,-pitch)
                p['ReposeEye'].value = tuple(eye)
                p['ReposeView'].value = (yaw,pitch,lens)
                p['ReposeKey'].value = key
                p['ReposeLight'].value = (repose['ambient'],repose['accent'],repose['warmth'],pour)
                p['ReposeHover'].value = hover
                self.plaques.use(7)
            p["Body"].value = (*center, min(radius, aspect * .26))
            p["Moon"].value = (-2.37 * math.cos(phase), -.711 * math.sin(phase),
                               -2.26 * math.sin(phase), min(.028 / p["Body"].value[2], .14))
            p["WindowLight"].value = (*center, repose["light"], repose["exposure"])
            p["BackgroundCamera"].value = camera
            p["Environment"].value = repose["tint"]
            p["Optics"].value = (.37, repose["cloud"], .40 * (weights[0] + weights[5]), repose["light"])
            p["Repose"].value = (1., repose["lamp"] * (1 - quiet * .22), quiet)
        p["Instrument"].value = (1, 0)
        for i in range(7):
            self.dummy.use(i)
        stamp = self.ctx.query(time=True) if query else None
        start = perf_counter_ns()
        if stamp:
            stamp.__enter__()
        for i in passes:
            target = self.targets[i]
            target.use()
            if i == 7:
                for unit, tex in enumerate(self.textures[:7]):
                    if tex is not None:
                        tex.use(unit)
            p["Camera"].value = camera if repose is not None and i == 5 else (0., 0.)
            if i in self.depth_targets:
                self.depth_targets[i][0].clear()
                target.use()
            p["Instrument"].value = (1.0 - mode[1] if i == 6 else 1.0, 0.0)
            seconds = 0. if repose is not None and i in (0,1,7) else clock
            p["Scene"].value = (aspect, seconds, quality, i)
            self.vao.render(mode=moderngl.TRIANGLE_FAN, vertices=4)
            if i in self.depth_targets:
                self.depth_targets[i][0].use()
                p["Scene"].value = (aspect, clock, quality, i + 3)
                self.ctx.enable(moderngl.DEPTH_TEST)
                if repose is not None and self.repose_v2:
                    self.repose_vao.render(mode=moderngl.TRIANGLES)
                else:
                    self.structure.render(mode=moderngl.TRIANGLES, instances=90 if repose is not None else STRUCTURE_INSTANCES[i])
                self.ctx.disable(moderngl.DEPTH_TEST)
        if stamp:
            stamp.__exit__(None, None, None)
        cpu_ms = (perf_counter_ns() - start) / 1e6
        return cpu_ms, stamp.elapsed / 1e6 if stamp else 0

    def image(self, path):
        data = self.targets[-1].read(components=3, alignment=1)
        Image.frombytes("RGB", self.size, data).transpose(Image.Transpose.FLIP_TOP_BOTTOM).save(path)

    def check_linear_surfaces(self, theme):
        for name, target in zip(LAYERS[:-1], self.targets):
            if target is None:
                continue
            source = target.read(components=4, dtype="f2", alignment=1)
            pixels = np.frombuffer(source, dtype=np.float16).reshape(-1, 4)
            if not np.isfinite(pixels).all():
                raise ValueError(f"{theme}: {name} contains non-finite radiance or opacity")
            if (pixels[:, 3] < 0).any() or (pixels[:, 3] > 1).any():
                raise ValueError(f"{theme}: {name} contains invalid alpha")

    def close(self):
        if self.repose_vao is not None:
            self.repose_vao.release()
            self.plaques.release()
        self.dummy.release()
        for fbo, depth in self.depth_targets.values():
            fbo.release()
            depth.release()
        for target, tex in zip(self.targets, self.textures):
            if target is None:
                continue
            target.release()
            tex.release()
        self.vao.release()
        if self.has_mesh:
            self.structure.release()
        for buffer in self.buffers:
            buffer.release()
        self.program.release()


def p95(values):
    return quantiles(values, n=100, method="inclusive")[94]


def read_fragment(ctx, shader, size, body, uniforms=None):
    source = shader.replace("void main() {", "void originalMain() {", 1)
    program = ctx.program(vertex_shader=VERTEX, fragment_shader=source + "\nvoid main() {\n" + body + "\n}")
    vao = ctx.vertex_array(program, [])
    color = ctx.texture(size, 4, dtype="f4")
    target = ctx.framebuffer([color])
    try:
        for name, value in (uniforms or {}).items():
            if name in program:
                program[name].value = value
        target.use()
        vao.render(mode=moderngl.TRIANGLE_FAN, vertices=4)
        return np.frombuffer(target.read(components=4, dtype="f4"), dtype=np.float32).reshape(size[1], size[0], 4)
    finally:
        target.release()
        color.release()
        vao.release()
        program.release()


def diagnose(ctx, baseline, output):
    results = {}
    for label, path in (("before", baseline), ("after", SHADER)):
        source = shader_source(path)
        normal_source = source.replace("float ndl = dot(n, sun);",
                                       "float ndl = dot(n, sun);\n    return vec4(length(n), n.z, d, 1.0);", 1)
        assert normal_source != source
        limb = read_fragment(ctx, normal_source, (1, 1),
                             "fragColor = planet(vec2(1.003,0), 0, 2.0, .008);")
        ribbon_source = source.replace("vec3 dark = kind == 2", "return vec3(ribbon);\n        vec3 dark = kind == 2", 1)
        assert ribbon_source != source
        belts = read_fragment(ctx, ribbon_source, (128, 8), """
            float latitude = (gl_FragCoord.x / 128.0 - .5) * 1.46;
            float longitude = (gl_FragCoord.y / 8.0 - .5) * 2.4;
            float sphereRadius = sqrt(1.0 - latitude * latitude);
            vec3 n = vec3(sin(longitude) * sphereRadius, latitude, cos(longitude) * sphereRadius);
            n.xy = rotation(.26) * n.xy;
            fragColor = vec4(bodySurface(n,vec3(0,0,1),1,0.0,1.0,.0018),1.0);
        """, {"Scene": (1.6, 0, 2, 3)})[:, :, 0]
        ring = read_fragment(ctx, source, (256, 1), """
            pixel = .004;
            float radius = 1.26 + gl_FragCoord.x / 256.0 * .46;
            fragColor = ringSurface(vec2(0, radius * ringTilt),1.0);
        """, {"Body": (0, .48, .288), "Optics": (.65, .32, 1, .94)})[0, :, 3]
        noise_fn = "noise3" if label == "before" else "noise"
        lattice = read_fragment(ctx, source, (200, 160), f"""
            vec2 pos = vec2(-92.5 + gl_FragCoord.x * .914, 9.5 + gl_FragCoord.y * .403);
            float z = floor(gl_FragCoord.y - 80.0);
            float jump = abs({noise_fn}(vec3(pos,z - 1e-5)) - {noise_fn}(vec3(pos,z + 1e-5)));
            fragColor = vec4(jump,0,0,1);
        """)[:, :, 0]
        averages = np.corrcoef(belts)[np.triu_indices(8, 1)]
        results[label] = (float(limb[0, 0, 0]), float(limb[0, 0, 1]),
                          float(np.mean(averages)), float(np.std(np.diff(ring, n=2))),
                          float(np.quantile(lattice,.95)), float(np.max(lattice)))
    with (output / "surface-diagnostics.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream)
        writer.writerow(("version", "limb_normal_length", "limb_normal_z",
                         "gas_band_longitude_correlation", "ring_alpha_second_difference_std",
                         "noise_lattice_seam_p95", "noise_lattice_seam_max"))
        for label, metrics in results.items():
            writer.writerow((label, *(round(metric, 7) for metric in metrics)))
    assert abs(results["after"][0] - 1.0) < 1e-5
    assert results["before"][0] > 1.001
    assert results["after"][2] < results["before"][2]
    assert results["after"][3] < results["before"][3]
    assert results["before"][4] > .1 and results["after"][5] < 1e-5


def profile(ctx, baseline, output):
    fields = ("version", "theme", "load_link_ms", "allocate_ms", "layer_bytes", "pass_count",
              "cpu_p50_ms", "cpu_p95_ms", "gpu_p50_ms", "gpu_p95_ms")
    with (output / "opengl-profile.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream)
        writer.writerow(fields)
        for label, shader in [("before", baseline), ("after", SHADER)]:
            renderer = Renderer(ctx, shader, (1440, 900), label == "after")
            for theme in (THEMES if renderer.has_modes else ("terrestrial", "gas", "ringed")):
                for i in range(72):
                    renderer.draw(theme, 2 + i / 60)
                ctx.finish()
                for passes in (tuple(range(8)), (3, 6, 7), (7,)):
                    timings = [renderer.draw(theme, 3 + i / 60, passes, True) for i in range(100)]
                    cpu, gpu = zip(*[(c, g) for c, g in timings if 0 < g < 1000])
                    writer.writerow((label, theme, round(renderer.compile_ms, 3), round(renderer.allocation_ms, 3),
                                     renderer.storage, len(passes) + sum(i in renderer.depth_targets for i in passes),
                                     *(round(v, 4) for v in
                                     (median(cpu), p95(cpu), median(gpu), p95(gpu)))))
            renderer.close()

def inspect_modes(renderer, output):
    theme = "magnetic-star"
    for name, mode in (("natural", (0., 0.)), ("science", (1., 0.)), ("immersive", (0., 1.))):
        renderer.draw(theme, 3.0, mode=mode)
        renderer.image(output / f"mode-{name}.png")
    for layer, (target, _) in renderer.depth_targets.items():
        depth = np.frombuffer(target.read(attachment=-1, components=1, dtype="f4", alignment=1), dtype=np.float32)
        assert np.isfinite(depth).all() and (depth < .999).sum() > 100, LAYERS[layer]
    def projector(yaw):
        renderer.draw("ringed", 3.0, passes=(6,), attitude=(yaw, .25, 1.0))
        return np.frombuffer(renderer.targets[6].read(components=4, dtype="f2", alignment=1),
                             dtype=np.float16).astype(np.float32).reshape(-1, 4)
    a = projector(math.pi - .001)
    unwrapped = projector(math.pi + .001)
    wrapped = projector(-math.pi + .001)
    continuous = int((np.max(np.abs(a - unwrapped), axis=1) > .05).sum())
    across_seam = int((np.max(np.abs(a - wrapped), axis=1) > .05).sum())
    assert across_seam <= continuous + 4, (continuous, across_seam)
    (output / "projector-continuity.txt").write_text(
        f"ringed, 1440x900, 0.002 radians, pixels with channel delta > .05: "
        f"continuous={continuous}, wrapped={across_seam}\n", encoding="utf-8")


def inspect_motion(ctx, baseline, output):
    with (output / "temporal-diagnostics.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream)
        writer.writerow(("version", "theme", "surface", "clock_delta_s", "changed_rgb_p99", "changed_rgb_max"))
        for version, shader in (("phase2", baseline), ("phase3", SHADER)):
            renderer = Renderer(ctx, shader, (1280, 720), production=True)
            try:
                for theme in ("main-sequence", "red-supergiant", "blue-supergiant", "gas", "ringed"):
                    for index in (1, 3):
                        def capture(time):
                            renderer.draw(theme, time, passes=(index,))
                            data = renderer.targets[index].read(components=4, dtype="f2", alignment=1)
                            return np.frombuffer(data, dtype=np.float16).reshape(-1, 4)[:, :3].astype(np.float32)

                        start = capture(17.0)
                        assert np.array_equal(start, capture(17.0)), (theme, LAYERS[index])
                        end = capture(17.0 + 1 / 60)
                        difference = np.max(np.abs(end - start), axis=1)
                        changed = difference[np.any((start > 0) | (end > 0), axis=1)]
                        if version == "phase3" and index == 1:
                            assert not np.any(changed), "cached distant stars drift at a fixed viewpoint"
                        writer.writerow((version, theme, LAYERS[index], 1 / 60,
                                         float(np.percentile(changed, 99)), float(changed.max())))
            finally:
                renderer.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if not glfw.init():
        raise SystemExit("GLFW initialization failed")
    glfw.window_hint(glfw.VISIBLE, False)
    glfw.window_hint(glfw.CONTEXT_VERSION_MAJOR, 3)
    glfw.window_hint(glfw.CONTEXT_VERSION_MINOR, 2)
    glfw.window_hint(glfw.OPENGL_PROFILE, glfw.OPENGL_CORE_PROFILE)
    window = glfw.create_window(64, 64, "GTSH observatory probe", None, None)
    try:
        if not window:
            raise RuntimeError("OpenGL 3.2 context unavailable")
        glfw.make_context_current(window)
        ctx = moderngl.create_context(require=320)
        info = [ctx.info[key] for key in ("GL_RENDERER", "GL_VERSION")]
        (args.output / "opengl-device.txt").write_text("\n".join(info) + "\n", encoding="utf-8")
        print(*info, flush=True)
        phase2_reference = "vec4 solidStructure()" in shader_source(args.baseline)
        if not phase2_reference:
            diagnose(ctx, args.baseline, args.output)
        for path, before in [(args.baseline, True), (SHADER, False)]:
            renderer = Renderer(ctx, path, (1440, 900), not before)
            for theme in (("terrestrial", "gas", "ringed") if before else THEMES):
                renderer.draw(theme, 3.0)
                if not before:
                    renderer.check_linear_surfaces(theme)
                renderer.image(args.output / (("before-" if before else "") + theme + ".png"))
            if not before:
                renderer.draw("magnetic-star", 3.0, attitude=(.85, .37, 1.0))
                renderer.image(args.output / "magnetic-star-focused.png")
                inspect_modes(renderer, args.output)
            renderer.close()
        for size in ((854, 480), (720, 960), (2560, 1080), (3440, 1440), (3840, 2160)):
            renderer = Renderer(ctx, SHADER, size, True)
            renderer.draw("terrestrial", 3.0)
            renderer.image(args.output / f"layout-{size[0]}x{size[1]}.png")
            renderer.close()
        profile(ctx, args.baseline, args.output)
        if phase2_reference:
            inspect_motion(ctx, args.baseline, args.output)
        print(f"{len(THEMES)} themes passed finite radiance and alpha checks on seven linear surfaces.", flush=True)
    finally:
        if window:
            glfw.destroy_window(window)
        glfw.terminate()


if __name__ == "__main__":
    main()
