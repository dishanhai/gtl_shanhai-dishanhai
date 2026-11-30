"""Bake the Star Lifter's pixel relief into vanilla block models and the shared fixture mesh data."""
import json

from generate_star_lifter_materials import ROOT

ASSET = ROOT / "src/main/resources/assets/gt_shanhai"
MODELS = ASSET / "models/block/star_lifter"
# Rectangles are half-open UV bounds in Minecraft pixels. Later entries replace the floor.
PROFILES = {
    "beam": [(1, 4, 15, 12, 2), (1, 5, 15, 6, 1), (1, 10, 15, 11, 1)],
    "armor": [(2, 2, 14, 14, 1)],
    "ceramic": [(1, 1, 15, 15, 2), (2, 2, 7, 7, 0), (9, 2, 14, 7, 0),
                (2, 9, 7, 14, 0), (9, 9, 14, 14, 0)],
    "socket": [(2, 2, 14, 14, 2), (2, 6, 14, 10, 1), (6, 2, 10, 14, 1), (6, 6, 10, 10, 0)],
    "conduit": [(1, 4, 15, 12, 2), (1, 5, 15, 6, 1), (1, 10, 15, 11, 1)],
    "magnet": [(2, 3, 14, 13, 2), (3, 4, 5, 12, 0), (11, 4, 13, 12, 0), (7, 7, 9, 9, 1)],
    "extractor": [(2, 2, 14, 14, 1), (3, 4, 13, 12, 2), (3, 6, 13, 7, 1), (3, 9, 13, 10, 1)],
    "terminal": [(2, 3, 14, 13, 2), (5, 5, 11, 11, 1), (7, 7, 9, 9, 0)],
    "interface": [(2, 2, 14, 14, 1), (4, 4, 12, 12, 2), (5, 6, 11, 10, 1)],
    "manifold": [(2, 2, 14, 14, 2), (2, 4, 14, 6, 1), (2, 10, 14, 12, 1), (6, 6, 10, 10, 1)],
    "inner_latch": [(4, 1, 12, 15, 2), (4, 1, 5, 15, 0), (11, 1, 12, 15, 0), (5, 6, 11, 10, 1)],
    "controller": [(2, 2, 14, 14, 1), (4, 4, 12, 12, 2), (7, 7, 9, 9, 0)],
    "cap": [(4, 4, 12, 12, 1)],
    "latch_cap": [(4, 4, 12, 12, 1), (6, 6, 10, 10, 0)],
}
ROLES = ("beam", "armor", "ceramic", "socket", "conduit", "magnet", "extractor",
         "terminal", "interface", "manifold", "inner_latch")
DIRECTIONS = ("down", "up", "north", "south", "west", "east")
VECTORS = {
    (0, -1, 0): "down", (0, 1, 0): "up", (0, 0, -1): "north",
    (0, 0, 1): "south", (-1, 0, 0): "west", (1, 0, 0): "east",
}


def strips(values):
    first = 0
    for end in range(1, len(values) + 1):
        if end == len(values) or values[end] != values[first]:
            yield first, end, values[first]
            first = end


def surface(profile, bounds):
    """Return quads in face UV/depth coordinates with axial outward normals."""
    low_u, low_v, high_u, high_v = bounds
    depth = [[0] * 16 for _ in range(16)]
    for x0, y0, x1, y1, inset in PROFILES[profile]:
        for y in range(y0, y1):
            depth[y][x0:x1] = [inset] * (x1 - x0)

    # Merge islands of constant depth into rectangular floor quads.
    used = set()
    result = []
    for y in range(low_v, high_v):
        for x in range(low_u, high_u):
            if (x, y) in used:
                continue
            level = depth[y][x]
            x1, y1 = x + 1, y + 1
            while x1 < high_u and depth[y][x1] == level and (x1, y) not in used:
                x1 += 1
            while y1 < high_v and all(depth[y1][u] == level and (u, y1) not in used for u in range(x, x1)):
                y1 += 1
            used.update((u, v) for u in range(x, x1) for v in range(y, y1))
            result.append((0, 0, 1, [x, y1, level, x1, y1, level, x1, y, level, x, y, level]))

    # Coalesce side walls between each pair of adjacent depths.
    for x in range(low_u + 1, high_u):
        pairs = [(depth[y][x-1], depth[y][x]) for y in range(low_v, high_v)]
        for a, b, (left, right) in strips(pairs):
            if left != right:
                y0, y1 = low_v + a, low_v + b
                result.append((1 if left < right else -1, 0, 0,
                               [x, y0, left, x, y1, left, x, y1, right, x, y0, right]))
    for y in range(low_v + 1, high_v):
        pairs = [(depth[y-1][x], depth[y][x]) for x in range(low_u, high_u)]
        for a, b, (above, below) in strips(pairs):
            if above != below:
                x0, x1 = low_u + a, low_u + b
                result.append((0, 1 if above < below else -1, 0,
                               [x0, y, above, x1, y, above, x1, y, below, x0, y, below]))
    return result


def xyz(face, u, v, depth, latch):
    lo, hi = (3, 13) if latch else (0, 16)
    return {
        "north": (16 - u, 16 - v, lo + depth),
        "south": (u, 16 - v, hi - depth),
        "west": (lo + depth, 16 - v, u),
        "east": (hi - depth, 16 - v, 16 - u),
        "up": (u, 16 - depth, v),
        "down": (u, depth, 16 - v),
    }[face]


def element(face, quad, scale, latch, texture):
    du, dv, outward, points = quad
    texels = list(zip(points[::3], points[1::3], points[2::3]))
    vertices = [xyz(face, u, v, d * scale, latch) for u, v, d in texels]
    if outward:
        direction = face
        u, v, _ = zip(*texels)
        uv = [min(u), min(v), max(u), max(v)]
    else:
        a = xyz(face, 0, 0, 0, latch)
        b = xyz(face, du, dv, 0, latch)
        direction = VECTORS[tuple(end - start for start, end in zip(a, b))]
        uv = [0, 0, 1, 1]
    columns = list(zip(*vertices))
    surface = {"uv": uv, "texture": f"#{texture}"}
    if not latch or face in ("up", "down"):
        surface["cullface"] = face
    return {"from": [min(axis) for axis in columns], "to": [max(axis) for axis in columns],
            "faces": {direction: surface}}


def write_json(path, data):
    path.write_text(json.dumps(data, separators=(",", ":")) + "\n", encoding="utf-8")


def write_models():
    all_bounds = (0, 0, 16, 16)
    latch_bounds = (3, 0, 13, 16)
    latch_top = (3, 3, 13, 13)
    mesh = {name: surface(name, latch_bounds if name == "inner_latch" else
                          latch_top if name == "latch_cap" else all_bounds) for name in PROFILES}
    write_json(ASSET / "star_lifter_relief.json",
               {name: [[du, dv, outward, *vertices] for du, dv, outward, vertices in quads]
                for name, quads in mesh.items()})
    for tier in (2, 3, 4):
        def texture_name(name):
            return f"gt_shanhai:block/star_lifter/{name}_{tier}"

        scale = .50 + .25 * (tier - 2)
        for role in ROLES:
            textures = {"side": texture_name(role), "particle": "#side"}
            if role in ("beam", "conduit", "terminal", "inner_latch"):
                textures["top"] = texture_name(f"{role}_cap")
                textures["bottom"] = "#top"
            elif role == "interface":
                textures["top"], textures["bottom"] = texture_name("interface_top"), texture_name("interface_bottom")
            parts = []
            for face in DIRECTIONS:
                end = face in ("up", "down")
                texture = ("top" if face == "up" else "bottom") if end and "top" in textures else "side"
                profile = "latch_cap" if end and role == "inner_latch" else "cap" if end else role
                parts.extend(element(face, quad, scale, role == "inner_latch", texture) for quad in mesh[profile])
            quads = ",\n".join("    " + json.dumps(part, separators=(",", ":")) for part in parts)
            (MODELS / f"{role}_{tier}.json").write_text(
                '{\n  "parent":"minecraft:block/block",\n  "textures":' + json.dumps(textures)
                + ',\n  "elements":[\n' + quads + '\n  ]\n}\n', encoding="utf-8")
            if role in ("armor", "ceramic"):
                write_json(MODELS / f"{role}_seam_{tier}.json",
                           {"parent": texture_name(role), "textures": {"side": texture_name(f"{role}_seam")}})


if __name__ == "__main__":
    write_models()
