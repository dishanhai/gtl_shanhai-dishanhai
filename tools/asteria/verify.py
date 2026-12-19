"""Check the shipped R5 binary meshes against the original voxel grid at all cut times."""
from collections import Counter
import gzip
import json
import struct
import zipfile

import numpy as np
from PIL import Image

from bake import ASSETS, BLOCK, DESIGN, MATERIALS, GLASS, FRAMES, atlas, service_panel
from blocks import DATA


def check_render_only_body():
    """No mining stage can require a physical block inside the asteroid's local grid."""
    raw = gzip.decompress((DATA / "asteria/rings.bin.gz").read_bytes())
    magic, count = struct.unpack_from(">4sI", raw)
    assert magic == b"ASB1" and count > 0 and len(raw) == 8 + count * BLOCK.itemsize
    layout = np.frombuffer(raw, dtype=BLOCK, offset=8)
    positions = layout["xyz"].astype(np.int32)
    assert not np.any(np.all((positions >= -48) & (positions < 48), axis=1))
    ore = read("depletion")
    assert not np.intersect1d(layout["material"], ore[:, 3]).size
    print("Asteroid grid clear of structural positions and material IDs", count, "real cells")


def read(part):
    raw = gzip.decompress((ASSETS / f"{part}.bin.gz").read_bytes())
    magic, count = struct.unpack_from(">4sI", raw)
    if part == "depletion":
        assert magic == b"ASD1" and len(raw) == 8 + count*6
        return np.array(list(struct.iter_unpack(">bbbBH", raw[8:])), dtype=np.int32)
    # Read four big-endian integers per record, like the client's RGBA32UI driver.
    assert magic == b"ASR1" and 0 < count <= 512000 and len(raw) == 8 + count*16
    w = np.frombuffer(raw, dtype=">u4", offset=8).reshape(count, 4).astype(np.uint32)
    return np.column_stack([
        (w[:, 0] >> 16).astype(np.int16), w[:, 0].astype(np.int16), (w[:, 1] >> 16).astype(np.int16),
        w[:, 1] >> 8 & 255, w[:, 1] & 255, w[:, 2] >> 16, w[:, 2] >> 8 & 255, w[:, 2] & 255,
        w[:, 3] >> 16, w[:, 3] & 65535,
    ]).astype(np.int32)


def check_part(part, rows, tiles):
    data = read(part)
    if part in ("equator", "bridge"):
        glass = read("equator_glass" if part == "equator" else "windows")
        assert np.all(glass[:, 4] == GLASS) and not np.any(data[:, 4] == GLASS)
        data = np.concatenate([data, glass])
    assert np.all((data[:, 3] >= 0) & (data[:, 3] < 6))
    assert np.all((data[:, 4] >= 0) & (data[:, 4] < len(MATERIALS)))
    base, speed, stride = tiles[data[:, 4]].T
    offset = data[:, 5] - base
    assert np.array_equal(data[:, 6], speed)
    assert np.all((offset >= 0) & (offset <= 46*stride) & (offset % np.maximum(1, stride) == 0))
    assert np.all(data[:, 5] <= 16368) and np.all(data[:, 7] > 0)
    assert np.all(data[:, 8] < data[:, 9])
    pos = np.array([r[:3] for r in rows], dtype=np.int32)
    ids = np.array([MATERIALS.index(r[3]) for r in rows], dtype=np.int32)
    if part == "asteroid":
        cells = read("depletion")
        assert np.array_equal(cells[:, :3], pos) and np.array_equal(cells[:, 3], ids)
        assert np.all(np.abs(pos) < 48)
        end = cells[:, 4]
        assert end.min() > 0
        assert np.array_equal(pos[end == 65535], [[0, 0, 0]])
        assert np.all(np.diff(data[:, 8]) >= 0)
    else:
        end = np.full(len(rows), 65535, dtype=np.int32)
    low = pos.min(0) - 1
    bounds = pos.max(0) - low + 2
    grid = np.full(bounds, -1, dtype=np.int32)
    grid[tuple((pos-low).T)] = np.arange(len(rows))
    assert np.count_nonzero(grid >= 0) == len(rows)
    for face, (normal, _, _) in enumerate(FRAMES):
        # Every possible exterior face has exactly one interval. Checking both
        # endpoints proves the entire timeline, including same-tick removals.
        neighbor = grid[tuple((pos+normal-low).T)]
        transparent = (ids != GLASS) & (ids[neighbor] == GLASS)
        start = np.where((neighbor < 0) | transparent, 0, end[neighbor])
        expected = np.flatnonzero(start < end)
        records = data[data[:, 3] == face]
        owners = grid[tuple((records[:, :3]-low).T)]
        assert np.array_equal(np.sort(owners), expected), f"Missing or duplicate face in {part} {face}"
        assert np.array_equal(records[:, 4], ids[owners])
        assert np.array_equal(records[:, 8], start[owners])
        assert np.array_equal(records[:, 9], end[owners])
    print(part, len(rows), "voxels", len(data), "face intervals")
    if part == "asteroid":
        active = np.cumsum(np.bincount(data[:, 8], minlength=65536) -
                           np.bincount(data[:, 9], minlength=65536))
        assert active[0] == 22594 and active[-1] == 0 and active[:-1].min() > 0
        assert np.all(np.bincount(end, minlength=65536)[1:] > 0)
        print("Active face peak", int(active.max()), "at step", int(active.argmax()))
        print("Surface mineral IDs", Counter(data[data[:, 8] == 0, 4].tolist()))


def main():
    if not __debug__:
        raise RuntimeError("Verification requires assertions")
    check_render_only_body()
    motion = json.loads((DESIGN / "motion.json").read_bytes())
    image, tiles = atlas(motion)
    assert (ASSETS / "atlas.png").read_bytes() == image
    with Image.open(ASSETS / "atlas.png") as atlas_image:
        assert atlas_image.size == (2048, 2048) and atlas_image.mode == "RGBA"
    with gzip.open(DESIGN.parent/"GTSH/bridge-v3/field.json.gz") as source:
        bridge = json.load(source)
        control, sockets = service_panel(np.array([r[:3] for r in bridge]))
        assert bridge[control][3] == "helm" and len(sockets) == 26
        for i in sockets:
            bridge[i][3] = "plating"
        check_part("bridge", bridge, tiles)
    with zipfile.ZipFile(DESIGN / "parts.zip") as archive:
        for part, count in motion["parts"].items():
            rows = json.loads(archive.read(part+".json"))
            assert len(rows) == count
            check_part(part, rows, tiles)
            del rows


if __name__ == "__main__":
    main()
