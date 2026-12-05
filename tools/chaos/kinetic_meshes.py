"""Bake shared rigid parts in hinge coordinates. Texture names reference the orbital block atlas."""
import json
from math import cos, pi, sin
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT / "src/main/resources/assets/gt_shanhai/kinetic/meshes.json"
MATERIALS = ["armor", "beam", "ceramic", "ring_joint", "matrix_side_0", "exchange",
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

        def rail(r1, r2, y1, y2, begin, end, mat, glow=0):
            solid(result, (1+r1*w, y1, begin), (1+r2*w, y2, end), mat, glow, arc)

        rail(-.76,.69,-.78,.26,0,1,"beam")
        if i % 4 == 0:
            rail(-.94,-.76,-.74,.26,.12,.88,"ring_joint")
        armor = {"causal":"ceramic","compute":"heat_sink","expansion":"armor","gyro":"node_hull"}[kind]
        rail(-.87,.98,.26,.78,.045,.955,armor)
        rail(.69,1,-.83,.26,.06,.91,"ring_joint" if i%4==0 else "alloy")
        if lod < 2 or i % 2 == 0:
            rail(-.42,.40,.78,1,.12,.34 if kind != "compute" else .81,
                 "matrix_side_0" if kind == "compute" else "exchange", .85)
        if lod == 0:
            rail(-.86,-.76,-.63,.23,.12,.86,"exchange",.55)
            rail(-.4,.49,-1,-.78,.08,.23,"ring_joint")
            rail(-.3,.37,.78,.92,.86,.955,"alloy")
    return result


def panel(wing, lod):
    out = []
    def part(a,b,mat,light=0):
        solid(out,a,b,mat,light)
    # Hinge spindle, twin rails and tiled exchange lamellae; the back remains readable edge-on.
    part((0,-.49,-.48),(.09,.46,.48),"ring_joint")
    for z in [-.5,.38]:
        part((.09,-.44,z),(.99,.03,z+.12),"shell_frame")
    count = (6,4,2)[lod] if not wing else (4,3,2)[lod]
    for i in range(count):
        x = .10 + .88*i/count
        width = .88/count
        part((x,-.08,-.46),(x+width*.98,.36,.46),"exchange",.65)
        if lod < 2:
            part((x+.008,.36,-.46),(x+.025,.47,.46),"alloy")
    part((.96,-.44,-.38),(1,-.08,.38),"beam")
    for z in (-.43,.27):
        part((.87,-.45,z),(.95,-.08,z+.16),"ring_joint")
    part((.12,-.50,-.075),(.96,-.08,.075),"heat_sink")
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

