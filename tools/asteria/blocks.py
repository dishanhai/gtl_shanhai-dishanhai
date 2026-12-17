"""Generate the physical ring block resources from R5 and the UEV assembly bill."""
import argparse
import io
import json

from PIL import Image

from bake import DESIGN, ROOT


RESOURCES = ROOT / "src/main/resources"
ASSETS = RESOURCES / "assets/gt_shanhai"
DATA = RESOURCES / "data/gt_shanhai"

# Output per batch, GTCEu inputs and binder. Circuit selector follows row order.
# The static shell uses bulk panels. Complex emitters and sensors are smaller batches.
ASSEMBLY = {
    "alloy": (64, {"niobium_titanium_plate": 32, "naquadah_alloy_ingot": 16, "uhv_electric_pump": 1}, "indalloy_140"),
    "atrium": (32, {"fusion_glass": 16, "normal_optical_pipe": 4, "uhv_sensor": 1}, "polybenzimidazole"),
    "baffle": (64, {"tungsten_carbide_plate": 32, "carbon_fiber_plate": 16}, "polybenzimidazole"),
    "carbon": (64, {"carbon_fiber_plate": 32, "naquadah_alloy_frame": 8, "graphene_plate": 8}, "polybenzimidazole"),
    "cell": (32, {"uhv_machine_hull": 1, "graphene_plate": 16, "circuits/uhv": 2}, "indalloy_140"),
    "chevron": (32, {"uhv_conveyor_module": 1, "neutronium_ring": 8, "double_tritanium_plate": 8}, "indalloy_140"),
    "coil": (16, {"niobium_titanium_plate": 16, "neutronium_ring": 8, "uev_field_generator": 1}, "indalloy_140"),
    "conduit": (32, {"uhv_emitter": 1, "normal_optical_pipe": 8, "double_tritanium_plate": 8}, "indalloy_140"),
    "fin": (16, {"fusion_glass": 8, "graphene_plate": 16, "uhv_sensor": 1}, "indalloy_140"),
    "foil": (16, {"neutronium_ring": 8, "niobium_titanium_plate": 16, "uhv_electric_motor": 1}, "indalloy_140"),
    "gravity": (16, {"uev_field_generator": 1, "neutronium_frame": 4, "circuits/uhv": 2}, "indalloy_140"),
    "helm": (1, {"uev_machine_hull": 1, "uev_sensor": 1, "normal_optical_pipe": 4, "circuits/uhv": 8}, "indalloy_140"),
    "iris": (32, {"uhv_field_generator": 1, "neutronium_ring": 4, "niobium_titanium_plate": 16}, "indalloy_140"),
    "optic": (16, {"uev_emitter": 1, "fusion_glass": 8, "normal_optical_pipe": 4}, "indalloy_140"),
    "plating": (64, {"niobium_titanium_plate": 32, "tritanium_bolt": 16}, "polybenzimidazole"),
    "port": (8, {"uev_conveyor_module": 1, "uhv_sensor": 1, "neutronium_ring": 8}, "indalloy_140"),
    "quartz": (32, {"fusion_glass": 16, "neutronium_ring": 4, "tritanium_bolt": 8}, "polybenzimidazole"),
    "rivet": (64, {"tritanium_bolt": 32, "neutronium_ring": 8, "carbon_fiber_plate": 8}, "polybenzimidazole"),
    "shell": (16, {"double_neutronium_plate": 8, "double_tritanium_plate": 8, "graphene_plate": 8}, "polybenzimidazole"),
    "skin": (64, {"double_tritanium_plate": 8, "carbon_fiber_plate": 32, "tritanium_bolt": 16}, "polybenzimidazole"),
    "slate": (64, {"double_tritanium_plate": 16, "naquadah_alloy_ingot": 16, "graphene_plate": 8}, "polybenzimidazole"),
    "spar": (64, {"naquadah_alloy_frame": 16, "tritanium_bolt": 32, "carbon_fiber_plate": 16}, "indalloy_140"),
    "strip": (32, {"normal_optical_pipe": 8, "fusion_glass": 8, "uhv_emitter": 1}, "indalloy_140"),
    "vent": (64, {"tungsten_carbide_plate": 16, "graphene_plate": 16, "uhv_electric_pump": 1}, "polybenzimidazole"),
}


def sized(name, count):
    kind = "tag" if name.startswith("gtceu:circuits/") else "item"
    return {"content": {"type": "gtceu:sized", "count": count, "ingredient": {kind: name}}}


def recipe(index, key):
    count, parts, fluid = ASSEMBLY[key]
    inputs = [sized("gtceu:" + name, amount) for name, amount in parts.items()]
    inputs.append({"content": {"type": "gtceu:circuit", "configuration": index}, "chance": 0,
                   "maxChance": 10000, "tierChanceBoost": 0})
    return {
        "type": "gtceu:assembler",
        "data": {"euTier": 10},
        "duration": 100 if count == 64 else 200,
        "tickInputs": {"eu": [{"content": 8388608}]},
        "inputs": {"item": inputs, "fluid": [{"content": {
            "amount": 576, "value": [{"fluid": "gtceu:" + fluid}]
        }}]},
        "outputs": {"item": [sized("gt_shanhai:asteria_" + key, count)]},
        "conditions": [{"type": "gt_shanhai:recipe_enabled",
                        "recipeId": "gt_shanhai:assembler/asteria/asteria_" + key, "defaultEnabled": True}],
    }


def resources():
    motion = json.loads((DESIGN / "motion.json").read_bytes())
    tick = motion["referenceFrame"] * motion["ticksPerSecond"] // motion["fps"]
    textures = DESIGN / "Asteria-Motion/assets/asteria_draft/textures/block"
    ids = []
    for i, key in enumerate(ASSEMBLY, 1):
        name = "asteria_" + key
        block = "gt_shanhai:" + name
        model = "gt_shanhai:block/" + name
        ids.append(block)
        speed = motion["ticksPerSpriteFrame"].get(key)
        y = (tick // speed % 16) * 16 if speed else 0
        with Image.open(textures / (key + ".png")) as source:
            if source.size != (16, 256 if speed else 16):
                raise ValueError(f"Invalid R5 texture dimensions for {key}")
            tile = io.BytesIO()
            source.crop((0, y, 16, y+16)).save(tile, "PNG")
        yield ASSETS / f"textures/block/{name}.png", tile.getvalue()
        yield ASSETS / f"blockstates/{name}.json", {"variants": {"": {"model": model}}}
        cube = {"parent": "minecraft:block/cube_all", "textures": {"all": model}}
        if key == "quartz":
            cube["render_type"] = "minecraft:translucent"
        yield ASSETS / f"models/block/{name}.json", cube
        yield ASSETS / f"models/item/{name}.json", {"parent": model}
        yield DATA / f"loot_tables/blocks/{name}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": block}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        }
        yield DATA / f"recipes/assembler/asteria/{name}.json", recipe(i, key)
    yield DATA / "tags/blocks/asteria_structure.json", {"replace": False, "values": ids}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for path, value in resources():
        if isinstance(value, dict):
            value = (json.dumps(value, indent=2) + "\n").encode()
        current = path.read_bytes() if path.exists() else b""
        if path.suffix == ".json":
            current = current.replace(b"\r\n", b"\n")
        if current != value:
            if args.check:
                raise ValueError(f"Stale block resource {path}")
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(value)
    print(len(ASSEMBLY), "physical material sets", "verified" if args.check else "written")


if __name__ == "__main__":
    main()
