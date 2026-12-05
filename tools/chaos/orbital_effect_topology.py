"""Derive render anchors, aperture corridors and visible tracks from the final orbital voxels."""

import gzip
import json
from collections import Counter, defaultdict, deque
from functools import lru_cache
from itertools import product
from math import atan2, cos, hypot, pi, sin, sqrt

from geometry import AXES, axis_point, steps
from orbital import point
from orbital_assets import OPPOSITE, VECTORS, axis_of, boundary
from orbital_material_layout import delta, links, panels
from orbital_material_motion import choreography, protected_pixel
from orbital_materials import DEVICES, draw, matrix

DIRECTIONS = ("up", "north", "south", "east", "west", "down")
RINGS = ("CAUSAL_RING_PATH", "COMPUTATION_RING_PATH", "EXPANSION_RING_PATH")
DUCTS = (
    ("ENERGY_DUCT_SEGMENT", "vacuum_duct", {"extractor"}),
    ("DATA_BUS_SEGMENT", "data_bus", {"switch", "sync"}),
    ("MATTER_DUCT_SEGMENT", "matter_duct", {"capture"}),
)
COMPUTE = {"matrix", "logic", "parallel", "storage", "sync", "switch", "heat_sink", "controller"}
SURFACE_OFFSET = 0.502


def add(p, direction, distance=1):
    return tuple(round(a + b*distance, 5) for a, b in zip(p, direction))


def box(positions, margin=0.5):
    columns = list(zip(*positions))
    return tuple([min(axis)-margin for axis in columns] + [max(axis)+margin for axis in columns])


def sector_at(pos):
    return round(4*atan2(pos[2], pos[0])/pi) % 8


def outward(sector):
    angle = sector*pi/4
    return round(cos(angle), 5), 0, round(sin(angle), 5)


def face_between(a, b):
    direction = tuple(t-s for s,t in zip(a,b))
    return next(face for face in DIRECTIONS if VECTORS[face] == direction)


@lru_cache(maxsize=None)
def emissive_points(material, face, style=None):
    if material in {"heat_sink", "shell_frame"}:
        return ()
    _, _, animated = choreography(material, face)
    if animated:
        pixels = sorted({(x,y) for frame in animated for x,y in frame
                         if not protected_pixel(material, face, x, y)})
    else:
        if material == "matrix":
            kind, _, mask = style.rpartition("_")
            texture = matrix(kind, int(mask, 16))
        else:
            texture = draw(material, *DEVICES[material][:2], face)
        pixels = [(i%16,i//16) for i,rgba in enumerate(texture.mask) if rgba[3]]
    depth = 8 + 16*SURFACE_OFFSET*sum(VECTORS[face])
    return [tuple(coord/16-.5 for coord in boundary(face, depth, x+.5,y+.5,x+.5,y+.5,"")["from"])
            for x,y in pixels]


def runs(edges):
    group = []
    for edge in edges:
        if edge is None:
            if group:
                yield group
            group = []
        elif group:
            group.append(edge[1])
        else:
            group.extend(edge)
    if group:
        yield group


class Topology:
    def __init__(self, model):
        self.model = model
        self.world = {pos: (cell[1], "north") for pos, cell in model.cells.items()}
        self.parts = defaultdict(list)
        for pos, (_, _, part, _) in model.cells.items():
            self.parts[part].append(pos)
        self.anchor_ids = {pos: key for key,(pos,_,_) in model.anchors.items()}
        self.ports = defaultdict(list)
        self.anchors = []
        self.paths = []
        self.surfaces = []
        self.networks = {}

    def anchor(self, kind, name, sector, index, pos, normal, bounds=None, aperture=0):
        powered = kind not in ("DYSON_NODE_CENTER", "DYSON_SHELL_SURFACE") or name in self.networks["ENERGY_DUCT_SEGMENT"][
            "source_reachable_terminals"]
        self.anchors.append([kind, name, sector, index, pos, normal,
                             bounds or box([pos]), aperture, sorted(set(self.ports[name])), powered])

    def path(self, kind, name, sector, index, lane, points, normal, *,
             source="", target="", powered=True, offset=0, clearance=()):
        self.paths.append([kind, name, sector, index, lane, points, normal, source, target,
                           powered, offset, clearance])

    def surface(self, kind, name, sector, index, pos, face, phase):
        material = self.world[pos][0]
        phase %= 1
        style = panels(self.world, pos, "north")[face] if material == "matrix" else None
        indicators = emissive_points(material, face, style)
        offset = indicators[int(phase*len(indicators))] if indicators else add((0,0,0), VECTORS[face], SURFACE_OFFSET)
        self.surfaces.append([kind, name, sector, index, material, add(pos, offset), face, round(phase, 5)])

    def module_anchor(self, pos):
        if pos in self.anchor_ids:
            return self.anchor_ids[pos]
        part = self.model.cells[pos][2]
        if part.startswith(("compute_", "matter_capture_", "dyson_", "extraction_")):
            group, *values = part.split("_")
            if group == "compute":
                return "cluster_" + "_".join(values)
            if group == "matter":
                return ("decomposer_" if self.world[pos][0] == "decomposer" else "capture_") + values[-1]
            if group == "dyson":
                return "_".join(values)
            axis, sign = values
            return "extractor_" + axis + ("p" if sign.startswith("+") else "n")
        for index, ring in enumerate(("causal_ring", "computation_ring", "expansion_ring")):
            if part == ring:
                return f"ring_{index}"
        return ""

    def anchor_index(self, name):
        if name.startswith("extractor_"):
            axis, sign = name[-2:]
            return int(axis)*2 + int(sign == "p")
        if name.startswith("cluster_"):
            ring, side, sector = name.split("_")[1:]
            return (int(ring)-1)*16 + (8 if side.startswith("+") else 0) + int(sector)
        if name.startswith("shell_"):
            layer, sector = name.split("_")[1:]
            return int(layer)*8 + int(sector)
        if name.startswith(("node_", "ring_", "capture_", "decomposer_")):
            return int(name.split("_")[-1])
        return -1

    def network(self, kind, material, sources):
        ducts = sorted(pos for pos, cell in self.world.items() if cell[0] == material)
        edges = defaultdict(list)
        adapters = set()
        terminals = set()
        for pos in ducts:
            for face, connection in links(self.world, pos, material).items():
                target = delta(pos, face)
                if connection != "cap":
                    edges[pos].append(target)
                if connection == "adapter":
                    edges[target].append(pos)
                    adapters.add((pos, target))
                    terminals.add(target)
                    label = self.module_anchor(target)
                    if label:
                        self.ports[label].append((kind, target, OPPOSITE[face]))
        # Walk through a terminal's own adapters, then resume on attached conduits.
        # No graph edge crosses unsupported sockets, decorative supports or missing blocks.
        source_cells = sorted(pos for pos in terminals if self.world[pos][0] in sources)
        visit = {pos: (0, pos) for pos in source_cells}
        queue = deque(source_cells)
        while queue:
            pos = queue.popleft()
            distance, source = visit[pos]
            for target in edges[pos]:
                if target not in visit:
                    visit[target] = distance+1, source
                    queue.append(target)
        for pos in ducts:
            for target in edges[pos]:
                if target in terminals:
                    if visit.get(target, (0,))[0] < visit.get(pos, (0,))[0]:
                        self.duct_path(kind, target, pos, False, True, visit)
                    else:
                        self.duct_path(kind, pos, target, True, False, visit)
                elif pos < target:
                    if visit.get(pos, (0,))[0] <= visit.get(target, (0,))[0]:
                        self.duct_path(kind, pos, target, True, True, visit)
                    else:
                        self.duct_path(kind, target, pos, True, True, visit)
        remaining = set(ducts)
        components = 0
        while remaining:
            self.model.visit(remaining, min(remaining))
            components += 1
        self.networks[kind] = {
            "duct_cells": len(ducts),
            "duct_components": components,
            "physical_adapters": len(adapters),
            "source_reachable_cells": sum(pos in visit for pos in ducts),
            "anchor_terminals": sorted({self.module_anchor(pos) for pos in terminals} - {""}),
            "source_reachable_terminals": sorted({self.module_anchor(pos) for pos in terminals if pos in visit} - {""}),
        }

    def duct_path(self, kind, start, end, a_duct, b_duct, visit):
        heading = face_between(start, end)
        ducts = [pos for pos, present in ((start,a_duct),(end,b_duct)) if present]
        side = next((face for face in DIRECTIONS if axis_of(face) != axis_of(heading)
                     and all(delta(pos, face) not in self.world for pos in ducts)), None)
        if side is None:
            return
        normal = VECTORS[side]
        along = VECTORS[heading]
        # The model's rail extends from 12/16 to 16/16; the cap/coupler is at 12/16.
        # Match the material's central emissive rail across the hub shoulder and seam.
        cap = 0.252
        rail = 0.1895
        points = [add(start, normal, cap), add(add(start, along, .25), normal, cap),
                  add(add(start, along, .25), normal, rail)] if a_duct else [
                      add(add(start, along, .501), normal, rail)]
        points.extend([add(add(end, along, -.25), normal, rail), add(add(end, along, -.25), normal, cap),
                       add(end, normal, cap)] if b_duct else [
                           add(add(end, along, -.501), normal, rail)])
        distance, source = visit.get(start, (0, start))
        source_name = self.module_anchor(source) if start in visit else ""
        target_name = self.module_anchor(end) if not b_duct else ""
        group = source_name or self.module_anchor(ducts[0])
        sector = sector_at(ducts[0])
        lane = 0
        if kind == "MATTER_DUCT_SEGMENT":
            x, y, z = ducts[0]
            radial = outward(sector)
            tangent = -x*radial[2] + z*radial[0]
            lane = (0 if y > 0 else 1) if abs(y) > abs(tangent) else (2 if tangent > 0 else 3)
        self.path(kind, f"{start[0]},{start[1]},{start[2]}/{heading}", sector,
                  self.anchor_index(group), lane, points, normal, source=source_name, target=target_name,
                  powered=start in visit, offset=distance)

    def ring(self, index, module):
        kind = RINGS[index]
        radius, width, height = self.model.preset["rings"][index]
        marker = self.model.anchors[f"ring_{index}"][0]
        self.anchor(kind, f"ring_{index}", 0, index, marker, (0,1,0), box(self.parts[module]))
        # Use the outer and inner upper decks and the lower outer deck of each voxel ring.
        # The second ring adds an upper thermal bank where the builder left it exposed.
        rails = [(radius-width+1,height), (radius+width-1,height), (radius+width-1,-height)]
        if index == 1:
            rails.append((radius, height))
        for lane, (r,y) in enumerate(rails):
            sign = 1 if y > 0 else -1
            normal = (0, sign, 0)
            count = r*12
            circle = [point(r, 2*pi*i/count, y) for i in range(count+1)]
            trace = [circle[0]]
            for a,b in zip(circle,circle[1:]):
                trace.extend(list(steps(a,b))[1:])
            station = {}
            for i,pos in enumerate(trace):
                station.setdefault(pos,i)
            visible = {pos for pos in trace if self.model.cells.get(pos, (None,None,None))[2] == module
                       and add(pos,normal) not in self.world}
            track = [(a,b) if a in visible and b in visible else None for a,b in zip(trace,trace[1:])]
            # Split at any missing face, then at angular section boundaries to retain fine-grained culling.
            for sector in range(8):
                local = [edge if edge is not None and sector_at(add(*edge)) == sector else None for edge in track]
                if local[0] is not None and local[-1] is not None:
                    cut = local.index(None)
                    local = local[cut:] + local[:cut]
                for run, cells in enumerate(runs(local)):
                    points = [add(pos,normal,SURFACE_OFFSET) for pos in cells]
                    self.path(kind, f"ring_{index}/{lane}/{sector}/{run}", sector, index, lane, points, normal,
                              source=f"ring_{index}", offset=station[cells[0]])

    def extraction(self):
        core_radius = self.model.preset["core_radius"]
        core_bounds = box([(0,0,0)], core_radius)
        self.anchor("MICROCOSM_CENTER", "microcosm", -1, -1, (0,0,0), (0,1,0), core_bounds, core_radius)
        self.anchor("MICROCOSM_BOUNDARY", "microcosm_boundary", -1, -1, (0,0,0), (0,1,0), core_bounds, core_radius)
        for axis, sign in AXES:
            index = axis*2 + int(sign > 0)
            name = "extractor_" + str(axis) + ("p" if sign > 0 else "n")
            extractor, _, module = self.model.anchors[name]
            normal = axis_point(axis,sign,1,0,0)
            stabilizer = next(pos for radius in range(round(core_radius), round(hypot(*extractor)))
                              if (pos := axis_point(axis,sign,radius,0,0)) in self.world)
            start = add((0,0,0), normal, core_radius)
            end = add(stabilizer, normal, -SURFACE_OFFSET)
            bounds = box(self.parts[module])
            self.anchor("CONFINEMENT_AXIS", name, -1, index, end, normal, bounds, 4.0)
            self.anchor("ENERGY_EXTRACTION_PORT", name, -1, index, extractor, normal, bounds, 0.125)
            self.path("ENERGY_EXTRACTION_PORT", name, -1, index, 0, [start,end], normal,
                      source="microcosm", target=name)

    def devices(self):
        for name,(pos,_,module) in sorted(self.model.anchors.items()):
            if name.startswith("node_"):
                sector = int(name[-1])
                self.anchor("DYSON_NODE_CENTER", name, sector, sector, pos, outward(sector), box(self.parts[module]))
                for port, (_, cell, face) in enumerate(sorted(set(self.ports[name]))):
                    self.anchor("DYSON_NODE_PORT", f"{name}/port/{port}", sector, sector,
                                add(cell,VECTORS[face],SURFACE_OFFSET), VECTORS[face], box([cell]), .125)
            elif name.startswith("shell_"):
                sector = int(name[-1])
                self.anchor("DYSON_SHELL_SURFACE", name, sector, self.anchor_index(name), pos, outward(sector),
                            box(self.parts[module]))
                for cell in sorted(self.parts[module]):
                    material = self.world[cell][0]
                    if material not in ("exchange", "shell_frame"):
                        continue
                    for face in DIRECTIONS:
                        radial = sum(a*b for a,b in zip(cell,VECTORS[face]))
                        if abs(radial) > 8 and delta(cell, face) not in self.world:
                            phase = (cell[1]*.014 + atan2(cell[2],cell[0])*.45 + sector*.113
                                     + (.15 if radial < 0 else 0))
                            self.surface("DYSON_SHELL_SURFACE", name, sector, self.anchor_index(name), cell, face, phase)
            elif name.startswith("cluster_"):
                sector = int(name[-1])
                self.anchor("COMPUTE_CLUSTER", name, sector, self.anchor_index(name), pos, outward(sector),
                            box(self.parts[module]))
                self.compute_surfaces("COMPUTE_CLUSTER", name, sector, module)
            elif name == "controller":
                self.anchor("CONTROLLER", name, sector_at(pos), -1, pos, VECTORS["north"])
                self.compute_surfaces("CONTROLLER", name, sector_at(pos), module)
        for ring, module in enumerate(("causal_ring", "computation_ring", "expansion_ring")):
            self.compute_surfaces(RINGS[ring], f"ring_{ring}", -1, module)

    def compute_surfaces(self, kind, name, sector, module):
        index = self.anchor_index(name)
        for cell in sorted(self.parts[module]):
            material = self.world[cell][0]
            if material not in COMPUTE and not (kind == "EXPANSION_RING_PATH" and material == "ring_joint"):
                continue
            for face in DIRECTIONS:
                if delta(cell, face) not in self.world:
                    phase = ((cell[0]*73856093 ^ cell[1]*19349663 ^ cell[2]*83492791) & 1023) / 1024
                    self.surface(kind, name, sector if sector >= 0 else sector_at(cell), index, cell, face, phase)

    def capture(self):
        stages = self.model.preset["capture_stages"]
        for sector in range(0,8,2):
            capture = f"capture_{sector}"
            decomposer = f"decomposer_{sector}"
            _, _, module = self.model.anchors[capture]
            decomposer_pos = self.model.anchors[decomposer][0]
            angle = sector*pi/4
            normal = outward(sector)
            outer, _ = stages[-1]
            outer_pos = point(outer, angle)
            self.anchor("MATTER_CAPTURE_INTAKE", capture, sector, sector, outer_pos, normal,
                        box(self.parts[module]), self.open_radius(outer_pos, angle))
            self.anchor("MATTER_DECOMPOSITION_PORT", decomposer, sector, sector, decomposer_pos, normal,
                        box([pos for pos in self.parts[module] if self.world[pos][0] == "decomposer"]))
            for stage, (depth,width) in enumerate(stages):
                center = point(depth, angle)
                housing = [pos for u,v in product(range(-width,width+1), repeat=2)
                           if (pos := point(depth,angle,u,v)) in self.world]
                self.anchor("MATTER_CAPTURE_STAGE", f"{capture}/stage/{stage}", sector, sector, center, normal,
                            box(housing), self.open_radius(center, angle))
            start = self.model.radius + stages[-1][1]*4
            axis = [point(depth, angle) for depth in range(start, stages[0][0]-1, -1)]
            first_solid = next((i for i,pos in enumerate(axis) if pos in self.world), len(axis))
            trace = axis[:first_solid]
            if first_solid < len(axis):
                trace.append(add(axis[first_solid], normal, SURFACE_OFFSET))
            # Current shell bracing occludes the central bore; stop on the actual obstruction.
            radii = [min(stages[-1][1]*1.8, self.open_radius(pos, angle)) for pos in trace]
            if first_solid < len(axis):
                radii[-1] = 0
            for i in range(1,len(radii)):
                radii[i] = min(radii[i], radii[i-1] + .35)
            for i in range(len(radii)-2,-1,-1):
                radii[i] = min(radii[i], radii[i+1] + .35)
            # Interpolation must stay within both slab apertures sharing each segment.
            radii = [min(radii[max(0,i-1):i+2]) for i in range(len(radii))]
            self.path("MATTER_CAPTURE_INTAKE", capture, sector, sector, 0, trace, normal,
                      source=capture, clearance=radii)

    def open_radius(self, pos, angle):
        # A circular trajectory here fits within the nearest occupied square in this section.
        if pos in self.world:
            return 0
        return round(min((hypot(max(0,abs(u)-.5),max(0,abs(v)-.5))
                          for u,v in product(range(-20,21),repeat=2)
                          if add(pos, point(0,angle,u,v)) in self.world), default=20), 5)

    def finish(self):
        for family in DUCTS:
            self.network(*family)
        self.extraction()
        for i,module in enumerate(("causal_ring", "computation_ring", "expansion_ring")):
            self.ring(i,module)
        self.devices()
        self.capture()
        data = {"version": 1, "anchors": self.anchors, "paths": self.paths, "surfaces": self.surfaces}
        stats = {"anchors": dict(Counter(row[0] for row in self.anchors)),
                 "paths": dict(Counter(row[0] for row in self.paths)),
                 "surfaces": dict(Counter(row[0] for row in self.surfaces)),
                 "networks": self.networks,
                 "capture_first_obstructions": {row[1]: row[5][-1] for row in self.paths
                                                if row[0] == "MATTER_CAPTURE_INTAKE"}}
        return data, stats


def write_topology(model, path):
    data, stats = Topology(model).finish()
    encoded = json.dumps(data, separators=(",", ":")).encode("ascii")
    result = gzip.compress(encoded, mtime=0)
    path.write_bytes(result)
    return {**stats, "gzip_bytes": len(result)}
