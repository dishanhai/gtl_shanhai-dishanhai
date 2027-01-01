"""Install the 18 physical Heliolift materials. No light-volume blocks or pre-baked link states."""
import argparse
from io import BytesIO
import json
from pathlib import Path
import sys
from zipfile import ZipFile

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "design/heliolift/Heliolift-Builder.zip"
DEST = ROOT / "src/main/resources"
ASSETS = "assets/gt_shanhai/"
DATA = "data/gt_shanhai/"
LIGHT_ONLY = {"heliolift_jet", "heliolift_plasma"}
LEGACY_CONTROLLERS = {"heliolift_controller_" + tier for tier in ("standard", "ab", "o")}
MINIATURE = "heliolift_miniature"
EXTERNAL_BLOCKS = LEGACY_CONTROLLERS | {"heliolift_controller", MINIATURE}
COMPONENTS = {"heliolift_coil", "heliolift_matrix", "heliolift_stabilizer", "heliolift_sync_core"}


def require(valid, message):
    if not valid:
        raise ValueError(message)


def document(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode()


def collect(pack):
    out = {}
    identifiers = []
    for path in sorted(pack.namelist()):
        if not path.startswith(ASSETS + "blockstates/heliolift_") or not path.endswith(".json"):
            continue
        name = Path(path).stem
        if name in LIGHT_ONLY:
            continue
        block = "gt_shanhai:" + name
        identifiers.append(block)
        states = json.loads(pack.read(path))["variants"]
        panels = len(states)
        require(panels in (1, 3, 4), f"Invalid panel count: {block}")
        for panel in range(panels):
            suffix = f"_{panel}" if panel else ""
            stem = name + suffix
            variant = "" if panels == 1 else f"panel={panel}"
            model = ASSETS + f"models/block/{stem}.json"
            texture = "gt_shanhai:block/" + stem
            require(states.get(variant) == {"model": texture}, f"Invalid variant: {stem}")
            out[model] = pack.read(model)
            require(json.loads(out[model]) == {"parent": "minecraft:block/cube_all", "textures": {"all": texture}},
                    f"Wrong cube texture: {stem}")
            for base, size in ((stem, 16), (stem + "_connected", 128)):
                root = ASSETS + "textures/block/"
                data = pack.read(root + base + ".png")
                with Image.open(BytesIO(data), formats=["PNG"]) as image:
                    require(image.size == (size, size), f"Invalid tile size: {base}")
                    image.verify()
                out[root + ("" if size == 16 else "heliolift_ctm/") + base + ".png"] = data
        out[path] = pack.read(path)
        item = ASSETS + f"models/item/{name}.json"
        out[item] = pack.read(item)
        require(json.loads(out[item]) == {"parent": "gt_shanhai:block/" + name}, f"Wrong item: {name}")
        entry = {"type": "minecraft:item", "name": block}
        if panels > 1:
            entry["functions"] = [{"function": "minecraft:copy_state", "block": block, "properties": ["panel"]}]
        out[DATA + f"loot_tables/blocks/{name}.json"] = document({
            "type": "minecraft:block", "pools": [{
                "rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]
            }]})
    require(len(identifiers) == len(set(identifiers)) == 18, "Expected 18 physical blocks")
    require(sum(k.endswith("_connected.png") for k in out) == 38, "Expected 38 connected sheets")
    out[DATA + "tags/blocks/heliolift_structure.json"] = document({"replace": False, "values": identifiers})
    return out


def check_installation(expected):
    # Reuse the same palette decoder and atlas layout as the editable designs.
    sys.path.insert(0, str(SOURCE.parent / "tools"))
    from ctm import connected_sheet
    from materials import FACES, PACK, tile_key
    from relink import FULL, Plan

    used = set()
    for tier in FULL:
        plan = Plan(SOURCE.parent / "Lite" / f"{tier}.litematic")
        used.update(FACES[i - 1] for i in set(plan.face))
    blocks = {"heliolift_" + key for key, _ in used}
    require(not blocks & LIGHT_ONLY, "Beam volumes must not be physical blocks")
    require(len(used) == sum(k.endswith("_connected.png") for k in expected), "Blueprint panel count mismatch")
    tag = json.loads(expected[DATA + "tags/blocks/heliolift_structure.json"])
    require(set(tag["values"]) == {"gt_shanhai:" + name for name in blocks}, "Blueprint/tag ID mismatch")
    pickaxe = json.loads((DEST / "data/minecraft/tags/blocks/mineable/pickaxe.json").read_bytes())
    require("#gt_shanhai:heliolift_structure" in pickaxe["values"], "Missing Heliolift pickaxe tag")

    # Controllers, the miniature and the industrial items are maintained outside the Builder pack.
    extras = {ASSETS + f"{folder}/{name}.json" for name in EXTERNAL_BLOCKS
              for folder in ("models/block", "models/item", "blockstates")}
    extras.add(DATA + f"loot_tables/blocks/{MINIATURE}.json")
    extras.update(ASSETS + f"models/item/{name}.json" for name in COMPONENTS)
    for name in extras:
        require((DEST / name).is_file(), f"Missing Heliolift resource: {name}")
    for folder in {Path(name).parent for name in expected}:
        for path in (DEST / folder).glob("heliolift_*"):
            if path.is_file():
                key = path.relative_to(DEST).as_posix()
                require(key in expected or key in extras, f"Obsolete Heliolift asset: {path}")
    for locale in ("zh_cn", "zh_tw", "en_us"):
        pairs = json.loads((DEST / ASSETS / "lang" / f"{locale}.json").read_bytes(), object_pairs_hook=list)
        labels = [(k, v) for k, v in pairs if k.startswith("block.gt_shanhai.heliolift_")]
        require(sorted(k for k, _ in labels) == sorted("block.gt_shanhai." + name for name in blocks | EXTERNAL_BLOCKS)
                and all(isinstance(v, str) and v.strip() for _, v in labels), f"Invalid block names: {locale}")

    textures = Path(ASSETS) / "textures/block"
    for key, panel in sorted(used):
        stem = "heliolift_" + tile_key(key, panel)
        with (Image.open(DEST / textures / f"{stem}.png") as base,
              Image.open(PACK / textures / f"{stem}_ctm.png") as corners,
              Image.open(DEST / textures / "heliolift_ctm" / f"{stem}_connected.png") as sheet):
            require(sheet.mode == "RGB" and sheet.tobytes() == connected_sheet(base, corners).tobytes(),
                    f"Connected atlas mismatch: {stem}")
    print(f"Heliolift: {len(blocks)} blocks, {len(used)} panels, {len(FULL)} tiers, 3 languages")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="compare only, do not write")
    args = parser.parse_args()
    with ZipFile(SOURCE) as pack:
        expected = collect(pack)
    for name, data in expected.items():
        file = DEST / name
        if args.check:
            actual = file.read_bytes()
            equal = json.loads(actual) == json.loads(data) if name.endswith(".json") else actual == data
            if not equal:
                raise ValueError(f"Unsynced material: {name}")
        else:
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(data)
    if args.check:
        check_installation(expected)
    print("Heliolift:", len(expected), "files,", "verified" if args.check else "generated")


if __name__ == "__main__":
    main()
