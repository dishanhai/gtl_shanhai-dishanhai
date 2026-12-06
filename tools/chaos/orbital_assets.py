"""Compile the orbital art to Minecraft models and a Builder resource pack."""

import argparse
import json
import struct
import zipfile
import zlib
from pathlib import Path
from tempfile import TemporaryDirectory

from orbital_material_motion import animation
from orbital_materials import (ACCENTS, DEVICES, DIRECTIONS, DUCTS, FACING, SIX_FACE, SIZE,
                               STRUCTURE, device, draw, duct, matrix, structure)

NAMESPACE = "gt_shanhai"
FACING_ROTATION = {"north": {}, "east": {"y": 90}, "south": {"y": 180}, "west": {"y": 270},
                   "up": {"x": 270}, "down": {"x": 90}}
VECTORS = dict(zip(DIRECTIONS, ((0, 0, -1), (0, 0, 1), (1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0))))
OPPOSITE = dict(zip(DIRECTIONS, ("south", "north", "west", "east", "down", "up")))
# World directions toward the left, right, top and bottom of each Minecraft face UV.
FACE_EDGES = {
    "north": ("east", "west", "up", "down"), "south": ("west", "east", "up", "down"),
    "east": ("south", "north", "up", "down"), "west": ("north", "south", "up", "down"),
    "up": ("west", "east", "north", "south"), "down": ("west", "east", "south", "north"),
}
MATRIX_KINDS = ("side", "maintenance", "top", "bottom")
DUCT_SHOULDERS = ((4, 7, 5, 9), (11, 7, 12, 9), (7, 4, 9, 5), (7, 11, 9, 12))
DUCT_TRACES = ((5, 7, 7, 9), (9, 7, 11, 9), (7, 5, 9, 7), (7, 9, 9, 11))
DUCT_COUPLER = (7, 7, 9, 9)


def png(pixels):
    def chunk(kind, payload):
        return (struct.pack(">I", len(payload)) + kind + payload
                + struct.pack(">I", zlib.crc32(kind + payload)))
    height = len(pixels) // SIZE
    rows = b"".join(b"\0" + bytes(c for pixel in pixels[row * SIZE:(row + 1) * SIZE] for c in pixel)
                    for row in range(height))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


def save_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def sprite(name):
    return f"{NAMESPACE}:block/chaos/{name}"


def model_id(name):
    return f"{NAMESPACE}:block/chaos_{name}"


def texture_owner(name):
    return next(key for key in sorted(DEVICES, key=len, reverse=True)
                if name == key or name.startswith(key + "_"))


def uv_coords(face, pos):
    x, y, z = pos
    return {"north": (16-x, 16-y), "south": (x, 16-y), "west": (z, 16-y), "east": (16-z, 16-y),
            "up": (x, z), "down": (x, 16-z)}[face]


def face_rect(face, low, high):
    a, b = uv_coords(face, low), uv_coords(face, high)
    return [min(a[0], b[0]), min(a[1], b[1]), max(a[0], b[0]), max(a[1], b[1])]


def axis_of(face):
    return next(i for i, offset in enumerate(VECTORS[face]) if offset)


def box(low, high, textures, cull=False):
    return {"from": list(low), "to": list(high), "faces": {
        face: {"texture": name, "uv": face_rect(face, low, high), **({"cullface": face} if cull else {})}
        for face, name in textures.items()
    }}


def boundary(face, depth, left, top, right, bottom, name, cull=False):
    # Invert the UV projection and describe the panel as a single coplanar Minecraft face.
    def point(u, v):
        return {"north": (16-u, 16-v, depth), "south": (u, 16-v, depth), "west": (depth, 16-v, u),
                "east": (depth, 16-v, 16-u), "up": (u, depth, v), "down": (u, depth, 16-v)}[face]
    a, b = point(left, top), point(right, bottom)
    return box(tuple(map(min, a, b)), tuple(map(max, a, b)), {face: name}, cull)


def duct_joint_name(key, face, index):
    return f"{key}/{face}_coupler" if index == 4 else f"{key}/{face}_trace_{index}"


def model(elements, particle, masks, light):
    output = {"parent": "minecraft:block/block", "textures": {"particle": particle},
              "render_type": "minecraft:cutout" if light else "minecraft:solid", "elements": []}

    def reference(path):
        name = path.rsplit("/", 1)[-1]
        output["textures"][name] = path
        return "#" + name

    for element in elements:
        output["elements"].append({**element, "faces": {
            face: {**data, "texture": reference(data["texture"])} for face, data in element["faces"].items()
        }})
        for face, data in element["faces"].items():
            texture = masks.get(data["texture"])
            if not texture:
                continue
            # Offset only the face normal. UV and the transverse seams stay pixel-exact.
            axis = axis_of(face)
            offset = .002 * VECTORS[face][axis]
            low, high = element["from"].copy(), element["to"].copy()
            low[axis] += offset
            high[axis] += offset
            output["elements"].append({
                "from": low, "to": high, "shade": False,
                "forge_data": {"block_light": min(10, 6 + light), "sky_light": 5, "ambient_occlusion": False},
                "faces": {face: {**data, "texture": reference(texture)}},
            })
    return output


def access_models(output):
    rails, rungs = sprite("beam"), sprite("deck")
    ladder = [box((x, 0, 14), (x + 2, 16, 16), dict.fromkeys(DIRECTIONS, rails)) for x in (1, 13)]
    ladder += [box((3, y, 13), (13, y + 2, 16), dict.fromkeys(DIRECTIONS, rungs)) for y in (2, 6, 10, 14)]
    save_json(output / "models/block/chaos_service_ladder.json", model(ladder, rails, {}, 0))
    save_json(output / "blockstates/chaos_service_ladder.json", {"variants": {
        f"facing={face}": {"model": model_id("service_ladder"), **FACING_ROTATION[face]}
        for face in ("north", "east", "south", "west")
    }})

    parents = {"straight": "stairs", "inner": "inner_stairs", "outer": "outer_stairs"}
    names = {shape: "industrial_stairs" + ("" if shape == "straight" else "_" + shape) for shape in parents}
    for shape, parent in parents.items():
        save_json(output / "models/block" / f"chaos_{names[shape]}.json", {
            "parent": "minecraft:block/" + parent,
            "textures": {"bottom": rails, "top": rungs, "side": sprite("alloy")},
        })
    variants = {}
    for face, base in {"east": 0, "south": 90, "west": 180, "north": 270}.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                kind, _, corner = shape.partition("_")
                rotation = (base - (90 if corner == "left" else 0) + (90 if half == "top" and corner else 0)) % 360
                variant = {"model": model_id(names[kind])}
                if half == "top":
                    variant["x"] = 180
                if rotation:
                    variant["y"] = rotation
                if half == "top" or rotation:
                    variant["uvlock"] = True
                variants[f"facing={face},half={half},shape={shape}"] = variant
    save_json(output / "blockstates/chaos_industrial_stairs.json", {"variants": variants})
    for key in ("service_ladder", "industrial_stairs"):
        save_json(output / "models/item" / f"chaos_{key}.json", {"parent": model_id(key)})


def assets(output, builder=False):
    texture_root = output / "textures/block/chaos"
    texture_root.mkdir(parents=True, exist_ok=True)
    masks, mask_alias, bases = {}, {}, {}

    def save(name, tile, face=""):
        base = png(tile.image)
        if base in bases:
            # Identical UV art can be used by multiple faces of one machine.
            existing = bases[base]
            if texture_owner(name) != texture_owner(existing):
                raise ValueError(f"Unrelated devices share the same base pixels: {name}, {existing}")
            name = existing
        else:
            bases[base] = name
            texture_root.joinpath(name + ".png").write_bytes(base)
        if any(pixel[3] for pixel in tile.mask):
            frames, metadata = animation(texture_owner(name), face, tuple(tile.mask))
            mask = png([pixel for frame in frames for pixel in frame])
            animated = len(frames) > 1
            signature = mask, json.dumps(metadata) if animated else ""
            target = mask_alias.get(signature)
            if target is None:
                target = name + "_emissive"
                texture_root.joinpath(target + ".png").write_bytes(mask)
                if animated:
                    save_json(texture_root / (target + ".png.mcmeta"), {"animation": metadata})
                    if not builder:
                        idle = texture_root.with_name("chaos_idle")
                        idle.mkdir(exist_ok=True)
                        idle.joinpath(target + ".png").write_bytes(png(frames[0]))
                mask_alias[signature] = target
            if sprite(name) in masks and masks[sprite(name)] != sprite(target):
                raise ValueError(f"Texture {name} has conflicting mask assignments")
            masks[sprite(name)] = sprite(target)
        return sprite(name)

    def put(name, elements, particle, light):
        save_json(output / "models/block" / f"chaos_{name}.json",
                  model(elements, particle, masks if light else {}, light))

    def apply(name):
        return {"model": model_id(name)}

    def part(name, **when):
        return {"apply": apply(name), **({"when": when} if when else {})}

    access_models(output)
    for key, (_, _, light, *_) in DEVICES.items():
        variants = None
        if key in STRUCTURE:
            tex = save(key, structure(key))
            put(key, [box((0, 0, 0), (16, 16, 16), dict.fromkeys(DIRECTIONS, tex), True)], tex, light)
        elif key == "matrix":
            kinds = {kind: [save(f"matrix_{kind}_{bits:x}", matrix(kind, bits)) for bits in range(16)]
                     for kind in MATRIX_KINDS}
            fallback, parts = [], []
            for face in DIRECTIONS:
                depth = 16 if sum(VECTORS[face]) > 0 else 0
                kind = {"up": "top", "down": "bottom", "south": "maintenance"}.get(face, "side")
                fallback.append(boundary(face, depth, 0, 0, 16, 16, kinds[kind][0], True))
                allowed = (kind, "maintenance") if kind == "side" else (("side", kind) if face == "south" else (kind,))
                for style in allowed:
                    for bits, tex in enumerate(kinds[style]):
                        name = f"matrix/{face}_{style}_{bits:x}"
                        put(name, [boundary(face, depth, 0, 0, 16, 16, tex, True)], tex, light)
                        parts.append(part(name, **{face: f"{style}_{bits:x}"}))
            put(key, fallback, kinds["side"][0], light)
            # The Builder schematic supplies these face properties. Forge resolves them at render time.
            if builder:
                variants = {"multipart": parts}
        elif key in DUCTS:
            tex = {name: save(f"{key}_{name}", duct(key, name), name)
                   for name in ("housing", "sealed", "rail_u", "rail_v", "adapter", "terminal", "joint")}
            parts, hub, caps = [], [], []
            for face in DIRECTIONS:
                axis = axis_of(face)
                plus = sum(VECTORS[face]) > 0
                depth = 12 if plus else 4
                hub.extend(boundary(face, depth, *bounds, tex["housing"]) for bounds in
                           ((4, 4, 12, 5), (4, 11, 12, 12), (4, 5, 5, 11), (11, 5, 12, 11)))
                cap_name = f"{key}/{face}_cap"
                cap = boundary(face, depth, 5, 5, 11, 11, tex["sealed"])
                caps.append(cap)
                put(cap_name, [cap], tex["housing"], light)
                parts.append(part(cap_name, **{face: "cap"}))
                conditions = []
                normal = 1 if plus else -1
                for edge, bounds in enumerate(DUCT_TRACES):
                    name = duct_joint_name(key, face, edge)
                    branch = FACE_EDGES[face][edge]
                    branch_normal = sum(VECTORS[branch])
                    branch_depth = (12 if branch_normal > 0 else 4) + .004 * branch_normal
                    riser = DUCT_SHOULDERS[FACE_EDGES[branch].index(face)]
                    put(name, [boundary(face, depth + .004 * normal, *bounds, tex["joint"]),
                               boundary(branch, branch_depth, *riser, tex["joint"])], tex["housing"], light)
                    conditions.append({face: "cap", branch: "arm|adapter"})
                    parts.append(part(name, **conditions[-1]))
                name = duct_joint_name(key, face, 4)
                put(name, [boundary(face, depth + .004 * normal, *DUCT_COUPLER, tex["joint"])], tex["housing"], light)
                parts.append(part(name, OR=conditions))
                side_textures = {}
                for side in DIRECTIONS:
                    if axis_of(side) == axis:
                        continue
                    origin = uv_coords(side, (0, 0, 0))
                    side_textures[side] = tex["rail_u" if uv_coords(side, VECTORS[face])[0] != origin[0] else "rail_v"]
                low, high = [5] * 3, [11] * 3
                low[axis], high[axis] = (12, 16) if plus else (0, 4)
                arm = [box(low, high, side_textures)]
                for side in side_textures:
                    side_normal = sum(VECTORS[side])
                    side_depth = (12 if side_normal > 0 else 4) + .004 * side_normal
                    shoulder = DUCT_SHOULDERS[FACE_EDGES[side].index(face)]
                    arm.append(boundary(side, side_depth, *shoulder, tex["joint"]))
                arm_name = f"{key}/{face}_arm"
                put(arm_name, arm, tex["housing"], light)
                parts.append(part(arm_name, **{face: "arm"}))
                adapter = arm.copy()
                step = 14 if plus else 2
                adapter.extend(boundary(face, step, *bounds, tex["adapter"]) for bounds in
                               ((4, 4, 12, 5), (4, 11, 12, 12), (4, 5, 5, 11), (11, 5, 12, 11)))
                adapter.append(boundary(face, 16 if plus else 0, 5, 5, 11, 11, tex["terminal"], True))
                adapter_name = f"{key}/{face}_adapter"
                put(adapter_name, adapter, tex["housing"], light)
                parts.append(part(adapter_name, **{face: "adapter"}))
            put(f"{key}/hub", hub, tex["housing"], light)
            put(key, hub + caps, tex["housing"], light)
            if builder:
                variants = {"multipart": [part(f"{key}/hub"), *parts]}
        else:
            tex = {face: save(f"{key}_{face}", device(key, face), face) for face in DIRECTIONS}
            # The phase-crystal plinth is inset and its planar facets use the original pixel grid.
            if key == "phase_crystal":
                pieces = [box((2, 0, 2), (14, 3, 14), tex),
                          box((2, 3, 2), (14, 12, 14), tex),
                          box((4, 12, 4), (12, 14, 12), tex),
                          box((7, 14, 7), (9, 15, 9), tex)]
            else:
                pieces = [box((0, 0, 0), (16, 16, 16), tex, True)]
            put(key, pieces, tex["north"], light)
        if variants is None:
            rotations = FACING_ROTATION if key == "extractor" else {d: FACING_ROTATION[d] for d in DIRECTIONS[:4]}
            variants = {"variants": ({f"facing={face}": {**apply(key), **rotation}
                                      for face, rotation in rotations.items()} if key in FACING else {"": apply(key)})}
        # Forge reads plain registered blockstates. Connected models are selected with client-side ModelData.
        save_json(output / "blockstates" / f"chaos_{key}.json", variants)
        save_json(output / "models/item" / f"chaos_{key}.json", {"parent": model_id(key)})
        if not builder:
            block = f"{NAMESPACE}:chaos_{key}"
            save_json(output.parent.parent / "data/gt_shanhai/loot_tables/blocks" / f"chaos_{key}.json", {
                "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": block}],
                                                      "conditions": [{"condition": "minecraft:survives_explosion"}]}],
            })


def zip_pack(root, output, description):
    save_json(root / "pack.mcmeta", {"pack": {"pack_format": 15, "description": description}})
    output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for path in sorted(root.rglob("*")):
            if path.is_file():
                info = zipfile.ZipInfo(path.relative_to(root).as_posix(), (1980, 1, 1, 0, 0, 0))
                archive.writestr(info, path.read_bytes(), compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)


def builder_pack(output):
    with TemporaryDirectory(prefix="chaos-orbital-") as temp:
        root = Path(temp)
        assets(root / "assets" / NAMESPACE, builder=True)
        zip_pack(root, output, "GTSH Chaos Orbital Builder Assets")


def static_pack(source, output):
    from orbital_asset_checks import sprite_frames

    with TemporaryDirectory(prefix="chaos-orbital-static-") as temp:
        root = Path(temp)
        textures = Path("textures/block/chaos")
        target = root / "assets" / NAMESPACE / textures
        target.mkdir(parents=True)
        for meta in sorted((source / textures).glob("*.png.mcmeta")):
            image = meta.with_suffix("")
            frames = sprite_frames(image.read_bytes(), image, meta.read_bytes())
            target.joinpath(image.name).write_bytes(png(frames[0]))
        zip_pack(root, output, "GTSH Chaos Orbital Static Textures")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--builder-pack", type=Path)
    parser.add_argument("--static-pack", type=Path)
    args = parser.parse_args()
    assets(args.output)
    from orbital_asset_checks import validate
    print(json.dumps(validate(args.output, require_idle=True)))
    if args.builder_pack:
        builder_pack(args.builder_pack)
    if args.static_pack:
        static_pack(args.output, args.static_pack)
