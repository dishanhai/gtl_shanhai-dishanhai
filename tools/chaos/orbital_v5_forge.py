"""Replay the fixed-camera comparison in a new copy of the verified V4 Forge instance."""
import argparse
import hashlib
import os
import shutil
import subprocess
from pathlib import Path


def run(template, instance, jar, java, quality):
    template = template.resolve(strict=True)
    instance = instance.resolve()
    args = template.with_suffix(".args").read_text(encoding="utf-8-sig")
    if template.as_posix() not in args or "chaosFxV4.medium=true" not in args:
        raise ValueError("Expected the V4 medium-quality comparison launcher and its instance")
    if instance == template or instance.is_relative_to(template) or instance.with_suffix(".args").exists():
        raise ValueError("Choose a new comparison instance outside the source world")
    installed, = (template / "mods").glob("gt_shanhai-*.jar")
    shutil.copytree(template, instance, ignore=shutil.ignore_patterns(
        "session.lock", "screenshots", "backups", "logs", "crash-reports", "zz_chaos_fixture_upgrade.js"))
    for side in ("client", "server"):
        shutil.copy2(f"src/test/kubejs/chaos_effects_{side}.js", instance / f"kubejs/{side}_scripts/zz_chaos_effects.js")
    candidate = instance / "mods" / installed.name
    shutil.copy2(jar, candidate)
    with candidate.open("rb") as stream:
        print("Loaded candidate SHA-256", hashlib.file_digest(stream, "sha256").hexdigest(), flush=True)
    args = args.replace(template.as_posix(), instance.as_posix()).replace("chaos-" + template.name, "chaos-" + instance.name)
    if quality == "highest":
        args = args.replace("chaosFxV4.medium=true", "chaosFxV4.highest=true")
    launch = instance.with_suffix(".args")
    launch.write_text('"-Dgt_shanhai.chaosFxV5.compare=true"\n' + args, encoding="utf-8")
    with instance.with_suffix(".log").open("wb") as log:
        subprocess.run([java, "@" + str(launch)], check=True, cwd=instance, stdout=log,
                       stderr=subprocess.STDOUT, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    with (instance / "logs/latest.log").open(encoding="utf-8") as log:
        if not any("[CHAOS-FX] COMPLETE render comparison" in line for line in log):
            raise RuntimeError("Client exited before the last camera capture")
    screenshots = instance / "screenshots"
    for name in ("running-day-ldr", "running-day-bloom-off", "running-day-bloom-on",
                 "inside-bloom-off", "inside-bloom-on", "far-midnight"):
        if not (screenshots / f"chaos-fbo-{name}.png").is_file():
            raise RuntimeError(f"Missing world framebuffer capture: {name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("template", type=Path)
    parser.add_argument("instance", type=Path)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--java", default=str(Path(os.environ.get("JAVA_HOME", "")) / "bin/java.exe"))
    parser.add_argument("--quality", choices=["medium", "highest"], default="medium")
    run(**vars(parser.parse_args()))
