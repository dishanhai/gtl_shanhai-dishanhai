"""Call finish_armour(scene) once, after balance() and scattering()."""


def finish_armour(scene):
    """Shade the original four UV coatings in Eevee. No geometry modifiers or baked images."""
    from array import array
    from collections import defaultdict
    from math import atan2, pi, hypot, tau
    from mathutils import Vector
    import bpy

    if not (scene.get("balanced") and scene.get("corona")) or scene.get("armour_finish"):
        raise ValueError("Apply the finish once to a balanced 350 scene with optics")
    names = {"main", "ring", "obelisk_hull", "obelisk_core"}
    parts = [o for o in scene.objects if "piece_id" in o and
             o["model_group"].startswith(("barrel_", "stator", "obelisk_"))]
    mats = {m.name.split(" · ", 1)[1]:m for obj in parts for m in obj.data.materials}
    if set(mats) != names or len(parts) != 30:
        raise ValueError("Unexpected armour modules")

    # A loop stores three physical distances to nearby convex edges. Search across
    # coplanar neighbours so triangulation diagonals never turn into highlights.
    # UV splits have distinct indices. Match their positions without welding.
    def attributes(obj):
        mesh, part = obj.data, obj["model_group"]
        vertices = [v.co.copy() for v in mesh.vertices]
        points = [v.to_tuple() for v in vertices]
        triangles = [tuple(p.vertices) for p in mesh.polygons]
        normals = [p.normal.copy() for p in mesh.polygons]
        edges, adjacent, creases = defaultdict(list), defaultdict(list), defaultdict(list)
        for i, tri in enumerate(triangles):
            for j in range(3):
                p, q = points[tri[j]], points[tri[j-1]]
                edges[min(p,q),max(p,q)].append((i,tri[j],tri[j-1],tri[j-2]))
        for edge in edges.values():
            if len(edge) != 2:
                continue
            for (i,a,b,c), (j,*_) in (edge,edge[::-1]):
                dot = normals[i].dot(normals[j])
                if dot > .9993:
                    adjacent[i].append(j)
                if -.995 < dot < .935:
                    ab = (vertices[b]-vertices[a]).normalized()
                    toward = vertices[c]-vertices[a]
                    inward = (toward-ab*toward.dot(ab)).normalized()
                    creases[i].append((vertices[a],inward,toward.dot(normals[j]) > 0))

        # Follow each shaft, the barrel length or the circular rolling direction.
        # All three coordinates travel with the component, independent of camera.
        shaft = part.startswith("obelisk_")
        if shaft:
            axis = sum(vertices, Vector((0,0,0))).normalized()
            # Project onto the actual long axis; the meshes have a slight offset from
            # the star so using their centroid alone can skew the brush direction.
            if part.startswith("obelisk_hull_"):
                ordered = sorted(vertices, key=axis.dot)
                ends = []
                for tip in (ordered[0], ordered[-1]):
                    cap = [p for p in ordered if abs((p-tip).dot(axis))<.15]
                    ends.append(sum(cap, Vector((0,0,0)))/len(cap))
                axis = (ends[1]-ends[0]).normalized()
            side = Vector((0,0,1)).cross(axis).normalized()
            up = axis.cross(side)
        def coords(p):
            if part == "stator":
                return (atan2(p.z,p.y)*40, p.x, hypot(p.y,p.z))
            if shaft:
                return (axis.dot(p),side.dot(p),up.dot(p))
            return p.to_tuple()
        grain = [coords(v) for v in vertices]
        brush, bevel, recess, flow = (array("f") for _ in range(4))
        for i, tri in enumerate(triangles):
            neighbours = {i, *adjacent[i]}
            for j in tuple(neighbours):
                neighbours.update(adjacent[j])
            dists = [[],[]]
            for j in sorted(neighbours):
                for p, inward, valley in creases[j]:
                    d = tuple((vertices[v]-p).dot(inward) for v in tri)
                    if -.002 <= min(d) <= 1.0:
                        dists[valley].append(tuple(max(0,x) for x in d))
            convex, concave = (sorted(row,key=sum) for row in dists)
            start = grain[tri[0]][0]
            for k,v in enumerate(tri):
                along, y, z = grain[v]
                if part == "stator":
                    along -= round((along-start)/(80*pi))*80*pi
                    # Interpolate only along the revolution, preserving the ridge
                    # profile across the 12 longitudinal metal strips.
                    p = vertices[v]
                    n = normals[i]
                    radial = hypot(n.y,n.z)/hypot(p.y,p.z)
                    if n.y*p.y+n.z*p.z < 0:
                        radial = -radial
                    flow.extend((n.x,p.y*radial,p.z*radial))
                brush.extend((along,y,z))
                bevel.extend(convex[n][k] if n < len(convex) else 4.0 for n in range(3))
                recess.append(concave[0][k] if concave else 4.0)
        for name, kind, prop, values in (("SS_roll","FLOAT_VECTOR","vector",brush),
                                         ("SS_convex","FLOAT_VECTOR","vector",bevel),
                                         ("SS_valley","FLOAT","value",recess)):
            layer = mesh.attributes.new(name=name,type=kind,domain="CORNER")
            layer.data.foreach_set(prop,values)
        if flow:
            smooth = mesh.attributes.new(name="SS_flow",type="FLOAT_VECTOR",domain="CORNER")
            smooth.data.foreach_set("vector",flow)
        mesh.update()
        return sum(map(len,creases.values()))//2

    counts = sum(attributes(o) for o in parts)
    tree = bpy.data.node_groups.new("天矛 · 拉丝钛钢", "ShaderNodeTree")
    for name, kind in (("底色","Color"), ("板距","Float"), ("棱宽","Float"), ("接缝","Float"), ("基底法线","Vector")):
        tree.interface.new_socket(name=name,in_out="INPUT",socket_type="NodeSocket"+kind)
    for name, kind in (("镀层","Color"), ("粗糙度","Float"), ("法线","Vector")):
        tree.interface.new_socket(name=name,in_out="OUTPUT",socket_type="NodeSocket"+kind)
    def node(key, x, y, label=""):
        n = tree.nodes.new(key)
        n.location = (x,y)
        n.label = label
        return n
    def wire(value, socket):
        if isinstance(value, bpy.types.NodeSocket):
            tree.links.new(value,socket)
        else:
            socket.default_value = value
    def op(key,a,b,x,y,c=None):
        n = node("ShaderNodeMath",x,y)
        n.operation = key
        wire(a,n.inputs[0])
        wire(b,n.inputs[1])
        if c is not None:
            wire(c,n.inputs[2])
        return n.outputs[0]
    def profile(x,y,label,source,stops):
        ramp = node("ShaderNodeValToRGB",x,y,label)
        wire(source,ramp.inputs[0])
        elements = ramp.color_ramp.elements
        for i,(at,color) in enumerate(stops):
            e = elements[i] if i<2 else elements.new(at)
            e.position = at
            e.color = (color,color,color,1)
        return ramp.outputs[0]
    def attribute(name,x,y):
        n = node("ShaderNodeAttribute",x,y,name)
        n.attribute_name = name
        return n

    inputs = node("NodeGroupInput",-1970,0).outputs
    outputs = node("NodeGroupOutput",1740,0).inputs
    edge = attribute("SS_convex",-1970,590)
    xyz = node("ShaderNodeSeparateXYZ",-1740,590)
    wire(edge.outputs["Vector"],xyz.inputs[0])
    nearest = op("MINIMUM",op("MINIMUM",xyz.outputs[0],xyz.outputs[1],-1540,590),xyz.outputs[2],-1340,590)
    dist = op("DIVIDE",nearest,inputs["棱宽"],-1130,590)
    valley = attribute("SS_valley",-1550,910)
    crease = op("DIVIDE",valley.outputs["Fac"],inputs["棱宽"],-1130,910)
    # A rounded cross-section in physical units drives the normal, with a fine
    # polished ridge and a muted shoulder just inside the exposed metal.
    bevel = profile(-880,600,"卷边截面",dist,[(0,0),(.18,.43),(.44,.78),(.72,.95),(1,1)])
    glint = profile(-880,350,"磨亮棱线",dist,[(0,.86),(.24,.98),(.63,.21),(.92,0),(1,0)])
    gap = profile(-880,910,"阴角",crease,[(0,.16),(.29,.38),(.86,.92),(1,1)])
    roll = attribute("SS_roll",-1970,-390)
    axis = node("ShaderNodeSeparateXYZ",-1740,-390)
    wire(roll.outputs["Vector"],axis.inputs[0])
    position = op("DIVIDE",axis.outputs[0],inputs["板距"],-1530,-390)
    interval = op("FRACT",position,0,-1320,-390)
    joint = op("PINGPONG",interval,.5,-1120,-390)
    joint = op("MULTIPLY",joint,inputs["板距"],-880,-370)
    width = op("DIVIDE",joint,inputs["接缝"],-660,-370)
    seam = profile(-435,-330,"嵌缝与切削面",width,[(0,.15),(.20,.34),(.42,.83),(.58,1),(.72,.89),(1,.89)])
    # One stable colour per rolled plate, a subtler fine grain on each plate.
    panel = op("FLOOR",position,0,-1130,-670)
    white = node("ShaderNodeTexWhiteNoise",-895,-670,"分段氧化")
    white.noise_dimensions = '1D'
    wire(panel,white.inputs["W"])
    variance = op("MULTIPLY_ADD",white.outputs["Value"],.32,-665,-680,.86)
    scale = node("ShaderNodeVectorMath",-1500,-980,"轧制方向")
    scale.operation = "MULTIPLY"
    wire(roll.outputs["Vector"],scale.inputs[0])
    scale.inputs[1].default_value = (.34,6.3,6.3)
    grain = node("ShaderNodeTexNoise",-1230,-980,"钛钢拉丝")
    grain.inputs["Scale"].default_value = 1
    grain.inputs["Detail"].default_value = 2
    grain.inputs["Roughness"].default_value = .56
    wire(scale.outputs[0],grain.inputs["Vector"])
    tooth = op("MULTIPLY_ADD",grain.outputs["Fac"],.47,-880,-980,.765)
    tone = op("MULTIPLY",tooth,variance,-415,-675)
    tone = op("MULTIPLY",tone,seam,-110,-320)
    tone = op("MULTIPLY",tone,gap,120,320)
    tone = op("MULTIPLY_ADD",glint,.76,350,320,tone)
    substrate = node("ShaderNodeVectorMath",600,320,"压延钢色")
    substrate.operation = "SCALE"
    wire(inputs["底色"],substrate.inputs[0])
    wire(tone,substrate.inputs["Scale"])
    lip = node("ShaderNodeVectorMath",620,590,"切削露银")
    lip.operation = "SCALE"
    lip.inputs[0].default_value = (.124,.171,.214)
    wire(glint,lip.inputs["Scale"])
    color = node("ShaderNodeVectorMath",930,320)
    color.operation = "ADD"
    wire(substrate.outputs[0],color.inputs[0])
    wire(lip.outputs[0],color.inputs[1])
    wire(color.outputs[0],outputs["镀层"])
    rough = op("MULTIPLY_ADD",grain.outputs["Fac"],.29,-375,-965,.274)
    rough = op("MULTIPLY_ADD",glint,-.14,100,-950,rough)
    wire(rough,outputs["粗糙度"])
    height = op("MULTIPLY_ADD",seam,.113,130,40,bevel)
    height = op("MULTIPLY_ADD",grain.outputs["Fac"],.032,355,40,height)
    height = op("MULTIPLY_ADD",gap,.19,570,40,height)
    bump = node("ShaderNodeBump",950,30,"卷边法线")
    bump.inputs["Strength"].default_value = .68
    wire(height,bump.inputs["Height"])
    wire(inputs["基底法线"],bump.inputs["Normal"])
    wire(inputs["棱宽"],bump.inputs["Distance"])
    wire(bump.outputs[0],outputs["法线"])
    for key, mat in mats.items():
        t = mat.node_tree
        b = next(n for n in t.nodes if n.type=="BSDF_PRINCIPLED")
        original = b.inputs["Base Color"].links[0].from_socket
        coating = t.nodes.new("ShaderNodeGroup")
        coating.node_tree = tree
        coating.location = (-50,0)
        coating.width = 200
        t.links.new(original,coating.inputs["底色"])
        pitch, size, joint = {"main":(13.8,.43,.44), "obelisk_hull":(14.7,.33,.28),
                              "obelisk_core":(2.10,.09,.16), "ring":(80*pi/36,.28,.34)}[key]
        coating.inputs["板距"].default_value = pitch
        coating.inputs["棱宽"].default_value = size
        coating.inputs["接缝"].default_value = joint
        if key == "ring":
            flow = t.nodes.new("ShaderNodeAttribute")
            flow.attribute_name = "SS_flow"
            flow.location = (-670,-350)
            transform = t.nodes.new("ShaderNodeVectorTransform")
            transform.vector_type = "NORMAL"
            transform.convert_from = "OBJECT"
            transform.convert_to = "WORLD"
            transform.location = (-385,-350)
            t.links.new(flow.outputs["Vector"],transform.inputs["Vector"])
            t.links.new(transform.outputs["Vector"],coating.inputs["基底法线"])
        else:
            geom = t.nodes.new("ShaderNodeNewGeometry")
            geom.location = (-385,-350)
            t.links.new(geom.outputs["Normal"],coating.inputs["基底法线"])
        b.inputs["Metallic"].default_value = .68
        b.inputs["Coat Weight"].default_value = .13
        b.inputs["Coat Roughness"].default_value = .32
        for src,target in [("镀层","Base Color"),("粗糙度","Roughness"),("法线","Normal"),("法线","Coat Normal")]:
            t.links.new(coating.outputs[src],b.inputs[target])
    # The two telescoping rings have solid-colour MTL slots and no authored UVs.
    # Unroll each face in the bind pose, in the same 12 sectors as plateCoordinates()
    # in starfall_spear.fsh. The coating and the four beacons then move together.
    rings = [o for o in scene.objects if "piece_id" in o and o["model_group"].startswith("focus_")]
    tree = bpy.data.node_groups.new("天矛 · 聚焦环分瓣镀层", "ShaderNodeTree")
    for name in ("亮度", "粗糙度", "嵌条", "高度"):
        tree.interface.new_socket(name=name, in_out="OUTPUT", socket_type="NodeSocketFloat")
    ports = node("NodeGroupOutput", 1370, 0).inputs
    coords = node("ShaderNodeSeparateXYZ", -2200, 130)
    wire(attribute("SS_focus", -2430, 130).outputs["Vector"], coords.inputs[0])
    arc, cross, width = coords.outputs
    join = op("PINGPONG", arc, .5, -1980, 390)
    across = op("ABSOLUTE", cross, 0, -1980, 120)
    distance = op("DIVIDE", across, width, -1760, 120)
    # A deep channel, two small scribed lines, and a bright rolled lip.
    panel = profile(-1230, 180, "银钛滚边", op("MULTIPLY", distance, .8, -1500, 120),
                    [(0,.20),(.104,.28),(.184,1.12),(.288,.83),(.488,.89),
                     (.544,.22),(.60,.84),(.728,1.23),(.80,1.37),(.944,.38)])
    seam = profile(-1470, 590, "扇区接缝", join, [(0,.15),(.011,.25),(.021,1.15),(.04,1),(1,1)])
    end = op("MULTIPLY_ADD", join, 1.27, -1460, -220, -.406*1.27)
    edge = op("MULTIPLY_ADD", width, -.5, -1460, -470, across)
    r2 = op("MULTIPLY_ADD", end, end, -1010, -250, op("MULTIPLY", edge, edge, -1230, -460))
    r = op("SQRT", r2, 0, -780, -250)
    seat = profile(-560, -250, "沉孔与压圈", r, [(0,.10),(.019,.12),(.029,1.48),(.041,1),(1,1)])
    line = profile(-1240, -780, "内嵌导光条", across, [(0,1),(.006,1),(.013,0),(1,0)])
    mask = profile(-860, -780, "分段", join, [(0,1),(.245,1),(.266,0),(1,0)])
    tone = op("MULTIPLY", op("MULTIPLY", panel, seam, -320, 310), seat, -95, 275)
    wire(tone, ports["亮度"])
    wire(op("MULTIPLY_ADD", tone, -.135, 360, 60, .471), ports["粗糙度"])
    wire(op("MULTIPLY", line, mask, 380, -680), ports["嵌条"])
    wire(op("MULTIPLY_ADD", tone, .47, 720, -220, panel), ports["高度"])

    finishes = {}
    for obj in rings:
        mesh = obj.data
        small = obj["model_group"] == "focus_1"
        scale = scene["blocks_per_unit"] * (.5 if small else 1)
        anchor = scene["blocks_per_unit"] * (42 if small else 36)
        values = array("f")
        for poly in mesh.polygons:
            face = abs(poly.normal.x) > .64
            pts = [mesh.vertices[i].co for i in poly.vertices]
            start = atan2(-pts[0].y, pts[0].z)
            for x,y,z in pts:
                u = atan2(-y, z)
                u -= tau * round((u-start) / tau)
                v = hypot(y,z)/scale - 3.24 if face else (x-anchor)/scale
                values.extend((u * 12/tau, v, .165 if face else .181))
        layer = mesh.attributes.new(name="SS_focus", type="FLOAT_VECTOR", domain="CORNER")
        layer.data.foreach_set("vector", values)
        mesh.update()
        for index, mat in enumerate(mesh.materials):
            key = mat.name.split(" · ", 1)[1]
            if key not in ("steel", "graphite", "silver"):
                continue
            if key not in finishes:
                new = mat.copy()
                new.name = "聚焦环 · " + key
                t = new.node_tree
                b = next(n for n in t.nodes if n.type == "BSDF_PRINCIPLED")
                plate = t.nodes.new("ShaderNodeGroup")
                plate.node_tree = tree
                plate.location = (-640, 0)
                plate.width = 220
                tint = t.nodes.new("ShaderNodeVectorMath")
                tint.operation = "SCALE"
                tint.location = (-290, 25)
                tint.inputs[0].default_value = b.inputs["Base Color"].default_value[:3]
                t.links.new(plate.outputs["亮度"], tint.inputs["Scale"])
                t.links.new(tint.outputs[0], b.inputs["Base Color"])
                t.links.new(plate.outputs["粗糙度"], b.inputs["Roughness"])
                b.inputs["Metallic"].default_value = .69
                b.inputs["Emission Color"].default_value = (.024, .25, .70, 1)
                t.links.new(plate.outputs["嵌条"], b.inputs["Emission Strength"])
                bump = t.nodes.new("ShaderNodeBump")
                bump.location = (-280, -305)
                bump.inputs["Strength"].default_value = .53
                bump.inputs["Distance"].default_value = .071
                t.links.new(plate.outputs["高度"], bump.inputs["Height"])
                t.links.new(bump.outputs[0], b.inputs["Normal"])
                finishes[key] = new
            mesh.materials[index] = finishes[key]
    scene["armour_finish"] = True
    return {"materials":len(mats)+len(finishes),"meshes":len(parts)+len(rings),"creases":counts}
