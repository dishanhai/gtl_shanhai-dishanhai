"""Bake the hollow rings, fixed V3 bridge and GT blueprint. Requires NumPy, scipy, Pillow and nbtlib."""
import argparse
from collections import Counter
import gzip
import io
import json
import zipfile

import nbtlib as n
import numpy as np
from scipy.ndimage import label

from bake import BLOCK, DESIGN, FRAMES, GLASS, MATERIALS, PANEL_Z, packed, service_panel
from blocks import ASSEMBLY, DATA


BUILD = DESIGN.parent / "GTSH"
BRIDGE = BUILD / "bridge-v3/field.json.gz"
CONTROLLER = "gt_shanhai:asteria"


def components(index, keep):
    grid = np.zeros(index.shape, dtype=np.uint8)
    occupied = index >= 0
    grid[occupied] = keep[index[occupied]]
    labels, count = label(grid)
    groups = np.zeros(len(keep), dtype=np.int32)
    groups[index[occupied]] = labels[occupied]
    return groups, count


def connect(index, adjacent, keep):
    """Prefer one-block braces joining 3+ islands, then shortest paths in original matter."""
    groups, count = components(index, keep)
    parent = list(range(count+1))

    def root(i):
        while parent[i] != i:
            parent[i] = parent[parent[i]]
            i = parent[i]
        return i

    def join(roots):
        first = min(roots)
        for j in roots:
            parent[j] = first

    near = np.where(adjacent >= 0, groups[adjacent], 0)
    candidates = np.flatnonzero(~keep & ((near > 0).sum(1) >= 2))
    for degree in range(6, 1, -1):
        remaining = []
        for i in candidates:
            roots = {root(j) for j in near[i].tolist() if j}
            if len(roots) >= degree:
                join(roots)
                keep[i] = True
            elif len(roots) > 1:
                remaining.append(i)
        candidates = remaining

    groups, count = components(index, keep)
    if count == 1:
        return
    parent = list(range(count+1))
    # Simultaneous BFS from all islands. Two wavefronts meeting define a bridge.
    owner = groups.tolist()
    previous = [-1]*len(owner)
    steps = [0]*len(owner)
    queue = np.flatnonzero(keep).tolist()
    links = {}
    edges = adjacent.tolist()
    for i in queue:
        for j in edges[i]:
            if j < 0:
                continue
            if not owner[j]:
                owner[j], previous[j], steps[j] = owner[i], i, steps[i]+1
                queue.append(j)
            elif owner[i] < owner[j]:
                key = owner[i], owner[j]
                route = steps[i]+steps[j], i, j
                if key not in links or links[key] > route:
                    links[key] = route
    for _, i, j in sorted(links.values()):
        roots = {root(owner[i]), root(owner[j])}
        if len(roots) == 1:
            continue
        join(roots)
        for p in (i, j):
            while not keep[p]:
                keep[p] = True
                p = previous[p]
    if components(index, keep)[1] != 1:
        raise ValueError("Disconnected load-bearing ring")


def shell(rows, key):
    xyz = np.array([r[:3] for r in rows], dtype=np.int32)
    ids = np.array([MATERIALS.index(r[3]) for r in rows])
    low = xyz.min(0)-1
    index = np.full(xyz.max(0)-low+2, -1, dtype=np.int32)
    index[tuple((xyz-low).T)] = np.arange(len(xyz))
    adjacent = index[tuple(((xyz-low)[:, None, :]+FRAMES[:, 0]).transpose(2, 0, 1))]
    # Keep the former panel as R5 armor on the moving ring.
    armor = (np.abs(xyz[:, 0]) <= 2) & (np.abs(xyz[:, 1]+11) <= 1) & (xyz[:, 2] == 125)
    keep = armor | (ids == GLASS) | ((adjacent < 0) | (ids[adjacent] == GLASS)).any(1)
    original = int(keep.sum())
    connect(index, adjacent, keep)
    print(key, original, "required +", int(keep.sum())-original, "braces =", int(keep.sum()), flush=True)
    return np.column_stack((xyz[keep], ids[keep]))


def bridge_bounds(cells):
    x, y, z = cells[:, :3].T
    return (np.abs(x) <= 23) & (y >= -16) & (y <= 8) & (z >= 131) & (z <= 150)


def bridge():
    rows = json.loads(gzip.decompress(BRIDGE.read_bytes()))
    cells = {}
    for x, y, z, material in rows:
        if (x, y, z) in cells or material not in ASSEMBLY:
            raise ValueError(f"Invalid V3 bridge voxel at {(x, y, z)}")
        cells[x, y, z] = MATERIALS.index(material)
    # Keep the legacy panel substrate. The construction plan supplies no optional machines.
    for x in range(-2, 3):
        for y in range(-12, -9):
            if (x, y, PANEL_Z) not in cells:
                raise ValueError("Incomplete V3 control panel")
            cells[x, y, PANEL_Z] = MATERIALS.index("plating")
    result = np.array([(*pos, material) for pos, material in cells.items()], dtype=np.int32)
    if len(result) != 4338 or not bridge_bounds(result).all():
        raise ValueError("Unexpected V3 bridge dimensions")
    x, y, z = result[:, :3].T
    if ((np.abs(x) <= 4) & (z > PANEL_Z) & (y == -14)).any():
        raise ValueError("Blocked V3 service platform")
    return result


def rings():
    with zipfile.ZipFile(DESIGN/"parts.zip") as archive:
        arrays = [shell(json.loads(archive.read(key+".json")), key) for key in ("equator", "oblique")]
    if any(bridge_bounds(part).any() for part in arrays):
        raise ValueError("Moving ring enters the fixed bridge bounds")
    arrays.append(bridge())
    cells = np.concatenate(arrays)
    if len(cells) != 333934:
        raise ValueError("Unexpected ASB1 block count")
    x, y, z = cells[:, :3].T
    order = np.lexsort((x, z, y, y >> 4, z >> 4, x >> 4))
    out = np.empty(len(cells), dtype=BLOCK)
    out["xyz"], out["material"] = cells[order, :3], cells[order, 3]
    print("Total", len(out), dict(sorted(Counter(MATERIALS[k] for k in out["material"]).items())))
    return out


def collision():
    """Solid X spans from the same R5 voxels used by the renderer. Keep ASB1 hollow."""
    spans = []
    with zipfile.ZipFile(DESIGN/"parts.zip") as archive:
        # The telescoping capture animation is separate from the two rigid hulls.
        for part in ("equator", "oblique"):
            xyz = np.array([r[:3] for r in json.loads(archive.read(part+".json"))])
            xyz = np.unique(xyz[:, ::-1], axis=0)  # sorted by z, y, x
            first = np.r_[True, np.any(np.diff(xyz, axis=0) != [0, 0, 1], axis=1)]
            ends = np.r_[first[1:], True]
            runs = np.column_stack([xyz[first], xyz[ends, 2]])
            runs[:, 0] += 150 + 512 * len(spans)  # bit 9 selects the inclined ring
            spans.append(runs)
    rows = np.concatenate(spans).astype(">i2")
    stream = io.BytesIO()
    with gzip.GzipFile(fileobj=stream, mode="wb", mtime=0) as out:
        out.write(b"ASC1" + len(rows).to_bytes(4, "big") + rows.tobytes())
    return stream.getvalue()


def vector(values):
    return n.Compound({k: n.Int(v) for k, v in zip("xyz", values)})


def state(name):
    entry = n.Compound({"Name": n.String(name)})
    if name == CONTROLLER:
        entry["Properties"] = n.Compound({"facing": n.String("south")})
    return entry


def region(xyz, materials, names):
    low = xyz.min(0)
    size = xyz.max(0) - low + 1
    palette, ids = np.unique(materials, return_inverse=True)
    bits = max(2, len(palette).bit_length())
    values = ids.astype(np.uint64) + 1
    x, y, z = (xyz - low).T.astype(np.uint64)
    w, h, d = map(int, size)
    packed_words = np.zeros((w*h*d*bits+63)//64, dtype=np.uint64)
    word, shift = np.divmod(((y*d + z)*w + x)*bits, 64)
    np.bitwise_or.at(packed_words, word, values << shift)
    spill = shift+bits > 64
    np.bitwise_or.at(packed_words, word[spill]+1, values[spill] >> (64-shift[spill]))
    return n.Compound({
        "Position": vector(low), "Size": vector(size),
        "BlockStatePalette": n.List[n.Compound]([state("minecraft:air"), *(state(names[i]) for i in palette)]),
        "BlockStates": n.LongArray(packed_words.view(np.int64)),
        "Entities": n.List[n.Compound](), "TileEntities": n.List[n.Compound](),
        "PendingBlockTicks": n.List[n.Compound](), "PendingFluidTicks": n.List[n.Compound](),
    }), w*h*d


def blueprint(data):
    xyz = data["xyz"].astype(np.int32)
    names = ["gt_shanhai:asteria_" + key for key in MATERIALS]
    materials = data["material"].copy()
    if {MATERIALS[i] for i in np.unique(materials)} != set(ASSEMBLY):
        raise ValueError("Mismatch between ASB1 and craftable ring materials")
    # ASB1 retains the old trim so previously built structures can still form.
    found, sockets = service_panel(xyz)
    if MATERIALS[materials[found]] != "plating":
        raise ValueError("Missing controller substrate")
    materials[sockets] = MATERIALS.index("plating")
    materials[found] = len(names)
    names.append(CONTROLLER)
    xyz -= xyz.min(0)
    bounds = xyz.max(0) + 1
    tile = np.ravel_multi_index((xyz//32).T, (bounds+31)//32)
    order = tile.argsort()
    regions, volume = n.Compound(), 0
    for group in np.split(order, np.flatnonzero(np.diff(tile[order]))+1):
        entry, size = region(xyz[group], materials[group], names)
        regions[f"r_{tile[group[0]]}"] = entry
        volume += size
    root = n.File({
        "Version": n.Int(6), "SubVersion": n.Int(1), "MinecraftDataVersion": n.Int(3465),
        "Regions": regions, "Metadata": n.Compound({
            "Name": n.String("ASTERIA UEV"), "Author": n.String("GTSH"),
            "Description": n.String("Controller at (128, 140, 292), facing south"),
            "TimeCreated": n.Long(0), "TimeModified": n.Long(0), "RegionCount": n.Int(len(regions)),
            "TotalBlocks": n.Int(len(data)), "TotalVolume": n.Int(volume), "EnclosingSize": vector(bounds),
        }),
    })
    stream = io.BytesIO()
    with gzip.GzipFile(fileobj=stream, mode="wb", mtime=0, compresslevel=6) as out:
        root.write(out)
    print("Litematic", len(regions), "regions,", volume, "total region volume")
    counts = Counter(names[i] for i in materials)
    yield BUILD / "asteria.litematic", stream.getvalue()
    yield BUILD / "materials.json", (json.dumps(counts, indent=2, sort_keys=True) + "\n").encode()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    data = rings()
    for path, content in [(DATA/"asteria/rings.bin.gz", packed(b"ASB1", data)),
                          (DATA/"asteria/collision.bin.gz", collision()), *blueprint(data)]:
        current = path.read_bytes() if path.exists() else b""
        if path.suffix == ".json":
            current = current.replace(b"\r\n", b"\n")
        if current != content:
            if args.check:
                raise ValueError(f"Outdated construction file {path}")
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)


if __name__ == "__main__":
    main()
