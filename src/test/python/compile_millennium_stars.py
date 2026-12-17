"""Voxelise MillenniumMeshExport, then verify and compile the Builder MCP save for GTBSS."""

import argparse
import csv
import hashlib
import json
from collections import Counter
from pathlib import Path

import nbtlib as nbt
import numpy as np
from scipy.ndimage import label

ID = "millennium_stars"
BLOCKS = {symbol: "gt_shanhai:millennium_" + name for symbol, name in zip(
    "BCDEFGHIJNP~",
    "armor rim reflector signal joint lattice core corona dock fuel_hatch transmitter stars".split(), strict=True)}
BLOCKS.update(K="gtceu:iv_input_bus", L="gtceu:uev_energy_output_hatch", M="gtceu:iv_output_bus",
              O="gtceu:iv_output_hatch", Q="gtceu:iv_input_hatch")
PANEL = ("KLM", "N~O", "PQP")


def grid(points, pad):
    low = np.floor(points.min(axis=0) - pad).astype(int)
    high = np.ceil(points.max(axis=0) + pad).astype(int)
    return np.indices(high - low + 1).reshape(3, -1).T + low


def panel(row):
    thickness, normal, vertices = row[0], row[1:4], row[4:].reshape(-1, 3)
    center = normal * np.dot(vertices[0], normal)
    points = grid(np.vstack((vertices, vertices - normal * thickness)), 0)
    depth = (center - points) @ normal
    points = points[(depth >= 0) & (depth <= thickness)]
    edges = np.cross(normal, np.roll(vertices, -1, axis=0) - vertices)
    edges /= np.linalg.norm(edges, axis=1)[:, None]
    inset = (points @ edges.T - (vertices * edges).sum(axis=1)).min(axis=1)
    points, inset = points[inset >= 0], inset[inset >= 0]
    depth = (center - points) @ normal
    radial = np.linalg.norm(vertices[0] - center)
    u = (vertices[0] - center) / radial
    x, y = (points - center) @ u, (points - center) @ np.cross(normal, u)
    hub = len(vertices) == 5
    material = np.full(len(points), "F" if hub else "B")
    material[inset < max(.72, .1 * radial)] = "C"
    inside = depth >= thickness * .54
    if not hub:
        material[inside] = "D"
    # Keep two separate short light bars even on the innermost plates.
    for sign in (-1, 1):
        target = sign * radial * .32
        distance = np.hypot(x, y - target)
        lamps = (np.abs(x) < max(.64, radial * .18)) & (np.abs(y - target) < .52) & (depth < .96)
        if not lamps.any():
            lamps[np.argmin(distance + depth)] = True
        material[lamps] = "E"
    if hub:
        d = np.hypot(x, y)
        material[(d < .25 * radial) & (depth < 1.05)] = "E"
        material[d < max(.64, .11 * radial)] = "G"

    # A beveled corner can round to a detached voxel. Keep the connected plate.
    local = points - points.min(axis=0)
    mask = np.zeros(local.max(axis=0) + 1, dtype=bool)
    mask[tuple(local.T)] = True
    parts, count = label(mask)
    if count > 1:
        keep = parts[tuple(local.T)] == 1 + np.argmax(np.bincount(parts.ravel())[1:])
        if not keep.mean() > .95:
            raise ValueError("fragmented plate")
        points, material = points[keep], material[keep]
    if "E" not in material or not hub and "D" not in material:
        raise ValueError("missing plate face")
    return {tuple(p): s for p, s in zip(points.tolist(), material.tolist(), strict=True)}


def dock(offset):
    # Small fixed, stepped octagonal frame, outside the swept volume of all plates.
    result = {}
    for depth, limit in enumerate((3, 4, 6, 6, 5, 3)):
        for y in range(-limit, limit + 1):
            for z in range(-limit, limit + 1):
                if abs(y) + abs(z) > limit + 2:
                    continue
                if depth == 2 and abs(y) + abs(z) > 4 and min(abs(y), abs(z)) != 0:
                    continue
                if depth == 3 and 4 < abs(y) + abs(z) < 7 and min(abs(y), abs(z)) != 0:
                    continue
                result[offset - depth, y, z] = "J"
    # Looking at the east face, world south (+Z) is on the viewer's left.
    for y, line in zip((1, 0, -1), PANEL, strict=True):
        for z, symbol in zip((1, 0, -1), line, strict=True):
            result[offset, y, z] = symbol
    return result


def rasterize(mesh):
    cells, cage, counts = {}, {}, []
    with mesh.open(encoding="utf-8", newline="") as source:
        for kind, *fields in csv.reader(source):
            row = np.array(fields, dtype=float)
            if kind == "core":
                radius, offset = row[0], int(row[1])
            elif kind == "layer":
                counts.append(0)
            elif kind == "tile":
                tile = panel(row)
                if not cells.keys().isdisjoint(tile):
                    raise ValueError("overlapping plates")
                counts[-1] += len(tile)
                cells.update(tile)
            elif kind == "strut":
                a, b = row.reshape(2, 3)
                points = grid(row.reshape(2, 3), 1)
                t = np.clip((points - a) @ (b - a) / np.dot(b - a, b - a), 0, 1)
                distance = np.linalg.norm(points - a - t[:, None] * (b - a), axis=1)
                for p in points[distance <= .83].tolist():
                    cage[tuple(p)] = "G"
                cage[tuple(np.rint(a).astype(int))] = "I"
                cage[tuple(np.rint(b).astype(int))] = "I"
            else:
                raise ValueError(kind)
    cells.update(cage)
    for p in grid(np.zeros((1, 3)), radius).tolist():
        d = np.linalg.norm(p)
        if radius - 1.5 <= d <= radius + .3:
            cells[tuple(p)] = "H" if d < radius - .45 or sum(p) % 4 == 0 else "I"
    fixed = dock(offset)
    if not cells.keys().isdisjoint(fixed):
        raise ValueError("dock overlaps a plate")
    low = np.min(list(cells), axis=0)
    center = tuple(map(int, -low))
    move = lambda p: tuple(int(x - v) for x, v in zip(p, low, strict=True))
    print("Plate blocks", counts, "cage", len(cage), "dock", len(fixed), "center", center)
    return ({move(p): s for p, s in cells.items()}, {move(p): s for p, s in fixed.items()}, center)


def tag(symbol):
    result = nbt.Compound({"Name": nbt.String(BLOCKS[symbol])})
    if symbol >= "K":
        result["Properties"] = nbt.Compound({"facing": nbt.String("east")})
    return result


def prepare(path, cells, fixed):
    path.mkdir(parents=True, exist_ok=True)
    symbols = sorted(set(cells.values()))
    size = np.max(list(cells), axis=0) + 1
    blocks = [nbt.Compound(pos=nbt.List[nbt.Int](p), state=nbt.Int(symbols.index(cells[p])))
              for p in sorted(cells, key=lambda p: (p[1], p[2], p[0]))]
    file = nbt.File({"DataVersion": nbt.Int(3465), "size": nbt.List[nbt.Int](size),
                     "blocks": nbt.List[nbt.Compound](blocks), "entities": nbt.List[nbt.Compound](),
                     "palette": nbt.List[nbt.Compound]([tag(s) for s in symbols])}, gzipped=True)
    file.save(path / "shells.nbt")
    plan = [{"pos": p, "state": BLOCKS[s] if s == "J" else {"name": BLOCKS[s], "properties": {"facing": "east"}}}
            for p, s in fixed.items()]
    (path / "dock.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    print(f"Builder: {len(cells)} + {len(fixed)} = {len(cells) + len(fixed)}")


def compile_structure(source, target, expected, center):
    doc = nbt.load(source)
    symbols = {name: s for s, name in BLOCKS.items()}
    if doc["DataVersion"] != 3465 or doc["entities"] or len(doc["blocks"]) != len(expected):
        raise ValueError("wrong Builder file")
    palette = [symbols[str(entry["Name"])] for entry in doc["palette"]]
    for symbol, entry in zip(palette, doc["palette"], strict=True):
        if tag(symbol) != entry:
            raise ValueError(f"unexpected properties {entry}")
    controller, = (p for p, s in expected.items() if s == "~")
    clear = (controller[0] + 1, *controller[1:])
    size = np.max(list(expected), axis=0) + 1
    if list(doc["size"]) != size.tolist():
        raise ValueError("incorrect Builder size")
    size[0] += 1
    rows = np.full(tuple(size[::-1]), b" ", dtype="S1")
    counts = Counter(expected.values())
    for block in doc["blocks"]:
        p = tuple(map(int, block["pos"]))
        symbol = palette[block["state"]]
        if expected.pop(p, None) != symbol or "nbt" in block:
            raise ValueError(f"plate or dock mismatch at {p}")
        rows[p[::-1]] = symbol
    rows[clear[::-1]] = "."
    result = {"format_version": 1, "id": ID, "source_sha256": hashlib.sha256(source.read_bytes()).hexdigest(),
              "size": size.tolist(), "direction": ["front", "up", "right"], "front": "east",
              "center": center, "controller": controller, "air": [clear],
              "palette": {s: tag(s) for s in BLOCKS}, "counts": dict(sorted(counts.items())),
              "aisles": [[line.tobytes().decode("ascii") for line in layer] for layer in rows]}
    target.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(target, size, counts, "controller", controller)


def write_loading_dock(fixed, center, target):
    # The client only needs the fixed cabin at load time. Avoid decoding the entire structure.
    x, y, z = next(p for p, symbol in fixed.items() if symbol == "~")
    assert (y, z) == center[1:]
    layers = [["".join(fixed.get((x - depth, y + dy, z + dz), ".") for dz in range(-6, 7))
               for dy in range(-6, 7)] for depth in range(6)]
    assert sum(row.count(".") for layer in layers for row in layer) + len(fixed) == 6 * 13 * 13
    target.write_text(json.dumps(layers, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mesh", type=Path)
    sub = parser.add_subparsers(dest="mode", required=True)
    sub.add_parser("prepare").add_argument("folder", type=Path)
    build = sub.add_parser("compile")
    build.add_argument("source", type=Path)
    build.add_argument("target", type=Path)
    build.add_argument("--loading-dock", type=Path)
    args = parser.parse_args()
    cells, fixed, center = rasterize(args.mesh)
    if args.mode == "prepare":
        prepare(args.folder, cells, fixed)
    else:
        compile_structure(args.source, args.target, cells | fixed, center)
        if args.loading_dock:
            write_loading_dock(fixed, center, args.loading_dock)


if __name__ == "__main__":
    main()
