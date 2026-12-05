"""Pack the three CTS presets and orbital rendering topology for the Forge JAR."""

import argparse
import gzip
import hashlib
import json
import lzma
import math
import struct
from pathlib import Path

PRESETS = ("small", "standard", "full")
VECTORS = dict(up=(0, 1, 0), down=(0, -1, 0), east=(1, 0, 0), west=(-1, 0, 0),
               north=(0, 0, -1), south=(0, 0, 1))
SCALE = 100000


def integer(out, value):
    while value >= 128:
        out.append((value & 127) | 128)
        value >>= 7
    out.append(value)


def delta(out, value):
    integer(out, 2 * value if value >= 0 else -2 * value - 1)


def parts(*fields):
    return struct.pack(f">{len(fields)}I", *map(len, fields)) + b"".join(fields)


def legacy_cts(encoded):
    return gzip.decompress(encoded) if encoded.startswith(b"\x1f\x8b") else encoded


def structure(encoded):
    raw = legacy_cts(encoded)
    if raw[:4] != b"CTS1" or hashlib.sha256(raw[:-32]).digest() != raw[-32:]:
        raise ValueError("Invalid CTS1 input")
    cursor = 10
    for _ in range(2):
        count, = struct.unpack_from(">H", raw, cursor)
        cursor += 2
        for _ in range(count):
            length, = struct.unpack_from(">H", raw, cursor)
            cursor += 2 + length
    groups, = struct.unpack_from(">I", raw, cursor)
    cursor += 4
    head = raw[:cursor]
    headers, cells, materials, owners = (bytearray() for _ in range(4))
    for _ in range(groups):
        header = raw[cursor:cursor + 9]
        stage, _, _, _, count = struct.unpack(">BhhhH", header)
        headers.extend(header)
        cursor += 9
        previous = -1
        for cell, material, owner in struct.iter_unpack(">HBH", raw[cursor:cursor + count * 5]):
            integer(cells, cell - previous - 1)
            previous = cell
            if stage != 9:
                materials.append(material)
            integer(owners, owner)
        cursor += count * 5
    if cursor != len(raw) - 32:
        raise ValueError("Unexpected CTS1 contents")
    return parts(head, headers, cells, materials, owners, raw[-32:])


def fixed(value):
    result = round(value * SCALE)
    if result / SCALE != value or (value == 0 and math.copysign(1, value) < 0):
        raise ValueError(f"Cannot encode {value!r} as an exact orbital coordinate")
    return result


def slot(table, values, key):
    if key not in table:
        table[key] = len(values)
        values.append(key)
    return table[key]


def phase_prediction(kind, cell, normal, sector):
    x, y, z = cell
    if kind != "DYSON_SHELL_SURFACE":
        phase = ((x * 73856093 ^ y * 19349663 ^ z * 83492791) & 1023) / 1024
        return round(phase * SCALE)
    radial = sum(a * b for a, b in zip(cell, normal))
    phase = y * .014 + math.atan2(z, x) * .45 + sector * .113 + (.15 if radial < 0 else 0)
    return round((phase % 1) * SCALE)


def topology(encoded):
    layout = json.loads(gzip.decompress(encoded))
    if layout["version"] != 1:
        raise ValueError("Invalid orbital effect topology input")
    paths, counts = [], bytearray()
    path_axes = [bytearray() for _ in range(3)]
    for row in layout["paths"]:
        points = row[5]
        paths.append(row[:5] + [None] + row[6:])
        integer(counts, len(points))
        previous = [0, 0, 0]
        for point in points:
            for axis, value in enumerate(point):
                current = fixed(value)
                delta(path_axes[axis], current - previous[axis])
                previous[axis] = current

    labels, offsets, label_ids, offset_ids = [], [], {}, {}
    label_column, exceptions = bytearray(), bytearray()
    cells = [bytearray() for _ in range(3)]
    fractions = [bytearray() for _ in range(3)]
    previous_cell = [0, 0, 0]
    previous_exception = -1
    for row_id, row in enumerate(layout["surfaces"]):
        kind, owner, sector, index, material, point, face, phase = row
        normal = VECTORS[face]
        label = kind, owner, sector, index, material, face
        integer(label_column, slot(label_ids, labels, label))
        cell = []
        for axis, value in enumerate(point):
            coordinate = fixed(value)
            block = (coordinate - 50200 * normal[axis] + 50000) // SCALE
            integer(fractions[axis], slot(offset_ids, offsets, coordinate - block * SCALE))
            delta(cells[axis], block - previous_cell[axis])
            previous_cell[axis] = block
            cell.append(block)
        value = fixed(phase)
        if phase_prediction(kind, cell, normal, sector) != value:
            integer(exceptions, row_id - previous_exception - 1)
            integer(exceptions, value)
            previous_exception = row_id
    metadata = json.dumps({"version": 1, "anchors": layout["anchors"], "paths": paths},
                          separators=(",", ":")).encode("ascii")
    dictionary = json.dumps([labels, offsets, len(layout["surfaces"])], separators=(",", ":")).encode("ascii")
    return parts(metadata, counts, *path_axes, dictionary, label_column, *cells, *fractions, exceptions)


def pack(source, output):
    sections = [structure((source / f"{name}.cts").read_bytes()) for name in PRESETS]
    sections.append(topology((source / "orbital-effects.json.gz").read_bytes()))
    filters = [{"id": lzma.FILTER_LZMA2, "preset": 9 | lzma.PRESET_EXTREME, "dict_size": 4 << 20,
                "lc": 0, "lp": 0, "pb": 0}]
    blocks = [lzma.compress(section, check=lzma.CHECK_SHA256, filters=filters) for section in sections]
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_bytes(b"CHB2" + parts(*blocks))
    print(f"Chaos runtime: {output.stat().st_size} bytes ({', '.join(map(str, map(len, blocks)))})")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    pack(args.source, args.output)
