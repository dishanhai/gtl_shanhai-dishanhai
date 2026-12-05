"""Resolve editable Builder variants and review scenes from the same world-space socket rules."""

from orbital_assets import DIRECTIONS, FACE_EDGES, OPPOSITE, VECTORS, duct_joint_name
from orbital_materials import DUCTS, SOCKETS

HORIZONTAL = ("north", "east", "south", "west")


def delta(pos, direction):
    return tuple(a + b for a, b in zip(pos, VECTORS[direction]))


def effective_extractor(world, pos, facing="north"):
    for side in (facing, OPPOSITE[facing]):
        if world.get(delta(pos, side), (None,))[0] == "vacuum_duct":
            return facing
    for side in DIRECTIONS:
        if world.get(delta(pos, side), (None,))[0] == "vacuum_duct":
            return OPPOSITE[side]
    return facing


def links(world, pos, key):
    result = {}
    for face in DIRECTIONS:
        target = delta(pos, face)
        adjacent, facing = world.get(target, ("air", "north"))
        if adjacent == key:
            result[face] = "arm"
            continue
        allowed = SOCKETS[DUCTS[key]].get(adjacent, ())
        expected = OPPOSITE[face]
        if allowed and adjacent == "extractor":
            axis = effective_extractor(world, target, facing)
            connected = expected in (axis, OPPOSITE[axis])
        elif allowed and adjacent == "controller":
            connected = expected == OPPOSITE[facing]
        else:
            connected = allowed == "*"
        result[face] = "adapter" if connected else "cap"
    return result


def duct_parts(key, states):
    parts = [f"{key}/hub", *(f"{key}/{face}_{states[face]}" for face in DIRECTIONS)]
    for face, directions in FACE_EDGES.items():
        if states[face] != "cap":
            continue
        branches = [i for i, direction in enumerate(directions) if states[direction] != "cap"]
        parts.extend(duct_joint_name(key, face, i) for i in branches)
        if branches:
            parts.append(duct_joint_name(key, face, 4))
    return parts


def panels(world, pos, facing):
    result = {}
    for face, edges in FACE_EDGES.items():
        mask = sum(1 << i for i, edge in enumerate(edges) if world.get(delta(pos, edge), (None,))[0] == "matrix")
        kind = {"up": "top", "down": "bottom", OPPOSITE[facing]: "maintenance"}.get(face, "side")
        result[face] = f"{kind}_{mask:x}"
    return result


def builder_properties(world, pos):
    key, facing = world[pos]
    if key in DUCTS:
        return links(world, pos, key)
    if key == "matrix":
        return panels(world, pos, facing)
    if key == "extractor":
        return {"facing": effective_extractor(world, pos, facing)}
    return {}

