"""Export Java 1.20.1 structures and tiled Litematics from export.py's stages.json.

Run with an output directory, optionally followed by --check for readback only.
All ten files use the same minimum corner. Paste increments without air.
"""

import argparse
from collections import Counter, defaultdict
import gzip
import hashlib
import io
import json
from math import prod
from pathlib import Path

import nbtlib as n
import numpy as np

from export import REAL


SOURCE = Path(__file__).with_name("stages.json")
DATA_VERSION = 3465
SIZE = (350, 97, 97)
AIR = REAL[" "]
COMPOUNDS = n.List[n.Compound]
EXTRAS = ("Entities", "TileEntities", "PendingBlockTicks", "PendingFluidTicks")
LIMITS = (("min", min, (0, 0, 0)), ("max", max, tuple(v - 1 for v in SIZE)))


def read_stages():
    manifest = json.loads(SOURCE.read_bytes())
    origin = tuple(manifest["controller"])
    roles = manifest["roles"]
    if (tuple(manifest["size"]) != SIZE or len(origin) != 3
            or manifest["offset"] != [-v for v in origin] or manifest["facing"] != "north"
            or roles != {k: v for k, v in REAL.items() if k != " "}
            or manifest["columns"] != ["dx", "dy", "dz", "role", "stage", "part"]):
        raise ValueError("Unexpected layout or palette. Regenerate stages.json with export.py")
    layers = {i: {} for i in range(5)}
    counts = defaultdict(Counter)
    for dx, dy, dz, role, stage, _ in manifest["cells"]:
        pos = tuple(a + b for a, b in zip(origin, (dx, dy, dz)))
        if (not all(type(v) is int and 0 <= v < s for v, s in zip(pos, SIZE))
                or pos in layers[0] or type(stage) is not int or stage not in range(1, 5) or role not in roles):
            raise ValueError(f"Invalid or overlapping stage {stage} at {pos}")
        if (role == "~") != (pos == origin) or (role == "~" and stage != 1):
            raise ValueError(f"Misplaced controller at {pos} in stage {stage}")
        layers[0][pos] = layers[stage][pos] = roles[role]
        counts[stage][role] += 1
    if layers[1].get(origin) != roles["~"] or state_tag(roles["~"])["Properties"]["facing"] != "north":
        raise ValueError("Missing north-facing stage 1 controller")
    for name, limit, corner in LIMITS:
        if tuple(limit(p[i] for p in layers[0]) for i in range(3)) != corner:
            raise ValueError(f"Full structure {name} bounds must be {corner} before adding any air")
    cumulative = 0
    for i, entry in zip(range(1, 5), manifest["stages"], strict=True):
        cumulative += len(layers[i])
        if (not layers[i] or entry["stage"] != i or entry["counts"] != counts[i]
                or entry["added"] != len(layers[i]) or entry["cumulative"] != cumulative):
            raise ValueError(f"Stage {i} totals disagree with the grid")
    return layers


def state_tag(state):
    name, _, props = state.partition("[")
    tag = n.Compound(Name=n.String(name))
    if props:
        tag["Properties"] = n.Compound({key: n.String(value) for key, value in
                                       (pair.split("=") for pair in props[:-1].split(","))})
    return tag


def java_structure(cells):
    states = sorted(set(cells.values()))
    ids = {name: n.Int(i) for i, name in enumerate(states)}
    # Structure templates omit all unplaced cells, including earlier construction stages.
    return n.File({
        "DataVersion": n.Int(DATA_VERSION), "size": n.List[n.Int](SIZE),
        "palette": COMPOUNDS(map(state_tag, states)), "entities": COMPOUNDS(),
        "blocks": COMPOUNDS(n.Compound(pos=n.List[n.Int](pos), state=ids[state]) for pos, state in cells.items()),
    })


def vec(values):
    return n.Compound({key: n.Int(v) for key, v in zip("xyz", values, strict=True)})


def tile(entries):
    points = np.array([pos for pos, _ in entries], dtype=np.int32)
    low = points.min(axis=0)
    size = points.max(axis=0) - low + 1
    width, height, depth = map(int, size)
    volume = width * height * depth
    states = [AIR, *sorted({s for _, s in entries if s != AIR})]
    ids = {state: i for i, state in enumerate(states)}
    bits = max(2, (len(states) - 1).bit_length())
    # Litematica packs consecutive x, z, y indices across 64-bit word boundaries.
    x, y, z = (points - low).T.astype(np.uint64)
    word, shift = np.divmod(((y * depth + z) * width + x) * bits, 64)
    values = np.array([ids[state] for _, state in entries], dtype=np.uint64)
    words = np.zeros((volume * bits + 63) // 64, dtype=np.uint64)
    np.bitwise_or.at(words, word, values << shift)
    spill = shift + bits > 64
    np.bitwise_or.at(words, word[spill] + 1, values[spill] >> (64 - shift[spill]))
    return n.Compound({
        "Position": vec(low), "Size": vec(size),
        "BlockStatePalette": COMPOUNDS(map(state_tag, states)),
        "BlockStates": n.LongArray(words.view(np.int64)),
        **{name: COMPOUNDS() for name in EXTRAS},
    }), volume


def litematic(cells, label):
    tiles = defaultdict(list)
    for pos, state in cells.items():
        key = "_".join(str(coord // 32) for coord in pos)
        tiles["r_" + key].append((pos, state))
    # Keep the same enclosing box for deltas even when their occupied bounds shrink.
    # A missing corner costs one air cell. No alignment blocks are added.
    for name, limit, corner in LIMITS:
        if tuple(limit(p[i] for p in cells) for i in range(3)) != corner:
            tiles["bounds_" + name].append((corner, AIR))
    regions = n.Compound()
    total = 0
    for key, entries in sorted(tiles.items()):
        regions[key], volume = tile(entries)
        total += volume
    return n.File({
        "Version": n.Int(6), "SubVersion": n.Int(1), "MinecraftDataVersion": n.Int(DATA_VERSION),
        "Regions": regions, "Metadata": n.Compound({
            "Name": n.String(label), "Author": n.String("GTSH"),
            "Description": n.String("Shared minimum corner. Place increments without air."),
            "TimeCreated": n.Long(0), "TimeModified": n.Long(0),
            "TotalVolume": n.Int(total), "RegionCount": n.Int(len(regions)),
            "TotalBlocks": n.Int(len(cells)), "EnclosingSize": vec(SIZE),
        }),
    })


def palette(tags):
    states = []
    for tag in tags:
        state = str(tag["Name"])
        if "Properties" in tag:
            pairs = sorted(tag["Properties"].items())
            state += "[" + ",".join(f"{key}={value}" for key, value in pairs) + "]"
        if state not in REAL.values() or state in states or tag != state_tag(state):
            raise ValueError(f"Unexpected block state {tag}")
        states.append(state)
    return states


def java_blocks(doc):
    if doc["DataVersion"] != DATA_VERSION or tuple(doc["size"]) != SIZE or doc["entities"]:
        raise ValueError("Wrong Java template version, dimensions or entities")
    states = palette(doc["palette"])
    for block in doc["blocks"]:
        if set(block) != {"pos", "state"} or not 0 <= block["state"] < len(states):
            raise ValueError(f"Invalid Java block {block}")
        yield tuple(map(int, block["pos"])), states[block["state"]]


def lite_blocks(doc):
    meta, regions = doc["Metadata"], doc["Regions"]
    if ((doc["Version"], doc["SubVersion"], doc["MinecraftDataVersion"]) != (6, 1, DATA_VERSION)
            or meta["RegionCount"] != len(regions) or meta["EnclosingSize"] != vec(SIZE)):
        raise ValueError("Wrong Litematic version, dimensions or region count")
    total = solids = 0
    bounds = []
    for region in regions.values():
        lo = tuple(int(region["Position"][axis]) for axis in "xyz")
        size = tuple(int(region["Size"][axis]) for axis in "xyz")
        w, _, d = size
        end = tuple(a + b for a, b in zip(lo, size))
        if (any(region[k] for k in EXTRAS) or not all(1 <= s <= 32 for s in size)
                or min(lo) < 0 or any(a > b for a, b in zip(end, SIZE))):
            raise ValueError(f"Invalid Litematic tile at {lo}")
        if any(all(lo[i] < high[i] and low[i] < end[i] for i in range(3)) for low, high in bounds):
            raise ValueError(f"Overlapping Litematic tile at {lo}")
        bounds.append((lo, end))
        volume = prod(size)
        total += volume
        states = palette(region["BlockStatePalette"])
        bits = max(2, (len(states) - 1).bit_length())
        words = [int(v) & ((1 << 64) - 1) for v in region["BlockStates"]]
        if not states or states[0] != AIR or len(words) != (volume * bits + 63) // 64:
            raise ValueError(f"Bad Litematic palette or word count at {lo}")
        for i in range(volume):
            word, shift = divmod(i * bits, 64)
            value = words[word] >> shift
            if shift + bits > 64:
                value |= words[word + 1] << (64 - shift)
            index = value & ((1 << bits) - 1)
            if index:
                if index >= len(states):
                    raise ValueError(f"Invalid palette index {index} in tile at {lo}")
                y, zx = divmod(i, w * d)
                z, x = divmod(zx, w)
                solids += 1
                yield (lo[0] + x, lo[1] + y, lo[2] + z), states[index]
    if (meta["TotalVolume"] != total or meta["TotalBlocks"] != solids
            or any(min(a[i] for a, _ in bounds) != 0 or max(b[i] for _, b in bounds) != SIZE[i]
                   for i in range(3))):
        raise ValueError("Litematic bounds or counts disagree with the regions")


def verify(path, expected):
    compressed = path.read_bytes()
    with io.BytesIO(gzip.decompress(compressed)) as raw:
        doc = n.File.parse(raw)
        if raw.read(1):
            raise ValueError(f"{path.name}: trailing data after the root tag")
    blocks = java_blocks(doc) if path.suffix == ".nbt" else lite_blocks(doc)
    # Removing each expected solid exactly once checks implicit air, duplicates and orientation.
    remaining = expected.copy()
    for pos, state in blocks:
        if remaining.pop(pos, None) != state:
            raise ValueError(f"{path.name}: unexpected or repeated {state} at {pos}")
    if remaining:
        raise ValueError(f"{path.name}: missing {len(remaining)} blocks, first {next(iter(remaining))}")
    print(path.name, len(expected), hashlib.sha256(compressed).hexdigest())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--check", action="store_true", help="only read existing exports")
    args = parser.parse_args()
    layers = read_stages()
    if not args.check:
        args.output.mkdir(parents=True, exist_ok=True)
    for stage, cells in layers.items():
        label = "starfall_spear" + (f"_stage_{stage}" if stage else "") + ("_delta" if stage > 1 else "")
        for ext in (".nbt", ".litematic"):
            path = args.output / (label + ext)
            if not args.check:
                doc = java_structure(cells) if ext == ".nbt" else litematic(cells, label)
                with path.open("wb") as file, gzip.GzipFile(filename="", fileobj=file, mode="wb", mtime=0) as out:
                    doc.write(out)
                del doc
            verify(path, cells)


if __name__ == "__main__":
    main()
