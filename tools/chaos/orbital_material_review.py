"""Produce native-size atlases and orthographic reviews from the exported orbital models."""

import argparse
import hashlib
import itertools
import json
from collections import Counter, defaultdict
from functools import lru_cache
from pathlib import Path, PurePosixPath

import numpy as np
from PIL import Image, ImageDraw, ImageOps

from orbital import OrbitalStructure
from orbital_asset_checks import group_duplicates, read_zip, sprite_frames, validate
from orbital_assets import DIRECTIONS, OPPOSITE, VECTORS, axis_of, texture_owner
from orbital_material_layout import duct_parts, effective_extractor, links, panels
from orbital_materials import DEVICES, DUCTS, FACING

BACKGROUND = "#111923"
LIGHT = "#d5deea"
MUTED = "#9aadc3"
NEAREST = Image.Resampling.NEAREST
ISO = ((.866, 0, -.866), (.38, -.91, .38), (1, 1, 1))
NON_OCCLUDING = {"phase_crystal", *DUCTS}


def readable_grid(path, title, data, cols=7, cell=(202, 104)):
    height = (len(data) + cols - 1) // cols
    im = Image.new("RGB", (cols * cell[0] + 24, height * cell[1] + 55), BACKGROUND)
    page = ImageDraw.Draw(im)
    page.text((13, 11), title, fill=LIGHT, font_size=19)
    for i, (label, sample) in enumerate(data):
        x, y = 12 + i % cols * cell[0], 42 + i // cols * cell[1]
        page.text((x, y + cell[1] - 23), label, fill=MUTED, font_size=12)
        im.paste(sample, (x + (cell[0] - sample.width) // 2, y), sample if sample.mode == "RGBA" else None)
    im.save(path)


def rgba(texture):
    return Image.frombytes("RGBA", (16, 16), bytes(c for pixel in texture for c in pixel))


def transform(pos, facing, vector=False):
    x, y, z = pos
    middle = 0 if vector else 8
    x, y, z = x - middle, y - middle, z - middle
    oriented = {
        "north": (x, y, z), "south": (-x, y, -z),
        "east": (-z, y, x), "west": (z, y, -x),
        "up": (x, -z, y), "down": (x, z, -y),
    }[facing]
    return tuple(n + middle for n in oriented)


def surface_point(face, depth, u, v):
    return {"north": (16-u, 16-v, depth), "south": (u, 16-v, depth), "west": (depth, 16-v, u),
            "east": (depth, 16-v, 16-u), "up": (u, depth, v), "down": (u, depth, 16-v)}[face]


def project(p, axes=ISO):
    x, y, z = p
    return tuple(a*x + b*y + c*z for a, b, c in axes)


class Review:
    def __init__(self, images, files):
        self.images = {name: rgba(value) for name, value in images.items()}
        prefix = "assets/gt_shanhai/models/block/chaos_"
        self.models = {name[len(prefix):-5]: json.loads(body) for name, body in files.items()
                       if name.startswith(prefix) and name.endswith(".json")}
        # Base and emissive sprites can be shared by component models.
        self.mask_for = defaultdict(set)
        for model in self.models.values():
            current = {}
            for part in model.get("elements", ()):
                if part.get("forge_data"):
                    for direction, face in part["faces"].items():
                        self.mask_for[current[direction]].add(self.resolve(model, face["texture"]))
                else:
                    current = {direction: self.resolve(model, face["texture"]) for direction, face in part["faces"].items()}

    @staticmethod
    def resolve(model, texture):
        while texture.startswith("#"):
            texture = model["textures"][texture[1:]]
        return texture.rsplit("/", 1)[-1]

    def canonical(self, key, face):
        if key == "matrix":
            kind = {"up": "top", "down": "bottom", "south": "maintenance"}.get(face, "side")
            path = f"matrix/{face}_{kind}_f"
        elif key in DUCTS:
            path = f"{key}/{face}_cap" if face in ("north", "south") else f"{key}/north_arm"
        else:
            path = key
        if path not in self.models:
            return None
        model = self.models[path]
        if not model.get("elements"):
            tex = model["textures"]
            return self.resolve(model, tex.get(face, tex.get("all", tex.get("north"))))
        for element in model["elements"]:
            if not element.get("forge_data") and face in element["faces"]:
                return self.resolve(model, element["faces"][face]["texture"])

    def block_pieces(self, world, pos):
        key, facing = world[pos]
        models = (key,)
        if key in DUCTS:
            models = duct_parts(key, links(world, pos, key))
        elif key == "matrix":
            models = tuple(f"matrix/{face}_{name}" for face, name in panels(world, pos, facing).items())
        if key == "extractor":
            facing = effective_extractor(world, pos, facing)
        return models, facing if key in FACING and key != "matrix" else "north"

    @lru_cache(maxsize=8192)
    def geometry(self, model_id, orientation, axes, lit):
        model = self.models[model_id]
        faces = []
        for element in model["elements"]:
            glow = bool(element.get("forge_data"))
            if glow and not lit:
                continue
            low, high = element["from"], element["to"]
            for face, f in element["faces"].items():
                normal = transform(VECTORS[face], orientation, True)
                if project(normal, axes)[2] <= 0:
                    continue
                world_face = next(k for k, n in VECTORS.items() if n == normal)
                axis = axis_of(face)
                depth = high[axis] if sum(VECTORS[face]) > 0 else low[axis]
                uv = tuple(f["uv"])
                local = [surface_point(face, depth, u, v) for u, v in
                         ((uv[0], uv[1]), (uv[2], uv[1]), (uv[0], uv[3]))]
                points = [project(tuple(c / 16 for c in transform(point, orientation)), axes) for point in local]
                depth_key = sum(p[2] for p in points) / 3
                level = 1 if glow else {"up": 1, "down": .55, "north": .79, "south": .79, "west": .65, "east": .65}[world_face]
                faces.append((depth_key, world_face if f.get("cullface") else None, tuple(points),
                              self.resolve(model, f["texture"]), uv, level))
        return tuple(faces)

    @lru_cache(maxsize=8192)
    def raster(self, texture, uv, level, points, scale, subpixel):
        p0, p1, p2 = (np.asarray(p[:2]) * scale + subpixel for p in points)
        p3 = p1 + p2 - p0
        left, top = np.floor(np.min((p0, p1, p2, p3), axis=0)).astype(int)
        right, bottom = np.ceil(np.max((p0, p1, p2, p3), axis=0)).astype(int)
        if right <= left or bottom <= top:
            return None
        matrix = np.stack((p1 - p0, p2 - p0), axis=1)
        if abs(np.linalg.det(matrix)) < 1e-10:
            return None
        crop = self.images[texture].crop(uv)
        if level != 1:
            channels = [channel.point(lambda i: round(i * level)) for channel in crop.split()[:3]]
            crop = Image.merge("RGBA", (*channels, crop.getchannel("A")))
        mapping = np.diag(crop.size) @ np.linalg.inv(matrix)
        x, y = mapping @ (np.array((left, top)) - p0)
        a, b, c, d = mapping.ravel()
        rendered = crop.transform((int(right-left), int(bottom-top)), Image.Transform.AFFINE,
                                  (a, b, x, c, d, y), resample=NEAREST)
        return rendered, (int(left), int(top))

    def render(self, world, selected=None, extent=(1400, 850), lit=False, axes=ISO, background=BACKGROUND):
        selected = set(world) if selected is None else selected
        points = [project(pos, axes) for pos in selected]
        corners = [project(p, axes) for p in itertools.product((0, 1), repeat=3)]
        min_x = min(p[0] for p in points) + min(p[0] for p in corners) - .25
        max_x = max(p[0] for p in points) + max(p[0] for p in corners) + .25
        min_y = min(p[1] for p in points) + min(p[1] for p in corners) - .25
        max_y = max(p[1] for p in points) + max(p[1] for p in corners) + .25
        w, h = extent
        scale = min(w / (max_x - min_x), h / (max_y - min_y))
        x_offset = w / 2 - (min_x + max_x) * scale / 2
        y_offset = h / 2 - (min_y + max_y) * scale / 2
        image = Image.new("RGBA", extent, background)
        for p in sorted(selected, key=lambda pos: (project(pos, axes)[2], *pos)):
            x, y, _ = project(p, axes)
            x, y = x * scale + x_offset, y * scale + y_offset
            ix, iy = int(x), int(y)
            fraction = (round(x - ix, 1), round(y - iy, 1))
            ids, orientation = self.block_pieces(world, p)
            quads = sorted(itertools.chain.from_iterable(self.geometry(m, orientation, axes, lit) for m in ids),
                           key=lambda q: q[0])
            for _, side, points, texture, uv, level in quads:
                if side:
                    a, b, c = VECTORS[side]
                    neighbor = (p[0] + a, p[1] + b, p[2] + c)
                    if neighbor in selected and world[neighbor][0] not in NON_OCCLUDING:
                        continue
                projected = self.raster(texture, uv, level, points, scale, fraction)
                if projected:
                    frame, (left, top) = projected
                    image.alpha_composite(frame, (ix + left, iy + top))
        return image.convert("RGB") if background != (0, 0, 0, 0) else image


def texture_atlases(root, before, after):
    packed = Image.new("RGBA", (16 * 16, 16 * ((len(after.images) + 15) // 16)))
    lookup = {}
    for index, (name, tex) in enumerate(sorted(after.images.items())):
        x, y = index % 16 * 16, index // 16 * 16
        packed.paste(tex, (x, y))
        lookup[name] = [x, y, 16, 16]
    packed.save(root / "atlas-native-16.png")
    (root / "atlas-index.json").write_text(json.dumps(lookup, indent=2) + "\n", encoding="utf-8")
    readable_grid(root / "atlas-nearest.png", "All base textures and emissive masks / 4× nearest",
                  [(name, img.resize((64, 64), NEAREST)) for name, img in sorted(after.images.items())])

    def slice_for(renderer, key, face):
        name = renderer.canonical(key, face)
        if name is None:
            name = f"{key}_{face}" if f"{key}_{face}" in renderer.images else key
        return renderer.images[name]

    comparison, faces, gray, iso = [], [], [], []
    views = ((.866, 0, .866), (.38, -.91, -.38), (1, 1, -1))
    for key in DEVICES:
        front = slice_for(after, key, "north")
        side = Image.new("RGBA", (130, 64), BACKGROUND)
        side.paste(slice_for(before, key, "north").resize((64, 64), NEAREST))
        side.paste(front.resize((64, 64), NEAREST), (66, 0))
        comparison.append((key, side))
        plain = Image.new("RGBA", (392, 64), BACKGROUND)
        for i, face in enumerate(DIRECTIONS):
            plain.paste(slice_for(after, key, face).resize((64, 64), NEAREST), (i * 66, 0))
        faces.append((key, plain))
        grey = ImageOps.grayscale(plain.convert("RGB")).convert("RGB")
        gray.append((key, grey))
        world = {(0, 0, 0): (key, "north")}
        left = after.render(world, extent=(130, 116), axes=views, background=(0, 0, 0, 0))
        right = after.render(world, extent=(130, 116), axes=ISO, background=(0, 0, 0, 0))
        pair = Image.new("RGBA", (260, 116))
        pair.paste(left, (0, 0))
        pair.paste(right, (130, 0))
        iso.append((key, pair))
    readable_grid(root / "before-after.png", "Before  /  After   ·   canonical device face", comparison, 7, (150, 100))
    readable_grid(root / "device-six-faces.png", "Six UV faces   ·   North / South / East / West / Up / Down",
                  faces, 3, (412, 103))
    readable_grid(root / "device-grayscale.png", "Six UV faces in grayscale   ·   emissive disabled",
                  gray, 3, (412, 103))
    readable_grid(root / "device-isometric.png", "Baked block geometry   ·   front and rear",
                  iso, 4, (266, 149))
    items = []
    for name, assignments in sorted(after.mask_for.items()):
        for mask in sorted(assignments):
            base, light = after.images[name], after.images[mask]
            projected = ImageOps.colorize(light.getchannel("A"), BACKGROUND, "#fff5b2").convert("RGBA")
            overlay = Image.blend(base, projected, .5)
            overlay.paste(Image.new("RGBA", base.size, "#fff5b2"), (0, 0), light.getchannel("A"))
            frame = Image.new("RGBA", (146, 48), BACKGROUND)
            for i, image in enumerate((base, light, overlay)):
                frame.paste(image.resize((48, 48), NEAREST), (i * 49, 0))
            items.append((name, frame))
    readable_grid(root / "emissive-overlays.png", "Base / Alpha mask / Overlay", items, 8, (166, 82))


def motion_atlas(root, review, files):
    sprites = {}
    for name, metadata in files.items():
        if not name.endswith(".png.mcmeta") or "/textures/block/chaos/" not in name:
            continue
        path = name.removesuffix(".mcmeta")
        frames = [rgba(frame) for frame in sprite_frames(files[path], path, metadata)]
        timeline = json.loads(metadata)["animation"]["frames"]
        sprites[PurePosixPath(path).stem] = [frames[step["index"]] for step in timeline for _ in range(step["time"])]

    keys = [key for key, config in DEVICES.items() if config[2] and key not in DUCTS]
    face_rows = [(key, [review.canonical(key, face) for face in DIRECTIONS]) for key in keys]
    rows = face_rows + [(key, [f"{key}_{name}" for name in ("rail_u", "rail_v", "adapter", "terminal", "sealed", "housing")])
                        for key in DUCTS]
    w, h, scale = 610, 54, 3
    canvas = Image.new("RGB", (w, h * len(rows) + 72), BACKGROUND)
    labels = ImageDraw.Draw(canvas)
    labels.text((14, 12), "Chaos Orbital   /   Emissive material cycles", fill=LIGHT, font_size=22)
    for i, text in enumerate(("North", "South", "East", "West", "Top", "Bottom")):
        labels.text((168 + 72*i, 44), text, fill=MUTED, font_size=12)
    for i, text in enumerate(("Rail U", "Rail V", "Adapter", "Terminal", "Cap", "Housing")):
        labels.text((168 + 72*i, 58 + h*len(face_rows)), text, fill=MUTED, font_size=12)
    plate = []
    for y, (key, textures) in enumerate(rows):
        top = 62 + h*y + (10 if y >= len(face_rows) else 0)
        labels.text((14, top + 14), key, fill=LIGHT, font_size=15)
        for x, name in enumerate(textures):
            base = review.images[name]
            mask = next(iter(review.mask_for[name]), None)
            masks = sprites.get(mask) or ([review.images[mask]] if mask else [])
            # Precompose the unique frames to keep review generation inexpensive.
            variants = [Image.alpha_composite(base, overlay) for overlay in masks] if masks else [base]
            plate.append(((166 + 72*x, top), [im.resize((16*scale, 16*scale), NEAREST) for im in variants]))
    frames = []
    for tick in range(0, 126, 2):
        page = canvas.copy()
        for origin, variants in plate:
            page.paste(variants[tick % len(variants)], origin)
        frames.append(page)
    frames[0].save(root / "material-motion-static.png")
    frames[0].save(root / "material-motion.gif", save_all=True, append_images=frames[1:], duration=100, loop=0)


def composite_tests(root, review):
    for size in (3, 8, 16):
        pitch = 24 * size
        image = Image.new("RGB", (2 * pitch + 44, 2 * pitch + 105), BACKGROUND)
        draw = ImageDraw.Draw(image)
        draw.text((16, 11), f"{size} × {size} Matrix", fill=LIGHT, font_size=17)
        for i, (face, label) in enumerate((("north", "SIDE"), ("up", "TOP"), ("south", "MAINTENANCE"), ("down", "BOTTOM"))):
            left, top = 16 + i % 2 * (pitch + 12), 41 + i // 2 * (pitch + 30)
            draw.text((left, top), label, fill=MUTED, font_size=10)
            space = {(x, size - 1 - y, 0) if face in ("north", "south") else (x, 0, y): ("matrix", "north")
                     for x, y in itertools.product(range(size), repeat=2)}
            for pos in space:
                style = panels(space, pos, "north")[face]
                model = review.models[f"matrix/{face}_{style}"]
                tex = model["elements"][0]["faces"][face]["texture"]
                tile = review.images[review.resolve(model, tex)].resize((24, 24), NEAREST)
                x = size - 1 - pos[0] if face == "north" else pos[0]
                y = size - 1 - pos[1] if face in ("north", "south") else (
                    size - 1 - pos[2] if face == "down" else pos[2])
                image.paste(tile, (left + 24 * x, top + 15 + 24 * y))
        image.save(root / f"matrix-{size}x{size}.png")
    cases = {"axial_endcaps": ((-2,0,0),(-1,0,0),(0,0,0),(1,0,0),(2,0,0)),
             "elbow": ((-2,0,0),(-1,0,0),(0,0,0),(0,0,-1),(0,0,-2)),
             "tee": ((-2,0,0),(-1,0,0),(0,0,0),(0,0,-1),(0,0,-2),(1,0,0),(2,0,0)),
             "cross": ((-1,0,0),(0,0,0),(1,0,0),(0,0,-1),(0,0,1)),
             "vertical": ((-1,0,0),(0,0,0),(0,1,0),(0,2,0))}
    for key in DUCTS:
        entries = []
        for name, positions in cases.items():
            world = dict.fromkeys(positions, (key, "north"))
            entries.append((name, review.render(world, extent=(247, 168), lit=True)))
        target = {"data_bus": "controller", "vacuum_duct": "extractor", "matter_duct": "decomposer"}[key]
        for orientation in (("north", "east", "south", "west", "up", "down") if key != "data_bus" else
                            ("north", "east", "south", "west")):
            vx, vy, vz = VECTORS[OPPOSITE[orientation]]
            world = {(0,0,0): (target, orientation), (vx,vy,vz): (key, "north"), (2*vx,2*vy,2*vz): (key, "north")}
            entries.append((f"{target} / {orientation}", review.render(world, extent=(247, 168), lit=True)))
        readable_grid(root / f"connections-{key}.png", key.replace("_", " ").upper(), entries, 4, (247, 199))
    fields = []
    for key in ("armor", "beam", "shell_frame", "shell_joint", "ring_joint", "node_hull", "exchange", "deck"):
        field = Image.new("RGBA", (456, 256))
        left = 0
        for size in (3, 8, 16):
            for x, y in itertools.product(range(size), repeat=2):
                field.paste(review.images[key], (left + x * 16, y * 16))
            left += size * 16 + 12
        fields.append((key, field))
    readable_grid(root / "structural-tiling.png", "Structural surfaces / 3 × 3 · 8 × 8 · 16 × 16",
                  fields, 2, (472, 287))


def world_views(root, review):
    orbital = OrbitalStructure().generate()
    world = {pos: (data[1], "north") for pos, data in orbital.cells.items()}
    selections = {
        "compute-cluster": lambda p, part: part == "compute_1_+1_0",
        "star-ring-armor": lambda p, part: part.endswith("_ring") and p[0] >= 18 and -25 <= p[2] <= 40,
        "load-bearing-truss": lambda p, part: part == "radial_and_polar_trusses" and p[0] >= 24 and abs(p[2]) < 10,
        "dyson-shell": lambda p, part: part in ("dyson_shell_1_0", "dyson_shell_2_0", "dyson_node_0"),
    }
    for name, matches in selections.items():
        visible = {p for p, (_, _, part, _) in orbital.cells.items() if matches(p, part)}
        review.render(world, visible, (1200, 810)).save(root / f"{name}.png")
    review.render(world, extent=(1700, 1050)).save(root / "whole-material-only.png")
    review.render(world, extent=(1700, 1050), lit=True).save(root / "whole-static-emission.png")


def near_duplicates(textures):
    # Compare grayscale gradients at all four rotations. Shared chassis and related variants are advisory.
    names = [name for name in sorted(textures) if not name.endswith("_emissive")]
    gray = np.array([np.asarray(rgba(textures[name]).convert("L"), dtype=np.float64) for name in names])
    gradients = []
    for turn in range(4):
        layer = np.rot90(gray, turn, axes=(1, 2))
        features = np.concatenate((np.diff(layer, axis=1).reshape(len(names), -1),
                                   np.diff(layer, axis=2).reshape(len(names), -1)), axis=1)
        norm = np.linalg.norm(features, axis=1, keepdims=True)
        gradients.append(features / np.maximum(norm, 1))
    scores = np.maximum.reduce([gradients[0] @ variant.T for variant in gradients])

    def category(a, b):
        owners = {texture_owner(a), texture_owner(b)}
        if len(owners) == 1:
            return "same-device variants"
        ports = ("_adapter", "_sealed", "_terminal", "_rail_u", "_rail_v", "_joint")
        if all(name.endswith(ports) or name.startswith("matrix_") for name in (a, b)) and owners & DUCTS.keys():
            return "compatible transport profiles"
        return "different devices"

    return [{"files": [a, b], "score": round(float(scores[i, j]), 4), "review": category(a, b)}
            for i, a in enumerate(names) for j, b in enumerate(names) if i < j and scores[i, j] >= .84]


def save_reports(root, before, after, old_files, new_files, report):
    rows = {}
    for version, textures in (("before", before), ("after", after)):
        dup = group_duplicates(textures) if version == "before" else report["exact_duplicate_groups"]
        near = near_duplicates(textures)
        rows[version] = {
            "size": len(textures), "base": sum(not n.endswith("_emissive") for n in textures),
            "exact_groups": dup, "exact_extra_files": sum(len(group) - 1 for group in dup),
            "near_pairs": near, "near_totals": dict(Counter(item["review"] for item in near)),
        }
    (root / "validation.json").write_text(json.dumps({"validation": report, "duplicates": rows}, indent=2) + "\n",
                                          encoding="utf-8")
    grouped = {k: [] for k in ("added", "modified", "removed", "unchanged")}
    for name in sorted(old_files.keys() | new_files.keys()):
        status = ("added" if name not in old_files else "removed" if name not in new_files else
                  "unchanged" if old_files[name] == new_files[name] else "modified")
        grouped[status].append(name)
    payload = ["# Builder 资源修改清单", ""]
    for status, names in grouped.items():
        payload += [f"## {status} ({len(names)})", "", *(f"- `{name}`" for name in names), ""]
    (root / "changed-files.md").write_text("\n".join(payload), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--before", required=True, type=Path)
    parser.add_argument("--after", required=True, type=Path)
    parser.add_argument("--forge-assets", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--skip-world", action="store_true")
    parser.add_argument("--motion-only", action="store_true")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    report = validate(args.forge_assets)
    old_textures, old_files = read_zip(args.before)
    new_textures, new_files = read_zip(args.after)
    report["before_sha256"] = hashlib.sha256(args.before.read_bytes()).hexdigest()
    report["after_sha256"] = hashlib.sha256(args.after.read_bytes()).hexdigest()
    old, new = Review(old_textures, old_files), Review(new_textures, new_files)
    save_reports(args.output, old_textures, new_textures, old_files, new_files, report)
    if any(name.endswith(".png.mcmeta") for name in new_files):
        motion_atlas(args.output, new, new_files)
    if not args.motion_only:
        texture_atlases(args.output, old, new)
        composite_tests(args.output, new)
    print(json.dumps(report), flush=True)
    if not args.skip_world and not args.motion_only:
        world_views(args.output, new)


if __name__ == "__main__":
    main()

