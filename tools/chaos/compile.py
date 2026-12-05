"""Compile the readable structure definition to sparse runtime resources and editor builds."""

import argparse
import gzip
import hashlib
import json
import math
import struct
import time
from collections import Counter, defaultdict
from pathlib import Path

from geometry import Structure, definition
from orbital import OrbitalStructure
from orbital_effect_topology import write_topology


def write_json(path, value):
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def runtime_archive(model, compress):
    # Header: CTS1, radius, MC data version, UTF-8 palette, UTF-8 part IDs, groups.
    # Group: stage byte, signed section XYZ, entry count, entries.
    # Entry: section-local cell (YZX, 12 bits), material and owning part.
    # Stage 9 and material 0 represent clearance predicates.
    materials = {state: i for i, state in enumerate(model.palette, start=1)}
    parts = {name: i for i, name in enumerate(sorted(set(model.parts) | set(model.air.values())))}
    groups = defaultdict(list)
    for (x, y, z), (_, label, part, _) in model.cells.items():
        groups[(model.parts[part], x//16, y//16, z//16)].append(
            (((y%16)<<8) | ((z%16)<<4) | (x%16), materials[label], parts[part]))
    for (x, y, z), part in model.air.items():
        groups[(9, x//16, y//16, z//16)].append(
            (((y%16)<<8) | ((z%16)<<4) | (x%16), 0, parts[part]))
    out = bytearray(struct.pack(">4sHI", b"CTS1", model.radius, model.assembly["data_version"]))
    for strings in ([record[0] for record in model.palette.values()], list(parts)):
        out.extend(struct.pack(">H", len(strings)))
        for value in strings:
            encoded = value.encode("utf-8")
            out.extend(struct.pack(">H", len(encoded)))
            out.extend(encoded)
    out.extend(struct.pack(">I", len(groups)))
    for (stage, x, y, z), entries in sorted(groups.items(), key=lambda item: (item[0][0], item[0][1], item[0][3], item[0][2])):
        out.extend(struct.pack(">BhhhH", stage, x, y, z, len(entries)))
        for cell, material, part in sorted(entries):
            out.extend(struct.pack(">HBH", cell, material, part))
    checksum = hashlib.sha256(out).digest()
    out.extend(checksum)
    data = bytes(out)
    return gzip.compress(data, mtime=0) if compress else data, checksum.hex(), len(groups)


def litematic(model, path, stage=None, sector=None, module=None, builder=False):
    import nbtlib as n
    import numpy as np

    label = f"Chaos Computation - {model.name}"
    if stage is not None:
        label += f" - S{stage:02}"
    offset = (0,0,0)
    if module is not None:
        label += f" - {module}"
        occupied = [pos for pos, (_, _, part, _) in model.cells.items() if part == module]
        offset = tuple((min(p[i] for p in occupied)+max(p[i] for p in occupied))//2 for i in range(3))
    if builder:
        from orbital_material_layout import builder_properties
        scene = {pos: (entry[1], "north") for pos, entry in model.cells.items()}

    tiles = defaultdict(list)
    for (x, y, z), (_, material, part, _) in model.cells.items():
        if stage is not None and model.parts[part] != stage:
            continue
        if module is not None and part != module:
            continue
        if sector is not None and any(side is not None and side != int(c>=0) for c,side in zip((x,y,z),sector)):
            continue
        state = material
        if builder:
            state = model.palette[material][0]
            properties = builder_properties(scene, (x, y, z))
            if properties:
                state += "[" + ",".join(f"{key}={value}" for key, value in properties.items()) + "]"
        x, y, z = x-offset[0], y-offset[1], z-offset[2]
        tiles[x//32, y//32, z//32].append((x, y, z, state))
    all_min, all_max = [math.inf]*3, [-math.inf]*3
    regions = n.Compound()
    for tile, entries in sorted(tiles.items()):
        low = [min(e[i] for e in entries) for i in range(3)]
        high = [max(e[i] for e in entries) for i in range(3)]
        all_min = [min(a,b) for a,b in zip(all_min, low)]
        all_max = [max(a,b) for a,b in zip(all_max, high)]
        w, h, length = [b-a+1 for a,b in zip(low, high)]
        materials = sorted({e[3] for e in entries})
        palette = n.List[n.Compound]([nbt_state(n, "minecraft:air")] +
                                    [nbt_state(n, state if builder else model.palette[state][0]) for state in materials])
        ids = {key: i for i, key in enumerate(materials, 1)}
        bits = max(2, (len(palette)-1).bit_length())
        packed = np.zeros((w*h*length*bits+63)//64, dtype=np.uint64)
        for x, y, z, key in entries:
            offset = (((y-low[1])*length+(z-low[2]))*w+(x-low[0]))*bits
            word, shift = divmod(offset, 64)
            value = ids[key]
            packed[word] |= np.uint64((value << shift) & ((1<<64)-1))
            if shift+bits > 64:
                packed[word+1] |= np.uint64(value >> (64-shift))
        regions["r_"+"_".join(map(str,tile))] = n.Compound({
            "Position": nbt_pos(n, low), "Size": nbt_pos(n, (w,h,length)),
            "BlockStatePalette": palette, "BlockStates": n.LongArray(packed.view(np.int64)),
            "TileEntities": n.List[n.Compound](), "Entities": n.List[n.Compound](),
            "PendingBlockTicks": n.List[n.Compound](), "PendingFluidTicks": n.List[n.Compound](),
        })
    span = [b-a+1 for a,b in zip(all_min, all_max)]
    root = n.File({
        "Version": n.Int(6), "SubVersion": n.Int(1),
        "MinecraftDataVersion": n.Int(model.assembly["data_version"]),
        "Metadata": n.Compound({
            "Name": n.String(label), "Author": n.String("GTSH"),
            "Description": n.String("Integer voxel construction centred on the causal core"),
            "TimeCreated": n.Long(0), "TimeModified": n.Long(0),
            "RegionCount": n.Int(len(regions)),
            "TotalBlocks": n.Int(sum(map(len, tiles.values()))),
            "TotalVolume": n.Int(sum(math.prod(int(r["Size"][a]) for a in "xyz") for r in regions.values())),
            "EnclosingSize": nbt_pos(n, span),
        }),
        "Regions": regions,
    })
    with path.open("wb") as file, gzip.GzipFile(fileobj=file, mode="wb", mtime=0) as stream:
        root.write(stream)


def nbt_pos(n, values):
    return n.Compound({axis: n.Int(value) for axis, value in zip("xyz", values)})


def nbt_state(n, state):
    block, _, props = state.partition("[")
    result = n.Compound({"Name": n.String(block)})
    if props:
        result["Properties"] = n.Compound({key: n.String(value) for key, value in
                                           (pair.split("=") for pair in props[:-1].split(","))})
    return result


def sections(model, output):
    from PIL import Image, ImageDraw

    radius = model.radius
    ratio = max(2, 1024//(radius*2+1))
    for axis, fixed in ((1, -3), (1, 0), (1, model.preset["frames"][0]), (0, 0), (2, 0)):
        size = 2*radius+1
        rest = [i for i in range(3) if i != axis]
        img = Image.new("RGB", (size, size), "#171a21")
        for pos, (_, label, _, _) in model.cells.items():
            if pos[axis] == fixed:
                img.putpixel((pos[rest[0]]+radius, radius-pos[rest[1]]),
                             tuple(bytes.fromhex(model.palette[label][1][1:])))
        img = img.resize((size*ratio, size*ratio), Image.Resampling.NEAREST)
        frame = Image.new("RGB", (img.width+48, img.height+68), "#13161c")
        frame.paste(img, (24,44))
        ImageDraw.Draw(frame).text((24,16), f"CHAOS COMPUTATION  /  {'XYZ'[axis]} = {fixed:+d}  /  {model.name.upper()}",
                                   fill="#c6d0da")
        frame.save(output / f"section-{'xyz'[axis]}-{fixed:+d}.png")


def run(size, runtime_dir, output, assets, compress, want_sections, builder=False, gtbss_json=None):
    start = time.perf_counter()
    model = (OrbitalStructure() if size == "orbital" else Structure(size)).generate()
    generated = time.perf_counter()
    bounds = model.verify()
    checked = time.perf_counter()
    data, sha, groups = runtime_archive(model, compress)
    runtime_dir.mkdir(parents=True, exist_ok=True)
    (runtime_dir / f"{size}.cts").write_bytes(data)
    stages = Counter(model.parts[row[2]] for row in model.cells.values())
    materials = Counter(row[1] for row in model.cells.values())
    chunk_count = len({(x//16,z//16) for x, _, z in model.cells})
    summary = {
        "preset": size, "bounds_xyz": bounds, "solid_blocks": len(model.cells),
        "air_predicates": len(model.air), "world_chunks_at_aligned_origin": chunk_count,
        "stage_section_groups": groups,
        "module_instances": (len(model.anchors) if size == "orbital"
                             else sum(cols*rows for *_, cols, rows, _, _ in model.modules)),
        "stages": dict(sorted(stages.items())),
        "materials": {model.palette[m][0]: materials[m] for m in model.palette},
        "resolved_overlaps": model.resolved, "validation": {"out_of_bounds": 0, "blocked_air": 0, "required_conflicts": 0},
        "seconds": {"geometry": round(generated-start, 3), "validation": round(checked-generated, 3)},
        "binary_uncompressed_sha256": sha, "binary_bytes": len(data),
    }
    if size == "orbital":
        if gtbss_json is not None:
            from gtbss import write_structure

            write_structure(model, bounds, gtbss_json)
        capacity = Counter(cell[2] for cell in model.cells.values() if cell[1] == "matrix")
        anchors = {key: {"position": position, "block": model.palette[material][0], "module": part,
                         "matrix_blocks": capacity[part]}
                   for key, (position, material, part) in sorted(model.anchors.items())}
        runtime_dir.joinpath("orbital-anchors.tsv").write_text(
            "".join(f"{key}\t{x}\t{y}\t{z}\t{entry['block']}\t{entry['module']}\t{entry['matrix_blocks']}\n"
                    for key, entry in anchors.items() for x,y,z in (entry["position"],)), encoding="utf-8")
        summary.update({
            "modules": dict(sorted(Counter(cell[2] for cell in model.cells.values()).items())),
            "anchors": anchors,
            "duplicate_writes": model.duplicates,
            "detached_voxel_details_removed": model.clipped_details,
            "effect_topology": write_topology(model, runtime_dir / "orbital-effects.json.gz"),
        })
        if output is not None:
            output.mkdir(parents=True, exist_ok=True)
            start_export = time.perf_counter()
            structure_json = output / "orbital-structure.json"
            structure_json.write_text(json.dumps({
                "format": 1, "bounds_xyz": bounds, "anchors": anchors,
                "blocks": [(*pos, model.palette[entry[1]][0], entry[2], model.parts[entry[2]])
                           for pos, entry in sorted(model.cells.items())],
                "air": [(*pos, part) for pos, part in sorted(model.air.items())],
            }, separators=(",", ":")), encoding="utf-8")
            summary["json_bytes"] = structure_json.stat().st_size
            summary["seconds"]["json_export"] = round(time.perf_counter()-start_export, 3)
    if output is not None:
        output.mkdir(parents=True, exist_ok=True)
        write_json(output / f"{size}-statistics.json", summary)
        if builder and size == "orbital":
            litematic(model, output / "chaos-orbital-builder.litematic", builder=True)
        if assets:
            litematic(model, output / f"chaos-{size}.litematic")
            if size == "standard":
                for stage in range(1, 9):
                    litematic(model, output / f"chaos-{size}-s{stage:02}.litematic", stage)
                litematic(model, output / "chaos-matrix-module.litematic", module="matrix_+1+1+1_1_1_1")
                from itertools import product
                for octant in product((0,1), repeat=3):
                    suffix = "".join(map(str,octant))
                    litematic(model, output / f"chaos-{size}-s03-octant-{suffix}.litematic", 3, octant)
                for x,z in product((0,1), repeat=2):
                    litematic(model, output / f"chaos-{size}-assembled-q{x}{z}.litematic", sector=(x,None,z))
        if want_sections and size == "standard":
            sections(model, output)
    print(json.dumps(summary, ensure_ascii=False))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--runtime", required=True, type=Path)
    parser.add_argument("--output", type=Path)
    presets = (*definition("assembly")["presets"], "orbital")
    parser.add_argument("--preset", default="all", choices=("all", *presets))
    parser.add_argument("--litematic", action="store_true")
    parser.add_argument("--builder-litematic", action="store_true")
    parser.add_argument("--sections", action="store_true")
    parser.add_argument("--uncompressed", action="store_true")
    parser.add_argument("--gtbss-json", type=Path, help="GTBSS JSON export of the orbital preset")
    args = parser.parse_args()
    if (args.litematic or args.sections or args.builder_litematic) and not args.output:
        parser.error("--litematic, --builder-litematic and --sections require --output")
    if args.gtbss_json and args.preset not in ("all", "orbital"):
        parser.error("--gtbss-json requires the orbital preset")
    for size in presets if args.preset == "all" else (args.preset,):
        run(size, args.runtime, args.output, args.litematic, not args.uncompressed, args.sections,
            args.builder_litematic, args.gtbss_json)


if __name__ == "__main__":
    main()
