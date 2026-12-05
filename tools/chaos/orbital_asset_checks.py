"""Validate generated files, projected interfaces and registered orbital model references."""

import argparse
import itertools
import json
import struct
import zlib
from collections import Counter, defaultdict
from pathlib import Path, PurePosixPath
from zipfile import ZipFile

from orbital_assets import (DIRECTIONS, DUCT_COUPLER, DUCT_SHOULDERS, DUCT_TRACES, FACE_EDGES, OPPOSITE,
                            VECTORS, axis_of, duct_joint_name, uv_coords)
from orbital_material_layout import duct_parts, effective_extractor, links, panels
from orbital_material_motion import protected_pixel
from orbital_materials import DEVICES, DUCTS, PORT_PIXELS, SOCKETS


def decode(data):
    signature = b"\x89PNG\r\n\x1a\n"
    assert data[:8] == signature, "Invalid PNG signature"
    height = 0
    payload = []
    offset = len(signature)
    while offset < len(data):
        length, kind = struct.unpack_from(">I4s", data, offset)
        body = data[offset + 8:offset + 8 + length]
        assert zlib.crc32(kind + body) == struct.unpack_from(">I", data, offset + length + 8)[0], kind
        if kind == b"IHDR":
            width, height, *spec = struct.unpack(">IIBBBBB", body)
            assert spec == [8, 6, 0, 0, 0], "Expected unfiltered RGBA8 PNG"
            assert width == 16 and height > 0 and height % 16 == 0, (width, height)
        elif kind == b"IDAT":
            payload.append(body)
        offset += 12 + length
    assert height and payload
    rows = zlib.decompress(b"".join(payload))
    assert len(rows) == height * 65 and all(rows[y * 65] == 0 for y in range(height))
    rgba = b"".join(rows[y * 65 + 1:(y + 1) * 65] for y in range(height))
    return tuple(tuple(rgba[i:i + 4]) for i in range(0, len(rgba), 4))


def sprite_frames(data, name, metadata=None):
    try:
        rgba = decode(data)
        frames = tuple(rgba[i:i+256] for i in range(0, len(rgba), 256))
        if metadata is None:
            assert len(frames) == 1, "16×16 required for a sprite without animation metadata"
        else:
            options = json.loads(metadata)["animation"]
            assert str(name).endswith("_emissive.png"), "Only emissive sprites may use animation strips"
            assert tuple(options[key] for key in ("width", "height", "interpolate")) == (16, 16, False)
            timeline = options["frames"]
            assert all(type(step["index"]) is int and type(step["time"]) is int and step["time"] >= 2
                       for step in timeline), timeline
            assert timeline[0]["index"] == 0 and {step["index"] for step in timeline} == set(range(len(frames)))
            assert len(frames) >= 3 and len(frames) == len(set(frames)), "Animation needs distinct hard-pixel frames"
        return frames
    except (AssertionError, KeyError, struct.error, zlib.error, ValueError) as exc:
        raise ValueError(f"{name}: {exc}") from exc


def group_duplicates(textures):
    groups = defaultdict(list)
    for name, data in sorted(textures.items()):
        groups[tuple(pixel if pixel[3] else (0, 0, 0, 0) for pixel in data)].append(name)
    return sorted(names for names in groups.values() if len(names) > 1)


def read_zip(path):
    with ZipFile(path) as archive:
        files = {name: archive.read(name) for name in archive.namelist() if not name.endswith("/")}
    images = {PurePosixPath(name).stem: sprite_frames(data, name, files.get(name + ".mcmeta"))[0]
              for name, data in files.items() if "/textures/block/chaos/" in name and name.endswith(".png")}
    return images, files


def lit_pixels(texture):
    return {(i % 16, i // 16) for i, rgba in enumerate(texture) if rgba[3]}


def matrix_uv(face, pos):
    return tuple(int(min(15, max(0, value))) for value in uv_coords(face, pos))


def edge_positions(direction):
    axis = axis_of(direction)
    for a, b in itertools.product(range(16), repeat=2):
        oriented = iter((a + .5, b + .5))
        yield tuple((15.5 if sum(VECTORS[direction]) > 0 else .5) if d == axis else next(oriented)
                    for d in range(3))


def validate(output, *, require_idle=False):
    source = output / "textures/block/chaos"
    metadata = {p.name.removesuffix(".png.mcmeta"): p.read_bytes() for p in source.glob("*.png.mcmeta")}
    strips = {p.stem: sprite_frames(p.read_bytes(), p, metadata.get(p.stem)) for p in source.glob("*.png")}
    assert metadata.keys() <= strips.keys(), "Orphaned animation metadata"
    textures = {name: frames[0] for name, frames in strips.items()}
    assert textures, source
    idle_root = source.with_name("chaos_idle")
    if require_idle or idle_root.is_dir():
        idle = {p.stem: sprite_frames(p.read_bytes(), p)[0] for p in idle_root.glob("*.png")}
        assert idle == {name: textures[name] for name in metadata}, "Forge idle sprites must match animation frame zero"
    duplicates = group_duplicates({name: tuple(itertools.chain.from_iterable(frames)) for name, frames in strips.items()})
    assert not duplicates, duplicates
    for key in ("deck", "ceramic", "armor", "shell_frame"):
        tile = textures[key]
        assert all(tile[y * 16] == tile[y * 16 + 15] for y in range(16)), key
        assert tile[:16] == tile[-16:], key
    for y in (7, 8):
        assert textures["armor"][y * 16] == textures["shell_frame"][y * 16 + 15], y
    is_mask = lambda name: name.endswith("_emissive")
    for name, frames in strips.items():
        for frame in frames:
            alpha = {p[3] for p in frame}
            assert alpha == ({0, 255} if is_mask(name) else {255}), (name, alpha)
            if len(frames) > 1:
                assert lit_pixels(frames[0]) <= lit_pixels(frame), name
                assert sum(a != b for a,b in zip(frames[0], frame)) <= 16, name
    models = {}
    root = output / "models/block"
    for path in root.rglob("chaos_*.json"):
        if path.stem[6:] not in DEVICES:
            continue
        models[path.stem[6:]] = json.loads(path.read_text(encoding="utf-8"))
        directory = path.with_suffix("")
        if directory.is_dir():
            for item in directory.glob("*.json"):
                models[f"{path.stem[6:]}/{item.stem}"] = json.loads(item.read_text(encoding="utf-8"))
    assert DEVICES.keys() <= models.keys()
    used, assignments, animated_faces, visible_motion = set(), set(), set(), set()

    def texture_name(face):
        reference = face["texture"]
        assert reference.startswith("#"), reference
        name = reference[1:]
        used.add(name)
        assert name in textures, name
        return name

    def masks(model, side):
        return [f for part in models[model]["elements"] if part.get("forge_data")
                for face, f in part["faces"].items() if face == side]

    for name, spec in models.items():
        key = name.split("/")[0]
        base_for_mask = {}
        for element in spec["elements"]:
            for face, f in element["faces"].items():
                tex = texture_name(f)
                assert spec["textures"].get(tex) == f"gt_shanhai:block/chaos/{tex}", (name, face, tex)
                u0, v0, u1, v1 = f["uv"]
                assert 0 <= u0 < u1 <= 16 and 0 <= v0 < v1 <= 16, (name, face, f["uv"])
                if "forge_data" not in element:
                    assert not is_mask(tex), (name, face, tex)
                    base_for_mask[face] = (tex, f, element)
                    continue
                base, base_face, original = base_for_mask[face]
                assert is_mask(tex) and base_face["uv"] == f["uv"], (name, face)
                axis = axis_of(face)
                for coord in ("from", "to"):
                    diff = [a - b for a, b in zip(element[coord], original[coord])]
                    assert abs(diff[axis] - .002 * VECTORS[face][axis]) < 1e-6
                    assert all(value == 0 for i, value in enumerate(diff) if i != axis)
                assert all(mask == world for world, mask in zip(textures[base], textures[tex]) if mask[3]), (name, face)
                assignments.add((base, tex))
                must_animate = (key not in DUCTS or base.endswith(("_rail_u", "_rail_v")))
                assert (tex in metadata) == must_animate, (name, face, tex)
                if not must_animate:
                    continue
                animated_faces.add((name, face))
                for frame in strips[tex][1:]:
                    assert all(a == b or not protected_pixel(key, face, i % 16, i // 16)
                               for i, (a, b) in enumerate(zip(textures[tex], frame))), (name, face, tex)
                # A pulse has to appear in the model's sampled UV, not in an unused part of the atlas.
                x1, y1, x2, y2 = f["uv"]
                visible = [y * 16 + x for y in range(y1, y2) for x in range(x1, x2)]
                moving = any(frame[i] != textures[tex][i] for frame in strips[tex] for i in visible)
                if moving:
                    visible_motion.add((name, face))
                assert moving or key == "phase_crystal", (name, face, tex)
    assert textures.keys() == used, sorted(textures.keys() - used)
    assert animated_faces == visible_motion, sorted(animated_faces - visible_motion)
    for key, device in DEVICES.items():
        if device[2] and key not in DUCTS:
            assert all((key, face) in animated_faces for face in DIRECTIONS), key

    variants_checked = 0
    routed_checked = 0
    for key, family in DUCTS.items():
        u, v = (strips[f"{key}_rail_{axis}_emissive"] for axis in ("u", "v"))
        assert metadata[f"{key}_rail_u_emissive"] == metadata[f"{key}_rail_v_emissive"], key
        assert len(u) == len(v) and all(tuple(a[(15-x)*16+y] for y in range(16) for x in range(16)) == b
                                       for a, b in zip(u, v)), key
        for face in DIRECTIONS:
            expected = OPPOSITE[face]
            terminal = masks(f"{key}/{face}_adapter", face)
            terminal_port = next(f for f in terminal if f.get("cullface") == face)
            assert lit_pixels(textures[texture_name(terminal_port)]) == PORT_PIXELS
            arm = models[f"{key}/{face}_arm"]["elements"][0]
            end = arm["to"] if sum(VECTORS[face]) > 0 else arm["from"]
            axis = axis_of(face)
            assert end[axis] == (16 if sum(VECTORS[face]) > 0 else 0)
            assert all((arm["from"][i], arm["to"][i]) == (5, 11) for i in range(3) if i != axis)
            for side in arm["faces"]:
                i = FACE_EDGES[side].index(face)
                shoulder = next(layer for layer in masks(f"{key}/{face}_arm", side)
                                if texture_name(layer) == f"{key}_joint_emissive")
                trace_model = duct_joint_name(key, side, i)
                trace, riser = masks(trace_model, side)[0], masks(trace_model, face)[0]
                core = masks(duct_joint_name(key, side, 4), side)[0]
                assert shoulder["uv"] == list(DUCT_SHOULDERS[i]) and trace["uv"] == list(DUCT_TRACES[i])
                assert riser["uv"] == list(DUCT_SHOULDERS[FACE_EDGES[face].index(side)])
                assert core["uv"] == list(DUCT_COUPLER)
                joint = textures[texture_name(shoulder)]
                x0, y0, x1, y1 = arm["faces"][side]["uv"]
                seam = ([(x1-1, y) for y in (7, 8)], [(x0, y) for y in (7, 8)],
                        [(x, y1-1) for x in (7, 8)], [(x, y0) for x in (7, 8)])[i]
                mask = texture_name(masks(f"{key}/{face}_arm", side)[0])
                assert all(frame[y * 16 + x] == joint[7 * 16 + 7] for frame in strips[mask] for x, y in seam)
                routed_checked += 1
                a = textures[texture_name(masks(f"{key}/{face}_arm", side)[0])]
                b = textures[texture_name(masks(f"{key}/{expected}_arm", side)[0])]
                coords = zip(edge_positions(face), edge_positions(expected))
                opposite = [matrix_uv(side, p) + matrix_uv(side, q) for p, q in coords]
                assert all(a[v * 16 + u] == b[t * 16 + s] for u, v, s, t in opposite), (key, face, side)
                assert len({(u, v) for u, v, _, _ in opposite if a[v * 16 + u][3]}) == 2
                variants_checked += 1

            for device, eligibility in SOCKETS[family].items():
                faces = DIRECTIONS if eligibility == "*" else eligibility
                for eligible in faces:
                    kind = {"up": "top", "down": "bottom", "south": "maintenance"}.get(eligible, "side")
                    source_model = f"matrix/{eligible}_{kind}_0" if device == "matrix" else device
                    layers = masks(source_model, eligible)
                    assert any(lit_pixels(textures[texture_name(layer)]) & {(x, y) for x in range(5, 11)
                               for y in range(5, 11)} == PORT_PIXELS for layer in layers), (key, device, eligible)
                    variants_checked += 1

        for states in itertools.product(("cap", "arm", "adapter"), repeat=6):
            world = {(0, 0, 0): (key, "north")}
            all_faces_device = {"data": "switch", "energy": "converter", "matter": "decomposer"}[family]
            for face, state in zip(DIRECTIONS, states):
                if state != "cap":
                    world[VECTORS[face]] = (key if state == "arm" else all_faces_device, "north")
            resolved = links(world, (0,0,0), key)
            assert tuple(resolved.values()) == states
            route = duct_parts(key, resolved)
            for face, axes in FACE_EDGES.items():
                count = sum(resolved[axis] != "cap" for axis in axes) if resolved[face] == "cap" else 0
                assert sum(f"{key}/{face}_trace_{i}" in route for i in range(4)) == count
                assert (f"{key}/{face}_coupler" in route) == bool(count)
                routed_checked += 1
            variants_checked += 1

    for face, edges in FACE_EDGES.items():
        direction_axis = axis_of(face)
        styles = (("top",) if face == "up" else ("bottom",) if face == "down" else ("side", "maintenance"))
        for bits, style in itertools.product(range(16), styles):
            panel = f"matrix/{face}_{style}_{bits:x}"
            f = masks(panel, face)[0]
            ink = textures[texture_name(f)]
            for bit, direction in enumerate(edges):
                axis = axis_of(direction)
                coordinates = {matrix_uv(face, p) for p in edge_positions(direction)
                               if p[direction_axis] == .5}
                assert axis != direction_axis and len(coordinates) == 16
                actual = {uv for uv in coordinates if uv in lit_pixels(ink)}
                assert len(actual) == (2 if bits & (1 << bit) else 0), (panel, direction, actual)
                if actual:
                    opposite = OPPOSITE[direction]
                    other_bit = edges.index(opposite)
                    other = masks(f"matrix/{face}_{style}_{1 << other_bit:x}", face)[0]
                    other_ink = textures[texture_name(other)]
                    pair = {(matrix_uv(face, p), matrix_uv(face, q))
                            for p, q in zip(edge_positions(direction), edge_positions(opposite))
                            if p[direction_axis] == .5}
                    assert all(ink[uv[1] * 16 + uv[0]] == other_ink[st[1] * 16 + st[0]] for uv, st in pair)
                variants_checked += 1

    for facing in DIRECTIONS:
        world = {(0, 0, 0): ("extractor", "north"), VECTORS[OPPOSITE[facing]]: ("vacuum_duct", "north")}
        assert effective_extractor(world, (0, 0, 0), facing) == facing
        vor = links(world, VECTORS[OPPOSITE[facing]], "vacuum_duct")
        assert vor[facing] == "adapter" and Counter(vor.values()) == {"adapter": 1, "cap": 5}
        variants_checked += 1
    for facing in DIRECTIONS[:4]:
        world = {(0, 0, 0): ("controller", facing)}
        for approach in DIRECTIONS:
            assert links(world, VECTORS[approach], "data_bus")[OPPOSITE[approach]] == (
                "adapter" if approach == OPPOSITE[facing] else "cap")
            variants_checked += 1
    for key in DUCTS:
        for wrong in DUCTS.keys() - {key}:
            for face in DIRECTIONS:
                connected = links({VECTORS[face]: (wrong, "north")}, (0, 0, 0), key)
                assert connected[face] == "cap"
                variants_checked += 1
    for size in (3, 8, 16):
        world = {(x, 0, z): ("matrix", "north") for x, z in itertools.product(range(size), repeat=2)}
        flags = Counter(int(panels(world, pos, "north")["up"].split("_")[1], 16).bit_count() for pos in world)
        assert flags == {2: 4, 3: (size - 2) * 4, 4: (size - 2) ** 2}
        variants_checked += len(world)
    return {"base": sum(not is_mask(p) for p in textures), "masks": sum(is_mask(p) for p in textures),
            "models": len(models), "exact_duplicate_groups": duplicates, "mask_assignments": len(assignments),
            "animated_sprites": len(metadata), "animated_frames": sum(len(strips[name]) for name in metadata),
            "animated_model_faces": len(animated_faces), "shared_first_frame_groups": group_duplicates(textures),
            "connectivity_and_uv_cases": variants_checked, "joint_route_cases": routed_checked}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("assets", type=Path)
    args = parser.parse_args()
    print(json.dumps(validate(args.assets), indent=2))

