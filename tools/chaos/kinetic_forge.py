"""Exercise kinetic solids and profile one/two scene receipts in a disposable Forge world."""
import argparse
import hashlib
from pathlib import Path
import shutil
import subprocess


def run(template, instance, jar, java, fixtures, dyson_power=False):
    root = Path(__file__).resolve().parents[2]
    template = template.resolve(strict=True)
    instance = instance.resolve()
    source_args = template.with_suffix(".args").read_text(encoding="utf-8-sig")
    if template.as_posix() not in source_args or "chaosFxV4.medium=true" not in source_args:
        raise ValueError("Expected the medium-quality fixed-camera launcher for this template")
    if instance.exists() or instance.with_suffix(".args").exists() or instance.is_relative_to(template):
        raise ValueError("Choose a new instance path outside the template")
    installed, = (template / "mods").glob("gt_shanhai-*.jar")
    shutil.copytree(template, instance, ignore=shutil.ignore_patterns(
        "session.lock", "logs", "screenshots", "crash-reports", "backups", "zz_chaos_fixture_upgrade.js"))
    scripts = fixtures if fixtures is not None else root / "src/test/kubejs"
    for side in ("client", "server"):
        name = "chaos_dyson_power" if dyson_power else "chaos_effects"
        shutil.copy2(scripts / f"{name}_{side}.js", instance / f"kubejs/{side}_scripts/zz_chaos_effects.js")
    if not dyson_power:
        shutil.copy2(scripts / "chaos_kinetic_client.js", instance / "kubejs/client_scripts/zz_chaos_kinetic.js")
        # Keep the compute-camera key and point the camera at the upper mechanical track.
        camera = instance / 'kubejs/server_scripts/zz_chaos_effects.js'
        old_view = 'view(67,17,36,159.444,21.177)'
        text = camera.read_text(encoding='utf-8')
        if text.count(old_view) != 1:
            raise ValueError("Expected the fixed compute camera in the server harness")
        camera.write_text(text.replace(old_view, 'view(67,35,36,111,40)'), encoding='utf-8')
    launch = instance.with_suffix(".args")
    launch.write_text('"-Dgt_shanhai.chaosFxV5.compare=true"\n' +
                      source_args.replace(template.as_posix(), instance.as_posix())
                      .replace("chaos-" + template.name, "chaos-" + instance.name), encoding="utf-8")
    candidate = instance / "mods" / installed.name
    shutil.copy2(jar, candidate)
    with candidate.open("rb") as stream:
        print("SHA-256", hashlib.file_digest(stream, "sha256").hexdigest(), flush=True)
    with instance.with_suffix(".log").open("wb") as output:
        completed = subprocess.Popen([str(java.resolve(strict=True)), "@" + str(launch)], cwd=instance,
                                     stdout=output, stderr=subprocess.STDOUT,
                                     creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        instance.with_suffix(".pid").write_text(str(completed.pid), encoding="ascii")
        if completed.wait() != 0:
            raise RuntimeError(f"Forge exited with {completed.returncode}. Check {instance.with_suffix('.log')}")
    log = (instance / "logs/latest.log").read_text(encoding="utf-8", errors="replace")
    markers = ("[DYSON] COMPLETE", "[DYSON-CAPTURE] COMPLETE") if dyson_power else (
        "[KINETIC] COMPLETE", "[KINETIC] captured track 52 mechanics=true", "[CHAOS-FX] COMPLETE render comparison")
    for marker in markers:
        if marker not in log:
            raise RuntimeError("Missing capture marker " + marker)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("template", "instance", "jar", "java"):
        parser.add_argument(name, type=Path)
    parser.add_argument("--fixtures",type=Path,help="use the scripts matching the pinned world and controller position")
    parser.add_argument("--dyson-power",action="store_true",help="record Dyson power interruptions and independent latches")
    run(**vars(parser.parse_args()))
