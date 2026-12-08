"""Bake shared rigid parts in hinge coordinates. Texture names reference the orbital block atlas."""
import json
from math import cos, pi, sin
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT / "src/main/resources/assets/gt_shanhai/kinetic/meshes.json"
MATERIALS = ["armor", "beam", "ceramic", "ring_joint", "matrix_side_3", "exchange",
             "shell_frame", "alloy", "heat_sink", "node_hull", "phase_crystal_north"]
RING_WIDTHS = dict(causal=.042, compute=.035, expansion=.043, gyro=.095)
FACES = [(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]


def solid(out, low, high, material, light=0, transform=None):
    corners = []
    for i in range(8):
        p = [(high if i & bit else low)[axis] for axis, bit in enumerate((4,2,1))]
        if transform:
            p = transform(*p)
        corners.append([round(x, 7) for x in p])
    out.append(dict(corners=corners, material=MATERIALS.index(material), light=light))


def ring(kind, lod):
    w = RING_WIDTHS[kind]
    count = (dict(causal=64, compute=88, expansion=96, gyro=32)[kind] >> lod)
    # Chord sag must stay within the certified annulus, including the coarsest LOD.
    count = max(count, 24 if kind == "gyro" else 48)
    result = []
    for i in range(count):
        def arc(r, y, t):
            a = (i+t) * 2*pi/count
            return (r*cos(a), y, r*sin(a))

        def rail(r1, r2, y1, y2, begin, end, mat, glow=0, *, inner_bevel=0, outer_bevel=0):
            inside, outside = 1 + r1*w, 1 + r2*w

            def section(r, y, t):
                if y == y2:
                    r += w * (inner_bevel if r == inside else -outer_bevel)
                return arc(r, y, t)

            solid(result, (inside, y1, begin), (outside, y2, end), mat, glow, section)

        if kind == "gyro":
            rail(-.71, .64, -.65, .18, 0, 1, "node_hull")
            rail(-.91, -.71, -.50, .18, 0, 1, "alloy")
            rail(.64, .96, -.53, .18, 0, 1, "ring_joint", outer_bevel=.10)
            rail(-.83, .88, .18, .70, .04, .96, "node_hull", outer_bevel=.10)
            if i % 4 == 0:
                rail(-.50, .20, .70, .91, .13, .51, "phase_crystal_north", .46)
            if lod == 0:
                rail(.64, .90, -.77, -.53, .12, .87, "shell_frame")
            continue

        # Continuous walls carry each ring's cross-section through the coarse LOD.
        rail(-.70, .65, -.65, .18, 0, 1, "beam")
        if kind == "causal":
            rail(-.93, -.70, -.53, .18, 0, 1, "ceramic")
            rail(.65, .96, -.48, .18, 0, 1, "alloy")
            rail(-.86, .89, .18, .72, .04, .96, "ceramic", inner_bevel=.10, outer_bevel=.16)
            if i % 4 == 0:
                rail(-.66, -.23, .72, .94, .13, .43, "phase_crystal_north", .40)
            if lod == 0:
                rail(.65, .91, -.72, -.48, .11, .78, "ring_joint")
        elif kind == "compute":
            if lod == 0:
                rail(-.94, -.70, -.53, .18, .04, .38, "matrix_side_3", .28)
                rail(-.94, -.70, -.53, .18, .54, .94, "matrix_side_3", .28)
            else:
                rail(-.94, -.70, -.53, .18, 0, 1, "matrix_side_3", .28)
            rail(.65, .98, -.58, .18, 0, 1, "alloy")
            rail(-.86, .88, .18, .63, .04, .96, "heat_sink", outer_bevel=.15)
            if i % 4 == 0:
                rail(-.41, .29, .63, .92, .11, .82, "alloy")
            if lod == 0 and i % 2 == 0:
                rail(.65, .98, -.82, -.58, .06, .48, "ring_joint")
        else:
            rail(-.91, -.70, -.50, .18, 0, 1, "shell_frame")
            rail(.65, .99, -.82, .18, 0, 1, "armor", outer_bevel=.13)
            rail(-.87, .86, .18, .66, .04, .96, "alloy", outer_bevel=.19)
            if i % 4 == 0:
                rail(.07, .65, .66, .95, .12, .79, "exchange", .56)
            if lod == 0:
                rail(.66, .90, -.95, -.82, .15, .68, "ring_joint")
    return result


def panel(wing, lod):
    out = []

    def part(low, high, material, light=0):
        solid(out, low, high, material, light)

    part((0, -.49, -.48), (.09, .46, .48), "ring_joint")
    for near, far in ((-.50, -.36), (.36, .50)):
        part((.09, -.46, near), (.96, .03, far), "shell_frame")
    count = (4, 3, 2)[lod] if wing else (6, 4, 2)[lod]
    width = .82/count
    # Keep the gold exchange tiles inset between the solid metal rails.
    for i in range(count):
        x = .105 + width*i
        part((x, -.075, -.35), (x + width*.93, .34, .35), "exchange", .65)
        if lod < 2:
            part((x + width*.30, .34, -.35), (x + width*.50, .44, .35), "alloy")
    part((.96, -.44, -.45), (1, .02, .45), "armor")
    for z in (-.43, .27):
        part((.87, -.45, z), (.95, -.08, z+.16), "ring_joint")
    part((.12, -.50, -.075), (.96, -.08, .075), "heat_sink")
    return out


def core(lod):
    out = []
    # Faceted spherical core, one closed wedge per meridian/latitude cell.
    n = (16,12,8)[lod]
    for i in range(n):
        for j in range(n//2):
            def point(r, v, u):
                a = (i+u)*2*pi/n
                b = ((j+v)/(n//2)-.5)*pi
                return (r*cos(b)*cos(a),r*sin(b),r*cos(b)*sin(a))
            solid(out,(0,0,0),(1,1,1),"phase_crystal_north",1,point)
            out[-1]["faces"] = 2
    return out


def bake():
    meshes = {}
    for name in ("causal","compute","expansion","gyro","panel","wing","core","bearing","base"):
        levels = []
        for lod in range(3):
            if name in ("panel","wing"):
                parts = panel(name=="wing",lod)
            elif name == "core":
                parts = core(lod)
            elif name in ("base","bearing"):
                parts = []
                solid(parts,(-.5,-.5,-.5),(.5,.5,.5),"ring_joint" if name=="bearing" else "shell_frame")
            else:
                parts = ring(name,lod)
            # Remove completely shared internal faces from adjacent beams before upload.
            faces = {}
            for part in parts:
                mask = part.setdefault("faces",63)
                for i, face in enumerate(FACES):
                    if not (mask >> i & 1):
                        continue
                    key = tuple(sorted(tuple(part["corners"][j]) for j in face))
                    if key in faces:
                        other, f = faces.pop(key)
                        other["faces"] &= ~(1<<f)
                        part["faces"] &= ~(1<<i)
                    else:
                        faces[key] = part, i
            levels.append(parts)
        meshes[name] = levels
    DEST.parent.mkdir(parents=True,exist_ok=True)
    DEST.write_text(json.dumps(dict(materials=MATERIALS, meshes=meshes),separators=(",",":"))+"\n")


if __name__ == "__main__":
    bake()
