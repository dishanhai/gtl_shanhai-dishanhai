"""Stage isolated Forge inputs from V4 and compile the V5 renderer against that ABI."""
import argparse
import shutil
import subprocess
from pathlib import Path


V5_MODULES = ("OrbitalCosmicScene", "OrbitalCaptureVolume", "OrbitalUniverse", "OrbitalComputeIndicators",
               "OrbitalInstallationEffects", "OrbitalHdr", "OrbitalRingMesh")


def stage(work, previous, jdk):
    root = Path("src/main/java/com/dishanhai/gt_shanhai/client/renderer/chaos")
    tests = Path("src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos")
    shaders = Path("assets/gt_shanhai/shaders/core")
    sources = [work / "source/java" / root.relative_to("src/main/java") / (name + ".java") for name in V5_MODULES]
    # Dedicated destination. V4 is the immutable dependency, including resources and Kotlin ABI.
    if not work.is_relative_to(Path("build/chaos-effects-v5")) or work == previous:
        raise ValueError("Expected a dedicated V5 build directory")
    for folder in ("classes", "resources", "chaos-structure"):
        shutil.copytree(previous / folder, work / folder, dirs_exist_ok=True)
    write_source_inventory(work, previous)
    for group in ("galaxies", "stars", "capture", "ring", "cosmic_volume", "boundary", "composite"):
        for source in (Path("src/main/resources") / shaders).glob("chaos_" + group + ".*"):
            shutil.copy2(source, work / "resources/main" / shaders / source.name)
    old = Path("build/chaos-effects-v4/qa/v4-java.args").read_text().splitlines()[1].strip('"').split(";")
    cp = [str(work / folder) for folder in ("classes/java/main", "classes/kotlin/main", "resources/main")]
    cp.extend(old[4:])
    for target, files in (("main", sources), ("test", sorted(tests.glob("Orbital*.java")))):
        # Import the original test/runtime dependencies for the JUnit suite.
        if target == "test":
            junit = list((Path.home() / ".gradle/caches/modules-2/files-2.1/org.junit.jupiter").rglob("*.jar"))
            junit += list((Path.home() / ".gradle/caches/modules-2/files-2.1/org.junit.platform").rglob("*.jar"))
            cp.extend(str(j) for j in junit)
        args = work / ("compile-" + target + ".args")
        paths = ";".join(Path(s).as_posix() for s in cp)
        lines = ["-encoding", "UTF-8", "-proc:none", "-cp", '"' + paths + '"', "-d",
                 (work / "classes/java" / target).as_posix(), *(f.as_posix() for f in files)]
        args.write_text(chr(10).join(lines) + chr(10), encoding="utf-8")
        subprocess.run([jdk / "bin/javac", "@" + str(args)], check=True)


def write_source_inventory(work, previous):
    root = Path("src/main/java")
    compiled = previous / "classes/java/main"
    for source in root.rglob("*.java"):
        relative = source.relative_to(root)
        if not (compiled / relative.with_suffix(".class")).is_file() and source.stem not in V5_MODULES:
            continue
        destination = work / "source/java" / relative
        destination.parent.mkdir(parents=True, exist_ok=True)
        in_baseline = "chaos" in relative.parts or source.stem == "OrbitalClientConfig"
        if in_baseline and source.stem not in V5_MODULES:
            blob = "baseline/chaos-orbital-v4:" + source.as_posix()
            frozen = subprocess.run(["git", "show", blob], capture_output=True, check=True)
            destination.write_bytes(frozen.stdout)
        else:
            shutil.copy2(source, destination)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--work", type=Path, default=Path("build/chaos-effects-v5/isolated"))
    p.add_argument("--previous", type=Path, default=Path("build/chaos-effects-v4/forge-build"))
    p.add_argument("--jdk", type=Path, default=Path("C:/Program Files/Java/jdk-21.0.11"))
    stage(**vars(p.parse_args()))
