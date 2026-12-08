"""Write a migrated COPY of the standard pack startup script. Never overwrites the source."""
import argparse
import hashlib
from pathlib import Path

START = b"e.create('dishanhai:copper_coin')"
END = b"e.create('dishanhai:degenerate_rhenium_coin')"
GUARD = b"if (typeof GTSHNativeBaseCoins === 'undefined') {"
BASE_SHA256 = "4ec4effbfe7b19729cc5f06922eecc46b9d2b27a828cbb8a1f06616d9a131f38"


def migrate(data):
    if data.count(START) != 1 or data.count(END) != 1 or GUARD in data:
        raise ValueError("Expected the original eight-coin section exactly once.")
    left, right = data.index(START), data.index(END)
    region = data[left:right]
    if hashlib.sha256(region.replace(b"\r\n", b"\n")).hexdigest() != BASE_SHA256:
        raise ValueError("Custom coin definitions found; leave them to KubeJS or review manually.")
    nl = b"\r\n" if b"\r\n" in region else b"\n"
    return data[:left] + GUARD + nl + region + b"}" + nl + nl + data[right:]


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    result = migrate(args.source.read_bytes())
    with args.output.open("xb") as out:
        out.write(result)
