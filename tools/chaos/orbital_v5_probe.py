"""Run the fixed-camera GPU probe with the locally resolved Forge 1.20.1 classpath."""
import argparse
import hashlib
import json
import os
import subprocess
import zipfile
from pathlib import Path

work = Path("build/chaos-effects-v5/qa")
main = Path("src/main/java/com/dishanhai/gt_shanhai")
chaos = main / "client/renderer/chaos"
assets = Path("src/main/resources/assets/gt_shanhai/shaders")
probe = Path("src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java")
baseline = work / "baseline"
entry = "com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalUniverseOffscreen"


def replace(path, a, b):
    s = path.read_text(encoding="utf-8")
    if s.count(a) != 1:
        raise ValueError(f"{path}: expected one {a!r}")
    path.write_text(s.replace(a, b), encoding="utf-8")


def extract_baseline():
    archive = work / "baseline.zip"
    subprocess.run(["git", "archive", "-o", str(archive), "baseline/chaos-orbital-v4",
                    chaos.as_posix(), assets.as_posix()], check=True)
    with zipfile.ZipFile(archive) as snapshot:
        snapshot.extractall(baseline)
    u = baseline / chaos / "OrbitalUniverse.java"
    replace(u, "    boolean uploaded()", "    private int focusedGalaxy = -1;\n"
            "    void focusGalaxy(int index) { focusedGalaxy = index; }\n    boolean uploaded()")
    for name in ("starShader", "galaxyShader"):
        match = f'{name}.setSampler("GalaxyFrames", orbitTexture);'
        replace(u, match, match + f'\n            {name}.safeGetUniform("GalaxyFocus").set(focusedGalaxy);')
    replace(u, "4, galaxyCount);", "4, focusedGalaxy < 0 ? galaxyCount : 1);")
    for name in ("galaxies", "stars"):
        shader = baseline / assets / "core" / f"chaos_{name}.vsh"
        replace(shader, "uniform mat4 ModelViewMat;", "uniform int GalaxyFocus;\nuniform mat4 ModelViewMat;")
        replace(shader.with_suffix(".json"), '"uniforms": [',
                '"uniforms": [\n    {"name":"GalaxyFocus","type":"int","count":1,"values":[-1]},')
        if name == "galaxies":
            replace(shader, "instanceId = gl_InstanceID;", "instanceId = GalaxyFocus < 0 ? gl_InstanceID : GalaxyFocus;")
        else:
            replace(shader, "float tier = fract", "if (GalaxyFocus >= 0 && galaxy != GalaxyFocus) {\n"
                    "        gl_Position = vec4(2,2,0,1); gl_PointSize = 1.0; return;\n    }\n    float tier = fract")


def run(args):
    work.mkdir(parents=True, exist_ok=True)
    if args.version == "v4" and args.compile and not args.driver_only:
        extract_baseline()
    root = baseline if args.version == "v4" else Path(".")
    classes = work / (args.version + "-classes")
    classes.mkdir(exist_ok=True)
    original = Path("build/chaos-effects-v4/qa/v4-java.args").read_text().splitlines()[1].strip('"').split(";")
    previous = Path("build/chaos-effects-v4/forge-build")
    cp = ";".join([classes.as_posix(), *((previous / path).as_posix() for path in
                    ("classes/java/main", "classes/kotlin/main", "resources/main")), *original[4:]])
    jdk = Path(args.jdk) / "bin"
    argfile = work / f"{args.version}-probe.args"
    if args.compile:
        render_sources = ("OrbitalUniverse.java", "OrbitalCosmicScene.java", "OrbitalHdr.java",
                          "OrbitalVolumeTarget.java", "OrbitalInstallationEffects.java", "OrbitalRingMesh.java",
                          "OrbitalCaptureVolume.java", "OrbitalEffectState.java", "OrbitalRenderer.java")
        sources = [probe, *(root / chaos / name for name in render_sources)]
        # The comparison fixes the V4 host, including its site/view ABI, for both versions.
        if args.version == "v5" and args.stage != "single" and not args.driver_only:
            host = baseline / chaos / "OrbitalRenderer.java"
            if not host.exists():
                extract_baseline()
            sources[sources.index(chaos / "OrbitalRenderer.java")] = host
        if args.stage == "single":
            sources = [probe, *(root / chaos / name for name in
                       ("OrbitalUniverse.java", "OrbitalCosmicScene.java", "OrbitalHdr.java", "OrbitalVolumeTarget.java"))]
        if args.version == "v5":
            sources.append(main / "client/renderer/preview/StarLifterRefraction.java")
            if args.stage != "single":
                sources.append(chaos / "OrbitalComputeIndicators.java")
        if args.driver_only:
            if not (classes / "com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverse.class").is_file():
                raise RuntimeError("Compile the production scene first")
            sources = [probe]
        if args.stage == "perf":
            # The final logger reference would bootstrap the Forge mod registry in this standalone JVM.
            # Retain the production query/CSV implementation and use its logging library directly.
            rel = main / "client/renderer/preview/StarLifterProfile.java"
            frozen = rel.read_text(encoding="utf-8")
            bridge = work / (args.version+"-profile") / rel.name
            bridge.parent.mkdir(exist_ok=True)
            bridge.write_text(frozen.replace("GTDishanhaiMod.LOGGER","com.mojang.logging.LogUtils.getLogger()"),
                              encoding="utf-8")
            sources.append(bridge)
        if args.facility_source is not None:
            sources = [args.facility_source / name for name in
                       ("OrbitalInstallationEffects.java", "OrbitalRingMesh.java")]
        argfile.write_text(f'-encoding\nUTF-8\n-cp\n"{cp}"\n-d\n"{classes.as_posix()}"\n' +
                           "\n".join(p.as_posix() for p in sources), encoding="utf-8")
        subprocess.run([jdk / "javac", "@" + str(argfile)], check=True)
    argfile.write_text(f'-cp\n"{cp}"\n{entry}\n', encoding="utf-8")
    if args.compile_only:
        return
    for mode in args.modes:
        out = work / args.stage / f"{args.version}-{mode}"
        out.mkdir(parents=True, exist_ok=True)
        inputs = [*sorted((root / assets / "core").glob("chaos_*")),
                  *sorted((root / assets / "include").glob("chaos_*")),
                  *sorted(classes.rglob("*.class")), probe]
        (out / "inputs.json").write_text(json.dumps({p.as_posix(): hashlib.sha256(p.read_bytes()).hexdigest()
                                        for p in inputs}, indent=2), encoding="utf-8")
        opts = []
        if args.stage == "perf":
            opts = ["-Dgt_shanhai.starLifter.profile=" + (out / "shdt.csv").as_posix(),
                    "-Dgt_shanhai.starLifter.profileStride=1"]
        with (out / "driver.log").open("w", encoding="utf-8") as log:
            subprocess.run([jdk / "java", *opts, "@" + str(argfile), out.as_posix(), mode,
                            (root / "src/main/resources").as_posix(), args.stage], check=True,
                           stdout=log, stderr=subprocess.STDOUT)
        print(out, flush=True)


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("version", choices=["v4", "v5"])
    p.add_argument("stage", choices=["single", "device", "field", "glow", "perf"])
    p.add_argument("modes", nargs="+", choices=["ldr", "hdr", "bloom"])
    p.add_argument("--compile", action="store_true")
    p.add_argument("--compile-only", action="store_true", help="prepare class files without creating a GPU context")
    p.add_argument("--driver-only", action="store_true", help="recompile the probe against previously frozen scene classes")
    p.add_argument("--facility-source", type=Path, help="compile only the two facility classes from the frozen package")
    p.add_argument("--jdk", default=os.environ.get("ORBITAL_PROBE_JDK", "C:/Program Files/Java/jdk-21.0.11"))
    opts = p.parse_args()
    opts.compile |= opts.compile_only
    run(opts)
