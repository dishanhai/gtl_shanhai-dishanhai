"""Compare the packaged V5 candidate with the exact V4 runtime, including every non-render entry."""
import argparse
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

from orbital_v5_stage import V5_MODULES


def check(v4, v5):
    renderer = "com/dishanhai/gt_shanhai/client/renderer/chaos/"
    shaders = "assets/gt_shanhai/shaders/core/"
    changed, added, textures = [], [], 0
    with ZipFile(v4) as old, ZipFile(v5) as new:
        old_names, new_names = set(old.namelist()), set(new.namelist())
        if old_names - new_names or len(new_names) != len(new.namelist()):
            raise ValueError("Candidate dropped baseline entries or has duplicate names")
        for name in sorted(new_names):
            raw = new.read(name)
            if name.endswith(".png") and name.startswith(("assets/gt_shanhai/textures/block/chaos/", "assets/gt_shanhai/textures/block/chaos_idle/")):
                w, h = Image.open(io.BytesIO(raw)).size
                if w != 16 or h % 16:
                    raise ValueError(name)
                textures += 1
            if name in old_names and old.read(name) == raw:
                continue
            if name.startswith(shaders) and name[len(shaders):].startswith("chaos_"):
                if raw != (Path("src/main/resources") / name).read_bytes():
                    raise ValueError(f"Runtime shader differs from source: {name}")
            elif name.startswith(renderer) and name.endswith(".class"):
                module = name[len(renderer):-6].split("$")[0]
                if module not in V5_MODULES:
                    raise ValueError(f"Unexpected runtime class: {name}")
            else:
                raise ValueError(f"Unexpected change outside V5 render path: {name}")
            (changed if name in old_names else added).append(name)
    def digest(path):
        with path.open("rb") as stream:
            return hashlib.file_digest(stream, "sha256").hexdigest()
    return {"v4_sha256": digest(v4), "v5_sha256": digest(v5), "v4_entries": len(old_names),
            "identical_entries": len(old_names) - len(changed), "added": added, "changed": changed,
            "orbital_textures_verified": textures}


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("v4", type=Path)
    p.add_argument("v5", type=Path)
    print(json.dumps(check(**vars(p.parse_args())), indent=2))
