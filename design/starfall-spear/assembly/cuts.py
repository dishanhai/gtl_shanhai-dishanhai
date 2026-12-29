"""Export the assembled Starfall OBJ as four construction increments and individual modules.

Run with Python 3.10+ from any directory. Blender can call cut_map(MODEL) directly.
All meshes retain the star origin, source units, Y up and the original object names.
Only the OBJ indices change when a subset is written. No clipping, cap generation,
vertex welding, material conversion or coordinate rounding occurs during export.
"""
import argparse
import hashlib
import json
import math
import os
import shutil
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
MODEL = ROOT / "src/main/resources/assets/gt_shanhai/models/obj/starfall_spear/starfall_spear.obj"
OUTPUT = ROOT / "build/ss29/cuts"
STAGES = {
    1: ("stator", *(f"orbit_{i}" for i in range(6))),
    2: tuple(f"obelisk_{kind}_{i}" for i in range(7) for kind in ("core", "hull")),
    3: ("barrel_top", "barrel_bottom"),
    4: ("focus_0", "focus_1", "gate"),
}
STAGE_BY_PART = {part: stage for stage, parts in STAGES.items() for part in parts}


def stage_for(part: str) -> int:
    """One-based construction increment for an OBJ object."""
    return STAGE_BY_PART[part]


def require(ok, message):
    if not ok:
        raise ValueError(message)


class Mesh:
    """The assembler writes one position and one UV per index, including UV seams."""

    def __init__(self, path):
        self.path = Path(path)
        raw = self.path.read_bytes()
        self.digest = hashlib.sha256(raw).hexdigest()
        self.positions, self.uvs, self.objects = [], [], {}
        self.library = None
        part = mat = None
        for number, row in enumerate(raw.decode("utf-8-sig").splitlines(), 1):
            words = row.partition("#")[0].split()
            if not words:
                continue
            key, *args = words
            if key == "mtllib":
                self.library, = args
            elif key == "o":
                part, = args
                require(part not in self.objects, f"Duplicate object {part}")
                self.objects[part] = []
                mat = None
                base = len(self.positions)
            elif key == "usemtl":
                mat, = args
            elif key in ("v", "vt"):
                require(part and len(args) == (3 if key == "v" else 2) and all(map(math.isfinite, map(float, args))),
                        f"Invalid {key} at line {number}")
                (self.positions if key == "v" else self.uvs).append(" ".join(args))
            elif key == "f":
                require(part and mat and len(args) == 3, f"Invalid face at line {number}")
                indices = []
                for token in args:
                    i, t = map(int, token.split("/"))
                    require(base < i == t <= min(len(self.positions), len(self.uvs)),
                            f"Foreign or unmatched position/UV index at line {number}")
                    indices.append(i - 1)
                self.objects[part].append((mat, tuple(indices)))
            else:
                raise ValueError(f"Unsupported OBJ field {key} at line {number}")
        require(self.library and len(self.positions) == len(self.uvs), f"Incomplete OBJ {path}")

    def keys(self, part, faces):
        for i in faces:
            mat, tri = self.objects[part][i]
            # Corner order matters. A winding change must not compare equal.
            yield part, mat, tuple((self.positions[v], self.uvs[v]) for v in tri)


def islands(faces, xyz):
    """Connect shared physical edges across UV seams without editing the original indices."""
    parents = list(range(len(faces)))

    def root(i):
        while i != parents[i]:
            parents[i] = parents[parents[i]]
            i = parents[i]
        return i

    edges = {}
    for i, (_, tri) in enumerate(faces):
        a, b, c = (xyz[v] for v in tri)
        for u, v in ((a, b), (b, c), (c, a)):
            edge = (u, v) if u < v else (v, u)
            other = edges.setdefault(edge, i)
            parents[root(i)] = root(other)
    groups = defaultdict(list)
    for i in range(len(faces)):
        groups[root(i)].append(i)
    return groups.values()


def module(part, material, count, center, extent):
    """Assign whole islands to their physical fittings, in the generator's local axes."""
    x, y, z = center
    if part == "stator":
        return "front" if x > 0 else "rear"
    if part.startswith("barrel_"):
        if count > 80:
            return "spine"
        left, right = extent
        third = min(2, int(3 * (x - left) / (right - left)))
        # The lower panel mirrors its partner, including the two rows of rods.
        side = "a" if (z > 0) == (part == "barrel_top") else "b"
        return "rods_" + ("root", "middle", "tip")[third] + "_" + side
    if part.startswith("orbit_"):
        # Match the zx, xy, yz axes used by the vertex shader.
        u, v = ((z, x), (x, y), (y, z))[int(part[-1]) // 2]
        return f"sector_{int(math.degrees(math.atan2(v, u)) % 360 // 45):02d}"
    if count >= 768:
        return "ring_" + material
    angle = math.degrees(math.atan2(z, y))
    if part.startswith("focus_"):
        if count == 12:
            return f"beacon_{round(angle / 90) % 4:02d}"
        return f"trim_{round(angle / 30) % 12:02d}"
    # Each gate sector starts with a silver pair at a multiple of 45 degrees,
    # followed by three pairs of edge plates. The four clamp clusters sit at ±90° ±12°.
    slot = round(angle / 11.25) % 32
    if count == 44 or abs(angle - round(angle / 45) * 45) < 0.1:
        return f"sector_{slot // 4:02d}"
    angles = (-102, -78, 78, 102)
    nearest = min(range(4), key=lambda k: abs(angle - angles[k]))
    require(abs(angle - angles[nearest]) < 8, f"Unexpected gate fitting near {angle}°")
    return f"clamp_{nearest:02d}"


def assembly_order(label):
    # Keep the load-bearing body first, then fit outwards from the star.
    sequence = ("spine", "rods_root", "rods_middle", "rods_tip", "ring_graphite",
                "ring_steel", "ring_ice", "sector", "trim", "beacon", "clamp")
    return next((i for i, prefix in enumerate(sequence) if label.startswith(prefix)), 0), label


def partition(mesh):
    require(mesh.objects.keys() == STAGE_BY_PART.keys(), "Expected the complete assembled model")
    xyz = [tuple(map(float, p.split())) for p in mesh.positions]
    mapping = {}
    for part, faces in mesh.objects.items():
        if part.startswith("obelisk_"):
            # The entire cap or shaft is already one sealed module.
            mapping[part] = {part: list(range(len(faces)))}
            continue
        xs = [xyz[v][0] for _, tri in faces for v in tri]
        extent = min(xs), max(xs)
        pieces = defaultdict(list)
        for ids in islands(faces, xyz):
            materials = {faces[i][0] for i in ids}
            require(len(materials) == 1, f"Mixed surface island in {part}")
            vertices = {v for i in ids for v in faces[i][1]}
            center = tuple((min(axis) + max(axis)) / 2 for axis in zip(*(xyz[v] for v in vertices)))
            label = module(part, materials.pop(), len(ids), center, extent)
            pieces[label].extend(ids)
        mapping[part] = {f"{part}_{key}": sorted(pieces[key]) for key in sorted(pieces, key=assembly_order)}
        sizes = Counter(map(len, pieces.values()))
        if part == "stator":
            valid = sizes == {864: 2}
        elif part.startswith("orbit_"):
            valid = sizes == {276: 8}
        elif part.startswith("barrel_"):
            spine = 600 if part == "barrel_bottom" else 612
            valid = len(pieces) == 7 and len(pieces["spine"]) == spine and len(faces) == spine + 25 * 80
        elif part.startswith("focus_"):
            valid = sizes == {768: 2, 132: 12, 36: 4}
        else:
            valid = sizes == {1152: 3, 376: 8, 156: 4}
        require(valid, f"Check the local assembly of {part}: {sizes}")
    for part, pieces in mapping.items():
        require(sorted(i for ids in pieces.values() for i in ids) == list(range(len(mesh.objects[part]))),
                f"Missing or repeated face in {part}")
    return mapping


def cut_map(obj: Path) -> dict[str, dict[str, list[int]]]:
    """Map original OBJ object -> unique module name -> zero-based local triangle indices."""
    return partition(Mesh(obj))


def relative(path, base):
    return Path(os.path.relpath(path, base)).as_posix()


def materials(mesh, output):
    require(mesh.library == mesh.path.with_suffix(".mtl").name, "Expected the sibling MTL")
    source = mesh.path.with_suffix(".mtl")
    target = output / source.name
    rows, names, textures = [], set(), {}
    allowed = (source.parent / "../../../textures/block/multiblock/starfall_spear").resolve()
    for row in source.read_text("utf8").splitlines():
        if row.startswith("newmtl "):
            names.add(row.split()[1])
        if row.startswith("map_Kd "):
            png = (source.parent / row.split(maxsplit=1)[1]).resolve()
            require(png.parent == allowed and png.suffix.lower() == ".png" and png.is_file(),
                    f"Expected a Starfall Spear texture, got {png.name}")
            destination = output / "textures" / png.name
            destination.parent.mkdir(exist_ok=True)
            shutil.copyfile(png, destination)
            data = png.read_bytes()
            require(data == destination.read_bytes(), f"Texture mismatch for {png.name}")
            row = "map_Kd " + relative(destination, output)
            textures[relative(destination, output)] = hashlib.sha256(data).hexdigest()
        rows.append(row)
    used = {mat for faces in mesh.objects.values() for mat, _ in faces}
    require(used <= names and len(textures) == 4, "Incomplete material library")
    target.write_text("\n".join(rows) + "\n", "utf8", newline="\n")
    return target, textures


def write_obj(path, library, mesh, selection):
    path.parent.mkdir(parents=True, exist_ok=True)
    offset = 1
    with path.open("w", encoding="utf8", newline="\n") as out:
        out.write("mtllib " + relative(library, path.parent) + "\n")
        for part, ids in selection.items():
            out.write(f"o {part}\n")
            faces = mesh.objects[part]
            vertices = sorted({v for i in ids for v in faces[i][1]})
            remap = {v: f"{n}/{n}" for n, v in enumerate(vertices, offset)}
            offset += len(vertices)
            for v in vertices:
                out.write(f"v {mesh.positions[v]}\n")
            for v in vertices:
                out.write(f"vt {mesh.uvs[v]}\n")
            previous = None
            for i in ids:
                mat, tri = faces[i]
                if previous != mat:
                    out.write(f"usemtl {mat}\n")
                    previous = mat
                out.write("f " + " ".join(remap[v] for v in tri) + "\n")


def face_ranges(ids):
    runs = []
    for n in ids:
        if runs and runs[-1][1] == n:
            runs[-1][1] += 1
        else:
            runs.append([n, n+1])
    return runs


def verify(mesh, output):
    """Read the portable export back and compare both partitions to the source as oriented multisets."""
    manifest = json.loads((output / "manifest.json").read_text("utf8"))
    require(mesh.digest == manifest["source_sha256"], "The source changed after cutting")
    library = output / manifest["mtl"]
    require(hashlib.sha256(library.read_bytes()).hexdigest() == manifest["mtl_sha256"], "Changed MTL")
    for texture, digest in manifest["textures"].items():
        require(hashlib.sha256((output / texture).read_bytes()).hexdigest() == digest, texture)
    for row in library.read_text("utf8").splitlines():
        if row.startswith("map_Kd "):
            require(row.split(maxsplit=1)[1] in manifest["textures"], f"Unresolved texture: {row}")
    expected = partition(mesh)
    modules = {piece: (part, face_ranges(ids)) for part, cuts in expected.items() for piece, ids in cuts.items()}
    require(len(manifest["increments"]) == len(STAGES), "Wrong increment count")
    require(len(manifest["pieces"]) == len(modules), "Wrong module count")
    listed = {entry["file"] for category in ("increments", "pieces") for entry in manifest[category]}
    require({path.relative_to(output).as_posix() for path in output.rglob("*.obj")} == listed,
            "Extra or missing OBJ files. Export into a fresh output directory.")
    for category in ("increments", "pieces"):
        remaining = Counter(key for part, faces in mesh.objects.items() for key in mesh.keys(part, range(len(faces))))
        for entry in manifest[category]:
            obj = Mesh(output / entry["file"])
            require((obj.path.parent / obj.library).resolve() == library.resolve(), f"Bad MTL in {obj.path}")
            require(sum(map(len, obj.objects.values())) == entry["triangles"], f"Bad triangle count in {obj.path}")
            if category == "pieces":
                require(modules.pop(entry["piece"]) == (entry["part"], entry["face_ranges"]),
                        f"Wrong module assignment in {obj.path}")
                require(list(obj.objects) == [entry["part"]], f"Wrong object in {obj.path}")
            else:
                require(list(obj.objects) == entry["parts"] and set(obj.objects) == set(STAGES[entry["stage"]]),
                        f"Wrong stage objects in {obj.path}")
            for part, faces in obj.objects.items():
                require(stage_for(part) == entry["stage"], f"Wrong stage in {obj.path}")
                indices = range(len(faces))
                if category == "pieces":
                    indices = [n for a, b in entry["face_ranges"] for n in range(a, b)]
                actual = list(obj.keys(part, range(len(faces))))
                require(actual == list(mesh.keys(part, indices)), f"Changed order, winding or UV in {obj.path}")
                remaining.subtract(actual)
        require(not any(remaining.values()), f"The {category} do not reconstruct the source")
    return manifest


def export(obj: Path, output: Path):
    mesh = Mesh(obj)
    mapping = partition(mesh)
    output.mkdir(parents=True, exist_ok=True)
    require(output.resolve() != obj.parent.resolve(), "Use a separate output directory")
    library, textures = materials(mesh, output)
    manifest = dict(source=obj.name, source_sha256=mesh.digest, mtl=library.name,
                    mtl_sha256=hashlib.sha256(library.read_bytes()).hexdigest(), textures=textures,
                    origin="star", units="source U, +Y up, +X toward the gate",
                    face_ranges="0-based [start,end) within the source o, independent of usemtl",
                    increments=[], pieces=[])
    for stage in STAGES:
        selection = {part: range(len(faces)) for part, faces in mesh.objects.items() if stage_for(part) == stage}
        path = output / f"stage_{stage:02d}_delta.obj"
        write_obj(path, library, mesh, selection)
        manifest["increments"].append(dict(stage=stage, file=path.name, parts=list(selection),
                                           triangles=sum(map(len, selection.values()))))
        number = 0
        for part in STAGES[stage]:
            for piece, ids in mapping[part].items():
                number += 1
                tag = f"{stage:02d}_{number:03d}"
                path = output / "pieces" / f"{stage:02d}" / f"{tag}_{piece}.obj"
                write_obj(path, library, mesh, {part: ids})
                manifest["pieces"].append(dict(stage=stage, number=number, id=tag, part=part, piece=piece,
                                               file=relative(path, output), triangles=len(ids), face_ranges=face_ranges(ids)))
    (output / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", "utf8", newline="\n")
    return verify(Mesh(obj), output)


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--obj", type=Path, default=MODEL)
    args.add_argument("--output", type=Path, default=OUTPUT)
    args.add_argument("--verify-only", action="store_true")
    opts = args.parse_args()
    data = verify(Mesh(opts.obj), opts.output) if opts.verify_only else export(opts.obj, opts.output)
    print(data["source_sha256"])
    for step in data["increments"]:
        stage = step["stage"]
        print("Stage", stage, "pieces", sum(p["stage"] == stage for p in data["pieces"]),
              "triangles", step["triangles"])
    print("Verified both reconstructions including corner order, UV and material.")
