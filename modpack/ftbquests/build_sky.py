"""Build the R4 client companion from a verified local R3 release, without modifying it."""
import argparse
import hashlib
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

BASE = "caf8b763332ae57815e5de01d1bfa8a2001a40aa5aa4f288b5367e863002bde1"
FRAGMENT = "assets/shanhai_quest_sky/shaders/sky.fsh"
VERSION = "1.1.0"


def build(source: Path, output: Path) -> Path:
    if hashlib.sha256(source.read_bytes()).hexdigest() != BASE:
        raise ValueError("Expected the original shanhai_quest_sky 1.0.0 Forge 1.20.1 companion")
    shader = Path(__file__).with_name("sky.fsh").read_bytes()
    with ZipFile(source) as jar:
        files = {name: jar.read(name) for name in jar.namelist()}
    files[FRAGMENT] = shader
    for path in ("META-INF/mods.toml", "META-INF/MANIFEST.MF"):
        if files[path].count(b"1.0.0") != 1:
            raise ValueError(f"Unexpected version marker in {path}")
        files[path] = files[path].replace(b"1.0.0", VERSION.encode("ascii"))
    output.mkdir(parents=True, exist_ok=True)
    result = output / f"shanhai_quest_sky-{VERSION}-forge-mc1.20.1.jar"
    with ZipFile(result, "x", compression=ZIP_DEFLATED) as jar:
        for name, data in files.items():
            jar.writestr(name, data)
    with ZipFile(result) as jar:
        if files != {name: jar.read(name) for name in jar.namelist()}:
            raise ValueError(f"Unexpected companion contents in {result}")
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    print(build(args.source, args.output))
