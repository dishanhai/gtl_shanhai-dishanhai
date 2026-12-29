"""Build an original, self-contained two-scene Eevee study in Blender 5.3.

blender -b --factory-startup --python-exit-code 3 -P impact_scene.py -- new.blend
All shader graphs, curves, meshes and frame drivers are stored in the result.
"""
from math import sin, cos, pi, tau, sqrt, radians
from pathlib import Path
from random import Random
import sys

import bpy
import bmesh
from mathutils import Vector, Quaternion


ORIGIN = -5.3
TARGET = 4.65
BLUE = (.018, .205, 1.22)
ICE = (.158, .75, 1.70)
WHITE = (.95, 1.55, 2.05)
INDIGO = (.049, .020, .228)
TIME = "(min(max(frame-1,0),100)/20)"
TAIL = "smoothstep(0,20,101-frame)"


def animate(owner, key, expression, index=None):
    fc = owner.driver_add(key) if index is None else owner.driver_add(key, index)
    fc.driver.expression = expression
    if not fc.driver.is_simple_expression:
        raise ValueError(expression)


def scale(obj, expr):
    for i in range(3):
        animate(obj, "scale", expr, i)


class Timeline:
    """Frame 1 is the start of the remote event. The reset is reversible."""

    def __init__(self, system):
        self.system = system
        self.prefix = "星系" if system else "行星"
        self.radius = 2.99 if system else 3.48
        self.hit_x = TARGET - self.radius
        self.fire = 1 if system else 21
        self.hit = 11 if system else 21
        self.gate = ("smoothstep(0,5,frame)" if system else "smoothstep(1,21,frame)") + "*" + TAIL
        self.transit = ("min(max(frame/11,0),1)" if system else "smoothstep(20,21,frame)")
        self.beam = f"smoothstep({self.fire-1},{self.fire+1},frame)*{TAIL}"
        self.arrival = f"smoothstep({self.hit-1},{self.hit},frame)*{TAIL}"
        self.flash = f"{self.arrival}*smoothstep(0,12,{self.hit+12}-frame)"
        self.age = f"(min(max(frame-{self.hit},0),{101-self.hit})/20)"
        # Smooth, periodic evolution in the idle target materials. Pulse motion
        # is independently clamped and the restored surface holds after frame 101.
        self.clock = f"(1.65*(1-cos({tau/5}*{TIME})))"
        self.growth = f"(.002+.998*{self.gate})"


class S:
    """One scalar field in an editable Blender node tree."""

    def __init__(self, graph, socket):
        self.g = graph
        self.out = socket

    def __add__(self, b): return self.g.op("ADD", self, b)
    def __sub__(self, b): return self.g.op("SUBTRACT", self, b)
    def __mul__(self, b): return self.g.op("MULTIPLY", self, b)
    def __truediv__(self, b): return self.g.op("DIVIDE", self, b)
    def __rsub__(self, a): return self.g.op("SUBTRACT", a, self)
    def __abs__(self): return self.g.op("ABSOLUTE", self)
    def sin(self): return self.g.op("SINE", self)
    def cos(self): return self.g.op("COSINE", self)
    def exp(self): return self.g.op("EXPONENT", self)
    def sqrt(self): return self.g.op("SQRT", self)
    def power(self, n): return self.g.op("POWER", self, n)
    __radd__ = __add__
    __rmul__ = __mul__

    def gaussian(self, width):
        q = self / width
        return (q*q*-1).exp()

    def smooth(self, a, b):
        q = self.g.op("MINIMUM", 1, self.g.op("MAXIMUM", 0, (self-a)/(b-a)))
        return q*q*(3-2*q)


class Graph:
    def __init__(self, name, world=False):
        self.data = bpy.data.worlds.new(name) if world else bpy.data.materials.new(name)
        if not self.data.use_nodes:
            self.data.use_nodes = True
        self.t = self.data.node_tree
        self.t.nodes.clear()
        self.world = world
        self.cache = {}

    def node(self, code, label=""):
        n = self.t.nodes.new("ShaderNode" + code)
        n.label = label
        return n

    def wire(self, val, port):
        if isinstance(val, S):
            val = val.out
        if isinstance(val, bpy.types.NodeSocket):
            self.t.links.new(val, port)
        else:
            port.default_value = val

    def op(self, key, *args):
        n = self.node("Math")
        n.operation = key
        for v, p in zip(args, n.inputs):
            self.wire(v, p)
        return S(self, n.outputs[0])

    def driver(self, label, expression):
        if expression not in self.cache:
            s = self.node("Value", label).outputs[0]
            animate(s, "default_value", expression)
            self.cache[expression] = S(self, s)
        return self.cache[expression]

    def coords(self, source="Object"):
        if "Texture" not in self.cache:
            self.cache["Texture"] = self.node("TexCoord")
        return self.cache["Texture"].outputs[source]

    def split(self, socket):
        xyz = self.node("SeparateXYZ")
        self.wire(socket, xyz.inputs[0])
        return tuple(S(self, p) for p in xyz.outputs)

    def vector(self, x, y, z):
        n = self.node("CombineXYZ")
        for val, port in zip((x,y,z), n.inputs):
            self.wire(val, port)
        return n.outputs[0]

    def math3(self, key, a, b):
        n = self.node("VectorMath")
        n.operation = key
        self.wire(a, n.inputs[0])
        self.wire(b, n.inputs["Scale"] if key == "SCALE" else n.inputs[1])
        return n.outputs[0]

    def color(self, *layers):
        result = None
        for tint, amount in layers:
            term = self.math3("SCALE", tint, amount)
            result = term if result is None else self.math3("ADD", result, term)
        return result

    def noise(self, v, freq, detail=5, rough=.62, distortion=0, w=None, label=""):
        n = self.node("TexNoise", label)
        if w is not None:
            n.noise_dimensions = "4D"
            self.wire(w, n.inputs["W"])
        self.wire(v, n.inputs["Vector"])
        n.inputs["Scale"].default_value = freq
        n.inputs["Detail"].default_value = detail
        n.inputs["Roughness"].default_value = rough
        n.inputs["Distortion"].default_value = distortion
        return S(self, n.outputs["Fac"])

    def ramp(self, f, stops, label=""):
        n = self.node("ValToRGB", label)
        r = n.color_ramp
        r.elements[0].position = stops[0][0]
        r.elements[1].position = stops[-1][0]
        for i, (u, rgb) in enumerate(stops):
            e = r.elements[0] if i == 0 else r.elements[-1] if i == len(stops)-1 else r.elements.new(u)
            e.color = (*rgb, 1)
        self.wire(f, n.inputs[0])
        return n.outputs[0]

    def facing(self):
        return S(self, self.node("LayerWeight").outputs["Facing"])

    def finish(self, shader):
        out = self.node("OutputWorld" if self.world else "OutputMaterial")
        self.wire(shader, out.inputs["Surface"])
        # All input nodes precede their consumers except a few hand-linked BSDF
        # sockets. Walk backwards from the output for an editable left-right graph.
        links = {}
        for link in self.t.links:
            links.setdefault(link.to_node, []).append(link.from_node)
        levels = {}
        pending = [(out, 0)]
        while pending:
            node, level = pending.pop()
            if level <= levels.get(node, -1):
                continue
            levels[node] = level
            pending.extend((p, level+1) for p in links.get(node, ()))
        rows = {}
        for n in self.t.nodes:
            k = levels.get(n, 0)
            n.location = (-290*k, -rows.get(k, 0))
            rows[k] = rows.get(k, 0) + (530 if n.type in ("TEX_NOISE","TEX_COORD","BSDF_PRINCIPLED") else 270)
        return self.data

    def transparent(self, shader, alpha=None, two_sided=False):
        self.data.surface_render_method = "BLENDED"
        self.data.use_transparency_overlap = True
        self.data.use_transparent_shadow = True
        self.data.use_backface_culling = not two_sided
        tr = self.node("BsdfTransparent")
        add = self.node("AddShader" if alpha is None else "MixShader")
        if alpha is not None:
            self.wire(alpha, add.inputs[0])
        self.wire(tr.outputs[0], add.inputs[-2])
        self.wire(shader, add.inputs[-1])
        return self.finish(add.outputs[0])

    def emit(self, color, strength=1, additive=True, two_sided=False):
        n = self.node("Background" if self.world else "Emission")
        self.wire(color, n.inputs[0])
        self.wire(strength, n.inputs[1])
        if self.world or not additive:
            return self.finish(n.outputs[0])
        return self.transparent(n.outputs[0], two_sided=two_sided)


def deep_sky(prefix):
    """Infinite directional dust lanes, two independent tiers of stellar points."""
    g = Graph(prefix + " · 星际尘埃", True)
    direction = g.coords("Normal")
    u, v, w = g.split(direction)
    layer = g.noise(direction, 5.9, 8, .62, .44, label="深空云团")
    dust = g.noise(direction, 9.7, 7, .68, .38, label="尘埃遮蔽")
    cloud = g.ramp(layer, [(.28,(.00021,.00043,.00116)),(.43,(.0014,.0024,.0073)),
                           (.51,(.0043,.0078,.024)),(.59,(.016,.026,.072)),
                           (.67,(.051,.079,.145)),(.80,(.137,.177,.246))], "蓝紫星云")
    lane = (w - u*.25 + (dust-.5)*.34 + .15).gaussian(.28)
    transmission = 1 - .84*(dust + .09*layer).smooth(.49,.69)
    layers = [(cloud, (.51+1.94*lane)*transmission)]
    for freq, size, tint, intensity in [(178,.045,(.64,.81,1.02),2.3),(71,.029,(1,.86,.75),4.1)]:
        dots = g.node("TexVoronoi", "固定星点")
        g.wire(direction, dots.inputs["Vector"])
        dots.inputs["Scale"].default_value = freq
        d = S(g, dots.outputs["Distance"])
        random = g.split(dots.outputs["Color"])[0]
        layers.append((tint, ((d.gaussian(size) + .013*d.gaussian(size*3.1)) *
                              (.08+random*random)*intensity*transmission)))
    return g.emit(g.color(*layers))


def object_at(col, name, data=None, xyz=(0,0,0), parent=None):
    obj = bpy.data.objects.new(name, data)
    col.objects.link(obj)
    obj.location = xyz
    if data is None:
        obj.empty_display_size = .16
    obj.parent = parent
    return obj


def solid(col, name, mesh, mat, xyz=(0,0,0), parent=None, role=None):
    mesh.materials.append(mat)
    obj = object_at(col, name, mesh, xyz, parent)
    if role:
        obj["impact_role"] = role
    if mat.surface_render_method == "BLENDED":
        obj.visible_shadow = False
    return obj


def sphere(col, name, mat, xyz, radius, role=None, segments=128):
    mesh = bpy.data.meshes.new(name)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=segments, v_segments=segments//2, radius=1)
    bm.to_mesh(mesh)
    bm.free()
    mesh.polygons.foreach_set("use_smooth", [True]*len(mesh.polygons))
    obj = solid(col, name, mesh, mat, xyz, role=role)
    obj.scale = (radius,)*3
    return obj


def lathe(col, name, mat, profile, xyz=(0,0,0), parent=None, role=None, steps=144):
    """Revolve an axial profile around the beam axis."""
    verts = [(x, r*cos(i*tau/steps), r*sin(i*tau/steps)) for x,r in profile for i in range(steps)]
    faces = []
    for row in range(len(profile)-1):
        for i in range(steps):
            a = row*steps+i
            b = row*steps+(i+1)%steps
            faces.append((a,b,b+steps,a+steps))
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts, [], faces)
    data.update()
    return solid(col, name, data, mat, xyz, parent, role)


def filaments(col, name, mat, strands, radius, xyz=(0,0,0), parent=None, role=None):
    data = bpy.data.curves.new(name, "CURVE")
    data.dimensions = "3D"
    data.bevel_depth = radius
    data.bevel_resolution = 0
    data.resolution_u = 1
    for strand in strands:
        spline = data.splines.new("POLY")
        spline.points.add(len(strand)-1)
        for p, (v, width) in zip(spline.points, strand):
            p.co = (*v, 1)
            p.radius = max(width, .001)
    return solid(col, name, data, mat, xyz, parent, role)


def light(col, name, kind, pos, color, energy, size):
    data = bpy.data.lights.new(name, kind)
    data.color = color
    data.use_shadow = False
    if isinstance(energy, str):
        animate(data, "energy", energy)
    else:
        data.energy = energy
    obj = object_at(col, name, data, pos)
    if kind == "SUN":
        obj.rotation_euler = (-obj.location).to_track_quat("-Z", "Y").to_euler()
        data.angle = size
    else:
        data.shadow_soft_size = size
    return obj


def wave(g, c, x, y, z):
    """Spherical fronts and radial fissures travel along the intact surface."""
    age = g.driver("命中历时", c.age)
    arrival = g.driver("照射", c.arrival)
    flash = g.driver("冲击脉冲", c.flash)
    d = ((1+x)*(1+x) + y*y + z*z).sqrt()
    theta = g.op("ARCTAN2", y, z)
    turbulence = g.noise(g.coords(), 5.5, 3.4, .56, .15, age*.063)
    displaced = d + .082*(turbulence-.5)
    wave1 = displaced - (.018 + 1.78*age.smooth(0,2.35).sqrt())
    wave2 = displaced - (.03 + 1.72*age.smooth(.28,3.35).sqrt())
    ripple = wave1.gaussian(.012) + .6*wave2.gaussian(.009)
    branches = theta*7 + 1.1*displaced + (23*displaced+theta*3).sin()*.37 + 2.4*(turbulence-.5)
    splits = 1.5*(turbulence-.5) + .62*(17*theta+3*displaced).sin() + branches
    breaks = (branches.sin().gaussian(.098) + .57*splits.sin().gaussian(.086))
    breaks *= .59+.41*(3*theta+1.5*age).cos()
    front = age.smooth(.015,.2)*arrival
    fissures = breaks*front*(1-wave1.smooth(-.03,.04))*d.gaussian(.86)
    center = .61*d.gaussian(.11) + 2.2*flash*d.gaussian(.42)
    return g.color((ICE, (ripple*.83+fissures*2.2)*arrival),
                   (BLUE, ((wave1.gaussian(.079)+wave2.gaussian(.05))*.36+d.gaussian(.31))*arrival),
                   (WHITE, center*arrival))


def planetary_surface(c):
    g = Graph("行星 · 洋盆、山脊与冰盖")
    p = g.coords()
    x,y,z = g.split(p)
    continental = g.noise(p, 2.65, 8, .59, .42, label="板块")
    ridges = g.noise(p, 17.4, 7, .66, .38, label="山系")
    fine = g.noise(p, 117, 3, .58, label="高地")
    altitude = continental + (ridges-.5)*.118 + (fine-.5)*.039
    dry = altitude.smooth(.524,.531)
    ice = (abs(z) + .31*(ridges-.5) + .11*(continental-.5)).smooth(.87,.971)
    color = g.ramp(altitude, [
        (.23,(.003,.009,.029)),(.43,(.007,.041,.107)),(.498,(.013,.090,.159)),
        (.521,(.028,.19,.21)),(.524,(.067,.29,.29)),(.530,(.34,.288,.165)),
        (.538,(.143,.171,.088)),(.55,(.077,.137,.081)),(.582,(.148,.160,.105)),
        (.606,(.238,.191,.128)),(.649,(.286,.255,.188)),(.694,(.76,.825,.851))], "海陆与雪线")
    albedo = g.color((color, (1-ice)*(.54 + 1.05*ridges)), ((.81,.89,1), ice))
    bump = g.node("Bump", "地形阴影")
    bump.inputs["Strength"].default_value = .72
    bump.inputs["Distance"].default_value = .087
    g.wire((ridges*.74+fine*.26)*dry, bump.inputs["Height"])
    rim = g.facing()
    additive = g.color((albedo,.023), (ICE, rim.power(5)*.49),
                       (wave(g,c,x,y,z), 1))
    shader = g.node("BsdfPrincipled")
    g.wire(albedo, shader.inputs["Base Color"])
    g.wire(.28 + .57*dry, shader.inputs["Roughness"])
    g.wire(bump.outputs[0], shader.inputs["Normal"])
    g.wire(additive, shader.inputs["Emission Color"])
    shader.inputs["Emission Strength"].default_value = 1
    shader.inputs["Specular IOR Level"].default_value = .17
    return g.finish(shader.outputs[0])


def clouds(c):
    g = Graph("行星 · 风切云层")
    x,y,z = g.split(g.coords())
    drift = g.driver("气流", c.clock)
    direction = .15*(z*6 + drift*.18).sin()
    coords = g.vector(x + y*direction, y - x*direction, z*1.53)
    weather = g.noise(coords, 5.35, 8, .59, 1.23, drift*.024, "气旋")
    detail = g.noise(coords, 42, 5, .72, .28)
    density = (weather + .168*(detail-.5)).smooth(.478,.656)
    shader = g.node("BsdfDiffuse")
    shader.inputs["Color"].default_value = (.85,.91,.995,1)
    return g.transparent(shader.outputs[0], .86*density)


def solar_surface(c):
    g = Graph("星系 · 蓝白光球")
    p = g.coords()
    x,y,z = g.split(p)
    time = g.driver("对流", c.clock)
    cell = g.noise(p, 5.3, 6, .57, 1.18, time*.15, "对流胞")
    grain = g.noise(p, 23.5, 5, .65, .86, time*.26, "米粒组织")
    thread = g.noise(p, 75, 4, .53, .23, time*.32, "磁通管")
    energy = cell*.52 + grain*.35 + thread*.13
    lava = g.ramp(energy, [
        (.27,(.005,.018,.111)),(.385,(.019,.085,.38)),(.44,(.037,.177,.59)),
        (.49,(.081,.457,1.22)),(.534,(.28,.814,1.86)),(.568,(.82,1.47,2.65)),
        (.63,(2.62,4.03,6.19)),(.74,(7,10,14))], "星面温度")
    rim = g.facing()
    impact = wave(g,c,x,y,z)
    color = g.color((lava, .72+1.17*rim), (ICE, 2.82*rim.power(3)),
                    (WHITE, 4.6*rim.power(8)), (impact, 3.61))
    return g.emit(color, additive=False)


def atmosphere(c, outer):
    """Evaluate the closest direction to the photosphere in the viewing ray."""
    g = Graph(c.prefix + (" · 日冕流线" if c.system else " · 高层大气"))
    pos = g.coords()
    incoming = g.node("NewGeometry").outputs["Incoming"]
    dot = g.node("VectorMath")
    dot.operation = "DOT_PRODUCT"
    g.wire(pos,dot.inputs[0])
    g.wire(incoming,dot.inputs[1])
    closest = g.math3("SUBTRACT", pos, g.math3("SCALE", incoming, dot.outputs["Value"]))
    x,y,z = g.split(closest)
    d = (x*x + y*y + z*z).sqrt()*outer - 1
    h = g.op("MAXIMUM", d, 0)
    mask = d.smooth(-.027, .006)*(1-d.smooth((outer-1)*.62, outer-1))
    if c.system:
        time = g.driver("磁场", c.clock)
        direction = g.node("VectorMath")
        direction.operation = "NORMALIZE"
        g.wire(closest, direction.inputs[0])
        normal = direction.outputs[0]
        field = g.noise(normal, 5.1, 6, .63, .71, time*.11)
        curls = g.noise(normal, 29.4, 5, .57, .77, time*.22)
        loops = (h - .025 - (field-.31)*.42).gaussian(.009)
        plasma = (h * -1 / (.035+.095*field)).exp() * (.10 + 4*field*curls)
        sky = g.color((BLUE, .35*(h*-3.86).exp() + .78*plasma),
                      (ICE, plasma*.83 + loops*(.18+curls)*field),
                      (WHITE, (h*-33).exp()*2.27))
    else:
        day = (.56 + .42*z + .19*x).smooth(-.14,.89)
        sky = g.color((BLUE, (h*-46).exp()*(.17 + .62*day)),
                      (ICE, (h*-151).exp()*(.13+1.42*day)))
    return g.emit(sky, mask)


def prominences(col, c, rng):
    g = Graph("星系 · 磁拱")
    flicker = g.noise(g.coords(), 4.4, 3, .56, .44, g.driver("翻涌", c.clock)*.48)
    mat = g.emit(g.color((ICE, flicker*.69), (WHITE, flicker.power(4)*1.39)))
    strands = []
    for _ in range(65):
        normal = Vector([rng.uniform(-1,1) for i in range(3)]).normalized()
        tangent = normal.orthogonal().normalized()
        binormal = normal.cross(tangent)
        height, span = rng.uniform(.105,.57), rng.uniform(.16,.55)
        for j in range(rng.randint(3,7)):
            strand = []
            for i in range(32):
                a = pi*i/31
                q = normal*(c.radius-.016 + sin(a)*(height+j*.016))
                q += tangent*(cos(a)*span) + binormal*(j*.018 + .018*sin(4*a+j*.26))
                strand.append((q,(.34+sin(a)*.61)*(1+.20*sin(12*a+j))))
            strands.append(strand)
    obj = filaments(col, "弧光 · 日珥", mat, strands, .006, (TARGET,0,0))
    animate(obj, "rotation_euler", ".065*"+c.clock, 2)


def body(col, c, rng):
    center = (TARGET,0,0)
    if c.system:
        surface, outer = solar_surface(c), 1.67
        prominences(col, c, rng)
    else:
        surface, outer = planetary_surface(c), 1.114
        light(col, "斜照恒星", "SUN", (6,-2,8), (1,.89,.80), 3.01, .072)
        light(col, "天穹补光", "SUN", (-4,-2,2), (.27,.51,1), .37, .27)
        wind = sphere(col, "云带", clouds(c), center, c.radius*1.012, "cloud")
        animate(wind, "rotation_euler", ".022*"+c.clock, 2)
    globe = sphere(col, c.prefix+" · 靶星", surface, center, c.radius, "body", 192)
    sphere(col, c.prefix+" · 边缘散射", atmosphere(c, outer), center, c.radius*outer, "atmosphere")
    return globe


def funnel(c, stage):
    """Counter-rotating warped surfaces with fine caustics and turbulent gaps."""
    g = Graph(c.prefix + (" · 蓝移旋臂"," · 反向旋臂"," · 外沿放电")[stage])
    x,y,z = g.split(g.coords())
    a = g.op("ARCTAN2", z, y)
    r = (y*y + z*z).sqrt()
    time = g.driver("涡流", TIME)
    strength = g.driver("虫洞", c.gate)
    noise = g.noise(g.coords(), 4.5, 6, .68, 1.16, time*.15, "湍流")
    winding = a*(3,5,9)[stage] + r*(15,-18,9)[stage] + noise*2.75 + .3*(19*a-time).sin()
    folded = winding + .82*(winding*2 - time).sin()
    arms = .5 + .5*folded.sin()
    sheet = (.45+.55*(winding*2+r*17+time).sin()) * arms
    threads = (.5+.5*(winding*4.0 + 14*r + time*2).cos()).power(6)
    curl = r - (.67,.83,1.03)[stage] - (.049,.031,.026)[stage]*folded.sin() - .059*(noise-.5)
    outer = 1 - r.smooth(.92 if stage == 0 else 1.02,1.27)
    belt = (r-(.57,.805,1.02)[stage]).gaussian((.34,.215,.126)[stage])
    lines = curl.gaussian(.008) + .43*(curl-.052).gaussian(.004)
    wisps = (threads*.52 + .082 + sheet*.46)*belt*noise
    edge = r.smooth(.008,.15)*outer
    blue = 1.42*wisps + .091*belt + .09*curl.gaussian(.15)
    ice = lines*(.13 + 1.2*sheet) + wisps*arms*1.07
    white = curl.gaussian(.021)*(.034+sheet)*.475 + r.gaussian(.087)*3
    power = strength * edge * (1.25,1.35,.68)[stage]
    return g.emit(g.color((BLUE, blue),(ICE,ice),(WHITE,white)), power, two_sided=True)


def plasma_threads(c, label, driver, bright, icy=1.0):
    g = Graph(c.prefix+" · "+label)
    t = g.driver("噪声相位", TIME)
    n = g.noise(g.coords(), 8, 2, .54, .22, t*2.83, "等离子体")
    light = g.color((ICE, icy*(.29+n*.75)), (WHITE, n.power(4)*2.4))
    return g.emit(light, g.driver("强度", driver)*bright, two_sided=True)


def wormhole(col, c, rng):
    root = object_at(col, c.prefix+" · 虫洞口", xyz=(ORIGIN,0,0))
    root["impact_role"] = "gate"
    scale(root, f"1.77*{c.growth}")
    # Scoop a three-dimensional throat. Its rims are separate objects with
    # opposite angular velocities, not repeated camera-facing sprites.
    for j, speed in enumerate((.81,-1.12,.42)):
        profile = []
        for i in range(65):
            r = .002 + 1.29*i/64
            x = .67*(1-r)**2 + .027*sin(9*r+j) + (j-1)*.104
            profile.append((x,r))
        layer = lathe(col, c.prefix+" · 虫洞 %d" % (j+1), funnel(c,j), profile,
                      parent=root, role="vortex_%d" % j)
        animate(layer, "rotation_euler", f"{speed}*{TIME}", 0)
    # Dark, optically thick mouth between the two luminous helices.
    g = Graph(c.prefix+" · 视界")
    _, y, z = g.split(g.coords())
    r = (y*y + z*z).sqrt()
    shadow = g.node("Emission")
    shadow.inputs["Color"].default_value = (.0008,.001,.009,1)
    opacity = (1-r.smooth(.49,.74))*g.driver("视界", c.gate)*.93
    mat = g.transparent(shadow.outputs[0], opacity, two_sided=True)
    lathe(col, c.prefix+" · 暗喉", mat, [(.74,.002),(.39,.32),(.19,.78)], parent=root)
    for j, speed in enumerate((1.28,-.99)):
        strands = []
        for k in range(18):
            phase = rng.uniform(0,tau)
            span = rng.uniform(.35,1.37)
            radius = rng.uniform(.56,1.10)
            axial = rng.uniform(-.14,.09)
            h = rng.uniform(.04,.21)
            strand = []
            for i in range(58):
                u = i/57
                neck = sin(pi*u)
                a = phase + span*u
                jitter = (.017*sin(51*u+phase) + .007*sin(116*u) + rng.uniform(-.011,.011))
                r = radius + neck*(jitter+.042*sin(10*u+phase)) - u*.124
                x = axial - neck*h + jitter + .47*(1-r)**2
                strand.append(((x, r*cos(a), r*sin(a)), neck**.6*(.82+.18*sin(i+phase))))
            strands.append(strand)
        mat = plasma_threads(c,"弧丝 %d" % j,c.gate,1.47 if j == 0 else .93)
        arc = filaments(col, c.prefix+" · 跃弧 %d" % j, mat, strands, .0036, parent=root, role="arc_%d" % j)
        animate(arc, "rotation_euler", f"{speed}*{TIME}", 0)
    motes = []
    for _ in range(380):
        a, span = rng.uniform(0,tau), rng.uniform(.001,.026)
        r, x = rng.uniform(.6,1.36), rng.uniform(-.28,.175)
        size = rng.uniform(.23,1.26)
        motes.append([((x, r*cos(a+span*t),r*sin(a+span*t)), size*w)
                      for t,w in [(0,.04),(.57,1),(1,.16)]])
    dust = filaments(col,c.prefix+" · 冰晶",plasma_threads(c,"冰晶",c.gate,2.96),
                     motes, .0053, parent=root)
    animate(dust, "rotation_euler", ".96*"+TIME, 0)


def stroke(c):
    g = Graph(c.prefix+" · 行进光束")
    time = g.driver("光流", TIME)
    live = g.driver("出束", c.beam)
    pos, y, z = g.split(g.coords())
    eye = g.node("VectorTransform")
    eye.convert_from, eye.convert_to, eye.vector_type = "WORLD","OBJECT","VECTOR"
    g.wire(g.node("NewGeometry").outputs["Incoming"], eye.inputs[0])
    u,v,w = g.split(eye.outputs[0])
    side = g.op("MAXIMUM", v*v+w*w, .000001)
    d = (y*w-z*v)/side.sqrt()
    q = pos - u*(y*v+z*w)/side
    front = g.driver("传播", c.transit)
    x = q*front
    d = d/(1-.49*x)
    spin = 27*x-time*8.7
    kink = .189*spin.sin()+.025*(spin*2.3).cos()
    pulse = (.5+.5*(42*x-17*time).sin())
    threads = .68*(d-kink).gaussian(.015) + .52*(d+kink).gaussian(.021)
    arc = .35*(d - .37*spin.sin() - .10*(273*x-time*17).sin()).gaussian(.006)
    tip = (1-q).gaussian(.073)
    core = d.gaussian(.057)*2.39
    blue = (.18+.12*pulse)*d.gaussian(.42) + .16*threads
    ice = (.75+.46*pulse)*d.gaussian(.165) + 1.4*threads + arc + tip*d.gaussian(.59)
    fade = q.smooth(-.04,.019)*(1-q.smooth(.99,1.013))
    if not c.system:
        fade *= 1 - q.smooth(.90,.959)*g.driver("暗核捕获", "smoothstep(20,29,frame)*"+TAIL)
    return g.emit(g.color((BLUE,blue),(ICE,ice),(WHITE,core)), live*fade*2.09)


def burst(c, start=False):
    g = Graph(c.prefix + (" · 喉口闪光" if start else " · 冲击衍射"))
    direction = g.node("NewGeometry").outputs["Incoming"]
    p = g.coords()
    dot = g.node("VectorMath")
    dot.operation = "DOT_PRODUCT"
    g.wire(p,dot.inputs[0])
    g.wire(direction,dot.inputs[1])
    offset = g.math3("SUBTRACT",p,g.math3("SCALE",direction,dot.outputs["Value"]))
    x,y,z = g.split(offset)
    r = (x*x+y*y+z*z).sqrt()
    t = g.driver("闪光",TIME)
    a = g.op("ARCTAN2", z, x-y*.38)
    power = g.driver("相位",c.beam if start else c.arrival)
    flash = g.driver("抵达", c.flash)
    streak = z.gaussian(.006)*r.gaussian(.40)
    rays = (.5+.5*(31*a + 2*(17*a+t).sin()).cos()).power(9)
    rays *= r.gaussian(.37)*(.43+.57*(38*a+1.5*t).sin().power(2))
    ice = (.54*r.gaussian(.119) + .78*rays + .51*streak)
    white = 4.2*r.gaussian(.049)+.36*streak
    if not c.system and not start:
        shadow = g.driver("暗核形成", "smoothstep(20,29,frame)*"+TAIL)
        power *= 1 - shadow*(1-r.smooth(.215,.293))
    color = g.color((BLUE,.41*r.gaussian(.36)),(ICE,ice),(WHITE,white))
    return g.emit(color, power*(.923 if start else .67+4.03*flash))


def ejecta(col, c, rng, contact, layer):
    """Taper each ray in two dimensions. Integrate the form in UV space so
    subpixel tips converge to zero without dotted, hard-edged line endings.
    """
    verts, faces, uv = [], [], []
    for _ in range(87):
        a = rng.uniform(0,tau)
        length = (.65+rng.random()**1.64*2.39) * (1.39 if c.system else 1)
        width = rng.uniform(.010,.046)
        axis = Vector((rng.uniform(-.68,.12),cos(a),sin(a))).normalized()
        side = Vector((0,-sin(a),cos(a)))
        spread = axis.cross(side).normalized()
        # Orthogonal pairs retain a luminous profile as the camera moves.
        gain = rng.uniform(.24,.84)
        for tangent in (side,spread):
            k = len(verts)
            for u,v in ((0,-1),(1,-1),(1,1),(0,1)):
                verts.append(axis*length*u + tangent*(width*v))
                uv.extend((u,v/gain))
            faces.append((k,k+1,k+2,k+3))
    mesh = bpy.data.meshes.new(c.prefix + " · 射线 %d" % layer)
    mesh.from_pydata(verts, [], faces)
    mesh.uv_layers.new(name="UVMap").data.foreach_set("uv",uv)
    mesh.update()
    g = Graph(mesh.name)
    u,v,_ = g.split(g.coords("UV"))
    phase = g.driver("历时",c.age)
    power = g.driver("光压",f"{c.arrival}*(.83+2.41*{c.flash})")
    tip = 1-u.smooth(.19,1)
    band = v.gaussian(.49) + .19*v.gaussian(.96)
    tail = .22+.78*(u*5.41-phase*3.76).sin().power(2)
    color = g.color((ICE,band*tail),(WHITE,.68*v.gaussian(.27)))
    mat = g.emit(color, power*tip*u.smooth(.012,.29),two_sided=True)
    obj = solid(col,mesh.name,mesh,mat,contact,role="rays_%d" % layer)
    animate(obj,"rotation_euler",f"{.132 if layer == 0 else -.174}*{c.age}",0)
    scale(obj, f"(.46+.62*smoothstep(0,.77,{c.age})+.14*sin(5*{c.age}+{layer*3}))*{TAIL}")


def event(col, c, rng):
    beam = lathe(col, c.prefix+" · 贯穿光流", stroke(c), [(-.04,.0001),(-.04,1.03),(1.04,1.03),(1.04,.0001)],
                 (ORIGIN,0,0),role="beam")
    beam.scale.y = beam.scale.z = .94
    animate(beam, "scale", str(c.hit_x-ORIGIN)+"*"+c.transit, 0)
    mouth = (ORIGIN,0,0)
    contact = (c.hit_x-.04,0,0)
    sphere(col, c.prefix+" · 喉口", burst(c, True), mouth, 1.78, "mouth", 72)
    sphere(col, c.prefix+" · 闪光", burst(c), contact, 2.57 if c.system else 1.91, "flare", 96)
    light_obj = light(col, c.prefix+" · 命中光", "POINT", (c.hit_x-.84,0,.08), (.22,.57,1),
                      f"535*{c.arrival}+1820*{c.flash}", .62)
    light_obj["impact_role"] = "point"
    if not c.system:
        g = Graph("行星 · 暗核")
        rim = g.facing()
        mat = g.emit(g.color((INDIGO,.007),(ICE,rim.power(4)*3.58)), additive=False)
        core = sphere(col,"行星 · 暗核",mat, (c.hit_x-.154,0,0),1.0,"core",96)
        scale(core, f".52*smoothstep(20,29,frame)*{TAIL}")
        core.visible_shadow = False
    for j in range(2):
        ejecta(col,c,rng,contact,j)


def composite(scene):
    tree = bpy.data.node_groups.new(scene.name+" · 线性泛光","CompositorNodeTree")
    tree.interface.new_socket(name="Image",in_out="OUTPUT",socket_type="NodeSocketColor")
    source = tree.nodes.new("CompositorNodeRLayers")
    source.scene = scene
    source.location = (-350,0)
    img = source.outputs["Image"]
    for i,(kind, width, power, threshold) in enumerate([("Bloom",.69,.51,1.36),("Fog Glow",.26,.34,1.74)]):
        glare = tree.nodes.new("CompositorNodeGlare")
        glare.location = (i*280,0)
        glare.inputs["Type"].default_value = kind
        glare.inputs["Quality"].default_value = "High"
        glare.inputs["Strength"].default_value = power
        glare.inputs["Size"].default_value = width
        glare.inputs["Threshold"].default_value = threshold
        glare.inputs["Tint"].default_value = (.57,.8,1,1)
        tree.links.new(img,glare.inputs["Image"])
        img = glare.outputs["Image"]
    output = tree.nodes.new("NodeGroupOutput")
    output.location = (550,0)
    tree.links.new(img,output.inputs[0])
    scene.compositing_node_group = tree
    scene.render.use_compositing = True


def build(scene, c):
    scene.name = c.prefix + (" · 恒星命中" if c.system else " · 穿透大气")
    scene["impact_mode"] = "system" if c.system else "planet"
    scene["fps_origin"] = 1
    scene["onset"] = c.fire
    scene["contact"] = c.hit
    scene["fade"] = 81
    scene["reset"] = 101
    scene.render.engine = "BLENDER_EEVEE"
    scene.render.resolution_x = 1920
    scene.render.resolution_y = 1080
    scene.render.resolution_percentage = 100
    scene.render.fps = 20
    scene.frame_start, scene.frame_end = 0, 121
    scene.render.film_transparent = False
    scene.render.image_settings.file_format = "PNG"
    scene.render.filepath = "//renders/" + scene["impact_mode"] + "/"
    scene.eevee.taa_render_samples = 24
    scene.world = deep_sky(c.prefix)
    def group(label):
        col = bpy.data.collections.new(c.prefix+" · "+label)
        scene.collection.children.link(col)
        return col
    rng = Random(2660548454)
    body(group("01  星体与大气"),c,rng)
    wormhole(group("02  虫洞与电弧"),c,rng)
    event(group("03  出束与命中"),c,rng)
    cam = bpy.data.cameras.new(c.prefix+" · 远端")
    obj = object_at(scene.collection,cam.name,cam,(-17.8,-23,7.6))
    obj.rotation_mode = "QUATERNION"
    aim = Vector((.40,0,0))
    obj.rotation_quaternion = (aim-obj.location).to_track_quat("-Z","Y") @ Quaternion((0,0,1),.064)
    cam.lens = 63
    scene.camera = obj
    composite(scene)
    marks = [(0,"静止"),(1,"出束" if c.system else "虫洞展开"),
             (c.hit,"恒星爆闪" if c.system else "出束 · 暗核与击破"),(81,"衰退"),(101,"复位")]
    for f,label in marks:
        scene.timeline_markers.new(label, frame=f)
    scene.frame_set(37)


def main(output):
    if not bpy.app.background or bpy.data.filepath or output.exists() or output.suffix != ".blend":
        raise ValueError("Use Blender -b --factory-startup with a new .blend path")
    bpy.ops.wm.read_factory_settings(use_empty=True)
    a = bpy.context.scene
    b = bpy.data.scenes.new("Planet")
    for scene, mode in ((a,True),(b,False)):
        bpy.context.window.scene = scene
        build(scene, Timeline(mode))
        bpy.context.view_layer.update()
    bpy.context.window.scene = a
    for screen in bpy.data.screens:
        for area in screen.areas:
            if area.type == "VIEW_3D":
                space = area.spaces.active
                space.overlay.show_overlays = False
                space.region_3d.view_perspective = "CAMERA"
                space.region_3d.view_camera_zoom = 7
                space.use_local_camera = False
                if screen.name == "Layout":
                    space.shading.type = "RENDERED"
                    space.shading.use_compositor = "CAMERA"
    bpy.context.view_layer.update()
    bpy.ops.wm.save_as_mainfile(filepath=str(output), compress=True, relative_remap=False)
    print("IMPACT",output,[(s.name,len(s.objects)) for s in bpy.data.scenes])


if __name__ == "__main__":
    destination, = sys.argv[sys.argv.index("--")+1:]
    main(Path(destination).resolve())
