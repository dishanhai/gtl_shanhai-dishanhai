"""Populate a disposable Forge fixture with searchable UKN dossiers."""

from pathlib import Path
import sys


def populate(instance: Path) -> None:
    assets = instance / "kubejs" / "assets" / "gt_shanhai" / "guide"
    base = assets / "documents" / "en_us" / "ukn_stress"
    base.mkdir(parents=True, exist_ok=True)
    for locale in ("en_us", "zh_cn", "zh_tw"):
        patches = assets / "patches" / locale / "gt_shanhai" / "vnext_acceptance"
        patches.mkdir(parents=True, exist_ok=True)
        (patches / "workbench.json").write_text('{"schemaVersion":1,"operations":[]}', encoding="utf-8")

    metadata = "department: gt_shanhai:heavy_industries\nknowledge_level: K3\ntags: [fixture, engineering]\n"
    for number in range(1200):
        label = f"{number:04d}"
        (base / f"record_{label}.md").write_text(
            f"---\ntitle: Workbench record {label} with an extended dossier name\n{metadata}---\n\n"
            f"## Observation {{#observation}}\n\nEquipment observation. Workbench target {label}.\n",
            encoding="utf-8",
        )
    (base / "long_reader.md").write_text(
        f"---\ntitle: UKN long-reader fixture\n{metadata}---\n\n## Scroll sample {{#scroll-sample}}\n\n"
        ":::uge:fold {id=\"details\" title=\"Image and equation\"}\n"
        "Fixture equation @math[E = mc²].\n\n"
        "![Fixture image](texture:gt_shanhai:textures/gui/tooltip_bg_rare.png)\n"
        ":::\n\n"
        + "\n\n".join(
            f"{number:04d} · 舰载档案阅读压力样本。 Mixed text and cluster ë 👩‍💻. "
            "A full-width paragraph keeps the glyph and clipping paths active during scrolling."
            for number in range(420)
        ),
        encoding="utf-8",
    )


if __name__ == "__main__":
    populate(Path(sys.argv[1]).resolve(strict=True))
