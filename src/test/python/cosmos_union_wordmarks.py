"""Regenerate the standalone CUG wordmarks and lockups from the registry and the master marks."""

import argparse
import json
from pathlib import Path
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape

from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.ttLib import TTFont


ROOT = Path(__file__).resolve().parents[2] / "main/resources/assets/gt_shanhai/branding/cosmos_union"


def number(value):
    return f"{value:.4f}".rstrip("0").rstrip(".")


def outline(font, label, weight, height, tracking):
    glyphs = font.getGlyphSet(location={"wght": weight})
    cmap = font.getBestCmap()
    paths = []
    cursor = 0
    bounds = []
    for character in label:
        glyph = glyphs[cmap[ord(character)]]
        shape = SVGPathPen(glyphs, ntos=number)
        box = BoundsPen(glyphs)
        glyph.draw(shape)
        glyph.draw(box)
        if box.bounds:
            left, bottom, right, top = box.bounds
            bounds.append((left + cursor, bottom, right + cursor, top))
            paths.append(f'<path transform="translate({number(cursor)} 0)" d="{shape.getCommands()}"/>')
        cursor += glyph.width + tracking
    left = min(box[0] for box in bounds)
    right = max(box[2] for box in bounds)
    bottom = min(box[1] for box in bounds)
    top = max(box[3] for box in bounds)
    scale = height / (top - bottom)
    width = (right - left) * scale
    body = (f'<g transform="scale({number(scale)} -{number(scale)}) '
            f'translate({number(-left)} {number(-top)})">\n' + "\n".join(paths) + "\n</g>")
    return width, body


def placed(body, x, y, scale=1, group="wordmark", fill="#182435"):
    return (f'<g id="{group}" fill="{fill}" transform="translate({number(x)} {number(y)}) '
            f'scale({number(scale)})">\n{body}\n</g>')


def write(folder, name, title, width, height, content):
    (folder / (name + ".svg")).write_text(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {number(width)} {number(height)}">\n'
        f'<title>{escape(title)}</title>\n{content}\n</svg>\n', encoding="utf-8", newline="\n")


def export(font, brand):
    folder = ROOT / brand["id"]
    chinese, english = brand["zh"], brand["en"]
    zh_width, zh = outline(font, chinese, 620, 168, 90)
    en_width, en = outline(font, english.upper(), 580, 58, 125)
    write(folder, "wordmark-zh", chinese, zh_width + 64, 232, placed(zh, 32, 32))
    write(folder, "wordmark-en", english, en_width + 64, 122, placed(en, 32, 32))

    # Inline the canonical artwork in each delivery file so it also works when opened on its own.
    mark = (folder / "mark.svg").read_text(encoding="utf-8").split("\n", 1)[1].rsplit("</svg>", 1)[0]
    mark_size = float(ET.parse(folder / "mark.svg").getroot().get("viewBox").split()[-1])
    mark = f'<g fill-rule="evenodd">\n{mark}</g>'
    block = max(zh_width, en_width)
    label = f"{chinese} / {english}"
    write(folder, "lockup-horizontal", label, 510 + block + 64, 512, "\n".join((
        placed(mark, 0, 24, 464 / mark_size, "symbol"),
        placed(zh, 510, 119, group="wordmark_zh"),
        placed(en, 510, 335, group="wordmark_en", fill="#526b87"),
    )))
    vertical = max(608, block + 128)
    write(folder, "lockup-vertical", label, vertical, 852, "\n".join((
        placed(mark, (vertical - 608) / 2, 0, 608 / mark_size, "symbol"),
        placed(zh, (vertical - zh_width) / 2, 596, group="wordmark_zh"),
        placed(en, (vertical - en_width) / 2, 794, group="wordmark_en", fill="#526b87"),
    )))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("font", type=Path, help="Noto Sans SC variable TrueType")
    with TTFont(parser.parse_args().font) as font:
        registry = json.loads((ROOT / "brand_registry.json").read_text(encoding="utf-8"))
        for brand in registry["brands"]:
            export(font, brand)
