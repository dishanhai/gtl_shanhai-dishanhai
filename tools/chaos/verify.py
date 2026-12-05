"""Verify the exported runtime and editor artifacts against the same occupied cells."""

import argparse
from collections import Counter, deque
import gzip
import hashlib
import io
import json
from pathlib import Path
import struct
import time

import nbtlib

from geometry import Structure, definition


def read_runtime(path):
    raw = path.read_bytes()
    if raw.startswith(b"\x1f\x8b"):
        raw = gzip.decompress(raw)
    body, checksum = raw[:-32], raw[-32:]
    if hashlib.sha256(body).digest() != checksum:
        raise ValueError(f"{path.name}: corrupt data")
    stream = io.BytesIO(body)

    def unpack(fmt):
        return struct.unpack(fmt, stream.read(struct.calcsize(fmt)))

    def strings():
        return [stream.read(unpack(">H")[0]).decode("utf-8") for _ in range(unpack(">H")[0])]

    magic, radius, version = unpack(">4sHI")
    assert (magic, version) == (b"CTS1", 3465)
    palette, parts = ["minecraft:air", *strings()], strings()
    cells = {}
    for _ in range(unpack(">I")[0]):
        stage, x, y, z, count = unpack(">BhhhH")
        for _ in range(count):
            local, material, part = unpack(">HBH")
            pos = (16*x+(local&15), 16*y+(local>>8), 16*z+((local>>4)&15))
            assert local < 4096 and pos not in cells and max(map(abs,pos)) <= radius
            cells[pos] = (stage, palette[material], parts[part])
    assert not stream.read()
    return cells


def read_editor(path):
    data = nbtlib.load(path, gzipped=True)
    assert int(data["MinecraftDataVersion"]) == 3465
    occupied = {}
    for region in data["Regions"].values():
        px,py,pz = (int(region["Position"][axis]) for axis in "xyz")
        w,h,length = (int(region["Size"][axis]) for axis in "xyz")
        palette = []
        for entry in region["BlockStatePalette"]:
            block = str(entry["Name"])
            properties = entry.get("Properties")
            if properties:
                block += "[" + ",".join(f"{key}={value}" for key,value in sorted(properties.items())) + "]"
            palette.append(block)
        bits = max(2, (len(palette)-1).bit_length())
        words = [int(word)&((1<<64)-1) for word in region["BlockStates"]]
        assert palette[0] == "minecraft:air"
        for i in range(w*h*length):
            word, shift = divmod(i*bits, 64)
            value = words[word] >> shift
            if shift+bits > 64:
                value |= words[word+1] << (64-shift)
            state = value & ((1<<bits)-1)
            if state:
                y, zx = divmod(i, w*length)
                z, x = divmod(zx, w)
                pos = (px+x, py+y, pz+z)
                assert pos not in occupied
                occupied[pos] = palette[state]
    assert len(occupied) == int(data["Metadata"]["TotalBlocks"])
    return occupied


def check_failures():
    model = Structure("small")
    model.part("fixture", 1)
    model.put((2,2,2), "truss", "terminal", required=True)
    model.air[(1,1,1)] = "fixture_clearance"
    cases = (
        ((65,0,0), "outside preset bounds"),
        ((1,1,1), "obstructs fixture_clearance"),
        ((2,2,2), "conflicts with fixture"),
    )
    for pos, message in cases:
        try:
            model.put(pos, "hull", "terminal", required=True)
        except ValueError as error:
            assert message in str(error)
        else:
            raise AssertionError(f"missed fixture: {message}")
    return [message for _, message in cases]


def check_walkways(size, by_cell):
    preset = definition("assembly")["presets"][size]
    frames = preset["frames"]
    end = preset["radius"] - 3
    main_floor = definition("maintenance")["floor"]
    floors = {sign * (inner + outer) // 2 - 4
              for inner, outer in zip(frames, frames[1:]) for sign in (-1, 1)}
    routes = {floor: {(x, z) for x in (-15, 15) for z in (-15, 15)} for floor in floors}
    routes[main_floor] = {(-end, 0), (end, 0), (0, -end), (0, end)}
    for floor, destinations in routes.items():
        def block(x, y, z):
            return by_cell.get((x, y, z), (None, "minecraft:air"))[1]

        def walkable(x, z):
            return (block(x, floor, z) not in ("minecraft:air", "minecraft:iron_bars")
                    and all(block(x, floor+h, z) == "minecraft:air" for h in (1, 2)))

        start = (3, -2)
        assert walkable(*start), (size, floor, "ladder exit")
        seen = {start}
        cells = deque([start])
        while cells and not destinations <= seen:
            x, z = cells.popleft()
            for step in ((x-1, z), (x+1, z), (x, z-1), (x, z+1)):
                if step not in seen and walkable(*step):
                    seen.add(step)
                    cells.append(step)
        assert destinations <= seen, (size, floor, destinations - seen)
    return len(routes)


def verify_orbital(folder, assets=None, pack=None):
    from orbital_asset_checks import read_zip, validate
    from orbital_material_layout import builder_properties, duct_parts

    start = time.perf_counter()
    runtime = read_runtime(folder / "binary/orbital.cts")
    loaded = time.perf_counter()
    source = json.loads((folder / "orbital-structure.json").read_text(encoding="utf-8"))
    solids = {(x,y,z): (stage,state,part) for x,y,z,state,part,stage in source["blocks"]}
    air = {(x,y,z): (9,"minecraft:air",part) for x,y,z,part in source["air"]}
    assert len(solids) == len(source["blocks"]) and len(air) == len(source["air"])
    assert not solids.keys() & air.keys()
    assert runtime == solids | air
    editor = read_editor(folder / "chaos-orbital.litematic")
    assert editor == {p: data[1] for p,data in solids.items()}
    anchors = source["anchors"]
    manifest = folder / "binary/orbital-anchors.tsv"
    rows = [line.split("\t") for line in manifest.read_text(encoding="utf-8").splitlines()]
    assert len(rows) == len(anchors)
    assert {key: {"position": [int(x), int(y), int(z)], "block": block, "module": module,
                  "matrix_blocks": int(capacity)}
            for key, x, y, z, block, module, capacity in rows} == anchors
    for prefix, count in (("cluster_",32),("node_",8),("shell_",24),("capture_",4),("extractor_",6),("ring_",3)):
        assert sum(k.startswith(prefix) for k in anchors) == count, prefix
    for anchor in anchors.values():
        assert solids[tuple(anchor["position"])][1:] == (anchor["block"],anchor["module"])
    for key, module in (("controller", "command_bridge"), ("facility_relay", "command_bridge"),
                        ("facility_data", "data_storage_bay"), ("facility_samples", "sample_storage_bay")):
        assert anchors[key]["module"] == module
        assert any(part == module + "_access" for _, _, part in air.values())
    assets = assets or folder / "assets/assets/gt_shanhai"
    material_verification = validate(assets)
    blocks = definition("orbital-devices")
    assert len(blocks) >= 28
    from orbital import OrbitalStructure

    palette = OrbitalStructure().palette
    assert {c[1] for c in solids.values()} == {state for state, _ in palette.values()}
    for key in blocks:
        for relative in ("blockstates","models/block","models/item"):
            assert (assets / relative / f"chaos_{key}.json").is_file(), key
    builder = folder / "chaos-orbital-builder.litematic"
    builder_count = None
    if pack:
        assert builder.is_file(), builder
    if builder.is_file():
        edit = read_editor(builder)
        scene = {pos: (block.removeprefix("gt_shanhai:chaos_"), "north") for pos, block in editor.items()}
        assert edit.keys() == editor.keys()
        variants = {}
        for pos, state in edit.items():
            props = builder_properties(scene, pos)
            builder_state = editor[pos]
            if props:
                builder_state += "[" + ",".join(f"{k}={v}" for k, v in sorted(props.items())) + "]"
            assert state == builder_state, (pos, state, builder_state)
            variants[state] = props
        builder_count = len(edit)
        if pack:
            sprites, files = read_zip(pack)
            assert len(sprites) == material_verification["base"] + material_verification["masks"]

            def matches(when, props):
                if "OR" in when:
                    return any(matches(option, props) for option in when["OR"])
                return all(props.get(k) in v.split("|") for k, v in when.items())

            for state, props in variants.items():
                if not state.startswith("gt_shanhai:"):
                    continue
                block = state.partition("[")[0].split(":")[1]
                spec = json.loads(files[f"assets/gt_shanhai/blockstates/{block}.json"])
                if "multipart" in spec:
                    active = [part["apply"]["model"] for part in spec["multipart"] if matches(part.get("when", {}), props)]
                    if block == "chaos_matrix":
                        assert len(active) == 6, (state, len(active))
                    else:
                        expected = [f"gt_shanhai:block/chaos_{name}" for name in duct_parts(block[6:], props)]
                        assert sorted(active) == sorted(expected), (state, active, expected)
                elif props:
                    assert f"facing={props['facing']}" in spec["variants"], state
    result = {
        "solid_coordinates": len(solids), "air_coordinates": len(air),
        "editor_coordinates": len(editor), "builder_coordinates": builder_count, "anchors": len(anchors),
        "textures": material_verification["base"] + material_verification["masks"],
        "emissive_masks": material_verification["masks"], "materials": material_verification,
        "archive_decode_seconds": round(loaded-start,3), "verification_seconds": round(time.perf_counter()-start,3),
    }
    (folder / "orbital-verification.json").write_text(json.dumps(result,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(result))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--orbital", action="store_true")
    parser.add_argument("--assets", type=Path)
    parser.add_argument("--builder-pack", type=Path)
    args = parser.parse_args()
    if args.orbital:
        verify_orbital(args.folder, args.assets, args.builder_pack)
        return
    result = {"rejected_fixtures": check_failures(), "presets": {}}
    for size in definition("assembly")["presets"]:
        stats = json.loads((args.folder / f"{size}-statistics.json").read_text(encoding="utf-8"))
        by_cell = read_runtime(args.folder / "binary" / f"{size}.cts")
        editor = read_editor(args.folder / f"chaos-{size}.litematic")
        assert all(by_cell[pos][1] == state for pos, state in editor.items())
        assert len(editor) == stats["solid_blocks"]
        assert len(by_cell)-len(editor) == stats["air_predicates"]
        assert sum(state=="minecraft:air" for _, state, _ in by_cell.values()) == stats["air_predicates"]
        for x in range(14,25):
            assert by_cell[(x,-1,1)][:2] == (9, "minecraft:air")
        assert dict(Counter(str(stage) for stage, _, _ in by_cell.values() if stage != 9)) == stats["stages"]
        result["presets"][size] = {"editor_blocks": len(editor), "runtime_cells": len(by_cell),
                                   "exact_match": True, "connected_walkway_floors": check_walkways(size, by_cell)}
        if size == "standard":
            quadrants = {}
            for x in (0,1):
                for z in (0,1):
                    panel = read_editor(args.folder / f"chaos-standard-assembled-q{x}{z}.litematic")
                    assert not quadrants.keys() & panel.keys()
                    quadrants.update(panel)
            assert quadrants == editor
            for stage in range(1,9):
                layer = read_editor(args.folder / f"chaos-standard-s{stage:02}.litematic")
                assert layer == {pos: state for pos, (id, state, _) in by_cell.items() if id == stage}
                if stage != 3:
                    continue
                registered = set()
                for path in sorted(args.folder.glob("chaos-standard-s03-octant-*.litematic")):
                    octant = read_editor(path)
                    assert not registered.intersection(octant)
                    assert all(layer[pos] == state for pos, state in octant.items())
                    registered.update(octant)
                assert registered == layer.keys()
    module = read_editor(args.folder / "chaos-matrix-module.litematic")
    assert tuple(max(p[i] for p in module)-min(p[i] for p in module)+1 for i in range(3)) == (9,9,17)
    result["verified_standard_stage_files"] = 8
    result["verified_frame_octants"] = 8
    result["verified_assembled_quadrants"] = 4
    result["standalone_module_blocks"] = len(module)
    path = args.folder / "artifact-verification.json"
    path.write_text(json.dumps(result, indent=2)+"\n", encoding="utf-8")
    print(json.dumps(result))


if __name__ == "__main__":
    main()
