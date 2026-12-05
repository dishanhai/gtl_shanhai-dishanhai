"""Derive V5 comparison sheets, lossless linear buffer evidence and timings from driver results."""
import argparse
import csv
import hashlib
import json
import shutil
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

qa = Path("build/chaos-effects-v5/qa")
ev = Path("technical-docs/universe-united/chaos-computation/orbital/evidence/v5")
modes = ("v4-ldr", "v5-ldr", "v4-hdr", "v5-hdr")
shots = [
    ("01 Galaxy face", "single", "01-front"), ("02 Galaxy edge", "single", "03-side"),
    ("03a Spiral arm", "single", "05-arm"), ("03b Dust", "single", "06-dust"),
    ("04 Interior", "field", "04-inside-wide"), ("05 Universe", "field", "01-front"),
    ("06 Filaments", "field", "debug-filaments-only"), ("07 Boundary", "field", "08-boundary"),
    ("08 Extractor", "device", "installation/extractor"), ("09 Node", "device", "installation/node"),
    ("10 Shell", "device", "installation/shell"), ("11 Rings", "field", "12-star-rings"),
    ("12 Capture", "device", "installation/capture"), ("13 Compute", "device", "installation/compute"),
    ("14 Site, distant", "field", "installation/10-all-effects-far-no-micro-particles"),
    ("17a Very high", "field", "quality-0"), ("17b High", "field", "quality-1"),
    ("17c Medium", "field", "quality-2"), ("17d Low", "field", "quality-3"), ("17e Very low", "field", "quality-4"),
]


def write_json(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def sheet(path, rows, columns, get, w=340):
    h = w * 3 // 4
    canvas = Image.new("RGB", (w * len(columns), (h + 22) * len(rows)), "#0e1320")
    draw = ImageDraw.Draw(canvas)
    for r, row in enumerate(rows):
        for c, label in enumerate(columns):
            x, y = c * w, r * (h + 22)
            with Image.open(get(row, label)) as img:
                canvas.paste(img.convert("RGB").resize((w,h),Image.Resampling.LANCZOS),(x,y+22))
            draw.text((x+6,y+4), label.upper() + " | " + row[0], fill="white")
    canvas.save(path, quality=94, subsampling=0)


def shot(row, mode):
    return qa / row[1] / mode / (row[2] + ".png")


def animate(name, pairs, dimensions=(480,360)):
    sequence = []
    for sources in zip(*pairs, strict=True):
        frame = Image.new("RGB", (dimensions[0] * len(sources), dimensions[1]))
        for i, p in enumerate(sources):
            with Image.open(p) as src:
                frame.paste(src.resize(dimensions, Image.Resampling.LANCZOS), (dimensions[0]*i,0))
        sequence.append(frame)
    sequence[0].save(ev / name, save_all=True, append_images=sequence[1:], duration=100, loop=0,
                     quality=91, method=4)


def images():
    for i in range(0, len(shots), 4):
        sheet(ev / f"comparison-{i//4+1:02d}.jpg",shots[i:i+4],modes,shot)
    for mode in modes:
        p = ev / "single" / mode
        p.mkdir(parents=True,exist_ok=True)
        for src in (qa / "single" / mode).glob("*"):
            if src.is_file():
                shutil.copy2(src,p/src.name)
        p = ev / "devices" / mode
        p.mkdir(parents=True,exist_ok=True)
        for src in (qa / "device" / mode / "installation").glob("*.png"):
            shutil.copy2(src,p/src.name)
    for name, stage, pat in (("18-orbit","field","orbit-*.png"), ("18-site","field","facility-motion/frame-*.png"),
                             ("18-isolated-tilt","single","tilt/*.png"), ("18-entry","field","entry-*.png")):
        pairs = [sorted((qa / stage / m).glob(pat)) for m in ("v4-hdr","v5-hdr")]
        animate(name+".webp",pairs)
    for name in ("capture","extractor","node","shell","compute"):
        pairs = [sorted((qa / "device" / m / "installation/motion").glob("*/"+name+".png"))
                 for m in ("v4-hdr","v5-hdr")]
        animate("18-"+name+".webp",pairs)
    sheet(ev/"single-detail.jpg",[(s,"single",s) for s in
          ("02-oblique","04-nucleus","07-far","08-near",*(f"quality-{i}" for i in range(5)))],modes,shot)
    sheet(ev/"16-hdr.jpg",[("16 HDR and bloom","field","01-front")],
          ("v4-ldr","v5-ldr","v4-hdr","v5-hdr","v5-bloom"),shot)
    write_json(ev/"offscreen-matrix.json",{"seed":439661, "resolution":[800,600],
               "single_camera_table":"single/v5-hdr/cameras.csv", "modes":modes,
               "raw_archive":"build/chaos-effects-v5/chaos-orbital-v5-offscreen.zip",
               "panels":[{"shot":n,"raw":(Path(s)/"{mode}"/(p+".png")).as_posix()} for n,s,p in shots],
               "15":"Forge host comparison reported separately", "16":"16-hdr.jpg and linear/",
               "18":"18-*.webp, left V4 and right V5, camera and clock synchronized"})


def glow():
    folder = qa/"glow/v5-hdr"
    result = ev/"linear"
    result.mkdir(exist_ok=True)
    data = {}
    def load(path):
        return np.fromfile(path, "<f4").reshape(600,800,4)[::-1,:,:3]
    rgba = np.fromfile(folder/"source/pre-compose-rgba32f-le.raw","<f4").reshape(600,800,4)[::-1]
    raw = rgba[:,:,:3]
    layers = {n:load(folder/(n+".rgba32f")) for n in ("extracted","narrow","medium","wide","sum")}
    for name, v in {"source":raw, **layers}.items():
        assert np.isfinite(v).all() and np.all(v >= 0)
        data[name] = {"max":float(v.max()), "lit_pixels_gt_1e-6":int(np.any(v>1e-6,axis=2).sum()),
                      "integrated_rgb":v.sum(axis=(0,1),dtype="float64").tolist()}
        gain = 1 if name in ("source","extracted") else 6
        preview = np.rint(255*np.power(1-np.exp(-gain*v),1/2.2)).astype("uint8")
        Image.fromarray(preview).save(result/(name+".png"))
    error = np.abs(layers["sum"]-layers["narrow"]-layers["medium"]-layers["wide"])
    data["max_abs_sum_error_after_fp16_store"] = float(error.max())
    assert np.all(error <= .001) and (error.max() < layers["sum"].max()*.0015)
    a,b = [np.array(Image.open(folder/(n+".png")).convert("RGB"),dtype=np.int16) for n in ("off","on")]
    # prepareTarget clears RGBA8 before rendering, so account for the stored background quantization.
    base = np.rint(np.array([.019,.026,.044])*255)/255
    linear = np.where(base<.04045,base/12.92,((base+.055)/1.055)**2.4)
    world = linear*(1-np.clip(rgba[:,:,3:4],0,1))
    headroom = 1-world
    for label,actual,energy in (("off",a,raw),("on",b,raw+layers["sum"])):
        expected = world+headroom*(1-np.exp(-energy/np.maximum(.19,headroom)))
        encoded = np.where(expected<.0031308,12.92*expected,1.055*expected**(1/2.4)-.055)
        delta = np.abs(actual-np.rint(encoded*255))
        data[label+"_reference"] = {"max_code_error":int(delta.max()),"pixel_channels_gt_1":int((delta>1).sum())}
        assert delta.max()<=1
    diff = b-a
    data["final_on_minus_off"] = {"pixels_changed":int((diff!=0).any(axis=2).sum()),
                                  "min":int(diff.min()),"max":int(diff.max())}
    assert diff.min() >= 0 and diff.max() > 0
    for name in ("off","on"):
        shutil.copy2(folder/(name+".png"),result/(name+".png"))
    Image.fromarray(np.clip(16*diff,0,255).astype("uint8")).save(result/"difference-x16.png")
    data["preview"] = "Source/extracted use gain 1 and kernels/sum gain 6 before common exp shoulder/gamma. Absolute display difference amplified 16x."
    write_json(result/"metrics.json",data)
    with zipfile.ZipFile(result/"buffers.zip","w",compression=zipfile.ZIP_DEFLATED,compresslevel=6) as archive:
        for src in [folder/"source/pre-compose-rgba32f-le.raw", *sorted(folder.glob("*.rgba32f"))]:
            archive.write(src,src.name)
        archive.writestr("FORMAT.txt","800 x 600, bottom row first, RGBA little-endian IEEE float32 read from RGBA16F targets. All brightness values linear.")


def timings():
    result = {}
    for source in sorted((qa/"perf").glob("*/shdt.csv.stages.csv")):
        out = ev/"performance"
        out.mkdir(exist_ok=True)
        version = source.parent.name
        shutil.copy2(source,out/(version+".csv"))
        rows = {}
        for v in csv.DictReader(source.open(encoding="utf-8")):
            stage = v["stage"]
            if not stage.startswith("Chaos."):
                continue
            key = (v["scene"],stage)
            rows.setdefault(key,[]).append(v)
        result[version]={}
        for (scene,stage),group in rows.items():
            def metrics(key,scale):
                a = [int(v[key])/scale for v in group if int(v[key])>=0]
                return {"n":len(a),"p50":float(np.median(a)),"p95":float(np.percentile(a,95)),
                        "p99":float(np.percentile(a,99))} if a else {"n":0}
            result[version].setdefault(scene,{})[stage] = {
                   "cpu_ms":metrics("cpu_ns",1e6),"gpu_ms":metrics("gpu_ns",1e6),
                   "instances":metrics("instances",1),"vertices":metrics("vertices",1),
                   "draws":metrics("draws",1),"particles":metrics("particles",1)}
    write_json(ev/"offscreen-performance.json",result)
    before = qa/"pre-facility-performance.json"
    pixels = qa/"facility-candidate-pixels.json"
    if before.is_file() and pixels.is_file():
        original = json.loads(before.read_text())
        changes = {}
        for view in ("isometric-q2","isometric-q0","core-q0","capture-q0"):
            changes[view] = {}
            for stage in ("Chaos.DysonNodes","Chaos.DysonShell"):
                changes[view][stage] = {v:{key:samples[stage][key] for key in ("cpu_ms","gpu_ms","vertices","draws")}
                    for v,samples in (("v4",result["v4-ldr"][view]),("initial_v5",original["v5-ldr"][view]),
                                      ("final_v5",result["v5-ldr"][view]))}
        write_json(ev/"facility-refinement.json",{"mode":"LDR, 800x600", "camera_series":changes,
                   "isolated_native_image_changes_from_initial_v5":json.loads(pixels.read_text())})


def bundle():
    out = qa.parent/"chaos-orbital-v5-offscreen.zip"
    ref = []
    with zipfile.ZipFile(out,"w",zipfile.ZIP_DEFLATED,compresslevel=4) as z:
        def add(p,name):
            z.write(p,name)
            ref.append([name,p.stat().st_size,hashlib.sha256(p.read_bytes()).hexdigest()])
        for group in ("single","device","field","glow","perf","v4-classes","v5-classes","pre-facility-raw"):
            for p in sorted((qa/group).rglob("*")):
                if p.is_file():
                    name = p.relative_to(qa).as_posix()
                    add(p,name)
        inputs=json.loads((qa/"field/v5-hdr/inputs.json").read_text(encoding="utf-8"))
        for src,digest in inputs.items():
            if src.startswith("src/main/resources/"):
                p=Path(src)
                assert hashlib.sha256(p.read_bytes()).hexdigest()==digest, src
                add(p,"fixture/v5/"+src)
        for p in sorted((qa/"baseline/src/main/resources").rglob("*")):
            if p.is_file():
                add(p,"fixture/v4/"+p.relative_to(qa/"baseline").as_posix())
        for p in (Path("tools/chaos/orbital_v5_probe.py"), Path("tools/chaos/orbital_v5_evidence.py"),
                  Path("src/test/java/com/dishanhai/gt_shanhai/client/renderer/chaos/OrbitalUniverseOffscreen.java"),
                  Path("build/chaos-effects-v4/forge-build/resources/main/assets/gt_shanhai/chaos/orbital-effects.json.gz")):
            add(p,"fixture/"+p.name)
        facility = qa.parent/"isolated/source/java/com/dishanhai/gt_shanhai/client/renderer/chaos"
        for name in ("OrbitalInstallationEffects.java","OrbitalRingMesh.java"):
            add(facility/name,"fixture/v5/java/"+name)
        for name in ("offscreen-perf-environment.json","facility-refinement.json"):
            if (ev/name).exists():
                add(ev/name,"verification/"+name)
        z.writestr("manifest.json",json.dumps(ref,indent=1))
    with zipfile.ZipFile(out) as z:
        for name,size,digest in ref:
            assert z.getinfo(name).file_size==size and hashlib.sha256(z.read(name)).hexdigest()==digest
    write_json(ev/"offscreen-archive.json",{"file":out.name,"bytes":out.stat().st_size,
                   "sha256":hashlib.file_digest(out.open("rb"),"sha256").hexdigest(),"verified_entries":len(ref)})


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("actions",nargs="+",choices=["images","glow","timings","bundle"])
    ev.mkdir(parents=True,exist_ok=True)
    actions={"images":images,"glow":glow,"timings":timings,"bundle":bundle}
    for step in parser.parse_args().actions:
        actions[step]()
