"""Convert the full Horizon Needle Sponge v2 blueprint to one Litematica v6 region."""

import argparse
import gzip
import math
from pathlib import Path

import nbtlib as n
import numpy as np


SOURCE = Path(__file__).resolve().parents[1] / "horizon_needle.schem"
DATA_VERSION = 3465
MARKERS = ["minecraft:air", "minecraft:diamond_block", "minecraft:diamond_ore"]
COMPOUNDS = n.List[n.Compound]


def state_tag(state):
    name, bracket, text = state.partition("[")
    tag = n.Compound(Name=n.String(name))
    if bracket:
        if not text.endswith("]"):
            raise ValueError(f"Invalid state {state}")
        props = n.Compound()
        for item in text[:-1].split(","):
            key, value = item.split("=")
            if not key or not value or key in props:
                raise ValueError(f"Invalid state {state}")
            props[key] = n.String(value)
        tag["Properties"] = props
    return tag


def read_schematic(path):
    doc = n.load(path, gzipped=True)
    if doc.root_name != "Schematic" or doc["Version"] != 2 or doc["DataVersion"] != DATA_VERSION:
        raise ValueError("Expected a Minecraft 1.20.1 Sponge v2 schematic")
    if doc.get("BlockEntities") or doc.get("Entities"):
        raise ValueError("The projection only supports blocks")
    size = tuple(int(doc[k]) for k in ("Width", "Height", "Length"))
    palette = doc["Palette"]
    states = sorted(palette, key=palette.get)
    # Each Sponge VarInt fits in one byte for this small, contiguous palette.
    if (states[:3] != MARKERS or len(states) > 128 or doc["PaletteMax"] != len(states)
            or any(palette[s] != i for i, s in enumerate(states))):
        raise ValueError("Unexpected palette or marker order")
    data = np.asarray(doc["BlockData"]).view(np.uint8)
    if min(size) < 1 or data.size != math.prod(size) or data.max() >= len(states):
        raise ValueError("Invalid schematic size or block data")
    if np.count_nonzero(data == 1) != 1:
        raise ValueError("Expected a single controller marker")
    return size, COMPOUNDS(map(state_tag, states)), data


def vec(x, y, z):
    return n.Compound(x=n.Int(x), y=n.Int(y), z=n.Int(z))


def xyz(index, size):
    yz, x = divmod(index, size[0])
    y, z = divmod(yz, size[2])
    return x, y, z


def header(size, palette, data):
    marker = xyz(int(np.argmax(data == 1)), size)
    # Keep the full local grid. WorldEdit's controller offset is not a Litematica translation.
    region = n.Compound(
        Position=vec(0, 0, 0), Size=vec(*size), BlockStatePalette=palette,
        Entities=COMPOUNDS(), TileEntities=COMPOUNDS(),
        PendingBlockTicks=COMPOUNDS(), PendingFluidTicks=COMPOUNDS(),
    )
    metadata = n.Compound(
        Name=n.String("视界探针"), Author=n.String("GTSH"),
        Description=n.String(f"投影原点位于包围盒最小角。主控占位坐标为 {marker}。"),
        TimeCreated=n.Long(0), TimeModified=n.Long(0), RegionCount=n.Int(1),
        TotalVolume=n.Int(data.size), TotalBlocks=n.Int(np.count_nonzero(data)),
        EnclosingSize=vec(*size),
    )
    return n.File({
        "Version": n.Int(6), "SubVersion": n.Int(1), "MinecraftDataVersion": n.Int(DATA_VERSION),
        "Metadata": metadata, "Regions": n.Compound(horizon_needle=region),
    })


def pack(data, bits):
    # Both formats iterate x, then z, then y. Only the final word has padding.
    low_bits = np.unpackbits(data[:, None], axis=1, bitorder="little")[:, :bits]
    packed = np.packbits(low_bits, bitorder="little")
    return n.LongArray(np.pad(packed, (0, -len(packed) % 8)).view("<i8"))


def verify(path, expected, data, bits, size):
    with gzip.open(path, "rb") as stream:
        doc = n.File.parse(stream)
        if stream.read(1):
            raise ValueError("Trailing data after Litematic NBT")
    packed = doc["Regions"]["horizon_needle"].pop("BlockStates")
    if doc.root_name or doc != expected or not isinstance(packed, n.LongArray):
        raise ValueError("Litematic metadata, position, size or palette differs")
    # Independent word-by-word decoding catches boundary errors and changes to air cells.
    words = [int(word) & ((1 << 64) - 1) for word in packed]
    used = data.size * bits
    if len(words) != (used + 63) // 64 or (used % 64 and words[-1] >> (used % 64)):
        raise ValueError("Incorrect word count or nonzero padding")
    mask = (1 << bits) - 1
    for i, index in enumerate(data.tobytes()):
        word, shift = divmod(i * bits, 64)
        value = words[word] >> shift
        if shift + bits > 64:
            value |= words[word + 1] << (64 - shift)
        if value & mask != index:
            raise ValueError(f"Block mismatch at {xyz(i, size)}")


def convert(source, check):
    size, palette, data = read_schematic(source)
    path = source.with_suffix(".litematic")
    bits = max(2, (len(palette) - 1).bit_length())
    expected = header(size, palette, data)
    if not check:
        region = expected["Regions"]["horizon_needle"]
        region["BlockStates"] = pack(data, bits)
        with path.open("wb") as file, gzip.GzipFile(filename="", fileobj=file, mode="wb", mtime=0) as out:
            expected.write(out)
        del region["BlockStates"]
    verify(path, expected, data, bits, size)
    print(f"{path.name} verified, XYZ {size}, {np.count_nonzero(data)} blocks, {data.size} cells, {bits} bits")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="read and compare both files without writing")
    convert(SOURCE, parser.parse_args().check)
