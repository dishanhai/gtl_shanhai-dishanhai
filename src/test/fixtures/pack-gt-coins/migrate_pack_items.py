"""Remove 14 native GTSH item definitions from a verified COPY of the default pack script."""
import argparse
import hashlib
from pathlib import Path

SECTIONS = (
    (b"e.create('dishanhai:copper_coin')", b"e.create('dishanhai:degenerate_rhenium_coin')", '4ec4effbfe7b19729cc5f06922eecc46b9d2b27a828cbb8a1f06616d9a131f38'),
    (u'    // 引力波介质'.encode(), u'    // ===== 世线蚀刻矩阵'.encode(), '97e0469d839581cc37f2257a10167f22933246b6fb0a29c2ac978860667c670d'),
    (b"        e.create('dishanhai:gravitational_lens')", b"        e.create('dishanhai:annihilation_core')", '6caba309f391ffeb3f80ea0b00ee4fdf79ee3bfc8ae807df778263cac30959e5'),
)


def migrate(data):
    for first, last, expected_hash in SECTIONS:
        if data.count(first) != 1 or data.count(last) != 1:
            raise ValueError("Expected each original item section exactly once; check the pack revision.")
        left = data.index(first)
        right = data.index(last, left + len(first))
        region = data[left:right].replace(bytes((13, 10)), bytes((10,)))
        if hashlib.sha256(region).hexdigest() != expected_hash:
            raise ValueError("Custom item definitions found. Nothing was overwritten.")
        data = data[:left] + data[right:]
    return data


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    result = migrate(args.source.read_bytes())
    with args.output.open("xb") as out:
        out.write(result)
