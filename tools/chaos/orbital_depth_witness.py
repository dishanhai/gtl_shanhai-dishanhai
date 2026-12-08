"""Compare the same Oculus frame on either side of the production pocket draw."""
import argparse
import hashlib
import json
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image


def difference(first, second, mask):
    a, b = first[mask], second[mask]
    if a.ndim == 2:
        delta = np.abs(a.astype(np.int16) - b.astype(np.int16)).max(axis=1)
    else:
        delta = np.abs(a - b)
    return {"pixels": int(len(delta)), "changed": int(np.count_nonzero(delta)),
            "maximum": float(delta.max()), "p99": float(np.percentile(delta, 99))}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", type=Path)
    parser.add_argument("mask_directory", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    summary = json.loads((args.run / "capture-summary.json").read_bytes())
    if summary["errors"] or not summary["complete"]:
        raise ValueError("Incomplete instrumented client route")
    with zipfile.ZipFile(args.mask_directory / "measurements.zip") as reference:
        geometry = json.loads(reference.read("capture-summary.json"))
    frames = args.run / "phase3-depth-frames"
    masks = {shape: np.asarray(Image.open(args.mask_directory / (shape+"-measured-mask.png"))) != 0
             for shape in ("wall", "beam", "stairs")}
    masks["clear"] = np.ones_like(masks["wall"])
    receipt = {"instrumented_jar": summary["installed_sha256"], "work": summary["complete"],
               "masks": {}, "frames": {}, "readback_sha256": {}}
    for name, mask in masks.items():
        receipt["masks"][name] = int(mask.sum())
    crops = {}
    for shape, mask in masks.items():
        for mode in ("on", "off"):
            scene = "compat-depth-"+shape+"-"+mode
            capture = summary["captures"][scene]
            original = geometry["captures"][scene]
            match = ("camera","yaw","pitch","fov","gui_scale","gamma","quality","hdr","bloom","world_time")
            if any(capture[k] != original[k] for k in match):
                raise ValueError("Ray mask does not match capture at "+scene)
            fields = ("seed","load","formed","computing","energized")
            if any(capture["telemetry"][k]!=original["telemetry"][k] for k in fields):
                raise ValueError("Machine state differs from the reference mask at "+scene)
            h, w = mask.shape
            if [w, h] != capture["png_size"]:
                raise ValueError("Framebuffer and ray mask sizes differ")
            entry = receipt["frames"][scene] = {"camera": capture["camera"], "yaw": capture["yaw"],
                                                "pitch": capture["pitch"], "observations": []}
            for index in (1, 2):
                folder = frames / scene / str(index)
                obs = {}
                entry["observations"].append(obs)
                stages = [s for s in ("entry", "before-pocket", "after-pocket", "exit")
                          if (folder / (s+".rgba")).is_file()]
                if stages[:1] != ["entry"] or stages[-1:] != ["exit"] or (mode=="on" and len(stages)!=4):
                    raise ValueError("Missing same-frame witnesses at "+str(folder))
                for ext in ("rgba", "depth"):
                    arrays = {}
                    for s in stages:
                        file = folder / (s+"."+ext)
                        raw = file.read_bytes()
                        receipt["readback_sha256"][file.relative_to(frames).as_posix()] = hashlib.sha256(raw).hexdigest()
                        if ext == "rgba":
                            data = np.frombuffer(raw, np.uint8).reshape(h,w,4)[::-1,:,:3]
                        else:
                            data = np.frombuffer(raw, "<f4").reshape(h,w)[::-1,:]
                        arrays[s] = data
                        if shape == "wall":
                            crops[f"{mode}-{index}-{s}-{ext}"] = data[462:469,1093:1100].copy()
                    pairs = [*zip(stages, stages[1:]), ("entry","exit")]
                    for a, b in pairs:
                        obs.setdefault(a+" to "+b, {})[ext] = difference(arrays[a], arrays[b], mask)
                        if shape != "clear" and ext == "rgba" and b=="after-pocket":
                            changed = mask & (arrays[a] != arrays[b]).any(axis=2)
                            ys,xs = np.nonzero(changed)
                            obs["changed_pocket_examples"] = [[int(x),int(y),arrays[a][y,x].tolist(),
                                                              arrays[b][y,x].tolist()] for y,x in zip(ys[:8],xs[:8])]
    args.output.mkdir(parents=True,exist_ok=True)
    out = args.output / "same-frame.json"
    out.write_text(json.dumps(receipt,indent=2),encoding="utf-8")
    np.savez_compressed(args.output / "wall-pixel-slices.npz", **crops)
    with zipfile.ZipFile(args.output / "trace-receipt.zip","w",zipfile.ZIP_DEFLATED) as z:
        for f in ("capture-summary.json","capture-inputs.json"):
            z.write(args.run / f, f)
        z.write(out,out.name)
        z.write(Path(__file__),"orbital_depth_witness.py")
    for scene, data in receipt["frames"].items():
        print(scene, [r.get("before-pocket to after-pocket",r["entry to exit"]) for r in data["observations"]])


if __name__ == "__main__":
    main()
