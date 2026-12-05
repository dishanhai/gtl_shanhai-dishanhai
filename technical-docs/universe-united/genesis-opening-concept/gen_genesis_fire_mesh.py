"""Trace the Genesis concept artwork as a colored vector mesh for GLSL 150."""

import argparse
from pathlib import Path

import numpy as np
from PIL import Image
from scipy.spatial import Delaunay


ERROR_LIMIT = 10
TILE_SIZE = 8
TABLE_WIDTH = 256


def refine(points, pixels, samples, step):
    """Insert the highest-error point in each search block."""
    mesh = Delaunay(points)
    simplices = mesh.find_simplex(samples)
    transforms = mesh.transform[simplices]
    first = np.einsum("nij,nj->ni", transforms[:, :2], samples - transforms[:, 2])
    weights = np.column_stack((first, 1.0 - first.sum(axis=1)))
    vertices = points[mesh.simplices[simplices]]
    colors = pixels[vertices[:, :, 1], vertices[:, :, 0]]
    estimated = np.einsum("ni,nij->nj", weights, colors)
    error = np.max(np.abs(estimated - pixels[samples[:, 1], samples[:, 0]]), axis=1)
    indices = np.flatnonzero(error > ERROR_LIMIT)
    if not len(indices):
        return points
    positions = samples[indices]
    blocks = positions // step
    keys = blocks[:, 1] * ((pixels.shape[1] + step - 1) // step) + blocks[:, 0]
    order = np.argsort(error[indices], kind="stable")[::-1]
    _, peaks = np.unique(keys[order], return_index=True)
    return np.unique(np.vstack((points, positions[order[peaks]])), axis=0)


def build(pixels):
    height, width = pixels.shape[:2]
    x = np.r_[np.arange(0, width - 1, 32), width - 1]
    y = np.r_[np.arange(0, height - 1, 32), height - 1]
    points = np.stack(np.meshgrid(x, y), axis=-1).reshape(-1, 2)

    # Samples at either side of a dark boundary matter as much as the bright ridge.
    yy, xx = np.nonzero(np.max(pixels, axis=2) >= 3)
    sparse = np.stack(np.meshgrid(np.arange(0, width, 4), np.arange(0, height, 4)), axis=-1).reshape(-1, 2)
    samples = np.unique(np.vstack((np.column_stack((xx, yy)), sparse)), axis=0)
    for step in (16, 10, 7, 5, 4):
        points = refine(points, pixels, samples, step)

    triangles = points[Delaunay(points).simplices]
    colors = pixels[triangles[:, :, 1], triangles[:, :, 0]]
    visible = np.any(colors > 0, axis=(1, 2))
    triangles, colors = triangles[visible], colors[visible].astype(np.uint32)
    xy = (triangles[:, :, 1] << 16) | triangles[:, :, 0]
    rgb = (colors[:, :, 0] << 16) | (colors[:, :, 1] << 8) | colors[:, :, 2]

    columns = (width + TILE_SIZE - 1) // TILE_SIZE
    rows = (height + TILE_SIZE - 1) // TILE_SIZE
    cells = [[] for _ in range(columns * rows)]
    for index, triangle in enumerate(triangles):
        x0, y0 = triangle.min(axis=0) // TILE_SIZE
        x1, y1 = triangle.max(axis=0) // TILE_SIZE
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                cells[y * columns + x].append(index)

    # Integer records contain a directory, packed triangle indices and vector vertices.
    directory = np.zeros(((len(cells) + 1) // 2, 4), dtype="<u4")
    indices = []
    for index, cell in enumerate(cells):
        slot = (index % 2) * 2
        directory[index // 2, slot:slot + 2] = len(indices), len(cell)
        indices.extend(cell)
    indices.extend([0] * (-len(indices) % 4))
    indices = np.asarray(indices, dtype="<u4").reshape(-1, 4)
    vertices = np.zeros((len(triangles), 2, 4), dtype="<u4")
    vertices[:, 0, :3] = xy
    vertices[:, 1, :3] = rgb
    table = 1 + len(directory) + len(indices)
    header = np.asarray([[width, height, columns, table]], dtype="<u4")
    records = table + vertices.size // 4
    print(f"{len(triangles)} triangles, {records} records, max {max(map(len, cells))} triangles per tile")
    data = b"".join(part.tobytes() for part in (header, directory, indices, vertices))
    return data + bytes((-records % TABLE_WIDTH) * 16)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("artwork", type=Path)
    parser.add_argument("mesh", type=Path)
    args = parser.parse_args()
    with Image.open(args.artwork) as reference:
        pixels = np.array(reference.convert("RGB"))
    if max(pixels.shape[:2]) >= 65536:
        raise ValueError("Vector coordinates must fit in 16 bits")
    args.mesh.write_bytes(build(pixels))


if __name__ == "__main__":
    main()
