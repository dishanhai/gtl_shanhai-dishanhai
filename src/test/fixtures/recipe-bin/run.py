"""Exercise Recipe BIN on a prepared, disposable Forge quick-play instance."""

import argparse
import json
import os
import shutil
import subprocess
import time
import zlib
from datetime import datetime
from pathlib import Path

FIXTURE = Path(__file__).resolve().parent
SOURCE = Path("src/main/resources/data/gt_shanhai/recipes/assembler/material_manipulation/assembler_gravel.json")


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(".tmp")
    temporary.write_text(json.dumps(value), encoding="utf-8")
    os.replace(temporary, path)


def wait_for(process, log, expected, offset=0, timeout=420):
    until = time.monotonic() + timeout
    previous = offset
    while time.monotonic() < until:
        with log.open("rb") as output:
            output.seek(previous)
            while line := output.readline():
                if not line.endswith(b"\n"):
                    break
                previous = output.tell()
                text = line.decode("utf-8", errors="replace").strip()
                if expected in text:
                    if expected.startswith("reload round=") and not text.endswith("error=null"):
                        raise RuntimeError(f"Server rejected the requested reload: {text}")
                    print(log.name, text, flush=True)
                    return previous
        if process.poll() is not None:
            raise RuntimeError(f"Game exited ({process.returncode}) before {expected!r}; see {log}")
        time.sleep(1)
    raise TimeoutError(f"Waited for {expected!r}; see {log}")


def exercise(args):
    instance = args.instance.resolve()
    original = json.loads(SOURCE.read_text(encoding="utf-8"))
    pack = instance / "saves" / args.world / "datapacks/recipe-bin-qa"
    recipe = pack / "data/gt_shanhai/recipes/assembler/material_manipulation/assembler_gravel.json"
    tag = pack / "data/forge/tags/items/cobblestone.json"
    config = instance / "kubejs/config/recipe-bin-qa.json"
    archive_dir = instance / ".gtsh/recipe-bin"
    write_json(pack / "pack.mcmeta", {"pack": {"pack_format": 15, "description": "Recipe BIN QA"}})
    original["outputs"]["item"][0]["content"]["ingredient"]["item"] = "minecraft:clay"
    write_json(recipe, original)
    tag.unlink(missing_ok=True)
    for side in ("server", "client"):
        shutil.copy2(FIXTURE / f"{side}.js", instance / f"kubejs/{side}_scripts/zz_recipe_bin_qa.js")

    options = args.launch.read_text(encoding="utf-8-sig").splitlines()
    options = [line for line in options if not any(key in line for key in ("-Dgtsh.recipeBin", "StartFlightRecording"))]
    x, y, z = args.position
    common = dict(x=x, y=y, z=z, input="minecraft:cobblestone", output="minecraft:brick", jei="minecraft:brick",
                  machine=True, circuit=False, remove=False)
    for repetition in range(1, args.repetitions + 1):
        for kind in args.cases:
            name = f"gtrb-{args.label}-{repetition}-{kind}"
            if kind == "cold":
                for saved in archive_dir.glob("recipes-?.bin"):
                    saved.unlink()
            log = instance / f"{name}.out"
            argfile = instance / f"{name}.args"
            jit = [f"-Dgtsh.recipeBin={str(kind != 'json').lower()}", "-Dgtsh.recipeBin.profile=true",
                   f"-Dgtsh.recipeBin.native={str(args.native).lower()}",
                   f"-XX:StartFlightRecording=filename={name}.jfr,settings=profile,dumponexit=true"]
            argfile.write_text("\n".join([*jit, *options]) + "\n", encoding="utf-8")
            startup = {**common, "round": "startup", "machine": not args.pack_visibility}
            write_json(config, startup)
            write_json(config.with_name("recipe-bin-qa-receipt.json"), {})
            with log.open("wb") as out, (instance / f"{name}.err").open("wb") as err:
                started = time.monotonic()
                process = subprocess.Popen([str(args.java.resolve()), "@" + str(argfile)], cwd=instance, stdout=out, stderr=err)
                try:
                    if args.pack_visibility:
                        offset = wait_for(process, log, "[GTRB-QA] player-ready")
                    else:
                        offset = wait_for(process, log, "[GTRB-QA] machine-pass")
                        print(name, f"launch_to_machine_s={time.monotonic() - started:.3f}", flush=True)
                    if args.require_jei and not args.pack_visibility:
                        wait_for(process, log, "jei-pass round=startup", timeout=60)
                    if kind == "json" and args.behavior:
                        write_json(config, {**common, "round": "baseline-circuit", "circuit": True,
                                            "input": "kubejs:uhv_universal_circuit", "output": "kubejs:uv_universal_circuit"})
                        wait_for(process, log, "output=kubejs:uv_universal_circuit count=16", offset, timeout=90)
                    def reload(round_name, command="reload", **settings):
                        write_json(config, {**common, **settings, "machine": False, "jei": "", "round": round_name, "command": command})
                        return wait_for(process, log, f"reload round={round_name}", timeout=300)

                    def disable_pack():
                        stage = reload("disabled", "disable")
                        write_json(config, {**common, "round": "builtin", "output": "minecraft:gravel", "jei": "minecraft:gravel"})
                        return wait_for(process, log, "output=minecraft:gravel count=1 energyUsed=640", stage, timeout=90)

                    if args.pack_visibility:
                        disable_pack()
                        wait_for(process, log, "jei-pass round=builtin", timeout=120)
                        if args.behavior:
                            stage = reload("live-patch", "patch")
                            wait_for(process, log, "live-patch duration=80", stage, timeout=60)
                            stage = reload("live-rollback", "rollback")
                            wait_for(process, log, "live-rollback duration=20", stage, timeout=60)
                            stage = reload("script-remove", remove=True)
                            write_json(config, {**common, "round": "script-removed", "remove": True})
                            wait_for(process, log, "removed id absent from RecipeManager", stage, timeout=90)
                            stage = reload("script-restore")
                            write_json(config, {**common, "round": "script-restored", "output": "minecraft:gravel"})
                            wait_for(process, log, "output=minecraft:gravel count=1 energyUsed=640", stage, timeout=90)
                        stage = reload("reenabled", "enable")
                        write_json(config, {**common, "round": "external"})
                        wait_for(process, log, "output=minecraft:brick count=1 energyUsed=640", stage, timeout=90)
                        wait_for(process, log, "jei-pass round=external", stage, timeout=120)
                        continue
                    if kind == "cold" or args.reloads == 0:
                        continue
                    for i in range(args.reloads):
                        reload(f"unchanged-{i}")
                    original["duration"] += 1
                    write_json(recipe, original)
                    reload("changed")
                    original["duration"] -= 1
                    write_json(recipe, original)
                    if kind != "warm" or not args.behavior:
                        continue
                    if args.require_jei:
                        wait_for(process, log, "jei-pass round=startup", timeout=60)
                    caches = list(archive_dir.glob("recipes-?.bin"))
                    for cache in caches:
                        cache.write_bytes(cache.read_bytes()[:20])
                    offset = reload("truncate")
                    wait_for(process, log, "GTRB: archive size", timeout=5)
                    for cache in caches:
                        content = cache.read_bytes()
                        version = b"forge-1.20.1/gtceu-1.4.4/1"
                        if version not in content:
                            raise RuntimeError(f"Unexpected adapter metadata in {cache}")
                        body = content[:-4].replace(version, version[:-1] + b"2", 1)
                        cache.write_bytes(body + zlib.crc32(body).to_bytes(4, "big"))
                    offset = reload("version")
                    wait_for(process, log, "GTRB: adapter/dependency version", timeout=5)
                    disable_pack()
                    write_json(tag, {"replace": True, "values": ["minecraft:andesite"]})
                    offset = reload("new-tag", "enable")
                    write_json(config, {**common, "round": "removed-member", "output": "minecraft:air"})
                    offset = wait_for(process, log, "output=minecraft:air count=0 energyUsed=0", offset, timeout=90)
                    write_json(config, {**common, "round": "new-member", "input": "minecraft:andesite"})
                    wait_for(process, log, "output=minecraft:brick count=1 energyUsed=640", offset, timeout=90)
                    offset = reload("remove", remove=True)
                    write_json(config, {**common, "round": "removed", "remove": True})
                    wait_for(process, log, "removed id absent from RecipeManager", offset, timeout=90)
                    tag.unlink(missing_ok=True)
                    offset = reload("restore")
                    write_json(config, {**common, "round": "circuit", "circuit": True,
                                        "input": "kubejs:uhv_universal_circuit", "output": "kubejs:uv_universal_circuit"})
                    wait_for(process, log, "output=kubejs:uv_universal_circuit count=16", offset, timeout=90)
                finally:
                    write_json(config, {**common, "machine": False, "round": "stop", "stop": True})
                    try:
                        process.wait(timeout=30)
                    except subprocess.TimeoutExpired:
                        process.terminate()
                        process.wait(timeout=15)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--instance", type=Path, required=True, help="disposable Forge instance with mods and a quick-play world")
    parser.add_argument("--world", required=True)
    parser.add_argument("--launch", type=Path, required=True, help="Java argfile already configured for this instance")
    parser.add_argument("--java", type=Path, required=True)
    parser.add_argument("--position", type=int, nargs=3, required=True, help="empty loaded block position near the quick-play player")
    parser.add_argument("--label", default=datetime.now().strftime("%Y%m%d-%H%M%S"), help="prefix for this matrix's logs")
    parser.add_argument("--repetitions", type=int, default=3)
    parser.add_argument("--cases", choices=("json", "cold", "warm"), nargs="+", default=("json", "cold", "warm"))
    parser.add_argument("--reloads", type=int, default=3)
    parser.add_argument("--behavior", action="store_true")
    parser.add_argument("--require-jei", action="store_true")
    parser.add_argument("--pack-visibility", action="store_true", help="wait for machine and JEI after disabling the override")
    parser.add_argument("--native", action="store_true")
    exercise(parser.parse_args())
