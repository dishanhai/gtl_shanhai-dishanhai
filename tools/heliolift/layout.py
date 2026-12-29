"""Compile the checked Lite designs for both sides of Forge. Use --check for a read-only comparison."""
from argparse import ArgumentParser
import gzip
from io import BytesIO
import json
import math
from pathlib import Path
import struct
import sys
import zlib

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
DESIGN = ROOT / "design/heliolift"
TARGET = ROOT / "src/main/resources/data/gt_shanhai/heliolift"
sys.path.insert(0, str(DESIGN / "tools"))
from check_blueprint import require
from materials import FACES, PANELS
from relink import Plan

# Count, horizontal and vertical half extents, lower tower beacon Y, beam count.
SPECS = {
    "Standard": (29130, (63, 60, 63), -60, 6),
    "AB": (45141, (77, 74, 72), -73, 8),
    "O": (60662, (92, 88, 86), -86, 8),
}


def ray_cells(start, end):
    """Walk the open segment between two lens faces, including diagonal stair steps."""
    cuts = {0.0, 1.0}
    for a, b in zip(start, end, strict=True):
        if a != b:
            for edge in range(math.floor(min(a, b)), math.ceil(max(a, b))):
                t = (edge + 0.5 - a) / (b - a)
                if 0 < t < 1:
                    cuts.add(t)
    ordered = sorted(cuts)
    return [tuple(math.floor(a + (b - a) * ((lo + hi) / 2) + 0.5)
                  for a, b in zip(start, end, strict=True)) for lo, hi in zip(ordered, ordered[1:])]


def write_beam(out, beam, world, occupied):
    ends = []
    for field, contact in (("sources", "start"), ("sinks", "end")):
        (trigger,) = beam[field]
        x, y, z, kind = trigger
        pos = x, y, z
        require(pos not in occupied and kind == "flare" and world.get(pos) == ("flare", 0),
                f"missing or shared lens at {pos}")
        occupied.add(pos)
        point = beam[contact]
        require(all(map(math.isfinite, point)) and
                max(abs(p - v) for p, v in zip(point, pos, strict=True)) == 0.5,
                f"beam misses the surface at {pos}")
        out.write(struct.pack(">bbb", *pos))
        ends.append(point)
    start, end = ends
    require(np.dot(start, end) > np.dot(start, start) and np.linalg.norm(np.cross(start, end)) < 1e-5,
            "expected a radial beam facing away from the star")
    path = list(map(tuple, beam["path"]))
    require(0 < len(path) <= 32 and path == ray_cells(start, end), "invalid beam path")
    out.write(struct.pack(">6dB", *start, *end, len(path)))
    for pos in path:
        require(pos not in world and pos not in occupied, f"obstructed beam at {pos}")
        occupied.add(pos)
        out.write(struct.pack(">bbb", *pos))


def compile_tier(name, beams):
    count, half, anchor_y, beam_count = SPECS[name]
    plan = Plan(DESIGN / "Lite" / (name + ".litematic"))
    require(len(plan.xyz) == count and len(beams) == beam_count, f"{name}: wrong counts")
    require(np.array_equal(plan.xyz.min(0), -np.array(half)) and np.array_equal(plan.xyz.max(0), half),
            f"{name}: bounds changed")
    xyz = plan.xyz
    order = np.lexsort((xyz[:, 0], xyz[:, 2], xyz[:, 1]))
    world = {tuple(pos): FACES[i - 1] for pos, i in zip(xyz[order].tolist(), plan.face[order], strict=True)}
    anchor = (0, anchor_y, 0)
    require(len(world) == count and world.get(anchor) == ("flare", 0), f"{name}: bad tower beacon")
    names = sorted({key for key, _ in world.values()})
    require(len(names) == 16 and not {"jet", "plasma"}.intersection(names), f"{name}: invalid materials")

    # HLL1: big-endian header, UTF-8 palette, four signed-byte columns,
    # followed by the lens pairs, exact contact points and ordered air cells.
    out = BytesIO()
    out.write(struct.pack(">4sIB", b"HLL1", count, len(names)))
    for key in names:
        out.write(struct.pack(">H", len(key)) + key.encode("ascii") + bytes([PANELS.get(key, 1)]))
    tags = {key: i << 2 for i, key in enumerate(names)}
    out.write(xyz[order].T.astype(np.int8).tobytes())
    out.write(bytes(tags[key] | panel for key, panel in world.values()))
    out.write(bytes([beam_count]))
    occupied = {anchor}
    for beam in beams:
        write_beam(out, beam, world, occupied)

    # Hash the logical rows independently of the binary encoding for the Java regression.
    rows = b"".join(struct.pack(">bbbB", *pos, panel) + key.encode("ascii") + b"\0"
                    for pos, (key, panel) in world.items())
    print(f"{name}: {count} cells, {beam_count} beams, row CRC32 {zlib.crc32(rows):08x}")
    return out.getvalue()


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    beams = json.loads((DESIGN / "Lite/Live/beams.json").read_text(encoding="utf-8"))
    layouts = {name: compile_tier(name, beams[name]["beams"]) for name in SPECS}
    for name, raw in layouts.items():
        target = TARGET / (name.lower() + ".bin.gz")
        if not args.check:
            TARGET.mkdir(parents=True, exist_ok=True)
            with target.open("wb") as stream, gzip.GzipFile(filename="", fileobj=stream, mode="wb", mtime=0) as gz:
                gz.write(raw)
        require(gzip.decompress(target.read_bytes()) == raw, f"{name}: stale or corrupt resource")


if __name__ == "__main__":
    main()
