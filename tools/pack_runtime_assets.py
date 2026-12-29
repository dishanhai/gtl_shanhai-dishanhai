"""Compact release resources while retaining the original assets for tools and tests."""
import argparse
import gzip
import io
import lzma
from pathlib import Path
import re
import shutil
import struct
import zlib

from asteria import columns

ASSETS = "assets/gt_shanhai/"
DIRECT = (
    *(ASSETS + "text_binary/" + name + ".bin" for name in ("lang", "markdown", "catalog")),
    ASSETS + "repose/cabin.mesh",
    ASSETS + "shaders/loading/genesis/fire-field.bin",
    "data/gt_shanhai/recipe_binary/recipes.bin",
)
BLOCK_LIMIT = 256 * 1024
OBSERVATORY_COLUMN_ROWS = 65536
BLOCK_TEXTURES = {"chaos", "chaos_idle", "connected", "heliolift_ctm", "machine", "multiblock"}


def xz(data, dictionary=BLOCK_LIMIT):
    return lzma.compress(data, check=lzma.CHECK_CRC64, filters=[
        {"id": lzma.FILTER_LZMA2, "preset": 9 | lzma.PRESET_EXTREME, "dict_size": dictionary},
    ])


def compact_png(data):
    """Recompress the filtered samples, retaining every non-IDAT chunk."""
    out = io.BytesIO()
    out.write(data[:8])
    chunks = []
    scan = io.BytesIO(data[8:])
    while header := scan.read(8):
        length, kind = struct.unpack(">I4s", header)
        contents = scan.read(length + 4)
        chunks.append((kind, header + contents))
    if any(kind == b"acTL" for kind, _ in chunks):
        return data
    idats = [chunk[8:-4] for kind, chunk in chunks if kind == b"IDAT"]
    samples = zlib.decompress(b"".join(idats))
    compressed = zlib.compress(samples, 9)
    if len(compressed) + 12 >= sum(map(len, idats)) + 12 * len(idats):
        return data
    assert zlib.decompress(compressed) == samples
    first = True
    for kind, chunk in chunks:
        if kind != b"IDAT":
            out.write(chunk)
        elif first:
            first = False
            payload = b"IDAT" + compressed
            out.write(struct.pack(">I", len(compressed)) + payload + struct.pack(">I", zlib.crc32(payload)))
    return out.getvalue()


def pack_groups(root, groups, write):
    blocks = []
    index = io.BytesIO()
    for group in groups:
        payload = bytearray()
        for path in sorted(group):
            data = (root / (ASSETS + path)).read_bytes()
            if payload and len(payload) + len(data) > BLOCK_LIMIT:
                blocks.append(xz(payload))
                payload.clear()
            name = path.encode("utf-8")
            index.write(struct.pack(">HIII", len(name), len(blocks), len(payload), len(data)))
            index.write(name)
            payload.extend(data)
        if payload:
            blocks.append(xz(payload))
    entries = xz(index.getvalue())
    write(ASSETS + "runtime/client.pack", b"GSRA" + struct.pack(">III", 1, len(entries), len(blocks))
          + entries + b"".join(struct.pack(">I", len(block)) + block for block in blocks))


def position_runs(data):
    """Fold distant repeats across the three position columns before gzip."""
    # Leave nearby matches to DEFLATE. Sample one key every eight bytes and
    # keep the first occurrence so the decoder can copy from a completed run.
    span = 40
    window = 32768
    seen = {}
    output = bytearray()
    start = offset = 0
    while offset + span <= len(data):
        key = data[offset:offset + span]
        previous = seen.get(key)
        if previous is None or offset - previous < window:
            if previous is None and offset % 8 == 0:
                seen[key] = offset
            offset += 1
            continue

        distance = offset - previous
        end = offset + span
        limit = min(offset + distance, len(data))
        while end < limit and data[end] == data[end - distance]:
            end += 1
        if offset > start:
            output.extend(struct.pack(">i", offset - start))
            output.extend(data[start:offset])
        output.extend(struct.pack(">iI", offset - end, distance))
        start = offset = end
    if start < len(data):
        output.extend(struct.pack(">i", len(data) - start))
        output.extend(data[start:])
    return output


def compact_observatory(data):
    """HLR3 adds position runs to the HLR2 delta planes. Indices stay in order."""
    mesh = memoryview(gzip.decompress(data))
    if mesh[:4] != b"HLR1":
        raise ValueError("Expected the authored HLR1 observatory mesh")
    result = bytearray(b"HLR3")
    pos = 4
    while pos < len(mesh):
        vertices, stride, elements = struct.unpack_from("<III", mesh, pos)
        result.extend(mesh[pos:pos + 12])
        pos += 12
        if not vertices or stride < 3 or (vertices * stride + elements) * 4 > len(mesh) - pos:
            raise ValueError("Invalid HLR1 layer size")
        for count, width in ((vertices, stride), (elements, 1)):
            if not count:
                continue
            end = pos + count * width * 4
            # Predict each field from the preceding row, never rounding the float values.
            previous = [0] * width
            deltas = bytearray(end - pos)
            for i, (word,) in enumerate(struct.iter_unpack("<I", mesh[pos:end])):
                field = i % width
                struct.pack_into("<I", deltas, i * 4, (word - previous[field]) & 0xffffffff)
                previous[field] = word
            # All vertex layouts start with XYZ. Share repeats only within this
            # layer, keeping the scratch space bounded by its position count.
            positions = bytearray()
            for field in range(width):
                target = positions if width > 1 and field < 3 else result
                for row in range(0, count, OBSERVATORY_COLUMN_ROWS):
                    start = (row * width + field) * 4
                    stop = (row + OBSERVATORY_COLUMN_ROWS) * width * 4
                    for byte in range(4):
                        target.extend(deltas[start + byte:stop:width * 4])
                if field == 2:
                    result.extend(position_runs(bytes(positions)))
            pos = end
    return gzip.compress(result, compresslevel=9, mtime=0)


def pack_asteria(root, write, removed):
    for folder in (ASSETS + "asteria", "data/gt_shanhai/asteria"):
        for source in sorted((root / folder).glob("*.bin.gz")):
            rows = gzip.decompress(source.read_bytes())
            packed = columns.encode(rows)
            if columns.decode(packed) != rows:
                raise ValueError(f"ASTERIA round trip failed for {source.name}")
            name = source.relative_to(root)
            write(name.with_suffix(".xz"), packed)
            removed.add(name.as_posix())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("resources", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    if args.output.exists():
        shutil.rmtree(args.output)

    def write(relative, data):
        path = args.output / "resources" / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)

    root = args.resources
    assets = root / ASSETS
    groups = [[] for _ in range(4)]
    removed = set()
    for path in sorted(assets.rglob("*")):
        if not path.is_file():
            continue
        name = path.relative_to(assets).as_posix()
        parts = path.relative_to(assets).parts
        if parts[0] == "branding" and path.suffix == ".svg" and parts[:3] != ("branding", "cosmos_union", "group"):
            groups[0].append(name)
        elif name in ("kinetic/layout.json", "kinetic/meshes.json"):
            groups[1].append(name)
        elif name.startswith(("models/block/", "models/item/")) and name.endswith(".json"):
            groups[2].append(name)
        # Three independent material maps. Keep their original bytes outside the block atlas.
        elif parts[:3] == ("textures", "model", "stellar_foundry") and path.suffix == ".png":
            groups[3].append(name)
        # These sprites and their animation metadata are opened together by
        # the block atlas. Keep classpath-loaded startup and preview art loose.
        elif (parts[:2] == ("textures", "block") and parts[2] in BLOCK_TEXTURES
              and re.fullmatch(r"[a-z0-9_./-]+[.]png(?:[.]mcmeta)?", name)):
            groups[3].append(name)
        elif path.suffix == ".png":
            raw = path.read_bytes()
            try:
                optimized = compact_png(raw)
            except (struct.error, zlib.error) as error:
                print(f"Keeping original PNG {name}: {error}")
                continue
            if optimized != raw:
                write(ASSETS + name, optimized)
                removed.add(ASSETS + name)
    observatory = ASSETS + "shaders/heliolift/observatory.bin.gz"
    write(observatory, compact_observatory((root / observatory).read_bytes()))
    removed.add(observatory)
    pack_asteria(root, write, removed)
    pack_groups(root, groups, write)
    removed.update(ASSETS + path for group in groups for path in group)
    for name in DIRECT:
        raw = (root / name).read_bytes()
        packed = xz(raw, 4 * 1024 * 1024)
        if len(packed) < len(zlib.compress(raw, 6)):
            write(name + ".xz", packed)
            removed.add(name)
    (args.output / "replaced.txt").write_text("\n".join(sorted(removed)) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
