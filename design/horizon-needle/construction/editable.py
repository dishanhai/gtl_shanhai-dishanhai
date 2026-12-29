"""Blender 5.3 • --factory-startup --background --python-exit-code 1 --python editable.py -- OUT.blend [--check]"""
import argparse
from hashlib import sha256
from math import radians
from pathlib import Path
import sys

import bpy
from mathutils import Quaternion, Vector
import numpy as np

HERE = Path(__file__).resolve().parent
SOURCE = HERE.parent / "horizon_needle.glb"
sys.dont_write_bytecode = True
sys.path.insert(0, str(HERE))
from check_model import EPS, RADIUS, SHADOW, accessor, check_scene, read_glb, require
from layout import CONTROL, DOCK_PORTS, TIP


GROUPS = {"Horizon": "01 黑洞 · 光学占位", "Dock": "02 登舰台", "Clamp": "03 抱臂",
          "Wing": "04 弧翼", "Spine": "05 中轴", "Needle": "06 针艏"}
ANCHORS = {"球心": (0, 0, 0), "主控": CONTROL, "西侧接口": DOCK_PORTS[0],
           "东侧接口": DOCK_PORTS[1], "针尖": TIP}
CAMERAS = {"斜俯 · 西南": (-.85, -1, .4), "正侧 · 南": (0, -1, 0), "俯视": (0, 0, 1)}
LIGHTS = {"主光": ((-3, -4, 6), 2.25), "补光": ((2, 3, 1), 1.1)}
NOTES = f"""视界探针 · 成型预览
施工蓝图保留球舱。成型预览用半径 {RADIUS:g} 格的纯黑球面 {SHADOW} 代替球舱，作为黑洞的光学占位。
引力透镜仅在离线 WebGL 预览中显示。此场景不模拟引力、碰撞或通行。
球心为原点，每格一个 Blender 单位。针尖指向 +X，登舰台朝 +Y，上方为 +Z。
参考点采用蓝图格心。打开视图叠加层可查看。选中相机后按 Ctrl + 数字键盘 0 切换机位。
实体视图已关闭工作室高光，以保持黑洞纯黑。材质预览和渲染保留机械部件的金属度、粗糙度、基础色、发光面和 UV。
"""


def positions(mesh):
    xyz = np.empty((len(mesh.vertices), 3), np.float32)
    mesh.vertices.foreach_get("co", xyz.ravel())
    return xyz


def build(output, digest):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = "视界探针"
    scene["glb_sha256"] = digest
    scene.unit_settings.system = "METRIC"
    scene.unit_settings.scale_length = 1
    bpy.data.texts.new("使用说明").write(NOTES)
    result = bpy.ops.import_scene.gltf(filepath=str(SOURCE), import_scene_as_collection=False,
                                      merge_vertices=False, import_shading="NORMALS")
    require("FINISHED" in result, "GLB import failed")
    # Workbench adds specular to even a black, rough surface independently of the shader.
    shadow = scene.objects[SHADOW].data.materials[0]
    shadow.roughness = 1.
    scene.display.shading.color_type = "MATERIAL"
    scene.display.shading.show_specular_highlight = False

    def group(name):
        collection = bpy.data.collections.new(name)
        scene.collection.children.link(collection)
        return collection

    def add(collection, name, data, point):
        obj = bpy.data.objects.new(name, data)
        collection.objects.link(obj)
        obj.location = point
        return obj

    collections = {prefix: group(label) for prefix, label in GROUPS.items()}
    parts = [obj for obj in scene.objects if obj.type == "MESH"]
    for obj in parts:
        dest = collections[obj.name.partition(".")[0]]
        for col in list(obj.users_collection):
            col.objects.unlink(obj)
        dest.objects.link(obj)
    refs = group("07 蓝图参考点")
    for name, (x, y, z) in ANCHORS.items():
        marker = add(refs, name, None, (x, -z, y))
        marker.empty_display_size = 1.0
        marker.show_name = marker.show_in_front = marker.hide_render = True

    scene.render.resolution_x, scene.render.resolution_y = 2560, 1440
    scene.render.resolution_percentage = 100
    scene.view_settings.view_transform = "Standard"
    scene.world = bpy.data.worlds.new("中性环境")
    scene.world.node_tree.nodes["Background"].inputs[0].default_value = (.22, .22, .22, 1)
    studio = group("08 中性照明")
    for name, (direction, energy) in LIGHTS.items():
        sun = bpy.data.lights.new(name, "SUN")
        sun.energy, sun.angle = energy, radians(16)
        light = add(studio, name, sun, Vector(direction)*30)
        light.rotation_euler = (-light.location).to_track_quat("-Z", "Y").to_euler()

    # Frame the actual vertices, preserving the same scale on both image axes.
    views = group("09 正交相机")
    points = np.concatenate([positions(obj.data) for obj in parts])
    for name, direction in CAMERAS.items():
        rot = Quaternion() if direction[:2] == (0, 0) else (-Vector(direction)).to_track_quat("-Z", "Y")
        local = points @ np.asarray(rot.to_matrix())
        lo, hi = local.min(0), local.max(0)
        centre = (lo + hi) * .5
        centre[2] = hi[2] + 300
        data = bpy.data.cameras.new(name)
        data.type, data.clip_end = "ORTHO", 1500
        data.ortho_scale = 1.12 * max(hi[0]-lo[0], (hi[1]-lo[1])*16/9)
        camera = add(views, name, data, rot @ Vector(centre))
        camera.rotation_mode, camera.rotation_quaternion = "QUATERNION", rot
    scene.camera = views.objects[0]
    bpy.ops.object.select_all(action="DESELECT")
    for area in bpy.context.screen.areas:
        if area.type == "VIEW_3D":
            space = area.spaces.active
            space.shading.color_type = "MATERIAL"
            space.shading.show_specular_highlight = False
            space.overlay.show_overlays = False
            space.camera = scene.camera
            space.region_3d.view_perspective = "CAMERA"
            space.region_3d.view_location = Vector((80, 0, 0))
            space.region_3d.view_distance = 225
    bpy.context.preferences.filepaths.save_version = 0
    require("FINISHED" in bpy.ops.wm.save_as_mainfile(filepath=str(output), compress=True),
            "Could not save editable scene")


def check_unlit(material, spec):
    # Blender 5.3 imports opaque KHR_materials_unlit as a camera-ray switch.
    # Follow the *connected* camera branch, since the other branch is transparent.
    def source(socket, kind):
        require(len(socket.links) == 1, f"Missing {kind} link on {socket.name}")
        link, = socket.links
        require(link.from_node.type == kind and not link.from_node.mute, f"Expected {kind} on {socket.name}")
        return link.from_node

    output = material.node_tree.get_output_node("ALL")
    mix = source(output.inputs["Surface"], "MIX_SHADER")
    path = source(mix.inputs[0], "LIGHT_PATH")
    source(mix.inputs[1], "BSDF_TRANSPARENT")
    emission = source(mix.inputs[2], "EMISSION")
    color = emission.inputs["Color"]
    require(mix.inputs[0].links[0].from_socket == path.outputs["Is Camera Ray"]
            and spec.get("extensions", {}).get("KHR_materials_unlit") == {}
            and spec["pbrMetallicRoughness"]["baseColorFactor"] == [0, 0, 0, 1]
            and spec.get("emissiveFactor", [0, 0, 0]) == [0, 0, 0]
            and not color.is_linked and tuple(color.default_value) == (0, 0, 0, 1)
            and tuple(material.diffuse_color) == (0, 0, 0, 1) and material.roughness == 1 and material.metallic == 0,
            "Horizon must appear solid black in camera and material views")


def check_material(material, spec):
    require(material.name == spec["name"], f"Wrong material slot for {spec['name']}")
    if material.name == "Horizon":
        return check_unlit(material, spec)
    shader, = [n for n in material.node_tree.nodes if n.type == "BSDF_PRINCIPLED"]
    inputs = shader.inputs
    pbr = spec["pbrMetallicRoughness"]
    emission = np.array(inputs["Emission Color"].default_value[:3]) * inputs["Emission Strength"].default_value
    require(shader.outputs["BSDF"].is_linked
            and np.allclose(inputs["Base Color"].default_value[:3], pbr["baseColorFactor"][:3])
            and np.isclose(inputs["Metallic"].default_value, pbr["metallicFactor"])
            and np.isclose(inputs["Roughness"].default_value, pbr["roughnessFactor"])
            and np.allclose(emission, spec.get("emissiveFactor", [0, 0, 0])),
            f"PBR or emission changed in {material.name}")


def verify(output, digest, doc, binary):
    bpy.ops.wm.open_mainfile(filepath=str(output), load_ui=False, use_scripts=False)
    scene = bpy.context.scene
    require(scene.get("glb_sha256") == digest and scene.unit_settings.scale_length == 1,
            "GLB revision or scale mismatch")
    require(scene.display.shading.color_type == "MATERIAL" and not scene.display.shading.show_specular_highlight,
            "Workbench must use material colors without specular highlights")
    for name, (x, y, z) in ANCHORS.items():
        obj = scene.objects[name]
        require(obj.type == "EMPTY" and obj.hide_render and tuple(obj.matrix_world.translation) == (x, -z, y),
                f"Incorrect reference point {name}")
    require(scene.camera.name == next(iter(CAMERAS)) and all(scene.objects[n].data.type == "ORTHO" for n in CAMERAS)
            and all(scene.objects[n].data.type == "SUN" for n in LIGHTS), "Missing studio rig")
    nodes = [node for node in doc["nodes"] if "mesh" in node]
    require(len(nodes) == sum(obj.type == "MESH" for obj in scene.objects), "Mesh count mismatch")
    faces, materials, normal_error = 0, set(), 0.
    for node in nodes:
        obj = scene.objects[node["name"]]
        group = GROUPS[obj.name.partition(".")[0]]
        require(obj.name in bpy.data.collections[group].objects and np.allclose(obj.matrix_world, np.eye(4)),
                f"Unexpected group or transform for {obj.name}")
        mesh = obj.data
        coords = positions(mesh)
        if obj.name == SHADOW:
            require(not obj.hide_render and not obj.hide_viewport and len(mesh.materials) == 1
                    and np.allclose(np.linalg.norm(coords, axis=1), RADIUS, atol=EPS, rtol=0),
                    "Expected the visible sphere centred at the origin")
        loops = np.empty(len(mesh.loops), np.int32)
        mesh.loops.foreach_get("vertex_index", loops)
        normals = np.empty((len(loops), 3), np.float32)
        mesh.corner_normals.foreach_get("vector", normals.ravel())
        uv = np.empty((len(loops), 2), np.float32)
        mesh.uv_layers.active.uv.foreach_get("vector", uv.ravel())
        slots = np.empty(len(mesh.polygons), np.int32)
        mesh.polygons.foreach_get("material_index", slots)
        start = 0
        for prim in doc["meshes"][node["mesh"]]["primitives"]:
            ix = accessor(doc, binary, prim["indices"], "indices").ravel()
            stop = start + len(ix)
            tri = slice(start, stop)
            xyz, normal, tex = (accessor(doc, binary, prim["attributes"][k], k)[ix]
                                for k in ("POSITION", "NORMAL", "TEXCOORD_0"))
            for a in (xyz, normal):
                a[:, 1], a[:, 2] = -a[:, 2], a[:, 1].copy()
            tex[:, 1] = 1 - tex[:, 1]
            require(np.allclose(coords[loops[tri]], xyz, atol=1e-5, rtol=0)
                    and np.allclose(uv[tri], tex, atol=1e-6, rtol=0), f"Geometry or UV mismatch in {obj.name}")
            # Blender quantizes custom split normals. Compare directions to within one degree.
            delta = float(np.linalg.norm(normals[tri] - normal, axis=1).max())
            require(delta <= radians(1), f"Corner normal mismatch in {obj.name}, delta {delta}")
            normal_error = max(normal_error, delta)
            slot, = np.unique(slots[start//3:stop//3])
            material = mesh.materials[int(slot)]
            require((obj.name == SHADOW) == (material.name == "Horizon"), "Misplaced unlit material")
            check_material(material, doc["materials"][prim["material"]])
            materials.add(material.name)
            start = stop
        require(start == len(loops) == 3 * len(mesh.polygons), f"Triangle count mismatch in {obj.name}")
        faces += len(mesh.polygons)
    print(f"Verified {output.name}, {len(nodes)} meshes, {faces} triangles, {len(materials)} materials, "
          f"{len(ANCHORS)} anchors, max normal delta {normal_error:.6g}, GLB SHA256 {digest}")


def main():
    require(bpy.app.background and "--" in sys.argv, "Run in a separate background Blender process")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--check", action="store_true", help="Reopen and compare existing scene without saving")
    args = parser.parse_args(sys.argv[sys.argv.index("--")+1:])
    output = args.output.resolve()
    require(output.suffix.lower() == ".blend", "Choose an output .blend file")
    raw = SOURCE.read_bytes()
    digest = sha256(raw).hexdigest()
    doc, binary = read_glb(raw)
    check_scene(doc)
    if not args.check:
        build(output, digest)
    verify(output, digest, doc, binary)


if __name__ == "__main__":
    main()
