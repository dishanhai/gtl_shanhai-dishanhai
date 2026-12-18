"""Pack the local design review. No game files or network resources are changed."""
import argparse
import base64
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--edition", choices=("v1", "v2"), default="v1")
edition = parser.parse_args().edition
BASE = ROOT / "design/asteria/GTSH/terminal-v1"
HERE = BASE.with_name("terminal-" + edition)
ASSETS = ROOT / "src/main/resources/assets/gt_shanhai"
ICONS = ASSETS / "textures/gui/ultimate_terminal/millennium"
SHADERS = ASSETS / "shaders/core"


def symbol(name):
    source = (ICONS / (name + ".svg")).read_text("utf8")
    paths = re.split(r"<svg[^>]+>|</svg>", source)[1]
    paths = re.sub(r"<title>.*?</title>", "", paths)
    paths = re.sub(r"#[fF]{6}", "currentColor", paths)
    return f'<symbol id="i-{name}" viewBox="0 0 24 24">{paths}</symbol>'


def encode(path):
    return base64.b64encode(path.read_bytes()).decode("ascii")


icons = """overview work observe structure io diagnostics control settings recipe orbit target
    zoom_in zoom_out pause resume reset_view close fullscreen exit_fullscreen
    confirm back clock data parameters system inspector_show inspector_hide""".split()
files = [ASSETS / "asteria" / (name + ".bin.gz") for name in
         "equator oblique capture asteroid equator_glass bridge windows depletion".split()]
files += [ASSETS / "asteria/atlas.png", SHADERS / "asteria.vsh", SHADERS / "asteria.fsh"]
files += [BASE / "ore.png", BASE / "still.png"]
content = (BASE / "layout.html").read_text("utf8")
sky = (HERE / "sky.js").read_text("utf8")
if edition == "v2":
    shader = (HERE / "firmament.frag").read_text("utf8")
    scenes = {name: (HERE / (name + ".glsl")).read_text("utf8")
              for name in ("eclipse", "aurora", "spiral", "deep", "nebula", "limb", "accretion")}
    assert shader.count("// {{scenes}}") == 1
    assert sky.count("/*__PARTS__*/{}") == 1
    sky = sky.replace("/*__PARTS__*/{}", json.dumps(scenes))
    assert sky.count("{{firmament}}") == 1
    sky = sky.replace("{{firmament}}", shader)
    plate = (HERE / "plate.html").read_text("utf8").replace("{{sky}}", sky)
    (HERE / "sky.html").write_text(plate, encoding="utf8", newline="\n")
for key, data in {
    "icons": "".join(map(symbol, icons)), "theme": (BASE / "theme.css").read_text("utf8"),
    "resources": json.dumps({f.name: encode(f) for f in files}, separators=(",", ":")),
    "orbit": (BASE / "orbit.js").read_text("utf8"),
    "ui": "\n".join((sky, (BASE / "minerals.js").read_text("utf8"), (BASE / "terminal.js").read_text("utf8")))
}.items():
    marker = "{{" + key + "}}"
    assert content.count(marker) == 1
    content = content.replace(marker, data)
(HERE / "index.html").write_text(content, encoding="utf8", newline="\n")
print("Offline ASTERIA terminal", len(content.encode()), "bytes")
