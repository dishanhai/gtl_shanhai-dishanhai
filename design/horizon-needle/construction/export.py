"""Build / check the full schematic and four additive construction files; embed verified cells in HTML."""
import argparse
import base64
import csv
import gzip
import io
import json
from pathlib import Path

import nbtlib as nbt
import numpy as np

from layout import CONTROL, DOCK_PORTS, PALETTE, STAGES, TIP, Ship

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
FULL = ROOT / "horizon_needle.schem"
STEPS = [ROOT / "stages" / f"{i:02}.schem" for i in range(1, 5)]
IDS = [p[0] for p in PALETTE]


def generate():
    ship = Ship().build()
    points = np.array(list(ship), dtype=np.int32)
    low = points.min(axis=0)
    shape = points.max(axis=0)-low+1
    grid = np.zeros((*shape, 2), dtype=np.uint8)
    grid[tuple((points-low).T)] = np.asarray(list(ship.values()))
    return grid[..., 0], grid[..., 1], tuple(map(int, CONTROL-low))


def encode(grid, controller):
    w, h, d = grid.shape
    offset = tuple(-a for a in controller)
    if len(IDS) > 128 or grid.max() >= len(IDS):
        raise ValueError("Only one-byte Sponge indices are supported")
    doc = nbt.File({
        "Version": nbt.Int(2), "DataVersion": nbt.Int(3465),
        "Width": nbt.Short(w), "Height": nbt.Short(h), "Length": nbt.Short(d),
        "Offset": nbt.IntArray(offset),
        "Metadata": nbt.Compound({"WEOffset"+a: nbt.Int(i) for a, i in zip("XYZ", offset)}),
        "PaletteMax": nbt.Int(len(IDS)),
        "Palette": nbt.Compound({name: nbt.Int(i) for i, name in enumerate(IDS)}),
        "BlockData": nbt.ByteArray(grid.transpose(1, 2, 0).ravel().view(np.int8)),
        "BlockEntities": nbt.List[nbt.Compound](), "Entities": nbt.List[nbt.Compound](),
    }, root_name="Schematic")
    raw = io.BytesIO()
    doc.write(raw)
    out = io.BytesIO()
    with gzip.GzipFile(fileobj=out, mode="wb", mtime=0, compresslevel=9) as stream:
        stream.write(raw.getvalue())
    return out.getvalue()


def read(path):
    doc = nbt.load(path, gzipped=True)
    w, h, d = [int(doc[a]) for a in ("Width", "Height", "Length")]
    offset = tuple(map(int, doc["Offset"]))
    we = tuple(int(doc["Metadata"]["WEOffset"+a]) for a in "XYZ")
    if (doc.root_name != "Schematic" or doc["Version"] != 2 or doc["DataVersion"] != 3465
            or doc["Palette"] != dict(zip(IDS, range(len(IDS)))) or doc["PaletteMax"] != len(IDS)
            or we != offset or doc["BlockEntities"] or doc["Entities"]):
        raise ValueError(f"Invalid Sponge header in {path.name}")
    data = np.asarray(doc["BlockData"]).view(np.uint8)
    if data.max() >= len(IDS):
        raise ValueError(f"Invalid block in {path.name}")
    return data.reshape(h, d, w).transpose(2, 0, 1), tuple(-v for v in offset)


def checked_grid():
    grid, c = read(FULL)
    stage = np.zeros_like(grid)
    for i, path in enumerate(STEPS, 1):
        layer, anchor = read(path)
        present = layer != 0
        if (anchor != c or grid.shape != layer.shape or np.any(stage[present])
                or not np.array_equal(grid[present], layer[present])):
            raise ValueError(f"{path.name} overlaps or differs from full ship")
        stage[present] = i
    if not np.array_equal(grid != 0, stage != 0):
        raise ValueError("Missing blocks in step files")
    return grid, stage, c


def verify(grid, stage, c):
    from scipy.ndimage import label
    if grid[c] != 1 or np.count_nonzero(grid == 1) != 1 or np.count_nonzero(grid == 2) != 2:
        raise ValueError("Expected one controller and two ports")
    for i in range(1, 5):
        if label((stage > 0) & (stage <= i))[1] != 1:
            raise ValueError(f"Disconnected blocks after step {i}")
    # Check the approaches (four high) and a continuous floor below both three-wide passageways.
    for xs, stop in ((range(-7, -4), -9), (range(5, 8), -9), (range(-4, 5), -37)):
        for x in xs:
            for z in range(-40, stop+1):
                ix, iy, iz = np.asarray(c) + (x, 0, z-CONTROL[2])
                if not grid[ix, iy-2, iz] or grid[ix, iy-1:iy+3, iz].any():
                    raise ValueError(f"Dock obstruction at X={x}, Z={z}")
    for p in DOCK_PORTS:
        if grid[tuple(np.asarray(c)+p-np.asarray(CONTROL))] != 2:
            raise ValueError(f"Missing port at {p}")
    if not grid[tuple(np.asarray(c)+TIP-np.asarray(CONTROL))]:
        raise ValueError("Missing tip")


def table(grid, stage):
    out = io.StringIO()
    writer = csv.writer(out, lineterminator="\n")
    writer.writerow(["方块", "完整 ID", *STAGES, "总计"])
    for k, (block, name, _) in enumerate(PALETTE[1:], start=1):
        counts = np.bincount(stage[grid == k], minlength=5)[1:]
        writer.writerow([name, block, *counts, counts.sum()])
    writer.writerow(["合计", "", *np.bincount(stage.ravel(), minlength=5)[1:], np.count_nonzero(grid)])
    return out.getvalue().encode("utf-8-sig")


def formed_renderer():
    """Embed the actual GLB and shaders in a single file, including for local file:// use."""
    src = (HERE / "formed.js").read_text(encoding="utf-8")
    names = {"vertex": "hull.vert", "fragment": "hull.frag", "sky": "sky", "post": "post",
             "fluxVertex": "flux.vert", "fluxFragment": "flux.frag"}
    shaders = {k: (HERE / (v+".glsl")).read_text(encoding="utf-8") for k,v in names.items()}
    glb = base64.b64encode((ROOT / "horizon_needle.glb").read_bytes()).decode("ascii")
    if src.count("__HULL_GLB__") != 1 or src.count("__SHADERS__") != 1:
        raise ValueError("Missing or repeated shader marker")
    return src.replace("__SHADERS__", json.dumps(shaders)).replace("__HULL_GLB__", glb)


def viewer(grid, stage, controller):
    # Compress continuous +X runs. The construction tools always read the exported grids.
    combined = grid.astype(np.int16)*8+stage
    rows = combined.transpose(1, 2, 0)
    start = rows != np.pad(rows[:, :, :-1], ((0, 0), (0, 0), (1, 0)))
    end = rows != np.pad(rows[:, :, 1:], ((0, 0), (0, 0), (0, 1)))
    y, z, x = np.nonzero(start & (rows != 0))
    length = np.nonzero(end & (rows != 0))[2]-x+1
    runs = np.column_stack((x, y, z, length, grid[x, y, z], stage[x, y, z]))
    check = np.zeros_like(combined)
    for x,y,z,d,k,s in runs:
        check[x:x+d, y, z] = k*8+s
    if not np.array_equal(check, combined):
        raise ValueError("Viewer lost cells")
    payload = json.dumps(dict(size=grid.shape, controller=controller, stages=STAGES,
                              palette=[dict(id=k, name=n, color=c) for k,n,c in PALETTE],
                              runs=runs.tolist()), ensure_ascii=False, separators=(",", ":"))
    template = (HERE / "viewer.html").read_text(encoding="utf-8")
    marker = "/*__FORMED_RENDERER__*/"
    if template.count("__BLUEPRINT__") != 1 or template.count(marker) != 1:
        raise ValueError("Missing or repeated HTML data marker")
    template = template.replace(marker,formed_renderer())
    return template.replace("__BLUEPRINT__", payload.replace("<", r"\u003c")).encode("utf-8")


def save(path, data, check):
    if not check:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    actual = path.read_bytes()
    if path.suffix == ".schem":
        actual, data = gzip.decompress(actual), gzip.decompress(data)
    if data != actual:
        raise ValueError(f"Stale export {path.name}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="verify without writing any files")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--grid-only", action="store_true", help="omit the interactive HTML export")
    mode.add_argument("--preview-only", action="store_true", help="only export HTML from existing assets")
    args = parser.parse_args()
    if args.preview_only:
        grid, stage, controller = checked_grid()
        verify(grid,stage,controller)
        save(ROOT / "preview.html",viewer(grid,stage,controller),args.check)
        return
    expected, stages, c = generate()
    verify(expected, stages, c)
    save(FULL, encode(expected, c), args.check)
    for i, path in enumerate(STEPS, 1):
        save(path, encode(np.where(stages == i, expected, 0), c), args.check)
    grid, stage, controller = checked_grid()
    if c != controller or not np.array_equal(grid, expected) or not np.array_equal(stage, stages):
        raise ValueError("Source and readback differ")
    verify(grid, stage, c)
    save(ROOT / "materials.csv", table(grid, stage), args.check)
    if not args.grid_only:
        save(ROOT / "preview.html", viewer(grid, stage, c), args.check)
    print("Readback OK. XYZ", grid.shape, "controller", controller,
          "solid", np.count_nonzero(grid), "added", np.bincount(stage.ravel())[1:])


if __name__ == "__main__":
    main()
