"""Run the same live Minecraft camera and exposure route with either comparison JAR."""
import argparse
import hashlib
import re
import shutil
import subprocess
from pathlib import Path
from zipfile import ZipFile


def install(candidate, compiled, comparison_base):
    if comparison_base is None:
        shutil.copy2(compiled, candidate)
        return

    # Keep the comparison world's mechanics, recipes, and CTS byte-for-byte.
    # The V5.2 runtime supplies the kinetic renderer ABI used by both branches.
    package = "com/dishanhai/gt_shanhai/client/renderer/"
    changes = {
        package + "chaos/" + name for name in (
            "OrbitalRenderer", "OrbitalUniverse", "OrbitalPocketTarget", "OrbitalVolumeTarget")
    }
    changes.add(package + "preview/StarLifterRefraction")
    shaders = "assets/gt_shanhai/shaders/"
    resources = {shaders + "core/chaos_" + name for name in (
        "boundary.fsh", "cosmic_volume.fsh", "volume_resolve.fsh", "galaxies.fsh",
        "galaxies.vsh", "galaxies.json", "stars.fsh", "stars.json", "pocket.fsh", "pocket.json")}
    resources.add(shaders + "include/chaos_pocket_ray.glsl")

    with ZipFile(comparison_base) as base, ZipFile(compiled) as release:
        replacement = {
            entry for entry in release.namelist() if entry in resources
            or entry.endswith(".class") and entry[:-6].split("$")[0] in changes
        }
        if not resources | {name + ".class" for name in changes} <= replacement:
            raise ValueError("The compiled release is missing V6 classes or shaders")
        with ZipFile(candidate, "w") as output:
            for info in base.infolist():
                name = info.filename
                output.writestr(info, (release if name in replacement else base).read(name))
            for name in sorted(replacement - set(base.namelist())):
                output.writestr(release.getinfo(name), release.read(name))
    with ZipFile(candidate) as output:
        corrupt = output.testzip()
        if corrupt is not None:
            raise ValueError("Invalid comparison package entry: " + corrupt)


def run(template, instance, jar, java, comparison_base=None, backdrops_only=False):
    root = Path(__file__).resolve().parents[2]
    template = template.resolve(strict=True)
    instance = instance.resolve()
    java = java.resolve(strict=True)
    jar = jar.resolve(strict=True)
    launch = instance.with_suffix(".args")
    args = template.with_suffix(".args").read_text(encoding="utf-8-sig")
    if template.as_posix() not in args or instance.is_relative_to(template) or launch.exists():
        raise ValueError("Provide the pinned V5 launch directory and a new sibling instance")
    installed, = (template / "mods").glob("gt_shanhai-*.jar")
    shutil.copytree(template, instance, ignore=shutil.ignore_patterns(
        "session.lock", "screenshots", "backups", "logs", "crash-reports"))
    candidate = instance / "mods" / installed.name
    install(candidate, jar, comparison_base)
    print(instance, hashlib.sha256(candidate.read_bytes()).hexdigest(), flush=True)

    tests = root / "src/test/kubejs"
    server = (tests / "chaos_effects_server.js").read_text(encoding="utf-8")
    pinned = (template / "kubejs/server_scripts/zz_chaos_effects.js").read_text(encoding="utf-8")
    controller = r"const control = new Pos\([\d, ]+\)"
    anchor = re.search(controller, pinned).group(0)
    server = re.sub(controller, anchor, server, count=1)
    old_route = server.index("        // With the camera stationary")
    server = server[:old_route] + "        const elapsed = age - runsAt\n" + (
        tests / "chaos_v6_route.js").read_text(encoding="utf-8") + "\n    })\n})()\n"
    (instance / "kubejs/server_scripts/zz_chaos_effects.js").write_text(server, encoding="utf-8")
    client = (tests / "chaos_v6_client.js").read_text(encoding="utf-8")
    (instance / "kubejs/client_scripts/zz_chaos_effects.js").write_text(
        re.sub(controller, anchor, client, count=1), encoding="utf-8")
    # Both instances hold cosmic time steady while using their real simulation receipts.
    for config in (instance / "config").glob("sh_better_ui*.toml"):
        original = config.read_text(encoding="utf-8")
        config.write_text(original.replace("reducedMotion = false", "reducedMotion = true"), encoding="utf-8")

    args = args.replace(template.as_posix(), instance.as_posix())
    args = args.replace("chaos-" + template.name, "chaos-" + instance.name)
    if backdrops_only:
        args = '"-Dgt_shanhai.chaosV6.backdropsOnly=true"\n' + args
    launch.write_text(args, encoding="utf-8")
    with instance.with_suffix(".log").open("wb") as log:
        subprocess.run([str(java), "@" + str(launch)], check=True, cwd=instance,
                       stdout=log, stderr=subprocess.STDOUT,
                       creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    logs = (instance / "logs/latest.log").read_text(encoding="utf-8")
    if "[CHAOS-V6] COMPLETE live comparison" not in logs:
        raise RuntimeError("Client exited before the final live camera capture")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("template", "instance", "jar", "java"):
        parser.add_argument(name, type=Path)
    parser.add_argument("--comparison-base", type=Path, help="overlay only V6 rendering onto the pinned V5.2 runtime")
    parser.add_argument("--backdrops-only", action="store_true", help="capture the grass and quartz fixtures at one unobstructed camera")
    run(**vars(parser.parse_args()))
