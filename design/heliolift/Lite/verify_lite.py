"""Read-only geometry and vanilla substitution checks for the three Lite blueprints."""

from pathlib import Path
import sys

import nbtlib
import numpy as np
from scipy.ndimage import generate_binary_structure, label

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "tools"))

from check_blueprint import check_structure, require
from construct import blueprint, read_grid
from materials import BASE, I, LAYER, PANELS
from vanilla import substitute, verify as verify_vanilla


SIX = generate_binary_structure(3, 1)


def geometry_checks(grid, r, ring_radius, edge):
    cells = np.nonzero(grid)
    require(len(cells[0]), "no physical blocks")
    box = tuple(slice(int(axis.min()), int(axis.max()) + 1) for axis in cells)
    span = tuple(s.stop - s.start for s in box)
    top = 64 + span[1] - 1
    require(max(span) <= 191, f"span {span} exceeds 191 blocks")
    require(span[1] <= 177 and top <= 240, f"Y=64..{top} exceeds build envelope")
    materials = grid[cells]
    require(not np.isin(materials, [I["jet"], I["plasma"]]).any(), "solid laser blocks remain")
    # read_grid uses a padded cube. Its centre, not the tight box midpoint, is the star.
    d2 = sum((axis - size // 2) ** 2 for axis, size in zip(cells, grid.shape))
    shell = d2 <= (r + 6) ** 2
    outer = d2 >= (ring_radius - 9) ** 2
    require(shell.any() and outer.any(), "missing stellar shell or armillary assembly")
    require((shell | outer).all(), "solid block in the laser gap")
    require(d2.max() <= (ring_radius + 19) ** 2, "block outside collector envelope")
    shell_ids = set(materials[shell])
    for key in ("night", "indigo", "rim", "node", edge, "flare"):
        require(I[key] in shell_ids, f"missing stellar shell material {key}")
    groups = label(grid[box], structure=SIX)[1]
    require(groups == 2, f"expected a shell and an outer assembly, got {groups} components")

    # Check the shell alone. One cell of padding connects exterior air on all six sides.
    half = int(np.ceil(r + 6)) + 1
    air = np.ones((2 * half + 1,) * 3, dtype=bool)
    air[tuple(axis[shell] - size // 2 + half for axis, size in zip(cells, grid.shape))] = False
    volumes = label(air, structure=SIX)[0]
    middle = volumes[(half,) * 3]
    require(middle != 0, "stellar centre is occupied")
    require(middle != volumes[0, 0, 0], "stellar shell leaks to exterior air")
    center_y = 64 + grid.shape[1] // 2 - box[1].start
    return {"size": span, "blocks": len(cells[0]), "center_y": center_y, "top_y": top,
            "shell": int(shell.sum()), "outer": int(outer.sum()),
            "radius": (round(float(np.sqrt(d2.min())), 3), round(float(np.sqrt(d2.max())), 3))}


def verify_parts(grid):
    merged = np.zeros_like(grid)
    counts = {}
    for part in ("Shield", "Rings", "Collectors"):
        piece = read_grid("Lite/Parts/" + part, "O")
        cells = np.nonzero(piece)
        require(len(cells[0]) > 0 and not merged[cells].any(), f"{part} empty or overlapping")
        merged[cells] = piece[cells]
        counts[part] = len(cells[0])
    require(np.array_equal(merged, grid), "O parts do not reconstruct the full assembly")
    return counts


def check(tier):
    from geometry import SIZES, sample_padded, sample, finishes

    lite = nbtlib.load(HERE / f"{tier}.litematic", gzipped=True)
    vanilla = nbtlib.load(HERE / "Vanilla" / f"{tier}.litematic", gzipped=True)
    span, counts, _ = check_structure(lite)
    grid = read_grid("Lite/" + tier, tier)
    compact = sample_padded(grid,len(sample(grid)))
    base = np.asarray(BASE, dtype=np.uint8)[compact]
    expected = base.copy()
    finishes(tier,expected)
    require(np.array_equal(compact,expected), "panel placement differs from ring layout")
    for key,count in PANELS.items():
        for p in range(count):
            require(np.any(compact == LAYER[key,p]),f"missing panel {key}/{p}")
    source = blueprint(base,"Lite/"+tier)
    require(lite["Metadata"] == source["Metadata"],"panel pass changed structure metadata")
    verify_vanilla(source, vanilla)
    for key in ("Version", "MinecraftDataVersion"):
        require(lite[key] == vanilla[key], f"Vanilla {key} mismatch")
    substitute(source)  # In-memory copy only. Also verify properties such as the froglight axis.
    for name, region in source["Regions"].items():
        require(region["BlockStatePalette"] == vanilla["Regions"][name]["BlockStatePalette"],
                f"Vanilla {name}: block properties changed")
    r, ring_radius, _, _, edge = SIZES[tier]
    stats = geometry_checks(grid, r, ring_radius, edge)
    require(stats["size"] == span, "metadata does not describe tight bounding box")
    require(stats["blocks"] == sum(counts.values()), "decoded block count mismatch")
    if tier == "O":
        stats["parts"] = verify_parts(grid)
    return stats


if __name__ == "__main__":
    for name in ("Standard", "AB", "O"):
        print(name, check(name), flush=True)
