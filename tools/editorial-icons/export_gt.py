"""Build the opt-in GTSH catalogue using SHBUI's shared pen compiler."""
import argparse
from pathlib import Path
import sys
from xml.etree import ElementTree

import engineering
import research
import terminal

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/gt_shanhai"
GUI = ASSETS / "textures/gui"


def groups(sheet):
    return {group.attrib["id"] for group in ElementTree.parse(sheet).getroot() if "id" in group.attrib}


def drawings(shared):
    gt = {**terminal.ICONS, **engineering.ICONS, **research.ICONS}
    star = "star_lifter/"
    tree = star + "research_icons/"
    controls = {
        "back": "back", "forward": "forward", "switch": "switch", "favorite": "favorite",
        "queue": "queue", "map": "map", "panel": "window", "promote": "upgrade",
        "analysis": "statistics", "document": "document", "plus": "add", "minus": "remove",
        "settings": "attributes", "chevron": "next", "processing": "status_pending",
        "complete": "status_succeeded", "failed": "status_failed",
    }
    keys = {k:shared[v] for k,v in controls.items()}
    for key in ("fullscreen", "network", "locate", "filter", "pause", "layers"):
        keys[key] = gt[star + key]
    keys.update(
        execute=gt[star+"play"], step=gt[tree+"ukn_step"], repeat=gt["ultimate_terminal/repeat"],
        cancel=gt[star+"close"], schematic=gt[tree+"ukn_structure"],
        gate=("M3 12L12 3 21 12 11.9 21Z", "M12 7.8L12 16"),
        archive_branch=("M5 4L5 18Q5 20 7 20L10 20", "M11 5L18 12 11 19"),
        insignia=("M3 8L3 5 6 3 18 3 21 5 21 8M3 16L3 19 6 21 18 21 21 19 21 16",
                  "M6 11L11 6.5 14 6.5 18 11M6 14L10 17 14 17 18 14")
    )
    for key in ("overview","star","extraction","link","diagnostic","power","chart","archive","network"):
        keys["workbench_" + key] = gt[star+key]
    gt.update({star+"research_controls/"+k:v for k,v in keys.items()})

    sheets = dict(system="overview", harvesting="extraction", layers="layers", matrix="inventory",
                  energy="power", matter="machine_parts", research="knowledge", certification="training",
                  network="network", modifiers="research_controls", omega="star", curvature="horizon_model",
                  gravity="ring")
    for key in groups(GUI / "star_lifter/research_schematics.svg"):
        gt[star+"research_schematics/"+key] = gt[star+sheets[key]] if key in sheets else gt[tree+key]

    # Address each material tile on the five-column sheet by its original zero-based column.
    glass = "M4 3.5L20 3 20.5 20 3.6 20.4Z"
    gt.update({star+"research_materials/"+str(i): drawing for i,drawing in enumerate([
        (glass, "M7 11L11 7M13 17L17 13"),
        ("M3 12L7 4 17 4 21 12 17 20 7 20Z","M7 12L10 7.5 14 7.5 17 12 14 16.5 10 16.5Z"),
        ("M8 3L16 3 21 8 21 16 16 21 8 21 3 16 3 8Z","M8 10L10 8 14 8 16 10 16 14 14 16 10 16 8 14Z"),
        (terminal._oval(12,12,9.4),"M12 6L17 15 7 15ZM12 18L7 9 17 9Z"),
        (glass,"M6 10L6 6 10 6M14 17L17 17 17 14")
    ])})
    for key in ("search","link","success","history","translate","settings","back","hide","bookmark",
                "expand","collapse","previous","next"):
        gt["announcement/"+key] = shared[key]
    return gt


def verify(icons):
    expected = {p.relative_to(GUI).with_suffix("").as_posix()
                for folder in ("chaos_terminal", "star_lifter", "ultimate_terminal", "jei")
                for p in (GUI / folder).rglob("*.svg")}
    expected |= {p.relative_to(ASSETS).with_suffix("").as_posix()
                 for p in [*(ASSETS/"engineering").glob("omega_*.svg"), *(ASSETS/"tooltip").rglob("*.svg")]
                 if p.name != "background.svg"}
    for sheet in ("star_lifter/research_controls", "star_lifter/research_schematics"):
        expected |= {sheet+"/"+name for name in groups(GUI / (sheet+".svg"))}
    expected |= {"engineering/symbols/"+n for n in groups(ASSETS / "engineering/symbols.svg")}
    expected |= {"star_lifter/research_icons/"+n for n in
                 (GUI/"star_lifter/research_icons.txt").read_text(encoding="utf8").splitlines()}
    expected |= {"star_lifter/research_materials/"+str(n) for n in range(5)}
    actual = {name for name in icons if not name.startswith("announcement/")}
    if expected != actual:
        raise ValueError(expected ^ actual)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--shbui", type=Path, default=ROOT.parent / "SH-Better-UI")
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    sys.path.insert(0, str(args.shbui / "scripts/editorial"))
    import export_ink
    icons = drawings(export_ink.library())
    verify(icons)
    export_ink.export(ASSETS / "editorial_icons", icons, args.check)
