"""Read back the shipped files. Run offline geometric and lamp checks, not a game simulation."""
from collections import deque
from hashlib import sha256
from itertools import product
import json

import numpy as np
from scipy import ndimage

from export import FULL, ROOT, STEPS, checked_grid, table, verify, viewer
from layout import AMBER, CONTROL, DECKS, FLIGHTS, LAMP
from litematic import convert


def require(test, message):
    if not test:
        raise ValueError(message)


def validate_hull(grid, stage, controller):
    verify(grid, stage, controller)
    require((ROOT / "materials.csv").read_bytes() == table(grid, stage), "Material takeoff mismatch")
    require((ROOT / "preview.html").read_bytes() == viewer(grid, stage, controller), "Stale preview")
    require(tuple(grid.shape) == (251, 99, 89) and controller == (44, 49, 8), "Unexpected hull datum")
    pts = np.argwhere(grid)
    require((pts.min(0) == 0).all() and (pts.max(0)+1 == grid.shape).all(), "Empty margins")
    # Rotate the source array independently of the block-to-controller transform.
    rel = pts - controller
    for turn in range(4):
        rotated = np.rot90(grid, turn, axes=(0, 2))
        pos = rel + np.argwhere(rotated == 1)[0]
        require((pos >= 0).all() and (pos < rotated.shape).all(), "Turn exceeded bounds")
        require(np.array_equal(rotated[tuple(pos.T)], grid[tuple(pts.T)]), "Block moved on turn")
        rel = np.column_stack((-rel[:, 2], rel[:, 1], rel[:, 0]))
    require(np.array_equal(pts, rel + controller), "Four turns failed")
    require(not np.any((grid >= LAMP) & ndimage.binary_erosion(grid != 0)), "Buried lamp")


def validate_decks(grid, controller):
    # All walk points refer to the supporting floor block. Only move one horizontal
    # cell per step. Vertical transitions also need four empty cells above the lower tread.
    centre = np.asarray(controller)-CONTROL
    x, y, z = np.ogrid[tuple(slice(-v, n-v) for v,n in zip(centre, grid.shape))]
    radius2 = x*x+y*y+z*z
    inner = radius2 < 25.6**2
    skin = ~inner & (radius2 <= 27.44**2)
    entrance = (abs(x) >= 5) & (abs(x) <= 7) & (y >= -1) & (y <= 2) & (z < -20)
    require(not (skin & (grid == 0) & ~entrance).any(), "Unexpected opening in the pressure shell")
    dock = (abs(x) <= 9) & (z <= -20) & (y == -2)
    floor = (grid != 0) & (inner | dock)
    stand = floor & ~np.roll(grid != 0, -1, 1) & ~np.roll(grid != 0, -2, 1)
    def points(mask):
        return set(map(tuple, (np.argwhere(mask)-centre).tolist()))
    walk = points(stand)
    def clear(p, height):
        i,j,k = centre+p
        return not grid[i, j+1:j+height+1, k].any()
    start = (0, -2, -38)
    require(start in walk, "Dock is blocked")
    queue, seen = deque([start]), {start}
    while queue:
        p = queue.popleft()
        for dx,dz in ((1,0), (-1,0), (0,1), (0,-1)):
            for rise in (0,1,-1):
                q = (p[0]+dx, p[1]+rise, p[2]+dz)
                if q in seen or q not in walk:
                    continue
                if rise and not clear(p if rise > 0 else q, 4):
                    continue
                seen.add(q)
                queue.append(q)
    decks = [points(stand & inner & (y == h)) for h in DECKS]
    platform = points(stand & dock & ~inner)
    require([len(deck) for deck in decks] == [1176,1751,1271,701] and len(platform) == 175,
            "Check changes in deck coverage or available headroom")
    treads = set()
    for x0, y0, z0, direction, rise in FLIGHTS:
        for i,lane in product(range(rise+1), (-1,0,1)):
            p = (x0+i*direction, y0+i, z0+lane)
            require(p in walk and clear(p,4), f"Blocked stair at {p}")
            require(grid[tuple(centre+p-(0,1,0))], f"No backing under {p}")
            treads.add(p)
    routes = set.union(treads, platform, *decks)
    require(routes <= seen, f"{len(routes-seen)} inaccessible floor cells")
    # Bound the calculation by a full light radius outside the checked area. Sources
    # are 15, solids are opaque, empty cells attenuate by one per shared face.
    area = tuple(slice(0, int(v)+44) for v in centre)
    local = grid[area]
    levels = np.isin(local, (LAMP, AMBER)).astype(np.uint8)*15
    kernel = ndimage.generate_binary_structure(3, 1)
    for level in range(14, 0, -1):
        near = ndimage.maximum_filter(levels, footprint=kernel, mode="constant")
        levels[(local == 0) & (levels == 0) & (near == level+1)] = level
    feet = (np.array(sorted(routes)) + centre + (0,1,0)).T
    lowest = int(levels[tuple(feet)].min())
    require(lowest > 0, "Dark spot on an access route")
    return dict(decks=[len(deck) for deck in decks], dock=len(platform), stair_treads=len(treads),
                distinct_reachable=len(routes), min_estimated_block_light=lowest)


def main():
    grid, stage, controller = checked_grid()
    validate_hull(grid, stage, controller)
    convert(FULL, check=True)
    result = dict(size_xyz=grid.shape, controller=controller, solid=int(np.count_nonzero(grid)),
                  steps=np.bincount(stage.ravel())[1:].tolist(),
                  walking=validate_decks(grid, controller),
                  sha256={p.relative_to(ROOT).as_posix(): sha256(p.read_bytes()).hexdigest()
                          for p in [FULL, FULL.with_suffix(".litematic"), *STEPS]})
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
