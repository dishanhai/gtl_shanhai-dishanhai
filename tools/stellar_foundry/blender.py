"""Legacy Blender 5.3 press preview. Run in a fresh factory scene.

Use import_starforge.py to regenerate the current formed chambers and service dock.

blender -b --factory-startup -P tools/stellar_foundry/blender.py -- <new-output-folder>
"""
import json
import math
from pathlib import Path
import sys

import bmesh
import bpy
from mathutils import Matrix, Vector

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path.insert(0, str(HERE))
from parts import FINISHES, basis, billet, chamber, foundation, pistons, press, ram, rotor

ASSETS = ROOT / 'src/main/resources/assets/gt_shanhai'
LAYOUT = json.loads((ASSETS / 'multiblock/stellar_foundry.json').read_bytes())
CENTER = LAYOUT['center']
AXES = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))
BLOCKS = {'R': '7489A4', 'P': '4E627D', 'K': '6C7688', 'C': '7BBDD1', 'F': '72ABB9',
          'X': '3EABD2', 'H': '306367'}
# The editable construction grid retains its own block sprites. The assembled machine uses metal finishes.
SKINS = {key: value['Name'].split(':')[1] for key, value in LAYOUT['palette'].items()
         if value['Name'].startswith('gt_shanhai:stellar_foundry_')}
assert set(SKINS) == set('NWGTDBS')
SKINS.update({key+'_top': SKINS[key]+'_top' for key in 'WDBS'})


def rgb(text):
    def linear(channel):
        return channel/12.92 if channel < .04045 else ((channel+.055)/1.055)**2.4
    return tuple(linear(byte/255) for byte in bytes.fromhex(text)) + (1,)


def collection(scene, name):
    group = bpy.data.collections.new(name)
    scene.collection.children.link(group)
    return group


def place(group, name, data, position=(0, 0, 0)):
    obj = bpy.data.objects.new(name, data)
    group.objects.link(obj)
    obj.location = AXES @ Vector(position)
    return obj


def material(name, color, glow, metallic=.66, texture=None):
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = rgb(color)
    mat.use_nodes = True
    bsdf = next(n for n in mat.node_tree.nodes if n.type == 'BSDF_PRINCIPLED')
    bsdf.inputs['Base Color'].default_value = mat.diffuse_color
    bsdf.inputs['Roughness'].default_value = .34 if metallic else .68
    bsdf.inputs['Metallic'].default_value = metallic
    if glow:
        bsdf.inputs['Emission Color'].default_value = mat.diffuse_color
        bsdf.inputs['Emission Strength'].default_value = glow
    if texture:
        surface = mat.node_tree.nodes.new('ShaderNodeTexImage')
        surface.location = (bsdf.location.x - 340, bsdf.location.y)
        surface.interpolation = 'Closest'
        surface.image = bpy.data.images.load(str(ASSETS / 'textures/block' / (texture+'.png')), check_existing=True)
        surface.image.pack()
        surface.image.filepath = '//textures/'+texture+'.png'
        mat.node_tree.links.new(surface.outputs['Color'], bsdf.inputs['Base Color'])
        if glow:
            mat.node_tree.links.new(surface.outputs['Color'], bsdf.inputs['Emission Color'])
    return mat


def grid_cells():
    cx, cy, cz = CENTER
    return {(x-cx, y-cy, z-cz): value for z, layer in enumerate(LAYOUT['aisles'])
            for y, row in enumerate(layer) for x, value in enumerate(row) if value not in ' .'}


def block_layer(group, grid, skins):
    # Keep disconnected chambers independently selectable and each block a separable island.
    faces = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]
    corners = [(x, y, z) for x in (-.492, .492) for y in (-.492, .492) for z in (-.492, .492)]
    mats = {c: material('GT / '+c, color, .30 if c in 'XC' else 0, .36) for c, color in BLOCKS.items()}
    mats.update(skins)
    slots = {name: index for index, name in enumerate(mats)}
    # -X, +X, bottom, top, -Z, +Z. Roller rails run along X.
    square = [(0, 0), (1, 0), (1, 1), (0, 1)]
    uv = [component for shift in (0, 1, 0, 3, 1, 0) for pair in square[shift:]+square[:shift]
          for component in pair]
    unseen = set(grid)
    count = 0
    while unseen:
        first = min(unseen)
        unseen.remove(first)
        pending, points, polys, colors = [first], [], [], []
        while pending:
            cell = pending.pop()
            x, y, z = cell
            start = len(points)
            points.extend((x+i, -z-j, y+k) for i, k, j in corners)
            polys.extend(tuple(start+i for i in f) for f in faces)
            symbol = grid[cell]
            side = slots[symbol]
            if symbol+'_top' in slots:
                colors.extend((side, side, slots['N'], slots[symbol+'_top'], side, side))
            else:
                colors.extend([side]*6)
            for pos in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
                if pos in unseen:
                    pending.append(pos)
                    unseen.remove(pos)
        name = 'Polar foundation' if len(points) > 8000 else f'Chamber frame {count+1:02}'
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(points, [], polys)
        for mat in mats.values():
            mesh.materials.append(mat)
        mesh.polygons.foreach_set('material_index', colors)
        layer = mesh.uv_layers.new(name='Block faces')
        layer.data.foreach_set('uv', uv*(len(points)//8))
        mesh.update()
        obj = place(group, name, mesh)
        obj['block_count'] = len(points)//8
        count += 1
    assert count == 25
    return count


def rigid_mesh(name, part, materials):
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata([(x, -z, y) for x, y, z in part.points], [], part.faces)
    names = list(dict.fromkeys(part.finishes))
    for key in names:
        mesh.materials.append(materials[key])
    mesh.polygons.foreach_set('material_index', [names.index(k) for k in part.finishes])
    uv = mesh.uv_layers.new(name='Machining')
    for poly in mesh.polygons:
        if len(poly.vertices) == 4:
            corners = [(.02, .02), (.98, .02), (.98, .98), (.02, .98)]
        else:
            # Keep the same machining coordinates across a split, convex cylinder end or shutter.
            points = [mesh.vertices[i].co for i in poly.vertices]
            axis = max(range(3), key=lambda i: abs(poly.normal[i]))
            u, v = (axis+1) % 3, (axis+2) % 3
            x0, y0 = min(p[u] for p in points), min(p[v] for p in points)
            w, h = max(p[u] for p in points)-x0, max(p[v] for p in points)-y0
            corners = [(.02+.96*(p[u]-x0)/w, .02+.96*(p[v]-y0)/h) for p in points]
        for index, coord in zip(poly.loop_indices, corners):
            uv.data[index].uv = coord
    mesh.update()
    assert not mesh.validate(verbose=True)
    return mesh


def export_obj(folder, mesh):
    """Use authored local coordinates. Rotate Blender Z-up back to MC, without the object's pose."""
    lines = ['mtllib foundry.mtl', 'o '+mesh.name]
    for vertex in mesh.vertices:
        x, y, z = vertex.co
        lines.append(f'v {x:.6f} {z:.6f} {-y:.6f}')
    indices = {}
    uv_ids = []
    for loop in mesh.uv_layers.active.data:
        uv = tuple(round(f, 6) for f in loop.uv)
        if uv not in indices:
            indices[uv] = len(indices)+1
            lines.append(f'vt {uv[0]} {uv[1]}')
        uv_ids.append(indices[uv])
    last = None
    for poly in mesh.polygons:
        name = mesh.materials[poly.material_index].name
        if name != last:
            lines.append('usemtl '+name)
            last = name
        face = [f'{mesh.loops[i].vertex_index+1}/{uv_ids[i]}' for i in poly.loop_indices]
        # Forge consumes four vertices. All authored end caps are even and convex.
        assert len(face) >= 4 and len(face) % 2 == 0
        for index in range(1, len(face)-2, 2):
            lines.append('f '+' '.join([face[0], *face[index:index+3]]))
    (folder/(mesh.name+'.obj')).write_text('\n'.join(lines)+'\n', 'utf8', newline='\n')
    textures = {'particle': '#steel', 'steel': 'gt_shanhai:block/multiblock/stellar_foundry/cast_steel'}
    model = dict(parent='minecraft:block/block', ambientocclusion=False, loader='forge:obj',
                 model='gt_shanhai:models/obj/stellar_foundry/'+mesh.name+'.obj', flip_v=True,
                 automatic_culling=False, emissive_ambient=True, textures=textures)
    path = folder.parent / 'block' / (mesh.name+'.json')
    path.write_text(json.dumps(model, indent=2)+'\n', 'utf8', newline='\n')


def export_materials(folder):
    lines = []
    for name, (color, light) in FINISHES.items():
        ambient = ' '.join([f'{light/15:.6f}']*3)
        diffuse = ' '.join(f'{value/255:.6f}' for value in bytes.fromhex(color))
        lines.extend(['newmtl '+name, 'Ka '+ambient, 'Kd '+diffuse, 'map_Kd #steel', 'forge_TintIndex -1', ''])
    (folder/'foundry.mtl').write_text('\n'.join(lines), 'utf8', newline='\n')


def assembly(deck, foundry, moving, folder):
    parts = {'chamber': chamber(), 'brackets': foundation(LAYOUT), 'press': press(),
             'ram': ram(), 'billet': billet(), 'pistons': pistons(), 'rotor': rotor()}
    materials = {name: material(name, color, 3.7*(light/15)**2) for name, (color, light) in FINISHES.items()}
    meshes = {name: rigid_mesh(name, part, materials) for name, part in parts.items()}
    folder.mkdir(parents=True, exist_ok=False)
    (folder.parent / 'block').mkdir()
    export_materials(folder)
    for mesh in meshes.values():
        export_obj(folder, mesh)
    for pitch, radius, width, length in LAYOUT['banks']:
        for angle in LAYOUT['azimuth']:
            rotation = Matrix(basis(angle, pitch).T.tolist())
            obj = place(foundry, f'Casting shield {pitch:+} / {angle:03}', meshes['chamber'],
                        rotation @ Vector((0, 0, -radius)))
            obj.rotation_euler = (AXES @ rotation @ AXES.transposed()).to_euler()
            obj.scale = (width/8.4, 1, length/22)
    place(deck, 'Distribution rings and polar column', meshes['brackets'])
    x, y, z = [v-c for v, c in zip(LAYOUT['controller'], CENTER)]
    origin = (x, y+.5, z+6)
    place(deck, 'Die frame', meshes['press'], origin)
    slide = place(deck, 'Travelling ram', meshes['ram'], origin)
    plungers = place(deck, 'Hydraulic plungers', meshes['pistons'], (origin[0],origin[1]+3.84,origin[2]))
    coil = place(moving, 'Field shaper', meshes['rotor'], (0,y+6.96,0))
    bar = place(moving, 'Ingot', meshes['billet'], (origin[0],origin[1]+.60,origin[2]))
    # Frame 1 is idle. A 2-second operating sample occupies frames 2..42 at 20 fps.
    for frame in range(1, 43):
        t = max(0, (frame-2)/40)
        descent = 1.61*stroke(t)
        slide.location.z = origin[1] - descent
        slide.keyframe_insert(data_path='location', index=2, frame=frame)
        plungers.scale.z = 3.84 - 3.612 + descent
        plungers.keyframe_insert(data_path='scale', index=2, frame=frame)
        coil.rotation_euler.z = t*math.pi/6
        coil.keyframe_insert(data_path='rotation_euler', index=2, frame=frame)
        height = .48 if t >= .5 else min(.68, 2.69-descent-.60)
        spread = math.sqrt(.48/height)
        bar.scale = (spread, spread, height/.48)
        bar.location.x = travel(t)
        bar.keyframe_insert(data_path='scale', frame=frame)
        bar.keyframe_insert(data_path='location', index=0, frame=frame)
    for frame, hidden in ((1, True), (2, False)):
        bar.hide_render = bar.hide_viewport = hidden
        bar.keyframe_insert(data_path='hide_render', frame=frame)
        bar.keyframe_insert(data_path='hide_viewport', frame=frame)
    return meshes


def ease(x):
    t = min(1, max(0, x))
    return t*t*(3-2*t)


def stroke(t):
    return ease((t-.27)/.19) - ease((t-.54)/.19)


def travel(t):
    return 4.65*(ease(t/.27)+ease((t-.73)/.27)-1)


def node(tree, kind, x, y, **values):
    result = tree.nodes.new(kind)
    result.location = (x, y)
    for key, value in values.items():
        result.inputs[key].default_value = value
    return result


def ramp(tree, x, y, stops):
    result = node(tree, 'ShaderNodeValToRGB', x, y)
    colors = result.color_ramp
    colors.interpolation = 'EASE'
    colors.elements.remove(colors.elements[1])
    for i, (pos, color) in enumerate(stops):
        el = colors.elements.new(pos) if i else colors.elements[0]
        el.position, el.color = pos, (*color, 1)
    return result


def stellar_surface(group):
    mat = bpy.data.materials.new('Photosphere / blue convective cells')
    mat.use_nodes = True
    tree = mat.node_tree
    tree.nodes.clear()
    link = tree.links.new
    tex = node(tree, 'ShaderNodeTexCoord', -1100, 190)
    noise = node(tree, 'ShaderNodeTexNoise', -890, 190, Scale=7.2, Detail=7.0, Roughness=.63, Distortion=.52)
    link(tex.outputs['Generated'], noise.inputs['Vector'])
    cells = ramp(tree, -615, 200, [(.25, (.001, .009, .067)), (.407, (.005, .055, .265)),
                                  (.505, (.033, .25, .69)), (.56, (.175, .66, 1.48)),
                                  (.614, (.69, 1.47, 2.74)), (.725, (4.8, 6.4, 8.5))])
    link(noise.outputs['Fac'], cells.inputs[0])
    geom = node(tree, 'ShaderNodeNewGeometry', -1100, -280)
    normal = node(tree, 'ShaderNodeVectorMath', -875, -300)
    normal.operation = 'DOT_PRODUCT'
    link(geom.outputs['Normal'], normal.inputs[0])
    link(geom.outputs['Incoming'], normal.inputs[1])
    limb = ramp(tree, -610, -240, [(0, (10.5, 18.0, 28.0)), (.25, (3.0, 8.4, 14.0)),
                                  (.40, (.49, 1.55, 3.45)), (.58, (.028, .13, .38)), (1, (0, 0, 0))])
    link(normal.outputs['Value'], limb.inputs['Fac'])
    fade = node(tree, 'ShaderNodeMixRGB', -295, 120, Fac=1)
    fade.blend_type = 'ADD'
    link(cells.outputs[0], fade.inputs[1])
    link(limb.outputs[0], fade.inputs[2])
    flux = node(tree, 'ShaderNodeEmission', -75, 120, Strength=1.55)
    link(fade.outputs[0], flux.inputs['Color'])
    link(flux.outputs[0], node(tree, 'ShaderNodeOutputMaterial', 155, 120).inputs[0])
    mesh = bpy.data.meshes.new('Photosphere')
    sphere = bmesh.new()
    bmesh.ops.create_uvsphere(sphere, u_segments=160, v_segments=96, radius=LAYOUT['radius'])
    sphere.to_mesh(mesh)
    sphere.free()
    mesh.materials.append(mat)
    for face in mesh.polygons:
        face.use_smooth = True
    place(group, 'Blue star', mesh)


def backdrop(scene):
    world = bpy.data.worlds.new('Ionised dust')
    scene.world = world
    world.use_nodes = True
    tree = world.node_tree
    tree.nodes.clear()
    link = tree.links.new
    tex = node(tree, 'ShaderNodeTexCoord', -1050, 200)
    noise = node(tree, 'ShaderNodeTexNoise', -820, 235, Scale=3.2, Detail=8., Roughness=.62, Distortion=.85)
    link(tex.outputs['Generated'], noise.inputs['Vector'])
    color = ramp(tree, -590, 230, [(.25, (.001, .002, .009)), (.48, (.004, .008, .025)),
                                   (.573, (.012, .04, .063)), (.63, (.024, .094, .13)),
                                   (.68, (.18, .106, .068)), (.76, (.53, .225, .068))])
    link(noise.outputs['Fac'], color.inputs[0])
    specks = node(tree, 'ShaderNodeTexVoronoi', -820, -150, Scale=132)
    link(tex.outputs['Generated'], specks.inputs['Vector'])
    shine = ramp(tree, -590, -150, [(0, (1.5, 2, 2.9)), (.04, (.36, .5, .85)), (.088, (0, 0, 0))])
    link(specks.outputs['Distance'], shine.inputs[0])
    sky = node(tree, 'ShaderNodeMixRGB', -300, 110, Fac=1)
    sky.blend_type = 'ADD'
    link(color.outputs[0], sky.inputs[1])
    link(shine.outputs[0], sky.inputs[2])
    bg = node(tree, 'ShaderNodeBackground', -77, 123, Strength=1.1)
    link(sky.outputs[0], bg.inputs[0])
    link(bg.outputs[0], node(tree, 'ShaderNodeOutputWorld', 133, 125).inputs[0])
    tree = bpy.data.node_groups.new('Cradle / optical bloom', 'CompositorNodeTree')
    scene.compositing_node_group = tree
    tree.interface.new_socket(name='Image', in_out='OUTPUT', socket_type='NodeSocketColor')
    source = node(tree, 'CompositorNodeRLayers', -360, 0)
    source.scene = scene
    glow = node(tree, 'CompositorNodeGlare', -120, 0, Type='Fog Glow', Threshold=1.6,
                Strength=.43, Size=.7, Quality='High')
    target = node(tree, 'NodeGroupOutput', 160, 0)
    tree.links.new(source.outputs['Image'], glow.inputs['Image'])
    tree.links.new(glow.outputs['Image'], target.inputs[0])


def aim(obj, target):
    obj.rotation_euler = (AXES @ Vector(target) - obj.location).to_track_quat('-Z', 'Y').to_euler()


def lighting(scene, group):
    for name, location, strength, color, spread in (
            ('Blue key', (-58, 57, -63), 175000, (.54, .74, 1), 56),
            ('Polar fill', (12, -18, -61), 69000, (.44, .66, 1), 35),
            ('Warm edge', (72, 12, 35), 205000, (1, .52, .21), 42),
            ('Core spill', (0, -37, 0), 8100, (.34, .72, 1), 10)):
        data = bpy.data.lights.new(name, 'AREA')
        data.energy, data.color, data.shape, data.size = strength, color, 'DISK', spread
        light = place(group, name, data, location)
        aim(light, (0, -45, -7) if name == 'Core spill' else (0, 0, 0))
    cameras = [('Foundry', (21, 17, -141), (0, -4, 0), 46),
               ('Die', (7.2, -37.5, -24.2), (0, -42.3, -7.5), 39),
               ('Shield', (18, 12.5, -58), (1, 8, -39), 36)]
    for name, location, target, lens in cameras:
        data = bpy.data.cameras.new(name)
        data.lens = lens
        camera = place(group, name, data, location)
        aim(camera, target)
        if name == 'Foundry':
            scene.camera = camera


def build(output):
    if bpy.data.filepath or sorted(o.name for o in bpy.data.objects) != ['Camera', 'Cube', 'Light']:
        raise ValueError('Start a separate Blender process with --factory-startup')
    output.mkdir(parents=True, exist_ok=False)
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.name = '恒星铸造厂 · Stellar Foundry'
    grid = grid_cells()
    skins = {key: material(key, 'FFFFFF', .45 if key[0] in 'WS' else 0, .36, texture)
             for key, texture in SKINS.items()}
    construction = collection(scene, '01 · Builder / blocks')
    block_layer(construction, grid, skins)
    construction.hide_render = construction.hide_viewport = True
    meshes = assembly(collection(scene, '02 · Press'), collection(scene, '03 · Shields'),
                      collection(scene, '04 · Cast'), output/'obj')
    stellar_surface(collection(scene, '05 · Star'))
    backdrop(scene)
    lighting(scene, collection(scene, '06 · Lights and cameras'))
    scene.render.engine = 'BLENDER_EEVEE'
    scene.eevee.taa_render_samples = 32
    scene.render.resolution_x, scene.render.resolution_y = 1800, 1800
    scene.render.resolution_percentage = 100
    scene.render.fps = 20
    scene.frame_end = 42
    scene.frame_set(22)
    scene.render.image_settings.file_format = 'PNG'
    scene.view_settings.view_transform = 'AgX'
    scene.view_settings.look = 'AgX - Medium High Contrast'
    scene.render.filepath = '//stellar_foundry.png'
    scene['source'] = LAYOUT['id']
    scene['block_count'] = len(grid)
    scene['origin'] = 'Star centre. Blender X,Y,Z = Minecraft X,-Z,Y. One block = one unit.'
    scene['sample'] = 'Idle 1 / forging 2–42 / peak 22'
    for area in bpy.context.screen.areas if bpy.context.screen else ():
        if area.type == 'VIEW_3D':
            area.spaces.active.region_3d.view_perspective = 'CAMERA'
            area.spaces.active.overlay.show_overlays = False
    bpy.ops.wm.save_as_mainfile(filepath=str(output/'stellar_foundry.blend'), compress=True)
    print('Stellar Foundry', output, 'objects', len(scene.objects), 'blocks', len(grid),
          'rigid meshes', {key: len(mesh.polygons) for key, mesh in meshes.items()})


if __name__ == '__main__':
    build(Path(sys.argv[sys.argv.index('--')+1]).resolve())
