"""Bake six-connected excavation fronts into per-cell disappearance times."""
from heapq import heapify, heappop, heappush

import numpy as np


def excavation(xyz, ids, materials, motion):
    """Open the R5 laser tracks, follow veins through the body, then cut the host rock.

    Dijkstra costs are the resistance of each voxel, not its distance to the
    origin. A voxel can only be breached by an already exposed neighbor. The
    narrow, hard final plug at the origin gives targeting a surviving fallback.
    """
    low = xyz.min(0) - 1
    indices = np.full(xyz.max(0) - low + 2, -1, dtype=np.int32)
    indices[tuple((xyz - low).T)] = np.arange(len(xyz))
    pos = (xyz - low) @ (np.array(indices.strides) // indices.itemsize)
    offsets = np.array(indices.strides) // indices.itemsize
    adjacent = indices.ravel()[pos[:, None] + np.r_[offsets, -offsets]]
    exterior = np.any(adjacent < 0, axis=1)

    # Follow every exposed track, including the two separate sweeps of socket 0.
    sources = set()
    for frame in motion["frames"]:
        for _, aperture, hit, _ in frame["lasers"]:
            point = np.array(hit)
            cell = np.floor(point + .5 + (point - aperture)*1.e-6).astype(int)
            i = int(indices[tuple(cell - low)])
            if i < 0 or not exterior[i]:
                raise ValueError(f"R5 laser track misses the surface at {hit}")
            sources.add(i)

    hardness = {"melt": 4, "lode": 8, "aurum": 10, "argent": 16,
                "spinel": 18, "silica": 43, "stone": 56, "basalt": 71}
    weight = np.array([hardness.get(k, 0) for k in materials])[ids]
    if not weight.all():
        raise ValueError("Unrecognized asteroid material")
    # Vary fracture speed across small rock plates without random per-frame noise.
    x, y, z = xyz.T
    fracture = ((x//4 * 3571) ^ (y//4 * 7919) ^ (z//4 * 3433)) & 31
    radius2 = x*x + y*y + z*z
    resistance = weight*(48 + fracture)
    resistance += 28 * np.maximum(0, 49 - radius2)**2
    cost = resistance.tolist()
    neighbors = adjacent.tolist()
    frontier = [(0, i) for i in sorted(sources)]
    heapify(frontier)
    # Every incoming edge to a given voxel has the same cost, so its first
    # discovery from a settled neighbor already gives the earliest arrival.
    arrival = [-1]*len(xyz)
    for i in sources:
        arrival[i] = 0
    while frontier:
        time, i = heappop(frontier)
        for j in neighbors[i]:
            if j >= 0 and arrival[j] == -1:
                arrival[j] = time + cost[j]
                heappush(frontier, (arrival[j], j))
    if min(arrival) < 0:
        raise ValueError("Disconnected ore body")

    # Map mass removed to progress, with a unique final survivor. Adjacent cells
    # sharing a quantized tick vanish together; no internal face is needed.
    order = np.lexsort((z, y, x, np.asarray(arrival)))
    if np.any(xyz[order[-1]]):
        raise ValueError("The final targeting anchor must be at the origin")
    end = np.empty(len(xyz), dtype=np.uint16)
    end[order] = 1 + np.arange(len(xyz), dtype=np.int64)*65534//(len(xyz)-1)
    return end
