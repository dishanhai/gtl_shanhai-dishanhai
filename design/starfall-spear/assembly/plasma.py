"""Eevee preview of StarfallSpearOptics and starfall_light.fsh.

One Blender frame equals one tick. The shader graphs and their simple frame
drivers are stored in the blend. Playback needs neither Python nor a camera rig.
"""
from math import cos, radians, sin, tau

import bpy
from mathutils import Vector


TAIL = "smoothstep(0,12,101-frame)"
CHARGE = "smoothstep(1,21,frame)*" + TAIL
BEAM = "smoothstep(21,24,frame)*" + TAIL
TRANSIT = "(min(max((frame-21)/10,0),1) if frame<101 else 0)"
FLASH = "smoothstep(31,32,frame)*smoothstep(0,10,41-frame)"
ARRIVAL = "smoothstep(30.76,31,frame)*" + TAIL
HALO = ".28*" + CHARGE + "+1.09*" + ARRIVAL + "+3.1*" + FLASH

# Scene-linear radiance before AgX tone mapping and the existing compositor.
BLUE = (.027, .205, .92)
ICE = (.159, .72, 1.89)
WHITE = (.95, 1.55, 1.95)


class Field:
    """A scalar shader socket. Expressions build nodes once, never per frame."""
    def __init__(self, graph, output):
        self.g = graph
        self.output = output

    def __add__(self, b): return self.g.math("ADD", self, b)
    def __sub__(self, b): return self.g.math("SUBTRACT", self, b)
    def __rsub__(self, a): return self.g.math("SUBTRACT", a, self)
    def __mul__(self, b): return self.g.math("MULTIPLY", self, b)
    def __truediv__(self, b): return self.g.math("DIVIDE", self, b)
    def __abs__(self): return self.g.math("ABSOLUTE", self)
    __radd__ = __add__
    __rmul__ = __mul__

    def sin(self): return self.g.math("SINE", self)
    def cos(self): return self.g.math("COSINE", self)

    def bell(self, width):
        q = self / width
        return self.g.math("EXPONENT", q * q * -1)

    def smooth(self, a, b):
        x = self.g.math("MINIMUM", 1, self.g.math("MAXIMUM", 0, (self - a) / (b - a)))
        return x * x * (3 - 2 * x)


class Light:
    def __init__(self, name, two_sided=False):
        self.mat = bpy.data.materials.new("天矛 · " + name)
        if not self.mat.use_nodes:
            self.mat.use_nodes = True
        self.mat.surface_render_method = "BLENDED"
        self.mat.use_transparency_overlap = False
        self.mat.use_transparent_shadow = True
        self.mat.use_backface_culling = not two_sided
        self.mat.diffuse_color = (*BLUE, 0)
        self.t = self.mat.node_tree
        self.t.nodes.clear()
        self.geometry = self.node("ShaderNodeNewGeometry")
        self.seconds = self.driver("秒", "(frame-1)/20")

    def node(self, kind, label=""):
        n = self.t.nodes.new(kind)
        n.label = label
        return n

    def math(self, op, *args):
        n = self.node("ShaderNodeMath")
        n.operation = op
        for value, port in zip(args, n.inputs):
            if isinstance(value, Field):
                self.t.links.new(value.output, port)
            else:
                port.default_value = value
        return Field(self, n.outputs[0])

    def driver(self, label, expression):
        s = self.node("ShaderNodeValue", label).outputs[0]
        s.driver_add("default_value").driver.expression = expression
        return Field(self, s)

    def intersection(self, pivot, where, scale):
        """Track the physical slide, including any edits made to it in the blend."""
        s = self.node("ShaderNodeValue", "光束交点 %d" % where).outputs[0]
        d = s.driver_add("default_value").driver
        v = d.variables.new()
        v.name = "dx"
        v.type = next(i.identifier for i in v.bl_rna.properties["type"].enum_items
                      if i.identifier == "SINGLE_PROP")
        v.targets[0].id = pivot
        v.targets[0].data_path = "location[0]"
        d.expression = f"({where-3}+dx/{scale})/62"
        return Field(self, s)

    def local(self, name, kind):
        v = self.node("ShaderNodeVectorTransform")
        v.vector_type, v.convert_from, v.convert_to = kind, "WORLD", "OBJECT"
        self.t.links.new(self.geometry.outputs[name], v.inputs[0])
        xyz = self.node("ShaderNodeSeparateXYZ")
        self.t.links.new(v.outputs[0], xyz.inputs[0])
        return tuple(Field(self, s) for s in xyz.outputs)

    def ray(self):
        # Project a fragment's viewing ray onto the finite local Z axis. The
        # signed radius is independent of camera roll, including in free view.
        x, y, z = self.local("Position", "POINT")
        u, v, w = self.local("Incoming", "VECTOR")
        side2 = self.math("MAXIMUM", u*u + v*v, 1e-12)
        radius = (x*v - y*u) / self.math("SQRT", side2)
        axial = z - (x*u + y*v)*w/side2
        return radius, axial

    def finish(self, power, blue, ice, white):
        light = None
        for tint, energy in ((BLUE, blue), (ICE, ice), (WHITE, white)):
            if energy is None:
                continue
            n = self.node("ShaderNodeVectorMath")
            n.operation = "SCALE"
            n.inputs[0].default_value = tint
            self.t.links.new(energy.output, n.inputs["Scale"])
            if light is not None:
                add = self.node("ShaderNodeVectorMath")
                add.operation = "ADD"
                self.t.links.new(light, add.inputs[0])
                self.t.links.new(n.outputs[0], add.inputs[1])
                n = add
            light = n.outputs[0]
        emission = self.node("ShaderNodeEmission")
        self.t.links.new(light, emission.inputs["Color"])
        self.t.links.new(power.output, emission.inputs["Strength"])
        transparent = self.node("ShaderNodeBsdfTransparent")
        add = self.node("ShaderNodeAddShader")
        self.t.links.new(transparent.outputs[0], add.inputs[0])
        self.t.links.new(emission.outputs[0], add.inputs[1])
        out = self.node("ShaderNodeOutputMaterial")
        self.t.links.new(add.outputs[0], out.inputs[0])
        # Place nodes by distance from the output to keep the graph inspectable.
        depth = {out: 0}
        for n in reversed(list(self.t.nodes)):
            for port in n.inputs:
                for link in port.links:
                    parent = link.from_node
                    depth[parent] = max(depth.get(parent, 0), depth.get(n, 0) + 1)
        rows = {}
        for n in self.t.nodes:
            x = depth.get(n, 0)
            n.location = (-205*x, -300*rows.get(x, 0))
            rows[x] = rows.get(x, 0) + 1
        return self.mat


def beam(lenses, offsets, scale):
    g = Light("星矛 · 行波")
    lateral, along = g.ray()
    front = g.driver("传播进度", TRANSIT)
    x = along * front
    d = lateral * 4.5 / (4.5 - 2.75*x)
    t = g.seconds * (tau / 1.5)
    braid = .12*(43*x - t).sin() + .021*(114*x - 2*t).sin()
    fibres = (d - braid).bell(.023) + (d + braid).bell(.019)
    knots = .5 + .5*(37*x - 2*t).sin()
    large, small = (g.intersection(p, pos, scale) for p, pos in zip(lenses, offsets))
    focus = (x - large).bell(1/37) + (x - small).bell(1/46)
    power = g.driver("出束", BEAM) * along.smooth(0, .012) * (1 - along.smooth(.985, 1))
    blue = (.24 + .048*knots + .16*focus)*d.bell(.32)
    ice = (.38 + .08*knots)*d.bell(.13) + .5*(front - x).bell(1/65)*d.bell(.27)
    white = .98*d.bell(.054) + .134*fibres
    return g.finish(power * 2.75, blue, ice, white)


def nozzle(exhaust, primary=False):
    name = ("主矛" if primary else "侧矛") + " · 尾流"
    g = Light(name if exhaust else "方尖碑 · 电弧")
    x, y = g.ray()
    charge = g.driver("聚能", CHARGE)
    phase = Field(g, g.node("ShaderNodeObjectInfo").outputs["Alpha"]) * 20 - 10
    if exhaust:
        t = g.seconds * (tau / 2.4) + phase
        tip = .790 if primary else .751
        billow = (37*y - 2*t + (19*y - t).sin()).sin() + .44*(73*y + 2*x - 3*t).cos()
        mid = .5 + .5*(9*x + billow + (t - y*31).sin()).sin()
        mist = (.19 + .062*mid + .042*billow)*x.bell(.67 + .06*billow)
        wake = (.085 + .25*(y - tip).bell(.13))*x.bell(.26)
        wake += .11*(abs(x) - .37 - .025*billow).bell(.093)*mid
        power = charge * y.smooth(0, .08) * (1 - y.smooth(tip, 1)) * (1 - abs(x).smooth(.75, 1))
        return g.finish(power * .63, mist, wake, None)

    t = g.seconds * (tau / 2) + phase
    neck = (y * (tau / 2)).sin()
    flicker = (14*y - t).sin() + .33*(43*y + 3*t).sin() + .17*(94*y - 5*t).sin()
    arc = (.32 + .09*flicker)*neck
    other = .305 + .083*(1.5*t + 11*y).sin() + .038*(t + 43*y).cos() + .024*(83*y - 4*t).sin()
    bolts = (x - arc).bell(.021) + (x + other*neck).bell(.017)
    power = charge * y.smooth(0, .15) * (1 - y.smooth(.85, 1))
    core = 1.1*x.bell(.145 - .055*neck + .012*flicker)
    arcs = (.25 + 1.18*neck)*bolts*charge.smooth(.28, .92)
    return g.finish(power * 3.3, .097*x.bell(.37), .23*x.bell(.19) + arcs, core)


def aperture(where, pivot, scale):
    gate = pivot is None
    g = Light("星门 · 涡流" if gate else "聚焦环 · %d" % where, two_sided=True)
    x, y, _ = g.local("Position", "POINT")
    r = g.math("SQRT", x*x + y*y)
    angle = g.math("ARCTAN2", y, x)
    t = g.seconds * (tau / 4)
    reach = 1 if gate else g.intersection(pivot, where, scale)
    seen = g.driver("传播进度", TRANSIT).smooth(reach - .026, reach)
    power = .66*g.driver("出束", BEAM)*seen
    rim = .693 if gate else .688
    band = .5 + .5*(angle * (8 if gate else 12) - t).cos()
    edge = (r - rim + .028).bell(.009)*(.40 + .58*band) + .54*(r - rim + .075).bell(.005)
    blue = .45*(r - rim + .04).bell(.12)
    if not gate:
        return g.finish(power * 2.1, blue, edge, None)
    power += .34*g.driver("预亮", CHARGE)
    flash = g.driver("抵达闪光", FLASH)
    winding = (angle + .55*(r*4).sin() + 3.6*r*r)*3 - t
    swirl = (winding + .54*(2*winding + t).sin()).sin()
    fold = .5 + .5*(2*winding + r*14 + t).sin()
    wave = .51 + .043*swirl + .018*fold
    fine = 5*winding + 51*r + 1.8*swirl + (7*angle + t).sin()
    disc = r.smooth(.09, .23) * (1 - r.smooth(.52, .70))
    blue += (.14 + .16*fold + .12*swirl + .044*(3*fine + t).sin()*fine.sin()) * disc
    edge += (.58*(r - wave).bell(.028) + .75*(r - wave - .014*fine.sin()).bell(.006))*(.11 + .20*fold)
    edge += (.7 + .3*band)*(r - (.11 + .78*(1 - flash))).bell(.021)*flash
    sparks = g.math("POWER", .5 + .5*(43*angle - 3*t + (29*angle).sin()).cos(), 12)
    white = .71*sparks*(r - .58 - .034*(19*angle + t).sin()).bell(.009)
    white += g.driver("汇聚点", ARRIVAL)*r.bell(.059)*3.8
    white += flash*(r.bell(.19)*2.4 + .9*y.bell(.014)*x.bell(.44))
    return g.finish(power * 1.37, blue, edge, white)


def install(collection, rig, report, scale, point, element, visible_from, lenses):
    """Add the optical paths independently of the four construction increments."""
    def effect(name, mat, verts, faces, axis, start, radius, length):
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(verts, [], faces)
        mesh.materials.append(mat)
        mesh.update()
        obj = element(collection, name, mesh, rig)
        obj.location = point(axis * start)
        obj.rotation_mode = "QUATERNION"
        obj.rotation_quaternion = point(axis).to_track_quat("Z", "Y")
        obj.scale = (radius*scale, radius*scale, length*scale)
        obj.visible_shadow = False
        visible_from(obj, 4, rig)
        return obj

    # A closed cylinder covers all viewing directions. For the wake, draw its
    # far surface so the opaque shaft masks the central part, even in side view.
    steps = 48
    vertices = [(cos(tau*i/steps), sin(tau*i/steps), z) for z in (0, 1) for i in range(steps)]
    sides = [(i, (i+1)%steps, (i+1)%steps+steps, i+steps) for i in range(steps)]
    sides.extend([tuple(reversed(range(steps))), tuple(range(steps, steps*2))])
    back = [face[::-1] for face in sides]
    axis = Vector((1, 0, 0))
    gate = report["focus_and_gate"][-1]
    path = effect("光束 · 沿 +X", beam(lenses, report["focus_and_gate"], scale),
                  vertices, sides, axis, 3, 4.5, gate-3)
    path.driver_add("scale", 2).driver.expression = f"{(gate-3)*scale}*" + TRANSIT
    jet, primary, secondary = nozzle(False), nozzle(True, True), nozzle(True)
    for i, (yaw, roll) in enumerate(report["axes"]):
        y, r = radians(yaw), radians(roll)
        direction = Vector((-cos(y)*cos(r), -sin(r), -sin(y)*cos(r)))
        a, b, width = (14.6, 18.2, 2.4) if i == 0 else (12, 14.1, 1.7)
        arc = effect("喷流 · %02d" % i, jet, vertices, sides, direction, a, width, b-a)
        a, b, width = (15, 42.8, 2.25) if i == 0 else (12, 28.3, 1.35)
        tail = effect("尾流 · %02d" % i, primary if i == 0 else secondary, vertices, back, direction, a, width, b-a)
        arc.color[3] = tail.color[3] = .5 + direction.dot(Vector((0, 4.1, 8.7))) / 20
    square = [(-1,-1,0), (1,-1,0), (1,1,0), (-1,1,0)]
    for i, (where, radius) in enumerate(zip(report["focus_and_gate"], (4.4, 2.2, 6.5))):
        name = "星门 · 闪光" if where == gate else "聚焦 · %02d" % i
        pivot = None if where == gate else lenses[i]
        lens = effect(name, aperture(where, pivot, scale), square, [(0,1,2,3)], axis, where, radius, 1)
        if pivot is not None:
            lens.parent = pivot
