"""Blender 5.3 source scene, using exactly the grouped OBJ the Forge renderer loads."""
from pathlib import Path
from math import exp, pi, radians, sin, cos
import hashlib
import json
import runpy

import bpy
import bmesh
from mathutils import Vector, Quaternion

DIR = Path(__file__).resolve().parent
ROOT = DIR.parents[2]
MODEL = ROOT / "src/main/resources/assets/gt_shanhai/models/obj/starfall_spear/starfall_spear.obj"
REPORT = json.loads(MODEL.with_name("starfall_spear-source.json").read_bytes())
SCALE = REPORT["blocks_per_unit"]
SCENE = "坠星天矛 · 350 × 97 × 97"
PARTS = runpy.run_path(str(DIR / "cuts.py"))
finish_armour = runpy.run_path(str(DIR / "armour.py"))["finish_armour"]
PLASMA = runpy.run_path(str(DIR / "plasma.py"))
GROUPS = ("01  主环与约束轨", "02  方尖碑阵列", "03  上下炮板", "04  聚焦环与星门")


def enum(owner, prop, key):
    if key not in {i.identifier for i in owner.bl_rna.properties[prop].enum_items}:
        raise RuntimeError((prop, key))
    return key


def point(xyz):
    x, y, z = xyz
    return Vector((x, -z, y)) * SCALE


def camera(scene, name, xyz, target, lens, shift=(0, 0), roll=0):
    data = bpy.data.cameras.new(name)
    obj = bpy.data.objects.new(name, data)
    scene.collection.objects.link(obj)
    obj.location = point(xyz)
    obj.rotation_mode = enum(obj, "rotation_mode", "QUATERNION")
    obj.rotation_quaternion = (point(target) - obj.location).to_track_quat('-Z', 'Y') @ Quaternion((0,0,1), roll)
    data.sensor_fit = enum(data, "sensor_fit", "HORIZONTAL")
    data.sensor_width = 36
    data.lens = lens
    data.shift_x, data.shift_y = shift
    data.clip_end = 1600
    return obj


def new_node(tree, kind, x, y, label=""):
    n = tree.nodes.new(kind)
    n.location = x, y
    n.label = label
    return n


def surface(name):
    mat = bpy.data.materials.new("天矛 · " + name)
    if not mat.use_nodes:
        mat.use_nodes = True
    tree = mat.node_tree
    tree.nodes.clear()
    output = new_node(tree, "ShaderNodeOutputMaterial", 600, 0)
    return mat, tree, output


def gradient(node, stops):
    ramp = node.color_ramp
    ramp.elements[0].position, ramp.elements[0].color = stops[0]
    ramp.elements[1].position, ramp.elements[1].color = stops[-1]
    for t, color in stops[1:-1]:
        ramp.elements.new(t).color = color
    return node


def paints():
    result = {}
    for line in MODEL.with_suffix(".mtl").read_text("utf8").splitlines():
        if not line:
            continue
        key, *words = line.split()
        if key == "newmtl":
            name = words[0]
            mat, tree, output = surface(name)
            shader = new_node(tree, "ShaderNodeBsdfPrincipled", 220, 0, "钛钢涂层")
            tree.links.new(shader.outputs[0], output.inputs["Surface"])
            shader.inputs["Metallic"].default_value = .53
            shader.inputs["Roughness"].default_value = .34
            result[name] = mat
        elif key == "Kd":
            rgba = tuple(float(n) ** 2.2 for n in words) + (1,)
            shader.inputs["Base Color"].default_value = rgba
            mat.diffuse_color = rgba
        elif key == "Ke":
            shader.inputs["Emission Color"].default_value = (.16, .54, 1, 1)
            shader.inputs["Emission Strength"].default_value = 2.4 if name == "ice" else 4.5
        elif key == "map_Kd":
            path = (MODEL.parent / words[0]).resolve()
            tex = new_node(tree, "ShaderNodeTexImage", -480, 0, "原始 UV")
            tex.image = bpy.data.images.load(str(path), check_existing=False)
            tex.image.pack()
            tex.image.filepath = "//textures/" + name + ".png"
            # Unpack beside the portable scene, even on a different computer.
            for item in tex.image.packed_files:
                item.filepath = tex.image.filepath
            tree.links.new(tex.outputs["Color"], shader.inputs["Base Color"])
            tree.links.new(tex.outputs["Color"], shader.inputs["Emission Color"])
            shader.inputs["Emission Strength"].default_value = .22
            mat.diffuse_color = (.12, .20, .32, 1)
    return result


def element(group, name, data=None, parent=None):
    obj = bpy.data.objects.new(name, data)
    group.objects.link(obj)
    obj.parent = parent
    if data is None:
        obj.empty_display_size = 2
    return obj


def group(scene, name):
    col = bpy.data.collections.new(name)
    scene.collection.children.link(col)
    return col


def visible_from(obj, stage, rig):
    obj["stage"] = stage
    for prop in ("hide_render", "hide_viewport"):
        d = obj.driver_add(prop).driver
        var = d.variables.new()
        var.name = "stage"
        var.type = enum(var, "type", "SINGLE_PROP")
        var.targets[0].id = rig
        var.targets[0].data_path = '["stage"]'
        d.expression = f"stage < {stage}"


def component(name, mesh, xyz, tex, faces, mats):
    # Subsets only renumber the MTL and vertex tables. Keep local UV seams and the shared star pivot.
    vertices = {}
    polygons, material_ids, slots = [], [], {}
    for material, indices in faces:
        polygons.append(tuple(vertices.setdefault(i, len(vertices)) for i in indices))
        material_ids.append(slots.setdefault(material, len(slots)))
    data = bpy.data.meshes.new(name)
    data.from_pydata([xyz[i] for i in vertices], [], polygons)
    for key in slots:
        data.materials.append(mats[key])
    data.polygons.foreach_set("material_index", material_ids)
    layer = data.uv_layers.new(name="UVMap")
    layer.data.foreach_set("uv", [c for mat, tri in faces for i in tri for c in tex[i]])
    data.update()
    assert not data.validate(verbose=False) and len(data.polygons) == len(faces)
    return data


def focus_motor(pivot, rig, index):
    """Same two turns and four eased legs as StarfallSpearFocus, in Blender blocks."""
    rate = (.6, 1.8)[index]
    span = 499
    stroke = 1.15688 * (.30, .15)[index] * SCALE
    key = f"focus_{index}_phase"
    rig[key] = 0.0
    phase = rig.driver_add(f'["{key}"]').driver
    source = f"((frame-1)*{rate})"
    phase.expression = f"{source}-{span}*floor({source}/{span})"
    slide = pivot.driver_add("location", 0).driver
    var = slide.variables.new()
    var.name = "u"
    var.type = enum(var, "type", "SINGLE_PROP")
    var.targets[0].id = rig
    var.targets[0].data_path = f'["{key}"]'
    slide.expression = (f"-{stroke:.10f}*(smoothstep(0,124,u)-smoothstep(124,249,u)"
                        "+smoothstep(249,374,u)-smoothstep(374,499,u))")
    pivot["inward_blocks"] = stroke
    return span / (2 * 20 * rate)


def mechanics(scene, rig):
    mesh = PARTS["Mesh"](MODEL)
    mapping = PARTS["partition"](mesh)
    mats = paints()
    xyz = [point(tuple(map(float, s.split()))) for s in mesh.positions]
    tex = [tuple(map(float, s.split())) for s in mesh.uvs]
    for stage, names in PARTS["STAGES"].items():
        col = group(scene, GROUPS[stage - 1])
        number = 0
        for name in names:
            pivot = element(col, "轴 · " + name, parent=rig)
            pivot["model_group"] = name
            pivot["stage"] = stage
            if name.startswith(("orbit_", "focus_")):
                i = int(name[-1])
                if name.startswith("orbit_"):
                    axis, sign = [(2,1), (1,-1), (0,1)][i//2]
                    period = REPORT["orbit_periods_seconds"][i % 2]
                else:
                    axis, sign, period = 0, 1, focus_motor(pivot, rig, i)
                pivot["rotation_seconds"] = period
                driver = pivot.driver_add("rotation_euler", axis).driver
                driver.expression = f"(frame-1)*{sign*2*pi/(period*20):.15f}"
            for piece, indices in mapping[name].items():
                number += 1
                tag = f"{stage:02d}_{number:03d}"
                faces = [mesh.objects[name][i] for i in indices]
                obj = element(col, tag + " · " + piece, component(piece, mesh, xyz, tex, faces, mats), pivot)
                obj["piece_id"] = tag
                obj["model_group"] = name
                obj["piece"] = piece
                visible_from(obj, stage, rig)


def prepare(scene):
    if scene.name != SCENE or len(scene.objects):
        raise ValueError("An empty, dedicated Starfall scene is required")
    assert hashlib.sha256(MODEL.read_bytes()).hexdigest() == REPORT["obj_sha256"]
    scene["model_sha256"] = REPORT["obj_sha256"]
    scene["blocks_per_unit"] = SCALE
    scene["controller"] = "gt_shanhai:starfall_spear"
    scene["reference"] = "Age of Wonder · 2660548454 · 04"
    scene["anchor"] = "Y-up MC (0,25,32) relative to north controller · Blender (0,-32,25)"
    scene.render.resolution_x, scene.render.resolution_y = 1861, 604
    scene.render.resolution_percentage = 100
    scene.render.fps, scene.frame_start, scene.frame_end = 20, 1, 2495
    scene.frame_set(41)
    scene.render.image_settings.file_format = enum(scene.render.image_settings, "file_format", "PNG")
    scene.render.use_stamp_filename = False
    scene.render.use_stamp_hostname = False
    scene.render.film_transparent = False
    rig = element(scene.collection, "SS · 装配阶段 1–4")
    rig["stage"] = 4
    rig.id_properties_ui("stage").update(min=1, max=4, description="1 主环  2 方尖碑  3 主炮  4 聚焦环与星门")
    mechanics(scene, rig)
    ref = camera(scene, "A · 参考图机位", (-63.2344,33.3293,-64.0499), (0,0,0), 36.853,
                 (-.031671,-.004707), .009762)
    whole = camera(scene, "B · 全结构", (-60,32,-112), (9,-.7,0), 40)
    camera(scene, "C · 星门回望", (101,36,80), (21,0,0), 34)
    camera(scene, "D · 侧面", (14,0,-130), (14,0,0), 41)
    camera(scene, "E · 双聚焦环", (45,1.2,-7.5), (38.2,0,0), 14)
    scene.camera = whole
    for frame, title in ((1, "聚能"), (21, "出束"), (31, "抵达星门"), (32, "门闪峰值"),
                         (41, "稳定光束"), (70, "小环近端"), (101, "待机"),
                         (208, "大环近端"), (416, "大环远端"), (833, "双环两轮往复")):
        scene.timeline_markers.new(title, frame=frame)
    bpy.context.view_layer.update()
    bpy.context.view_layer.objects.active = rig
    rig.select_set(True)
    for area in bpy.context.screen.areas if bpy.context.screen else []:
        if area.type == "VIEW_3D":
            space = area.spaces.active
            space.overlay.show_overlays = False
            space.clip_end = 3000
            space.camera = whole
            space.region_3d.view_perspective = enum(space.region_3d, "view_perspective", "CAMERA")
            space.region_3d.view_camera_zoom = 3
            space.shading.color_type = enum(space.shading, "color_type", "MATERIAL")
    shells = [obj for obj in scene.objects if "piece_id" in obj]
    return len(shells), sum(len(o.data.polygons) for o in shells)


def world(scene):
    bg = bpy.data.worlds.new("穹幕 · 恒星际尘云")
    scene.world = bg
    if not bg.use_nodes:
        bg.use_nodes = True
    t = bg.node_tree
    t.nodes.clear()
    out = new_node(t, "ShaderNodeOutputWorld", 1050, 0)
    background = new_node(t, "ShaderNodeBackground", 800, 0)
    t.links.new(background.outputs[0], out.inputs["Surface"])
    coords = new_node(t, "ShaderNodeTexCoord", -1350, 0)
    cloud = new_node(t, "ShaderNodeTexNoise", -920, 250, "星际尘埃")
    cloud.inputs["Scale"].default_value = 6.1
    cloud.inputs["Detail"].default_value = 8.0
    cloud.inputs["Roughness"].default_value = .64
    cloud.inputs["Distortion"].default_value = .44
    t.links.new(coords.outputs["Normal"], cloud.inputs["Vector"])
    bed = gradient(new_node(t, "ShaderNodeValToRGB", -490, 250), [
        (.30, (.0008, .0015, .0050, 1)), (.41, (.003, .006, .017, 1)),
        (.502, (.009, .017, .049, 1)), (.56, (.025, .047, .114, 1)),
        (.64, (.073, .142, .27, 1)), (.76, (.20, .36, .56, 1))])
    t.links.new(cloud.outputs["Fac"], bed.inputs["Fac"])
    dots = new_node(t, "ShaderNodeTexVoronoi", -920, -170, "远方星点")
    dots.inputs["Scale"].default_value = 135
    t.links.new(coords.outputs["Normal"], dots.inputs["Vector"])
    stars = gradient(new_node(t, "ShaderNodeValToRGB", -490, -150), [
        (0, (1.5, 2.1, 3.7, 1)), (.035, (.20, .29, .44, 1)), (.065, (0, 0, 0, 1))])
    t.links.new(dots.outputs["Distance"], stars.inputs["Fac"])
    mix = new_node(t, "ShaderNodeVectorMath", 310, 0)
    mix.operation = enum(mix, "operation", "ADD")
    t.links.new(bed.outputs["Color"], mix.inputs[0])
    t.links.new(stars.outputs["Color"], mix.inputs[1])
    t.links.new(mix.outputs[0], background.inputs["Color"])
    return bg


def strength(socket, expression):
    d = socket.driver_add("default_value").driver
    d.expression = expression


def star_layer():
    mat, t, out = surface("蓝白恒星 · 光球")
    mat.diffuse_color = (.27, .66, 1, 1)
    coords = new_node(t, "ShaderNodeTexCoord", -1210, 150)
    texture = new_node(t, "ShaderNodeTexNoise", -980, 150)
    texture.noise_dimensions = enum(texture, "noise_dimensions", "4D")
    texture.inputs["Scale"].default_value = 16.7
    texture.inputs["Detail"].default_value = 6
    texture.inputs["Roughness"].default_value = .69
    texture.inputs["Distortion"].default_value = .32
    strength(texture.inputs["W"], ".003 * frame")
    t.links.new(coords.outputs["Generated"], texture.inputs["Vector"])
    plasma = gradient(new_node(t, "ShaderNodeValToRGB", -690, 100), [
        (.28, (.014, .041, .26, 1)), (.45, (.036, .16, .61, 1)),
        (.56, (.19, .66, 1.64, 1)), (.64, (.80, 1.70, 3.3, 1)), (.76, (2.7, 4.4, 7.0, 1))])
    t.links.new(texture.outputs["Fac"], plasma.inputs["Fac"])
    layer = new_node(t, "ShaderNodeLayerWeight", -950, -270)
    rim = gradient(new_node(t, "ShaderNodeValToRGB", -690, -270), [
        (.21, (0, 0, 0, 1)), (.49, (.09, .26, .61, 1)), (.7, (1.57, 4.1, 7.0, 1)),
        (.95, (7.0, 10.0, 14.0, 1))])
    t.links.new(layer.outputs["Facing"], rim.inputs["Fac"])
    add = new_node(t, "ShaderNodeVectorMath", -210, 10)
    add.operation = enum(add, "operation", "ADD")
    t.links.new(plasma.outputs[0], add.inputs[0])
    t.links.new(rim.outputs[0], add.inputs[1])
    emit = new_node(t, "ShaderNodeEmission", 200, 0)
    t.links.new(add.outputs[0], emit.inputs["Color"])
    strength(emit.inputs["Strength"], "1.02 + .58 * " + PLASMA["CHARGE"])
    t.links.new(emit.outputs[0], out.inputs["Surface"])
    return mat


def sphere(col, name, parent, mat, xyz, radius, stage):
    data = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=112, v_segments=64, radius=radius * SCALE)
    bm.to_mesh(data)
    bm.free()
    for p in data.polygons:
        p.use_smooth = True
    data.materials.append(mat)
    obj = element(col, name, data, parent)
    obj.location = point(xyz)
    visible_from(obj, stage, parent)
    return obj


def optics(scene, rig):
    col = group(scene, "05  光球与演示光路")
    sphere(col, "恒星 · 光球", rig, star_layer(), (0, 0, 0), REPORT["inferred_from_picture"]["star_radius"], 1)
    pivots = [scene.objects["轴 · focus_%d" % i] for i in range(2)]
    PLASMA["install"](col, rig, REPORT, SCALE, point, element, visible_from, pivots)
    return col


def lights(scene):
    col = group(scene, "06  场景照明")
    for name, pos, rgb, energy, size in (
            ("蓝白主星", (0,0,0), (.34,.61,1.0), 13500, 11),
            ("门环反光", (63,0,0), (.30,.53,1.0), 1750, 4)):
        data = bpy.data.lights.new(name, "POINT")
        data.energy, data.color = energy * SCALE**2, rgb
        data.shadow_soft_size = size * SCALE
        data.use_shadow = False
        element(col, name, data).location = point(pos)
    for name, pos, rgb, power in (
            ("轮廓光", (15,34,32), (.62,.77,1.0), 3.8),
            ("主光", (-22,29,-15), (.84,.92,1.0), 2.6),
            ("冷色补光", (7,-15,-26), (.40,.62,1.0), 1.5)):
        data = bpy.data.lights.new(name, "SUN")
        data.energy, data.color, data.angle = power, rgb, .16
        # The key and rim cast the directional shadows. The wide fill only lifts
        # occluded metal. A third cascade would overflow Eevee's 512 MiB pool in E.
        data.use_shadow = name != "冷色补光"
        obj = element(col, name, data)
        obj.location = point(pos)
        obj.rotation_euler = (-obj.location).to_track_quat("-Z", "Y").to_euler()


def composite(scene):
    tree = bpy.data.node_groups.new("星辉 · 350", "CompositorNodeTree")
    tree.interface.new_socket(name="Image", in_out="OUTPUT", socket_type="NodeSocketColor")
    render = new_node(tree, "CompositorNodeRLayers", -380, 0)
    render.scene = scene
    halo = new_node(tree, "CompositorNodeGlare", 0, 0, "恒星泛光")
    halo.inputs["Type"].default_value = "Bloom"
    halo.inputs["Quality"].default_value = "High"
    halo.inputs["Strength"].default_value = .52
    halo.inputs["Size"].default_value = .63
    halo.inputs["Threshold"].default_value = 1.1
    output = new_node(tree, "NodeGroupOutput", 410, 0)
    tree.links.new(render.outputs["Image"], halo.inputs["Image"])
    tree.links.new(halo.outputs["Image"], output.inputs[0])
    scene.compositing_node_group = tree
    scene.render.use_compositing = True


def finish(scene):
    rig = next(o for o in scene.objects if "stage" in o and o.parent is None)
    world(scene)
    optics(scene, rig)
    lights(scene)
    composite(scene)
    scene.eevee.taa_render_samples = 32
    scene.frame_set(41)
    bpy.context.view_layer.update()
    return len(scene.objects), len(scene.collection.children), scene.render.engine


def balance(scene):
    """Adapt the team-colour channel to the supplied blue-white B-star reference."""
    mats = {m.name.split(" · ",1)[1]:m for o in scene.objects if o.type=="MESH" and "piece_id" in o
            for m in o.data.materials}
    for key in ("obelisk_hull", "obelisk_core", "ring", "main"):
        t = mats[key].node_tree
        bsdf = next(n for n in t.nodes if n.type == "BSDF_PRINCIPLED")
        tex = next(n for n in t.nodes if n.type == "TEX_IMAGE")
        tex.location = -1020, 0
        channel = new_node(t, "ShaderNodeSeparateColor", -700, 0, "舰体明度")
        t.links.new(tex.outputs[0], channel.inputs[0])
        if key == "main":
            stops = [(0,(.002,.004,.009,1)),(.008,(.007,.012,.022,1)),(.045,(.087,.111,.144,1))]
        elif key == "ring":
            stops = [(0,(.003,.005,.012,1)),(.043,(.012,.020,.036,1)),(.16,(.035,.055,.090,1))]
        else:
            stops = [(0,(.003,.006,.016,1)),(.017,(.012,.018,.031,1)),(.15,(.118,.157,.205,1))]
        ramp = gradient(new_node(t, "ShaderNodeValToRGB", -390, 0, "冷钢与银钛"),stops)
        t.links.new(channel.outputs[1],ramp.inputs[0])
        t.links.new(ramp.outputs[0], bsdf.inputs["Base Color"])
        t.links.new(ramp.outputs[0], bsdf.inputs["Emission Color"])
        bsdf.inputs["Roughness"].default_value = .45
        bsdf.inputs["Metallic"].default_value = .61
        bsdf.inputs["Emission Strength"].default_value = .14
    body = next(o for o in scene.objects if o.name.startswith("恒星 · 光球"))
    surface_tree = body.data.materials[0].node_tree
    n = next(n for n in surface_tree.nodes if n.type == "TEX_NOISE")
    n.inputs["Scale"].default_value = 26.0
    n.inputs["Roughness"].default_value = .75
    ramps = sorted([n for n in surface_tree.nodes if n.type == "VALTORGB"],key=lambda n:n.location.y)
    for stop, (pos,color) in zip(ramps[0].color_ramp.elements,[
            (.05,(0,0,.015,1)),(.38,(.02,.12,.47,1)),(.58,(.76,3.2,7.0,1)),(.92,(6.0,10.0,17.0,1))]):
        stop.position,stop.color=pos,color
    for stop, color in zip(ramps[1].color_ramp.elements,[
            (.006,.025,.12,1),(.018,.075,.41,1),(.115,.44,1.25,1),(.49,1.22,3.3,1),(2.5,4.3,8.0,1)]):
        stop.color=color
    tree = scene.compositing_node_group
    glow = next(n for n in tree.nodes if n.type=="GLARE")
    glow.inputs["Strength"].default_value = .68
    glow.inputs["Size"].default_value = .74
    glow.inputs["Tint"].default_value = (.36, .67, 1, 1)
    tight = new_node(tree,"CompositorNodeGlare",320,30,"局部光晕")
    tight.inputs["Type"].default_value = "Fog Glow"
    tight.inputs["Quality"].default_value = "High"
    tight.inputs["Size"].default_value = .32
    tight.inputs["Strength"].default_value = .56
    tight.inputs["Threshold"].default_value = 1.55
    output = next(n for n in tree.nodes if n.type=="GROUP_OUTPUT")
    output.location = 640,0
    tree.links.new(glow.outputs[0],tight.inputs["Image"])
    tree.links.new(tight.outputs[0],output.inputs[0])
    scene["balanced"] = True
    return True


def glow_material(name, stops, tint, power):
    """A transparent luminous shell with falloff from the bright axis to the silhouette."""
    mat, t, out = surface(name)
    mat.surface_render_method = enum(mat, "surface_render_method", "BLENDED")
    mat.use_transparency_overlap = False
    mat.use_transparent_shadow = False
    mat.use_backface_culling = True
    mat.diffuse_color = (*tint, .0)
    weight = new_node(t, "ShaderNodeLayerWeight", -780, 80, "入射角")
    weight.inputs["Blend"].default_value = .5
    ramp = gradient(new_node(t, "ShaderNodeValToRGB", -520, 80, "等离子体外缘"),
                    [(x, (v*tint[0], v*tint[1], v*tint[2], 1)) for x, v in stops])
    t.links.new(weight.outputs["Facing"], ramp.inputs[0])
    emission = new_node(t, "ShaderNodeEmission", -130, 90)
    t.links.new(ramp.outputs[0], emission.inputs["Color"])
    strength(emission.inputs["Strength"], power)
    transparent = new_node(t, "ShaderNodeBsdfTransparent", -130, -130)
    add = new_node(t, "ShaderNodeAddShader", 230, 0)
    t.links.new(transparent.outputs[0], add.inputs[0])
    t.links.new(emission.outputs[0], add.inputs[1])
    t.links.new(add.outputs[0], out.inputs["Surface"])
    return mat


def scattering(scene):
    """Optical effects are separate from the indexed construction parts."""
    assert not scene.get("corona") and scene.get("balanced")
    rig = next(o for o in scene.objects if o.get("stage") and o.parent is None)
    col = next(c for c in scene.collection.children if c.name.startswith("05 "))
    charge = PLASMA["CHARGE"]
    glow = glow_material("光球 · 日冕", [(0, .013), (.085, .029), (.124, .16), (.154, .38),
            (.175, .66), (.203, .30), (.24, .15), (.29, .075), (.38, .031), (.53, .009), (.82, 0)],
            (.17, .53, 1), ".83 + 1.8 * " + charge)
    halo = sphere(col, "散射 · 日冕", rig, glow, (0,0,0), 10.65, 1)
    halo.display_type = enum(halo, "display_type", "TEXTURED")
    def profile(core, halo):
        return [(x, .66 * exp(-core*x) + .34 * exp(-halo*x)) for x in
                (0, .001, .002, .004, .007, .011, .016, .021, .027, .034, .044, .056,
                 .071, .09, .11, .135, .165, .20, .24, .29, .35, .42, .51, .63, .77, .96)]
    gate_mat = glow_material("星门 · 余辉", profile(145, 11), (.092,.24,1), PLASMA["HALO"])
    sphere(col, "散射 · 星门", rig, gate_mat, (REPORT["focus_and_gate"][-1],0,0), 6.4, 4)
    jet_mat = glow_material("方尖碑 · 射流辉光", profile(70, 13), (.15, .47, 1), ".82 * " + charge)
    for i, (yaw, roll) in enumerate(REPORT["axes"]):
        y, r = radians(yaw), radians(roll)
        axis = Vector((-cos(y)*cos(r), -sin(r), -sin(y)*cos(r)))
        center, size = (16.7, 5.6) if i == 0 else (13.2, 4.1)
        sphere(col, "散射 · 喷口 %02d" % i, rig, jet_mat, axis * center, size, 4)
    cloud = next(n for n in scene.world.node_tree.nodes if n.type == "TEX_NOISE")
    cloud.inputs["Scale"].default_value = 6.9
    cloud.inputs["Roughness"].default_value = .68
    cloud.inputs["Distortion"].default_value = .23
    scene["corona"] = True
    bpy.context.view_layer.update()


def save_standalone(output):
    """Build in a fresh Blender process. Leave interactive scenes and existing files untouched."""
    if not bpy.app.background or bpy.data.filepath or output.exists() or output.suffix != ".blend":
        raise ValueError("Use a new .blend path with blender -b --factory-startup")
    if len(bpy.data.scenes) != 1 or {o.name for o in bpy.context.scene.objects} != {"Cube", "Camera", "Light"}:
        raise RuntimeError("Expected an unmodified Blender factory scene")
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = SCENE
    scene["gtsh_view_session"] = "ss350"
    count, faces = prepare(scene)
    assert count == 129 and faces == REPORT["triangles"]
    finish(scene)
    balance(scene)
    scattering(scene)
    coating = finish_armour(scene)
    print("Starfall armour", coating)
    scene.render.filepath = "//renders/starfall-"
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                space = area.spaces.active
                space.overlay.show_overlays = False
                space.clip_end = 3000
                space.camera = scene.camera
                space.region_3d.view_perspective = enum(space.region_3d, "view_perspective", "CAMERA")
                space.region_3d.view_camera_zoom = 5
                space.shading.color_type = enum(space.shading, "color_type", "MATERIAL")
                if screen.name == "Layout":
                    space.shading.type = enum(space.shading, "type", "RENDERED")
                    space.shading.use_compositor = enum(space.shading, "use_compositor", "CAMERA")
    bpy.context.view_layer.update()
    bpy.ops.wm.save_as_mainfile(filepath=str(output), compress=True, relative_remap=False)
    print("Starfall", output, scene["model_sha256"], count, faces)


if __name__ == "__main__":
    import sys
    destination, = sys.argv[sys.argv.index("--") + 1:]
    save_standalone(Path(destination).resolve())
