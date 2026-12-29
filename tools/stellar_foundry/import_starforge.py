"""Import the Star Wars: Dawn of the Kuat starforge into Forge OBJ resources.

The source is the local Stellaris workshop download (item 2461014769).  The
converter keeps the source mesh topology and UVs, mirrors the Clausewitz Z axis
into Minecraft, and writes a normalised OBJ plus all three original material maps.
"""
from __future__ import annotations

import argparse
from pathlib import Path
import hashlib
import json
import math
import struct
import xml.etree.ElementTree as ET

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_OUTPUT = ROOT / "src/main/resources/assets/gt_shanhai"
SOURCE_ASSET = "gfx/models/planets/starforge/starforge.mesh"
SOURCE_DIFFUSE = "gfx/models/planets/starforge/SE_Starforge_Diff.dds"
SOURCE_NORMAL = "gfx/models/planets/starforge/SE_Starforge_Norm.dds"
SOURCE_SPECULAR = "gfx/models/planets/starforge/SE_Starforge_Spec.dds"


def _string(data: bytes, offset: int, length: int) -> tuple[str, int]:
    value = data[offset:offset + length]
    if value.endswith(b"\0"):
        value = value[:-1]
    return value.decode("latin-1"), offset + length


def _values(data: bytes, offset: int) -> tuple[list[float | int | str], int]:
    kind = data[offset:offset + 1]
    count = struct.unpack_from("<i", data, offset + 1)[0]
    offset += 5
    if kind == b"i":
        size = 4 * count
        return list(struct.unpack_from(f"<{count}i", data, offset)), offset + size
    if kind == b"f":
        size = 4 * count
        return list(struct.unpack_from(f"<{count}f", data, offset)), offset + size
    if kind == b"s":
        length = struct.unpack_from("<i", data, offset)[0]
        return [_string(data, offset + 4, length)[0]], offset + 4 + length
    raise ValueError(f"unsupported Clausewitz property type {kind!r}")


def read_mesh(path: Path) -> ET.Element:
    data = path.read_bytes()
    if data[:4] != b"@@b@":
        raise ValueError(f"{path} is not a Clausewitz binary mesh")
    root = ET.Element("File")
    stack = [root]
    depth = 0
    offset = 4
    while offset < len(data):
        marker = data[offset:offset + 1]
        if marker == b"[":
            level = 0
            while data[offset:offset + 1] == b"[":
                level += 1
                offset += 1
            end = data.index(0, offset)
            name = data[offset:end].decode("latin-1")
            offset = end + 1
            if level <= depth:
                stack = stack[:level]
            parent = stack[-1]
            node = ET.SubElement(parent, name)
            stack.append(node)
            depth = level
        elif marker == b"!":
            offset += 1
            length = data[offset]
            offset += 1
            name, offset = _string(data, offset, length)
            values, offset = _values(data, offset)
            stack[-1].set(name, json.dumps(values, separators=(",", ":")))
        else:
            raise ValueError(f"unknown Clausewitz mesh marker at byte {offset}")
    return root


def array(node: ET.Element, name: str) -> list[float | int]:
    return json.loads(node.get(name, "[]"))


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def export(source: Path, output: Path) -> dict:
    mesh_path = source / SOURCE_ASSET
    diffuse_path = source / SOURCE_DIFFUSE
    normal_path = source / SOURCE_NORMAL
    specular_path = source / SOURCE_SPECULAR
    root = read_mesh(mesh_path)
    mesh = root.find("./object/HullShape/mesh")
    if mesh is None:
        raise ValueError("starforge.mesh has no HullShape mesh")
    positions = array(mesh, "p")
    uvs = array(mesh, "u0")
    triangles = array(mesh, "tri")
    if len(positions) % 3 or len(uvs) % 2 or len(triangles) % 3:
        raise ValueError("starforge mesh arrays are not aligned")

    vertices = []
    texcoords = []
    faces = []
    bounds = [[float("inf")] * 3, [float("-inf")] * 3]

    def add_vertex(index: int, uv: tuple[float, float]) -> int:
        # Clausewitz is Y-up left-handed.  Minecraft OBJ keeps Y-up and uses the
        # opposite Z handedness.  OBJ V is flipped when the sprite is baked.
        x = float(positions[index * 3])
        y = float(positions[index * 3 + 1])
        z = -float(positions[index * 3 + 2])
        vertices.append((x, y, z))
        bounds[0][0] = min(bounds[0][0], x)
        bounds[0][1] = min(bounds[0][1], y)
        bounds[0][2] = min(bounds[0][2], z)
        bounds[1][0] = max(bounds[1][0], x)
        bounds[1][1] = max(bounds[1][1], y)
        bounds[1][2] = max(bounds[1][2], z)
        texcoords.append((uv[0] % 1.0, 1.0 - (uv[1] % 1.0)))
        return len(vertices)

    for start in range(0, len(triangles), 3):
        indices = [int(v) for v in triangles[start:start + 3]]
        raw = [tuple(float(v) for v in uvs[index * 2:index * 2 + 2]) for index in indices]
        adjusted = [list(v) for v in raw]
        for axis in (0, 1):
            if max(v[axis] for v in adjusted) - min(v[axis] for v in adjusted) > 0.5:
                for value in adjusted:
                    if value[axis] < 0.5:
                        value[axis] += 1.0
        face = []
        for index, uv in zip(indices, adjusted):
            face.append((add_vertex(index, (uv[0], uv[1])), len(texcoords)))
        faces.append(face)

    obj_dir = output / "models/obj/stellar_foundry"
    block_dir = output / "models/block/stellar_foundry"
    texture_dir = output / "textures/block/multiblock/stellar_foundry"
    obj_dir.mkdir(parents=True, exist_ok=True)
    block_dir.mkdir(parents=True, exist_ok=True)
    texture_dir.mkdir(parents=True, exist_ok=True)

    obj = ["mtllib starforge.mtl", "o starforge"]
    obj.extend(f"v {x:.6f} {y:.6f} {z:.6f}" for x, y, z in vertices)
    obj.extend(f"vt {u:.8f} {v:.8f}" for u, v in texcoords)
    for face in faces:
        obj.append("f " + " ".join(f"{vertex}/{tex}" for vertex, tex in face))
    (obj_dir / "starforge.obj").write_text("\n".join(obj) + "\n", encoding="utf-8")
    (obj_dir / "starforge.mtl").write_text(
        "newmtl starforge\nKd 1.000000 1.000000 1.000000\n"
        "Ka 1.000000 1.000000 1.000000\nmap_Kd #starforge\n"
        "forge_TintIndex -1\n", encoding="utf-8")
    (block_dir / "starforge.json").write_text(json.dumps({
        "parent": "minecraft:block/block",
        "ambientocclusion": False,
        "loader": "forge:obj",
        "model": "gt_shanhai:models/obj/stellar_foundry/starforge.obj",
        "flip_v": True,
        "automatic_culling": False,
        "emissive_ambient": True,
        "textures": {"particle": "#starforge", "starforge":
                      "gt_shanhai:block/multiblock/stellar_foundry/starforge_diffuse"}
    }, indent=2) + "\n", encoding="utf-8")
    Image.open(diffuse_path).convert("RGBA").save(texture_dir / "starforge_diffuse.png")
    Image.open(normal_path).convert("RGBA").save(texture_dir / "starforge_normal.png")
    Image.open(specular_path).convert("RGBA").save(texture_dir / "starforge_specular.png")

    return {
        "source": "Star Wars: Dawn of the Kuat",
        "workshop_id": "2461014769",
        "mesh_sha256": digest(mesh_path),
        "diffuse_sha256": digest(diffuse_path),
        "normal_sha256": digest(normal_path),
        "specular_sha256": digest(specular_path),
        "vertices": len(vertices),
        "triangles": len(faces),
        "bounds_minecraft": bounds,
        "textures": {
            "diffuse": "gt_shanhai:block/multiblock/stellar_foundry/starforge_diffuse",
            "normal": "gt_shanhai:block/multiblock/stellar_foundry/starforge_normal",
            "specular": "gt_shanhai:block/multiblock/stellar_foundry/starforge_specular"
        }
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="local workshop item 2461014769")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()
    report = export(args.source, args.output)
    report_path = args.output / "models/obj/stellar_foundry/starforge-source.json"
    report_path.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
