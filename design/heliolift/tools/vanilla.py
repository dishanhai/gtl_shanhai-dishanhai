"""Export and round-trip all three HelioLift blueprints with Minecraft 1.20.1 blocks."""

import gzip

import nbtlib as n
import numpy as np

from check_blueprint import check_structure, require
from materials import M, OUT, PREFIX


SUBSTITUTES = {PREFIX + row[0]: "minecraft:" + row[3] for row in M}
SUBSTITUTES["minecraft:air"] = "minecraft:air"


def substitute(root):
    # Keep palette order and length: the packed indices can then stay byte-for-byte identical.
    for name, region in root["Regions"].items():
        palette = region["BlockStatePalette"]
        seen = set()
        for index, state in enumerate(palette):
            block = SUBSTITUTES[str(state["Name"])]
            require(block not in seen, f"{name}: duplicate replacement {block} at index {index}")
            seen.add(block)
            entry = n.Compound({"Name": n.String(block)})
            if block.endswith("_froglight"):
                entry["Properties"] = n.Compound({"axis": n.String("y")})
            palette[index] = entry


def verify(source, result):
    require(source["Metadata"] == result["Metadata"], "metadata changed")
    require(source["Regions"].keys() == result["Regions"].keys(), "region names changed")
    for name, before in source["Regions"].items():
        after = result["Regions"][name]
        for key in ("Position", "Size"):
            require(before[key] == after[key], f"{name}: {key} changed")
        require(np.array_equal(before["BlockStates"], after["BlockStates"]), f"{name}: indices changed")
        expected = [SUBSTITUTES[str(state["Name"])] for state in before["BlockStatePalette"]]
        actual = [str(state["Name"]) for state in after["BlockStatePalette"]]
        require(expected == actual, f"{name}: incorrect palette substitution")


def main():
    output = OUT / "Vanilla"
    for tier in ("Standard", "AB", "O"):
        source = OUT / f"{tier}.litematic"
        target = output / source.name
        root = n.load(source, gzipped=True)
        span, counts, _ = check_structure(root)
        substitute(root)
        output.mkdir(exist_ok=True)
        with target.open("wb") as file, gzip.GzipFile(filename="", mode="wb", fileobj=file, mtime=0) as stream:
            root.write(stream)
        verify(n.load(source, gzipped=True), n.load(target, gzipped=True))
        print(f"Vanilla/{source.name}: {span}, {sum(counts.values())} blocks, all regions verified")


if __name__ == "__main__":
    main()
