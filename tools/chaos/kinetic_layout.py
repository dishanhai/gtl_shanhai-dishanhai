"""Build the visual attachments from an actual Forge CTS archive, including its air predicates."""
import argparse
from collections import Counter
import json
from math import cos, hypot, pi, sin
from pathlib import Path

import numpy as np
from scipy.spatial import cKDTree
from scipy.spatial.transform import Rotation

from kinetic_meshes import RING_WIDTHS
from verify import read_runtime


ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = ROOT / "build/chaos-structure/resources/assets/gt_shanhai/chaos/orbital.cts"
OUTPUT = ROOT / "src/main/resources/assets/gt_shanhai/kinetic/layout.json"
IDENTITY = [0, 0, 0, 1]
UP = np.array([0., 1., 0.])


def vec(values):
    return np.asarray(values, dtype=float)


def unit(v):
    return v / np.linalg.norm(v)


def packed(v):
    return vec(v).round(7).tolist()


def aabb(center, half):
    return packed(np.r_[center-half, center+half])


def verify_meshes(meshes):
    """Check entire convex cells, including the inward sag of straight ring segments."""
    widths = RING_WIDTHS
    for mesh, levels in meshes.items():
        for parts in levels:
            for part in parts:
                vertices = vec(part["corners"])
                if mesh in widths:
                    horizontal = vertices[:, [0, 2]]
                    # Projection onto the segment bisector is a lower bound on radius.
                    projection = horizontal @ unit(horizontal.mean(axis=0))
                    assert projection.min() >= 1-widths[mesh]-1e-6, mesh
                    assert np.linalg.norm(horizontal,axis=1).max() <= 1+widths[mesh]+1e-6, mesh
                    assert np.abs(vertices[:,1]).max() <= 1, mesh
                elif mesh == "core":
                    assert np.linalg.norm(vertices,axis=1).max() <= 1.000001
                elif mesh in ("wing", "panel"):
                    assert vertices[:,0].min() >= 0 and vertices[:,0].max() <= 1
                    assert np.abs(vertices[:,1:]).max() <= .5
                else:
                    assert mesh in ("base", "bearing") and np.abs(vertices).max() <= .5


class Layout:
    def __init__(self, archive):
        self.cells = read_runtime(archive)
        self.points = np.array(list(self.cells))
        self.solids = [p for p, value in self.cells.items() if value[0] != 9]
        self.tree = cKDTree(self.points)
        self.nodes = []
        self.rotors = []
        self.spheres = []
        self.posts = []

    def nearest(self, center, radius):
        points = self.points[self.tree.query_ball_point(center, radius + .87)]
        # Exact distance from the point to the nearest axis-aligned unit voxel.
        distances = np.linalg.norm(np.maximum(np.abs(points-center)-.5, 0), axis=1)
        return distances.min(initial=np.inf)

    def node(self, name, mesh, position, scale, bounds, *, parent=-1, orientation=IDENTITY,
             axis=UP, rpm=0, travel=0, slide=0):
        kind, index, sector = self.group
        self.nodes.append(dict(id=name, kind=kind, index=index, sector=sector, mesh=mesh,
                               parent=parent, position=packed(position), orientation=packed(orientation),
                               axis=packed(axis), scale=packed(scale), rpm=rpm, travel=travel, bounds=bounds))
        if slide:
            self.nodes[-1]["slide"] = slide
        return len(self.nodes)-1

    def post_clear(self, base, tip, direction, width):
        # Begin on the exterior voxel face. The post is aligned to one cardinal axis.
        start = base + direction * .50001
        center = (start+tip)/2
        if (tip-start) @ direction <= .05:
            return None
        half = abs(tip-start)/2 + (1-abs(direction))*width/2
        near = self.points[self.tree.query_ball_point(center, np.linalg.norm(half)+.87)]
        if np.any(np.all(np.abs(near-center) < half+.499999, axis=1)):
            return None
        return center, half

    def add_post(self, name, box):
        c, h = box
        self.posts.append((c, h, name))
        self.node(name, "base", c, h*2, aabb(c,h))

    def rings(self):
        radial = np.hypot(self.points[:,0], self.points[:,2])
        # Axes have block centers at integers. Reserve every predicate, including walkways.
        for suffix, group, mesh, radius, y, half, rpm in [
            ("inner", 0, "causal", 35, -7.2, 1.22, .42),
            ("outer", 0, "causal", 39, -7.2, 1.18, -.36),
            ("inner", 1, "compute", 60, 22.8, 1.50, -.88),
            ("outer", 1, "compute", 65, 22.8, 1.42, 1.05),
            ("outer", 2, "expansion", 88, 23.4, 2.15, .24)]:
            width = RING_WIDTHS[mesh]
            name = f"{mesh}_{suffix}"
            self.group = ("ring", group, -1)
            inner, outer = radius*(1-width), radius*(1+width)
            assert not np.any((np.abs(radial-radius) <= radius*width + .708) &
                              (abs(self.points[:,1]-y) <= half+.5)), name
            self.rotors.append((inner,outer,y-half,y+half,name))
            pivot = vec([0,y,0])
            self.node(name, mesh, pivot, [radius,half,radius], aabb(pivot, vec([outer,half,outer])), rpm=rpm)
            sign = np.sign(y)
            candidates = [p for p in self.solids if abs(hypot(p[0],p[2])-radius)<width*radius and
                          sign*(y-p[1])>half+.75 and abs(y-p[1])<24]
            for sector in range(4):
                angle = (sector+.5)*pi/2
                choices = sorted(candidates, key=lambda p:
                                 2*abs(y-p[1]) + hypot(p[0]-radius*cos(angle), p[2]-radius*sin(angle)))
                for p in choices:
                    if hypot(p[0]-radius*cos(angle), p[2]-radius*sin(angle)) > radius*.55:
                        continue
                    base = vec(p)
                    tip = vec([base[0],y-sign*(half+.25),base[2]])
                    box = self.post_clear(base,tip,UP*sign,.8)
                    if box is not None:
                        self.add_post(f"{name}_coupler_{sector}",box)
                        break
                else:
                    raise ValueError(f"missing stator mount {name}/{sector}")

    def panels(self):
        for layer in range(3):
            for sector in range(8):
                self.group = ("panel", 8*layer+sector, sector)
                part = f"dyson_shell_{layer}_{sector}"
                candidates = [p for p in self.solids if self.cells[p][2]==part]
                angle = (sector*45+(6 if layer!=1 else 0)+4)*pi/180
                lat = [-46,0,46][layer]*pi/180
                desired = vec([cos(lat)*cos(angle),sin(lat),cos(lat)*sin(angle)])*110
                # Mount to a specific exposed voxel face. Use a large enclosing ball for
                # both hinges, valid even if they independently traverse their full limits.
                for p in sorted(candidates,key=lambda p:np.linalg.norm(vec(p)-desired)):
                    base = vec(p)
                    normal = unit(base)
                    for j in np.argsort(-np.abs(normal)):
                        if abs(normal[j]) < .35:
                            continue
                        outward = np.eye(3)[j]*np.sign(normal[j])
                        pivot = base+outward*9
                        box = self.post_clear(base,pivot-outward*.25,outward,.8)
                        if box is not None and self.nearest(pivot,7.3)>7.3:
                            break
                    else:
                        continue
                    break
                else:
                    raise ValueError(f"missing free shell berth {part}")
                self.add_post(f"{part}_socket", box)
                # Local Y is the support direction. Local X is tangent to the surface.
                x = unit(np.cross(UP if abs(outward[1])<.5 else vec([1,0,0]),outward))
                orient = Rotation.from_matrix(np.column_stack((x,outward,np.cross(x,outward)))).as_quat()
                # Both hinges rotate about local Z. Bound travel in XY before adding span in Z.
                assert max(np.linalg.norm([4.6,.44,3.3]),
                           hypot(hypot(4.53,.72) + hypot(2.05,.25), 2.85)) < 7.3
                envelope = aabb(pivot,7.3)
                self.spheres.append((pivot,7.3,part))
                hinge = self.node(f"{part}_hinge","bearing",pivot,[.78,.65,5.8],aabb(pivot,3.0),orientation=orient)
                # Pins approach the ends of the spindle, clearing the plate rails through full tilt.
                assert 3.355 - .18 > 6.6 * .48
                assert .175 < .09 * 4.6 * cos(pi/6) - .03 * .88 * sin(pi/6)
                for sign in (-1,1):
                    self.node(f"{part}_latch_{sign}", "bearing",[0,.24,3.355*sign],[.35,.30,.36],envelope,
                              parent=hinge,axis=[0,0,sign],slide=.55)
                parent = self.node(part,"panel",pivot,[4.6,.88,6.6],envelope,orientation=orient,axis=[0,0,1],travel=30)
                self.node(f"{part}_tip_hinge","bearing",[4.53,.43,0],[.42,.58,5.1],envelope,parent=parent)
                # Angles stay in [8,162] degrees. Positive local-X vertices stay above
                # the main panel throughout deployment, including the thick folded tip.
                assert .72 - .50/2 > .88/2
                self.node(f"{part}_wing","wing",[4.53,.72,0],[2.05,.50,5.7],envelope,parent=parent,
                          orientation=Rotation.from_euler("z",162,degrees=True).as_quat(),
                          axis=[0,0,1],travel=-154)

    def gyros(self):
        for sector in range(8):
            self.group = ("node",sector,sector)
            part = f"dyson_node_{sector}"
            center = next(vec(p) for p in self.solids if self.cells[p][2]==part and
                          self.cells[p][1].endswith("_converter") and p[1]==0 and
                          p[0]==round(91*cos(sector*pi/4)) and p[2]==round(91*sin(sector*pi/4)))
            top = max(p[1] for p in self.solids if p[0]==center[0] and p[2]==center[2] and self.cells[p][2]==part)
            base = center + UP*top
            # Raise the east gimbal above the sample storage duct's clearance envelope.
            pivot = base + UP * (6.4 if sector == 0 else 5.4)
            box = self.post_clear(base,pivot-UP*3.7,UP,1.35)
            assert box is not None and self.nearest(pivot,3.6)>3.6, part
            self.add_post(part+"_port",box)
            self.spheres.append((pivot,3.6,part))
            parent = -1
            outer_clearance = 3.6
            width = RING_WIDTHS["gyro"]
            for i,(radius,half,rpm,axis,tilt) in enumerate([
                    (3.25,.36,1.25,[1,0,0],28), (2.4,.27,-2.4,[0,0,1],57), (1.65,.20,3.5,[1,0,0],72)]):
                orient = Rotation.from_euler("z" if i==2 else "x",tilt,degrees=True).as_quat()
                assert hypot(radius*(1+width),half) < outer_clearance
                outer_clearance = radius*(1-width)
                parent = self.node(f"{part}_gimbal_{i}", "gyro", pivot if i==0 else [0,0,0],
                                   [radius,half,radius], aabb(pivot,hypot(radius*(1+width),half)),
                                   parent=parent, orientation=orient, axis=axis,rpm=rpm)
            self.node(part+"_core","core",[0,0,0],[.69]*3,aabb(pivot,.69),parent=parent)
            assert .69 < outer_clearance

    def verify_pairs(self):
        # Distinct assemblies use annuli or spheres over continuous rotation, never frame samples.
        for i,(center,half,name) in enumerate(self.posts):
            for other,extent,other_name in self.posts[:i]:
                assert np.any(np.abs(center-other)>half+extent),(name,other_name)
        for i,(inner,outer,lo,hi,name) in enumerate(self.rotors):
            for i2,o2,l2,h2,n2 in self.rotors[:i]:
                assert inner>o2 or outer<i2 or lo>h2 or hi<l2,(name,n2)
            for center,radius,n2 in self.spheres:
                r = hypot(center[0],center[2])
                assert hypot(max(inner-r,r-outer,0), max(lo-center[1],center[1]-hi,0))>radius,(name,n2)
            for c,h,n2 in self.posts:
                dr = hypot(h[0],h[2])
                r = hypot(c[0],c[2])
                assert r+dr<inner or r-dr>outer or c[1]+h[1]<lo or c[1]-h[1]>hi,(name,n2)
        for i,(c,r,name) in enumerate(self.spheres):
            for d,s,n2 in self.spheres[:i]:
                assert np.linalg.norm(c-d)>r+s,(name,n2)
            for d,h,n2 in self.posts:
                if n2.startswith(name+"_"):  # own mount terminates at the hinge or magnetic pole
                    continue
                assert np.linalg.norm(np.maximum(abs(c-d)-h,0))>r,(name,n2)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, default=ARCHIVE)
    parser.add_argument("--check",action="store_true")
    args = parser.parse_args()
    verify_meshes(json.loads(OUTPUT.with_name("meshes.json").read_text())["meshes"])
    layout = Layout(args.archive)
    layout.rings()
    layout.panels()
    layout.gyros()
    layout.verify_pairs()
    names = {n["id"] for n in layout.nodes}
    assert len(names) == len(layout.nodes)
    assert all(-1 <= node["parent"] < i for i,node in enumerate(layout.nodes))
    result = '{"nodes":[\n' + ',\n'.join(json.dumps(node,separators=(',',':')) for node in layout.nodes) + '\n]}\n'
    if args.check:
        assert result == OUTPUT.read_text(), "layout requires regeneration"
    else:
        OUTPUT.parent.mkdir(parents=True,exist_ok=True)
        OUTPUT.write_text(result,encoding="utf-8")
    print(f"{len(layout.solids)} solid, {len(layout.cells)-len(layout.solids)} clearance, "
          f"{len(layout.nodes)} instances: {dict(Counter(n['mesh'] for n in layout.nodes))}")


if __name__=="__main__":
    main()
