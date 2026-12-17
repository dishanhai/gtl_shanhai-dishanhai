"""Compact release resources while retaining the original assets for tools and tests."""
import argparse
import gzip
import io
import lzma
from pathlib import Path
import shutil
import struct
import zlib

from asteria import columns

ASSETS = "assets/gt_shanhai/"
DIRECT = (
    *(ASSETS + "text_binary/" + name + ".bin" for name in ("lang", "markdown", "catalog")),
    ASSETS + "repose/cabin.mesh",
    "data/gt_shanhai/recipe_binary/recipes.bin",
)
BLOCK_LIMIT = 256 * 1024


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
        elif parts[:2] == ("models", "block") and "chaos" in name and path.suffix == ".json":
            groups[2].append(name)
        elif parts[:3] == ("textures", "block", "chaos"):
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
