"""Build full and incremental Sponge v2 schematics from the same north-facing Java layout."""

import argparse
from collections import Counter
import gzip
import io
import json
import os
from pathlib import Path
import subprocess
import tempfile

import nbtlib as nbt


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
PACKAGE = "com.dishanhai.gt_shanhai.common.machine.starfall"
SOURCE = ROOT / "src/main/java" / PACKAGE.replace(".", "/") / "StarfallSpearLayout.java"
MODEL = ROOT / "src/main/resources/assets/gt_shanhai/models/obj/starfall_spear/starfall_spear.obj"
SHELL = {role: "gt_shanhai:starfall_spear_" + name for role, name in
         zip("CREO", ("casing", "ring", "emitter", "obelisk"), strict=True)}
REAL = {" ": "minecraft:air", "~": "gt_shanhai:starfall_spear[facing=north,server_tick=false]", **SHELL}
MARKERS = {" ": "minecraft:air", "~": "minecraft:diamond_block", "#": "minecraft:diamond_ore", **SHELL}


def read_layout():
    home = os.environ.get("JAVA_HOME")
    javac, java = (Path(home) / "bin" / tool if home else tool for tool in ("javac", "java"))
    with tempfile.TemporaryDirectory(dir=HERE) as classes:
        subprocess.run([javac, "--release", "17", "-proc:none", "-encoding", "UTF-8", "-d", classes,
                        SOURCE, HERE / "ExportLayout.java"], check=True)
        return json.loads(subprocess.check_output([java, "-cp", classes, PACKAGE + ".ExportLayout"]))


def stages(layout):
    with MODEL.open(encoding="utf-8") as source:
        objects = {line[2:].strip() for line in source if line.startswith("o ")}
    orbit = sorted(name for name in objects if name.startswith("orbit_"))
    parts = {row[5] for row in layout["cells"]}
    if parts != objects.difference(orbit):
        raise ValueError(f"layout and model disagree on parts: {parts ^ objects.difference(orbit)}")
    if {row[4] for row in layout["cells"]} != {1, 2, 3, 4}:
        raise ValueError("expected four non-empty construction stages")
    result = []
    cumulative = 0
    for number in range(1, 5):
        cells = [row for row in layout["cells"] if row[4] == number]
        cumulative += len(cells)
        stem = f"starfall_spear_stage_{number}"
        stage = {
            "stage": number,
            "schematic": stem + (".schem" if number == 1 else "_delta.schem"),
            "added": len(cells), "cumulative": cumulative,
            "counts": dict(Counter(row[3] for row in cells)),
            "parts": dict(Counter(row[5] for row in cells)),
        }
        if number == 1:
            stage["markers"] = stem + "_markers.schem"
            stage["model_only"] = orbit
        result.append(stage)
    if sum(len(s["parts"]) for s in result) != len(parts):
        raise ValueError("a physical part is assigned to more than one stage")
    return result


def encode(layout, states, cells, delta):
    w, h, d = layout["size"]
    cx, cy, cz = layout["controller"]
    offset = (-cx, -cy, -cz)
    ids = {role: i for i, role in enumerate(states)}
    # All palette indices fit in one unsigned VarInt byte.
    if len(ids) > 128 or ids[" "] != 0:
        raise ValueError("expected a small palette starting with air")
    data = bytearray(w * h * d)
    for dx, dy, dz, role, _, _ in cells:
        x, y, z = dx + cx, dy + cy, dz + cz
        if not (0 <= x < w and 0 <= y < h and 0 <= z < d):
            raise ValueError(f"out of bounds: {(dx, dy, dz)}")
        i = x + w * (z + d * y)
        if data[i] or role not in "~CREO":
            raise ValueError(f"duplicate or unexpected cell: {(dx, dy, dz, role)}")
        data[i] = ids[role]
    if data.count(ids["~"]) != (0 if delta else 1) or data[cx + w * (cz + d * cy)] != (0 if delta else ids["~"]):
        raise ValueError("expected one controller at the origin for base files and none for deltas")
    doc = nbt.File({
        "Version": nbt.Int(2), "DataVersion": nbt.Int(3465),
        "Width": nbt.Short(w), "Height": nbt.Short(h), "Length": nbt.Short(d),
        "Offset": nbt.IntArray(offset),
        "Metadata": nbt.Compound({"WEOffset" + axis: nbt.Int(value) for axis, value in zip("XYZ", offset)}),
        "PaletteMax": nbt.Int(len(ids)),
        "Palette": nbt.Compound({name: nbt.Int(ids[role]) for role, name in states.items()}),
        "BlockData": nbt.ByteArray(data),
        "BlockEntities": nbt.List[nbt.Compound](), "Entities": nbt.List[nbt.Compound](),
    }, root_name="Schematic")
    out = io.BytesIO()
    doc.write(out)
    return out.getvalue()


def export(name, layout, states, check, stage=0):
    cells = [row for row in layout["cells"] if not stage or row[4] == stage]
    expected = encode(layout, states, cells, delta=stage > 1)
    path = HERE / name
    if not check:
        buffer = io.BytesIO()
        with gzip.GzipFile(fileobj=buffer, mode="wb", mtime=0) as stream:
            stream.write(expected)
        if not path.exists() or path.read_bytes() != buffer.getvalue():
            path.write_bytes(buffer.getvalue())
    raw = gzip.decompress(path.read_bytes())
    if raw != expected:
        raise SystemExit(f"{name} differs from the Java layout or palette")
    doc = nbt.File.parse(io.BytesIO(raw))
    palette = {int(i): state for state, i in doc["Palette"].items()}
    data = doc["BlockData"]
    placed = {int(index): palette[data[index]] for index in data.nonzero()[0]}
    print(f"{name}: {layout['size']}, {len(placed)} blocks")
    return placed


def manifest(layout, steps, check):
    header = {
        "size": layout["size"], "controller": layout["controller"],
        "offset": [-v for v in layout["controller"]], "facing": "north",
        "required_air_count": len(layout["air"]),
        "roles": {key: value for key, value in REAL.items() if key != " "},
        "stages": steps,
        "columns": ["dx", "dy", "dz", "role", "stage", "part"],
    }
    path = HERE / "stages.json"
    if not check:
        # Keep one row per physical block for readable diffs.
        rows = ",\n".join("    " + json.dumps(row) for row in layout["cells"])
        text = json.dumps(header, indent=2)[:-2] + ',\n  "cells": [\n' + rows + '\n  ]\n}\n'
        path.write_text(text, encoding="utf-8", newline="\n")
    if json.loads(path.read_text(encoding="utf-8")) != {**header, "cells": layout["cells"]}:
        raise SystemExit("stages.json differs from the Java layout or model")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify existing files without replacing them")
    parser.add_argument("--layout-json", type=Path, help="optional controller-relative cell list")
    parser.add_argument("--air-json", type=Path, help="optional controller-relative required air positions")
    args = parser.parse_args()
    layout = read_layout()
    steps = stages(layout)
    full = export("starfall_spear.schem", layout, REAL, args.check)
    markers = export("starfall_spear_markers.schem", layout, MARKERS, args.check)
    assembled, marked = {}, {}
    for step in steps:
        number = step["stage"]
        added = export(step["schematic"], layout, REAL if number == 1 else MARKERS, args.check, number)
        if number == 1:
            marked = export(step["markers"], layout, MARKERS, args.check, number)
        if assembled.keys() & added.keys():
            raise SystemExit(f"stage {number} overlaps a previous stage")
        assembled.update(added)
        if number > 1:
            marked.update(added)
    if assembled != full or marked != markers:
        raise SystemExit("non-air union of the four stages differs from the full schematics")
    manifest(layout, steps, args.check)
    for path, rows in ((args.layout_json, [row[:4] for row in layout["cells"]]), (args.air_json, layout["air"])):
        if not path:
            continue
        if not args.check:
            path.write_text(json.dumps(rows, separators=(",", ":")), encoding="utf-8")
        if json.loads(path.read_text(encoding="utf-8")) != rows:
            raise SystemExit(f"{path} differs from the Java layout")
        print(f"{path}: {len(rows)} entries")


if __name__ == "__main__":
    main()
