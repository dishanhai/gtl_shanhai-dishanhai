"""Deterministic integer-coordinate construction for Chaos Computation."""

import itertools
import json
from collections import Counter, deque
from pathlib import Path

SOURCE = Path(__file__).with_name("structure")
SIGNS = (-1, 1)
AXES = tuple(itertools.product(range(3), SIGNS))
PRIORITY = {"detail": 10, "armor": 20, "module": 30, "beam": 40, "joint": 50, "core": 60, "terminal": 70}


def definition(name):
    return json.loads((SOURCE / f"{name}.json").read_text(encoding="utf-8"))


def axis_point(axis, sign, d, u, v):
    if axis == 0:
        return sign * d, u, v
    if axis == 1:
        return u, sign * d, v
    return u, v, sign * d


def steps(start, end):
    """Emit a face-connected staircase, distributing steps across all axes."""
    delta = tuple(b - a for a, b in zip(start, end))
    length = max(map(abs, delta))
    cursor = list(start)
    yield start
    for i in range(1, length + 1):
        for axis, distance in enumerate(delta):
            next_value = start[axis] + (abs(distance) * i // length) * (1 if distance >= 0 else -1)
            if cursor[axis] != next_value:
                cursor[axis] = next_value
                yield tuple(cursor)


class Structure:
    def __init__(self, size):
        self.name = size
        self.assembly = definition("assembly")
        self.preset = self.assembly["presets"][size]
        self.radius = self.preset["radius"]
        self.palette = definition("palette")
        self.cells = {}
        self.air = {}
        self.walk = set()
        self.ladder = set()
        self.ladder_mount = set()
        self.parts = {}
        self.resolved = Counter()
        self.nodes = []
        self.modules = []
        self.source_module = ""

    def put(self, pos, material, priority="beam", required=False):
        x, y, z = pos
        if max(abs(x), abs(y), abs(z)) > self.radius:
            raise ValueError(f"{self.source_module}: outside preset bounds at {pos}")
        if pos in self.air:
            if required:
                raise ValueError(f"{self.source_module}: required {material} obstructs {self.air[pos]} at {pos}")
            self.resolved["access_clearance"] += 1
            return
        if not required and (pos in self.ladder or pos in self.ladder_mount):
            self.resolved["ladder_support"] += 1
            return
        rank = PRIORITY[priority]
        previous = self.cells.get(pos)
        if previous:
            old_rank, old_material, old_part, old_required = previous
            if old_rank == rank and old_material == material and not required:
                return
            if old_material != material and ((old_required and required) or (rank == old_rank and (old_required or required))):
                raise ValueError(f"{self.source_module}: {material} conflicts with {old_part}/{old_material} at {pos}")
            if (old_required and not required) or (not required and rank <= old_rank):
                self.resolved["lower_priority"] += 1
                return
            self.resolved["higher_priority"] += 1
        self.cells[pos] = rank, material, self.source_module, required

    def box(self, start, end, material, priority="beam"):
        for pos in itertools.product(*(range(min(a, b), max(a, b) + 1) for a, b in zip(start, end))):
            self.put(pos, material, priority)

    def line(self, a, b, material, radius=0, priority="beam"):
        for x, y, z in steps(a, b):
            self.box((x-radius, y-radius, z-radius), (x+radius, y+radius, z+radius), material, priority)

    def cage(self, radius, material, thickness=0, priority="beam"):
        for axis, s, t in itertools.product(range(3), SIGNS, SIGNS):
            self.line(axis_point(axis, 1, -radius, s*radius, t*radius),
                      axis_point(axis, 1, radius, s*radius, t*radius), material, thickness, priority)

    def part(self, name, stage):
        self.source_module = name
        if name in self.parts and self.parts[name] != stage:
            raise ValueError(f"{name}: duplicate stage")
        self.parts[name] = stage

    def prepare_access(self, cfg):
        floor, width = cfg["floor"], cfg["aisle_radius"]
        for d in range(-self.radius+2, self.radius-1):
            for u in range(-width, width+1):
                self.reserve_walk(d, u, floor, "east_west", cfg["headroom"])
                self.reserve_walk(u, d, floor, "north_south", cfg["headroom"])
        for x, z in itertools.product(range(-2, 3), repeat=2):
            self.reserve_walk(x, z, floor, "shaft_bypass", cfg["headroom"])
        for y in range(-self.radius+3, self.radius-2):
            for x, z in itertools.product(range(-1, 2), repeat=2):
                self.air[x, y, z] = "vertical_shaft"
        for z in range(-2, 0):
            self.reserve_walk(3, z, floor, "ladder_approach", cfg["headroom"])
        pitch = definition("matrix")["module_pitch"]
        frames = self.preset["frames"]
        landing_floors = set()
        for signs in itertools.product(SIGNS, repeat=3):
            sx, sy, sz = signs
            for tier, (cols, _) in enumerate(self.preset["matrix"]):
                matrix_floor = sy*(frames[tier]+frames[tier+1])//2-4
                landing_floors.add(matrix_floor)
                for x in range(5, 19+(cols-1)*pitch):
                    for z in range(14, 17):
                        self.reserve_walk(sx*x, sz*z, matrix_floor, "matrix_gangway")
                for x in range(5, 10):
                    for z in range(-7, 16 if sz > 0 else 0):
                        self.reserve_walk(sx*x, z if sz > 0 else -z-15, matrix_floor, "matrix_approach")
                for x in range(-7, 8):
                    for z in range(-9, -4):
                        self.reserve_walk(x, z, matrix_floor, "ladder_landing")
                for x in range(4, 8):
                    for z in range(-5, 1):
                        self.reserve_walk(x, z, matrix_floor, "ladder_landing")
                self.reserve_walk(3, -2, matrix_floor, "ladder_landing")
        for y in range(min(landing_floors)+1, max(landing_floors)+cfg["headroom"]+1):
            self.air[2, y, -2] = "ladder_approach"
            if (3, y, -2) not in self.walk:
                self.air[3, y, -2] = "ladder_approach"
            self.ladder.add((3, y, -3))
            self.ladder_mount.add((3, y, -4))

    def reserve_walk(self, x, z, floor, name, headroom=3):
        self.walk.add((x, floor, z))
        for y in range(floor+1, floor+headroom+1):
            self.air[x, y, z] = name

    def generate(self):
        cfgs = {name: definition(name) for name in self.assembly["modules"]}
        if list(cfg["stage"] for cfg in cfgs.values()) != list(range(1, 9)):
            raise ValueError("physical stages must be numbered S01 to S08")
        self.prepare_access(cfgs["maintenance"])
        for name, cfg in cfgs.items():
            getattr(self, name if name != "nodes" and name != "matrix" else f"build_{name}")(cfg)
        return self

    def core(self, cfg):
        self.part("causal_core", cfg["stage"])
        inner, middle, outer = self.preset["core"]
        for r, state, width in ((inner, "truss", 0), (middle, "hull", 1), (outer, "truss", 1)):
            self.cage(r, state, width, "core")
            corner = r-cfg["shell_offset"]
            for axis, side in AXES:
                point = lambda u, v: axis_point(axis, side, r, u, v)
                rim = max(3, r//3)
                for t in SIGNS:
                    self.line(point(-rim, t*rim), point(rim, t*rim), state, width, "core")
                    self.line(point(t*rim, -rim), point(t*rim, rim), state, width, "core")
                for s, t in itertools.product(SIGNS, repeat=2):
                    self.line(point(s*rim, t*rim), point(s*corner, t*r), "panel", width, "core")
                    self.line(point(s*rim, t*rim), point(s*r, t*corner), "hull", width, "core")
                    self.put(point(s*rim, t*rim), "lamp", "terminal")
        r = cfg["crystal_radius"]
        for axis, side in AXES:
            for p in (-1, 1):
                self.line(axis_point(axis, side, 1, p*r, 0), axis_point(axis, side, r, 0, p*r), "optic", priority="core")
            for t in range(-r, r+1, cfg["lattice_pitch"]):
                self.line(axis_point(axis, side, r, t, -r), axis_point(axis, side, r, t, r), "lattice", priority="core")
            for u, v in itertools.product(SIGNS, repeat=2):
                self.line(axis_point(axis, side, r, u*r, v*r), axis_point(axis, side, inner, u*inner, v*inner),
                          "coolant", priority="core")
        for r, reach in zip((inner, middle), (middle, outer)):
            for sign in itertools.product(SIGNS, repeat=3):
                self.line(tuple(r*s for s in sign), tuple(reach*s for s in sign), "hull", 1, "core")

    def axes(self, cfg):
        start, end = self.preset["core"][-1]+1, self.preset["axis_end"]
        pitch = self.preset["joint_pitch"]
        n, r, max_r = cfg["beam_centres"], cfg["beam_radius"], cfg["max_cross_radius"]
        for axis, side in AXES:
            self.part(f"axis_{axis}_{side:+}", cfg["stage"])
            p = lambda d, u, v: axis_point(axis, side, d, u, v)
            for s, t in itertools.product(SIGNS, repeat=2):
                self.box(p(start, s*n-r, t*n-r), p(end, s*n+r, t*n+r), "truss")
                rim = max(3, self.preset["core"][-1]//3)
                self.line(p(start, s*n, t*n), p(start-1, s*rim, t*rim), "lock", priority="joint")
                self.line(p(start, s*(cfg["transport_radius"]+2), t*(cfg["transport_radius"]+2)),
                          p(end, s*(cfg["transport_radius"]+2), t*(cfg["transport_radius"]+2)), "coolant")
            for joint in range(start+4, end+1, pitch):
                for s in SIGNS:
                    for d in range(joint-2, min(end, joint+2)+1):
                        self.line(p(d, -max_r, s*6), p(d, max_r, s*6), "lock", priority="joint")
                        self.line(p(d, s*6, -max_r), p(d, s*6, max_r), "lock", priority="joint")
                    self.line(p(joint, s*max_r, -6), p(joint, s*max_r, 6), "skin", priority="joint")
                    for t in SIGNS:
                        self.put(p(joint, s*max_r, t*6), "lamp", "terminal")
                for parity in SIGNS:
                    d = min(end, joint+pitch-3)
                    self.line(p(joint, parity*5, -5), p(d, parity*5, 5), "hull")
                    self.line(p(joint, -5, parity*5), p(d, 5, parity*5), "hull")

    def frames(self, cfg):
        open_frame = self.preset.get("open_frame", False)
        for tier, (d, width, cut) in enumerate(zip(self.preset["frames"], self.preset["beam_radius"], self.preset["chamfer"]), 1):
            self.part(f"frame_{tier}", cfg["stage"])
            edge = d-cut
            for axis, s, t in itertools.product(range(3), SIGNS, SIGNS):
                p = lambda a, u, v: axis_point(axis, 1, a, s*u, t*v)
                gauge = 0 if tier < 3 or open_frame else 1
                for u, v in itertools.product(SIGNS, repeat=2):
                    self.line(p(-edge, d+u*(width-gauge), d+v*(width-gauge)),
                              p(edge, d+u*(width-gauge), d+v*(width-gauge)), "hull", gauge)
                    if open_frame:
                        for end in (-edge, edge):
                            self.line(p(end, d, d), p(end, d+u*width, d+v*width), "lock", priority="joint")
                for pos in range(-edge, edge+1, cfg["lock_pitch"]):
                    for k in SIGNS:
                        self.line(p(pos, d-width, d+k*width), p(pos, d+width, d+k*width), "lock", gauge, "joint")
                        self.line(p(pos, d+k*width, d-width), p(pos, d+k*width, d+width), "lock", gauge, "joint")
                        self.line(p(pos, d-k*width, d+width),
                                  p(min(edge,pos+cfg["lock_pitch"]), d+k*width, d+width), "panel")
                        self.line(p(pos, d+width, d-k*width),
                                  p(min(edge,pos+cfg["lock_pitch"]), d+width, d+k*width), "panel")
                    self.line(p(pos, d+width, d+width), p(pos, d+width+1, d+width+1), "lock", priority="joint")
                    self.put(p(pos, d+width+1, d+width+1), "rib", "terminal")
                if tier == 3:
                    inset = d-cfg["outer_twin_offset"]
                    self.line(p(-edge, inset, d-1), p(edge, inset, d-1), "truss", 0 if open_frame else 1)
                    for pos in range(-edge, edge+1, cfg["span_brace_pitch"]):
                        tip = min(edge, pos+5)
                        self.line(p(pos, inset, d-1), p(tip, d, d), "panel", 0 if open_frame else 1)
                        if open_frame:
                            self.line(p(tip, d, d), p(tip, d-width, d+width), "lock", priority="joint")
            corner_gauge = 1 if open_frame else width-1
            for sign in itertools.product(SIGNS, repeat=3):
                tips = [tuple(sign[i]*(edge if i == axis else d) for i in range(3)) for axis in range(3)]
                for a, b in itertools.combinations(tips, 2):
                    self.line(a, b, "truss", corner_gauge, "joint")
                center = tuple(s*(d-cut//2) for s in sign)
                for tip in tips:
                    self.line(tip, center, "lock", corner_gauge, "joint")
                housing = width-1 if open_frame else width+1
                self.box(tuple(c-housing for c in center), tuple(c+housing for c in center), "skin", "joint")
                marker = tuple(c+s*(housing+1) for c, s in zip(center, sign))
                self.put(marker, "signal", "terminal")
                self.line(center, marker, "truss")
            for axis, side in AXES:
                p = lambda u, v: axis_point(axis, side, d, u, v)
                collar = 7 if tier == 1 else 8
                for sign in SIGNS:
                    self.line(p(-collar, sign*collar), p(collar, sign*collar), "lock", 1, "joint")
                    self.line(p(sign*collar, -collar), p(sign*collar, collar), "lock", 1, "joint")
                for s, t in itertools.product(SIGNS, repeat=2):
                    self.line(p(s*d, t*edge), p(s*collar, t*collar), "truss", 0 if open_frame else 1)
                    self.line(p(s*(collar+2), t*collar), p(s*(d-5), t*(edge-5)), "panel")
                    if open_frame:
                        self.line(p(s*(collar+2), t*collar), p(s*collar, t*collar), "lock", priority="joint")

    def build_matrix(self, cfg):
        size = cfg["module_size"]
        a, h, b = (n//2 for n in size)
        if cfg["module_pitch"]-size[0] < 3 or cfg["row_pitch"]-size[2] < 3:
            raise ValueError("matrix spacing too small")
        frames = self.preset["frames"]
        for signs in itertools.product(SIGNS, repeat=3):
            sx, sy, sz = signs
            for tier, (cols, rows) in enumerate(self.preset["matrix"]):
                height = frames[tier]+(frames[tier+1]-frames[tier])//2
                self.modules.append((signs, tier, height, cols, rows, cfg["module_pitch"], cfg["row_pitch"]))
                for col, row in itertools.product(range(cols), range(rows)):
                    x, z = 18+col*cfg["module_pitch"], 26+row*cfg["row_pitch"]
                    self.part(f"matrix_{sx:+}{sy:+}{sz:+}_{tier+1}_{col+1}_{row+1}", cfg["stage"])
                    mirror = -1 if (col+row+tier)%2 else 1
                    p = lambda u, v, d: (sx*(x+mirror*u), sy*(height+v), sz*(z+mirror*d))
                    for u, v in itertools.product(SIGNS, repeat=2):
                        self.line(p(u*a, v*h, -b), p(u*a, v*h, b), "hull", priority="module")
                    for d in (-b, b):
                        for t in SIGNS:
                            self.line(p(t*a, -h, d), p(t*a, h, d), "truss", priority="module")
                            self.line(p(-a, t*h, d), p(a, t*h, d), "skin", priority="module")
                    for d in cfg["plate_depths"]:
                        self.box(p(-a, -h, d), p(a, -h, d), "coolant", "module")
                        for u in (-a, a):
                            self.line(p(u, -h, d), p(u, h, d), "vane", priority="module")
                            self.line(p(u, 0, d), p(u//2, 0, d), "optic", priority="module")
                        for v in (-h+1, h-1):
                            self.line(p(-a+1, v, d), p(a-1, v, d), "lattice", priority="module")
                    for d in (-b, b):
                        self.line(p(-a, 0, d), p(a, 0, d), "truss", priority="module")
                        self.put(p(0, 1, d), "signal", "detail")
                        self.put(p(-a, 0, d), "lock", "joint")
                        self.put(p(a, 0, d), "lock", "joint")

    def branches(self, cfg):
        for (sx, sy, sz), tier, y, cols, rows, pitch, row_pitch in self.modules:
            self.part(f"branch_{sx:+}{sy:+}{sz:+}_{tier+1}", cfg["stage"])
            p = lambda a, b, c: (sx*a, sy*b, sz*c)
            lane = cfg["port_offset"]+cfg["turn_clearance"]
            end_x = 18+(cols-1)*pitch+5
            self.line(p(5, y, 5), p(10, y, lane), "lock", cfg["conduit_radius"], "joint")
            self.line(p(10, y, lane), p(end_x, y, lane), "hull", cfg["conduit_radius"])
            self.line(p(10, y+2, lane), p(end_x, y+2, lane), "coolant")
            for col in range(cols):
                x = 18+col*pitch+5
                self.put(p(x, y+2, lane), "lamp", "terminal")
                last = 26+(rows-1)*row_pitch
                self.line(p(x, y, lane), p(x, y, last), "truss")
                for row in range(rows):
                    z = 26+row*row_pitch
                    self.line(p(x, y, z), p(x-1, y, z), "lock", priority="joint")
                    self.put(p(x, y+1, z), "signal", "terminal")
                foot_z = last+8
                self.line(p(x, y, last), p(x, y, foot_z), "truss")
                self.line(p(x, y, foot_z), p(x, y+4, foot_z), "coolant")
            self.line(p(5, y+4, 5), p(10, y+4, 34+(rows-1)*row_pitch), "truss")
            self.line(p(10, y+4, 34+(rows-1)*row_pitch), p(end_x, y+4, 34+(rows-1)*row_pitch), "hull")

    def build_nodes(self, cfg):
        start, limit, r = self.preset["node_start"], self.radius, self.preset["node_radius"]
        hoop_gauge = 0 if self.preset.get("open_frame") else 1
        for index, (axis, side) in enumerate(AXES):
            self.part(f"remote_{axis}_{side:+}", cfg["stage"])
            p = lambda d, u, v: axis_point(axis, side, d, u, v)
            self.nodes.append(p(limit-3, 0, 0))
            for u, v in itertools.product(SIGNS, repeat=2):
                self.box(p(start-1, u*5-1, v*5-1), p(limit-2, u*5+1, v*5+1), "truss")
                self.line(p(start, u*5, v*5), p(start+4, u*r, v*(r-cfg["chamfer"])), "truss", 1)
                self.line(p(limit-1, u*5, v*5), p(limit-5, u*r, v*(r-cfg["chamfer"])), "truss", 1)
            for d in (start+4, (start+limit)//2, limit-4):
                edge = r-cfg["chamfer"]
                for s in SIGNS:
                    self.line(p(d, -edge, s*r), p(d, edge, s*r), "hull", hoop_gauge)
                    self.line(p(d, s*r, -edge), p(d, s*r, edge), "hull", hoop_gauge)
                for u, v in itertools.product(SIGNS, repeat=2):
                    self.line(p(d,u*r,v*edge), p(d,u*edge,v*r), "lock", hoop_gauge, "joint")
                    if not hoop_gauge:
                        self.line(p(d, u*r, v*edge), p(d, u*5, v*5), "truss", priority="joint")
            for d in range(start+5, limit-4, cfg["fin_pitch"]):
                for t in SIGNS:
                    span = r-2-(index%3 if t == -1 else 0)
                    for rib in (-7, 7):
                        self.box(p(d, t*7, rib-1), p(d+cfg["shell_depth"]-1, t*span, rib+1), "vane", "armor")
                        self.put(p(d, t*span, rib), "skin", "joint")
            for d in range(start+2, limit-3, 3):
                for v in (-5, 5):
                    self.line(p(d, -4, v), p(d, 4, v), "window", priority="module")
            for u, v in itertools.product(SIGNS, repeat=2):
                self.box(p(limit-4, u*5-1, v*5-1), p(limit, u*5+1, v*5+1), "skin", "joint")
                self.put(p(limit, u*5, v*5), "signal" if index%2 else "lamp", "terminal")

    def armor(self, cfg):
        open_frame = self.preset.get("open_frame", False)
        for axis, side in AXES:
            self.part(f"armor_axis_{axis}_{side:+}", cfg["stage"])
            p = lambda d, u, v: axis_point(axis, side, d, u, v)
            for d in range(self.preset["core"][-1]+7, self.preset["node_start"]-7, cfg["shell_pitch"]):
                for sign in SIGNS:
                    span = cfg["panel_span"]
                    self.box(p(d, -span, sign*7), p(d+5, span, sign*(7 if open_frame else 8)), "dark", "armor")
                    if open_frame:
                        for u in (-span+1, span-1):
                            self.line(p(d+1, u, sign*8), p(d+4, u, sign*8), "skin", priority="joint")
                    else:
                        self.box(p(d+1, -span+1, sign*8), p(d+4, span-1, sign*8), "skin", "joint")
                    for offset in (-5, 5):
                        self.box(p(d+6, offset, sign*6), p(d+7, offset+1, sign*(6+cfg["fin_depth"])), "vane", "armor")
        for tier, (r, cut, width) in enumerate(zip(self.preset["frames"], self.preset["chamfer"], self.preset["beam_radius"]), 1):
            self.part(f"armor_frame_{tier}", cfg["stage"])
            for axis, s, t in itertools.product(range(3), SIGNS, SIGNS):
                for d in range(-r+cut+7, r-cut-6, cfg["shell_pitch"]):
                    p = lambda v, p1, p2: axis_point(axis, 1, v, s*p1, t*p2)
                    self.box(p(d, r+width-1 if open_frame else r-width, r+width),
                             p(d+(2 if open_frame else 4), r+width, r+width+1), "skin", "armor")
                    self.line(p(d+1, r+width+1, r+width), p(d+3, r+width+1, r+width), "rib", priority="armor")

    def maintenance(self, cfg):
        self.part("maintenance_decks", cfg["stage"])
        floor, width = cfg["floor"], cfg["aisle_radius"]
        for pos in sorted(self.walk):
            self.put(pos, "deck", "joint")
        for axis in (0, 2):
            for d in range(-self.radius+4, self.radius-3):
                for u in SIGNS:
                    if abs(d) > 7:
                        side = u*(width+1)
                        self.put((d, floor+1, side) if axis == 0 else (side, floor+1, d), "rail", "detail")
                if abs(d)%12 == 7:
                    self.put((d, floor, width) if axis == 0 else (width, floor, d), "lamp", "terminal")
        self.part("maintenance_ladder", cfg["stage"])
        for x, y, z in sorted(self.ladder):
            self.put((x, y, z-1), "hull", "terminal", required=True)
            self.put((x, y, z), "ladder", "terminal", required=True)

    def verify(self):
        limit = self.preset.get("block_limit")
        if limit is not None and len(self.cells) > limit:
            raise ValueError(f"{self.name}: {len(self.cells)} blocks exceed the limit of {limit}")
        blocked = self.air.keys() & self.cells.keys()
        if blocked:
            raise ValueError(f"blocked clearances: {sorted(blocked)[:10]}")
        for x, y, z in self.ladder:
            if self.cells[x, y, z][1] != "ladder" or self.cells[x, y, z-1][1] != "hull":
                raise ValueError(f"unsupported ladder at {(x,y,z)}")
        for pos in self.walk:
            # The vertical shaft is an intentional opening in the floor.
            if pos not in self.cells and pos not in self.air:
                raise ValueError(f"missing walkway floor at {pos}")
        found = tuple((min(c[i] for c in self.cells), max(c[i] for c in self.cells)) for i in range(3))
        if found != ((-self.radius, self.radius),)*3:
            raise ValueError(f"unexpected bounds: {found}")
        unseen = set(self.cells)
        queue = deque([unseen.pop()])
        while queue:
            x, y, z = queue.popleft()
            for neighbor in ((x-1,y,z), (x+1,y,z), (x,y-1,z), (x,y+1,z), (x,y,z-1), (x,y,z+1)):
                if neighbor in unseen:
                    unseen.remove(neighbor)
                    queue.append(neighbor)
        if unseen:
            start = min(unseen)
            raise ValueError(f"{len(unseen)} disconnected blocks, first at {start}: {self.cells[start]}")
        return found
