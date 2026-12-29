"""Reassemble the GTSH draft's user-supplied parts and build the missing stage-04 mechanics.

Run from the project root. The optional --source argument only checks attachment data.
This does not install, unpack or copy assets from the workshop.
"""
from pathlib import Path
from collections import defaultdict
from math import cos, sin, tau, radians
import argparse
import hashlib
import json
import re
from cuts import stage_for

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SEED = HERE.parent / "assets/models/obj/starfall_spear/starfall_spear.obj"
TARGET = ROOT / "src/main/resources/assets/gt_shanhai/models/obj/starfall_spear"
LAYOUT = ROOT / "src/main/java/com/dishanhai/gt_shanhai/common/machine/starfall/StarfallSpearLayout.java"
DRAFT = "4fa4c398cf8fda562c88a8e986d942fe19f471d947d5dd2c92ff79123f8e98d0"
PLATES = {
    "graphite": (.094, .129, .169), "steel": (.247, .32, .40),
    "silver": (.735, .806, .873), "ice": (.452, .81, 1),
    "band": (.215, .286, .324), "edge": (.50, .557, .628), "beacon": (.88, .969, 1),
}
UV = ("main", "ring", "obelisk_core", "obelisk_hull")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def layout_values():
    code = LAYOUT.read_text("utf8")
    axes = [tuple(map(float, pair)) for pair in re.findall(r"new Axis\(([-.\d]+), ([-.\d]+)\)", code)]
    offsets = [int(re.search(rf"\b{key} = (\d+)", code)[1]) for key in ("FOCUS", "SECONDARY", "GATE")]
    scale = float(re.search(r"\bSCALE = ([\d.]+)f", code)[1])
    if len(axes) != 7 or offsets != [36, 42, 65]:
        raise ValueError("Recheck the ring assembly against StarfallSpearLayout")
    return axes, offsets, scale


def check_definition(path, axes, offsets):
    source = path / "gfx/models/ships/megastructures/starfall_spear"
    entity = (source / "starfall_spear.asset").read_text("utf-8-sig")
    def section(name):
        return next(p for p in re.split(r"(?m)^entity\s*=\s*\{", entity)
                    if re.search(rf'(?m)^\s*name\s*=\s*"starfall_spear_{name}_entity"', p))
    def vector(part, key):
        return [tuple(map(float, triplet.split())) for triplet in re.findall(key + r"\s*=\s*\{([^}]+)\}", section(part))]
    def scale(part):
        return float(re.search(r"\bscale\s*=\s*([\d.]+)", section(part))[1])
    assert float(re.search(r"@SS_scale\s*=\s*([\d.]+)", entity)[1]) == 1.3
    assert vector("2", "rotation") == [(a, 0, b) for a, b in axes]
    assert vector("04_construction", "position") == [(v, 0, 0) for v in offsets]
    for part in ("back_unit_a", "back_unit_b"):
        assert vector(part, "rotation") == [(0, 0, 90)] and vector(part, "position") == [(-60, 0, 0)]
    for name, s in {"1": .05, "2": .15, "3": .75, "circular_ring": 10, "obelisk_a": 1.1,
                    "obelisk_b": .6, "ring_a": .35, "ring_b": .4,
                    "4_big": .3, "4_small": .15, "4_gate": .3}.items():
        assert scale(name) == s, name
    for part in ("ring_a", "ring_b"):
        assert vector(part, "rotation") == [(i * 45 + 22.5, 0, 0) for i in range(8)]
    for n in range(1, 5):
        # The platform is separate. From 01 to 04 each new entity adds one increment.
        needed = ["01"] + [f"0{k}_construction" for k in range(2, n + 1)] if n > 1 else ["1"]
        assert all(f'"starfall_spear_{child}_entity"' in section(f"0{n}") for child in needed)
    print("Verified source attachment chain:", digest(source / "starfall_spear.asset"))


class Part:
    def __init__(self, name, axis=0):
        self.name, self.axis = name, axis
        self.points, self.uvs = [], []
        self.tris = defaultdict(list)

    def vertex(self, point):
        x, y, z = point
        self.points.append(((x, y, z), (z, x, y), (y, z, x))[self.axis])
        self.uvs.append((0, 0))
        return len(self.points) - 1

    def quad(self, material, a, b, c, d):
        self.tris[material].extend(((a, b, c), (a, c, d)))

    def arc(self, material, x, inner, outer, width, angle=0., span=tau, segments=96):
        """Annular sector about local X, centred on angle (measured from Y toward Z)."""
        first = len(self.points)
        closed = span == tau
        for i in range(segments + int(not closed)):
            theta = angle - span / 2 + span * i / segments
            for depth, radius in ((x - width / 2, inner), (x - width / 2, outer),
                                  (x + width / 2, outer), (x + width / 2, inner)):
                self.vertex((depth, radius * cos(theta), radius * sin(theta)))
        for i in range(segments):
            a = first + i * 4
            b = first if closed and i + 1 == segments else a + 4
            for k in range(4):
                n = (k + 1) % 4
                self.quad(material, a + k, b + k, b + n, a + n)
        if not closed:
            self.quad(material, first, first + 1, first + 2, first + 3)
            end = first + 4 * segments
            self.quad(material, end + 3, end + 2, end + 1, end)

    def plate(self, material, x, radius, angle, dx, dr, dt):
        c, s = cos(angle), sin(angle)
        v = []
        for a in (-dx / 2, dx / 2):
            for b, d in ((-dr, -dt), (dr, -dt), (dr, dt), (-dr, dt)):
                r = radius + b / 2
                v.append(self.vertex((x + a, c * r - s * d / 2, s * r + c * d / 2)))
        for indices in ((3, 2, 1, 0), (4, 5, 6, 7), (0, 1, 5, 4), (1, 2, 6, 5),
                        (2, 3, 7, 6), (3, 0, 4, 7)):
            self.quad(material, *(v[i] for i in indices))


def clean_lower_barrel(points, uvs, faces):
    """Drop three buried double walls in the pinned lower plate, keeping the surface UV seams."""
    # Each wall is a rectangle triangulated on both diagonals, with opposite normals.
    # Compare exact coordinates. Near-coincident details in the upper plate must stay separate.
    boxes = defaultdict(list)
    for i, face in enumerate(faces):
        bounds = tuple((min(axis), max(axis)) for axis in zip(*(points[v] for v in face)))
        if sum(lo == hi for lo, hi in bounds) == 1:
            boxes[bounds].append(i)
    buried = set()
    for ids in boxes.values():
        if len(ids) != 4:
            continue
        triangles = [tuple(points[v] for v in faces[i]) for i in ids]
        corners = {v for tri in triangles for v in tri}
        edges = {(a, b) for tri in triangles for a, b in zip(tri, tri[1:] + tri[:1])}
        if len(corners) == 4 and edges == {(a, b) for a in corners for b in corners if a != b}:
            buried.update(ids)
    kept = [tri for i, tri in enumerate(faces) if i not in buried]
    used = sorted({v for tri in kept for v in tri})
    if len(buried) != 12 or len(points) - len(used) != 18:
        raise ValueError("Recheck the lower barrel's three internal partitions")
    local = {v: i for i, v in enumerate(used)}
    return ([points[v] for v in used], [uvs[v] for v in used],
            [tuple(local[v] for v in tri) for tri in kept])


def recover_parts(axes):
    """Unwind the previous export's offsets once. The shaft and its cap share one pivot."""
    if digest(SEED) != DRAFT:
        raise ValueError("The original CAD parts changed. Verify their reference origins before rebuilding.")
    chunks = SEED.read_text("utf8").split("usemtl ")[1:6]
    groups, start = [], 1
    for part in chunks:
        rows = part.splitlines()
        mat = rows[0]
        p = [tuple(map(float, row.split()[1:])) for row in rows if row.startswith("v ")]
        uv = [tuple(map(float, row.split()[1:])) for row in rows if row.startswith("vt ")]
        f = [tuple(int(t.split("/")[0]) - start for t in row.split()[1:]) for row in rows if row.startswith("f ")]
        assert len(p) == len(uv) and all(0 <= k < len(p) for face in f for k in face)
        # The draft's mirrored Z axis left all 17 recovered objects inside-out.
        # Restore outward winding while keeping each corner's original UV index.
        groups.append((mat, p, uv, [(a, c, b) for a, b, c in f]))
        start += len(p)
    assert [g[0] for g in groups] == ["main", "main", "ring", "obelisk_core", "obelisk_hull"]
    draft_scale = .35 * 1.3
    for name, (mat, pts, uv, f) in zip(("barrel_top", "barrel_bottom", "stator"), groups[:3]):
        if name == "barrel_bottom":
            pts, uv, f = clean_lower_barrel(pts, uv, f)
        model = Part(name)
        ox = 25.86 * .75 if mat == "main" else 0
        model.points = [(x / draft_scale + ox, y / draft_scale, z / draft_scale) for x, y, z in pts]
        model.uvs = uv
        model.tris[mat] = f
        yield model
    for i, (yaw, roll) in enumerate(axes):
        cr, sr = cos(radians(roll)), sin(radians(roll))
        cy, sy = cos(radians(yaw)), sin(radians(yaw))
        factor = 1 if i == 0 else .6 / 1.1
        for mat, pts, uv, f in groups[3:]:
            model = Part(f"{mat}_{i}")
            height = 29. if mat == "obelisk_core" else 95.
            for x, y, z in pts:
                # y-up draft already has Minecraft handedness. Apply local roll before the mirrored yaw.
                ax = -9 - (y / draft_scale + height * .165) * factor
                ay = (x + 4) / draft_scale * factor
                az = z / draft_scale * factor
                a, b = ax * cr - ay * sr, ax * sr + ay * cr
                model.points.append((cy * a - sy * az, b, sy * a + cy * az))
            model.uvs = uv
            model.tris[mat] = f
            yield model


def orbits():
    # Three orthogonal planes with eight individually framed segments on each of two tracks.
    # Start from the two circles parallel to XZ. The vertex shader uses the same axis order.
    for i in range(6):
        r = 450 * (.35 if i % 2 == 0 else .4) * .05
        p = Part(f"orbit_{i}", (1, 2, 0)[i // 2])
        for sector in range(8):
            a = radians(22.5 + 45 * sector)
            p.arc("band", 0, r - .105, r + .105, .14, a, radians(44.4), 10)
            for side in (-1, 1):
                p.arc("edge", side * .08, r - .06, r + .06, .026, a, radians(43), 10)
            p.plate("steel", 0, r, a, .29, .34, .41)
            p.plate("ice", 0, r + .18, a, .14, .036, .15)
        yield p


def focuser(x, half):
    k = .5 if half else 1
    p = Part(f"focus_{int(half)}")
    p.arc("graphite", x, 3.06*k, 3.42*k, .48*k)
    p.arc("ice", x, 3.015*k, 3.055*k, .24*k)
    for i in range(12):
        a = tau * i / 12
        for sign in (-1, 1):
            p.arc("silver", x + sign * .29*k, 3.06*k, 3.455*k, .115*k, a, radians(29.4), 5)
        p.arc("steel", x, 3.426*k, 3.49*k, .39*k, a, radians(28.5), 5)
        if i % 3 == 0:
            p.plate("steel", x, 3.55*k, a, .96*k, .45*k, .45*k)
            p.plate("graphite", x, 3.95*k, a, .63*k, .47*k, .27*k)
            p.plate("beacon", x, 4.18*k, a, .52*k, .092*k, .18*k)
    return p


def gate(x):
    p = Part("gate")
    p.arc("graphite", x, 4.54, 4.81, .30, segments=144)
    p.arc("steel", x, 4.81, 4.88, .14, segments=144)
    p.arc("ice", x, 4.48, 4.54, .115, segments=144)
    for i in range(32):
        a = tau * i / 32
        for side in (-1, 1):
            p.arc("edge" if i % 4 else "silver", x + .17*side, 4.57, 4.79, .05,
                  a, radians(11.08), 5)
        if i % 4 == 0:
            p.plate("graphite", x, 4.70, a, .47, .49, .16)
            p.plate("ice", x, 4.96, a, .18, .042, .10)
    # Two opposed double clamps, as seen against the thin ring in the supplied frame.
    for side in (-1, 1):
        for delta in (-12, 12):
            a = radians(90 * side + delta)
            p.plate("graphite", x, 4.82, a, .94, .95, 1.16)
            p.plate("steel", x, 5.29, a, .68, .30, .86)
            p.plate("silver", x, 4.33, a, .68, .19, .91)
            for sign in (-1, 1):
                p.plate("edge", x + .52*sign, 4.83, a, .12, .70, .94)
                p.plate("graphite", x + .62*sign, 4.83, a, .10, .54, .62)
                p.plate("ice", x + .69*sign, 4.84, a, .05, .19, .42)
                p.plate("silver", x, 4.91, a + sign*.124, .72, .61, .12)
                p.plate("steel", x, 5.37, a + sign*.092, .39, .49, .12)
    return p


def fmt(n):
    return f"{n:.7f}".rstrip("0").rstrip(".") or "0"


def save(parts, directory, axes, offsets, scale):
    directory.mkdir(exist_ok=True, parents=True)
    obj = directory / "starfall_spear.obj"
    materials = directory / "starfall_spear.mtl"
    stats, base = [], 1
    with obj.open("w", encoding="ascii", newline="\n") as out:
        out.write("mtllib starfall_spear.mtl\n")
        for p in parts:
            assert len(p.points) == len(p.uvs) > 0
            out.write("o " + p.name + "\n")
            for point in p.points:
                out.write("v " + " ".join(map(fmt, point)) + "\n")
            for u, v in p.uvs:
                out.write(f"vt {u:.8f} {v:.8f}\n")
            for mat, faces in p.tris.items():
                out.write("usemtl " + mat + "\n")
                for tri in faces:
                    out.write("f " + " ".join(f"{j+base}/{j+base}" for j in tri) + "\n")
            bounds = [[round(fn(axis), 5) for axis in zip(*p.points)] for fn in (min, max)]
            stats.append(dict(name=p.name, stage=stage_for(p.name), vertices=len(p.points),
                              triangles=sum(map(len, p.tris.values())), bounds=bounds))
            base += len(p.points)
    with materials.open("w", encoding="ascii", newline="\n") as out:
        for name in UV:
            out.write(f"newmtl {name}\nKd 1 1 1\nmap_Kd ../../../textures/block/multiblock/starfall_spear/{name}.png\n\n")
        for name, rgb in PLATES.items():
            out.write(f"newmtl {name}\nKd {' '.join(map(str, rgb))}\n")
            if name in ("ice", "beacon"):
                out.write("Ke .31 .76 1\n")
            out.write("\n")
    report = dict(source="! Age of Wonder", workshop_id="2660548454", entity="starfall_spear_04_entity",
                  draft_sha256=digest(SEED), obj_sha256=digest(obj), units="local, +X to gate, +Y up, mirrored Z",
                  blocks_per_unit=scale, axes=axes, focus_and_gate=offsets, orbit_periods_seconds=[40,60],
                  inferred_from_picture=dict(focus_radii=[3.42,1.71], gate_radius=4.81, star_radius=5.9),
                  vertices=base - 1, triangles=sum(o["triangles"] for o in stats), parts=stats)
    (directory / "starfall_spear-source.json").write_text(json.dumps(report, indent=2) + "\n", "utf8", newline="\n")
    print(len(stats), "groups", report["vertices"], "vertices", report["triangles"], "triangles", report["obj_sha256"])


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--source", type=Path, help="Read-only check against local 2660548454 definitions")
    ap.add_argument("--output", type=Path, default=TARGET)
    opts = ap.parse_args()
    axes, offsets, scale = layout_values()
    if opts.source is not None:
        check_definition(opts.source, axes, offsets)
    parts = [*recover_parts(axes), *orbits(), focuser(offsets[0], False), focuser(offsets[1], True), gate(offsets[2])]
    save(parts, opts.output, axes, offsets, scale)
