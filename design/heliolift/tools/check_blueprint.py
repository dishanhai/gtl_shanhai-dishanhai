"""Check a HelioLift Litematic and its Builder resource pack. Requires nbtlib, numpy, Pillow."""

import argparse
from collections import Counter
from io import BytesIO
import json
import math
from pathlib import Path
import sys
from zipfile import BadZipFile, ZipFile

import nbtlib
import numpy as np
from PIL import Image


def require(condition, message):
    if not condition:
        raise ValueError(message)


def vector(tag):
    return tuple(int(tag[key]) for key in "xyz")


def decode(region, name, size, palette_size):
    """Litematic stores consecutive indices across 64-bit boundaries, X first, then Z, Y."""
    bits = max(2, (palette_size - 1).bit_length())
    volume = math.prod(size)
    data = region["BlockStates"]
    require(isinstance(data, nbtlib.LongArray), f"{name}: BlockStates must be a LongArray")
    expected = (volume * bits + 63) // 64
    require(len(data) == expected, f"{name}: expected {expected} longs, got {len(data)}")
    words = np.asarray(data, dtype=np.int64).view(np.uint64)
    # Bound temporary arrays even if a whole sphere is exported as one region.
    batch = 262144
    for start in range(0, volume, batch):
        offsets = np.arange(start, min(start + batch, volume), dtype=np.uint64) * bits
        word, shift = np.divmod(offsets, 64)
        ids = words[word] >> shift
        spill = shift + bits > 64
        ids[spill] |= words[word[spill] + 1] << (64 - shift[spill])
        ids &= (1 << bits) - 1
        require(ids.max() < palette_size, f"{name}: invalid palette index {ids.max()}")
        occupied = np.flatnonzero(ids)
        if occupied.size:
            yield start + occupied, ids[occupied].astype(np.intp)


def check_structure(root):
    require(int(root["Version"]) == 6 and int(root["MinecraftDataVersion"]) == 3465,
            "expected Litematic v6, Minecraft data version 3465")
    regions, meta = root["Regions"], root["Metadata"]
    require(regions and len(regions) == int(meta["RegionCount"]), "invalid RegionCount")
    boxes = {k: (vector(v["Position"]), vector(v["Size"])) for k, v in regions.items()}
    for name, (_, size) in boxes.items():
        require(min(size) > 0, f"{name}: non-positive dimensions {size}")
    low = tuple(min(pos[i] for pos, _ in boxes.values()) for i in range(3))
    span = tuple(max(pos[i] + size[i] for pos, size in boxes.values()) - low[i] for i in range(3))
    require(vector(meta["EnclosingSize"]) == span, f"EnclosingSize must be {span}")
    volume = sum(math.prod(size) for _, size in boxes.values())
    require(int(meta["TotalVolume"]) == volume, f"TotalVolume must be {volume}")
    counts, states, keys = Counter(), set(), []
    for name, region in regions.items():
        pos, size = boxes[name]
        x0, y0, z0 = (p - lo for p, lo in zip(pos, low))
        width, _, depth = size
        palette = region["BlockStatePalette"]
        require(palette and palette[0]["Name"] == "minecraft:air", f"{name}: expected air at 0")
        for state in palette[1:]:
            block = str(state["Name"])
            require(block.startswith("gt_shanhai:heliolift_"), f"{name}: unexpected block {block}")
            states.add((block, tuple(sorted(state.get("Properties", {}).items()))))
        for occupied, ids in decode(region, name, size, len(palette)):
            for i, amount in enumerate(np.bincount(ids)):
                if amount:
                    counts[str(palette[i]["Name"])] += int(amount)
            yz, x = np.divmod(occupied, width)
            y, z = np.divmod(yz, depth)
            keys.append(np.ravel_multi_index((x + x0, y + y0, z + z0), span))
    require(keys, "empty structure")
    packed = np.concatenate(keys)
    require(int(meta["TotalBlocks"]) == packed.size, f"TotalBlocks must be {packed.size}")
    packed.sort()
    duplicates = np.flatnonzero(packed[1:] == packed[:-1])
    if duplicates.size:
        point = np.unravel_index(packed[duplicates[0]], span)
        raise ValueError(f"overlapping occupied regions at {tuple(int(i) + j for i, j in zip(point, low))}")
    return span, counts, states


def asset(kind, identifier, suffix=".json"):
    domain, separator, path = identifier.partition(":")
    if not separator:
        domain, path = "minecraft", identifier
    return f"assets/{domain}/{kind}/{path}{suffix}"


def model_textures(pack, model):
    """Apply child overrides before resolving texture aliases in the inherited cube."""
    seen, textures = set(), {}
    while model.removeprefix("minecraft:") not in ("block/cube_all", "block/cube", "block/cube_bottom_top"):
        require(model not in seen, f"cyclic model parent {model}")
        seen.add(model)
        info = json.loads(pack.read(asset("models", model)))
        textures = {**info.get("textures", {}), **textures}
        model = info["parent"]
    slots = {"block/cube_all": ["all"], "block/cube_bottom_top": ["side", "top", "bottom"],
             "block/cube": ["up", "down", "north", "south", "east", "west"]}
    for key in set(textures).union(slots[model.removeprefix("minecraft:")]):
        aliases = set()
        while key in textures and textures[key].startswith("#"):
            require(key not in aliases, f"cyclic texture alias #{key} in {seen}")
            aliases.add(key)
            key = textures[key][1:]
        require(key in textures and textures[key], f"missing texture #{key} in {seen}")
        yield asset("textures", textures[key], ".png")


def check_pack(pack, states):
    names = set(pack.namelist())
    require(len(names) == len(pack.infolist()), "duplicate ZIP entries")
    require(json.loads(pack.read("pack.mcmeta"))["pack"]["pack_format"] == 15, "expected pack_format 15")
    models,cache = set(),{}
    for block, props in sorted(states):
        if block not in cache:
            variants = json.loads(pack.read(asset("blockstates", block)))["variants"]
            lookup = {}
            for key, value in variants.items():
                parsed = dict(pair.split('=',1) for pair in key.split(',')) if key else {}
                token = tuple(sorted(parsed.items()))
                require(token not in lookup, f"{block}: duplicate variant")
                lookup[token] = value
            fields = {k for variant in lookup for k,_ in variant}
            require(all(len(key)==len(fields) for key in lookup), f"{block}: inconsistent state properties")
            cache[block] = lookup,fields
        lookup,fields = cache[block]
        props = dict(props)
        # Legacy blueprints may still carry a baked selector. The native
        # Heliolift pack chooses the join during rendering and ignores it.
        if block.startswith('gt_shanhai:heliolift_') and 'link' not in fields:
            props.pop('link', None)
        # Old models without an explicit selector use the first variant.
        for field in fields.intersection({'panel','link'}):
            props.setdefault(field,'0')
        choices = lookup.get(tuple(sorted(props.items())))
        require(choices is not None, f"{block} {props}: missing variant")
        choices = choices if isinstance(choices, list) else [choices]
        require(choices, f"{block}: empty model list")
        models.update(entry["model"] for entry in choices)
    textures = {path for model in models for path in model_textures(pack, model)}
    for path in sorted(textures):
        raw = pack.read(path)
        with Image.open(BytesIO(raw), formats=["PNG"]) as image:
            image.verify()  # PNG chunk checksums
        with Image.open(BytesIO(raw)) as image:
            image.load()  # full pixel decode
            width, height = image.size
        meta = json.loads(pack.read(path + ".mcmeta")) if path + ".mcmeta" in names else {}
        if "animation" in meta:
            anim = meta["animation"]
            frame = anim.get("width", min(width, height))
            require(frame > 0 and width == frame and height % frame == 0,
                    f"{path}: expected a vertical sequence of square frames")
            for entry in anim.get("frames", []):
                i = entry if isinstance(entry, int) else entry["index"]
                require(0 <= i < height // frame, f"{path}: invalid frame {i}")
        else:
            require(width == height, f"{path}: non-square texture without animation metadata")
    return len(models), len(textures)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("blueprint", type=Path)
    parser.add_argument("pack", type=Path)
    args = parser.parse_args()
    try:
        root = nbtlib.load(args.blueprint, gzipped=True)
        span, counts, states = check_structure(root)
        with ZipFile(args.pack) as pack:
            models, textures = check_pack(pack, states)
    except (OSError, ValueError, KeyError, IndexError, TypeError, AttributeError, BadZipFile, EOFError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    print(json.dumps({"size": span, "regions": len(root["Regions"]), "blocks": sum(counts.values()),
                      "models": models, "textures": textures, "materials": dict(sorted(counts.items()))},
                     indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
