"""Orbital Chaos Computation layout in the construction archive coordinate system."""

from collections import Counter, deque
from itertools import product
from math import atan2, cos, degrees, hypot, pi, radians, sin, sqrt

from geometry import AXES, Structure, axis_point, definition


PLANAR_STEPS = ((1, 0), (-1, 0), (0, 1), (0, -1))
CONTROLLER = (0, 38, 0)
DATA_STATION = (-12, 32, -3)
SAMPLE_STATION = (11, 32, -3)
CONTROL_STAIRS = tuple(zip(range(-8, -2), range(32, 38)))


def point(radius, angle, height=0, tangent=0):
    return (round(radius*cos(angle)-tangent*sin(angle)), round(height),
            round(radius*sin(angle)+tangent*cos(angle)))


def sphere(radius, angle, latitude):
    return point(radius*cos(latitude), angle, radius*sin(latitude))


class OrbitalStructure(Structure):
    def __init__(self):
        self.name = "orbital"
        self.assembly = definition("assembly")
        self.preset = definition("orbital")
        self.radius = self.preset["radius"]
        self.palette = {key: ["gt_shanhai:chaos_" + key, value[1]]
                        for key, value in definition("orbital-devices").items()}
        self.palette["ladder"] = ["gt_shanhai:chaos_service_ladder[facing=south,waterlogged=false]", "#596C82"]
        self.palette["control_stair"] = [
            "gt_shanhai:chaos_industrial_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]",
            "#596C82",
        ]
        self.cells, self.air, self.parts = {}, {}, {}
        self.walk, self.ladder, self.ladder_mount = set(), set(), set()
        self.resolved = Counter()
        self.anchors = {}
        self.duplicates = 0
        self.clipped_details = 0

    def put(self, pos, material, priority="beam", required=False):
        if pos in self.cells:
            self.duplicates += 1
        super().put(pos, material, priority, required)

    def marker(self, key, pos, material):
        self.put(pos, material, "terminal", required=True)
        self.anchors[key] = (pos, material, self.source_module)

    def generate(self):
        core = self.preset["core_radius"]
        for x, y, z in product(range(-22, 23), repeat=3):
            if x*x + y*y + z*z <= core*core:
                self.air[x,y,z] = "origin_core_void"
        self.core()
        self.rings()
        for sector in range(8):
            angle = sector*pi/4
            self.node(sector, angle)
            for layer, latitude in enumerate(self.preset["shell_latitudes"]):
                self.shell(sector, layer, angle, radians(latitude))
            for ring in (1, 2):
                for side in (-1, 1):
                    self.cluster(sector, ring, side, angle+radians(13))
            if sector % 2 == 0:
                self.capture(sector, angle)
        self.trusses()
        self.maintenance()
        self.facilities()
        self.clip_detached_details()
        return self

    def core(self):
        self.part("microcosm_confinement", 1)
        for x, y, z in product(range(-28, 29), repeat=3):
            distance = x*x + y*y + z*z
            if not 25**2 <= distance <= 28**2:
                continue
            near, middle, _ = sorted(map(abs, (x,y,z)))
            if near <= 2 or middle <= 7 or abs(y) in (11, 12):
                self.put((x,y,z), "ceramic" if near == 2 else "confinement", "core")
        for axis, side in AXES:
            self.part(f"extraction_{axis}_{side:+}", 1)
            for d in range(24, 32):
                for u, v in product(range(-4, 5), repeat=2):
                    if d in (24, 27, 30) or max(abs(u), abs(v)) in (2, 4):
                        self.put(axis_point(axis, side, d, u, v), "stabilizer" if d == 24 else "beam", "core")
            self.marker("extractor_" + str(axis) + ("p" if side > 0 else "n"),
                        axis_point(axis, side, 30, 0, 0), "extractor")

    def rings(self):
        for ring, (radius, width, height) in enumerate(self.preset["rings"]):
            self.part(("causal_ring", "computation_ring", "expansion_ring")[ring], ring+2)
            for x, z in product(range(-radius-width, radius+width+1), repeat=2):
                offset = round(hypot(x, z)) - radius
                if abs(offset) > width:
                    continue
                course = int(radius*(atan2(z, x) % (2*pi)))
                panel = course % (12 + ring*4)
                for y in range(-height, height+1):
                    edge = abs(offset) >= width-1
                    if abs(y) == height and (edge or (ring == 1 and panel < 11) or panel < 7):
                        block = "armor" if edge else ("heat_sink" if ring == 1 else "deck")
                    elif y in (-2, 2) and (not edge or panel < 6 or abs(offset) == width-1):
                        block = ("ceramic", "alloy", "shell_frame")[ring]
                    elif edge and (panel < 4 or (y in (-1, 1) and (ring != 1 or abs(offset) == width))):
                        block = ("stabilizer", "matrix", "ring_joint")[ring]
                    elif offset in (-1, 1) and (y == 0 or panel <= 3):
                        block = ("phase_crystal", "data_bus", "vacuum_duct")[ring]
                    elif panel in (0, 1, 2) or (ring == 1 and panel in (7,8)):
                        block = ("logic", "parallel", "beam")[ring]
                    else:
                        continue
                    self.put((x,y,z), block, "module")
            self.marker(f"ring_{ring}", (radius, 0, 2), ("sync", "switch", "ring_joint")[ring])

    def node(self, sector, angle):
        self.part(f"dyson_node_{sector}", 5)
        radius = self.preset["dyson_node_radius"]
        distance = self.preset["dyson_node_distance"]
        cx, cy, cz = point(distance, angle)
        for x, y, z in product(range(-radius, radius+1), repeat=3):
            length = sqrt(x*x + y*y + z*z)
            near, middle, _ = sorted(map(abs, (x,y,z)))
            if radius-2.4 <= length < radius+0.25 and (near <= 2 or (middle >= 4 and (x*y*z >= 0))):
                self.put((cx+x, cy+y, cz+z), "node_hull" if near <= 1 else "exchange", "joint")
        for x, y, z in product(range(-3, 4), repeat=3):
            if abs(y) == 2 or (y == 0 and max(abs(x), abs(z)) <= 2):
                self.put((cx+x, y, cz+z), "converter" if y == 0 else "vacuum_duct", "core")
        self.line((cx, -radius, cz), (cx, radius, cz), "vacuum_duct", priority="core")
        self.marker(f"node_{sector}", (cx,0,cz), "converter")

    def shell(self, sector, layer, angle, latitude):
        self.part(f"dyson_shell_{layer}_{sector}", 6)
        radius = self.preset["shell_radius"]
        angle += radians(6 if layer != 1 else 0)
        width = self.preset["shell_half_width_degrees"]
        height = self.preset["shell_half_height_degrees"]
        # Continuous stringers carry separated curved exchange tiles.
        for level in range(-int(height*2), int(height*2)+1):
            elevation = latitude+radians(level/2)
            for column in range(-int(width*2), int(width*2)+1):
                azimuth = angle+radians(column/2)
                p = sphere(radius, azimuth, elevation)
                if abs(level) in (0, 6, int(height*2)) and column > -int(width*2):
                    self.line(sphere(radius, azimuth-radians(0.5), elevation), p, "shell_frame", priority="joint")
                    if abs(level) == 6:
                        back = sphere(radius-2, azimuth, elevation)
                        self.line(sphere(radius-2, azimuth-radians(0.5), elevation), back,
                                  "heat_sink", priority="armor")
                        if column%3 == 0:
                            self.line(back, p, "shell_joint", priority="armor")
                if abs(column) in (0, int(width*2)) and level > -int(height*2):
                    self.line(sphere(radius, azimuth, elevation-radians(0.5)), p, "shell_frame", priority="joint")
                if (abs(level) in (1,2,4,5,7,8,12) and abs(column)%5 not in (3,4)):
                    support_level = min((0, -6, 6, -int(height*2), int(height*2)), key=lambda row: abs(row-level))
                    support = sphere(radius, azimuth, latitude+radians(support_level/2))
                    self.line(support, p, "exchange", priority="armor")
        anchor = sphere(radius-3, angle, latitude)
        self.marker(f"shell_{layer}_{sector}", anchor, "shell_joint")
        tie = sphere(100, angle, latitude)
        self.line(sphere(radius, angle, latitude), tie, "shell_joint", 1, "beam")
        if layer == 1:
            self.line(tie, point(self.preset["dyson_node_distance"], sector*pi/4), "vacuum_duct", priority="beam")
        else:
            side = 1 if layer == 2 else -1
            joint = point(88, sector*pi/4, side*3)
            for dy in (-1,0,1):
                self.line((tie[0],tie[1]+dy,tie[2]), (joint[0],joint[1]+dy,joint[2]), "beam")
            self.line(tie, (0, side*99, 0), "beam")

    def cluster(self, sector, ring, side, angle):
        self.part(f"compute_{ring}_{side:+}_{sector}", 7)
        radius = self.preset["rings"][ring][0]
        for u, v in product(range(-4, 5), range(-5, 6)):
            for h in range(4, 21):
                envelope = 20 - abs(v)//2 - (1 if u > 2 else 0)
                rack = 15 + ((abs(v) + sector) % 4)
                if h == 5 or (h == 10 and (abs(u) <= 2 or abs(v) <= 2)) or (abs(u) == 4 and abs(v) == 5 and h <= envelope):
                    block = "alloy" if h == 5 else "deck"
                elif abs(u) == 3 and v%3 != 0 and h <= rack:
                    block = "heat_sink" if h%3 == 0 else "matrix"
                elif abs(u) <= 2 and abs(v) in (1, 2, 4) and 6 <= h <= envelope and (abs(v) != 4 or h <= 10):
                    block = ("logic", "parallel", "storage", "matrix")[(h+abs(v))%4]
                elif u == 0 and v == 0 and h <= envelope:
                    block = "data_bus"
                elif abs(v) == 5 and h in (9, 13, 17):
                    block = "heat_sink"
                elif abs(u) == 4 and h in (7, 8, 9, 12, 13, 14) and abs(v) <= 3:
                    block = "armor"
                else:
                    continue
                self.put(point(radius+u, angle, side*h, v), block, "beam")
        self.marker(f"cluster_{ring}_{side:+}_{sector}", point(radius, angle, side*7), "switch")

    def capture(self, sector, angle):
        self.part(f"matter_capture_{sector}", 8)
        for depth, width in self.preset["capture_stages"]:
            for d, y, z in product(range(depth-1, depth+2), range(-width,width+1), range(-width,width+1)):
                distance = hypot(y,z)
                if width-2.6 < distance < width+0.5 or (abs(y) == width and abs(z) <= 2):
                    self.put(point(d, angle, y, z), "capture" if d == depth else "beam", "joint")
        for height, tangent in ((3, 0), (-3, 0), (0, 3), (0, -3)):
            self.line(point(94, angle, height, tangent), point(128, angle, height*3, tangent*3),
                      "matter_duct", priority="beam")
        for y,z in product(range(-3,4), repeat=2):
            if abs(y)+abs(z) <= 4:
                self.put(point(102,angle,y,z), "decomposer", "joint")
        self.marker(f"decomposer_{sector}", point(102, angle), "decomposer")
        # Keep the outer intake open and keep the marker on its lower lip.
        for y,z in product(range(-4,5), repeat=2):
            for depth in range(116,129):
                p = point(depth, angle, y, z)
                if p not in self.cells:
                    self.air[p] = f"capture_throat_{sector}"
        self.marker(f"capture_{sector}", point(126, angle, -11), "capture")

    def trusses(self):
        self.part("radial_and_polar_trusses", 8)
        for sector in range(8):
            angle = sector*pi/4
            for y in (-3,3):
                for tangent in (-2,2):
                    self.line(point(27,angle,y,tangent), point(87,angle,y,tangent), "beam")
            self.line(point(27,angle,0), point(90,angle,0), "vacuum_duct")
            for start in range(30, 85, 6):
                self.line(point(start,angle,-3,-2), point(start+5,angle,3,2), "alloy")
                self.line(point(start,angle,3,-2), point(start+5,angle,-3,2), "alloy")
        for side in (-1,1):
            for u, v in product((-2,2), repeat=2):
                self.line((u, side*28, v), (u, side*109, v), "beam")
            if side < 0:
                self.line((0, -29, 0), (0, -112, 0), "vacuum_duct")
            else:
                bypass = ((0, 29, 0), (0, 32, 0), (0, 32, 3), (0, 43, 3), (0, 43, 0), (0, 112, 0))
                for start, end in zip(bypass, bypass[1:]):
                    self.line(start, end, "vacuum_duct")
            for height in range(30,111,5):
                self.line((-2,side*height,-2), (2,side*(height+2),2), "alloy")
                self.line((2,side*height,-2), (-2,side*(height+2),2), "alloy")

    def maintenance(self):
        self.part("control_and_maintenance", 8)
        radius = self.preset["maintenance_radius"]
        for x, z in product(range(-94,95), repeat=2):
            distance = hypot(x,z)
            if ((radius-2 <= distance <= radius+2 and (abs(x) <= 9 or abs(z) <= 9))
                    or (min(abs(x),abs(z)) <= 2 and radius-1 <= distance <= 94)):
                self.put((x, 6, z), "deck", "joint")
                for y in (7,8):
                    p = (x, y, z)
                    if p not in self.cells:
                        self.air[p] = "service_access"
        for axis, side in ((0,-1),(0,1),(2,-1),(2,1)):
            self.line(axis_point(axis,side,37,3,0), axis_point(axis,side,37,6,0), "beam")
            self.line(axis_point(axis,side,64,3,0), axis_point(axis,side,64,6,0), "beam")
        self.marker("microcosm", (26,4,0), "phase_crystal")

    def facilities(self):
        self.part("command_bridge", 8)
        footprint = {(x, z) for x, z in product(range(-14, 15), range(-10, 11))
                     if abs(x) + abs(z) <= 21}
        for x, z in sorted(footprint):
            outer = any((x+dx, z+dz) not in footprint for dx, dz in PLANAR_STEPS)
            crown = abs(x) <= 6
            self.put((x, 31, z), "alloy" if outer else "deck", "module")
            if outer:
                self.put((x, 30, z), "beam", "module")
                for y in range(32, 43 if crown else 37):
                    if x == 14 and abs(z) <= 1 and y <= 34:
                        continue
                    self.put((x, y, z), "beam" if (x-z) % 5 == 0 else
                             "armor" if y in (32, 36, 42) else "ceramic", "module")
            if crown:
                if max(abs(x), abs(z)) > 2 and (outer or abs(z) >= 8 or x in (-6, 6) or z % 4 == 0):
                    self.put((x, 43, z), "beam" if z % 4 == 0 else "armor", "module")
            elif outer or abs(x) != 10 or abs(z) > 2:
                self.put((x, 37, z), "beam" if z % 4 == 0 else "armor", "module")

        # The upper control deck straddles the polar frame. Its north stair opens onto the main aisle.
        for x, z in product(range(-4, 5), repeat=2):
            if max(abs(x), abs(z)) == 4 and not (z == -4 and abs(x) <= 1):
                for y in range(32, 37):
                    self.put((x, y, z), "beam" if y == 32 else "confinement", "module")
        for z, y in CONTROL_STAIRS:
            for x in (-1, 0, 1):
                if y > 32:
                    self.box((x, 32, z), (x, y-1, z), "beam", "joint")
                self.put((x, y, z), "control_stair", "joint")
        self.box((-2, 37, -2), (2, 37, 1), "deck", "module")
        for x in (-1, 1):
            self.put((x, 38, 0), "logic", "joint")
        self.marker("controller", CONTROLLER, "controller")
        self.line((0, 38, 1), (-3, 38, 1), "data_bus", priority="joint")
        self.marker("facility_relay", (-2, 38, 1), "switch")
        self.line((-3, 38, 1), (-3, 35, 1), "data_bus", priority="joint")
        self.line((-3, 35, 1), (-12, 35, 1), "data_bus", priority="joint")
        self.mast_access()
        self.storage_bays()
        self.facility_couplings()
        self.reserve_facility_routes()

    def mast_access(self):
        for x, z in product(range(15, 35), range(-2, 3)):
            if (x, z) == (33, -1):
                continue
            edge = abs(z) == 2
            self.put((x, 31, z), "alloy" if edge else "deck", "module")
            if edge and (x, z) != (33, -2):
                self.put((x, 32, z), "beam", "module")
                if x % 4 == 0:
                    self.put((x, 33, z), "stabilizer", "module")
        for y in range(7, 33):
            for z in (-2, -1, 0):
                pos = (33, y, z)
                if z < 0 and self.air.get(pos) == "service_access":
                    del self.air[pos]
            self.put((33, y, -2), "beam", "joint")
            self.put((33, y, -1), "ladder", "terminal", required=True)
            if 10 <= y <= 30:
                self.put((33, y, 0), "stabilizer" if y % 5 == 0 else "ceramic", "module")
            if 8 <= y <= 30:
                for x in (32, 34):
                    if self.air.get((x, y, -1)) == "service_access":
                        del self.air[x, y, -1]
                    self.put((x, y, -1), "alloy", "module")

    def storage_bays(self):
        for side, name, panel in ((-1, "data_storage_bay", "shell_frame"),
                                  (1, "sample_storage_bay", "armor")):
            self.part(name, 8)
            for z, y in product(range(-8, 9), range(32, 43)):
                door = abs(z) in (0, 1, 6, 7, 8) and y <= 34
                if not door:
                    self.put((side*7, y, z), "alloy" if y in (35, 37, 42) else panel, "joint")
        self.part("data_storage_bay", 8)
        self.box((-13, 32, -3), (-9, 34, -3), "storage", "joint")
        self.line((-12, 35, 1), (-12, 35, -2), "data_bus", priority="joint")
        self.line((-12, 35, -2), (-12, 32, -2), "data_bus", priority="joint")
        self.marker("facility_data", DATA_STATION, "storage")
        self.box((-13, 32, 3), (-11, 33, 3), "storage", "joint")

        self.part("sample_storage_bay", 8)
        self.marker("facility_samples", SAMPLE_STATION, "decomposer")
        self.box((10, 32, 3), (12, 33, 3), "storage", "joint")
        self.line((11, 33, -3), (11, 35, -3), "matter_duct", priority="joint")
        self.line((11, 35, -3), (8, 35, -3), "matter_duct", priority="joint")
        self.line((8, 35, -3), (8, 35, 3), "matter_duct", priority="joint")
        self.line((8, 35, 3), (8, 32, 3), "matter_duct", priority="joint")

    def facility_couplings(self):
        self.part("command_bridge", 8)
        # Four ribs carry the raised crown through the warehouse shoulders into the confinement shell.
        for sx, sz in product((-1, 1), repeat=2):
            rib = ((4, 43, 8), (6, 43, 10), (8, 37, 11), (11, 37, 11),
                   (14, 31, 9), (15, 29, 8), (16, 27, 7), (17, 24, 6), (17, 20, 6), (17, 20, 2))
            points = [(sx*x, y, sz*z) for x, y, z in rib]
            for start, end in zip(points, points[1:]):
                self.line(start, end, "beam", priority="joint")
            for x, y, z in (points[1], points[3], points[5], points[-2]):
                self.put((x, y+1, z), "stabilizer", "joint")
            self.line((sx*6, 42, sz*10), (sx*4, 42, sz*8), "alloy", priority="joint")
            self.line((sx*8, 36, sz*10), (sx*11, 36, sz*9), "alloy", priority="joint")

        # The two visible trunks flank the service bridge. The endpoints join existing ring/intake ducts.
        data = ((0, 38, 1), (5, 38, 1), (5, 38, -3), (14, 38, -3), (20, 31, -3), (32, 31, -3),
                (37, 23, -3), (41, 13, -3), (45, 10, -3), (56, 10, -3), (56, 4, -3),
                (56, 4, -1), (61, 4, -1))
        matter = ((8, 35, 3), (15, 35, 3), (20, 31, 3), (32, 31, 3), (39, 18, 3),
                  (47, 12, 3), (96, 12, 3), (102, 9, 3), (102, 7, 0), (102, 5, 0))
        for path, material, part in ((data, "data_bus", "command_bridge"),
                                     (matter, "matter_duct", "sample_storage_bay")):
            self.part(part, 8)
            for start, end in zip(path, path[1:]):
                self.line(start, end, material, priority="core")
        self.part("command_bridge", 8)
        for z, highest, span in ((-3, 9, (48, 54)), (3, 11, range(49, 95, 7))):
            for x in span:
                self.line((x, 6, z), (x, highest, z), "beam", priority="module")
                self.put((x, 6, z), "stabilizer", "joint")

    def reserve_facility_routes(self):
        for x, z in product(range(-13, 35), range(-9, 10)):
            module = ("data_storage_bay" if x < -7 else "sample_storage_bay" if 7 < x < 14
                      else "command_bridge")
            self.reserve_standing_cell((x, 32, z), module)
        for pos in [(0, y+1, z) for z, y in CONTROL_STAIRS] + [(0, 38, -2), (0, 38, -1)]:
            self.reserve_standing_cell(pos, "command_bridge")

    def reserve_standing_cell(self, pos, module):
        x, y, z = pos
        head = (x, y+1, z)
        if (x, y-1, z) in self.cells and pos not in self.cells and head not in self.cells:
            self.air.setdefault(pos, module + "_access")
            self.air.setdefault(head, module + "_access")

    @staticmethod
    def visit(remaining, root):
        remaining.remove(root)
        queue = deque([root])
        component = {root}
        while queue:
            x,y,z = queue.popleft()
            for pos in ((x+1,y,z),(x-1,y,z),(x,y+1,z),(x,y-1,z),(x,y,z+1),(x,y,z-1)):
                if pos in remaining:
                    remaining.remove(pos)
                    queue.append(pos)
                    component.add(pos)
        return component

    def clip_detached_details(self):
        remaining = set(self.cells)
        self.visit(remaining, self.anchors["controller"][0])
        while remaining:
            component = self.visit(remaining, min(remaining))
            if len(component) > 24 or any(self.cells[p][3] for p in component):
                raise ValueError(f"Disconnected structure: {len(component)} cells near {min(component)}")
            for pos in component:
                del self.cells[pos]
            self.clipped_details += len(component)

    def verify(self):
        bound = [max(abs(p[i]) for p in self.cells) for i in range(3)]
        if bound != [self.radius, self.preset["vertical_radius"], self.radius]:
            raise ValueError(f"Unexpected orbital structure extent: {bound}")
        if self.cells.keys() & self.air.keys():
            raise ValueError("Orbital structure obstructs reserved air")
        for key, (pos, material, part) in self.anchors.items():
            if self.cells[pos][1:3] != (material, part):
                raise ValueError(f"Missing required marker {key} at {pos}")
        remaining = set(self.cells)
        self.visit(remaining, self.anchors["controller"][0])
        if remaining:
            raise ValueError(f"{len(remaining)} disconnected orbital cells")
        walkable = {(x, y, z) for x, y, z in self.air if y in (7, 32)
                    and (x, y+1, z) in self.air and (x, y-1, z) in self.cells}
        lower = self.visit({p for p in walkable if p[1] == 7}, (44, 7, 0))
        upper = self.visit({p for p in walkable if p[1] == 32}, (33, 32, 0))
        if (33, 7, 0) not in lower or (0, 32, -9) not in upper:
            raise ValueError("East access cannot reach the control stair")
        for y in range(7, 33):
            if self.cells[33, y, -1][1] != "ladder" or self.cells[33, y, -2][1] != "beam":
                raise ValueError(f"Unsupported control lift ladder at y={y}")
        for z, y in CONTROL_STAIRS:
            if self.cells[0, y, z][1] != "control_stair" or any((0, h, z) not in self.air for h in (y+1, y+2)):
                raise ValueError(f"Obstructed control stair at z={z}")
        for p in ((0, 38, -2), (0, 38, -1)):
            if p not in self.air or (p[0], p[1]+1, p[2]) not in self.air:
                raise ValueError(f"Obstructed upper control deck at {p}")
        for station in (DATA_STATION, SAMPLE_STATION):
            if (station[0], station[1], station[2]-1) not in upper:
                raise ValueError(f"No walkable approach to warehouse station {station}")
        target = self.preset["target_blocks"]
        if abs(len(self.cells)-target) > target*0.02:
            raise ValueError(f"Expected {target} orbital blocks ±2%, generated {len(self.cells)}")
        return [[min(p[i] for p in self.cells), max(p[i] for p in self.cells)] for i in range(3)]
