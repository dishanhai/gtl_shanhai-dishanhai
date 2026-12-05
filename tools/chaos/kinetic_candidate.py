"""Build a V5.2 QA JAR from the known kinetic runtime and the rebuilt render and drive classes."""
import argparse
import hashlib
import io
import json
from copy import copy
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

PACKAGE = "com/dishanhai/gt_shanhai/"
ASSETS = "assets/gt_shanhai/"
CLASSES = {
    PACKAGE + prefix + name
    for prefix, names in {
        "client/renderer/chaos/": ("OrbitalKineticRenderer", "OrbitalInstallationEffects", "OrbitalRenderer"),
        "common/machine/chaos/": ("OrbitalKinematics", "OrbitalDrives"),
        "config/": ("OrbitalClientConfig",),
    }.items()
    for name in names
}
RESOURCES = {ASSETS + "kinetic/" + name for name in ("layout.json", "meshes.json")}
RESOURCES.update(ASSETS + "shaders/core/" + name for name in (
    "chaos_kinetic.json", "chaos_kinetic.vsh", "chaos_kinetic.fsh",
    "chaos_capture.fsh", "chaos_galaxies.fsh", "chaos_boundary.fsh",
))


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream,"sha256").hexdigest()


def selected(name, classes, resources):
    return name in resources or (name.endswith(".class") and name[:-6].split("$")[0] in classes)


def assemble(baseline, compiled, output, dyson_power=False):
    classes, resources = CLASSES.copy(), RESOURCES.copy()
    if dyson_power:
        classes.add(PACKAGE + "client/renderer/chaos/OrbitalMotionPlayback")
        classes.update(PACKAGE + "common/machine/chaos/" + name for name in (
            "ChaosConstruction", "OrbitalComputation", "OrbitalControllerBlockEntity", "OrbitalDysonNetwork"))
        resources.add(ASSETS + "chaos/dyson-links.json")
    output.parent.mkdir(parents=True,exist_ok=True)
    if output.exists():
        raise FileExistsError(output)
    with ZipFile(baseline) as old, ZipFile(compiled) as new:
        patches = {name:new.read(name) for name in new.namelist() if selected(name, classes, resources)}
        assert resources <= patches.keys()
        assert all(name+".class" in patches for name in classes)
        assert all(name in patches for name in old.namelist() if selected(name, classes, resources))
        with ZipFile(output,"x") as jar:
            for entry in old.infolist():
                name=entry.filename
                jar.writestr(copy(entry),patches[name] if name in patches else old.read(name))
            for name in sorted(patches.keys()-set(old.namelist())):
                jar.writestr(copy(new.getinfo(name)),patches[name])
        with ZipFile(output) as jar:
            base=set(old.namelist())
            assert set(jar.namelist()) == patches.keys() | base
            assert jar.testzip() is None
            changed=[name for name in sorted(base) if jar.read(name)!=old.read(name)]
            assert all(name in patches for name in changed)
            textures=[name for name in base if name.endswith(".png") and name.startswith((
                ASSETS+"textures/block/chaos/",ASSETS+"textures/block/chaos_idle/"))]
            for name in textures:
                with Image.open(io.BytesIO(jar.read(name))) as image:
                    assert image.width==16 and image.height%16==0,name
            return dict(baselineSha256=digest(baseline),compiledSha256=digest(compiled),
                        candidateSha256=digest(output), changed=changed, added=sorted(patches.keys()-base),
                        identical=len(base)-len(changed),sprites16x16OrFrameStack=len(textures),
                        orbitalCtsSha256=hashlib.sha256(jar.read(ASSETS+"chaos/orbital.cts")).hexdigest())


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    for name in ("baseline","compiled","output"):
        parser.add_argument(name,type=Path)
    parser.add_argument("--dyson-power",action="store_true")
    print(json.dumps(assemble(**vars(parser.parse_args())),indent=2))
