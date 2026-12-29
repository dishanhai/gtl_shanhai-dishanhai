"""Read-only Blender 5.3 check of the portable scene against Forge geometry and construction IDs."""
import hashlib
import json
from math import cos, isclose, sin, tau
from pathlib import Path
import runpy

import bpy
from mathutils import Vector


def verify_geometry(scene, source):
    model, report, parts = source["MODEL"], source["REPORT"], source["PARTS"]
    mesh = parts["Mesh"](model)
    assert mesh.digest == report["obj_sha256"] == scene["model_sha256"]
    assert scene["blocks_per_unit"] == report["blocks_per_unit"] == 3.38
    assert scene["armour_finish"] and scene["corona"]
    positions = [source["point"](tuple(map(float, item.split()))) for item in mesh.positions]
    uv = [tuple(map(float, item.split())) for item in mesh.uvs]
    cuts = parts["partition"](mesh)
    objects = [o for o in scene.objects if "piece_id" in o]
    by_id = {o["piece_id"]: o for o in objects}
    assert len(by_id) == len(objects) == 129
    layout = json.loads((source["DIR"].parent / "construction/stages.json").read_bytes())
    assert all(parts["stage_for"](name) == stage for *_, stage, name in layout["cells"])
    steps = []
    scene.frame_set(1)
    for stage, groups in parts["STAGES"].items():
        nr = 0
        for group in groups:
            for piece, faces in cuts[group].items():
                nr += 1
                obj = by_id[f"{stage:02d}_{nr:03d}"]
                assert (obj["stage"], obj["piece"], obj["model_group"]) == (stage, piece, group)
                data = obj.data
                verts = [obj.matrix_world @ v.co for v in data.vertices]
                maps = data.uv_layers["UVMap"].data
                for poly, face in zip(data.polygons, faces, strict=True):
                    mat, tri = mesh.objects[group][face]
                    assert data.materials[poly.material_index].name.endswith(" · " + mat)
                    for v, loop, vi in zip(poly.vertices, poly.loop_indices, tri, strict=True):
                        assert (verts[v] - positions[vi]).length < 1e-4, (piece, face)
                        assert all(abs(a - b) < 1e-5 for a, b in zip(maps[loop].uv, uv[vi]))
        steps.append(nr)
    assert steps == [50, 14, 14, 51]
    assert sum(len(o.data.polygons) for o in objects) == report["triangles"] == 73340
    for obj in objects:
        ring = obj["model_group"].startswith("focus_")
        layer = obj.data.attributes.get("SS_focus")
        assert bool(layer) == ring
        if ring:
            assert layer.domain == "CORNER" and len(layer.data) == len(obj.data.loops)
            for mat in obj.data.materials:
                if mat.name.endswith((" · silver", " · steel", " · graphite")):
                    assert mat.name.startswith("聚焦环 · ")
                    shader = next(n for n in mat.node_tree.nodes if n.type == "BSDF_PRINCIPLED")
                    assert all(shader.inputs[p].is_linked for p in ("Normal", "Base Color", "Roughness"))
    texture_root = model.parents[3] / "textures/block/multiblock/starfall_spear"
    images = [i for i in bpy.data.images if i.packed_file]
    assert {i.name for i in images} == {p.name for p in texture_root.glob("*.png")}
    assert len(images) == 4
    for image in images:
        assert image.filepath.startswith("//") and all(p.filepath.startswith("//") for p in image.packed_files)
        assert hashlib.sha256(image.packed_file.data).digest() == hashlib.sha256((texture_root / image.name).read_bytes()).digest()
    print("Matched OBJ corners, UVs, materials and packed textures", mesh.digest)
    return objects


def smooth(x):
    a = min(1, max(0, x))
    return a*a*(3-2*a)


def verify_focus(scene, objects, beam, lenses, driver):
    """Read back the loaded transforms, their optical children and their beam intersections."""
    scale = scene["blocks_per_unit"]
    markers = [1, 21, 26.25, 27.75, 41, 101, 4799.75, 4800, 4800.25]
    markers.extend(i + .375 for i in range(1, 2496, 10))
    for i, lens in enumerate(sorted(lenses, key=lambda o: o.name)):
        pivot = scene.objects["轴 · focus_%d" % i]
        parts = [o for o in objects if o["model_group"] == "focus_%d" % i]
        assert len(parts) == 18 and all(o.parent == pivot for o in [lens, *parts])
        rate = (12, 36)[i]
        anchor = (36, 42)[i]
        label = "光束交点 %d" % anchor
        assert isclose(pivot["rotation_seconds"], 499 / (rate * 2))
        stroke = (1.17307632, .58653816)[i]
        assert isclose(pivot["inward_blocks"], stroke, abs_tol=1e-6)
        keys = [1 + k * 20 / rate for k in (0, 62, 124, 249, 374, 499)]
        for frame in [*markers, *keys]:
            scene.frame_set(int(frame), subframe=frame % 1)
            t = (frame - 1) / 20
            angle = tau * 2 * rate * t / 499
            u = rate * t % 499
            leg = u / 124 if u < 124 else 1 + (u - 124) / 125
            dx = -stroke * smooth(1 - abs(leg % 2 - 1))
            expect = Vector((dx, cos(angle), sin(angle)))
            assert ((pivot.matrix_world @ Vector((0, 1, 0))) - expect).length < 5e-5, (frame, i, expect)
            assert ((lens.matrix_world.translation - Vector((anchor * scale + dx, 0, 0))).length
                    < 5e-5), (frame, i)
            for obj in (beam, lens):
                hit = 3 + 62 * driver(obj, label)
                assert abs(hit - anchor - dx / scale) < 1e-5, (frame, i, obj.name, hit)
    print("Matched two focus drives and their light paths at", 2 * (len(markers) + len(keys)), "poses")


def verify_playback(scene, objects):
    rig, = (o for o in scene.objects if o.get("stage") and not o.parent)
    jets = [o for o in scene.objects if o.name.startswith("喷流 ·")]
    tails = [o for o in scene.objects if o.name.startswith("尾流 ·")]
    lenses = [o for o in scene.objects if o.name.startswith("聚焦 ·")]
    beam = scene.objects["光束 · 沿 +X"]
    gate = scene.objects["星门 · 闪光"]
    assert len(jets) == len(tails) == 7 and len(lenses) == 2
    for stage, count in enumerate((50, 64, 78, 129), 1):
        rig["stage"] = stage
        rig.update_tag()
        bpy.context.view_layer.update()
        assert sum(not o.hide_render for o in objects) == count
        assert all(o.hide_viewport == o.hide_render == (o["stage"] > stage) for o in objects)
        assert all(o.hide_render == (stage < 4) for o in [*jets, *tails, *lenses, beam, gate])

    def driver(obj, label):
        nodes = obj.data.materials[0].node_tree.nodes
        return next(n for n in nodes if n.label == label).outputs[0].default_value

    for frame in range(1, 122):
        scene.frame_set(frame)
        tip = (beam.matrix_world @ Vector((0, 0, 1))).x / scene["blocks_per_unit"]
        tail = smooth((101-frame)/12)
        charge = smooth((frame-1)/20) * tail
        transit = min(1, max(0, (frame-21)/10)) if frame < 101 else 0
        values = (tip, driver(beam, "出束"), driver(gate, "抵达闪光"),
                  driver(jets[0], "聚能"), driver(tails[0], "聚能"))
        expected = (3 + 62*transit, smooth((frame-21)/3)*tail,
                    smooth(frame-31)*smooth((41-frame)/10), charge, charge)
        assert all(isclose(a, b, abs_tol=1e-4) for a, b in zip(values, expected)), (frame, values)
    verify_focus(scene, objects, beam, lenses, driver)
    for owner in [*scene.objects, *(m.node_tree for m in bpy.data.materials if m.node_tree)]:
        if owner.animation_data:
            assert all(c.driver.is_valid and c.driver.is_simple_expression for c in owner.animation_data.drivers)
    print("Matched 4 stages and 121 frames")


if __name__ == "__main__":
    assert bpy.app.background and bpy.data.filepath and len(bpy.data.scenes) == 1
    scene = bpy.context.scene
    assert (scene.render.fps, scene.frame_start, scene.frame_end, scene.frame_current) == (20, 1, 2495, 41)
    assert {o.name[0] for o in scene.objects if o.type == "CAMERA"} == set("ABCDE")
    verify_playback(scene, verify_geometry(scene, runpy.run_path(str(Path(__file__).with_name("scene.py")))))
